package app.deepreel.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Live facts from English Wikipedia.
 *
 * It picks articles Wikipedia's editors rated Good or Featured (the best-checked ~7% of the
 * encyclopedia) in one of your topics, at a random spot in the list, and turns each article's
 * opening into a reel. If that search finds nothing it widens to any article in the topic,
 * then to any random article. "On this day" events are mixed in when History is in your feed.
 */
class WikipediaSource(private val store: Store) {

    private val hitCounts = ConcurrentHashMap<String, Int>()
    private var onThisDayKey: String? = null
    private val onThisDay = ArrayDeque<Fact>()

    /** One batch of fresh facts. Throws IOException when Wikipedia can't be reached. */
    fun fetch(topics: List<Topic>): List<Fact> {
        val topic = topics.random()
        val facts = fetchTopic(topic).toMutableList()
        if (topics.any { it.id == "history" }) {
            runCatching { loadOnThisDay() }
            synchronized(onThisDay) { onThisDay.removeFirstOrNull() }?.let { facts.add(Random.nextInt(facts.size + 1), it) }
        }
        return facts
    }

    private fun fetchTopic(topic: Topic): List<Fact> {
        val queries = topic.queries()
        for ((i, q) in queries.withIndex()) {
            val total = hitCounts[q] ?: count(q).also { hitCounts[q] = it }
            // A narrow search with only a handful of hits would keep showing the same few
            // articles, so widen instead (the last query takes whatever it finds).
            if (total <= 0 || (total < MIN_HITS && i < queries.lastIndex)) continue
            // Wikipedia's search only lets you page through its first 10,000 hits.
            val last = minOf(total, 10_000) - BATCH
            val offset = if (last <= 0) 0 else Random.nextInt(last + 1)
            val facts = searchBatch(q, offset, topic.id)
            if (facts.isNotEmpty()) return facts
        }
        return randomBatch(topic.id)
    }

    private fun count(query: String): Int {
        val url = API + "&list=search&srnamespace=0&srlimit=1&srinfo=totalhits&srprop=&srsearch=" + Http.enc(query)
        return JSONObject(Http.get(url)).optJSONObject("query")?.optJSONObject("searchinfo")?.optInt("totalhits", 0) ?: 0
    }

    private fun searchBatch(query: String, offset: Int, topicId: String): List<Fact> {
        val url = API + PAGE_PROPS +
            "&generator=search&gsrnamespace=0&gsrlimit=$BATCH&gsroffset=$offset&gsrsearch=" + Http.enc(query)
        return parsePages(JSONObject(Http.get(url)), topicId)
    }

    private fun randomBatch(topicId: String): List<Fact> {
        val url = API + PAGE_PROPS + "&generator=random&grnnamespace=0&grnlimit=$BATCH"
        return parsePages(JSONObject(Http.get(url)), topicId)
    }

    private fun parsePages(root: JSONObject, topicId: String): List<Fact> {
        val pages = root.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        val facts = (0 until pages.length())
            .mapNotNull { pages.optJSONObject(it) }
            .mapNotNull { p -> pageToFact(p, topicId) }
        // Reels are about the picture: only articles with a photo make it.
        return facts.filter { it.imageUrl != null }.shuffled()
    }

    private fun pageToFact(p: JSONObject, topicId: String): Fact? {
        val pageId = p.optLong("pageid", 0L).takeIf { it > 0 } ?: return null
        val id = "wiki:$pageId"
        if (store.isSeen(id)) return null
        val title = p.optString("title").ifBlank { return null }
        if (title.startsWith("List of") || title.startsWith("Lists of") || title.contains("(disambiguation)")) return null
        val extract = TextTidy.clean(p.optString("extract"))
        if (extract.length < 80 || extract.contains("may refer to")) return null
        val (short, more) = TextTidy.shorten(extract)
        val image = p.optJSONObject("thumbnail")?.optString("source")?.ifBlank { null }
        return Fact(
            id = id,
            title = title,
            text = short,
            more = more,
            topic = topicId,
            origin = Origin.WIKIPEDIA,
            imageUrl = image,
            url = p.optString("fullurl").ifBlank { articleUrl(title) },
        )
    }

    // ---------- On this day ----------

