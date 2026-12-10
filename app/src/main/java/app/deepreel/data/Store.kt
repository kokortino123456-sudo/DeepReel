package app.deepreel.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import java.io.File

/** Everything DeepReel keeps on the phone: settings, saved reels and what you've already seen. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("deepreel", Context.MODE_PRIVATE)
    private val savedFile = File(context.filesDir, "saved.json")

    // ---------- Settings ----------

    fun loadSettings(): Settings {
        val d = Settings()
        return Settings(
            useWikipedia = prefs.getBoolean("useWikipedia", d.useWikipedia),
            useLibrary = prefs.getBoolean("useLibrary", d.useLibrary),
            useAi = prefs.getBoolean("useAi", d.useAi),
            topics = prefs.getStringSet("topics", emptySet()).orEmpty().filter { Topics.isValid(it) }.toSet(),
            provider = prefs.getString("provider", d.provider) ?: d.provider,
            geminiKey = prefs.getString("geminiKey", "") ?: "",
            geminiModel = prefs.getString("geminiModel", d.geminiModel) ?: d.geminiModel,
            openRouterKey = prefs.getString("openRouterKey", "") ?: "",
            openRouterModel = prefs.getString("openRouterModel", d.openRouterModel) ?: d.openRouterModel,
            claudeKey = prefs.getString("claudeKey", "") ?: "",
            claudeModel = prefs.getString("claudeModel", d.claudeModel) ?: d.claudeModel,
            speechRate = prefs.getFloat("speechRate", d.speechRate),
            autoAdvance = prefs.getBoolean("autoAdvance", d.autoAdvance),
        )
    }

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putBoolean("useWikipedia", s.useWikipedia)
            .putBoolean("useLibrary", s.useLibrary)
            .putBoolean("useAi", s.useAi)
            .putStringSet("topics", s.topics)
            .putString("provider", s.provider)
            .putString("geminiKey", s.geminiKey.trim())
            .putString("geminiModel", s.geminiModel.trim())
            .putString("openRouterKey", s.openRouterKey.trim())
            .putString("openRouterModel", s.openRouterModel.trim())
            .putString("claudeKey", s.claudeKey.trim())
            .putString("claudeModel", s.claudeModel.trim())
            .putFloat("speechRate", s.speechRate)
            .putBoolean("autoAdvance", s.autoAdvance)
            .apply()
    }

    // ---------- Seen reels (so the feed doesn't repeat itself) ----------

    private val seen: LinkedHashSet<String> by lazy {
        LinkedHashSet(prefs.getString("seen", "").orEmpty().split('\n').filter { it.isNotBlank() })
    }

    @Synchronized
    fun isSeen(id: String) = id in seen

    private val main = Handler(Looper.getMainLooper())
    private val writeSeen = Runnable { persistSeen() }

    @Synchronized
    fun markSeen(id: String) {
        if (!seen.add(id)) return
        while (seen.size > MAX_SEEN) seen.remove(seen.first())
        // The list can hold thousands of ids, so write it once things go quiet, not on every swipe.
        main.removeCallbacks(writeSeen)
        main.postDelayed(writeSeen, 2_000)
    }

    @Synchronized
    fun forgetSeen(prefix: String? = null) {
        if (prefix == null) seen.clear() else seen.removeAll { it.startsWith(prefix) }
        persistSeen()
    }

    @Synchronized
    fun forgetIds(ids: Collection<String>) {
        if (seen.removeAll(ids.toSet())) persistSeen()
    }

    /** Write any pending history now (called when the app goes to the background). */
    fun flush() {
        main.removeCallbacks(writeSeen)
        persistSeen()
    }

    @Synchronized
    private fun persistSeen() {
        prefs.edit().putString("seen", seen.joinToString("\n")).apply()
    }

    // ---------- First-run hint ----------

    var swipeHintSeen: Boolean
        get() = prefs.getBoolean("swipeHintSeen", false)
        set(v) { prefs.edit().putBoolean("swipeHintSeen", v).apply() }

    // ---------- Recent AI titles (fed back to the AI so it doesn't repeat itself) ----------

    fun recentAiTitles(): List<String> =
        prefs.getString("aiTitles", "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun addAiTitles(titles: List<String>) {
        val all = (recentAiTitles() + titles).takeLast(80)
        prefs.edit().putString("aiTitles", all.joinToString("\n")).apply()
    }

    // ---------- Saved reels ----------

    fun loadSaved(): List<Fact> = try {
        if (!savedFile.exists()) emptyList() else {
            val arr = JSONArray(savedFile.readText())
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { Fact.fromJson(it) } }
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun writeSaved(list: List<Fact>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        val tmp = File(savedFile.parentFile, "saved.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(savedFile)
    }

    companion object {
        private const val MAX_SEEN = 6000
    }
}
