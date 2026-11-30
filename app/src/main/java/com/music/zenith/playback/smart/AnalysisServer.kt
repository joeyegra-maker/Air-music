package com.music.zenith.playback.smart

import android.util.Log
import com.music.zenith.BuildConfig
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Client of the shared analysis cache (ZenithSignatures/analysis-api).
 *
 * Best effort in both directions: any failure answers null/false and the caller
 * carries on with its own analysis. Timeouts are short because [fetch] runs on
 * the analyzer's single worker thread, ahead of the work it is trying to save.
 */
internal object AnalysisServer {

    private const val TAG = "AnalysisServer"
    private const val CONNECT_TIMEOUT_MS = 2_500
    private const val READ_TIMEOUT_MS = 3_000
    private const val MAX_BYTES = 262_144

    private val baseUrl: String get() = BuildConfig.ANALYSIS_API_URL.trim().trimEnd('/')

    /** False when no server was configured at build time; every call is then skipped. */
    val enabled: Boolean get() = baseUrl.startsWith("https://")

    /** The stored analysis JSON for [videoId], or null when the server has none or is unreachable. */
    fun fetch(videoId: String, schema: Int): String? = runCatching {
        val connection = open(videoId, schema, "GET")
        try {
            when (val code = connection.responseCode) {
                200 -> readBounded(connection)
                404 -> null
                else -> {
                    Log.d(TAG, "fetch $videoId: HTTP $code")
                    null
                }
            }
        } finally {
            connection.disconnect()
        }
    }.onFailure { Log.d(TAG, "fetch $videoId failed: ${it.message}") }.getOrNull()

    /** Uploads [json] for [videoId]. True when the server accepted it. */
    fun upload(videoId: String, schema: Int, json: String, title: String? = null): Boolean = runCatching {
        val body = json.toByteArray(Charsets.UTF_8)
        if (body.size > MAX_BYTES) return@runCatching false
        val connection = open(videoId, schema, "PUT", title)
        try {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("x-api-key", BuildConfig.ANALYSIS_API_KEY)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            if (code !in 200..299) Log.d(TAG, "upload $videoId: HTTP $code")
            code in 200..299
        } finally {
            connection.disconnect()
        }
    }.onFailure { Log.d(TAG, "upload $videoId failed: ${it.message}") }.getOrDefault(false)

    private fun open(videoId: String, schema: Int, method: String, title: String? = null): HttpURLConnection {
        val id = URLEncoder.encode(videoId, "UTF-8")
        val label = title?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { "&title=" + URLEncoder.encode(it.take(200), "UTF-8") }
            .orEmpty()
        val connection = URL("$baseUrl/v1/analysis?vid=$id&schema=$schema$label").openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        return connection
    }

    private fun readBounded(connection: HttpURLConnection): String? {
        val out = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                if (out.size() > MAX_BYTES) return null
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }
}