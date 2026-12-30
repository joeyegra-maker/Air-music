package com.music.zenith.data.canvas

import com.music.zenith.data.DebugLog as Log
import com.music.zenith.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * A handwritten signature image for an artist, served by a user-configured
 * artist-signature API (see https://github.com/itsmeadarsh2008/artist-signature).
 *
 * Secondary to [AppleArtistArt.logoUrl]: Apple's title logo is typeset artwork
 * for the artist's name, while this is ink — a panoramic strip that reads best
 * small and centered rather than as a name replacement. Null when the provider
 * is unconfigured, the artist has no signature, or the name is ambiguous
 * (the API returns `matches[]` instead of guessing).
 *
 * [imageUrl] is the served mirror URL when present, else the upstream
 * `original_url`. [aspect] is width over height for sizing without decode.
 */
data class ArtistSignature(
    val imageUrl: String,
    val aspect: Float,
    /** Lowercased asset format (`svg`, `png`, …); "" when unknown. */
    val format: String = "",
    /** Apple Music style logo upload: a pre-framed 16:9 canvas, drawn like an album logo, no "Signed by". */
    val framed: Boolean = false,
    /** Manual button colour (opaque ARGB) set on the web; null means none. */
    val accent: Int? = null,
    /** Manual page colour (opaque ARGB) set on the web; null means take it from the artwork. */
    val pageColor: Int? = null,
    /** For an Apple Music style logo: the artist's regular signature, shown in About instead. */
    val companion: ArtistSignature? = null,
)

/**
 * Name-keyed lookup against a custom base URL, mirroring
 * [AppleArtistArtRepository]'s contract: in-memory LRU, never throws,
 * `null` for "nothing known" (never looked up and known-to-have-nothing
 * read the same to a caller deciding what to draw first).
 */
object ArtistSignatureRepository {

    private const val TAG = "ArtistSignature"
    private const val CACHE_SIZE = 200
    private const val MISS_TTL_MS = 3 * 60 * 1000L
    private const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000
    private const val REFRESH_GAP_MS = 30 * 1000L
    private const val PERSIST_GAP_MS = 24L * 60 * 60 * 1000
    const val MAX_BASE_URL_LENGTH = 500
    private val ACCENT_HEX = Regex("^#[0-9a-fA-F]{6}$")

    /** Rebuilt at runtime; must match the APP_KEY secret on the signature Worker. */
    private val APP_KEY: String by lazy { com.music.zenith.ui.performance.FrameTuning.budget() }

    private class Entry(val signature: ArtistSignature?, val at: Long = System.currentTimeMillis()) {
        /** A found signature stays; an empty answer is only trusted for [MISS_TTL_MS]. */
        fun fresh(): Boolean = signature != null || System.currentTimeMillis() - at < MISS_TTL_MS
    }

    private val cache = object : LinkedHashMap<String, Entry>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) =
            size > CACHE_SIZE
    }

    /** Hasil cek ke API; [signature] null berarti API menjawab "tidak ada". */
    class Lookup(val signature: ArtistSignature?)

    @Volatile
    private var store: java.io.File? = null

    private val refreshedAt = HashMap<String, Long>()

    /** Memuat signature yang pernah ditemukan dari disk, supaya tampil tanpa menunggu API. */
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
                    val signature = storedSignature(item) ?: continue
                    cache[key] = Entry(signature, at)
                }
            }
        }
    }

    private fun persist() {
        val file = store ?: return
        runCatching {
            val root = JSONObject()
            synchronized(cache) {
                cache.forEach { (k, v) ->
                    v.signature?.let { root.put(k, storeJson(it).put("at", v.at)) }
                }
            }
            val tmp = java.io.File(file.path + ".tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(file)
        }
    }

    private fun storedSignature(item: JSONObject): ArtistSignature? {
        val url = item.optString("url").takeIf { it.startsWith("http") } ?: return null
        return ArtistSignature(
            imageUrl = url,
            aspect = item.optDouble("aspect", 1.0).toFloat(),
            format = item.optString("format"),
            framed = item.optBoolean("framed"),
            accent = if (item.has("accent")) item.optInt("accent") else null,
            pageColor = if (item.has("pageColor")) item.optInt("pageColor") else null,
            companion = item.optJSONObject("companion")?.let { storedSignature(it) },
        )
    }

    private fun storeJson(signature: ArtistSignature): JSONObject = JSONObject().apply {
        put("url", signature.imageUrl)
        put("aspect", signature.aspect.toDouble())
        put("format", signature.format)
        put("framed", signature.framed)
        signature.accent?.let { put("accent", it) }
        signature.pageColor?.let { put("pageColor", it) }
        signature.companion?.let { put("companion", storeJson(it)) }
    }

    /**
     * Selalu bertanya ke API (tanpa memakai cache), dipanggil tiap halaman artis dibuka
     * supaya signature yang diganti di web ikut berganti. Null berarti API gagal: cache
     * tetap dipakai. Pertanyaan yang sama dalam [REFRESH_GAP_MS] dan jawaban "tidak ada"
     * yang masih baru tidak diulang ke jaringan. [updates] hanya berdetak bila hasilnya berubah.
     */
    suspend fun refresh(artistName: String, baseUrl: String?): Lookup? {
        if (baseUrl.isNullOrEmpty()) return null
        val key = cacheKey(artistName, baseUrl) ?: return null
        val known = synchronized(cache) { cache[key] }?.takeIf { it.fresh() }
        val recent = synchronized(refreshedAt) { refreshedAt[key] }
            ?.let { System.currentTimeMillis() - it < REFRESH_GAP_MS } == true
        if (known != null && (known.signature == null || recent)) return Lookup(known.signature)

        val entry = withContext(Dispatchers.IO) {
            runCatching { lookup(artistName, baseUrl) }
                .onFailure { Log.d(TAG, "refresh failed for $artistName: $it") }
                .getOrNull()
        } ?: return null
        synchronized(cache) { cache[key] = entry }
        synchronized(refreshedAt) { refreshedAt[key] = System.currentTimeMillis() }
        val changed = known?.signature != entry.signature
        val worth = entry.signature != null || known?.signature != null
        if (worth && (known == null || changed || entry.at - known.at > PERSIST_GAP_MS)) {
            withContext(Dispatchers.IO) { persist() }
        }
        if (changed) _updates.value++
        return Lookup(entry.signature)
    }

    private val _updates = MutableStateFlow(0)

    /** Ticks whenever a lookup settles, so headers re-read [cached]. */
    val updates: StateFlow<Int> = _updates

    /** Trimmed base without trailing slash, or "" when blank. */
    fun normalizeBaseUrl(raw: String): String =
        raw.trim().trimEnd('/').take(MAX_BASE_URL_LENGTH)

    /** Only http(s) URLs are ever requested. Blank never is. */
    fun isValidBaseUrl(baseUrl: String): Boolean {
        val base = normalizeBaseUrl(baseUrl)
        if (base.isEmpty()) return false
        return base.startsWith("http://") || base.startsWith("https://")
    }

    /** Effective base, or null when the provider is off/unconfigured. */
    fun effectiveBaseUrl(enabled: Boolean, baseUrl: String): String? {
        if (!enabled) return null
        val base = normalizeBaseUrl(baseUrl)
        return base.takeIf { isValidBaseUrl(it) }
    }

    fun cached(artistName: String, baseUrl: String?): ArtistSignature? {
        if (baseUrl.isNullOrEmpty()) return null
        val key = cacheKey(artistName, baseUrl) ?: return null
        return synchronized(cache) { cache[key] }?.takeIf { it.fresh() }?.signature
    }

    /** The best signature for [artistName], or null. Never throws. */
    suspend fun signatureFor(artistName: String, baseUrl: String?): ArtistSignature? {
        if (baseUrl.isNullOrEmpty()) return null
        val key = cacheKey(artistName, baseUrl) ?: return null
        synchronized(cache) { cache[key] }?.takeIf { it.fresh() }?.let {
            Log.d(TAG, "cache hit for $artistName: ${it.signature?.imageUrl}")
            return it.signature
        }

        val entry = withContext(Dispatchers.IO) {
            runCatching { lookup(artistName, baseUrl) }
                .onFailure { Log.d(TAG, "lookup failed for $artistName: $it") }
                .getOrNull()
        } ?: return null
        Log.d(TAG, "settled for $artistName: ${entry.signature?.imageUrl}")
        synchronized(cache) { cache[key] = entry }
        _updates.value++
        return entry.signature
    }

    /** Forgets everything, e.g. after the base URL changes. */
    fun clear() {
        synchronized(cache) { cache.clear() }
        synchronized(refreshedAt) { refreshedAt.clear() }
        runCatching { store?.delete() }
        _updates.value++
    }

    /** `true` when `GET base/v1/health` answers 2xx. Never throws. */
    suspend fun checkHealth(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeBaseUrl(baseUrl)
            if (!isValidBaseUrl(base)) return@runCatching false
            val request = Request.Builder()
                .url("$base/v1/health")
                .header(com.music.zenith.ui.performance.FrameTuning.channel(), APP_KEY)
                .get()
                .build()
            Http.client.newCall(request).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun cacheKey(artistName: String, baseUrl: String): String? {
        val name = artistName.normalized()
        if (name.isEmpty()) return null
        return "${normalizeBaseUrl(baseUrl)}\n$name"
    }

    private fun lookup(artistName: String, baseUrl: String): Entry? {
        val base = normalizeBaseUrl(baseUrl)
        if (!isValidBaseUrl(base)) return Entry(null)
        val url = "$base/v1/signatures?artist=${URLEncoder.encode(artistName, "UTF-8")}"
        val body = get(url) ?: return null
        // Isi yang bukan JSON (halaman error, dll.) bukan jawaban "tidak ada signature".
        if (runCatching { JSONObject(body) }.isFailure) return null
        return Entry(parse(body))
    }

    /**
     * Tolerant of both shapes the API has documented: `asset` as an object
     * with `url` or as a plain string, and legacy top-level `url` /
     * `original_url`. A `matches[]` response (ambiguous name) parses as null.
     *
     * When several signatures exist the best pick wins rather than whatever
     * was listed first — same order as the server's `best()`: redistributable
     * license, then SVG format, then verification state, then a panoramic
     * bonus (wide images are usually complete signature lines; square canvases
     * are often fragments).
     */
    internal fun parse(body: String): ArtistSignature? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (!root.has("signatures") && root.has("matches")) return null
        val signatures = root.optJSONArray("signatures") ?: return null
        var best: ArtistSignature? = null
        var bestScore = Int.MIN_VALUE
        var bestArea = -1L
        var logo: ArtistSignature? = null
        for (i in 0 until signatures.length()) {
            val sig = signatures.optJSONObject(i) ?: continue
            val url = extractUrl(sig) ?: continue
            // An Apple Music style logo is kept apart; the regular signatures compete for the other slot.
            if (sig.optString("style") == "logo") {
                if (logo == null) {
                    logo = ArtistSignature(
                        imageUrl = url,
                        aspect = extractAspect(sig),
                        format = extractFormat(sig, url),
                        framed = true,
                        accent = accentOf(sig),
                        pageColor = pageColorOf(sig),
                    )
                }
                continue
            }
            val score = rank(sig, url)
            // Resolution only breaks ties: a larger raster of the same rank
            // upscales less on the header.
            val area = extractArea(sig)
            if (best == null || score > bestScore || (score == bestScore && area > bestArea)) {
                bestScore = score
                bestArea = area
                best = ArtistSignature(
                    imageUrl = url,
                    aspect = extractAspect(sig),
                    format = extractFormat(sig, url),
                    framed = sig.optString("style") == "logo",
                    pageColor = pageColorOf(sig),
                    accent = sig.optString("accent").takeIf { ACCENT_HEX.matches(it) }
                        ?.let { (0xFF000000L or it.substring(1).toLong(16)).toInt() },
                )
            }
        }
        return logo?.copy(companion = best) ?: best
    }

    private fun pageColorOf(sig: JSONObject): Int? =
        sig.optString("pageColor").takeIf { ACCENT_HEX.matches(it) }
            ?.let { (0xFF000000L or it.substring(1).toLong(16)).toInt() }

    private fun accentOf(sig: JSONObject): Int? =
        sig.optString("accent").takeIf { ACCENT_HEX.matches(it) }
            ?.let { (0xFF000000L or it.substring(1).toLong(16)).toInt() }

    private fun extractFormat(sig: JSONObject, url: String): String {
        sig.optJSONObject("asset")?.optString("format")?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() }?.let { return it }
        sig.optString("format").lowercase(Locale.ROOT)
            .takeIf { it.isNotBlank() }?.let { return it }
        return url.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT)
    }

    private fun rank(sig: JSONObject, url: String): Int {
        val status = sig.optJSONObject("license")?.optString("status").orEmpty().lowercase(Locale.ROOT)
        val license = when (status) {
            "known" -> 2
            "requires_review" -> 1
            else -> 0
        }
        val formatScore = when (extractFormat(sig, url)) {
            "svg" -> 2
            "png" -> 1
            else -> 0
        }
        val verification = sig.optString("verification").lowercase(Locale.ROOT)
        val verificationScore = when (verification) {
            "artist_verified" -> 3
            "verified" -> 2
            "unverified" -> 1
            else -> 0
        }
        val panoramic = if (extractAspect(sig) >= 1.4f) 1 else 0
        return license * 1000 + formatScore * 100 + verificationScore * 10 + panoramic
    }

    private fun extractUrl(sig: JSONObject): String? {
        sig.optJSONObject("asset")?.optString("url")?.takeIf { it.startsWith("http") }?.let { return it }
        // Some builds serve the mirror as a bare string asset.
        sig.optString("asset").takeIf { it.startsWith("http") }?.let { return it }
        sig.optString("url").takeIf { it.startsWith("http") }?.let { return it }
        sig.optString("original_url").takeIf { it.startsWith("http") }?.let { return it }
        sig.optString("originalUrl").takeIf { it.startsWith("http") }?.let { return it }
        return null
    }

    private fun extractAspect(sig: JSONObject): Float {
        val asset = sig.optJSONObject("asset")
        val w = sig.optInt("width").takeIf { it > 0 }
            ?: asset?.optInt("width")?.takeIf { it > 0 }
        val h = sig.optInt("height").takeIf { it > 0 }
            ?: asset?.optInt("height")?.takeIf { it > 0 }
        return if (w != null && h != null && h > 0) w.toFloat() / h else 2.5f
    }

    private fun extractArea(sig: JSONObject): Long {
        val asset = sig.optJSONObject("asset")
        val w = sig.optInt("width").takeIf { it > 0 }
            ?: asset?.optInt("width")?.takeIf { it > 0 } ?: return 0
        val h = sig.optInt("height").takeIf { it > 0 }
            ?: asset?.optInt("height")?.takeIf { it > 0 } ?: return 0
        return w.toLong() * h
    }

    private fun get(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header(com.music.zenith.ui.performance.FrameTuning.channel(), APP_KEY)
            .get()
            .build()
        Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }

    /** Same folding as Apple's lookup: case, accents and punctuation don't identify. */
    private fun String.normalized(): String =
        java.text.Normalizer.normalize(lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .filter { it.isLetterOrDigit() }
}
