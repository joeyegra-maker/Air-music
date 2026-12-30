package com.music.zenith.data.canvas

import com.music.zenith.data.DebugLog as Log
import com.music.zenith.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * An album's title logo, served by the same user-configured API as
 * [ArtistSignature] (`GET base/v1/albums?album=&artist=`).
 *
 * [imageUrl] is the served mirror URL when present, else the upstream URL.
 * [aspect] is width over height for sizing without decode.
 */
data class AlbumLogo(
    val imageUrl: String,
    val aspect: Float,
    /** Lowercased asset format (`svg`, `png`, ...); "" when unknown. */
    val format: String = "",
    /** A community upload: a pre-framed 16:9 canvas the uploader positioned. */
    val framed: Boolean = false,
    /** Manual button colour (opaque ARGB) set on the web; null means read it from the logo. */
    val accent: Int? = null,
    /** Manual page colour (opaque ARGB) set on the web. */
    val pageColor: Int? = null,
)

/**
 * Name-keyed album logo lookup: in-memory LRU, never throws, `null` for
 * "nothing known". The server already sorts [logos] best first.
 */
object AlbumLogoRepository {

    private const val TAG = "AlbumLogo"
    private const val CACHE_SIZE = 200
    private const val MISS_TTL_MS = 3 * 60 * 1000L
    private const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000
    private const val REFRESH_GAP_MS = 30 * 1000L
    private const val PERSIST_GAP_MS = 24L * 60 * 60 * 1000
    private val ACCENT_HEX = Regex("^#[0-9a-fA-F]{6}$")

    private val APP_KEY: String by lazy { com.music.zenith.ui.performance.FrameTuning.budget() }

    private class Entry(val logo: AlbumLogo?, val at: Long = System.currentTimeMillis()) {
        /** A found logo stays; an empty answer is only trusted for [MISS_TTL_MS]. */
        fun fresh(): Boolean = logo != null || System.currentTimeMillis() - at < MISS_TTL_MS
    }

