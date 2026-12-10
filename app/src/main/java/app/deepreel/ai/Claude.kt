package app.deepreel.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Claude, through Anthropic's Messages API with your own key (platform.claude.com).
 * No SDK: HttpURLConnection and org.json, like the other providers.
 *
 * `temperature` is left out on purpose: newer Claude models only take their default, and the
 * default (1.0) is what DeepReel wants for varied facts anyway.
 */
class ClaudeClient(private val key: String, private val model: String) : AiClient {

    override suspend fun complete(system: String?, messages: List<AiMessage>, json: Boolean, temperature: Double): String =
        withContext(Dispatchers.IO) {
            val modelId = model.trim().ifBlank { Claude.DEFAULT_MODEL }
            val msgs = JSONArray()
            messages.forEach { m ->
                val role = if (m.role == "assistant") "assistant" else "user"
                if (m.imageJpegB64 == null) {
                    msgs.put(JSONObject().put("role", role).put("content", m.text))
                } else {
                    val parts = JSONArray()
                        .put(
                            JSONObject().put("type", "image").put(
                                "source",
                                JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", m.imageJpegB64),
                            )
                        )
                        .put(JSONObject().put("type", "text").put("text", m.text))
                    msgs.put(JSONObject().put("role", role).put("content", parts))
                }
            }
            val body = JSONObject()
                .put("model", modelId)
                .put("max_tokens", MAX_TOKENS)
                .put("messages", msgs)
            if (system != null) body.put("system", system)

            val (code, resp) = Claude.post(key, body.toString())
            if (code !in 200..299) throw AiException(Claude.friendlyError(code, resp, modelId))
            extract(resp)
        }

    private fun extract(resp: String): String {
        val root = try { JSONObject(resp) } catch (e: Exception) {
            throw AiException("Claude sent back something unreadable. Try again.")
        }
        val blocks = root.optJSONArray("content")
        val text = buildString {
            if (blocks != null) {
                for (i in 0 until blocks.length()) {
                    val b = blocks.optJSONObject(i) ?: continue
                    if (b.optString("type") == "text") append(b.optString("text", ""))
                }
            }
        }.trim()
        if (text.isEmpty()) {
            throw AiException(
                if (root.optString("stop_reason") == "refusal") "Claude declined to answer that. Try again."
                else "Claude returned an empty answer. Try again."
            )
        }
        return text
    }

    private companion object {
        /** Eight short facts are about 1,500 tokens; leave room so the JSON is never cut off. */
        const val MAX_TOKENS = 4096
    }
}

object Claude {
    const val DEFAULT_MODEL = "claude-haiku-5-5"
    private const val URL_MESSAGES = "https://api.anthropic.com/v1/messages"
    private const val VERSION = "2023-06-01"

    internal fun post(key: String, body: String): Pair<Int, String> {
        val conn = try {
            URL(URL_MESSAGES).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw AiException("Couldn't reach Claude. Check your internet connection.")
        }
        return try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 20_000
            conn.readTimeout = 120_000
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("x-api-key", key.trim())
            conn.setRequestProperty("anthropic-version", VERSION)
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            code to (stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: "")
        } catch (e: IOException) {
            throw AiException("Couldn't reach Claude. Check your internet connection.")
        } finally {
            conn.disconnect()
        }
    }

    /** Goes by the error's type and the HTTP code; the wording of Anthropic's own message can change. */
    fun friendlyError(code: Int, resp: String, model: String): String {
        val err = try { JSONObject(resp).optJSONObject("error") } catch (e: Exception) { null }
        val type = err?.optString("type").orEmpty()
        val msg = err?.optString("message").orEmpty()
        return when {
            code == 401 || type == "authentication_error" -> "That Claude API key isn't valid. Check it in Settings."
            code == 402 || type == "billing_error" ->
                "Your Claude API account is out of credit. Add some in the Anthropic Console."
            code == 403 || type == "permission_error" -> "This key isn't allowed to use that model."
            code == 404 || type == "not_found_error" ->
                "Model \"$model\" wasn't found. In Settings, set the model to ${DEFAULT_MODEL}."
            code == 429 || type == "rate_limit_error" -> "Claude's rate limit was hit. Wait a minute and try again."
            code == 529 || type == "overloaded_error" -> "Claude is busy right now. Try again in a moment."
            code >= 500 -> "Claude is having trouble right now. Try again in a moment."
            msg.isNotBlank() -> "Claude error: $msg"
            else -> "Claude error (HTTP $code)."
        }
    }
}
