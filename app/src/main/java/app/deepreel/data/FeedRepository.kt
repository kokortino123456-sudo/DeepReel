package app.deepreel.data

import android.content.Context
import app.deepreel.ai.AiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Mixes the three sources into one feed. Out of every 8 reels it aims for
 * 4 from Wikipedia, 2 AI-written and 2 from the built-in library, skipping any
 * source that's switched off or not working right now. If nothing online works
 * (no internet), it falls back to the built-in library so the feed never stalls.
 *
 * Reels are handed out one by one, as soon as each is ready, so the first one
 * shows up after a single Wikipedia round trip. The AI is slow (a few seconds per
 * batch), so it works in the background and its facts join the feed once they're ready,
 * instead of holding everything else up.
 */
class FeedRepository(
    context: Context,
    private val store: Store,
    private val scope: CoroutineScope,
) {
    class Outcome(val added: Int, val offline: Boolean, val aiError: String?)

    private enum class Src { WIKI, AI, LIB }

    private val wiki = WikipediaSource(store)
    private val library = LibrarySource(context, store)
    private val ai = AiSource(store)

    private val pattern = listOf(Src.WIKI, Src.AI, Src.WIKI, Src.LIB, Src.WIKI, Src.AI, Src.WIKI, Src.LIB)
    private var slot = 0

    // Touched only while holding [lock].
    private val wikiBuf = ArrayDeque<Fact>()
    private var wikiDownUntil = 0L

    // Filled from the background AI job, drained under [lock].
    private val aiBuf = ConcurrentLinkedQueue<Fact>()
    @Volatile private var aiJob: Job? = null
    @Volatile private var aiDownUntil = 0L
    @Volatile private var aiError: String? = null

    /** Bumped by [reset]; a background AI job from an older generation throws its result away. */
    @Volatile private var generation = 0

    private val lock = Mutex()

    val librarySize: Int get() = library.size

    /** Drop anything queued up, e.g. after you change topics. */
    suspend fun reset() = lock.withLock {
        generation++
        aiJob?.cancel()
        aiJob = null
        wikiBuf.clear()
        aiBuf.clear()
        wikiDownUntil = 0L
        aiDownUntil = 0L
        aiError = null
    }

    /**
     * Produces up to [count] reels, calling [onFact] for each as soon as it's ready.
     * Returns how many it managed, and whether it had to fall back to the offline library.
     */
    suspend fun next(count: Int, s: Settings, exclude: Set<String>, onFact: suspend (Fact) -> Unit): Outcome =
        lock.withLock {
            withContext(Dispatchers.IO) {
                val topics = Topics.active(s.topics)
                val taken = exclude.toMutableSet()
                var added = 0
                var offline = false
                var tries = 0
                while (added < count && tries < count * 3) {
                    tries++
                    val order = when (pattern[slot % pattern.size]) {
                        Src.WIKI -> listOf(Src.WIKI, Src.AI, Src.LIB)
                        Src.AI -> listOf(Src.AI, Src.WIKI, Src.LIB)
                        Src.LIB -> listOf(Src.LIB, Src.WIKI, Src.AI)
                    }
                    slot++
                    var fact: Fact? = null
                    for (src in order) {
                        fact = take(src, s, topics, taken)
                        if (fact != null) break
                    }
                    if (fact == null) {
                        // The AI is the only thing left and it's still writing: wait for it.
                        val job = aiJob
                        if (s.aiReady && job != null && job.isActive) {
                            job.join()
                            continue
                        }
                    }
                    if (fact == null && (s.useWikipedia || s.aiReady)) {
                        // Nothing online answered: keep the feed going with built-in facts.
                        fact = library.fetch(topics, 1, taken).firstOrNull()?.let(WikiImages::attach)
                        if (fact != null) offline = true
                    }
                    if (fact == null) break
                    taken += fact.id
                    added++
                    onFact(fact)
                }
                Outcome(added, offline, aiError)
            }
        }

    private fun take(src: Src, s: Settings, topics: List<Topic>, taken: Set<String>): Fact? {
        val now = System.currentTimeMillis()
        return when (src) {
            Src.LIB -> if (!s.useLibrary) null else library.fetch(topics, 1, taken).firstOrNull()?.let(WikiImages::attach)
            Src.WIKI -> {
                if (!s.useWikipedia || now < wikiDownUntil) return null
                popWiki(taken) ?: run {
                    refillWiki(topics)
                    popWiki(taken)
                }
            }
            Src.AI -> {
                if (!s.aiReady || now < aiDownUntil) return null
                popAi(taken) ?: run {
                    startAiJob(s, topics)
                    null
                }
            }
        }
    }

    private fun popWiki(taken: Set<String>): Fact? {
        while (wikiBuf.isNotEmpty()) {
            val f = wikiBuf.removeFirst()
            if (f.id !in taken && !store.isSeen(f.id)) return f
        }
        return null
    }

    private fun popAi(taken: Set<String>): Fact? {
        while (true) {
            val f = aiBuf.poll() ?: return null
            if (f.id !in taken && !store.isSeen(f.id)) return f
        }
    }

    private fun refillWiki(topics: List<Topic>) {
        try {
            // A batch can come back empty if you've already seen everything in it; try a couple of times.
            repeat(3) {
                val got = wiki.fetch(topics)
                if (got.isNotEmpty()) {
                    wikiBuf.addAll(got)
                    return
                }
            }
        } catch (e: Exception) {
            wikiDownUntil = System.currentTimeMillis() + 20_000
        }
    }

    private fun startAiJob(s: Settings, topics: List<Topic>) {
        if (aiJob?.isActive == true) return
        val gen = generation
        aiJob = scope.launch(Dispatchers.IO) {
            try {
                val facts = ai.fetch(s, topics)
                if (gen == generation) {
                    aiBuf.addAll(facts)
                    aiError = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                if (gen == generation) {
                    aiError = e.message
                    aiDownUntil = System.currentTimeMillis() + 90_000
                }
            } catch (e: Exception) {
                if (gen == generation) aiDownUntil = System.currentTimeMillis() + 60_000
            }
        }
    }
}
