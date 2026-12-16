package app.homeworkwidget.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder

/** Form POST with no proxy (the school network rejects proxied calls), 30 s timeouts. Not unit-tested: real network. */
object HttpPost {
    suspend fun post(url: String, form: Map<String, String>): Pair<Int, String> = withContext(Dispatchers.IO) {
        val body = form.entries.joinToString("&") { URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8") }
        val conn = URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 30_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            status to (stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "")
        } finally {
            conn.disconnect()
        }
    }
}
