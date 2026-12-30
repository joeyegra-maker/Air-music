package com.music.zenith.data.radio

import com.music.zenith.data.Http
import com.music.zenith.data.model.RadioShelf
import com.music.zenith.data.model.RadioShelfKind
import com.music.zenith.data.model.RadioStation
import com.music.zenith.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.Locale

/**
 * Live stations from radio-browser.info (free, no key).
 *
 * Only https streams are listed: release builds block cleartext traffic.
 */
object RadioBrowser {
    /** Marks a station URI so [com.music.zenith.playback.AudioCache] skips cache and chunking. */
    const val LIVE_FRAGMENT = "zenith-live"
    const val ID_PREFIX = "radio:"

    private const val USER_AGENT = "Zenith/1.0"
    private const val FETCH_LIMIT = 60
    private const val SHELF_SIZE = 14
    private val MIRRORS = listOf(
        "https://de1.api.radio-browser.info",
        "https://de2.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )
    private val GENRES = listOf("pop", "rock", "hip hop", "electronic", "jazz", "classical", "news")

    suspend fun loadShelves(): List<RadioShelf> = withContext(Dispatchers.IO) {
        coroutineScope {
            val base = "order=clickcount&reverse=true&hidebroken=true&limit=$FETCH_LIMIT"
            val top = async { fetch("/json/stations/search?$base") }
            val country = Locale.getDefault().country.takeIf { it.length == 2 }
            val local = country?.let { code -> async { fetch("/json/stations/search?$base&countrycode=$code") } }
            val genres = GENRES.map { tag ->
                tag to async { fetch("/json/stations/search?$base&tagExact=true&tag=${URLEncoder.encode(tag, "UTF-8")}") }
            }
            val editorial = async { RadioEditorial.load() }

            val seen = HashSet<String>()
            val shelves = ArrayList<RadioShelf>()
            fun add(title: String, kind: RadioShelfKind, raw: List<RadioStation>, minimum: Int) {
                val all = raw
                    .distinctBy { it.name.lowercase(Locale.ROOT) }
                    .sortedBy { it.artworkUrl == null }
                    .filter { seen.add(it.id) }
                val picked = all.take(SHELF_SIZE)
                if (picked.size >= minimum) shelves.add(RadioShelf(title, picked, kind, all))
            }
            add("", RadioShelfKind.TOP, top.await(), minimum = 1)
            local?.let { add("", RadioShelfKind.LOCAL, it.await(), minimum = 3) }
            genres.forEach { (tag, request) ->
                val title = tag.split(' ').joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
                add(title, RadioShelfKind.GENRE, request.await(), minimum = 3)
            }
            shelves.addAll(0, editorial.await())
            shelves
        }
    }

    fun songFor(station: RadioStation): Song = Song(
        videoId = ID_PREFIX + station.id,
        title = station.name,
        artist = listOf(station.genre, station.country)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifBlank { "Live radio" },
        thumbnailUrl = station.artworkUrl,
        localUri = station.streamUrl.substringBefore('#') + "#" + LIVE_FRAGMENT,
        radioName = station.name,
    )

    private fun fetch(path: String): List<RadioStation> {
        for (host in MIRRORS) {
            val request = Request.Builder()
                .url(host + path)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val body = runCatching {
                Http.client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) response.body?.string() else null
                }
            }.getOrNull() ?: continue
            val array = runCatching { JSONArray(body) }.getOrNull() ?: continue
            return parse(array)
        }
        return emptyList()
    }

    private fun parse(array: JSONArray): List<RadioStation> {
        val out = ArrayList<RadioStation>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val url = item.optString("url_resolved").ifBlank { item.optString("url") }
            val name = item.optString("name").trim()
            if (name.isEmpty() || !url.startsWith("https://")) continue
            out.add(
                RadioStation(
                    id = item.optString("stationuuid").ifBlank { url },
                    name = name,
                    streamUrl = url,
                    artworkUrl = item.optString("favicon").takeIf { it.startsWith("https://") },
                    country = item.optString("country").trim(),
                    genre = item.optString("tags").split(',').firstOrNull { it.isNotBlank() }?.trim().orEmpty(),
                    bitrate = item.optInt("bitrate"),
                ),
            )
        }
        return out
    }
}