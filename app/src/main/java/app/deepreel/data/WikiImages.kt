package app.deepreel.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** A Wikipedia article's photo and link. */
data class WikiPage(val image: String?, val url: String?)

/**
 * Finds the picture that goes with a fact, so every reel has one.
 * First the named article (following redirects); if that has no photo, a Wikipedia search
 * for the fact's own title and the first result that has one.
 */
object WikiImages {
    private const val API = "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2"
    private const val PHOTO = "&prop=pageimages%7Cinfo&piprop=thumbnail&pithumbsize=1280&inprop=url"

    private val cache = ConcurrentHashMap<String, WikiPage>()
    private val none = WikiPage(null, null)

    /** Finds each named article (following redirects). Titles with no article are left out. */
    fun lookUp(titles: List<String>): Map<String, WikiPage> {
        val wanted = titles.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val todo = wanted.filter { !cache.containsKey(it) }.take(50)
        if (todo.isNotEmpty()) {
            val url = "$API&redirects=1$PHOTO&titles=" + Http.enc(todo.joinToString("|"))
            val q = JSONObject(Http.get(url)).optJSONObject("query")
            val normalized = q?.let { map(it, "normalized") }.orEmpty()
            val redirects = q?.let { map(it, "redirects") }.orEmpty()
            val pages = q?.optJSONArray("pages") ?: JSONArray()
            val byTitle = (0 until pages.length()).mapNotNull { pages.optJSONObject(it) }
                .filter { !it.optBoolean("missing", false) && !it.optBoolean("invalid", false) }
                .associateBy { it.optString("title") }
            for (t in todo) {
                var x = t
                normalized[x]?.let { x = it }
                redirects[x]?.let { x = it }
                cache[t] = byTitle[x]?.let(::page) ?: none
            }
        }
        return wanted.mapNotNull { t -> cache[t]?.takeIf { it !== none }?.let { t to it } }.toMap()
    }

    /** The best photo for a search phrase: the first search result that has one. */
    fun search(phrase: String): WikiPage? {
        val key = "?" + phrase.lowercase()
        cache[key]?.let { return it.takeIf { p -> p !== none } }
        val url = "$API$PHOTO&generator=search&gsrnamespace=0&gsrlimit=6&gsrsearch=" + Http.enc(phrase)
        val pages = JSONObject(Http.get(url)).optJSONObject("query")?.optJSONArray("pages") ?: JSONArray()
        val best = (0 until pages.length()).mapNotNull { pages.optJSONObject(it) }
            .filter { it.optJSONObject("thumbnail") != null }
            .minByOrNull { it.optInt("index", 99) }
            ?.let(::page)
        cache[key] = best ?: none
        return best
    }

    /** Gives the fact a photo if it hasn't got one. Never throws: no internet just means no photo. */
    fun attach(fact: Fact): Fact {
        if (fact.imageUrl != null) return fact
        val page = runCatching {
            fact.wiki?.let { w -> lookUp(listOf(w))[w]?.takeIf { it.image != null } }
                ?: search(fact.title)
        }.getOrNull() ?: return fact
        return fact.copy(imageUrl = page.image, url = fact.url ?: page.url)
    }

    private fun page(p: JSONObject) = WikiPage(
        image = p.optJSONObject("thumbnail")?.optString("source")?.ifBlank { null },
        url = p.optString("fullurl").ifBlank { null },
    )

    private fun map(q: JSONObject, key: String): Map<String, String> {
        val a = q.optJSONArray(key) ?: return emptyMap()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .associate { it.optString("from") to it.optString("to") }
    }
}
