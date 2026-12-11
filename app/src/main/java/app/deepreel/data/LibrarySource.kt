package app.deepreel.data

import android.content.Context
import org.json.JSONArray

/** The offline fact library bundled in assets/facts.json. Works with no internet at all. */
class LibrarySource(context: Context, private val store: Store) {

    private val all: List<Fact> by lazy {
        val arr = JSONArray(context.assets.open("facts.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("t").ifBlank { return@mapNotNull null }
            Fact(
                // Keyed by title so edits to the list never shift which facts count as seen.
                id = "lib:" + title.lowercase().filter { it.isLetterOrDigit() },
                title = title,
                text = o.optString("f"),
                topic = o.optString("c", "science"),
                origin = Origin.LIBRARY,
                wiki = o.optString("w").ifBlank { null },
            )
        }
    }

    val size: Int get() = all.size

    /** Up to [count] unseen facts in your topics. When you've seen them all, it starts over. */
    fun fetch(topics: List<Topic>, count: Int, exclude: Set<String>): List<Fact> {
        val ids = topics.map { it.id }.toSet()
        val pool = all.filter { it.topic in ids && it.id !in exclude }
        var fresh = pool.filter { !store.isSeen(it.id) }
        if (fresh.isEmpty() && pool.isNotEmpty()) {
            store.forgetIds(pool.map { it.id })
            fresh = pool
        }
        return fresh.shuffled().take(count)
    }
}
