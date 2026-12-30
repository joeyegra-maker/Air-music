package com.music.zenith

import android.app.Application
import androidx.annotation.OptIn
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.svg.SvgDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import com.music.zenith.auth.AuthStore
import com.music.zenith.data.DebugLog
import com.music.zenith.data.lyrics.AiLyricsTranslator
import com.music.zenith.data.lyrics.LyricsTranslation
import androidx.appcompat.app.AppCompatDelegate
import com.music.zenith.ui.player.AndroidPlayerHost
import com.music.zenith.ui.player.PlayerPlatform
import com.music.zenith.data.canvas.CanvasCache
import com.music.zenith.data.smb.SmbCoverFetcher
import com.music.zenith.data.webdav.WebDavCoilAuth
import com.music.zenith.data.canvas.SpotifyToken
import com.music.zenith.data.spotify.SpotifyLibrary
import com.music.zenith.playback.AudioCache
import com.music.zenith.playback.LastPlayed
import com.music.zenith.playback.BoundedContextPersistence
import com.music.zenith.playback.OriginalVersion
import com.music.zenith.data.innertube.Innertube
import com.music.zenith.data.innertube.AndroidStreamHooks
import com.music.zenith.data.listentogether.ListenTogether
import com.music.zenith.data.scrobbling.LastFM
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.data.settings.SearchHistory
import com.music.zenith.data.sources.SourceRegistry
import com.music.zenith.data.stats.ArtistFacts
import com.music.zenith.data.stats.ListeningStats
import com.music.zenith.download.Downloads
import com.music.zenith.download.PlaylistSync
import androidx.work.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

class ZenithApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    /** Asked for on first use rather than at launch; see [PlaylistSync.init]. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    @OptIn(UnstableApi::class)
    @kotlin.OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate() {
        super.onCreate()
        // CrashActivity hidup di proses ":crash" yang sengaja ringan; inisialisasi
        // app tidak boleh dijalankan di sana.
        if (CrashReporter.isCrashProcess()) return
        CrashReporter.install(this)
        AppIcon.repairLauncher(this)
        // The player is drawn by the shared UI module; this is what it reads
        // underneath — settings, the Canvas decoder, outputs, the party.
        AndroidStreamHooks.installEarly()
        PlayerPlatform.install(AndroidPlayerHost(this))
        com.music.zenith.ui.AppUi.install(com.music.zenith.ui.AndroidAppUiHost)
        // The shared data layer (lyrics, the YouTube Music client) logs to
        // logcat on debug builds only, as the app's own DebugLog always has.
        if (BuildConfig.DEBUG) {
            DebugLog.sink = DebugLog.Sink { level, tag, message, error ->
                when (level) {
                    'D' -> android.util.Log.d(tag, message, error)
                    'I' -> android.util.Log.i(tag, message, error)
                    'W' -> android.util.Log.w(tag, message, error)
                    else -> android.util.Log.e(tag, message, error)
                }
            }
        } else {
            // R8 strips android.util.Log from a release build (proguard-rules.pro);
            // this stops Media3 composing the lines it would have handed it.
            androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF)
            // java.util.logging reaches logcat without android.util.Log, through
            // the handler Android installs on its root logger — the Discord
            // gateway's connection chatter went out that way.
            java.util.logging.LogManager.getLogManager().reset()
            java.util.logging.Logger.getLogger("").level = java.util.logging.Level.OFF
        }
        // Compose re-votes the window's frame rate from dispatchDraw on every
        // frame (API 35+), and Samsung's View logs each vote together with a
        // stack walk of its caller: measured on an S22, 8,000 lines in two
        // minutes, two stack traces built on the main thread per frame. The app
        // asks for its refresh rate itself (MainActivity.applyPerformanceMode),
        // so those votes buy nothing — and they kept resetting that request.
        ComposeUiFlags.isAdaptiveRefreshRateEnabled = false
        // The Spotify library and import live in the shared module; the tokens are the WebView's.
        SpotifyLibrary.auth = SpotifyLibrary.Auth {
            SpotifyToken.accessToken()?.let { SpotifyLibrary.Tokens(it, SpotifyToken.clientToken()) }
        }
        // The per-app language picker, which YouTube Music's `hl` follows.
        // Full tag (zh-Hant / zh-Hans preserved); Innertube maps to hl/gl.
        Innertube.appLanguage = { AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag() }
        migrateScriptOnlyAppLocale()
        LyricsTranslation.cacheDir = cacheDir
        AiLyricsTranslator.configProvider = { AppSettings.aiTranslate.value }
        val baseHeaderLines = com.music.zenith.data.TrackLog.headerLines
        com.music.zenith.data.TrackLog.headerLines = {
            baseHeaderLines() + runCatching {
                fun sizeOf(f: java.io.File): Long = f.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                listOfNotNull(cacheDir, codeCacheDir, externalCacheDir).map { root ->
                    val parts = root.listFiles().orEmpty()
                        .map { it.name to sizeOf(it) }
                        .sortedByDescending { it.second }
                        .take(8)
                        .joinToString { "${it.first}=${it.second / (1024 * 1024)}MB" }
                    "cache audit ${root.name}: total=${sizeOf(root) / (1024 * 1024)}MB, $parts"
                }
            }.getOrDefault(emptyList())
        }
        // PlaybackService shares this process, so seeding the cookie here means
        // stream resolution is authenticated from the first play onwards.
        authStore = AuthStore(this)
        com.music.zenith.data.discord.SuperProperties.init(this)
        // Opened off the main thread, alongside everything below: none of these
        // reads a setting or the session, and between them they are the slowest
        // opens at startup — SourceRegistry's encrypted store most of all.
        // Started only once [AuthStore] exists, because both encrypted stores
        // share one keystore master key and a first launch must not have two
        // threads racing to create it. Joined before onCreate returns, so
        // nothing that runs after startup can see any of them half open.
        val backgroundInit = thread(name = "startup-init") {
            SourceRegistry.init(this)
            AndroidStreamHooks.initInnerTubeX(this)
            // Its own directory: canvas clips are looping video, not audio, and
            // belong in a cache AudioCache's own limit and eviction policy were
            // never sized for. See CanvasCache's doc for why this one exists at
            // all — it is the fix for canvas clips re-fetching the same few
            // seconds of video from the network on every loop.
            // CanvasCache is opened below, after AppSettings: its ceiling is a setting.
        }
        // Migration-safe: an old single cookie becomes the first encrypted
        // session, while newer installs restore the profile the listener chose.
        val restoredSession = authStore.activeSession
        if (restoredSession != null && authStore.activeAccountId == null) {
            authStore.select(restoredSession.accountId, restoredSession.activeProfileId)
        }
        authStore.cookie = restoredSession?.cookie
        Innertube.cookie = restoredSession?.cookie
        // Which account that cookie actually acts as. Read here rather than on
        // demand so the answer is usually in hand before the first request needs
        // it: a play registered under the wrong account is indistinguishable, to
        // the listener, from one that was never registered at all. Fire and
        // forget — every caller works without it, just less precisely.
        if (restoredSession != null) {
            // After the cookie, never before: setting the cookie clears any
            // channel the last session was acting as, so restoring the choice
            // first would restore it into the value about to be wiped.
            restoredSession.profiles.firstOrNull { it.profileId == restoredSession.activeProfileId }
                ?.let { Innertube.selectChannel(it.pageId, it.dataSyncId, it.authUser) }
            CoroutineScope(Dispatchers.IO).launch { Innertube.ensureSessionScope() }
        }
        AppSettings.init(this, authStore)
        // The saved-downloads record is decoded from one large preference, which
        // grows with the library. It only needs the preferences file, so it is
        // read beside the inits below and joined before PlaylistSync needs it.
        val downloadsInit = thread(name = "startup-downloads") {
            Downloads.init(this)
        }
        // Opening a SimpleCache scans its folder and database, the heaviest
        // thing left on the main thread at launch. Both caches only need the
        // settings read above, so they open beside the inits below and are
        // joined before onCreate returns.
        com.music.zenith.data.OwnerMedia.token =
            getSharedPreferences("owner_media", MODE_PRIVATE).getString("token", "").orEmpty()
        val cacheInit = thread(name = "startup-cache") {
            AudioCache.init(this)
            CanvasCache.init(this)
        }
        // Cache halaman browse (album, artis, explore) di disk: hemat data dan tetap tampil offline.
        Innertube.browseCacheDir = cacheDir.resolve("browse_cache")
        // Lirik yang sudah ketemu + jawaban lookup artis Apple, juga di disk.
        com.music.zenith.data.lyrics.LyricsDiskCache.dir = cacheDir.resolve("lyrics_cache")
        com.music.zenith.data.canvas.AppleArtistArtRepository.init(cacheDir.resolve("apple_artist_art_v3.json"))
        // Hasil lookup logo album dan signature artis juga disimpan di disk, supaya halaman
        // langsung menampilkan logo tanpa menunggu API. API tetap dicek ulang tiap halaman dibuka.
        com.music.zenith.data.canvas.AlbumLogoRepository.init(noBackupFilesDir.resolve("album_logo_meta_v1.json"))
        com.music.zenith.data.canvas.ArtistSignatureRepository.init(noBackupFilesDir.resolve("artist_signature_meta_v3.json"))
        // Before anything resolves a track: an addon with `checkValidLossless`
        // is gated on this, and the gate reads "no" until it has looked.
        com.music.zenith.playback.audio.LosslessOutput.init(this)
        // Restores a party this device is still a member of, so a process death
        // mid-session is something the rest of the party never sees. The socket
        // and the clock offset are not restored — both are re-established on
        // the next connect, which is the only way to be sure they are current.
        ListenTogether.init(this)
        SearchHistory.init(this)
        LastPlayed.init(this)
        BoundedContextPersistence.init(this)
        com.music.zenith.playback.PartyPersonalQueueStash.init(this)
        // Which tracks the listener has reverted to YouTube's own upload. Read
        // by [Song.toMediaItem], so it has to be open before the restart
        // snapshot below is turned back into queue items.
        OriginalVersion.init(this)
        // What's already saved to Downloads, so the song menu can say so
        // without a media-store query per row. Opened on its own thread above.
        downloadsInit.join()
        // After both of the things a check reads: the setting and the record.
        PlaylistSync.init(this)
        // The device's own listening record. Opened here rather than in
        // PlaybackService because the Replay page reads it from the UI side and
        // both live in this process — one owner, one directory.
        ListeningStats.init(this)
        // After AppSettings, whose switch decides whether half of it runs.
        ArtistFacts.init(this)
        // One cache directory can only be opened once per process, and
        // PlaybackService shares this one — so it's opened here (see
        // [cacheInit] above), not there.
        // The offscreen WebView that mints a Spotify access token from the
        // listener's own session cookie needs a Context, and nothing in the
        // suspend call chain that reaches it (a track's canvas lookup) has
        // one to hand — see SpotifyToken's doc for why.
        SpotifyToken.init(this)
        // A sideloaded update is just a new APK over the old one, so app data
        // survives it untouched, the image cache included. Coil keeps the raw
        // bytes the network served, keyed by URL (transformations carry their own
        // versioned cache keys), so a new build does not make them stale. Wiping
        // it on every update re-downloaded every cover and artist/album logo; it
        // is wiped only when AppSettings.IMAGE_CACHE_FORMAT is bumped.
        //
        // The song cache is deliberately *not* wiped here any more. It is the
        // Cached songs folder and what plays offline, and clearing it on every
        // update is what made the whole folder disappear overnight whenever a
        // new build was installed. A build that really does change its keys or
        // its bytes says so through AudioCache's own cache format instead.
        if (AppSettings.consumeImageCacheFormat()) {
            SingletonImageLoader.get(this).let { loader ->
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
                com.music.zenith.data.canvas.LogoImageLoader.get(this).diskCache?.clear()
            }
        }
        // Initialize LastFM with saved settings if available
        initLastfm()
        // The public "apps open right now" count; see Presence.
        com.music.zenith.data.presence.AndroidPresence.install(this)
        backgroundInit.join()
        cacheInit.join()
    }

    /**
     * Coil's own transport, separate from [Http][com.music.zenith.data.Http]'s
     * playback-tuned client.
     *
     * Wikimedia (which serves signature art) answers generic clients with
     * HTTP 403 under its User-Agent policy, so every image request carries an
     * identifying agent. Anything else falls through to Coil's own fetchers.
     */
    private val coilHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header(
                            "User-Agent",
                            "Zenith/${BuildConfig.VERSION_NAME} (Android; +https://github.com/kushagrasinghx/BitChord)",
                        )
                        .build(),
                )
            }
            // Gambar (foto akun, cover liked, dll.) sering dikirim server dengan
            // no-cache / max-age pendek, sehingga Coil mengunduh ulang tiap app dibuka
            // dan gagal saat offline. Di sini header-nya diganti supaya cache disk
            // dianggap segar 30 hari: tanpa request jaringan, dan tetap tampil offline.
            .addInterceptor { chain ->
                val response = chain.proceed(chain.request())
                val type = response.header("Content-Type").orEmpty()
                // Supabase artwork (artist/album logos) is named by a UUID and never
                // overwritten, so it stays valid for as long as the server says (a
                // year). Revalidating it after 30 days only buys a 304 per logo.
                val sent = chain.request()
                val immutableArt = sent.url.host.endsWith(".supabase.co") &&
                    sent.url.encodedPath.contains("/storage/v1/object/public/")
                val maxAgeSeconds = if (immutableArt) 31_536_000 else 2_592_000
                if (response.isSuccessful && (type.isEmpty() || type.startsWith("image/"))) {
                    response.newBuilder()
                        .removeHeader("Pragma")
                        .removeHeader("Vary")
                        .removeHeader("Expires")
                        .removeHeader("Age")
                        .header("Cache-Control", "public, max-age=$maxAgeSeconds")
                        .build()
                } else {
                    response
                }
            }
            .addInterceptor(com.music.zenith.data.OwnerMedia)
            .build()
    }

    /**
     * Artwork loading, which was previously left entirely on Coil's defaults.
     *
     * The defaults aren't unreasonable, but the disk cache is sized at 2% of
     * free space — which on a full phone is the 10MB floor, a few screens of
     * covers, and covers are exactly the thing worth still having tomorrow.
     * Naming a directory alongside it keeps that cache somewhere identifiable
     * rather than in the process's temp dir.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            // Covers on the WebDAV server need the credential or every one
            // of them 401s — which reads as "this track has no artwork".
            // Coil's own transport never sees Http.client's interceptor, so
            // the header is attached per request instead. See WebDavCoilAuth.
            .components {
                add(WebDavCoilAuth())
                // A larger YouTube cover than the video has 404s; this
                // falls back to the size every video has.
                add(com.music.zenith.data.YouTubeThumbnailFallback())
                // Covers filed on the SMB share; anything else falls
                // through to Coil's own fetchers. See SmbCoverFetcher.
                add(SmbCoverFetcher.Factory())
                // Covers of files on the device: the tag's embedded picture,
                // which MediaStore's legacy album-art URI no longer serves.
                add(com.music.zenith.data.LocalArtMapper())
                add(com.music.zenith.data.LocalArtKeyer())
                add(com.music.zenith.data.LocalArtFetcher.Factory())
                // Artist signatures are usually SVG, which Coil can't
                // decode without this. See ArtistSignatureRepository.
                add(SvgDecoder.Factory())
                // Animated GIF album logos; without a decoder Coil only
                // shows the first frame.
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                // Wikimedia 403s Coil's default client; see [coilHttpClient].
                add(OkHttpNetworkFetcherFactory(callFactory = { coilHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(200L * 1024 * 1024)
                    .build()
            }
            // Covers arriving with a hard cut read as the list flickering as
            // it scrolls; a short fade reads as them developing.
            .crossfade(200)
            .allowHardware(!emulatedGpu)
            .build()

    /**
     * Whether graphics here go through an emulator's GL translator rather than
     * a real GPU driver — see [newImageLoader].
     *
     * On BlueStacks (Android 9) uploading a hardware bitmap aborts the whole
     * process: the renderer turns a cover into a texture, the translator
     * answers GL_INVALID_ENUM, and hwui's own error check kills the app —
     * `glGenTextures error! GL_INVALID_ENUM`, from RenderThread, each time the
     * app came back to the foreground with a 640px cover to decode. Covers in
     * ordinary bitmaps never take that path.
     *
     * Asked of the driver on disk rather than of build properties, because
     * emulators spoof those — BlueStacks reports itself as a Qualcomm Galaxy
     * S22. `libEGL_emulation` is the AOSP emulator's translator, which no
     * phone ships.
     */
    private val emulatedGpu: Boolean by lazy {
        listOf("/vendor/lib64", "/vendor/lib", "/system/lib64", "/system/lib")
            .any { java.io.File("$it/egl/libEGL_emulation.so").exists() }
    }

    private fun initLastfm() {
        val sessionKey = AppSettings.lastfmSessionKey.value
        if (sessionKey.isBlank()) return
        val endpoint = AppSettings.lastfmEndpoint.value.ifBlank { LastFM.DEFAULT_API_ENDPOINT }
        val apiKey = AppSettings.lastfmApiKey.value.trim()
        val secret = AppSettings.lastfmSecret.value.trim()
        if (apiKey.isBlank() || secret.isBlank()) return
        LastFM.configure(
            endpoint = endpoint,
            apiKey = apiKey,
            secret = secret,
            sessionKey = sessionKey,
        )
    }

    companion object {
        lateinit var authStore: AuthStore
            private set

        /**
         * One-time move from region-less script tags to regional ones.
         *
         * Early builds of the Simplified/Traditional picker stored `zh-Hant` /
         * `zh-Hans`. Android Views resolve those (script qualifiers), but the
         * shared Compose resources only match language + region — so Settings
         * read Traditional while the player read Simplified. Regional tags
         * match on both systems. Bare `zh` is left alone: it historically
         * meant Simplified.
         */
        private fun migrateScriptOnlyAppLocale() {
            val current = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
            val replacement = when (current) {
                "zh-Hant" -> "zh-TW"
                "zh-Hans" -> "zh-CN"
                else -> return
            }
            AppCompatDelegate.setApplicationLocales(
                androidx.core.os.LocaleListCompat.forLanguageTags(replacement),
            )
        }
    }
}
