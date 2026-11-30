package com.music.zenith.data.canvas

import com.music.zenith.data.DebugLog as Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Artwork animasi Apple Music lewat artwork.m8tec.top: server mereka yang
 * mencari album di Apple Music lalu mengembalikan playlist HLS (.m3u8) versi
 * square (`url`) dan tall (`url_tall`, 3:4). Berguna sebagai cadangan saat
 * [AppleMusicCanvas] kena rate limit karena token Apple-nya.
 *
 * Servernya mencari per album, jadi artist dan album wajib ada. Pencarian
 * mereka fuzzy (edisi Deluxe bisa mengganti yang biasa), maka jawabannya tetap
 * dicek ulang di [sameRelease] sebelum dipakai. 404 (tidak ada artwork) dan
 * 429 sama-sama dianggap "tidak ada" oleh [canvasGet].
 */
object M8tecCanvas {

    private const val TAG = "M8tecCanvas"
    private const val ENDPOINT = "https://artwork.m8tec.top/api/v1/artwork/search"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun search(title: String, artist: String, album: String?): CanvasArtwork? {
        if (album.isNullOrBlank()) return null
        return lookup(artist = artist, album = album, title = title)
    }

    fun searchAlbum(album: String, artist: String): CanvasArtwork? =
        lookup(artist = artist, album = album, title = null)

    private fun lookup(artist: String, album: String, title: String?): CanvasArtwork? {
        val url = ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("artist", artist)
            .addQueryParameter("album", album)
            .apply { if (!title.isNullOrBlank()) addQueryParameter("title", title) }
            .build()
            .toString()

        val body = canvasGet(url) ?: return null
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null

        val square = link(root, "url")
        val tall = link(root, "url_tall")
        val clip = square ?: tall ?: return null

        val gotArtist = root["artist"]?.jsonPrimitive?.contentOrNull
        val gotAlbum = root["album"]?.jsonPrimitive?.contentOrNull
        if (!sameRelease(gotArtist, gotAlbum, artist, album)) {
            Log.d(TAG, "rejected '$gotAlbum' by '$gotArtist' for '$album' by '$artist'")
            return null
        }

        Log.d(TAG, "animated artwork for '$gotAlbum' by '$gotArtist'")
        return CanvasArtwork(
            url = clip,
            portraitUrl = tall?.takeIf { it != clip },
            source = CanvasSource.APPLE,
        )
    }

    private fun link(root: JsonObject, key: String): String? =
        root[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("https://") }

    /**
     * Album saling mengandung (edisi Deluxe tetap lolos) dan artis album
     * cocok dengan salah satu artis yang diminta. Sisi yang kosong tidak
     * ikut menolak.
     */
    private fun sameRelease(
        gotArtist: String?,
        gotAlbum: String?,
        wantArtist: String,
        wantAlbum: String,
    ): Boolean {
        val album = gotAlbum?.normalizeForMatch().orEmpty()
        val wantedAlbum = wantAlbum.normalizeForMatch()
        val albumOk = album.isBlank() || wantedAlbum.isBlank() ||
            album.contains(wantedAlbum) || wantedAlbum.contains(album)

        val credited = gotArtist?.normalizeForMatch().orEmpty()
        val wanted = splitArtists(wantArtist)
        val artistOk = credited.isBlank() || wanted.isEmpty() ||
            wanted.any { credited.contains(it) || it.contains(credited) }

        return albumOk && artistOk
    }
}