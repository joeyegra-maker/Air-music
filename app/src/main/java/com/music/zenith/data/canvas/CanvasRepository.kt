package com.music.zenith.data.canvas

import androidx.media3.common.util.UnstableApi
import com.music.zenith.data.DebugLog as Log
import com.music.zenith.data.model.Song
import com.music.zenith.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Finds the looping video that belongs behind a track's or a release's cover
 * art — Spotify's Canvas, Apple's motion artwork.
 *
 * Four sources, asked in turn until one answers. They cover genuinely
 * different ground rather than being four routes to the same catalogue:
 * Apple has the most, Tidal has square covers on a lot of what Apple misses,
 * the community index is the only one that reaches back catalogue, and
 * Spotify has the original Canvas but needs the listener's own session
 * cookie to reach (see [SpotifyCanvas]) and is a free no-op without one.
 * Spotify goes last by default even once it's set up: it's the heaviest of the
 * four to reach (an offscreen WebView, not just a request) and the other three
 * between them already cover most of what it would have answered. The Spotify
 * integration setting can deliberately put it first when its original Canvas
 * is more important to the listener than that lookup cost.
 *
 * Every one of them is a public endpoint belonging to someone else, reached
 * without an account, and all of them will confidently answer a search with
 * the wrong record. So the shape of this is: ask, then re-check the answer
 * against what was asked for ([CanvasArtwork.matches]), and treat any failure
 * — network, parse, mismatch — as simply no canvas. The still art is always
 * underneath, so nothing here can break the player or the album page.
 *
 * Results are cached, misses included: nothing having a canvas is the common
 * case, and without negative caching every revisit would pay for three
 * lookups again to learn the same thing.
 */
object CanvasRepository {

    private const val TAG = "CanvasRepository"
    private const val CACHE_SIZE = 64

    /**
     * A settled answer for one track or release.
     *
     * [withAlbum] records whether the album name was known when this was
     * worked out. It is the one thing that can turn a miss into a hit later:
     * the album is what makes the catalogue searches land, and on the player
     * it resolves a beat after the track starts. A miss reached without it is
     * therefore provisional; everything else is final.
     */
    private class Entry(val artwork: CanvasArtwork?, val withAlbum: Boolean)

