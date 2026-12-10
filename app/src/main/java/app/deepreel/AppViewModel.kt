package app.deepreel

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.deepreel.data.Fact
import app.deepreel.data.FeedRepository
import app.deepreel.data.Settings
import app.deepreel.data.Store
import app.deepreel.ui.ReelActions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A one-off message for the snackbar. [openSettings] adds a "Settings" button to it. */
class Notice(val text: String, val openSettings: Boolean = false)

/** What the pager shows after the last reel. */
enum class Footer { None, Loading, End }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val repo = FeedRepository(app, store, viewModelScope)
    val narrator = Narrator(app)

    var settings by mutableStateOf(store.loadSettings())
        private set

    // ---------- Feed ----------

    /** The feed, in order. Grows as you scroll. */
    val feed = mutableStateListOf<Fact>()
    var loading by mutableStateOf(false)
        private set
    /** The last attempt to load more found nothing (offline with the library off, or everything seen). */
    var exhausted by mutableStateOf(false)
        private set
    var offline by mutableStateOf(false)
        private set
    /** Bumped when the feed is rebuilt, so the pager starts again at the top. */
    var feedGeneration by mutableIntStateOf(0)
        private set
    /** Where you are in the feed, kept while you visit other tabs. */
    var currentIndex by mutableIntStateOf(0)
        private set
    var notice by mutableStateOf<Notice?>(null)

    val footer: Footer
        get() = when {
            loading && feed.isNotEmpty() -> Footer.Loading
            exhausted && feed.isNotEmpty() -> Footer.End
            else -> Footer.None
        }

    /** The "swipe up" hint on the very first reel, until you've swiped once. */
    var showSwipeHint by mutableStateOf(!store.swipeHintSeen)
        private set

    private var lastAiError: String? = null
    private var loadJob: Job? = null
    /** Settings changed in a way that needs a new feed; it's rebuilt when you're back on Reels. */
    private var feedStale = false

    val librarySize: Int get() = repo.librarySize

    // ---------- Voice ----------

    /** Voice mode: like sound on Reels, once it's on every reel you land on is read aloud. */
    var voiceOn by mutableStateOf(false)
        private set
    private var currentId: String? = null

    /** Bumped when the voice finishes a reel and "swipe on by itself" is on. */
    var advanceRequest by mutableIntStateOf(0)
        private set

    // ---------- Saved ----------

    val saved = mutableStateListOf<Fact>()

    val reelActions = ReelActions(
        onToggleSave = { toggleSaved(it) },
        onDoubleTapSave = { save(it) },
        onVoice = { toggleVoice(it) },
    )

    init {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { store.loadSaved() }
            saved.clear()
            saved.addAll(list)
        }
        narrator.onFinished = { id ->
            if (voiceOn && settings.autoAdvance && id == currentId) advanceRequest++
        }
        loadMore()
    }

    fun loadMore() {
        if (loading || exhausted) return
        loading = true
        val gen = feedGeneration
        loadJob = viewModelScope.launch {
            try {
                val out = repo.next(BATCH, settings, feed.map { it.id }.toSet()) { fact ->
                    // Reels appear one at a time, as soon as each is ready.
                    withContext(Dispatchers.Main.immediate) { if (gen == feedGeneration) feed.add(fact) }
                }
                if (gen != feedGeneration) return@launch
                offline = out.offline
                exhausted = out.added == 0
                val err = out.aiError
                if (err != null && err != lastAiError) notice = Notice("AI facts paused: $err", openSettings = true)
                lastAiError = err
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == feedGeneration) {
                    exhausted = true
                    notice = Notice("Couldn't load more reels.")
                }
            } finally {
                if (gen == feedGeneration) loading = false
            }
        }
    }

    /** The "Try again" button after the feed ran dry. */
    fun retry() {
        exhausted = false
        loadMore()
    }

    /** Called when a reel settles on screen. */
    fun onReelShown(index: Int) {
        val fact = feed.getOrNull(index) ?: return
        currentIndex = index
        currentId = fact.id
        store.markSeen(fact.id)
        if (index >= 1) dismissSwipeHint()
        if (voiceOn) {
            if (narrator.speakingId != fact.id) speak(fact)
        } else {
            narrator.stop()
        }
        if (feed.size - index <= 4) loadMore()
    }

    fun dismissSwipeHint() {
        if (!showSwipeHint) return
        showSwipeHint = false
        store.swipeHintSeen = true
    }

    // ---------- Voice ----------

    fun toggleVoice(current: Fact?) {
        voiceOn = !voiceOn
        if (voiceOn && current != null) {
            currentId = current.id
            speak(current)
        } else {
            narrator.stop()
        }
        if (voiceOn && narrator.available == false) {
            notice = Notice("No English text-to-speech voice found. Install one in your phone's Text-to-speech settings.")
        }
    }

    fun pauseVoice() = narrator.stop()

    /** Back on the feed (or back in the app): carry on reading if voice is on. */
    fun resumeVoice() {
        if (!voiceOn) return
        val fact = feed.getOrNull(currentIndex) ?: return
        if (narrator.speakingId != fact.id) {
            currentId = fact.id
            speak(fact)
        }
    }

    /** For the saved-reel viewer. */
    fun onSavedShown(fact: Fact) {
        currentId = fact.id
        if (voiceOn) {
            if (narrator.speakingId != fact.id) speak(fact)
        } else {
            narrator.stop()
        }
    }

    /** Settings: hear the current speed. */
    fun previewVoice() {
        narrator.speak(PREVIEW_ID, "This is how DeepReel sounds at this speed.", settings.speechRate)
    }

    private fun speak(fact: Fact) {
        val text = buildString {
            fact.kicker?.let { append(it.replace("·", ",")).append(". ") }
            append(fact.title.trimEnd('.', '!', '?')).append(". ")
            append(fact.text)
        }
        narrator.speak(fact.id, text, settings.speechRate)
    }

    // ---------- Saved ----------

    fun isSaved(id: String) = saved.any { it.id == id }

    fun toggleSaved(fact: Fact) {
        if (isSaved(fact.id)) saved.removeAll { it.id == fact.id } else saved.add(0, fact)
        persistSaved()
    }

    fun save(fact: Fact) {
        if (!isSaved(fact.id)) {
            saved.add(0, fact)
            persistSaved()
        }
    }

    private fun persistSaved() {
        val copy = saved.toList()
        viewModelScope.launch(Dispatchers.IO) { store.writeSaved(copy) }
    }

    // ---------- Settings ----------

    fun updateSettings(new: Settings) {
        val old = settings
        settings = new
        store.saveSettings(new)
        val feedChanged = old.topics != new.topics ||
            old.useWikipedia != new.useWikipedia ||
            old.useLibrary != new.useLibrary ||
            old.aiReady != new.aiReady ||
            (new.aiReady && (old.provider != new.provider || old.aiKey != new.aiKey))
        // Don't rebuild on every chip you tap; do it once, when you go back to the reels.
        if (feedChanged) feedStale = true
    }

    /** Called when the Reels tab comes into view. */
    fun refreshIfStale() {
        if (feedStale) rebuildFeed()
    }

    /** Start the feed over with the current settings. */
    fun rebuildFeed() {
        narrator.stop()
        loadJob?.cancel()
        feedStale = false
        lastAiError = null
        exhausted = false
        offline = false
        feedGeneration++
        currentIndex = 0
        feed.clear()
        // Show the loading skeleton straight away, not a flash of "Nothing to show".
        loading = true
        viewModelScope.launch {
            repo.reset()
            loading = false
            loadMore()
        }
    }

    fun freshFeedFromSettings() {
        rebuildFeed()
        notice = Notice("Fresh feed ready on the Reels tab.")
    }

    fun forgetSeen() {
        store.forgetSeen()
        notice = Notice("History cleared. Reels you've seen can show up again.")
    }

    /** Write pending history to disk (the app is going to the background). */
    fun flushHistory() = store.flush()

    override fun onCleared() {
        narrator.shutdown()
        store.flush()
    }

    companion object {
        private const val BATCH = 6
        const val PREVIEW_ID = "preview"
    }
}
