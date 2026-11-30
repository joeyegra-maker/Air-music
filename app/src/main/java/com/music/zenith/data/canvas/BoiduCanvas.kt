package com.music.zenith.data.canvas

import com.music.zenith.data.DebugLog as Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Spotify Canvas lewat artwork.boidu.dev: server mereka yang mencari lagunya
 * dan mengambil klip 9:16 dari Spotify, jadi app tidak butuh cookie sesi
 * Spotify seperti [SpotifyCanvas]. Pencocokan lagu sudah dilakukan di server,
 * dan klipnya langsung berupa MP4 yang bisa diputar dari client.
 *
 * Respons: `{ trackId, videoUrl }`, `videoUrl: null` bila lagu ada tapi tanpa
 * canvas, atau `{ error }` bila lagu tidak ketemu. Ketiganya berarti "tidak ada".
 */
object BoiduCanvas {

    private const val TAG = "BoiduCanvas"
    private const val ENDPOINT = "https://artwork.boidu.dev/canvas"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun search(title: String, artist: String, album: String?): CanvasArtwork? {
        val url = ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("s", title)
            .addQueryParameter("a", artist)
            .apply { if (!album.isNullOrBlank()) addQueryParameter("al", album) }
            .build()
            .toString()

        val body = canvasGet(url) ?: return null
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val videoUrl = root["videoUrl"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("https://") }
            ?: return null

        Log.d(TAG, "canvas for '$title' by '$artist'")
        return CanvasArtwork(
            url = videoUrl,
            source = CanvasSource.SPOTIFY,
        )
    }

    /** Boidu hanya punya canvas per lagu, tidak per album. */
    @Suppress("UNUSED_PARAMETER")
    fun searchAlbum(album: String, artist: String): CanvasArtwork? = null
}