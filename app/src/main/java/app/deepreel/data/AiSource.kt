package app.deepreel.data

import app.deepreel.ai.Ai
import app.deepreel.ai.AiException
import app.deepreel.ai.AiMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Facts written by an AI model on your own Gemini, OpenRouter or Claude key.
 * Each one names the Wikipedia article that backs it up; DeepReel looks that article up
 * for a photo and a "check it" link. AI can still be wrong, so these cards are always labelled.
 */
class AiSource(private val store: Store) {

    suspend fun fetch(settings: Settings, topics: List<Topic>, count: Int = 8): List<Fact> {
        val client = Ai.client(settings) ?: throw AiException(Ai.missingKeyMessage(settings))
        val ids = topics.map { it.id }
        val recent = store.recentAiTitles().takeLast(40)
        val prompt = buildString {
            append("Write $count new facts. Spread them across these topics: ")
            append(topics.joinToString(", ") { "${it.label} (${it.id})" })
            append(".\nEach fact needs:\n")
            append("- \"title\": a hook of at most 6 words\n")
            append("- \"fact\": ONE short sentence, at most 18 words\n")
            append("- \"topic\": one of ${ids.joinToString(", ")}\n")
            append("- \"wikipedia\": the exact title of the English Wikipedia article that best backs it up and is likely to have a photo at the top\n")
            if (recent.isNotEmpty()) {
                append("Don't repeat or closely rephrase any of these earlier facts: ")
                append(recent.joinToString("; "))
                append(".\n")
            }
            append("Reply with JSON only: {\"facts\":[{\"title\":\"...\",\"fact\":\"...\",\"topic\":\"...\",\"wikipedia\":\"...\"}]}")
        }
        val raw = client.complete(SYSTEM, listOf(AiMessage("user", prompt)), json = true, temperature = 1.0)
        val arr = parse(raw)

        data class Draft(val title: String, val text: String, val topic: String, val wiki: String?)
        val drafts = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("title").trim().trimEnd('.').ifBlank { return@mapNotNull null }
            val text = o.optString("fact").trim().ifBlank { return@mapNotNull null }
            val topic = o.optString("topic").trim().lowercase().takeIf { it in ids } ?: ids.random()
            Draft(title, text, topic, o.optString("wikipedia").trim().ifBlank { null })
        }
        if (drafts.isEmpty()) throw AiException("The AI didn't send back any facts. Try again.")
        store.addAiTitles(drafts.map { it.title })

        val pages = withContext(Dispatchers.IO) {
            runCatching { WikiImages.lookUp(drafts.mapNotNull { it.wiki }) }.getOrDefault(emptyMap())
        }
        return withContext(Dispatchers.IO) {
            drafts.mapNotNull { d ->
                val id = "ai:" + d.title.lowercase().filter { it.isLetterOrDigit() }.take(60)
                if (store.isSeen(id)) return@mapNotNull null
                val page = d.wiki?.let { pages[it] }
                // Every reel gets a picture: the named article's photo, else a search on the title.
                WikiImages.attach(
                    Fact(
                        id = id,
                        title = d.title,
                        text = d.text,
                        topic = d.topic,
                        origin = Origin.AI,
                        imageUrl = page?.image,
                        url = page?.url,
                        wiki = d.wiki,
                    )
                )
            }
        }
    }

    private fun parse(raw: String): JSONArray {
        val s = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return try {
            if (s.startsWith("[")) JSONArray(s) else {
                val start = s.indexOf('{')
                val end = s.lastIndexOf('}')
                JSONObject(s.substring(start, end + 1)).optJSONArray("facts") ?: JSONArray()
            }
        } catch (e: Exception) {
            throw AiException("The AI's answer couldn't be read. Try again.")
        }
    }

    companion object {
        private val SYSTEM = """
            You write facts for DeepReel, a vertical swipe feed like Reels, but for learning things.
            Rules:
            - Every fact must be true, well established and checkable on English Wikipedia. If you're not sure, leave it out.
            - Never invent numbers, quotes, studies or records. Round honestly with "about" or "roughly".
            - Skip popular myths (goldfish memory, the Great Wall seen from space, Napoleon being short, using 10% of the brain) unless the fact is that it's a myth.
            - Surprising and specific beats generic trivia. Keep it very short: one plain sentence.
            - Plain text only: no emoji, hashtags, markdown or exclamation marks.
            - Suitable for all ages.
        """.trimIndent()
    }
}