    private val cache = object : LinkedHashMap<String, Entry>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) =
            size > CACHE_SIZE
    }

    // Skipping through a queue fires a lookup per track. Serialising them
    // keeps three providers' worth of requests off the wire at once, and means
    // a track that was already resolved by the time its turn comes up is
    // answered from the cache instead of fetched again.
    private val lock = Mutex()

    /**
     * The canvas for [song], or null when there isn't one. Never throws.
     *
     * A local file with no catalogue identity (no [Song.videoId]) is answered
     * as a miss without a request — there is nothing to search on.  Downloaded
     * tracks carry a videoId and full metadata, so they get the same canvas
     * lookup as streaming ones; network guards live in the caller
     * ([NowPlayingScreen], which checks [AppSettings.canvasOverCellular]).
     */
    suspend fun canvasFor(song: Song): CanvasArtwork? {
        // Only skip when there is no catalogue identity to search on.
        if (song.videoId.isBlank() && (song.localUri != null || song.localPath != null)) return null

        val title = song.title.cleaned()
        val artist = song.artist.cleaned()
        if (title.isBlank() || artist.isBlank()) return null

        // Keyed on the track alone. The album is deliberately not part of
        // this: it arrives after the player opens, and keying on it made the
        // late arrival look like a different question and run the whole chain
        // a second time. [reusable] decides when the earlier answer still
        // stands instead.
        val album = song.albumName
        val order = AppSettings.canvasProviderOrder.value
        val key = cacheKey("song|${song.videoId}", order)

        return resolve(key, album != null) {
            firstHit(
                order = order,
                lookup = { provider ->
                    when (provider) {
                        CanvasProvider.ZENITH -> CommunityCanvas.search(title, artist, album)
                        CanvasProvider.VIVI -> ViviCanvas.search(title, artist, album)
                        CanvasProvider.APPLE_MUSIC -> AppleMusicCanvas.search(title, artist, album)
                        CanvasProvider.M8TEC -> M8tecCanvas.search(title, artist, album)
                        CanvasProvider.TIDAL -> TidalCanvas.search(title, artist, album)
                        CanvasProvider.SPOTIFY -> SpotifyCanvas.search(title, artist, album)
                        CanvasProvider.BOIDU -> BoiduCanvas.search(title, artist, album)
                    }
                },
            ) { it.matches(title, artist, album) }
                // Hanya bila semua provider gagal per lagu: pakai klip community
                // milik lagu lain di album yang sama.
                ?: communityAlbumFallback(order, artist, album)
        }
    }

    /** Klip community album sebagai cadangan terakhir; hanya bila provider Zenith aktif. */
    private fun communityAlbumFallback(
        order: List<CanvasProvider>,
        artist: String,
        album: String?,
    ): CanvasArtwork? {
        if (album.isNullOrBlank() || CanvasProvider.ZENITH !in order) return null
        return runCatching { CommunityCanvas.searchAlbumFallback(album, artist) }
            .onFailure { Log.d(TAG, "album fallback failed: ${it.message}") }
            .getOrNull()
            ?.copy(provider = CanvasProvider.ZENITH)
    }

    /**
     * A canvas already worked out for [song], without going near the network.
     *
     * Lets a caller paint what it knows before it starts waiting on anything —
     * reopening the player on a track resolved a minute ago should not go
     * through the settling delay again to arrive back at the same clip.
     */
    @OptIn(UnstableApi::class)
    fun cached(song: Song): CanvasArtwork? {
        val key = cacheKey(
            base = "song|${song.videoId}",
            order = AppSettings.canvasProviderOrder.value,
        )
        synchronized(cache) { cache[key]?.artwork }?.let { return it }
        // Offline (no active network) the lookup cannot run at all, so the
        // clip already worked out in an earlier session is the only answer.
        val saved = CanvasIndex.get(key)
        if (AppSettings.meteredConnection.value == null) return saved
        // Online: klip yang sudah utuh di disk langsung dijawab dari indeks,
        // tanpa menunggu pencarian ke provider.
        return saved?.takeIf { CanvasCache.isCached(it) }
    }

    /**
     * Canvas [song] yang klipnya sudah utuh di disk ([CanvasCache]), tanpa
     * menyentuh jaringan. Dipakai saat canvas lewat data seluler dimatikan:
     * klip yang sudah ada di cache tetap diputar karena tidak memakai kuota,
     * sedangkan lagu tanpa klip di cache tidak memicu pencarian/unduhan.
     */
    @OptIn(UnstableApi::class)
    fun cachedOnDisk(song: Song): CanvasArtwork? {
        if (song.videoId.isBlank()) return null
        val key = cacheKey(
            base = "song|${song.videoId}",
            order = AppSettings.canvasProviderOrder.value,
        )
        val artwork = synchronized(cache) { cache[key]?.artwork }
            ?: CanvasIndex.get(key)
        return artwork?.takeIf { CanvasCache.isCached(it) }
    }

    /**
     * Forgets everything stored for [song]: memory answers (every provider
     * order), the on-disk index and the cached clip files. Next lookup starts clean.
     */
    @OptIn(UnstableApi::class)
    fun forget(song: Song) {
        if (song.videoId.isBlank()) return
        val prefix = "song|${song.videoId}|"
        synchronized(cache) { cache.keys.removeAll { it.startsWith(prefix) } }
        CanvasCache.remove(CanvasIndex.removePrefix(prefix))
    }

    /**
     * The canvas for a release, for the album page's header artwork.
     *
     * A separate lookup rather than the first track's: the services hang
     * motion artwork off the album, so asking for it directly is both fewer
     * requests and a better match than picking a song and hoping it sits on
     * the right edition.
     */
    suspend fun canvasForAlbum(album: String, artist: String): CanvasArtwork? {
        val name = album.cleaned()
        val credit = artist.cleaned()
        if (name.isBlank() || credit.isBlank()) return null

        val order = AppSettings.canvasProviderOrder.value
        return resolve(cacheKey("album|$name|$credit", order), withAlbum = true) {
            firstHit(
                order = order,
                lookup = { provider ->
                    when (provider) {
                        CanvasProvider.ZENITH -> CommunityCanvas.searchAlbum(name, credit)
                        CanvasProvider.VIVI -> ViviCanvas.searchAlbum(name, credit)
                        CanvasProvider.APPLE_MUSIC -> AppleMusicCanvas.searchAlbum(name, credit)
                        CanvasProvider.M8TEC -> M8tecCanvas.searchAlbum(name, credit)
                        CanvasProvider.TIDAL -> TidalCanvas.searchAlbum(name, credit)
                        CanvasProvider.SPOTIFY -> SpotifyCanvas.searchAlbum(name, credit)
                        CanvasProvider.BOIDU -> BoiduCanvas.searchAlbum(name, credit)
                    }
                },
            ) { it.matches(name, credit, name) }
        }
    }

    /** Priority is part of the question, so a toggle never reuses the other order's answer. */
    private fun cacheKey(base: String, order: List<CanvasProvider>): String =
        "$base|order=${order.joinToString(",") { it.name }}"

    // The on-disk index is keyed on the full key (order included), so a clip
    // found under another provider order is never reused as a fallback.

    @OptIn(UnstableApi::class)
    private suspend fun resolve(
        key: String,
        withAlbum: Boolean,
        lookUp: suspend () -> CanvasArtwork?,
    ): CanvasArtwork? = lock.withLock {
        synchronized(cache) {
            cache[key]?.let { if (it.reusable(withAlbum)) return@withLock it.artwork }
        }
        val saved = CanvasIndex.get(key)
        // Klip yang sudah utuh di disk dipakai apa adanya: tanpa tanya provider lagi
        // (lebih cepat, hemat kuota, tidak ada pergantian klip di tengah putar).
        // Untuk cari ulang, forget(song) menghapus indeks dan klipnya.
        if (saved != null && CanvasCache.isCached(saved)) {
            synchronized(cache) { cache[key] = Entry(saved, withAlbum) }
            return@withLock saved
        }
        // Offline there is nothing to ask. Answer from the on-disk index and
        // do not remember a miss: it would outlive the outage and keep the
        // canvas off after the network is back.
        if (AppSettings.meteredConnection.value == null) return@withLock saved
        // A lookup that fails online (no internet behind the Wi-Fi, provider
        // down) falls back to the clip that was found before.
        val found = withContext(Dispatchers.IO) { lookUp() } ?: saved
        if (found != null) CanvasIndex.put(key, found)
        synchronized(cache) { cache[key] = Entry(found, withAlbum) }
        found
    }

    /**
     * Whether this answer can stand in for a lookup that now knows [withAlbum].
     *
     * A hit is a hit — the album could only have confirmed it. A miss stands
     * too, unless it was reached blind and there is now an album name to try,
     * which is the one case worth spending a second round of requests on.
     */
    private fun Entry.reusable(withAlbum: Boolean): Boolean =
        artwork != null || this.withAlbum || !withAlbum

    /**
     * The first source that answers with something that survives [accept].
     *
     * Sources are passed unevaluated so each is only reached — and only paid
     * for — if the ones before it came up empty. One that throws is treated as
     * one that found nothing: none of these hosts are ours, and a missing
     * canvas is not worth surfacing as an error.
     */
    private suspend fun firstHit(
        order: List<CanvasProvider>,
        lookup: suspend (CanvasProvider) -> CanvasArtwork?,
        accept: (CanvasArtwork) -> Boolean,
    ): CanvasArtwork? {
        for (provider in order) {
            val found = runCatching { lookup(provider) }
                .onFailure { Log.d(TAG, "source failed: ${it.message}") }
                .map { it?.copy(provider = provider) }
                .getOrNull()
                ?: continue
            if (!accept(found)) {
                Log.d(TAG, "rejected '${found.title}' by '${found.artist}'")
                continue
            }
            return found
        }
        return null
    }

    /**
     * YouTube Music titles carry packaging the catalogue services never see —
     * "| Official Video", bracketed tags, "(Lyrical)". Searching with it finds
     * nothing and matching against it rejects everything, so it comes off
     * before either. Same treatment as the lyrics lookup gives it.
     */
    private fun String.cleaned(): String = replace(NOISE, " ")
        .substringBefore(" | ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { this }

    private val NOISE = Regex(
        """\((?:from|official|lyrical|video|audio)[^)]*\)|\[[^]]*]|""" +
            """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video)\b""",
        RegexOption.IGNORE_CASE,
    )
}
