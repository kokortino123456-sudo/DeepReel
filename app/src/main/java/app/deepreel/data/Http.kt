package app.deepreel.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Http {
    /** Wikimedia asks every app to identify itself with a User-Agent like this one. */
    const val USER_AGENT = "DeepReel/1.0 (Android fact-reels app; https://github.com/kokortino123456-sudo/DeepReel)"

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    /** GET a URL and return the body. Throws IOException on network trouble or a non-2xx answer. */
    fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Api-User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code for $url")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