    private val cache = object : LinkedHashMap<String, Entry>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) =
            size > CACHE_SIZE
    }

    /** Hasil cek ke API; [logo] null berarti API menjawab "tidak ada logo". */
    class Lookup(val logo: AlbumLogo?)

    @Volatile
    private var store: java.io.File? = null

    private val refreshedAt = HashMap<String, Long>()

    /** Memuat logo yang pernah ditemukan dari disk, supaya tampil tanpa menunggu API. */
    fun init(file: java.io.File) {
        store = file
        runCatching {
            if (!file.isFile) return@runCatching
            val root = JSONObject(file.readText())
            val now = System.currentTimeMillis()
            synchronized(cache) {
                for (key in root.keys()) {
                    val item = root.optJSONObject(key) ?: continue
                    val at = item.optLong("at")
                    if (now - at > MAX_AGE_MS) continue
                    val logo = storedLogo(item) ?: continue
                    cache[key] = Entry(logo, at)
                }
            }
        }
    }

    private fun persist() {
        val file = store ?: return
        runCatching {
            val root = JSONObject()
            synchronized(cache) {
                cache.forEach { (k, v) -> v.logo?.let { root.put(k, storeJson(v.at, it)) } }
            }
            val tmp = java.io.File(file.path + ".tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(file)
        }
    }

    private fun storedLogo(item: JSONObject): AlbumLogo? {
        val url = item.optString("url").takeIf { it.startsWith("http") } ?: return null
        return AlbumLogo(
            imageUrl = url,
            aspect = item.optDouble("aspect", 2.5).toFloat(),
            format = item.optString("format"),
            framed = item.optBoolean("framed"),
            accent = if (item.has("accent")) item.optInt("accent") else null,
            pageColor = if (item.has("pageColor")) item.optInt("pageColor") else null,
        )
    }

    private fun storeJson(at: Long, logo: AlbumLogo): JSONObject = JSONObject().apply {
        put("at", at)
        put("url", logo.imageUrl)
        put("aspect", logo.aspect.toDouble())
        put("format", logo.format)
        put("framed", logo.framed)
        logo.accent?.let { put("accent", it) }
        logo.pageColor?.let { put("pageColor", it) }
    }

    /**
     * Selalu bertanya ke API (tanpa memakai cache), dipanggil tiap halaman album dibuka
     * supaya logo yang diganti di web ikut berganti. Null berarti API gagal: logo cache
     * tetap dipakai. Pertanyaan yang sama dalam [REFRESH_GAP_MS] dan jawaban "tidak ada
     * logo" yang masih baru tidak diulang ke jaringan.
     */
    suspend fun refresh(album: String, artist: String, baseUrl: String?): Lookup? {
        if (baseUrl.isNullOrEmpty()) return null
        val key = cacheKey(album, artist, baseUrl) ?: return null
        val known = synchronized(cache) { cache[key] }?.takeIf { it.fresh() }
        val recent = synchronized(refreshedAt) { refreshedAt[key] }
            ?.let { System.currentTimeMillis() - it < REFRESH_GAP_MS } == true
        if (known != null && (known.logo == null || recent)) return Lookup(known.logo)

        val entry = withContext(Dispatchers.IO) {
            runCatching { lookup(album, artist, baseUrl) }
                .onFailure { Log.d(TAG, "refresh failed for $album: $it") }
                .getOrNull()
        } ?: return null
        synchronized(cache) { cache[key] = entry }
        synchronized(refreshedAt) { refreshedAt[key] = System.currentTimeMillis() }
        val worth = entry.logo != null || known?.logo != null
        if (worth && (known == null || known.logo != entry.logo || entry.at - known.at > PERSIST_GAP_MS)) {
            withContext(Dispatchers.IO) { persist() }
        }
        return Lookup(entry.logo)
    }

    fun cached(album: String, artist: String, baseUrl: String?): AlbumLogo? {
        if (baseUrl.isNullOrEmpty()) return null
        val key = cacheKey(album, artist, baseUrl) ?: return null
        return synchronized(cache) { cache[key] }?.takeIf { it.fresh() }?.logo
    }

    /** `true` once a lookup answered (even with nothing), so callers stop retrying. */
    fun settled(album: String, artist: String, baseUrl: String?): Boolean {
        if (baseUrl.isNullOrEmpty()) return false
        val key = cacheKey(album, artist, baseUrl) ?: return false
        return synchronized(cache) { cache[key]?.fresh() == true }
    }

    /** The best logo for [album], or null. Never throws. */
    suspend fun logoFor(album: String, artist: String, baseUrl: String?): AlbumLogo? {
        if (baseUrl.isNullOrEmpty()) return null
        val key = cacheKey(album, artist, baseUrl) ?: return null
        synchronized(cache) { cache[key] }?.takeIf { it.fresh() }?.let { return it.logo }

        val entry = withContext(Dispatchers.IO) {
            runCatching { lookup(album, artist, baseUrl) }
                .onFailure { Log.d(TAG, "lookup failed for $album: $it") }
                .getOrNull()
        } ?: return null
        Log.d(TAG, "settled for $album: ${entry.logo?.imageUrl}")
        synchronized(cache) { cache[key] = entry }
        return entry.logo
    }

    fun clear() {
        synchronized(cache) { cache.clear() }
        synchronized(refreshedAt) { refreshedAt.clear() }
        runCatching { store?.delete() }
    }

    private fun cacheKey(album: String, artist: String, baseUrl: String): String? {
        val name = album.normalized()
        if (name.isEmpty()) return null
        return "${ArtistSignatureRepository.normalizeBaseUrl(baseUrl)}\n$name\n${artist.normalized()}"
    }

    private fun lookup(album: String, artist: String, baseUrl: String): Entry? {
        val base = ArtistSignatureRepository.normalizeBaseUrl(baseUrl)
        if (!ArtistSignatureRepository.isValidBaseUrl(base)) return Entry(null)
        val url = "$base/v1/albums" +
            "?album=${URLEncoder.encode(album, "UTF-8")}" +
            "&artist=${URLEncoder.encode(artist, "UTF-8")}"
        val request = Request.Builder()
            .url(url)
            .header(com.music.zenith.ui.performance.FrameTuning.channel(), APP_KEY)
            .get()
            .build()
        val body = Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string()
        } ?: return null
        // Isi yang bukan JSON (halaman error, dll.) bukan jawaban "tidak ada logo".
        if (runCatching { JSONObject(body) }.isFailure) return null
        return Entry(parse(body))
    }

    internal fun parse(body: String): AlbumLogo? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val logos = root.optJSONArray("logos") ?: return null
        for (i in 0 until logos.length()) {
            val item = logos.optJSONObject(i) ?: continue
            val asset = item.optJSONObject("asset")
            val url = asset?.optString("url")?.takeIf { it.startsWith("http") }
                ?: item.optString("url").takeIf { it.startsWith("http") }
                ?: continue
            val w = item.optInt("width").takeIf { it > 0 } ?: asset?.optInt("width")?.takeIf { it > 0 }
            val h = item.optInt("height").takeIf { it > 0 } ?: asset?.optInt("height")?.takeIf { it > 0 }
            val aspect = if (w != null && h != null && h > 0) w.toFloat() / h else 2.5f
            val format = (asset?.optString("format").orEmpty().ifBlank { item.optString("format") })
                .lowercase(Locale.ROOT)
                .ifBlank { url.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT) }
            val framed = item.optJSONObject("license")?.optString("name") == "Community upload"
            val accent = item.optString("accent").takeIf { ACCENT_HEX.matches(it) }
                ?.let { (0xFF000000L or it.substring(1).toLong(16)).toInt() }
            val pageColor = item.optString("pageColor").takeIf { ACCENT_HEX.matches(it) }
                ?.let { (0xFF000000L or it.substring(1).toLong(16)).toInt() }
            return AlbumLogo(imageUrl = url, aspect = aspect, format = format, framed = framed, accent = accent, pageColor = pageColor)
        }
        return null
    }

    private fun String.normalized(): String =
        java.text.Normalizer.normalize(lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .filter { it.isLetterOrDigit() }
}