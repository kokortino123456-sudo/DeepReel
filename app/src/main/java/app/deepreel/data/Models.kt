package app.deepreel.data

import org.json.JSONObject

/** Where a fact came from. Shown on every card so you always know how much to trust it. */
enum class Origin(val label: String) {
    WIKIPEDIA("Wikipedia"),
    LIBRARY("DeepReel library"),
    AI("AI-written"),
}

/** One reel. */
data class Fact(
    val id: String,
    val title: String,
    /** The short version shown on the card and read aloud. */
    val text: String,
    val topic: String,
    val origin: Origin,
    /** A longer version shown when you tap the text (Wikipedia only). */
    val more: String? = null,
    val imageUrl: String? = null,
    /** Where to read more. */
    val url: String? = null,
    /** Small line above the title, e.g. "On this day · 1969". */
    val kicker: String? = null,
    /** Title of the Wikipedia article whose photo goes with this fact (not saved: the photo URL is). */
    val wiki: String? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("text", text)
        .put("topic", topic)
        .put("origin", origin.name)
        .putOpt("more", more)
        .putOpt("imageUrl", imageUrl)
        .putOpt("url", url)
        .putOpt("kicker", kicker)

    /** A link that always works: the source page, or a Wikipedia search for the title. */
    fun lookUpUrl(): String = url ?: (
        "https://en.wikipedia.org/wiki/Special:Search?search=" +
            java.net.URLEncoder.encode(title, "UTF-8")
        )

    companion object {
        fun fromJson(o: JSONObject): Fact? {
            val id = o.optString("id").ifBlank { return null }
            return Fact(
                id = id,
                title = o.optString("title"),
                text = o.optString("text"),
                topic = o.optString("topic", "science"),
                origin = runCatching { Origin.valueOf(o.optString("origin")) }.getOrDefault(Origin.LIBRARY),
                more = o.optString("more").ifBlank { null },
                imageUrl = o.optString("imageUrl").ifBlank { null },
                url = o.optString("url").ifBlank { null },
                kicker = o.optString("kicker").ifBlank { null },
            )
        }
    }
}

/**
 * A topic you can follow. [wiki] is the value for Wikipedia's articletopic: search keyword
 * (several are joined with |, meaning "any of these"). [and], when set, narrows it further:
 * the article must also match one of those keywords (Military tech = military AND technology).
 * [group] puts several topics under one heading in Settings.
 */
data class Topic(
    val id: String,
    val label: String,
    val wiki: String,
    val group: String? = null,
    val and: String? = null,
) {
    /** Wikipedia searches to try, best first: the narrowest query, then wider ones. */
    fun queries(): List<String> {
        val narrow = "articletopic:$wiki" + (and?.let { " articletopic:$it" } ?: "")
        val good = " incategory:Good_articles|Featured_articles"
        val wide = "articletopic:$wiki"
        return listOf(narrow + good, narrow, wide + good, wide).distinct()
    }
}

object Topics {
    const val TECH = "Technology"

    val all = listOf(
        Topic("space", "Space", "space"),
        Topic("nature", "Nature & animals", "biology"),
        Topic("history", "History", "history"),
        Topic("science", "Science", "physics|chemistry"),
        Topic("earth", "Earth & places", "earth-and-environment|geographical"),
        Topic("body", "Human body", "medicine-and-health"),
        Topic("food", "Food & drink", "food-and-drink"),
        Topic("culture", "Art & culture", "visual-arts|architecture|music|literature"),
        Topic("math", "Math", "mathematics"),
        // Technology is split into sections you can pick one by one.
        Topic("tech-mil", "Military tech", "military-and-warfare", TECH, and = "technology|engineering|transportation"),
        Topic("tech-it", "IT & software", "computing|software", TECH),
        Topic("tech-med", "Medical tech", "medicine-and-health", TECH, and = "technology|engineering"),
        Topic("tech-eng", "Engineering & development", "engineering", TECH),
        Topic("tech-other", "Other tech", "technology", TECH),
    )
    private val byId = all.associateBy { it.id }

    /** Topics that were saved with the old single Technology topic (reels you saved, a topic pick). */
    private const val LEGACY_TECH = "tech"
    private val legacyTech = Topic(LEGACY_TECH, TECH, "technology|computing|engineering")
    private val techIds = all.filter { it.group == TECH }.map { it.id }

    fun get(id: String): Topic = byId[id] ?: if (id == LEGACY_TECH) legacyTech else all.first { it.id == "science" }
    fun isValid(id: String) = id in byId

    /** Topics that have a heading in Settings, in order. */
    val groups: List<Pair<String, List<Topic>>> =
        all.filter { it.group != null }.groupBy { it.group!! }.toList()

    /** Picks saved by an older version: Technology becomes all of its sections. */
    fun migrate(saved: Set<String>): Set<String> =
        saved.flatMap { if (it == LEGACY_TECH) techIds else listOf(it) }.filter { isValid(it) }.toSet()

    /** The topics to draw from: the ones you picked, or all of them when you picked none. */
    fun active(selected: Set<String>): List<Topic> =
        all.filter { it.id in selected }.ifEmpty { all }
}

data class Settings(
    val useWikipedia: Boolean = true,
    val useLibrary: Boolean = true,
    val useAi: Boolean = true,
    val topics: Set<String> = emptySet(),
    val provider: String = "gemini",
    val geminiKey: String = "",
    val geminiModel: String = "gemini-flash-latest",
    val openRouterKey: String = "",
    val openRouterModel: String = "openrouter/free",
    val claudeKey: String = "",
    val claudeModel: String = "claude-haiku-5-5",
    val speechRate: Float = 1.0f,
    val autoAdvance: Boolean = false,
) {
    /** The API key saved for a provider ("gemini", "openrouter" or "claude"). */
    fun keyFor(p: String): String = when (p) {
        "openrouter" -> openRouterKey
        "claude" -> claudeKey
        else -> geminiKey
    }

    fun modelFor(p: String): String = when (p) {
        "openrouter" -> openRouterModel
        "claude" -> claudeModel
        else -> geminiModel
    }

    /** A copy with that provider's key and model replaced. */
    fun withKey(p: String, key: String, model: String): Settings = when (p) {
        "openrouter" -> copy(openRouterKey = key, openRouterModel = model)
        "claude" -> copy(claudeKey = key, claudeModel = model)
        else -> copy(geminiKey = key, geminiModel = model)
    }

    val aiKey: String get() = keyFor(provider)
    val aiReady: Boolean get() = useAi && aiKey.isNotBlank()
}
