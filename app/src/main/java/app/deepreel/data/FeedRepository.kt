package app.deepreel.data

import android.content.Context
import app.deepreel.ai.AiException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Mixes the three sources into one feed. Out of every 8 reels it aims for
 * 4 from Wikipedia, 2 AI-written and 2 from the built-in library, skipping any
 * source that's switched off or not working right now. If nothing online works
 * (no internet), it falls back to the built-in library so the feed never stalls.
 */
class FeedRepository(context: Context, private val store: Store) {

    class Batch(val facts: List<Fact>, val offline: Boolean, val aiError: String?)

    private enum class Src { WIKI, AI, LIB }

    private val wiki = WikipediaSource(store)
    private val library = LibrarySource(context, store)
    private val ai = AiSource(store)

    private val pattern = listOf(Src.WIKI, Src.AI, Src.WIKI, Src.LIB, Src.WIKI, Src.AI, Src.WIKI, Src.LIB)
    private var slot = 0
    private val wikiBuf = ArrayDeque<Fact>()
    private val aiBuf = ArrayDeque<Fact>()
    private var wikiDownUntil = 0L
    private var aiDownUntil = 0L
    private var aiError: String? = null
    private val lock = Mutex()

    val librarySize: Int get() = library.size

    /** Drop anything queued up, e.g. after you change topics. */
    suspend fun reset() = lock.withLock {
        wikiBuf.clear()
        aiBuf.clear()
        wikiDownUntil = 0L
        aiDownUntil = 0L
    }

    suspend fun next(count: Int, s: Settings, exclude: Set<String>): Batch = lock.withLock {
        withContext(Dispatchers.IO) {
            val topics = Topics.active(s.topics)
            val taken = exclude.toMutableSet()
            val out = mutableListOf<Fact>()
            var offline = false
            aiError = null
            var tries = 0
            while (out.size < count && tries < count * 3) {
                tries++
                val want = pattern[slot % pattern.size]
                slot++
                val order = when (want) {
                    Src.WIKI -> listOf(Src.WIKI, Src.AI, Src.LIB)
                    Src.AI -> listOf(Src.AI, Src.WIKI, Src.LIB)
                    Src.LIB -> listOf(Src.LIB, Src.WIKI, Src.AI)
                }
                var fact: Fact? = null
                for (src in order) {
                    fact = take(src, s, topics, taken)
                    if (fact != null) break
                }
                if (fact == null && (s.useWikipedia || s.aiReady)) {
                    // Nothing online answered: keep the feed going with built-in facts.
                    fact = library.fetch(topics, 1, taken).firstOrNull()
                    if (fact != null) offline = true
                }
                if (fact == null) break
                out += fact
                taken += fact.id
            }
            Batch(out, offline, aiError)
        }
    }

    private suspend fun take(src: Src, s: Settings, topics: List<Topic>, taken: Set<String>): Fact? {
        val now = System.currentTimeMillis()
        return when (src) {
            Src.LIB -> if (!s.useLibrary) null else library.fetch(topics, 1, taken).firstOrNull()
            Src.WIKI -> {
                if (!s.useWikipedia || now < wikiDownUntil) return null
                pop(wikiBuf, taken) ?: run {
                    refillWiki(topics)
                    pop(wikiBuf, taken)
                }
            }
            Src.AI -> {
                if (!s.aiReady || now < aiDownUntil) return null
                pop(aiBuf, taken) ?: run {
                    refillAi(s, topics)
                    pop(aiBuf, taken)
                }
            }
        }
    }

    private fun pop(buf: ArrayDeque<Fact>, taken: Set<String>): Fact? {
        while (buf.isNotEmpty()) {
            val f = buf.removeFirst()
            if (f.id !in taken && !store.isSeen(f.id)) return f
        }
        return null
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

    private suspend fun refillAi(s: Settings, topics: List<Topic>) {
        try {
            aiBuf.addAll(ai.fetch(s, topics))
        } catch (e: AiException) {
            aiError = e.message
            aiDownUntil = System.currentTimeMillis() + 90_000
        } catch (e: Exception) {
            aiDownUntil = System.currentTimeMillis() + 60_000
        }
    }
}
