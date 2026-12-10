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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val repo = FeedRepository(app, store)
    val narrator = Narrator(app)

    var settings by mutableStateOf(store.loadSettings())
        private set

    /** The feed, in order. Grows as you scroll. */
    val feed = mutableStateListOf<Fact>()
    var loading by mutableStateOf(false)
        private set
    var offline by mutableStateOf(false)
        private set
    /** A one-off message for a snackbar (e.g. an AI key problem). */
    var notice by mutableStateOf<String?>(null)
    /** Bumped when the feed is rebuilt, so the pager jumps back to the top. */
    var feedGeneration by mutableStateOf(0)
        private set

    val saved = mutableStateListOf<Fact>()

    /** Voice mode: like sound on Reels, once it's on every reel you land on is read aloud. */
    var voiceOn by mutableStateOf(false)
        private set
    private var currentId: String? = null
    private var lastAiError: String? = null

    /** Set by the feed screen so the VM can ask it to move to the next reel. */
    var advanceRequest by mutableStateOf(0)
        private set

    val librarySize: Int get() = repo.librarySize

    /** Where you are in the feed, kept while you visit other tabs. */
    var currentIndex by mutableIntStateOf(0)
        private set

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
        if (loading) return
        loading = true
        val gen = feedGeneration
        viewModelScope.launch {
            try {
                val batch = repo.next(6, settings, feed.map { it.id }.toSet())
                if (gen != feedGeneration) return@launch
                feed.addAll(batch.facts)
                offline = batch.offline
                val err = batch.aiError
                if (err != null && err != lastAiError) notice = "AI facts paused: $err"
                lastAiError = err
            } finally {
                if (gen == feedGeneration) loading = false
            }
        }
    }

    /** Called when a reel settles on screen. */
    fun onReelShown(index: Int) {
        val fact = feed.getOrNull(index) ?: return
        currentIndex = index
        currentId = fact.id
        store.markSeen(fact.id)
        if (voiceOn) {
            if (narrator.speakingId != fact.id) speak(fact)
        } else {
            narrator.stop()
        }
        if (feed.size - index <= 4) loadMore()
    }

    fun toggleVoice(current: Fact?) {
        voiceOn = !voiceOn
        if (voiceOn && current != null) {
            currentId = current.id
            speak(current)
        } else {
            narrator.stop()
        }
        if (voiceOn && narrator.available == false) {
            notice = "No English text-to-speech voice found. Install one in your phone's Text-to-speech settings."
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

    fun unsave(fact: Fact) {
        saved.removeAll { it.id == fact.id }
        persistSaved()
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
        if (feedChanged) rebuildFeed()
    }

    /** Start the feed over with the current settings. */
    fun rebuildFeed() {
        narrator.stop()
        lastAiError = null
        feedGeneration++
        currentIndex = 0
        feed.clear()
        viewModelScope.launch {
            repo.reset()
            loading = false
            loadMore()
        }
    }

    fun forgetSeen() {
        store.forgetSeen()
        notice = "History cleared. Reels you've seen can show up again."
    }

    override fun onCleared() {
        narrator.shutdown()
    }
}