    private fun loadOnThisDay() {
        val today = LocalDate.now()
        val mm = "%02d".format(today.monthValue)
        val dd = "%02d".format(today.dayOfMonth)
        val key = "$mm/$dd"
        if (onThisDayKey == key) return
        val root = JSONObject(Http.get("$REST/feed/onthisday/selected/$key"))
        val events = root.optJSONArray("selected") ?: JSONArray()
        val dayName = today.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + today.dayOfMonth
        val facts = (0 until events.length()).mapNotNull { i ->
            val e = events.optJSONObject(i) ?: return@mapNotNull null
            val year = e.optInt("year", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE } ?: return@mapNotNull null
            var text = TextTidy.clean(e.optString("text"))
            if (text.length < 20) return@mapNotNull null
            if (!text.endsWith('.') && !text.endsWith('!') && !text.endsWith('?')) text += "."
            text = text.replaceFirstChar { it.uppercase() }
            val id = "otd:$mm$dd:$year:${text.hashCode()}"
            val (shortText, moreText) = TextTidy.shorten(text)
            if (store.isSeen(id)) return@mapNotNull null
            val pages = e.optJSONArray("pages") ?: JSONArray()
            val pageList = (0 until pages.length()).mapNotNull { pages.optJSONObject(it) }
            val withImage = pageList.firstOrNull { it.optJSONObject("thumbnail") != null } ?: return@mapNotNull null
            val main = pageList.firstOrNull()
            Fact(
                id = id,
                title = if (year < 0) "${-year} BC" else year.toString(),
                text = shortText,
                more = moreText,
                topic = "history",
                origin = Origin.WIKIPEDIA,
                imageUrl = bestImage(withImage),
                url = main?.optJSONObject("content_urls")?.optJSONObject("mobile")?.optString("page")?.ifBlank { null }
                    ?: main?.optString("title")?.ifBlank { null }?.let { articleUrl(it) },
                kicker = "On this day · $dayName",
            )
        }.shuffled()
        synchronized(onThisDay) {
            onThisDay.clear()
            onThisDay.addAll(facts)
        }
        onThisDayKey = key
    }

    /** The REST feed only gives 320px thumbnails, which look blurry full-screen; ask for a bigger one. */
    private fun bestImage(page: JSONObject): String? {
        val thumb = page.optJSONObject("thumbnail")?.optString("source")?.ifBlank { null } ?: return null
        val orig = page.optJSONObject("originalimage")
        val origSrc = orig?.optString("source").orEmpty()
        val origWidth = orig?.optInt("width", 0) ?: 0
        val raster = origSrc.substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif")
        if (raster && origWidth in 1..1600) return origSrc
        if (!thumb.contains(Regex("/\\d+px-"))) return thumb
        return thumb.replaceFirst(Regex("/\\d+px-"), "/1280px-")
    }

    private fun articleUrl(title: String) =
        "https://en.wikipedia.org/wiki/" + Http.enc(title.replace(' ', '_')).replace("%2F", "/")

    companion object {
        private const val BATCH = 8
        private const val MIN_HITS = 30
        private const val API = "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2"
        private const val REST = "https://en.wikipedia.org/api/rest_v1"
        private const val PAGE_PROPS = "&redirects=1&prop=extracts%7Cpageimages%7Cinfo" +
            "&exintro=1&explaintext=1&exsentences=4&exlimit=max" +
            "&piprop=thumbnail&pithumbsize=1280&inprop=url"
    }
}

/** Turns Wikipedia's article openings into something that reads (and sounds) good on a card. */
object TextTidy {
    // Pronunciations, transliterations and birth notes: "(/ˈθɪŋ/ THING; born 1950)"
    private val parens = Regex("\\s*\\((?:[^()]|\\([^()]*\\))*\\)")
    private val noise = Regex("[/ˈˌ;:ⓘ]|listen|pronounc|\\bborn\\b|\\bIPA\\b|\\blit\\.")
    // Don't end a sentence at "St.", "Dr.", "U.S." or "c."
    private val abbrevEnd = Regex(
        "(?:\\b(?:St|Mt|Mr|Mrs|Ms|Dr|Jr|Sr|Ft|No|Vol|Gen|Col|Lt|Capt|Gov|Sen|Rep|Inc|Co|Ltd|vs|etc|approx|ca|c|e\\.g|i\\.e)|\\b[A-Z])\\.$"
    )
    private val sentenceBreak = Regex("(?<=[.!?])\\s+(?=[A-Z0-9\"“‘(])")

    fun clean(raw: String): String {
        var s = raw.replace(Regex("\\s+"), " ").trim()
        s = parens.replace(s) { m -> if (noise.containsMatchIn(m.value) || m.value.length > 90) "" else m.value }
        s = s.replace(Regex("\\(\\s*\\)"), "")   // what's left when a pronunciation was removed: "carborundum ()"
            .replace(Regex("\\s+([,.;:!?])"), "$1")
            .replace(Regex(",\\s*,"), ",")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        return s
    }

    fun sentences(s: String): List<String> {
        val out = mutableListOf<String>()
        for (piece in s.split(sentenceBreak)) {
            val last = out.lastOrNull()
            if (last != null && abbrevEnd.containsMatchIn(last)) out[out.lastIndex] = "$last $piece" else out += piece
        }
        return out.filter { it.isNotBlank() }
    }

    /** One short line for the card (about 150 characters) and the full opening for "more", if longer. */
    fun shorten(s: String, max: Int = 150): Pair<String, String?> {
        val parts = sentences(s)
        var short = parts.firstOrNull() ?: s
        // A very short first sentence has room for the next one.
        if (short.length < 70 && parts.size > 1 && short.length + 1 + parts[1].length <= max) short += " " + parts[1]
        if (short.length > max + 30) {
            val cut = short.lastIndexOf(' ', max - 10).takeIf { it > 60 } ?: max
            short = short.substring(0, cut).trimEnd(',', ';', ':', ' ') + "…"
        }
        val more = s.takeIf { it.length > short.length + 20 }
        return short to more
    }
}
