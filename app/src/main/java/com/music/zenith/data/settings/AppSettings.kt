package com.music.zenith.data.settings

import com.music.zenith.data.webdav.update
import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.media3.common.Player
import com.music.zenith.auth.AuthStore
import com.music.zenith.data.canvas.CanvasProvider
import com.music.zenith.data.canvas.SpotifyToken
import com.music.zenith.data.lyrics.AiProvider
import com.music.zenith.data.lyrics.AiProviderConfig
import com.music.zenith.data.lyrics.AiTranslateConfig
import com.music.zenith.data.lyrics.LyricsSource
import com.music.zenith.data.lyrics.parseAiKeys
import com.music.zenith.data.model.HOME_SLOT_MOODS
import com.music.zenith.data.model.homeShelfKey
import com.music.zenith.data.model.HOME_SLOT_TOP_PICKS
import com.music.zenith.data.model.HomeLayout
import com.music.zenith.data.sources.SourceKind
import com.music.zenith.playback.EqLayout
import com.music.zenith.playback.EqualizerPreset
import com.music.zenith.ui.components.VideoThumbnails
import kotlinx.coroutines.flow.MutableStateFlow


/**
 * Whether a stream started under this ceiling may be served by [kind].
 *
 * Asked per stream rather than written into
 * [SourceConfig.enabled][com.music.zenith.data.sources.SourceConfig.enabled],
 * which is what this used to do — an `applyQualityPreset` call flipped the
 * module and JioSaavn switches the moment a rung was picked. Two things
 * were wrong with that and both were reported together: picking a rung for
 * *mobile data* turned the sources off while sitting on Wi-Fi, and nothing
 * turned them back on when the connection changed, so a Wi-Fi ceiling of
 * Lossless still had no lossless source to reach. A ceiling is a property
 * of the connection in force; the switches on the Sources screen are the
 * user's standing choice. Storing the first in the second lost the second.
 *
 * [SourceKind.YOUTUBE] is permitted on every rung: it is what [maxKbps]
 * caps, and it is the only source that can answer at all when the ones
 * above it are skipped.
 */
fun AudioQuality.permits(kind: SourceKind): Boolean = when (this) {
    AudioQuality.LOSSLESS -> true
    // No lossless answer is wanted here, and a source that can serve one is
    // the slow half of the list: an addon fronting several catalogues walks
    // all of them before it answers, which is seconds spent to land on a
    // transcode JioSaavn already has at 320.
    AudioQuality.HIGH -> !kind.canServeLossless
    AudioQuality.MEDIUM, AudioQuality.LOW -> kind == SourceKind.YOUTUBE
}

/**
 * PCM format requested from Media3's AudioTrack sink.
 *
 * FLOAT_32 is not a cosmetic "hi-res" switch: it makes Media3 convert
 * high-resolution integer PCM to IEEE-754 float and configure AudioTrack for
 * PCM_FLOAT. Android may still route/resample it according to the selected
 * output device, which is why the player exposes the negotiated format.
 */
enum class OutputPcmMode(val label: String) {
    PCM_16("16-bit PCM"),
    FLOAT_32("32-bit float"),
}

/**
 * Seberapa jernih Liquid Glass sebagai posisi slider [level] 0..1:
 * 0 = Clear, 0.5 = Balanced (tampilan bawaan), 1 = Frosted. Posisi di antaranya
 * diinterpolasi linear antar titik. [tintAlpha] adalah lapisan warna di atas
 * kaca, [blurScale] pengali radius blur. Lensa, highlight, dan shadow
 * mengikuti [lensScale] saja.
 */
data class GlassClarity(val level: Float) {
    private val t = level.coerceIn(0f, 1f)

    // [soft]: sisi Clear -> Balanced dilandaikan (kuadrat) supaya perubahan blur dan
    // resolusi dekat Clear bertahap, bukan melompat. Titik 0, 0.5 dan 1 tidak berubah.
    private fun mix(clear: Float, balanced: Float, frosted: Float, soft: Boolean = false): Float =
        if (t <= 0.5f) {
            val u = t / 0.5f
            clear + (balanced - clear) * (if (soft) u * u else u)
        } else {
            balanced + (frosted - balanced) * ((t - 0.5f) / 0.5f)
        }

    val tintAlpha: Float = mix(0.12f, 0.30f, 0.46f)
    val blurScale: Float = mix(0.1f, 1f, 1.35f, soft = true)
    val saturation: Float = mix(1.4f, 1.5f, 1.5f)
    val resolutionScale: Float = mix(0.75f, 0.33f, 0.33f, soft = true)
    val lensScale: Float = mix(0.6f, 1f, 1f)

    // Refraksi tepi halus tanpa efek pelangi di sisi jernih.
    val chromatic: Boolean = t >= 0.25f

    companion object {
        const val CLEAR_LEVEL = 0f
        const val BALANCED_LEVEL = 0.5f
        const val FROSTED_LEVEL = 1f

        val BALANCED = GlassClarity(BALANCED_LEVEL)

        /** Pilihan lama (enum) yang tersimpan sebagai nama, dipetakan ke posisi slider. */
        fun levelForLegacyName(name: String?): Float = when (name) {
            "CLEAR" -> CLEAR_LEVEL
            "FROSTED" -> FROSTED_LEVEL
            else -> BALANCED_LEVEL
        }
    }
}

/**
 * Pengaturan manual tiap efek Liquid Glass, ditumpuk di atas [GlassClarity].
 * Semua pengali bernilai 1f = tampilan bawaan, jadi pengguna yang tidak
 * menyentuhnya tidak melihat perubahan apa pun.
 *
 * [rainbow] adalah kekuatan efek pelangi di tepi (chromatic aberration);
 * [RAINBOW_AUTO] mengikuti preset kejernihan seperti sebelumnya.
 */
data class GlassCustom(
    val blur: Float = 1f,
    val saturation: Float = 1f,
    val tint: Float = 1f,
    val refraction: Float = 1f,
    val refractionWidth: Float = 1f,
    val depth: Boolean = true,
    val rainbow: Float = RAINBOW_AUTO,
    val rim: Float = 1f,
    val shadow: Float = 1f,
    val quality: Float = 1f,
) {
    val isDefault: Boolean get() = this == DEFAULT

    /** Kekuatan pelangi yang dipakai: nilai pengguna, atau ikut preset saat Auto. */
    fun rainbowStrength(autoOn: Boolean): Float =
        if (rainbow < 0f) (if (autoOn) 1f else 0f) else rainbow

    fun coerced(): GlassCustom = copy(
        blur = blur.coerceIn(0f, 2.5f),
        saturation = saturation.coerceIn(0f, 2.5f),
        tint = tint.coerceIn(0f, 2.5f),
        refraction = refraction.coerceIn(0f, 2.5f),
        refractionWidth = refractionWidth.coerceIn(0.2f, 2.5f),
        rainbow = if (rainbow < 0f) RAINBOW_AUTO else rainbow.coerceIn(0f, 3f),
        rim = rim.coerceIn(0f, 1f),
        shadow = shadow.coerceIn(0f, 3f),
        quality = quality.coerceIn(0.5f, 1.5f),
    )

    companion object {
        const val RAINBOW_AUTO = -1f
        val DEFAULT = GlassCustom()
    }
}

/**
 * Pengaturan indikator pilihan (pil) pada tab bar Liquid Glass. Semua pengali
 * bernilai 1f = tampilan bawaan. [restLens] menjaga lengkung lensa pada
 * indikator saat diam, [restRefraction] dan [restRefractionWidth] mengatur
 * kekuatan dan lebarnya.
 */
data class GlassIndicator(
    val restLens: Boolean = true,
    val restRefraction: Float = 0.6f,
    val restRefractionWidth: Float = 0.8f,
    val liftRefraction: Float = 1f,
    val liftRefractionWidth: Float = 1f,
    val rainbow: Float = 1f,
    val depth: Boolean = true,
    val blur: Float = 1f,
    val saturation: Float = 1f,
    val brightness: Float = 1f,
    val fill: Float = 1f,
    val rim: Float = 1f,
    val innerShadow: Float = 1f,
    val innerRadius: Float = 1f,
    val shadow: Float = 1f,
    val lift: Float = 1f,
    val iconLift: Float = 1f,
    val squash: Float = 1f,
) {
    val isDefault: Boolean get() = this == DEFAULT

    fun coerced(): GlassIndicator = copy(
        restRefraction = restRefraction.coerceIn(0f, 2.5f),
        restRefractionWidth = restRefractionWidth.coerceIn(0.2f, 2.5f),
        liftRefraction = liftRefraction.coerceIn(0f, 2.5f),
        liftRefractionWidth = liftRefractionWidth.coerceIn(0.2f, 2.5f),
        rainbow = rainbow.coerceIn(0f, 3f),
        blur = blur.coerceIn(0f, 3f),
        saturation = saturation.coerceIn(0f, 2.5f),
        brightness = brightness.coerceIn(0f, 4f),
        fill = fill.coerceIn(0f, 3f),
        rim = rim.coerceIn(0f, 2f),
        innerShadow = innerShadow.coerceIn(0f, 2f),
        innerRadius = innerRadius.coerceIn(0f, 3f),
        shadow = shadow.coerceIn(0f, 3f),
        lift = lift.coerceIn(0f, 2f),
        iconLift = iconLift.coerceIn(0f, 2f),
        squash = squash.coerceIn(0f, 3f),
    )

    companion object {
        val DEFAULT = GlassIndicator()
    }
}

/** Tuning bawaan (iOS 27), dipakai di tema terang dan gelap. */
private val DEFAULT_GLASS_CUSTOM = GlassCustom(
    blur = 0.804036498f,
    saturation = 1.13118494f,
    tint = 2.5f,
    refraction = 0.99f,
    refractionWidth = 0.36f,
    depth = true,
    rainbow = 0.011959076f,
    rim = 1f,
    shadow = 1.01953125f,
    quality = 0.5f,
)

private val DEFAULT_GLASS_INDICATOR = GlassIndicator(
    restLens = true,
    restRefraction = 0.53536725f,
    restRefractionWidth = 2.5f,
    liftRefraction = 0.93f,
    liftRefractionWidth = 0.46f,
    rainbow = 1f,
    depth = false,
    blur = 0.275241852f,
    saturation = 1.37207079f,
    brightness = 4f,
    fill = 1.546875f,
    rim = 0.296875f,
    innerShadow = 1.00520849f,
    innerRadius = 3f,
    shadow = 1f,
    lift = 0.79f,
    iconLift = 0.19f,
    squash = 0.39f,
)

/**
 * Preset Liquid Glass siap pakai: [level], [custom] dan [frosted] diterapkan
 * sekaligus lewat [AppSettings.applyGlassPreset].
 */
enum class GlassPreset(
    val level: Float,
    val custom: GlassCustom,
    val indicator: GlassIndicator,
    val darkCustom: GlassCustom,
    val darkIndicator: GlassIndicator,
    val frosted: Boolean = false,
) {
    /** Tampilan bawaan Zenith. */
    DEFAULT(
        level = 0.13f,
        custom = DEFAULT_GLASS_CUSTOM,
        indicator = DEFAULT_GLASS_INDICATOR,
        darkCustom = DEFAULT_GLASS_CUSTOM,
        darkIndicator = DEFAULT_GLASS_INDICATOR,
    );

    /** Nilai custom preset ini untuk tema terang atau gelap. */
    fun customFor(dark: Boolean): GlassCustom = if (dark) darkCustom else custom

    /** Nilai indikator preset ini untuk tema terang atau gelap. */
    fun indicatorFor(dark: Boolean): GlassIndicator = if (dark) darkIndicator else indicator

    /** True bila pengaturan saat ini sama dengan preset ini, di tema terang maupun gelap. */
    fun matches(level: Float, custom: GlassCustom, indicator: GlassIndicator, frosted: Boolean): Boolean =
        this.level == level && this.frosted == frosted &&
            ((custom == this.custom && indicator == this.indicator) ||
                (custom == darkCustom && indicator == darkIndicator))
}

/**
 * Preset Liquid Glass buatan pengguna: salinan seluruh pengaturan kaca saat
 * disimpan (kejernihan, frosted, efek, indikator, dan ukuran nav bar), diberi
 * nama, lalu disimpan sebagai JSON. Lihat [AppSettings.saveGlassUserPreset].
 */
data class GlassUserPreset(
    val id: String,
    val name: String,
    val level: Float,
    val frosted: Boolean,
    val custom: GlassCustom,
    val indicator: GlassIndicator,
    val bar: GlassBarLayout,
    val popup: GlassPopupSettings? = null,
) {
    /** True bila pengaturan saat ini sama persis dengan preset ini. */
    fun matches(
        level: Float,
        frosted: Boolean,
        custom: GlassCustom,
        indicator: GlassIndicator,
        bar: GlassBarLayout,
    ): Boolean =
        this.level == level && this.frosted == frosted && this.custom == custom &&
            this.indicator == indicator && this.bar == bar
}

/** Setelan kaca popup untuk tema terang dan gelap yang ikut disimpan di preset. */
data class GlassPopupSettings(
    val clarity: Float,
    val blur: Float,
    val tint: Float,
    val shade: Float,
    val clarityDark: Float,
    val blurDark: Float,
    val tintDark: Float,
    val shadeDark: Float,
)

/**
 * Ukuran manual nav bar Liquid Glass: tab bar, pemutar, jarak/posisi, bar yang
 * dilipat, dan kedalaman tepi. Satuan dp (sp untuk teks). Nilai bawaan = tampilan
 * Zenith saat ini. Terpisah dari preset kaca, jadi preset tidak mengubahnya.
 */
data class GlassBarLayout(
    val tabIconSize: Float = 23.5f,
    val tabPadding: Float = 4f,
    val labelGap: Float = 1.5f,
    val pillInset: Float = 4.5f,
    val playerHeight: Float = 42.5f,
    val playerArt: Float = 30f,
    val playerTitleSize: Float = 13f,
    val playerArtistSize: Float = 12f,
    val componentGap: Float = 8.5f,
    val sideMargin: Float = 18f,
    val bottomLift: Float = 6f,
    val inlineGutter: Float = 23.5f,
    val inlineGap: Float = 6f,
    val inlineLift: Float = 7f,
    val edgeDepth: Float = 1.85f,
) {
    val isDefault: Boolean get() = this == DEFAULT

    fun coerced(): GlassBarLayout = copy(
        tabIconSize = tabIconSize.coerceIn(16f, 36f),
        tabPadding = tabPadding.coerceIn(0f, 14f),
        labelGap = labelGap.coerceIn(0f, 8f),
        pillInset = pillInset.coerceIn(0f, 12f),
        playerHeight = playerHeight.coerceIn(32f, 64f),
        playerArt = playerArt.coerceIn(20f, 48f),
        playerTitleSize = playerTitleSize.coerceIn(10f, 18f),
        playerArtistSize = playerArtistSize.coerceIn(9f, 16f),
        componentGap = componentGap.coerceIn(0f, 24f),
        sideMargin = sideMargin.coerceIn(0f, 48f),
        bottomLift = bottomLift.coerceIn(0f, 48f),
        inlineGutter = inlineGutter.coerceIn(0f, 64f),
        inlineGap = inlineGap.coerceIn(0f, 32f),
        inlineLift = inlineLift.coerceIn(0f, 24f),
        edgeDepth = edgeDepth.coerceIn(1f, 3f),
    )

    companion object {
        val DEFAULT = GlassBarLayout()
    }
}

/**
 * Cermin Compose dari ukuran nav bar: dibaca saat composition, layout atau draw
 * sehingga bar ikut berubah begitu slider digeser. Ditulis lewat [AppSettings.setGlassBar].
 */
object GlassBarMetrics {
    private val state = androidx.compose.runtime.mutableStateOf(GlassBarLayout())

    val layout: GlassBarLayout get() = state.value

    internal fun update(value: GlassBarLayout) {
        state.value = value
    }
}

/**
 * Which exclusive output, if any, a track is sent to unchanged. Declared in
 * the order the settings picker lists them; persisted by name, so the order
 * can change freely.
 *
 * Bit-perfect output bypasses the equalizer, loudness normalization,
 * crossfade, Automix, playback speed and software volume: any of them would
 * change the samples. Volume belongs to the DAC.
 *
 * See [com.music.zenith.playback.audio.bitperfect.BitPerfectOutput].
 */
enum class BitPerfectMode {
    OFF,

    /**
     * Zenith's own USB Audio Class driver on libusb: any Android version,
     * volume set on the DAC itself. Requires USB permission.
     */
    USB_DIRECT,

    /** An AAudio exclusive stream to a built-in DAC, for digital audio players. */
    DAP_EXCLUSIVE,

    /** Android 14's bit-perfect mixer for a USB DAC. */
    USB_ANDROID,
}

/**
 * What to keep when a track is saved to the device.
 *
 * Deliberately not [AudioQuality]. That enum budgets a *stream*, and is priced
 * per hour because the same bytes are spent again on every replay. A download is
 * the opposite trade — paid for once, kept, played from disk forever after — so
 * the figure that decides it is what one track costs, and the rung worth
 * defaulting to is the top one rather than the cheap one.
 *
 * The rungs themselves differ too. On the YouTube fallback path a download is
 * Opus-in-WebM (see
 * [StreamResolver.resolveForDownload][com.music.zenith.data.innertube.StreamResolver.resolveForDownload]),
 * while configured sources can supply their own AAC or lossless copy. And
 * [LOSSLESS] has no streaming counterpart at all: it is the only rung that lets
 * a configured source's bit-exact file end up as a file on disk.
 */
enum class DownloadQuality(
    /** Ceiling for the YouTube Opus ladder. [Int.MAX_VALUE] means "whichever rung is best". */
    val maxKbps: Int,
    val label: String,
    val detail: String,
    /** Roughly what one four-minute track costs at this rung, sans unit context. */
    val perTrack: String,
    /** Whether a source's bit-exact file is worth keeping, or a transcode will do. */
    val keepsLossless: Boolean,
) {
    STANDARD(128, "Standard", "~128 kbps Opus · fits more on the device", "~4 MB", false),
    HIGH(Int.MAX_VALUE, "High", "Best audio on offer; source quality first", "~8 MB", false),
    LOSSLESS(
        Int.MAX_VALUE,
        "Lossless",
        "Bit-exact if a source has it, best Opus if not",
        "~35 MB",
        true,
    ),
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark")
}

/**
 * How the app's SF Pro Display is set. [DEFAULT] draws each weight one cut
 * lighter and spaces it to Apple Music's own screens; [LEGACY] is the cut the
 * app shipped with before that, every weight its own and spaced tight.
 */
enum class AppFont { DEFAULT, LEGACY }

/**
 * The accent the user picked for the app: tab bar, active glyphs, sliders,
 * links and selected states. [dark] and [light] are Apple's system colours for
 * each appearance, as ARGB; [onAccent] is what text or a tick on top of the
 * accent is drawn in. [RED] is Apple Music's own and the default.
 */
enum class AccentColor(val dark: Long, val light: Long, val onAccent: Long = 0xFFFFFFFF) {
    RED(0xFFFA243C, 0xFFFA243C),
    ORANGE(0xFFFF9F0A, 0xFFFF9500),
    YELLOW(0xFFFFD60A, 0xFFE6B800, 0xFF000000),
    GREEN(0xFF30D158, 0xFF34C759),
    TEAL(0xFF40C8E0, 0xFF30B0C7),
    BLUE(0xFF0A84FF, 0xFF007AFF),
    INDIGO(0xFF5E5CE6, 0xFF5856D6),
    PURPLE(0xFFBF5AF2, 0xFFAF52DE),
    PINK(0xFFFF375F, 0xFFFF2D55),
    GRAY(0xFF98989D, 0xFF8E8E93),
}

/**
 * Which of the equaliser's two tabs is driving the sound.
 *
 * One at a time rather than both at once: they are two ways of describing the
 * same curve, and summing them would mean a tone pad sitting at dead centre
 * still quietly altering whatever the sliders said.
 */
enum class EqualizerMode {
    /** The tone pad: tilt, contour, and how wide each is. */
    DYNAMIC,

    /** Seven sliders and a preset list. */
    MANUAL,
}

/** Stable persisted ordering for each on-device music library. */
enum class LocalMusicSort {
    TITLE_ASC,
    TITLE_DESC,
    DATE_ADDED,
    DATE_MODIFIED,
}

/**
 * Ordering for the track list on an album or playlist page — the same idea as
 * the Downloads folder's sort, with a date option for the one thing a
 * catalogue row can still be dated by: the position it sits at. A playlist's
 * running order is the order songs were added in — YouTube Music appends each
 * addition at the foot — so read backwards it *is* a date order, newest first.
 * DetailScreen.kt holds the sort itself. Persisted app-wide rather than per
 * page: one choice, kept until the user makes another.
 */
enum class SongSort {
    DEFAULT,
    TITLE_ASC,
    TITLE_DESC,

    /** Artist A to Z, then album, then the running order. */
    ARTIST_ASC,

    /** Album A to Z, then the running order — a release stays in its own track order. */
    ALBUM_ASC,
    DATE_ADDED_ASC,
    DATE_ADDED_DESC,
}

/**
 * App settings, backed by SharedPreferences and exposed as flows.
 *
 * PlaybackService runs in the same process as the UI, so it observes these
 * same flows and applies changes to the live ExoPlayer instance immediately —
 * no restart, no rebinding.
 */
object AppSettings {

    private lateinit var prefs: SharedPreferences

    /** Only for the Discord, WebDAV and SMB secrets — everything else on here is plain prefs. */
    private lateinit var authStore: AuthStore

    /**
     * Quality ceilings, one per kind of connection — the point of the split is
     * that Wi-Fi can stay on Lossless while mobile data is capped. Both
     * default to Lossless; the mobile plan is the user's to budget, not ours
     * to assume.
     */
    val audioQualityWifi = MutableStateFlow(AudioQuality.LOSSLESS)
    val audioQualityCellular = MutableStateFlow(AudioQuality.LOSSLESS)

    /** Allowed duration difference when replacing a playing stream with one from a source. */
    val upgradeLengthSlackSeconds = MutableStateFlow(DEFAULT_UPGRADE_LENGTH_SLACK_SECONDS)

    /**
     * What a saved file should be, answered on its own terms.
     *
     * Kept apart from the two ceilings above on purpose. Those are about what
     * this minute's connection costs, and a download outlives the minute it was
     * started in — capping a permanent file at whichever network happened to be
     * in hand bakes a temporary decision into a lasting artefact, and the
     * reverse (a High ceiling on Wi-Fi implying 35MB FLACs of everything) is
     * just as wrong in the other direction.
     *
     * Data spend on a download is [wifiOnlyDownloads]' problem, not this
     * setting's, which is what lets this one be purely about the file.
     *
     * Defaults to [DownloadQuality.LOSSLESS] because that is what the download
     * path already did on an uncapped connection, and [migrateDownloadQuality]
     * keeps it that way for the people it didn't.
     */
    val downloadQuality = MutableStateFlow(DownloadQuality.LOSSLESS)

    /**
     * Refuse to start a download while the connection charges for data.
     *
     * Metered rather than literally-Wi-Fi, the same test [effectiveAudioQuality]
     * makes, because the thing worth protecting is the bill and not the radio: a
     * tethered hotspot is Wi-Fi that costs money, and an unmetered home
     * connection is worth using whether or not it arrives over Wi-Fi.
     *
     * On by default, and that is a deliberate change of behaviour for anyone
     * updating. [downloadQuality] defaulting to Lossless means a tap that used
     * to spend four megabytes of mobile data can now spend thirty-five, and of
     * the two ways to get that wrong — silently overspending a data plan, or
     * refusing with a sentence naming the switch that would allow it — only the
     * second is recoverable by the person it happens to.
     */
    val wifiOnlyDownloads = MutableStateFlow(true)

    /**
     * Keep ordinary downloads in Music/BitChord where other music apps can see
     * them. Off (the default) keeps downloads in this app's private storage.
     * HLS downloads always stay private because they are a playlist package,
     * not one portable audio file.
     */
    val exportDownloads = MutableStateFlow(false)

    /**
     * Check the playlists downloaded whole for newly added songs and download
     * them, in the background. Off by default: it spends data and storage
     * without being asked each time. See [com.music.zenith.download.PlaylistSync].
     */
    val syncDownloadedPlaylists = MutableStateFlow(false)

    /**
     * Keep every liked song downloaded: the account's Liked Music is fetched
     * whole once, then each new like follows it. Off by default for the same
     * reason as [syncDownloadedPlaylists], which does the work for it — see
     * [com.music.zenith.download.PlaylistSync].
     */
    val downloadLikedSongs = MutableStateFlow(false)

    /** Whether the active network charges for data. `null` while offline. */
    val meteredConnection = MutableStateFlow<Boolean?>(null)

    // `losslessAudio` used to live here, behind a "Prefer lossless" switch on
    // the Sources screen. It is gone: sources are asked for their best and each
    // degrades on its own terms, so the switch's only real effect was to ask a
    // module for a worse file than it was holding. See
    // [SourceResolver.requestForNow][com.music.zenith.data.sources.SourceResolver.requestForNow],
    // which now reads [effectiveAudioQuality] and nothing else.

    val crossfadeSeconds = MutableStateFlow(0)

    /**
     * Crossfade juga saat pendengar menekan next/previous: lagu yang ditinggalkan
     * memudar sementara lagu tujuan naik, dan cover ikut melebur dari gambar
     * terakhir ke gambar lagu baru. Berdiri sendiri, tidak bergantung pada
     * [crossfadeSeconds] (kalau 0, skip memakai durasi bawaan).
     */
    val crossfadeOnSkip = MutableStateFlow(true)

    /**
     * Lama crossfade skip yang sedang berjalan, dalam ms; 0 selain saat itu.
     * Dibaca player untuk menyamakan durasi dissolve cover dengan audionya.
     */
    val skipCrossfadeMs = MutableStateFlow(0L)

    /**
     * Lama mix/crossfade yang sedang berjalan, dalam ms; 0 selain saat itu.
     * Dibaca UI agar transisi cover berjalan sepanjang mix.
     */
    val mixFadeMs = MutableStateFlow(0L)

    /**
     * Cover lagu tujuan selama mix/crossfade berjalan; null selain saat itu.
     * Sleeve pindah ke cover ini sejak mix mulai, bukan menunggu lagu berganti.
     */
    val mixIncomingArtworkUrl = MutableStateFlow<String?>(null)

    /**
     * Lets Automix's analyzer decide the transition's timing and length
     * from each track's tempo, energy and structure, replacing the fixed
     * [crossfadeSeconds] window rather than needing it set to anything first
     * — [crossfadeSeconds] only matters here as a fallback while a pair is
     * still being analysed. Off by default: analysis costs a background
     * decode per track.
     *
     * See [com.music.zenith.playback.smart.TransitionPlanner].
     */
    val smartFadeEnabled = MutableStateFlow(false)

    /** The CPU budget used by Beat This! and vocal analysis for Automix. */
    val automixPerformanceMode = MutableStateFlow(AutomixPerformanceMode.BALANCED)

    /** Panjang dan gaya transisi Automix pilihan pendengar; AUTO menyerahkannya ke planner. */
    val automixTransitionLength = MutableStateFlow(AutomixTransitionLength.AUTO)
    val automixTransitionStyle = MutableStateFlow(AutomixTransitionStyle.AUTO)
    val skipSilence = MutableStateFlow(false)

    /** Requested PCM representation at the Android AudioTrack boundary. */
    val outputPcmMode = MutableStateFlow(OutputPcmMode.PCM_16)

    /** Prefer an attached USB audio output over the system's normal route. */
    val preferUsbDac = MutableStateFlow(false)

    /** Unprocessed output to a DAC; see [BitPerfectMode]. */
    val bitPerfectMode = MutableStateFlow(BitPerfectMode.OFF)

    /**
     * Lets direct USB play to a DAC with no volume control Zenith can set:
     * full scale, with the DAC's own knob (if any) the only volume. Off unless
     * the listener accepts a second warning.
     */
    val usbAllowFixedVolume = MutableStateFlow(false)

    /**
     * Lets the exclusive output convert a track its DAC can't take as it is, to
     * the DAC's highest format. Off, such a track goes to normal output and no
     * sample on the exclusive path is ever changed.
     */
    val convertForLimitedDac = MutableStateFlow(false)

    /**
     * Level every track to the same loudness, using YouTube's own
     * normalization figure for it — see
     * [com.music.zenith.playback.PlaybackService.setupLoudnessEnhancer].
     *
     * On by default, which is the one genuinely contentious thing about it.
     * The case for it: a queue drawn from several sources is a queue of
     * several mastering eras, and the gap between a 1980s CD transfer and a
     * modern master is routinely fifteen decibels — loud enough that the
     * listener's own volume control is the wrong tool, because the setting
     * that suits one track hurts at the next. Every streaming service
     * normalizes by default for the same reason.
     *
     * The case against it is that a constant gain is still a multiplication,
     * so this is the first thing in Zenith that is *on* out of the box and
     * alters samples. Rather than hide that, the Audio Pipeline readout names
     * it: its Bit-exact row reports the first stage in the chain that is
     * altering samples, and switching this off is the first thing a listener
     * chasing an untouched signal would do.
     */
    val loudnessNormalization = MutableStateFlow(true)

    /** Skip loudness normalization while the active output is the phone's own speaker. */
    val loudnessOffOnSpeaker = MutableStateFlow(true)

    /**
     * Whether a source offering a Dolby Atmos rendition is allowed to serve it.
     *
     * On by default: where the device can decode it, Atmos is the premium
     * rendition the catalogue holds and the one most people are paying a
     * subscription for.
     *
     * Off is a real preference and not just a safety valve. Atmos is E-AC-3,
     * which is *lossy* — a track with an Atmos master is frequently also held
     * as a FLAC, and someone listening on wired headphones may well prefer the
     * bit-exact stereo copy to a spatial mix their output can't render. Turning
     * this off is how they say so; see
     * [ModuleSource.unplayable][com.music.zenith.data.sources.ModuleSource],
     * which is where the refusal is applied.
     *
     * Independent of whether the device *can* decode it — that question is
     * [DeviceCodecs.playsDolbyAtmos][com.music.zenith.data.sources.DeviceCodecs],
     * and the two are deliberately not folded together: this one is the
     * listener's answer, is persisted, and must survive being read on a phone
     * that cannot honour it (a restored backup, a swapped device) without
     * quietly rewriting itself.
     */
    val dolbyAtmos = MutableStateFlow(true)

    /**
     * Play a YouTube-queued track straight from an addon ranked above YouTube,
     * rather than starting it on YouTube and swapping up mid-song.
     *
     * Also narrows read-ahead to the next track only, and only once the
     * playing one is within [DirectSourceGate.WINDOW_MS][com.music.zenith.playback.DirectSourceGate.WINDOW_MS]
     * of its transition — see [DirectSourceGate][com.music.zenith.playback.DirectSourceGate].
     * Automix analysis is untouched: it keeps reading its own YouTube Opus copy.
     */
    val directSourceStream = MutableStateFlow(false)

    /**
     * The listener says their account has YouTube Premium: take the signed-in
     * route that reaches Premium's ~256kbps Opus (itag 774) instead of the
     * anonymous 251. See
     * [InnerTubeXResolver.extract][com.music.zenith.data.innertube.InnerTubeXResolver.extract].
     *
     * Off by default and asked rather than detected: nothing InnerTubeX
     * exposes confirms the entitlement, and claiming it for an account
     * without Premium only costs that account the faster anonymous route.
     */
    val youtubePremiumAudio = MutableStateFlow(false)

    /**
     * Widens stereo output via [com.music.zenith.playback.SpatialAudioProcessor],
     * a stereo widening + cross-feed effect running inside ExoPlayer's own
     * pipeline. Not true object-based spatial audio — YouTube only ever hands
     * us a stereo stream, so there's no Atmos-style source to render.
     */
    val spatialAudio = MutableStateFlow(false)

    /**
     * Per-track override of [spatialAudio], keyed by media id and saved the
     * moment the player menu's row is tapped. A track without an entry
     * follows the global switch.
     */
    val spatialAudioByTrack = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    /** Titik mix keluar/masuk pilihan pendengar per lagu; lagu tanpa entri mengikuti Automix. */
    val mixPointsByTrack = MutableStateFlow<Map<String, MixPoints>>(emptyMap())

    /** Pengaturan transisi per pasangan lagu ("idKeluar>idMasuk"); pasangan tanpa entri mengikuti pengaturan global. */
    val mixPairConfigs = MutableStateFlow<Map<String, MixPairConfig>>(emptyMap())

    /** Id playlist (tanpa awalan "VL") yang dibuat sebagai Mix: hanya di sana pilihan transisi custom berlaku. */
    val mixPlaylistIds = MutableStateFlow<Set<String>>(emptySet())

    /** Halaman mix -> browseId playlist salinannya yang disimpan lewat tombol +. */
    val mixSavedCopies = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Pasangan lagu ("idKeluar>idMasuk") yang sedang diputar dari playlist Mix; hanya pasangan ini yang boleh diedit. */
    val mixCustomizablePair = MutableStateFlow<String?>(null)

    /** True selama editor transisi terbuka; controller hanya menyusun pratinjau transisi berikutnya saat itu. */
    val mixEditorWanted = MutableStateFlow(false)

    /** Transisi berikutnya yang sudah diletakkan untuk editor, atau null bila editor tertutup atau belum ada rencana. */
    val mixPreview = MutableStateFlow<MixTransitionView?>(null)

    /** Permintaan editor untuk memutar atau menghentikan pratinjau suara transisi; controller mengambilnya pada tick berikutnya. */
    val mixPreviewRequest = MutableStateFlow<MixPreviewRequest?>(null)

    /** True selama pratinjau suara transisi diputar. */
    val mixPreviewPlaying = MutableStateFlow(false)

    /**
     * The app's own equaliser, master switch.
     *
     * Separate from the system equaliser row beside it, which is still there and
     * still opens the device's panel. The two stack rather than compete — this
     * one runs inside ExoPlayer before the sink, that one hangs off the audio
     * session after it — so someone who prefers their OEM's can leave this off
     * and lose nothing.
     */
    val equalizerEnabled = MutableStateFlow(false)

    /** Which tab is driving it. */
    val equalizerMode = MutableStateFlow(EqualizerMode.DYNAMIC)

    /** Tone pad, horizontal: warm at -5, bright at +5. */
    val equalizerToneX = MutableStateFlow(0)

    /** Tone pad, vertical: scooped at -5, mid-forward at +5. */
    val equalizerToneY = MutableStateFlow(0)

    /** Tone pad bandwidth: Broad when false, Focused when true. */
    val equalizerFocused = MutableStateFlow(false)

    /** Left/right trim, -1 hard left to +1 hard right. Applies to both tabs. */
    val equalizerBalance = MutableStateFlow(0f)

    /** The manual tab's seven gains, in decibels, low to high. */
    val equalizerBands = MutableStateFlow(EqualizerPreset.FLAT.bands)

    /**
     * Which preset the bands currently are, or [EqualizerPreset.CUSTOM].
     *
     * Derived from [equalizerBands] rather than independent of it — see
     * [setEqualizerBands] — so a slider dragged back to where a preset left it
     * makes the row say that preset's name again instead of "Custom" forever.
     */
    val equalizerPreset = MutableStateFlow(EqualizerPreset.FLAT)

    /**
     * Laju efektif yang dibaca mesin pemutar (= [playbackRate] x [playbackTempo]).
     * Jangan diubah langsung dari UI: pakai [setPlaybackRate] / [setPlaybackTempo].
     */
    val playbackSpeed = MutableStateFlow(1.0f)

    /** Speed: laju DAN pitch berubah bersama (seperti piringan hitam). 1.0 = normal. */
    val playbackRate = MutableStateFlow(1.0f)

    /** Tempo: hanya laju yang berubah, pitch tetap. 1.0 = normal. */
    val playbackTempo = MutableStateFlow(1.0f)
    val themeMode = MutableStateFlow(ThemeMode.DARK)

    /** Lagu berikutnya ikut tampil sebagai video. */
    val keepVideoMode = MutableStateFlow(false)

    /** Halaman artis tetap gelap walau tema app terang. */
    val artistPageAlwaysDark = MutableStateFlow(false)
    val appFont = MutableStateFlow(AppFont.DEFAULT)
    val accentColor = MutableStateFlow(AccentColor.RED)

    /** Keep playing similar music once the queue runs out. */
    val autoplay = MutableStateFlow(true)

    /** Whether the queue is held in shuffled order (Mix button). */
    val shuffleEnabled = MutableStateFlow(false)

    /** Repeat mode for the player — Off, All, or One. */
    val repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)

    /** Put the playing track's codec, bitrate and sample rate on the player. */
    val showNerdStats = MutableStateFlow(false)

    /** Show the output / Listen Together pill under the player's transport. */
    val showListenTogetherButton = MutableStateFlow(false)

    /** Show a Listen Together tab in the bottom navigation bar. Never on together with [showRadioTab]. */
    val showListenTogetherTab = MutableStateFlow(false)

    /** Show a Radio tab in the bottom navigation bar. Never on together with [showListenTogetherTab]. */
    val showRadioTab = MutableStateFlow(true)

    /** Search sebagai lingkaran terpisah di glass nav bar; mati = Search jadi tab keempat di dalam pil. */
    val searchTabSeparate = MutableStateFlow(false)

    /** Freezes the main player's mesh gradient instead of letting it drift/crossfade. */
    val reduceAnimation = MutableStateFlow(false)

    /** Cover pemutar bergeser/menyapu ke lagu baru saat ganti lagu; mati = cover langsung berganti. */
    val coverSlideAnimation = MutableStateFlow(true)

    /** Efek cover "cair" (morph shader AGSL) menggantikan sapuan geser; hanya aktif di API 33+ dan bila [coverSlideAnimation] hidup. */
    val coverFluidAnimation = MutableStateFlow(false)

    /**
     * Efek penuh (cair/geser) hanya menyala saat Automix atau crossfade berjalan.
     * Ganti lagu manual (next/prev) memakai transisi ringan. Hanya bermakna bila
     * [coverSlideAnimation] hidup.
     */
    val coverMixOnlyEffects = MutableStateFlow(false)

    /**
     * Whether the welcome pages (party name, then YouTube sign-in) have been
     * through. Absent rather than true for anyone updating from a build that
     * had no onboarding, so they get it once too — they have no party name yet.
     */
    val onboardingComplete = MutableStateFlow(false)

    /** Requests a sustained high-refresh UI. Off keeps Android's automatic policy. */
    val highPerformanceMode = MutableStateFlow(false)

    /** Preferred UI refresh rate while [highPerformanceMode] is enabled. */
    val performanceRefreshRate = MutableStateFlow(DEFAULT_PERFORMANCE_REFRESH_RATE)

    /** Stop playback when the app is swiped away from the recent apps screen. */
    val stopOnTaskRemoved = MutableStateFlow(true)

    /** Fade the music out gently when paused instead of cutting it off instantly. */
    val smoothPause = MutableStateFlow(true)

    /** Pause playback automatically when the media volume is turned all the way down to zero. */
    val pauseOnZeroVolume = MutableStateFlow(false)

    /** Hides the volume slider on the main player, leaving the rest of the layout to reflow. */
    val hideVolumeBar = MutableStateFlow(false)

    /** Hides the device status bar (clock, battery, notifications) while the main player is open. */
    val hideStatusBarInPlayer = MutableStateFlow(false)

    /** Keeps the screen awake while Now Playing is open. */
    val keepScreenOn = MutableStateFlow(false)

    /** Resumes playback when Bluetooth headphones or a speaker connect, unless paused by the listener. */
    val autoPlayOnBluetoothConnection = MutableStateFlow(false)

    /** Hides the "Playing from" / "Played by" caption at the top of the main player. */
    val hideSongStatus = MutableStateFlow(false)

    val showQueueHistory = MutableStateFlow(false)

    /** Swiping a song row plays it next instead of adding it to the end of the queue. */
    val swipeToPlayNext = MutableStateFlow(false)

    /** Once a song has been suggested or played this session, AutoPlay won't offer it again. */
    val dontRepeatSuggestions = MutableStateFlow(false)

    /** Analyzes audio waveform/envelope to align matching playback moment between versions. */
    val smartVersionAlignment = MutableStateFlow(true)

    /** Music video diputar sebagai versi audionya — lihat [com.music.zenith.playback.MusicOnlyPlayback]. */
    val autoMusicOnly = MutableStateFlow(true)

    /** Removes the Recents row from Home. */
    val hideHomeRecents = MutableStateFlow(false)

    /** Replaces the Home logo and wordmark with a plain "Home" title. */
    val hideHomeBranding = MutableStateFlow(false)

    /** Shows the Zenith mark on the shared lyrics card. */
    val lyricsCardLogo = MutableStateFlow(true)

    /** Shows the playing track's quality (Dolby Atmos, Hi-Res Lossless, Lossless) under the artist on the shared lyrics card. */
    val lyricsCardQuality = MutableStateFlow(true)

    /** Removes music videos from Home, plus any row left with nothing else in it. */
    val hideHomeVideos = MutableStateFlow(false)

    /** Removes the Top Picks for You row from Home. */
    val hideHomeTopPicks = MutableStateFlow(false)

    /** Removes the mood row from Home. The Moods page in Explore stays. */
    val hideHomeMoods = MutableStateFlow(false)

    /** Shows every music video as a square, see [VideoThumbnails]. */
    val squareVideoCovers = MutableStateFlow(true)

    /** Never plays the music video in the player: a video track shows its cover instead. */
    val stillVideoCovers = MutableStateFlow(false)

    /** The listener's own order and hidden rows on Home. Empty keeps the built-in order. */
    val homeLayout = MutableStateFlow(HomeLayout())

    /** The Artists shelf in Library: false is the two-across grid, true is one row that scrolls sideways. */
    val libraryArtistsRow = MutableStateFlow(false)

    /** The listener's own order and hidden rows on the Library tab. Empty keeps the built-in order. */
    val libraryLayout = MutableStateFlow(HomeLayout())

    /** Drops haze blur (status bar, mini player, bottom fade, lyrics focus) for a solid-fill look. */
    val reduceDynamicBlur = MutableStateFlow(false)

    /** Real backdrop-sampled glass (blur, lens refraction) on the floating nav bar, Android 12+ only. */
    val liquidGlass = MutableStateFlow(false)

    /**
     * Saat [liquidGlass] mati: efek kaca tetap dipakai di semua UI kecuali nav bar
     * dan mini player, yang tetap memakai material non-glass.
     */
    val glassOutsideNavBar = MutableStateFlow(false)

    /**
     * Menurunkan Liquid Glass menjadi frosted glass: tetap blur + tint + rim,
     * tetapi tanpa lensa refraksi, chromatic aberration, dan shadow. Jauh lebih
     * ringan di HP spek rendah. Hanya berlaku saat [liquidGlass] aktif.
     */
    val frostedGlass = MutableStateFlow(false)

    /** Kejernihan Liquid Glass sebagai slider (Clear ... Balanced ... Frosted). Hanya berlaku saat [liquidGlass] aktif. */
    val glassClarity = MutableStateFlow(GlassClarity(GlassPreset.DEFAULT.level))

    /** Kejernihan, blur, dan tint khusus popup; terpisah dari nav bar. */
    val popupGlassClarityLevel = MutableStateFlow(POPUP_CLARITY_DEFAULT)
    val popupGlassBlur = MutableStateFlow(1f)
    val popupGlassTint = MutableStateFlow(POPUP_TINT_DEFAULT_LIGHT)
    val popupGlassClarityLevelDark = MutableStateFlow(POPUP_CLARITY_DEFAULT)
    val popupGlassBlurDark = MutableStateFlow(1f)
    val popupGlassTintDark = MutableStateFlow(POPUP_TINT_DEFAULT_DARK)
    val popupGlassShade = MutableStateFlow(com.music.zenith.ui.components.POPUP_SHADE_DEFAULT)
    val popupGlassShadeDark = MutableStateFlow(com.music.zenith.ui.components.POPUP_SHADE_DEFAULT_DARK)

    /** Pengaturan manual tiap efek Liquid Glass (blur, refraksi, pelangi, tepi, bayangan, kualitas). */
    val glassCustom = MutableStateFlow(GlassPreset.DEFAULT.custom)

    /** Pengaturan indikator pilihan pada tab bar (lengkung saat diam, refraksi, tepi, bayangan, gerak). */
    val glassIndicator = MutableStateFlow(GlassPreset.DEFAULT.indicator)

    /** Preset Liquid Glass buatan pengguna, urut dari yang pertama disimpan. */
    val glassUserPresets = MutableStateFlow<List<GlassUserPreset>>(emptyList())

    /**
     * Blurs what scrolls under the status bar and the top controls, easing out
     * just below them, instead of fading it to the page colour. A Liquid Glass
     * option, honoured only while [liquidGlass] is on. Off by default: it costs
     * frames. Reduce dynamic blur overrides it.
     */
    val progressiveBlur = MutableStateFlow(false)

    /** Blurs unfocused lyric lines, keeping the active line sharp. */
    val lyricsBlur = MutableStateFlow(true)

    /**
     * Efek lirik LiquidFlow (sapuan kata). Nyala: efek Motion dipakai. Mati:
     * efek lirik bawaan. Tidak dipengaruhi oleh Reduce animation.
     */
    val liquidFlow = MutableStateFlow(true)

    /**
     * Partikel berkilau di sekitar huruf yang ditahan pada efek LiquidFlow.
     * Hanya berlaku saat [liquidFlow] nyala.
     */
    val lyricsSparkle = MutableStateFlow(true)

    /** Animasi lirik Glow Wave. */
    val glowWave = MutableStateFlow(false)

    /** Kombinasi Lumina + LiquidFlow. */
    val luminaFlow = MutableStateFlow(false)

    /**
     * Positive values delay synced lyrics; negative values bring them forward.
     * This is the offset of the track now playing, saved for that track alone;
     * [setLyricsOffsetTrack] points it at whichever track the player is on.
     */
    val lyricsOffsetMs = MutableStateFlow(0)
    private var lyricsOffsetByTrack: Map<String, Int> = emptyMap()
    private var lyricsOffsetTrackId: String? = null

    /** true = [lyricsOffsetMs] berlaku untuk semua lagu, bukan per lagu. */
    val lyricsOffsetGlobal = MutableStateFlow(false)
    private var lyricsOffsetGlobalMs: Int = 0

    /**
     * Which language the lyrics translate button translates *into*.
     *
     * Blank — the default — means "whatever the app is set to", and is stored
     * as blank rather than resolved once: someone who has never touched this
     * has expressed no preference, and switching the app to Spanish should
     * carry their lyrics with it rather than leaving them on the English they
     * happened to be reading the day the setting was written.
     */
    val translationLanguage = MutableStateFlow("")

    /**
     * Lyrics translation through AI providers (Gemini, Groq, OpenRouter), in
     * priority order. The API keys live in the encrypted [AuthStore]; the
     * switches, models and order are plain prefs. Off, or without any key, the
     * built-in translation is used exactly as before.
     */
    val aiTranslate = MutableStateFlow(AiTranslateConfig())

    /**
     * Plays a looping video behind the cover art on the player when one is
     * published for the track — Spotify's Canvas, Apple's motion artwork.
     *
     * Costs a video stream on top of the audio one and reaches three
     * services that have nothing to do with playback, so it stays a switch —
     * but it is the better default, and most tracks resolve to no canvas at
     * all. See [CanvasRepository][com.music.zenith.data.canvas.CanvasRepository].
     */
    val animatedCanvas = MutableStateFlow(true)

    /**
     * Whether [animatedCanvas] is allowed to actually stream on a metered
     * connection, as distinct from the switch that turns the feature off
     * altogether.
     *
     * Off by default. A canvas clip loops for as long as its track plays,
     * and every loop past the first re-fetches the same few seconds of video
     * — see [CanvasCache][com.music.zenith.data.canvas.CanvasCache] for why
     * that costs network at all rather than being answered from a buffer —
     * so a few-second clip behind a four-minute track on cellular is not a
     * flat video cost, it is that cost repeated dozens of times per song.
     * That is the shape of the reported 8GB day: still art costs nothing
     * here and stays up regardless of this setting.
     */
    val canvasOverCellular = MutableStateFlow(false)

    /** Automatically collapses the lower controls after Spotify Canvas settles. */
    val spotifyCanvasAutoHide = MutableStateFlow(true)

    /** Tries Spotify before Apple Music and the other animated-art providers. */
    val prioritizeSpotifyCanvas = MutableStateFlow(false)

    /**
     * The order the animated-cover providers are asked in. The first to answer
     * with a clip that matches the track wins. A full permutation of
     * [CanvasProvider.entries]. Replaces the old [prioritizeSpotifyCanvas]
     * switch, which is only read once to seed this on upgrade.
     */
    val canvasProviderOrder = MutableStateFlow(CanvasProvider.defaultOrder)

    /** Urutan lengkap termasuk penyedia yang dimatikan; dipakai dialog pengaturan. */
    val canvasProviderFullOrder = MutableStateFlow(CanvasProvider.defaultOrder)

    /** Penyedia canvas yang dimatikan. Zenith tidak pernah masuk ke sini. */
    val canvasDisabledProviders = MutableStateFlow(emptySet<CanvasProvider>())

    /**
     * Secondary artist art: a user-hosted artist-signature API used only when
     * Apple Music has no title logo. Blank URL means unconfigured and the
     * lookup is skipped entirely — there is no hosted default.
     */
    val signatureApiEnabled = MutableStateFlow(false)
    val signatureApiUrl = MutableStateFlow("")

    /**
     * Blows the player's cover art out to a full-bleed banner running off the
     * top of the screen, rather than sitting it in a square card.
     *
     * The treatment motion artwork has always had, applied to still sleeves too.
     * Off restores the card: the sleeve keeps its corners, its shadow and its
     * shrink-while-paused, and only a clip goes full-bleed. Phones only either
     * way — see the hero notes in
     * [NowPlayingScreen][com.music.zenith.ui.player.NowPlayingScreen].
     */
    val fullBleedArtwork = MutableStateFlow(true)

    /** Keeps a full-screen Spotify Canvas playing, blurred live, behind the lyrics and queue. */
    val canvasLiveBlurPanels = MutableStateFlow(false)

    /**
     * Behind the lyrics and queue, a full-screen Spotify Canvas normally leaves
     * a blur of its last frame. On, the player's default backdrop is used
     * instead: the legacy mesh when that is on, else the blurred cover.
     */
    val canvasPanelDefaultBackdrop = MutableStateFlow(false)

    /**
     * Puts v1.5's backdrop back on the player: four quantised blobs drifting
     * behind the whole screen, rather than the artwork's own colours hung off
     * the sleeve's bottom edge.
     *
     * Off by default, because the current backdrop replaced it for two reasons
     * that have not gone away — see [ArtworkMesh][com.music.zenith.ui.player.ArtworkMesh]
     * for the colour one (a cover that is nine-tenths black with a red stripe
     * comes back from the quantiser as a red screen) and
     * [ArtworkMeshBackdrop][com.music.zenith.ui.player.ArtworkMeshBackdrop]
     * for the cost one (blobs that drift are a full-screen blur redrawn while
     * they move, where a mesh is drawn once per track and then composited).
     * Kept as a switch because people asked for the old look back, and neither
     * reason is one a listener has to agree with.
     */
    val legacyMeshGradient = MutableStateFlow(false)

    /** Apple Music-style smooth, deeper artwork blur backdrop behind player controls. */
    val appleMusicBlur = MutableStateFlow(false)
    val swiftAnimation = MutableStateFlow(true)

    /** Restores the expanded player to the surface the listener left open. */
    val lastPlayerScreen = MutableStateFlow(LastPlayerScreen.MAIN)

    /**
     * Time-synced lyrics on the player, lit up as they are sung.
     *
     * On by default — it is most of the point of the player screen — but it
     * reaches third-party lyric databases for every track played, so it stays
     * a switch, and [lyricsSources] narrows which of them get asked.
     */
    val syncedLyrics = MutableStateFlow(true)

    /** Baris lirik aktif di bawah judul dan artis pada pemutar utama. */
    val lyricStrip = MutableStateFlow(true)

    /** The databases [syncedLyrics] may ask. Empty is the same as off. */
    val lyricsSources = MutableStateFlow(LyricsSource.offered.toSet())

    /**
     * The order [lyricsSources] are asked in — see [LyricsRepository][com.music.zenith.data.lyrics.LyricsRepository]:
     * every enabled source is asked at once, but a higher-priority one still
     * pending is never preempted by a lower one that happened to answer first.
     * Reordered from Settings, so this is a full permutation of
     * [LyricsSource.offered] rather than a subset — enabling and ordering are
     * independent choices.
     */
    val lyricsSourceOrder = MutableStateFlow<List<LyricsSource>>(LyricsSource.offered)

    /**
     * Off, the highest-priority source to answer at all is taken as the
     * lyrics, word-synced or not. On, a merely line-synced answer is held as
     * a fallback while the rest of [lyricsSourceOrder] is still checked for a
     * word-synced one — worth the extra network calls to some, not to others,
     * which is why it defaults off rather than being how [LyricsRepository]
     * always behaved.
     */
    val prioritizeSyllableSync = MutableStateFlow(false)

    /** User-issued credential required by api.paxsenix.org. */
    val paxSenixApiKey = MutableStateFlow("")

    /**
     * Disk budget for cached audio. [AudioCache][com.music.zenith.playback.AudioCache] evicts past it.
     * [UNLIMITED_CACHE_LIMIT_BYTES] means no ceiling of the app's own.
     */
    val audioCacheLimitBytes = MutableStateFlow(DEFAULT_CACHE_LIMIT_BYTES)

    /**
     * Disk budget for animated cover (canvas) clips, separate from the song
     * cache. [CanvasCache][com.music.zenith.data.canvas.CanvasCache] evicts
     * the least recently used clips past it.
     */
    val canvasCacheLimitBytes = MutableStateFlow(DEFAULT_CANVAS_CACHE_LIMIT_BYTES)

    /**
     * Whether Library's "On device" shelf carries the Cached songs folder —
     * the YouTube and JioSaavn tracks the song cache is holding. Off by
     * default: the cache is an implementation detail most people never need
     * to look inside.
     */
    val showCacheFolder = MutableStateFlow(false)

    // ── Replay ──────────────────────────────────────────────────────────────

    /**
     * Whether Replay may work out a genre chart.
     *
     * Its own switch because it is the one part of Replay that isn't purely
     * local: everything else on that page is counted on this device and never
     * leaves it, while a genre has to be looked up by artist name — see
     * [ArtistFacts][com.music.zenith.data.stats.ArtistFacts]. On by default,
     * since it sends a name and nothing else and the answer is what makes a
     * quarter of the page exist; off, the genre chart simply isn't drawn.
     */
    val replayGenres = MutableStateFlow(true)

    // ── Library ─────────────────────────────────────────────────────────────

    /** Hides short clips, recorder output and non-music formats from Local Music. */
    val filterNonMusicAudio = MutableStateFlow(true)

    val localMusicSort = MutableStateFlow(LocalMusicSort.TITLE_ASC)
    val downloadedMusicSort = MutableStateFlow(LocalMusicSort.TITLE_ASC)
    val localMusicViewType = MutableStateFlow(LibraryViewType.LIST)
    val downloadedMusicViewType = MutableStateFlow(LibraryViewType.LIST)
    /** Layout used by the Recents shelf on Play; compact tracks are the default. */
    val librarySort = MutableStateFlow(LibrarySort.DEFAULT)

    /**
     * Each album/playlist page's track-list order, keyed by browse id —
     * Spotify-style, every page keeps its own. A page never touched reads as
     * [SongSort.DEFAULT].
     */
    val detailSongSorts = MutableStateFlow<Map<String, SongSort>>(emptyMap())

    /** Empty means every MediaStore folder; otherwise this is a persisted SAF tree URI. */
    val localMusicFolderUri = MutableStateFlow("")

    /** Empty means the default destination; otherwise a persisted SAF tree URI downloads are written into. */
    val downloadFolderUri = MutableStateFlow("")

    // ── WebDAV ────────────────────────────────────────────────────────────

    /**
     * Remote music library over WebDAV (e.g. Nextcloud's Music folder).
     *
     * The URL and username live in plain prefs like every other setting; the
     * password is mirrored out of [AuthStore] so it stays encrypted at rest
     * and out of backup exports — see [exportPrefs]. Empty URL means
     * unconfigured, and the library simply reads as empty.
     */
    val webdavUrl = MutableStateFlow("")
    val webdavUsername = MutableStateFlow("")
    val webdavPassword = MutableStateFlow("")

    // ── SMB ───────────────────────────────────────────────────────────────

    /**
     * Remote music library on an SMB file share (a NAS, a Windows box).
     *
     * Stored like the WebDAV settings: host, share, base folder and username
     * in plain prefs, the password mirrored out of [AuthStore] so it stays
     * encrypted at rest and out of backup exports. Empty host or share means
     * unconfigured, and the library simply reads as empty.
     */
    val smbHost = MutableStateFlow("")
    val smbShare = MutableStateFlow("")
    val smbBasePath = MutableStateFlow("")
    val smbUsername = MutableStateFlow("")
    val smbPassword = MutableStateFlow("")

    /**
     * Browse ids of the playlists pinned to the top of the Library tab, in the
     * order they were pinned.
     *
     * A [List] rather than a [Set]: pin order is part of what a pin means here —
     * the whole point is a small, hand-picked front row, and a set would leave
     * that order to hash iteration. Capped at [MAX_PINNED_PLAYLISTS] by
     * [togglePinnedPlaylist], the only way this is ever written.
     */
    val pinnedPlaylists = MutableStateFlow<List<String>>(emptyList())

    /** How many playlists [pinnedPlaylists] can hold at once. */
    const val MAX_PINNED_PLAYLISTS = 6

    /**
     * What a pinned playlist's Library card is drawn from when no Library shelf
     * holds that playlist — a Spotify account's, which lives on its own page.
     */
    data class PinnedCard(val title: String, val subtitle: String, val thumbnailUrl: String?)

    /** The [PinnedCard] of each pin that needs one, keyed by browse id. */
    val pinnedCards = MutableStateFlow<Map<String, PinnedCard>>(emptyMap())

    // ── Scrobbling ──────────────────────────────────────────────────────

    /** One release gate shared by the settings UI and the playback service. */
    val scrobblingAvailable = true

    val lastfmEnabled = MutableStateFlow(false)
    val lastfmUsername = MutableStateFlow("")
    val lastfmSessionKey = MutableStateFlow("")
    val lastfmApiKey = MutableStateFlow("")
    val lastfmSecret = MutableStateFlow("")
    val lastfmEndpoint = MutableStateFlow("")
    val lastfmScrobbleEnabled = MutableStateFlow(false)
    val lastfmNowPlaying = MutableStateFlow(false)
    val lastfmPrimaryArtistOnly = MutableStateFlow(false)
    val scrobbleMinDuration = MutableStateFlow(30)
    val scrobbleDelayPercent = MutableStateFlow(0.5f)
    val scrobbleDelaySeconds = MutableStateFlow(180)
    val listenBrainzEnabled = MutableStateFlow(false)
    val listenBrainzToken = MutableStateFlow("")
    val listenBrainzPrimaryArtistOnly = MutableStateFlow(false)
    val spotifySpdcToken = MutableStateFlow("")

    // ── Discord Rich Presence ───────────────────────────────────────────

    /**
     * The connected Discord account's token, mirrored out of [AuthStore] so
     * [PlaybackService][com.music.zenith.playback.PlaybackService] can pick
     * up a login without polling for one. Empty means not connected.
     *
     * Only the mirror is here — the persisted copy is encrypted, because unlike
     * a scrobbler key this one is the account itself.
     */
    val discordToken = MutableStateFlow("")

    /**
     * Nama dan foto profil buatan pengguna, hanya berlaku di aplikasi ini dan
     * menggantikan milik Google. [owner] mengikat override ke satu akun
     * (lihat [profileOwnerOf]) supaya tidak muncul di akun lain.
     */
    data class ProfileOverride(val owner: String = "", val name: String = "", val photoPath: String = "")

    val profileOverride = MutableStateFlow(ProfileOverride())

    fun profileOwnerOf(email: String?): String = email.orEmpty().ifBlank { "default" }

    /**
     * Who the token belongs to, cached at login. Kept so the settings screen
     * can show the account without a round trip every time it opens, and can
     * still show it offline.
     */
    val discordUsername = MutableStateFlow("")
    val discordName = MutableStateFlow("")
    val discordAvatar = MutableStateFlow("")

    val discordRpcEnabled = MutableStateFlow(true)

    /** Put the track title on the bold profile line, in place of the artist. */
    val discordUseDetails = MutableStateFlow(false)

    /** Show measured Hi-Res, Lossless, or Dolby specs on the presence card. */
    val discordShowAudioQuality = MutableStateFlow(true)

    /** Reveals the presence-shape controls: status, activity type/name, buttons. */
    val discordAdvancedMode = MutableStateFlow(false)

    val discordStatus = MutableStateFlow("online")
    val discordActivityType = MutableStateFlow("listening")

    /** Overrides the "Listening to ___" line; empty means the app's own name. */
    val discordActivityName = MutableStateFlow("")

    val discordButton1Text = MutableStateFlow("")
    val discordButton1Visible = MutableStateFlow(true)
    val discordButton2Text = MutableStateFlow("")
    val discordButton2Visible = MutableStateFlow(true)

    /** The notice about what connecting an account actually does has been read. */
    val discordInfoDismissed = MutableStateFlow(false)

    /** Published by PlaybackService so the UI can open the system equalizer. */
    val audioSessionId = MutableStateFlow(0)

    /**
     * True only while a Automix transition that is actually *mixing* is
     * audible — one that beat-matched, cued the incoming track into its
     * arrangement, or rode a filter.
     *
     * Deliberately not "a crossfade is running". The fallback case, where
     * neither track was analysed in time and the incoming one starts from 0:00
     * under a plain equal-power fade, is exactly what this must stay dark for:
     * the whole point is that seeing it means the analysis landed and did
     * something a plain crossfade could not.
     */
    val smartMixInProgress = MutableStateFlow(false)

    /**
     * True selama sebuah transisi berjalan, termasuk crossfade biasa yang
     * sengaja tidak menyalakan [smartMixInProgress]. Dipakai UI untuk
     * memadamkan clip animasi cover sebelum cover berganti.
     */
    val crossfadeRunning = MutableStateFlow(false)

    /**
     * The Automix blend in flight — its progress and the beat it runs on — or
     * null between blends. Published by the crossfade controller every fade
     * tick; read it in draw, not in composition.
     */
    val smartMixBlend = MutableStateFlow<MixBlend?>(null)

    /** The Automix blend in flight laid out for the mix popup, or null between blends. */
    val smartMixView = MutableStateFlow<MixTransitionView?>(null)

    /** How far through [smartMixView]'s blend playback is, 0..1. Read it in draw. */
    val smartMixProgress = MutableStateFlow(0f)

    /**
     * True while a version switch is fetching and analysing the other cut
     * before playback actually moves. Drains into the loading bar drawn along
     * the scrubber itself — `ThinSlider.loading` — so the wait reads as work
     * in progress rather than as a player frozen on a version that is about to
     * change, and lights the toggle button's spinner through the half of the
     * switch that has nothing else showing.
     */
    val versionAlignmentInProgress = MutableStateFlow(false)

    /**
     * How much of the *upcoming* transition has been analysed, for stats for
     * nerds. Published by the crossfade controller, which is the only thing
     * that knows which two tracks the next transition is between.
     */
    val smartAnalysis = MutableStateFlow(SmartAnalysis())

    /**
     * Automix's detailed line for stats for nerds: each song's analysis while
     * it waits, then the planned mix (a loop mix's loops and tempo ramp, a
     * blend's length and stretch, or why the pair isn't beatmatched). Published
     * by the crossfade controller; null while Automix is off.
     */
    val automixDetail = MutableStateFlow<String?>(null)

    /**
     * Where on the *playing* track the next transition is planned to happen, as
     * fractions of its duration, or null when there is nothing worth drawing.
     *
     * Only published once both tracks are measured. Before that the planner is
     * still working from a fallback window that moves as evidence arrives, and
     * a marker that slides around the bar would be worse than no marker.
     */
    val smartTransitionWindow = MutableStateFlow<TransitionWindow?>(null)

    /**
     * A temporary cap on [effectiveAudioQuality], for as long as something other
     * than this phone's own speaker is playing — the Zenith watch app, whose
     * audio goes over a Bluetooth link that cannot keep up with lossless. Never
     * persisted, never shown: the listener's own settings are untouched, and
     * apply again the moment the phone takes the music back.
     */
    val streamCeilingOverride = MutableStateFlow<AudioQuality?>(null)

    /** The ceiling that applies to a stream started right now. */
    val effectiveAudioQuality: AudioQuality
        get() = effectiveAudioQualityFor(com.music.zenith.data.TrackLog.current())

    /**
     * [effectiveAudioQuality] for one track: never below the best rung that
     * track has already played at — see [TrackQualityMemory]. The watch's cap
     * still wins, because its link cannot carry more.
     */
    fun effectiveAudioQualityFor(track: String?): AudioQuality {
        val base = ceilingFor(
            wifi = audioQualityWifi.value,
            cellular = audioQualityCellular.value,
            metered = meteredConnection.value,
            override = streamCeilingOverride.value,
        )
        // On a metered connection the listener's mobile data rung is final.
        // The per-track floor would otherwise lift Low back to Lossless for any
        // track once heard on an addon (e.g. Dolby Atmos over Wi-Fi), which
        // re-enables addons and streams hundreds of MB/hr on mobile data.
        if (streamCeilingOverride.value != null || meteredConnection.value == true) return base
        val kept = TrackQualityMemory.floorFor(track) ?: return base
        return if (kept.ordinal > base.ordinal) kept else base
    }

    /**
     * [effectiveAudioQuality] from values a caller already holds — a screen
     * that collected the four flows so it recomposes when any of them moves.
     */
    fun ceilingFor(
        wifi: AudioQuality,
        cellular: AudioQuality,
        metered: Boolean?,
        override: AudioQuality?,
    ): AudioQuality {
        val chosen = if (metered == true) cellular else wifi
        val cap = override ?: return chosen
        return if (chosen.ordinal > cap.ordinal) cap else chosen
    }

    /**
     * Whether a download may start on the connection in hand.
     *
     * A null [meteredConnection] means there is no active network, and that is
     * deliberately allowed through: a download with nothing to download over
     * fails on the network and says so, which is true, where refusing it here
     * would blame a Wi-Fi setting for an outage.
     */
    val downloadsAllowedNow: Boolean
        get() = !wifiOnlyDownloads.value || meteredConnection.value != true

    /**
     * [authStore] is the application's own, passed in rather than opened again:
     * each open of the encrypted store is a keystore round trip, and a second
     * one here was a measurable slice of cold start.
     */
    fun init(context: Context, authStore: AuthStore) {
        prefs = context.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
        seedFirstInstallDefaults(context)
        TrackQualityMemory.init(context)
        this.authStore = authStore
        com.music.zenith.data.spotify.LocalPlaylistStore.init(context)
        com.music.zenith.data.OfflinePlaylists.init(
            context,
            likedTitle = context.getString(com.music.zenith.R.string.auto_liked),
        )
        readAll()
        watchConnection(context)
    }

    /**
     * Re-reads every setting off disk.
     *
     * The one caller is an import ([Backup][com.music.zenith.data.stats.Backup]),
     * which writes the whole preference file underneath these flows. Nothing
     * else in the app changes a preference without going through the setter
     * beside it, so nothing else has a reason to ask.
     *
     * Deliberately not re-registering the network callback: that watches the
     * device, not the preferences, and a second one would have both firing.
     */
    fun reload() {
        if (!this::prefs.isInitialized) return
        readAll()
    }

    /**
     * Setelan awal untuk instalasi baru: hanya saat file preferensi masih kosong,
     * jadi pengguna lama dan hasil restore tidak pernah tertimpa. Nilai yang bergantung
     * pada kemampuan HP diberi fallback ke nilai konservatif.
     */
    private fun seedFirstInstallDefaults(context: Context) {
        if (prefs.all.isNotEmpty()) return
        val lowRam = runCatching {
            (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
        }.getOrDefault(false)
        // HP kuat: cukup core dan RAM untuk analisis Automix di latar belakang.
        val capable = !lowRam && Runtime.getRuntime().availableProcessors() >= 6
        // Output float 32-bit hanya jika AudioTrack perangkat benar-benar menerimanya.
        val floatOk = runCatching {
            AudioTrack.getMinBufferSize(
                48000,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT,
            ) > 0
        }.getOrDefault(false)
        // Cache 1 GB hanya jika penyimpanan lega; selain itu pakai batas bawaan.
        val roomy = runCatching { context.cacheDir.usableSpace >= 4L * 1024 * 1024 * 1024 }
            .getOrDefault(false)
        val language = java.util.Locale.getDefault().language
            .let { if (it == "in") "id" else it }
            .takeIf { it.length in 2..3 }
            .orEmpty()
        prefs.edit()
            .putInt(KEY_CROSSFADE, 10)
            // Selalu OFF di instalasi baru: model Automix belum ada dan baru diunduh saat saklar dinyalakan.
            .putBoolean(KEY_SMART_FADE, false)
            .putString(KEY_AUTOMIX_PERFORMANCE_MODE, if (capable) "PERFORMANCE" else "BALANCED")
            .putBoolean(KEY_SKIP_SILENCE, true)
            .putString(KEY_OUTPUT_PCM_MODE, if (floatOk) "FLOAT_32" else "PCM_16")
            .putBoolean(KEY_DIRECT_SOURCE_STREAM, true)
            .putBoolean(KEY_SPATIAL_AUDIO, true)
            .putString(KEY_QUALITY_CELLULAR, "LOSSLESS")
            .putBoolean(KEY_WIFI_ONLY_DOWNLOADS, false)
            .putBoolean(KEY_EXPORT_DOWNLOADS, true)
            .putBoolean(KEY_STOP_ON_TASK_REMOVED, false)
            .putBoolean(KEY_HIDE_VOLUME_BAR, true)
            .putBoolean(KEY_HIDE_SONG_STATUS, true)
            .putBoolean(KEY_SHOW_QUEUE_HISTORY, true)
            .putBoolean(KEY_SWIPE_TO_PLAY_NEXT, true)
            .putBoolean(KEY_DONT_REPEAT_SUGGESTIONS, true)
            .putBoolean(KEY_LIQUID_GLASS, Build.VERSION.SDK_INT >= 31 && !lowRam)
            .putBoolean(KEY_FULL_BLEED_ARTWORK, false)
            .putBoolean(KEY_PRIORITIZE_SYLLABLE_SYNC, true)
            .putBoolean(KEY_SHOW_CACHE_FOLDER, true)
            .putString(KEY_LOCAL_MUSIC_SORT, "DATE_ADDED")
            .putLong(KEY_CACHE_LIMIT, if (roomy) 1024L * 1024 * 1024 else DEFAULT_CACHE_LIMIT_BYTES)
            .putLong(KEY_CANVAS_CACHE_LIMIT, if (roomy) 1024L * 1024 * 1024 else DEFAULT_CANVAS_CACHE_LIMIT_BYTES)
            .putString(
                KEY_LYRICS_SOURCE_ORDER,
                "BETTER_LYRICS,BETTER_LYRICS_PORTATO,LRC_RED,BINI_LYRICS,PAXSENIX,PAXSENIX_SPOTIFY,PAXSENIX_MUSIXMATCH,LYRICS_PLUS,UNISON,YOUTUBE_TRANSCRIPT,YOUTUBE_MUSIC,KUGOU,LRCLIB,MUSIXMATCH,GENIUS",
            )
            .putString(
                KEY_LYRICS_SOURCES,
                "LRC_RED,BINI_LYRICS,BETTER_LYRICS,PAXSENIX,PAXSENIX_SPOTIFY,PAXSENIX_MUSIXMATCH,LYRICS_PLUS,UNISON,YOUTUBE_TRANSCRIPT,YOUTUBE_MUSIC,KUGOU,LRCLIB,MUSIXMATCH,GENIUS,BETTER_LYRICS_PORTATO",
            )
            .putString(
                KEY_LYRICS_SOURCES_SEEN,
                "LRC_RED,BINI_LYRICS,BETTER_LYRICS,BETTER_LYRICS_PORTATO,PAXSENIX,PAXSENIX_SPOTIFY,PAXSENIX_MUSIXMATCH,LYRICS_PLUS,UNISON,YOUTUBE_TRANSCRIPT,YOUTUBE_MUSIC,KUGOU,LRCLIB,MUSIXMATCH,GENIUS",
            )
            .putString(KEY_TRANSLATION_LANGUAGE, language)
            .putString(KEY_THEME, "DARK")
            .putString(KEY_ACCENT_COLOR, "RED")
            .putString(KEY_APP_FONT, "DEFAULT")
            .putBoolean(KEY_HIGH_PERFORMANCE_MODE, false)
            .putBoolean(KEY_REDUCE_ANIMATION, lowRam)
            .putBoolean(KEY_REDUCE_BLUR, lowRam)
            .putBoolean(KEY_PROGRESSIVE_BLUR, false)
            .putBoolean(KEY_FROSTED_GLASS, lowRam)
            .putBoolean(KEY_LEGACY_MESH_GRADIENT, false)
            .putBoolean(KEY_APPLE_MUSIC_BLUR, false)
            .putBoolean(KEY_LYRICS_BLUR, !lowRam)
            .putBoolean(KEY_LIQUID_FLOW, !lowRam)
            .putBoolean(KEY_LYRICS_SPARKLE, !lowRam)
            .putBoolean(KEY_ANIMATED_CANVAS, !lowRam)
            .apply()
    }

    private fun readAll() {
        migrateGlassIos27()
        migrateSingleQuality()
        audioQualityWifi.value = readQuality(KEY_QUALITY_WIFI)
        audioQualityCellular.value = readQuality(KEY_QUALITY_CELLULAR)
        upgradeLengthSlackSeconds.value = prefs.getInt(
            KEY_UPGRADE_LENGTH_SLACK_SECONDS,
            DEFAULT_UPGRADE_LENGTH_SLACK_SECONDS,
        ).coerceIn(MIN_UPGRADE_LENGTH_SLACK_SECONDS, MAX_UPGRADE_LENGTH_SLACK_SECONDS)
        migrateDownloadQuality()
        downloadQuality.value = readDownloadQuality()
        wifiOnlyDownloads.value = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, true)
        exportDownloads.value = prefs.getBoolean(KEY_EXPORT_DOWNLOADS, false)
        // Sisa fitur logo HTML yang sudah dibuang.
        if (prefs.contains("artist_html_logos")) prefs.edit().remove("artist_html_logos").apply()
        syncDownloadedPlaylists.value = prefs.getBoolean(KEY_SYNC_DOWNLOADED_PLAYLISTS, true)
        downloadLikedSongs.value = prefs.getBoolean(KEY_DOWNLOAD_LIKED_SONGS, false)
        crossfadeSeconds.value = prefs.getInt(KEY_CROSSFADE, 4)
        crossfadeOnSkip.value = prefs.getBoolean(KEY_CROSSFADE_ON_SKIP, true)
        smartFadeEnabled.value = prefs.getBoolean(KEY_SMART_FADE, true)
        automixPerformanceMode.value = runCatching {
            AutomixPerformanceMode.valueOf(
                prefs.getString(KEY_AUTOMIX_PERFORMANCE_MODE, null) ?: AutomixPerformanceMode.PERFORMANCE.name,
            )
        }.getOrDefault(AutomixPerformanceMode.BALANCED)
        automixTransitionLength.value = runCatching {
            AutomixTransitionLength.valueOf(
                prefs.getString(KEY_AUTOMIX_TRANSITION_LENGTH, null) ?: AutomixTransitionLength.SHORT.name,
            )
        }.getOrDefault(AutomixTransitionLength.AUTO)
        automixTransitionStyle.value = runCatching {
            AutomixTransitionStyle.valueOf(
                prefs.getString(KEY_AUTOMIX_TRANSITION_STYLE, null) ?: AutomixTransitionStyle.AUTO.name,
            )
        }.getOrDefault(AutomixTransitionStyle.AUTO)
        skipSilence.value = prefs.getBoolean(KEY_SKIP_SILENCE, false)
        outputPcmMode.value = runCatching {
            OutputPcmMode.valueOf(
                prefs.getString(KEY_OUTPUT_PCM_MODE, OutputPcmMode.PCM_16.name)
                    ?: OutputPcmMode.PCM_16.name,
            )
        }.getOrDefault(OutputPcmMode.PCM_16)
        preferUsbDac.value = prefs.getBoolean(KEY_PREFER_USB_DAC, false)
        bitPerfectMode.value = runCatching {
            BitPerfectMode.valueOf(prefs.getString(KEY_BIT_PERFECT_MODE, null) ?: BitPerfectMode.OFF.name)
        }.getOrDefault(BitPerfectMode.OFF)
        usbAllowFixedVolume.value = prefs.getBoolean(KEY_USB_ALLOW_FIXED_VOLUME, false)
        convertForLimitedDac.value = prefs.getBoolean(KEY_CONVERT_FOR_LIMITED_DAC, false)
        loudnessNormalization.value = prefs.getBoolean(KEY_LOUDNESS_NORMALIZATION, true)
        loudnessOffOnSpeaker.value = prefs.getBoolean(KEY_LOUDNESS_OFF_ON_SPEAKER, true)
        dolbyAtmos.value = prefs.getBoolean(KEY_DOLBY_ATMOS, true)
        directSourceStream.value = prefs.getBoolean(KEY_DIRECT_SOURCE_STREAM, false)
        youtubePremiumAudio.value = prefs.getBoolean(KEY_YOUTUBE_PREMIUM_AUDIO, false)
        spatialAudio.value = prefs.getBoolean(KEY_SPATIAL_AUDIO, false)
        spatialAudioByTrack.value = readSpatialAudioByTrack()
        mixPointsByTrack.value = readMixPoints()
        mixPairConfigs.value = readMixPairConfigs()
        mixPlaylistIds.value = prefs.getStringSet(KEY_MIX_PLAYLIST_IDS, emptySet())?.toSet() ?: emptySet()
        mixSavedCopies.value = prefs.getStringSet(KEY_MIX_SAVED_COPIES, emptySet()).orEmpty()
            .associate { it.substringBefore('\t') to it.substringAfter('\t') }
        equalizerEnabled.value = prefs.getBoolean(KEY_EQ_ENABLED, false)
        equalizerMode.value = runCatching {
            EqualizerMode.valueOf(prefs.getString(KEY_EQ_MODE, null) ?: EqualizerMode.DYNAMIC.name)
        }.getOrDefault(EqualizerMode.DYNAMIC)
        equalizerToneX.value = prefs.getInt(KEY_EQ_TONE_X, 0).coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS)
        equalizerToneY.value = prefs.getInt(KEY_EQ_TONE_Y, 0).coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS)
        equalizerFocused.value = prefs.getBoolean(KEY_EQ_FOCUSED, false)
        equalizerBalance.value = prefs.getFloat(KEY_EQ_BALANCE, 0f).coerceIn(-1f, 1f)
        equalizerBands.value = readEqualizerBands()
        equalizerPreset.value = EqualizerPreset.matching(equalizerBands.value)
        // KEY_SPEED lama adalah laju tanpa pitch (= tempo): dipindah jadi tempo
        // bila kunci tempo baru belum pernah ditulis.
        playbackRate.value = prefs.getFloat(KEY_PLAYBACK_RATE, 1.0f)
        playbackTempo.value = if (prefs.contains(KEY_PLAYBACK_TEMPO)) {
            prefs.getFloat(KEY_PLAYBACK_TEMPO, 1.0f)
        } else {
            prefs.getFloat(KEY_SPEED, 1.0f)
        }
        playbackSpeed.value = effectivePlaybackSpeed()
        themeMode.value = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "DARK")
        }.getOrDefault(ThemeMode.DARK)
        keepVideoMode.value = prefs.getBoolean(KEY_KEEP_VIDEO, false)
        artistPageAlwaysDark.value = prefs.getBoolean(KEY_ARTIST_PAGE_DARK, true)
        appFont.value = runCatching {
            AppFont.valueOf(prefs.getString(KEY_APP_FONT, null) ?: AppFont.DEFAULT.name)
        }.getOrDefault(AppFont.DEFAULT)
        accentColor.value = runCatching {
            AccentColor.valueOf(prefs.getString(KEY_ACCENT_COLOR, null) ?: AccentColor.PINK.name)
        }.getOrDefault(AccentColor.PINK)
        autoplay.value = prefs.getBoolean(KEY_AUTOPLAY, true)
        shuffleEnabled.value = prefs.getBoolean(KEY_SHUFFLE_ENABLED, false)
        repeatMode.value = prefs.getInt(KEY_REPEAT_MODE, Player.REPEAT_MODE_OFF)
        showNerdStats.value = prefs.getBoolean(KEY_NERD_STATS, false)
        showListenTogetherButton.value = prefs.getBoolean(KEY_LISTEN_TOGETHER_BUTTON, false)
        run {
            // Radio and Together share one slot: if saved data says both are on,
            // Radio keeps it and Together is switched off.
            val together = prefs.getBoolean(KEY_LISTEN_TOGETHER_TAB, false)
            val radio = prefs.getBoolean(KEY_RADIO_TAB, !together)
            showRadioTab.value = radio
            showListenTogetherTab.value = together && !radio
        }
        searchTabSeparate.value = prefs.getBoolean(KEY_SEARCH_TAB_SEPARATE, false)
        reduceAnimation.value = prefs.getBoolean(KEY_REDUCE_ANIMATION, false)
        coverSlideAnimation.value = prefs.getBoolean(KEY_COVER_SLIDE_ANIMATION, true)
        coverFluidAnimation.value = prefs.getBoolean(KEY_COVER_FLUID_ANIMATION, true)
        coverMixOnlyEffects.value = prefs.getBoolean(KEY_COVER_MIX_ONLY_EFFECTS, true)
        onboardingComplete.value = prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false)
        highPerformanceMode.value = prefs.getBoolean(KEY_HIGH_PERFORMANCE_MODE, false)
        performanceRefreshRate.value = normalizePerformanceRefreshRate(
            prefs.getInt(KEY_PERFORMANCE_REFRESH_RATE, DEFAULT_PERFORMANCE_REFRESH_RATE),
        )
        stopOnTaskRemoved.value = prefs.getBoolean(KEY_STOP_ON_TASK_REMOVED, false)
        smoothPause.value = prefs.getBoolean(KEY_SMOOTH_PAUSE, true)
        pauseOnZeroVolume.value = prefs.getBoolean(KEY_PAUSE_ON_ZERO_VOLUME, true)
        hideVolumeBar.value = prefs.getBoolean(KEY_HIDE_VOLUME_BAR, false)
        hideStatusBarInPlayer.value = prefs.getBoolean(KEY_HIDE_STATUS_BAR_IN_PLAYER, true)
        keepScreenOn.value = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
        autoPlayOnBluetoothConnection.value = prefs.getBoolean(KEY_AUTO_PLAY_ON_BLUETOOTH_CONNECTION, true)
        hideSongStatus.value = prefs.getBoolean(KEY_HIDE_SONG_STATUS, true)
        showQueueHistory.value = prefs.getBoolean(KEY_SHOW_QUEUE_HISTORY, true)
        swipeToPlayNext.value = prefs.getBoolean(KEY_SWIPE_TO_PLAY_NEXT, true)
        dontRepeatSuggestions.value = prefs.getBoolean(KEY_DONT_REPEAT_SUGGESTIONS, true)
        smartVersionAlignment.value = prefs.getBoolean(KEY_SMART_VERSION_ALIGNMENT, true)
        autoMusicOnly.value = prefs.getBoolean(KEY_AUTO_MUSIC_ONLY, true)
        hideHomeRecents.value = prefs.getBoolean(KEY_HIDE_HOME_RECENTS, true)
        hideHomeBranding.value = prefs.getBoolean(KEY_HIDE_HOME_BRANDING, true)
        lyricsCardLogo.value = prefs.getBoolean(KEY_LYRICS_CARD_LOGO, false)
        lyricsCardQuality.value = prefs.getBoolean(KEY_LYRICS_CARD_QUALITY, true)
        hideHomeVideos.value = prefs.getBoolean(KEY_HIDE_HOME_VIDEOS, true)
        hideHomeTopPicks.value = prefs.getBoolean(KEY_HIDE_HOME_TOP_PICKS, false)
        hideHomeMoods.value = prefs.getBoolean(KEY_HIDE_HOME_MOODS, true)
        squareVideoCovers.value = prefs.getBoolean(KEY_SQUARE_VIDEO_COVERS, true)
        VideoThumbnails.square = squareVideoCovers.value
        stillVideoCovers.value = prefs.getBoolean(KEY_STILL_VIDEO_COVERS, true)
        homeLayout.value = if (prefs.contains(KEY_HOME_LAYOUT)) {
            HomeLayout.decode(prefs.getString(KEY_HOME_LAYOUT, null))
        } else {
            HomeLayout.DEFAULT_HOME
        }
        libraryArtistsRow.value = prefs.getBoolean(KEY_LIBRARY_ARTISTS_ROW, false)
        libraryLayout.value = if (prefs.contains(KEY_LIBRARY_LAYOUT)) {
            HomeLayout.decode(prefs.getString(KEY_LIBRARY_LAYOUT, null))
        } else {
            HomeLayout.DEFAULT_LIBRARY
        }
        reduceDynamicBlur.value = prefs.getBoolean(KEY_REDUCE_BLUR, false)
        liquidGlass.value = prefs.getBoolean(KEY_LIQUID_GLASS, true)
        glassOutsideNavBar.value = prefs.getBoolean(KEY_GLASS_OUTSIDE_NAV_BAR, true)
        frostedGlass.value = prefs.getBoolean(KEY_FROSTED_GLASS, false)
        popupGlassClarityLevel.value = prefs.getFloat(KEY_POPUP_GLASS_CLARITY, POPUP_CLARITY_DEFAULT)
        popupGlassBlur.value = prefs.getFloat(KEY_POPUP_GLASS_BLUR, 1f)
        popupGlassTint.value = prefs.getFloat(KEY_POPUP_GLASS_TINT, POPUP_TINT_DEFAULT_LIGHT)
        popupGlassClarityLevelDark.value =
            prefs.getFloat(KEY_POPUP_GLASS_CLARITY + KEY_DARK_SUFFIX, POPUP_CLARITY_DEFAULT)
        popupGlassBlurDark.value =
            prefs.getFloat(KEY_POPUP_GLASS_BLUR + KEY_DARK_SUFFIX, 1f)
        popupGlassTintDark.value =
            prefs.getFloat(KEY_POPUP_GLASS_TINT + KEY_DARK_SUFFIX, POPUP_TINT_DEFAULT_DARK)
        popupGlassShade.value =
            prefs.getFloat("popup_glass_shade", com.music.zenith.ui.components.POPUP_SHADE_DEFAULT)
        // Nilai gelap awalnya mengikuti nilai lama supaya setelan pengguna tidak berubah.
        popupGlassShadeDark.value = prefs.getFloat(
            "popup_glass_shade" + KEY_DARK_SUFFIX,
            prefs.getFloat("popup_glass_shade", com.music.zenith.ui.components.POPUP_SHADE_DEFAULT_DARK),
        )
        val glassDefault = GlassPreset.DEFAULT
        glassClarity.value = GlassClarity(
            if (prefs.contains(KEY_GLASS_CLARITY_LEVEL)) {
                prefs.getFloat(KEY_GLASS_CLARITY_LEVEL, glassDefault.level)
            } else {
                prefs.getString(KEY_GLASS_CLARITY, null)
                    ?.let { GlassClarity.levelForLegacyName(it) }
                    ?: glassDefault.level
            },
        )
        glassCustom.value = GlassCustom(
            blur = prefs.getFloat(KEY_GLASS_BLUR, glassDefault.custom.blur),
            saturation = prefs.getFloat(KEY_GLASS_SATURATION, glassDefault.custom.saturation),
            tint = prefs.getFloat(KEY_GLASS_TINT, glassDefault.custom.tint),
            refraction = prefs.getFloat(KEY_GLASS_REFRACTION, glassDefault.custom.refraction),
            refractionWidth = prefs.getFloat(KEY_GLASS_REFRACTION_WIDTH, glassDefault.custom.refractionWidth),
            depth = prefs.getBoolean(KEY_GLASS_DEPTH, glassDefault.custom.depth),
            rainbow = prefs.getFloat(KEY_GLASS_RAINBOW, glassDefault.custom.rainbow),
            rim = prefs.getFloat(KEY_GLASS_RIM, glassDefault.custom.rim),
            shadow = prefs.getFloat(KEY_GLASS_SHADOW, glassDefault.custom.shadow),
            quality = prefs.getFloat(KEY_GLASS_QUALITY, glassDefault.custom.quality),
        ).coerced()
        val gi = glassDefault.indicator
        glassIndicator.value = GlassIndicator(
            restLens = prefs.getBoolean(KEY_GIND_REST_LENS, gi.restLens),
            restRefraction = prefs.getFloat(KEY_GIND_REST_REFRACTION, gi.restRefraction),
            restRefractionWidth = prefs.getFloat(KEY_GIND_REST_WIDTH, gi.restRefractionWidth),
            liftRefraction = prefs.getFloat(KEY_GIND_LIFT_REFRACTION, gi.liftRefraction),
            liftRefractionWidth = prefs.getFloat(KEY_GIND_LIFT_WIDTH, gi.liftRefractionWidth),
            rainbow = prefs.getFloat(KEY_GIND_RAINBOW, gi.rainbow),
            depth = prefs.getBoolean(KEY_GIND_DEPTH, gi.depth),
            blur = prefs.getFloat(KEY_GIND_BLUR, gi.blur),
            saturation = prefs.getFloat(KEY_GIND_SATURATION, gi.saturation),
            brightness = prefs.getFloat(KEY_GIND_BRIGHTNESS, gi.brightness),
            fill = prefs.getFloat(KEY_GIND_FILL, gi.fill),
            rim = prefs.getFloat(KEY_GIND_RIM, gi.rim),
            innerShadow = prefs.getFloat(KEY_GIND_INNER_SHADOW, gi.innerShadow),
            innerRadius = prefs.getFloat(KEY_GIND_INNER_RADIUS, gi.innerRadius),
            shadow = prefs.getFloat(KEY_GIND_SHADOW, gi.shadow),
            lift = prefs.getFloat(KEY_GIND_LIFT, gi.lift),
            iconLift = prefs.getFloat(KEY_GIND_ICON_LIFT, gi.iconLift),
            squash = prefs.getFloat(KEY_GIND_SQUASH, gi.squash),
        ).coerced()
        val gb = GlassBarLayout.DEFAULT
        GlassBarMetrics.update(
            GlassBarLayout(
                tabIconSize = prefs.getFloat(KEY_GBAR_TAB_ICON, gb.tabIconSize),
                tabPadding = prefs.getFloat(KEY_GBAR_TAB_PADDING, gb.tabPadding),
                labelGap = prefs.getFloat(KEY_GBAR_LABEL_GAP, gb.labelGap),
                pillInset = prefs.getFloat(KEY_GBAR_PILL_INSET, gb.pillInset),
                playerHeight = prefs.getFloat(KEY_GBAR_PLAYER_HEIGHT, gb.playerHeight),
                playerArt = prefs.getFloat(KEY_GBAR_PLAYER_ART, gb.playerArt),
                playerTitleSize = prefs.getFloat(KEY_GBAR_PLAYER_TITLE, gb.playerTitleSize),
                playerArtistSize = prefs.getFloat(KEY_GBAR_PLAYER_ARTIST, gb.playerArtistSize),
                componentGap = prefs.getFloat(KEY_GBAR_COMPONENT_GAP, gb.componentGap),
                sideMargin = prefs.getFloat(KEY_GBAR_SIDE_MARGIN, gb.sideMargin),
                bottomLift = prefs.getFloat(KEY_GBAR_BOTTOM_LIFT, gb.bottomLift),
                inlineGutter = prefs.getFloat(KEY_GBAR_INLINE_GUTTER, gb.inlineGutter),
                inlineGap = prefs.getFloat(KEY_GBAR_INLINE_GAP, gb.inlineGap),
                inlineLift = prefs.getFloat(KEY_GBAR_INLINE_LIFT, gb.inlineLift),
                edgeDepth = prefs.getFloat(KEY_GBAR_EDGE_DEPTH, gb.edgeDepth),
            ).coerced(),
        )
        glassUserPresets.value = readGlassUserPresets()
        progressiveBlur.value = prefs.getBoolean(KEY_PROGRESSIVE_BLUR, false)
        lyricsBlur.value = prefs.getBoolean(KEY_LYRICS_BLUR, true)
        liquidFlow.value = prefs.getBoolean(KEY_LIQUID_FLOW, true)
        glowWave.value = prefs.getBoolean(KEY_GLOW_WAVE, false)
        // Both may be stored as on from before the switches excluded each other.
        if (glowWave.value) liquidFlow.value = false
        luminaFlow.value = prefs.getBoolean(KEY_LUMINA_FLOW, !glowWave.value && !liquidFlow.value)
        if (luminaFlow.value) {
            liquidFlow.value = false
            glowWave.value = false
        }
        lyricsSparkle.value = prefs.getBoolean(KEY_LYRICS_SPARKLE, true)
        lyricsOffsetByTrack = readLyricsOffsetByTrack()
        lyricsOffsetGlobal.value = prefs.getBoolean(KEY_LYRICS_OFFSET_GLOBAL, false)
        lyricsOffsetGlobalMs = prefs.getInt(KEY_LYRICS_OFFSET_GLOBAL_MS, 0)
            .coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        if (lyricsOffsetGlobal.value) lyricsOffsetMs.value = lyricsOffsetGlobalMs
        translationLanguage.value = prefs.getString(KEY_TRANSLATION_LANGUAGE, "").orEmpty()
        aiTranslate.value = readAiTranslate()
        if (highPerformanceMode.value) {
            reduceAnimation.value = false
            reduceDynamicBlur.value = false
        }
        animatedCanvas.value = prefs.getBoolean(KEY_ANIMATED_CANVAS, true)
        canvasOverCellular.value = prefs.getBoolean(KEY_CANVAS_OVER_CELLULAR, true)
        spotifyCanvasAutoHide.value = prefs.getBoolean(KEY_SPOTIFY_CANVAS_AUTO_HIDE, false)
        prioritizeSpotifyCanvas.value = prefs.getBoolean(KEY_PRIORITIZE_SPOTIFY_CANVAS, false)
        canvasProviderFullOrder.value = readCanvasProviderOrder()
        canvasDisabledProviders.value = readCanvasDisabledProviders()
        publishCanvasProviderOrder()
        signatureApiEnabled.value = prefs.getBoolean(KEY_SIGNATURE_API_ENABLED, false)
        signatureApiUrl.value = normalizeSignatureApiUrl(prefs.getString(KEY_SIGNATURE_API_URL, "").orEmpty())
        fullBleedArtwork.value = prefs.getBoolean(KEY_FULL_BLEED_ARTWORK, false)
        canvasLiveBlurPanels.value = prefs.getBoolean(KEY_CANVAS_LIVE_BLUR_PANELS, false)
        canvasPanelDefaultBackdrop.value = prefs.getBoolean(KEY_CANVAS_PANEL_DEFAULT_BACKDROP, true)
        legacyMeshGradient.value = prefs.getBoolean(KEY_LEGACY_MESH_GRADIENT, false)
        // Data lama bisa menyimpan keduanya ON: legacy mesh menang, Apple Music blur dimatikan.
        appleMusicBlur.value = !legacyMeshGradient.value && prefs.getBoolean(KEY_APPLE_MUSIC_BLUR, false)
        swiftAnimation.value = prefs.getBoolean(KEY_SWIFT_ANIMATION, true)
        com.music.zenith.ui.player.SwiftAnimationState.enabled = swiftAnimation.value
        lastPlayerScreen.value = runCatching {
            LastPlayerScreen.valueOf(
                prefs.getString(KEY_LAST_PLAYER_SCREEN, null) ?: LastPlayerScreen.MAIN.name,
            )
        }.getOrDefault(LastPlayerScreen.MAIN)
        syncedLyrics.value = prefs.getBoolean(KEY_SYNCED_LYRICS, true)
        lyricStrip.value = prefs.getBoolean(KEY_LYRIC_STRIP, false)
        lyricsSources.value = readLyricsSources()
        lyricsSourceOrder.value = readLyricsSourceOrder()
        prioritizeSyllableSync.value = prefs.getBoolean(KEY_PRIORITIZE_SYLLABLE_SYNC, false)
        paxSenixApiKey.value = prefs.getString(KEY_PAXSENIX_API_KEY, "").orEmpty()
        com.music.zenith.data.lyrics.PaxSenix.setApiKey(paxSenixApiKey.value)
        audioCacheLimitBytes.value = clampCacheLimit(prefs.getLong(KEY_CACHE_LIMIT, DEFAULT_CACHE_LIMIT_BYTES))
        canvasCacheLimitBytes.value = prefs.getLong(KEY_CANVAS_CACHE_LIMIT, DEFAULT_CANVAS_CACHE_LIMIT_BYTES)
            .coerceIn(MIN_CANVAS_CACHE_LIMIT_BYTES, MAX_CANVAS_CACHE_LIMIT_BYTES)
        showCacheFolder.value = prefs.getBoolean(KEY_SHOW_CACHE_FOLDER, false)
        lastfmEnabled.value = prefs.getBoolean(KEY_LASTFM_ENABLED, false)
        lastfmUsername.value = prefs.getString(KEY_LASTFM_USERNAME, "").orEmpty()
        lastfmSessionKey.value = prefs.getString(KEY_LASTFM_SESSION_KEY, "").orEmpty()
        lastfmApiKey.value = prefs.getString(KEY_LASTFM_API_KEY, "").orEmpty().ifBlank { com.music.zenith.ui.performance.FrameTuning.tags() }
        lastfmSecret.value = prefs.getString(KEY_LASTFM_SECRET, "").orEmpty().ifBlank { com.music.zenith.ui.performance.FrameTuning.sign() }
        lastfmEndpoint.value = prefs.getString(KEY_LASTFM_ENDPOINT, "").orEmpty()
        lastfmScrobbleEnabled.value = prefs.getBoolean(KEY_LASTFM_SCROBBLE_ENABLED, false)
        lastfmNowPlaying.value = prefs.getBoolean(KEY_LASTFM_NOW_PLAYING, false) && lastfmScrobbleEnabled.value
        lastfmPrimaryArtistOnly.value = prefs.getBoolean(KEY_LASTFM_PRIMARY_ARTIST_ONLY, false)
        scrobbleMinDuration.value = prefs.getInt(KEY_SCROBBLE_MIN_DURATION, 30)
        scrobbleDelayPercent.value = prefs.getFloat(KEY_SCROBBLE_DELAY_PERCENT, 0.5f)
        scrobbleDelaySeconds.value = prefs.getInt(KEY_SCROBBLE_DELAY_SECONDS, 180)
        listenBrainzEnabled.value = prefs.getBoolean(KEY_LISTENBRAINZ_ENABLED, false)
        listenBrainzToken.value = prefs.getString(KEY_LISTENBRAINZ_TOKEN, "").orEmpty()
        listenBrainzPrimaryArtistOnly.value = prefs.getBoolean(KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY, false)
        spotifySpdcToken.value = prefs.getString(KEY_SPOTIFY_SPDC_TOKEN, "").orEmpty()
        replayGenres.value = prefs.getBoolean(KEY_REPLAY_GENRES, true)
        filterNonMusicAudio.value = prefs.getBoolean(KEY_FILTER_NON_MUSIC_AUDIO, true)
        localMusicSort.value = readLocalMusicSort(KEY_LOCAL_MUSIC_SORT)
        downloadedMusicSort.value = readLocalMusicSort(KEY_DOWNLOADED_MUSIC_SORT)
        localMusicViewType.value = readLibraryViewType(KEY_LOCAL_MUSIC_VIEW_TYPE)
        downloadedMusicViewType.value = readLibraryViewType(KEY_DOWNLOADED_MUSIC_VIEW_TYPE)
        librarySort.value = prefs.getString(KEY_LIBRARY_SORT, null)
            ?.let { saved -> LibrarySort.entries.firstOrNull { it.name == saved } }
            ?: LibrarySort.DEFAULT
        detailSongSorts.value = readDetailSongSorts()
        localMusicFolderUri.value = prefs.getString(KEY_LOCAL_MUSIC_FOLDER_URI, "").orEmpty()
        downloadFolderUri.value = prefs.getString(KEY_DOWNLOAD_FOLDER_URI, "").orEmpty()
        webdavUrl.value = prefs.getString(KEY_WEBDAV_URL, "").orEmpty()
        webdavUsername.value = prefs.getString(KEY_WEBDAV_USERNAME, "").orEmpty()
        webdavPassword.value = authStore.webdavPassword.orEmpty()
        smbHost.value = prefs.getString(KEY_SMB_HOST, "").orEmpty()
        smbShare.value = prefs.getString(KEY_SMB_SHARE, "").orEmpty()
        smbBasePath.value = prefs.getString(KEY_SMB_BASE_PATH, "").orEmpty()
        smbUsername.value = prefs.getString(KEY_SMB_USERNAME, "").orEmpty()
        smbPassword.value = authStore.smbPassword.orEmpty()
        com.music.zenith.data.smb.SmbAuth.update(
            smbHost.value,
            smbShare.value,
            smbBasePath.value,
            smbUsername.value,
            smbPassword.value,
        )
        com.music.zenith.data.webdav.WebDavAuth.update(
            webdavUrl.value,
            webdavUsername.value,
            webdavPassword.value,
        )
        pinnedPlaylists.value = readPinnedPlaylists()
        pinnedCards.value = readPinnedCards()
        dropDiscordLoginFromAndroidIdentity()
        discordToken.value = authStore.discordToken.orEmpty()
        discordUsername.value = prefs.getString(KEY_DISCORD_USERNAME, "").orEmpty()
        discordName.value = prefs.getString(KEY_DISCORD_NAME, "").orEmpty()
        discordAvatar.value = prefs.getString(KEY_DISCORD_AVATAR, "").orEmpty()
        profileOverride.value = ProfileOverride(
            owner = prefs.getString(KEY_PROFILE_OWNER, "").orEmpty(),
            name = prefs.getString(KEY_PROFILE_NAME, "").orEmpty(),
            photoPath = prefs.getString(KEY_PROFILE_PHOTO, "").orEmpty(),
        )
        discordRpcEnabled.value = prefs.getBoolean(KEY_DISCORD_RPC_ENABLED, true)
        discordUseDetails.value = prefs.getBoolean(KEY_DISCORD_USE_DETAILS, false)
        discordShowAudioQuality.value = prefs.getBoolean(KEY_DISCORD_SHOW_AUDIO_QUALITY, true)
        discordAdvancedMode.value = prefs.getBoolean(KEY_DISCORD_ADVANCED_MODE, false)
        discordStatus.value = prefs.getString(KEY_DISCORD_STATUS, "online").orEmpty()
        discordActivityType.value = prefs.getString(KEY_DISCORD_ACTIVITY_TYPE, "listening").orEmpty()
        discordActivityName.value = prefs.getString(KEY_DISCORD_ACTIVITY_NAME, "").orEmpty()
        discordButton1Text.value = prefs.getString(KEY_DISCORD_BUTTON_1_TEXT, "").orEmpty()
        discordButton1Visible.value = prefs.getBoolean(KEY_DISCORD_BUTTON_1_VISIBLE, true)
        discordButton2Text.value = prefs.getString(KEY_DISCORD_BUTTON_2_TEXT, "").orEmpty()
        discordButton2Visible.value = prefs.getBoolean(KEY_DISCORD_BUTTON_2_VISIBLE, true)
        discordInfoDismissed.value = prefs.getBoolean(KEY_DISCORD_INFO_DISMISSED, false)
    }

    /**
     * True the first time this is called after [currentVersionCode] rises above
     * whatever was last recorded — i.e. once per update, on the first launch
     * after it installs. A fresh install has nothing to compare against, so
     * the very first call seeds the stored value from [currentVersionCode]
     * rather than reporting an update.
     *
     * Zenith ships sideloaded (see [com.music.zenith.data.AppUpdateChecker]),
     * so installing a new APK over the old one is the only "update" there is —
     * app data, this pref included, survives it exactly like a Play Store
     * update. Call once per process start, before anything reads a cache that
     * an update should invalidate.
     */
    fun consumeVersionUpdate(currentVersionCode: Int): Boolean {
        val last = prefs.getInt(KEY_LAST_VERSION_CODE, currentVersionCode)
        if (last != currentVersionCode) {
            prefs.edit().putInt(KEY_LAST_VERSION_CODE, currentVersionCode).apply()
        }
        return currentVersionCode > last
    }

    /**
     * Whether the on-disk image cache has to be wiped. Coil keeps the raw bytes
     * the network served, keyed by URL, and every transformation carries its own
     * versioned cache key, so a new build does not make them stale: only a bump
     * of [IMAGE_CACHE_FORMAT] does. Wiping on every update re-downloaded every
     * cover and artist/album logo after each release.
     *
     * A build that has never recorded a format (stored 0) adopts the current one
     * without wiping: what is on disk was written by the same scheme.
     */
    fun consumeImageCacheFormat(): Boolean {
        val stored = prefs.getInt(KEY_IMAGE_CACHE_FORMAT, 0)
        if (stored == IMAGE_CACHE_FORMAT) return false
        prefs.edit().putInt(KEY_IMAGE_CACHE_FORMAT, IMAGE_CACHE_FORMAT).apply()
        return stored != 0
    }

    /**
     * A ceiling saved when there was only one applies to both connections.
     * Someone who picked Low to protect a data plan would not thank us for
     * quietly putting Wi-Fi *and* mobile back on High.
     */
    private fun migrateSingleQuality() {
        val legacy = prefs.getString(KEY_QUALITY_LEGACY, null) ?: return
        prefs.edit()
            .putString(KEY_QUALITY_WIFI, legacy)
            .putString(KEY_QUALITY_CELLULAR, legacy)
            .remove(KEY_QUALITY_LEGACY)
            .apply()
    }

    /**
     * Preset Default kini memakai tuning iOS 27. Pengguna lama yang kaca atau
     * nav bar-nya masih persis default lama dipindah ke yang baru dengan
     * menghapus kuncinya, sehingga [readAll] jatuh ke nilai bawaan baru. Yang
     * pernah mengubah nilainya dibiarkan. Berjalan sekali.
     */
    private fun migrateGlassIos27() {
        if (prefs.getBoolean(KEY_GLASS_IOS27_MIGRATED, false)) return
        val edit = prefs.edit().putBoolean(KEY_GLASS_IOS27_MIGRATED, true)

        val oldCustomLight = GlassCustom(
            blur = 0.66f, saturation = 1f, tint = 1.67f, refraction = 0.99f,
            refractionWidth = 0.36f, depth = true, rainbow = 0f, rim = 1f,
            shadow = 1f, quality = 1f,
        )
        val oldCustomDark = GlassCustom(
            blur = 0.66f, saturation = 2.2f, tint = 2.3f, refraction = 0.99f,
            refractionWidth = 0.36f, depth = true, rainbow = 0f, rim = 0.5f,
            shadow = 1.1f, quality = 1f,
        )
        val oldIndicatorLight = GlassIndicator(
            restLens = true, restRefraction = 2.5f, restRefractionWidth = 2.13f,
            liftRefraction = 0.93f, liftRefractionWidth = 0.46f, rainbow = 1f,
            depth = true, blur = 1f, saturation = 2.16f, brightness = 1f,
            fill = 1f, rim = 1f, innerShadow = 1f, innerRadius = 1f, shadow = 1f,
            lift = 0.79f, iconLift = 0.19f, squash = 0.39f,
        )
        val oldIndicatorDark = GlassIndicator(
            restLens = true, restRefraction = 0.56f, restRefractionWidth = 0.33f,
            liftRefraction = 0.93f, liftRefractionWidth = 0.48f, rainbow = 1.3f,
            depth = true, blur = 0.43f, saturation = 0.63f, brightness = 1.57f,
            fill = 0.45f, rim = 0.75f, innerShadow = 2f, innerRadius = 1.01f,
            shadow = 1.01f, lift = 0.79f, iconLift = 0.19f, squash = 0.39f,
        )
        val oldBar = GlassBarLayout(playerArt = 30.4f, playerTitleSize = 12.5f, edgeDepth = 1.7f)

        // Kunci yang belum tersimpan dibaca sebagai default lama, jadi aman dihapus.
        val c = oldCustomLight
        val storedCustom = GlassCustom(
            blur = prefs.getFloat(KEY_GLASS_BLUR, c.blur),
            saturation = prefs.getFloat(KEY_GLASS_SATURATION, c.saturation),
            tint = prefs.getFloat(KEY_GLASS_TINT, c.tint),
            refraction = prefs.getFloat(KEY_GLASS_REFRACTION, c.refraction),
            refractionWidth = prefs.getFloat(KEY_GLASS_REFRACTION_WIDTH, c.refractionWidth),
            depth = prefs.getBoolean(KEY_GLASS_DEPTH, c.depth),
            rainbow = prefs.getFloat(KEY_GLASS_RAINBOW, c.rainbow),
            rim = prefs.getFloat(KEY_GLASS_RIM, c.rim),
            shadow = prefs.getFloat(KEY_GLASS_SHADOW, c.shadow),
            quality = prefs.getFloat(KEY_GLASS_QUALITY, c.quality),
        ).coerced()
        val i = oldIndicatorLight
        val storedIndicator = GlassIndicator(
            restLens = prefs.getBoolean(KEY_GIND_REST_LENS, i.restLens),
            restRefraction = prefs.getFloat(KEY_GIND_REST_REFRACTION, i.restRefraction),
            restRefractionWidth = prefs.getFloat(KEY_GIND_REST_WIDTH, i.restRefractionWidth),
            liftRefraction = prefs.getFloat(KEY_GIND_LIFT_REFRACTION, i.liftRefraction),
            liftRefractionWidth = prefs.getFloat(KEY_GIND_LIFT_WIDTH, i.liftRefractionWidth),
            rainbow = prefs.getFloat(KEY_GIND_RAINBOW, i.rainbow),
            depth = prefs.getBoolean(KEY_GIND_DEPTH, i.depth),
            blur = prefs.getFloat(KEY_GIND_BLUR, i.blur),
            saturation = prefs.getFloat(KEY_GIND_SATURATION, i.saturation),
            brightness = prefs.getFloat(KEY_GIND_BRIGHTNESS, i.brightness),
            fill = prefs.getFloat(KEY_GIND_FILL, i.fill),
            rim = prefs.getFloat(KEY_GIND_RIM, i.rim),
            innerShadow = prefs.getFloat(KEY_GIND_INNER_SHADOW, i.innerShadow),
            innerRadius = prefs.getFloat(KEY_GIND_INNER_RADIUS, i.innerRadius),
            shadow = prefs.getFloat(KEY_GIND_SHADOW, i.shadow),
            lift = prefs.getFloat(KEY_GIND_LIFT, i.lift),
            iconLift = prefs.getFloat(KEY_GIND_ICON_LIFT, i.iconLift),
            squash = prefs.getFloat(KEY_GIND_SQUASH, i.squash),
        ).coerced()
        val usesOldGlass =
            (storedCustom == oldCustomLight.coerced() && storedIndicator == oldIndicatorLight.coerced()) ||
                (storedCustom == oldCustomDark.coerced() && storedIndicator == oldIndicatorDark.coerced())
        if (usesOldGlass) {
            edit.remove(KEY_GLASS_BLUR).remove(KEY_GLASS_SATURATION).remove(KEY_GLASS_TINT)
                .remove(KEY_GLASS_REFRACTION).remove(KEY_GLASS_REFRACTION_WIDTH)
                .remove(KEY_GLASS_DEPTH).remove(KEY_GLASS_RAINBOW).remove(KEY_GLASS_RIM)
                .remove(KEY_GLASS_SHADOW).remove(KEY_GLASS_QUALITY)
                .remove(KEY_GIND_REST_LENS).remove(KEY_GIND_REST_REFRACTION)
                .remove(KEY_GIND_REST_WIDTH).remove(KEY_GIND_LIFT_REFRACTION)
                .remove(KEY_GIND_LIFT_WIDTH).remove(KEY_GIND_RAINBOW).remove(KEY_GIND_DEPTH)
                .remove(KEY_GIND_BLUR).remove(KEY_GIND_SATURATION).remove(KEY_GIND_BRIGHTNESS)
                .remove(KEY_GIND_FILL).remove(KEY_GIND_RIM).remove(KEY_GIND_INNER_SHADOW)
                .remove(KEY_GIND_INNER_RADIUS).remove(KEY_GIND_SHADOW).remove(KEY_GIND_LIFT)
                .remove(KEY_GIND_ICON_LIFT).remove(KEY_GIND_SQUASH)
        }

        val storedBar = GlassBarLayout(
            tabIconSize = prefs.getFloat(KEY_GBAR_TAB_ICON, oldBar.tabIconSize),
            tabPadding = prefs.getFloat(KEY_GBAR_TAB_PADDING, oldBar.tabPadding),
            labelGap = prefs.getFloat(KEY_GBAR_LABEL_GAP, oldBar.labelGap),
            pillInset = prefs.getFloat(KEY_GBAR_PILL_INSET, oldBar.pillInset),
            playerHeight = prefs.getFloat(KEY_GBAR_PLAYER_HEIGHT, oldBar.playerHeight),
            playerArt = prefs.getFloat(KEY_GBAR_PLAYER_ART, oldBar.playerArt),
            playerTitleSize = prefs.getFloat(KEY_GBAR_PLAYER_TITLE, oldBar.playerTitleSize),
            playerArtistSize = prefs.getFloat(KEY_GBAR_PLAYER_ARTIST, oldBar.playerArtistSize),
            componentGap = prefs.getFloat(KEY_GBAR_COMPONENT_GAP, oldBar.componentGap),
            sideMargin = prefs.getFloat(KEY_GBAR_SIDE_MARGIN, oldBar.sideMargin),
            bottomLift = prefs.getFloat(KEY_GBAR_BOTTOM_LIFT, oldBar.bottomLift),
            inlineGutter = prefs.getFloat(KEY_GBAR_INLINE_GUTTER, oldBar.inlineGutter),
            inlineGap = prefs.getFloat(KEY_GBAR_INLINE_GAP, oldBar.inlineGap),
            inlineLift = prefs.getFloat(KEY_GBAR_INLINE_LIFT, oldBar.inlineLift),
            edgeDepth = prefs.getFloat(KEY_GBAR_EDGE_DEPTH, oldBar.edgeDepth),
        ).coerced()
        if (storedBar == oldBar.coerced()) {
            edit.remove(KEY_GBAR_TAB_ICON).remove(KEY_GBAR_TAB_PADDING).remove(KEY_GBAR_LABEL_GAP)
                .remove(KEY_GBAR_PILL_INSET).remove(KEY_GBAR_PLAYER_HEIGHT)
                .remove(KEY_GBAR_PLAYER_ART).remove(KEY_GBAR_PLAYER_TITLE)
                .remove(KEY_GBAR_PLAYER_ARTIST).remove(KEY_GBAR_COMPONENT_GAP)
                .remove(KEY_GBAR_SIDE_MARGIN).remove(KEY_GBAR_BOTTOM_LIFT)
                .remove(KEY_GBAR_INLINE_GUTTER).remove(KEY_GBAR_INLINE_GAP)
                .remove(KEY_GBAR_INLINE_LIFT).remove(KEY_GBAR_EDGE_DEPTH)
        }
        edit.apply()
    }

    private fun readQuality(key: String): AudioQuality {
        val stored = prefs.getString(key, null) ?: return AudioQuality.LOSSLESS
        return runCatching { AudioQuality.valueOf(stored) }.getOrDefault(AudioQuality.LOSSLESS)
    }

    /**
     * Write down what the download path was already doing, before it starts
     * being asked instead.
     *
     * Download quality used to be derived rather than chosen: a lossless copy
     * was kept when `SourceResolver.requestForNow()` said Lossless, which meant
     * a download quietly turned on the lossless preference and off again with
     * it. Someone who switched that off on the Sources screen was getting AAC
     * downloads on purpose, and defaulting them to Lossless now would answer a
     * question they had already answered — with thirty-five megabytes a track.
     *
     * The ceilings are deliberately *not* consulted. They were only in that
     * derivation because there was nowhere else to say "not on mobile data",
     * and [wifiOnlyDownloads] is now where that is said.
     */
    private fun migrateDownloadQuality() {
        if (prefs.contains(KEY_QUALITY_DOWNLOAD)) return
        // Was derived from the old `losslessAudio` switch, which defaulted to
        // on; LOSSLESS is what that produced for all but the few installs that
        // had turned it off, and is the default a fresh install gets anyway.
        prefs.edit().putString(KEY_QUALITY_DOWNLOAD, DownloadQuality.LOSSLESS.name).apply()
    }

    private fun readDownloadQuality(): DownloadQuality {
        val stored = prefs.getString(KEY_QUALITY_DOWNLOAD, null) ?: return DownloadQuality.LOSSLESS
        return runCatching { DownloadQuality.valueOf(stored) }.getOrDefault(DownloadQuality.LOSSLESS)
    }

    /**
     * Track the active network so [effectiveAudioQuality] can answer without
     * touching ConnectivityManager. Stream resolution happens off the main
     * thread mid-playback; a callback keeps that lookup off the hot path and
     * lets the settings page show which ceiling is currently in force.
     */
    private fun watchConnection(context: Context) {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
        val refresh = {
            meteredConnection.value = runCatching {
                if (manager.activeNetwork == null) null else manager.isActiveNetworkMetered
            }.getOrNull()
        }
        refresh()
        runCatching {
            manager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = refresh()
                    override fun onLost(network: Network) = refresh()
                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) = refresh()
                },
            )
        }
    }

    fun setAutoplay(value: Boolean) {
        autoplay.value = value
        prefs.edit().putBoolean(KEY_AUTOPLAY, value).apply()
    }

    fun setShuffleEnabled(value: Boolean) {
        shuffleEnabled.value = value
        prefs.edit().putBoolean(KEY_SHUFFLE_ENABLED, value).apply()
    }

    fun setRepeatMode(value: Int) {
        repeatMode.value = value
        prefs.edit().putInt(KEY_REPEAT_MODE, value).apply()
    }

    fun setAudioQualityWifi(value: AudioQuality) {
        audioQualityWifi.value = value
        prefs.edit().putString(KEY_QUALITY_WIFI, value.name).apply()
    }

    fun setAudioQualityCellular(value: AudioQuality) {
        audioQualityCellular.value = value
        prefs.edit().putString(KEY_QUALITY_CELLULAR, value.name).apply()
    }

    fun setUpgradeLengthSlackSeconds(value: Int) {
        val normalized = value.coerceIn(
            MIN_UPGRADE_LENGTH_SLACK_SECONDS,
            MAX_UPGRADE_LENGTH_SLACK_SECONDS,
        )
        upgradeLengthSlackSeconds.value = normalized
        prefs.edit().putInt(KEY_UPGRADE_LENGTH_SLACK_SECONDS, normalized).apply()
    }

    fun setDownloadQuality(value: DownloadQuality) {
        downloadQuality.value = value
        prefs.edit().putString(KEY_QUALITY_DOWNLOAD, value.name).apply()
    }

    fun setWifiOnlyDownloads(value: Boolean) {
        wifiOnlyDownloads.value = value
        prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS, value).apply()
    }

    fun setCrossfadeSeconds(value: Int) {
        crossfadeSeconds.value = value
        prefs.edit().putInt(KEY_CROSSFADE, value).apply()
    }

    fun setCrossfadeOnSkip(value: Boolean) {
        crossfadeOnSkip.value = value
        prefs.edit().putBoolean(KEY_CROSSFADE_ON_SKIP, value).apply()
    }

    fun setSmartFadeEnabled(value: Boolean) {
        smartFadeEnabled.value = value
        // Penanda jendela transisi di bar progres milik Automix: hilang bersama saklarnya.
        if (!value) {
            smartTransitionWindow.value = null
            smartMixInProgress.value = false
        }
        prefs.edit().putBoolean(KEY_SMART_FADE, value).apply()
    }

    fun setAutomixPerformanceMode(value: AutomixPerformanceMode) {
        automixPerformanceMode.value = value
        prefs.edit().putString(KEY_AUTOMIX_PERFORMANCE_MODE, value.name).apply()
    }

    fun setAutomixTransitionLength(value: AutomixTransitionLength) {
        automixTransitionLength.value = value
        prefs.edit().putString(KEY_AUTOMIX_TRANSITION_LENGTH, value.name).apply()
    }

    fun setAutomixTransitionStyle(value: AutomixTransitionStyle) {
        automixTransitionStyle.value = value
        prefs.edit().putString(KEY_AUTOMIX_TRANSITION_STYLE, value.name).apply()
    }

    fun setSkipSilence(value: Boolean) {
        skipSilence.value = value
        prefs.edit().putBoolean(KEY_SKIP_SILENCE, value).apply()
    }

    fun setDolbyAtmos(value: Boolean) {
        dolbyAtmos.value = value
        prefs.edit().putBoolean(KEY_DOLBY_ATMOS, value).apply()
    }

    fun setDirectSourceStream(value: Boolean) {
        directSourceStream.value = value
        prefs.edit().putBoolean(KEY_DIRECT_SOURCE_STREAM, value).apply()
    }

    fun setYoutubePremiumAudio(value: Boolean) {
        youtubePremiumAudio.value = value
        prefs.edit().putBoolean(KEY_YOUTUBE_PREMIUM_AUDIO, value).apply()
        // Remembered URLs were picked under the old route; the next play asks again.
        com.music.zenith.data.innertube.StreamResolver.forgetResolved()
    }

    fun setSpatialAudio(value: Boolean) {
        spatialAudio.value = value
        prefs.edit().putBoolean(KEY_SPATIAL_AUDIO, value).apply()
    }

    /** Menyimpan titik mix keluar ([isOut]) atau masuk untuk [trackId]; [seconds] null menghapusnya. */
    fun setMixPoint(trackId: String, isOut: Boolean, seconds: Double?) {
        if (trackId.isBlank()) return
        val valid = seconds?.takeIf { it.isFinite() && it > 0.0 }
        val current = mixPointsByTrack.value[trackId] ?: MixPoints()
        writeMixPoints(
            trackId,
            if (isOut) current.copy(outSeconds = valid) else current.copy(inSeconds = valid),
        )
    }

    fun setMixSavedCopy(mixId: String, playlistId: String) {
        putMixSavedCopies(mixSavedCopies.value + (mixId to playlistId))
    }

    /** Dipanggil saat playlist dihapus, supaya mix-nya bisa disimpan lagi. */
    fun forgetMixSavedCopy(playlistId: String) {
        putMixSavedCopies(mixSavedCopies.value.filterValues { it != playlistId })
    }

    private fun putMixSavedCopies(copies: Map<String, String>) {
        mixSavedCopies.value = copies
        prefs.edit()
            .putStringSet(KEY_MIX_SAVED_COPIES, copies.map { "${it.key}\t${it.value}" }.toSet())
            .apply()
    }

    /** Menandai playlist [playlistId] sebagai Mix, sehingga edit transisi custom berlaku di dalamnya. */
    fun addMixPlaylist(playlistId: String) {
        val id = playlistId.removePrefix("VL")
        if (id.isBlank()) return
        val next = mixPlaylistIds.value + id
        mixPlaylistIds.value = next
        prefs.edit().putStringSet(KEY_MIX_PLAYLIST_IDS, next).apply()
    }

    /** Menyimpan pengaturan transisi satu pasangan lagu; null atau semua kosong menghapusnya. */
    fun setMixPairConfig(outId: String, inId: String, config: MixPairConfig?) {
        if (outId.isBlank() || inId.isBlank()) return
        val key = mixPairKey(outId, inId)
        val next = LinkedHashMap(mixPairConfigs.value)
        next.remove(key)
        if (config != null && (
                config.bars != null || config.style != null || config.fadeOut != null || config.fadeIn != null ||
                    config.eqOut != null || config.eqIn != null || config.filterOut != null ||
                    config.filterIn != null || config.effect != null
                )
        ) {
            next[key] = config
        }
        while (next.size > MAX_MIX_PAIR_CONFIGS) next.remove(next.keys.first())
        mixPairConfigs.value = next
        val json = org.json.JSONObject()
        next.forEach { (pair, value) ->
            val entry = org.json.JSONObject()
            value.bars?.let { entry.put("b", it) }
            value.style?.let { entry.put("s", it.name) }
            value.fadeOut?.let { entry.put("fo", curveToJson(it)) }
            value.fadeIn?.let { entry.put("fi", curveToJson(it)) }
            value.eqOut?.let { entry.put("eo", curveToJson(it)) }
            value.eqIn?.let { entry.put("ei", curveToJson(it)) }
            value.filterOut?.let { entry.put("lo", curveToJson(it)) }
            value.filterIn?.let { entry.put("li", curveToJson(it)) }
            value.effect?.let { entry.put("ec", curveToJson(it)) }
            json.put(pair, entry)
        }
        prefs.edit().putString(KEY_MIX_PAIR_CONFIGS, json.toString()).apply()
    }

    private fun curveToJson(points: List<com.music.zenith.data.settings.MixCurvePoint>): org.json.JSONArray {
        val array = org.json.JSONArray()
        points.forEach { point ->
            array.put(point.x.toDouble())
            array.put(point.y.toDouble())
        }
        return array
    }

    private fun curveFromJson(array: org.json.JSONArray?): List<com.music.zenith.data.settings.MixCurvePoint>? {
        if (array == null || array.length() < 4) return null
        val points = ArrayList<com.music.zenith.data.settings.MixCurvePoint>()
        var i = 0
        while (i + 1 < array.length()) {
            points.add(
                com.music.zenith.data.settings.MixCurvePoint(
                    array.getDouble(i).toFloat().coerceIn(0f, 1f),
                    array.getDouble(i + 1).toFloat().coerceIn(0f, 1f),
                ),
            )
            i += 2
        }
        return points.sortedBy { it.x }.takeIf { it.size >= 2 }
    }

    private fun readMixPairConfigs(): Map<String, MixPairConfig> {
        val raw = prefs.getString(KEY_MIX_PAIR_CONFIGS, null) ?: return emptyMap()
        return runCatching {
            val json = org.json.JSONObject(raw)
            val out = LinkedHashMap<String, MixPairConfig>()
            json.keys().forEach { pair ->
                val entry = json.getJSONObject(pair)
                out[pair] = MixPairConfig(
                    bars = if (entry.has("b")) entry.getInt("b") else null,
                    style = if (entry.has("s")) {
                        runCatching { AutomixTransitionStyle.valueOf(entry.getString("s")) }.getOrNull()
                    } else {
                        null
                    },
                    fadeOut = curveFromJson(entry.optJSONArray("fo")),
                    fadeIn = curveFromJson(entry.optJSONArray("fi")),
                    eqOut = curveFromJson(entry.optJSONArray("eo")),
                    eqIn = curveFromJson(entry.optJSONArray("ei")),
                    filterOut = curveFromJson(entry.optJSONArray("lo")),
                    filterIn = curveFromJson(entry.optJSONArray("li")),
                    effect = curveFromJson(entry.optJSONArray("ec")),
                )
            }
            out as Map<String, MixPairConfig>
        }.getOrDefault(emptyMap())
    }

    private fun writeMixPoints(trackId: String, value: MixPoints?) {
        val next = LinkedHashMap(mixPointsByTrack.value)
        next.remove(trackId)
        if (value != null && (value.outSeconds != null || value.inSeconds != null)) next[trackId] = value
        while (next.size > MAX_MIX_POINT_TRACKS) next.remove(next.keys.first())
        mixPointsByTrack.value = next
        val json = org.json.JSONObject()
        next.forEach { (id, points) ->
            val entry = org.json.JSONObject()
            points.outSeconds?.let { entry.put("o", it) }
            points.inSeconds?.let { entry.put("i", it) }
            json.put(id, entry)
        }
        prefs.edit().putString(KEY_MIX_POINTS_BY_TRACK, json.toString()).apply()
    }

    private fun readMixPoints(): Map<String, MixPoints> {
        val raw = prefs.getString(KEY_MIX_POINTS_BY_TRACK, null) ?: return emptyMap()
        return runCatching {
            val json = org.json.JSONObject(raw)
            val out = LinkedHashMap<String, MixPoints>()
            json.keys().forEach { id ->
                val entry = json.getJSONObject(id)
                out[id] = MixPoints(
                    outSeconds = if (entry.has("o")) entry.getDouble("o") else null,
                    inSeconds = if (entry.has("i")) entry.getDouble("i") else null,
                )
            }
            out as Map<String, MixPoints>
        }.getOrDefault(emptyMap())
    }

    /** Spatial audio for [trackId]: its own saved choice, else the global switch. */
    fun spatialAudioFor(trackId: String?): Boolean =
        trackId?.let { spatialAudioByTrack.value[it] } ?: spatialAudio.value

    /** Saves the choice for [trackId] right away; the oldest entries drop past the cap. */
    fun setSpatialAudioForTrack(trackId: String, value: Boolean) {
        if (trackId.isBlank()) return
        val next = LinkedHashMap(spatialAudioByTrack.value)
        next.remove(trackId)
        next[trackId] = value
        while (next.size > MAX_SPATIAL_TRACKS) next.remove(next.keys.first())
        spatialAudioByTrack.value = next
        val json = org.json.JSONObject()
        next.forEach { (id, on) -> json.put(id, on) }
        prefs.edit().putString(KEY_SPATIAL_AUDIO_BY_TRACK, json.toString()).apply()
    }

    private fun readSpatialAudioByTrack(): Map<String, Boolean> {
        val raw = prefs.getString(KEY_SPATIAL_AUDIO_BY_TRACK, null) ?: return emptyMap()
        return runCatching {
            val json = org.json.JSONObject(raw)
            val out = LinkedHashMap<String, Boolean>()
            json.keys().forEach { out[it] = json.getBoolean(it) }
            out as Map<String, Boolean>
        }.getOrDefault(emptyMap())
    }

    fun setEqualizerEnabled(value: Boolean) {
        equalizerEnabled.value = value
        prefs.edit().putBoolean(KEY_EQ_ENABLED, value).apply()
    }

    fun setEqualizerMode(value: EqualizerMode) {
        equalizerMode.value = value
        prefs.edit().putString(KEY_EQ_MODE, value.name).apply()
    }

    fun setEqualizerTone(x: Int, y: Int) {
        val steps = EqLayout.TONE_STEPS
        val clampedX = x.coerceIn(-steps, steps)
        val clampedY = y.coerceIn(-steps, steps)
        equalizerToneX.value = clampedX
        equalizerToneY.value = clampedY
        prefs.edit().putInt(KEY_EQ_TONE_X, clampedX).putInt(KEY_EQ_TONE_Y, clampedY).apply()
    }

    fun setEqualizerFocused(value: Boolean) {
        equalizerFocused.value = value
        prefs.edit().putBoolean(KEY_EQ_FOCUSED, value).apply()
    }

    fun setEqualizerBalance(value: Float) {
        val clamped = value.coerceIn(-1f, 1f)
        equalizerBalance.value = clamped
        prefs.edit().putFloat(KEY_EQ_BALANCE, clamped).apply()
    }

    /**
     * Writes the manual tab's seven gains, and renames the preset row to suit.
     *
     * Stored as text rather than seven keys of their own so that a backup
     * carries them: [exportPrefs] copies the preference file as it stands, and
     * one string is one thing to keep in step rather than seven.
     */
    fun setEqualizerBands(values: List<Float>) {
        val clamped = List(EqLayout.MANUAL_COUNT) {
            values.getOrElse(it) { 0f }.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
        }
        equalizerBands.value = clamped
        equalizerPreset.value = EqualizerPreset.matching(clamped)
        prefs.edit().putString(KEY_EQ_BANDS, clamped.joinToString(",")).apply()
    }

    /** Applies a preset's curve. [EqualizerPreset.CUSTOM] carries none, so it does nothing. */
    fun setEqualizerPreset(preset: EqualizerPreset) {
        if (preset == EqualizerPreset.CUSTOM) return
        setEqualizerBands(preset.bands)
    }

    private fun readEqualizerBands(): List<Float> {
        val stored = prefs.getString(KEY_EQ_BANDS, null)
            ?.split(",")
            ?.mapNotNull { it.trim().toFloatOrNull() }
            .orEmpty()
        // Padded rather than rejected: a backup written by a build with a
        // different number of bands should restore the ones it does have.
        return List(EqLayout.MANUAL_COUNT) {
            stored.getOrElse(it) { 0f }.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
        }
    }

    fun setPlaybackSpeed(value: Float) {
        playbackSpeed.value = value
        prefs.edit().putFloat(KEY_SPEED, value).apply()
    }

    /** Dibulatkan agar 0.8 x 1.25 tepat 1.0 dan pengecekan "bukan 1x" tidak salah. */
    private fun effectivePlaybackSpeed(): Float =
        Math.round(playbackRate.value * playbackTempo.value * 1000f) / 1000f

    fun setPlaybackRate(value: Float) {
        playbackRate.value = value
        prefs.edit().putFloat(KEY_PLAYBACK_RATE, value).apply()
        setPlaybackSpeed(effectivePlaybackSpeed())
    }

    fun setPlaybackTempo(value: Float) {
        playbackTempo.value = value
        prefs.edit().putFloat(KEY_PLAYBACK_TEMPO, value).apply()
        setPlaybackSpeed(effectivePlaybackSpeed())
    }

    fun resetPlaybackSpeedAndTempo() {
        playbackRate.value = 1.0f
        playbackTempo.value = 1.0f
        prefs.edit()
            .putFloat(KEY_PLAYBACK_RATE, 1.0f)
            .putFloat(KEY_PLAYBACK_TEMPO, 1.0f)
            .apply()
        setPlaybackSpeed(1.0f)
    }

    fun setShowNerdStats(value: Boolean) {
        showNerdStats.value = value
        prefs.edit().putBoolean(KEY_NERD_STATS, value).apply()
    }

    fun setShowListenTogetherTab(value: Boolean) {
        // Guard: turning Together on turns Radio off, so both are never active.
        val radioOff = value && showRadioTab.value
        showListenTogetherTab.value = value
        if (radioOff) showRadioTab.value = false
        val editor = prefs.edit().putBoolean(KEY_LISTEN_TOGETHER_TAB, value)
        if (radioOff) editor.putBoolean(KEY_RADIO_TAB, false)
        editor.apply()
    }

    fun setShowRadioTab(value: Boolean) {
        // Guard: turning Radio on turns Together off, so both are never active.
        val togetherOff = value && showListenTogetherTab.value
        showRadioTab.value = value
        if (togetherOff) showListenTogetherTab.value = false
        val editor = prefs.edit().putBoolean(KEY_RADIO_TAB, value)
        if (togetherOff) editor.putBoolean(KEY_LISTEN_TOGETHER_TAB, false)
        editor.apply()
    }

    fun setSearchTabSeparate(value: Boolean) {
        searchTabSeparate.value = value
        prefs.edit().putBoolean(KEY_SEARCH_TAB_SEPARATE, value).apply()
    }

    fun setShowListenTogetherButton(value: Boolean) {
        showListenTogetherButton.value = value
        prefs.edit().putBoolean(KEY_LISTEN_TOGETHER_BUTTON, value).apply()
    }

    fun setArtistPageAlwaysDark(value: Boolean) {
        artistPageAlwaysDark.value = value
        prefs.edit().putBoolean(KEY_ARTIST_PAGE_DARK, value).apply()
    }

    fun setKeepVideoMode(value: Boolean) {
        keepVideoMode.value = value
        prefs.edit().putBoolean(KEY_KEEP_VIDEO, value).apply()
    }

    fun setThemeMode(value: ThemeMode) {
        themeMode.value = value
        prefs.edit().putString(KEY_THEME, value.name).apply()
    }

    fun setAppFont(value: AppFont) {
        appFont.value = value
        prefs.edit().putString(KEY_APP_FONT, value.name).apply()
    }

    fun setCoverSlideAnimation(value: Boolean) {
        coverSlideAnimation.value = value
        prefs.edit().putBoolean(KEY_COVER_SLIDE_ANIMATION, value).apply()
    }

    fun setCoverFluidAnimation(value: Boolean) {
        coverFluidAnimation.value = value
        prefs.edit().putBoolean(KEY_COVER_FLUID_ANIMATION, value).apply()
    }

    fun setCoverMixOnlyEffects(value: Boolean) {
        coverMixOnlyEffects.value = value
        prefs.edit().putBoolean(KEY_COVER_MIX_ONLY_EFFECTS, value).apply()
    }

    fun setAccentColor(value: AccentColor) {
        accentColor.value = value
        prefs.edit().putString(KEY_ACCENT_COLOR, value.name).apply()
    }

    fun setReduceAnimation(value: Boolean) {
        reduceAnimation.value = value
        if (value) highPerformanceMode.value = false
        val editor = prefs.edit().putBoolean(KEY_REDUCE_ANIMATION, value)
        if (value) editor.putBoolean(KEY_HIGH_PERFORMANCE_MODE, false)
        editor.apply()
    }

    fun setOnboardingComplete() {
        onboardingComplete.value = true
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETE, true).apply()
    }

    fun setPauseOnZeroVolume(value: Boolean) {
        pauseOnZeroVolume.value = value
        prefs.edit().putBoolean(KEY_PAUSE_ON_ZERO_VOLUME, value).apply()
    }

    fun setSmoothPause(value: Boolean) {
        smoothPause.value = value
        prefs.edit().putBoolean(KEY_SMOOTH_PAUSE, value).apply()
    }

    fun setStopOnTaskRemoved(value: Boolean) {
        stopOnTaskRemoved.value = value
        prefs.edit().putBoolean(KEY_STOP_ON_TASK_REMOVED, value).apply()
    }

    fun setHideVolumeBar(value: Boolean) {
        hideVolumeBar.value = value
        prefs.edit().putBoolean(KEY_HIDE_VOLUME_BAR, value).apply()
    }

    fun setHideStatusBarInPlayer(value: Boolean) {
        hideStatusBarInPlayer.value = value
        prefs.edit().putBoolean(KEY_HIDE_STATUS_BAR_IN_PLAYER, value).apply()
    }

    fun setKeepScreenOn(value: Boolean) {
        keepScreenOn.value = value
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()
    }

    fun setAutoPlayOnBluetoothConnection(value: Boolean) {
        autoPlayOnBluetoothConnection.value = value
        prefs.edit().putBoolean(KEY_AUTO_PLAY_ON_BLUETOOTH_CONNECTION, value).apply()
    }

    fun setHideSongStatus(value: Boolean) {
        hideSongStatus.value = value
        prefs.edit().putBoolean(KEY_HIDE_SONG_STATUS, value).apply()
    }

    fun setShowQueueHistory(value: Boolean) {
        showQueueHistory.value = value
        prefs.edit().putBoolean(KEY_SHOW_QUEUE_HISTORY, value).apply()
    }

    fun setSwipeToPlayNext(value: Boolean) {
        swipeToPlayNext.value = value
        prefs.edit().putBoolean(KEY_SWIPE_TO_PLAY_NEXT, value).apply()
    }

    fun setDontRepeatSuggestions(value: Boolean) {
        dontRepeatSuggestions.value = value
        prefs.edit().putBoolean(KEY_DONT_REPEAT_SUGGESTIONS, value).apply()
    }

    fun setSmartVersionAlignment(value: Boolean) {
        smartVersionAlignment.value = value
        prefs.edit().putBoolean(KEY_SMART_VERSION_ALIGNMENT, value).apply()
    }

    fun setAutoMusicOnly(value: Boolean) {
        autoMusicOnly.value = value
        prefs.edit().putBoolean(KEY_AUTO_MUSIC_ONLY, value).apply()
        // Music-only shows covers, not video frames, so squares go with it.
        if (value) setSquareVideoCovers(true)
    }

    fun setHideHomeRecents(value: Boolean) {
        hideHomeRecents.value = value
        prefs.edit().putBoolean(KEY_HIDE_HOME_RECENTS, value).apply()
    }

    fun setLyricsCardLogo(value: Boolean) {
        lyricsCardLogo.value = value
        prefs.edit().putBoolean(KEY_LYRICS_CARD_LOGO, value).apply()
    }

    fun setLyricsCardQuality(value: Boolean) {
        lyricsCardQuality.value = value
        prefs.edit().putBoolean(KEY_LYRICS_CARD_QUALITY, value).apply()
    }

    fun setHideHomeBranding(value: Boolean) {
        hideHomeBranding.value = value
        prefs.edit().putBoolean(KEY_HIDE_HOME_BRANDING, value).apply()
    }

    fun setHideHomeVideos(value: Boolean) {
        hideHomeVideos.value = value
        prefs.edit().putBoolean(KEY_HIDE_HOME_VIDEOS, value).apply()
    }

    fun setHideHomeTopPicks(value: Boolean) {
        hideHomeTopPicks.value = value
        prefs.edit().putBoolean(KEY_HIDE_HOME_TOP_PICKS, value).apply()
    }

    fun setHideHomeMoods(value: Boolean) {
        hideHomeMoods.value = value
        prefs.edit().putBoolean(KEY_HIDE_HOME_MOODS, value).apply()
    }

    fun setSquareVideoCovers(value: Boolean) {
        squareVideoCovers.value = value
        VideoThumbnails.square = value
        prefs.edit().putBoolean(KEY_SQUARE_VIDEO_COVERS, value).apply()
    }

    fun setStillVideoCovers(value: Boolean) {
        stillVideoCovers.value = value
        prefs.edit().putBoolean(KEY_STILL_VIDEO_COVERS, value).apply()
    }

    fun setHomeLayout(value: HomeLayout) {
        homeLayout.value = value
        prefs.edit().putString(KEY_HOME_LAYOUT, value.encode()).apply()
        // Top Picks and Find Your Mood are hidden from the layout now: keep their
        // flags in step, since the feed and Home still read them. Resetting the
        // layout shows both again.
        val recentsKey = homeShelfKey("Recents")
        if (!value.isCustom) {
            setHideHomeTopPicks(false)
            setHideHomeMoods(false)
            setHideHomeRecents(false)
        } else {
            if (value.slots.any { it.key == recentsKey }) {
                setHideHomeRecents(value.isHidden(recentsKey))
            }
            if (value.slots.any { it.key == HOME_SLOT_TOP_PICKS }) {
                setHideHomeTopPicks(value.isHidden(HOME_SLOT_TOP_PICKS))
            }
            if (value.slots.any { it.key == HOME_SLOT_MOODS }) {
                setHideHomeMoods(value.isHidden(HOME_SLOT_MOODS))
            }
        }
    }

    fun setLibraryLayout(value: HomeLayout) {
        libraryLayout.value = value
        prefs.edit().putString(KEY_LIBRARY_LAYOUT, value.encode()).apply()
    }

    fun setLibraryArtistsRow(value: Boolean) {
        libraryArtistsRow.value = value
        prefs.edit().putBoolean(KEY_LIBRARY_ARTISTS_ROW, value).apply()
    }

    fun setReduceDynamicBlur(value: Boolean) {
        reduceDynamicBlur.value = value
        if (value) highPerformanceMode.value = false
        val editor = prefs.edit().putBoolean(KEY_REDUCE_BLUR, value)
        if (value) editor.putBoolean(KEY_HIGH_PERFORMANCE_MODE, false)
        editor.apply()
    }

    fun setLiquidGlass(value: Boolean) {
        liquidGlass.value = value
        prefs.edit().putBoolean(KEY_LIQUID_GLASS, value).apply()
    }

    fun setGlassOutsideNavBar(value: Boolean) {
        glassOutsideNavBar.value = value
        prefs.edit().putBoolean(KEY_GLASS_OUTSIDE_NAV_BAR, value).apply()
    }

    fun setFrostedGlass(value: Boolean) {
        frostedGlass.value = value
        prefs.edit().putBoolean(KEY_FROSTED_GLASS, value).apply()
    }

    fun setGlassClarity(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        glassClarity.value = GlassClarity(clamped)
        prefs.edit().putFloat(KEY_GLASS_CLARITY_LEVEL, clamped).apply()
    }

    fun setPopupGlassClarity(dark: Boolean, level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        (if (dark) popupGlassClarityLevelDark else popupGlassClarityLevel).value = clamped
        val key = if (dark) KEY_POPUP_GLASS_CLARITY + KEY_DARK_SUFFIX else KEY_POPUP_GLASS_CLARITY
        prefs.edit().putFloat(key, clamped).apply()
    }

    fun setPopupGlassBlur(dark: Boolean, value: Float) {
        val clamped = value.coerceIn(0f, 2f)
        (if (dark) popupGlassBlurDark else popupGlassBlur).value = clamped
        val key = if (dark) KEY_POPUP_GLASS_BLUR + KEY_DARK_SUFFIX else KEY_POPUP_GLASS_BLUR
        prefs.edit().putFloat(key, clamped).apply()
    }

    fun setPopupGlassTint(dark: Boolean, value: Float) {
        val clamped = value.coerceIn(0f, 2f)
        (if (dark) popupGlassTintDark else popupGlassTint).value = clamped
        val key = if (dark) KEY_POPUP_GLASS_TINT + KEY_DARK_SUFFIX else KEY_POPUP_GLASS_TINT
        prefs.edit().putFloat(key, clamped).apply()
    }

    fun setPopupGlassShade(dark: Boolean, value: Float) {
        val clamped = value.coerceIn(0f, 0.9f)
        (if (dark) popupGlassShadeDark else popupGlassShade).value = clamped
        val key = if (dark) "popup_glass_shade" + KEY_DARK_SUFFIX else "popup_glass_shade"
        prefs.edit().putFloat(key, clamped).apply()
    }

    fun resetPopupGlass(dark: Boolean) {
        setPopupGlassClarity(dark, POPUP_CLARITY_DEFAULT)
        setPopupGlassBlur(dark, 1f)
        setPopupGlassTint(dark, if (dark) POPUP_TINT_DEFAULT_DARK else POPUP_TINT_DEFAULT_LIGHT)
        setPopupGlassShade(
            dark,
            if (dark) {
                com.music.zenith.ui.components.POPUP_SHADE_DEFAULT_DARK
            } else {
                com.music.zenith.ui.components.POPUP_SHADE_DEFAULT
            },
        )
    }

    fun setGlassCustom(value: GlassCustom) {
        val v = value.coerced()
        glassCustom.value = v
        prefs.edit()
            .putFloat(KEY_GLASS_BLUR, v.blur)
            .putFloat(KEY_GLASS_SATURATION, v.saturation)
            .putFloat(KEY_GLASS_TINT, v.tint)
            .putFloat(KEY_GLASS_REFRACTION, v.refraction)
            .putFloat(KEY_GLASS_REFRACTION_WIDTH, v.refractionWidth)
            .putBoolean(KEY_GLASS_DEPTH, v.depth)
            .putFloat(KEY_GLASS_RAINBOW, v.rainbow)
            .putFloat(KEY_GLASS_RIM, v.rim)
            .putFloat(KEY_GLASS_SHADOW, v.shadow)
            .putFloat(KEY_GLASS_QUALITY, v.quality)
            .apply()
    }

    fun setGlassIndicator(value: GlassIndicator) {
        val v = value.coerced()
        glassIndicator.value = v
        prefs.edit()
            .putBoolean(KEY_GIND_REST_LENS, v.restLens)
            .putFloat(KEY_GIND_REST_REFRACTION, v.restRefraction)
            .putFloat(KEY_GIND_REST_WIDTH, v.restRefractionWidth)
            .putFloat(KEY_GIND_LIFT_REFRACTION, v.liftRefraction)
            .putFloat(KEY_GIND_LIFT_WIDTH, v.liftRefractionWidth)
            .putFloat(KEY_GIND_RAINBOW, v.rainbow)
            .putBoolean(KEY_GIND_DEPTH, v.depth)
            .putFloat(KEY_GIND_BLUR, v.blur)
            .putFloat(KEY_GIND_SATURATION, v.saturation)
            .putFloat(KEY_GIND_BRIGHTNESS, v.brightness)
            .putFloat(KEY_GIND_FILL, v.fill)
            .putFloat(KEY_GIND_RIM, v.rim)
            .putFloat(KEY_GIND_INNER_SHADOW, v.innerShadow)
            .putFloat(KEY_GIND_INNER_RADIUS, v.innerRadius)
            .putFloat(KEY_GIND_SHADOW, v.shadow)
            .putFloat(KEY_GIND_LIFT, v.lift)
            .putFloat(KEY_GIND_ICON_LIFT, v.iconLift)
            .putFloat(KEY_GIND_SQUASH, v.squash)
            .apply()
    }

    fun setGlassBar(value: GlassBarLayout) {
        val v = value.coerced()
        GlassBarMetrics.update(v)
        prefs.edit()
            .putFloat(KEY_GBAR_TAB_ICON, v.tabIconSize)
            .putFloat(KEY_GBAR_TAB_PADDING, v.tabPadding)
            .putFloat(KEY_GBAR_LABEL_GAP, v.labelGap)
            .putFloat(KEY_GBAR_PILL_INSET, v.pillInset)
            .putFloat(KEY_GBAR_PLAYER_HEIGHT, v.playerHeight)
            .putFloat(KEY_GBAR_PLAYER_ART, v.playerArt)
            .putFloat(KEY_GBAR_PLAYER_TITLE, v.playerTitleSize)
            .putFloat(KEY_GBAR_PLAYER_ARTIST, v.playerArtistSize)
            .putFloat(KEY_GBAR_COMPONENT_GAP, v.componentGap)
            .putFloat(KEY_GBAR_SIDE_MARGIN, v.sideMargin)
            .putFloat(KEY_GBAR_BOTTOM_LIFT, v.bottomLift)
            .putFloat(KEY_GBAR_INLINE_GUTTER, v.inlineGutter)
            .putFloat(KEY_GBAR_INLINE_GAP, v.inlineGap)
            .putFloat(KEY_GBAR_INLINE_LIFT, v.inlineLift)
            .putFloat(KEY_GBAR_EDGE_DEPTH, v.edgeDepth)
            .apply()
    }

    fun resetGlassBar() = setGlassBar(GlassBarLayout.DEFAULT)

    const val GLASS_USER_PRESET_NAME_MAX = 24
    const val GLASS_USER_PRESETS_MAX = 20

    /**
     * Menyimpan seluruh pengaturan kaca saat ini sebagai preset bernama. Nama yang
     * sama (tanpa membedakan huruf besar kecil) menimpa preset lama.
     */
    fun saveGlassUserPreset(name: String) {
        val clean = name.trim().take(GLASS_USER_PRESET_NAME_MAX)
        if (clean.isEmpty()) return
        val existing = glassUserPresets.value.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (existing == null && glassUserPresets.value.size >= GLASS_USER_PRESETS_MAX) return
        val preset = GlassUserPreset(
            id = existing?.id ?: java.util.UUID.randomUUID().toString(),
            name = clean,
            level = glassClarity.value.level,
            frosted = frostedGlass.value,
            custom = glassCustom.value,
            indicator = glassIndicator.value,
            bar = GlassBarMetrics.layout,
            popup = currentPopupGlass(),
        )
        val next = if (existing == null) {
            glassUserPresets.value + preset
        } else {
            glassUserPresets.value.map { if (it.id == existing.id) preset else it }
        }
        persistGlassUserPresets(next)
    }

    fun applyGlassUserPreset(preset: GlassUserPreset) {
        setGlassClarity(preset.level)
        setGlassCustom(preset.custom)
        setGlassIndicator(preset.indicator)
        setGlassBar(preset.bar)
        setFrostedGlass(preset.frosted)
        // Preset lama tidak membawa setelan popup, jadi dibiarkan.
        preset.popup?.let(::applyPopupGlass)
    }

    enum class GlassImportResult { OK, INVALID, FULL }

    private const val GLASS_SHARE_PREFIX = "zenith-glass:v1:"

    /** Kode teks preset yang bisa ditempel di chat lalu diimpor orang lain. */
    fun exportGlassUserPreset(preset: GlassUserPreset): String {
        val json = glassUserPresetToJson(preset).toString()
        val encoded = android.util.Base64.encodeToString(
            json.toByteArray(Charsets.UTF_8),
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
        )
        return GLASS_SHARE_PREFIX + encoded
    }

    /** Membaca kode hasil [exportGlassUserPreset] dan menambahkannya ke My presets. */
    fun importGlassUserPreset(code: String): GlassImportResult {
        val body = code.substringAfter(GLASS_SHARE_PREFIX, "").trim().takeWhile { !it.isWhitespace() }
        if (body.isEmpty()) return GlassImportResult.INVALID
        val parsed = runCatching {
            val raw = android.util.Base64.decode(
                body,
                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
            )
            glassUserPresetFromJson(org.json.JSONObject(String(raw, Charsets.UTF_8)))
        }.getOrNull() ?: return GlassImportResult.INVALID
        if (glassUserPresets.value.size >= GLASS_USER_PRESETS_MAX) return GlassImportResult.FULL
        val base = parsed.name.trim().take(GLASS_USER_PRESET_NAME_MAX).ifEmpty { "Preset" }
        var name = base
        var counter = 2
        while (glassUserPresets.value.any { it.name.equals(name, ignoreCase = true) }) {
            val suffix = " ($counter)"
            name = base.take(GLASS_USER_PRESET_NAME_MAX - suffix.length) + suffix
            counter++
        }
        persistGlassUserPresets(
            glassUserPresets.value + parsed.copy(id = java.util.UUID.randomUUID().toString(), name = name),
        )
        return GlassImportResult.OK
    }

    fun deleteGlassUserPreset(id: String) {
        persistGlassUserPresets(glassUserPresets.value.filterNot { it.id == id })
    }

    private fun persistGlassUserPresets(list: List<GlassUserPreset>) {
        glassUserPresets.value = list
        val array = org.json.JSONArray()
        list.forEach { array.put(glassUserPresetToJson(it)) }
        prefs.edit().putString(KEY_GLASS_USER_PRESETS, array.toString()).apply()
    }

    private fun readGlassUserPresets(): List<GlassUserPreset> {
        val raw = prefs.getString(KEY_GLASS_USER_PRESETS, null) ?: return emptyList()
        return runCatching {
            val array = org.json.JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                runCatching { glassUserPresetFromJson(array.getJSONObject(index)) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    private fun org.json.JSONObject.putF(key: String, value: Float): org.json.JSONObject =
        put(key, value.toDouble())

    private fun org.json.JSONObject.optF(key: String, def: Float): Float =
        optDouble(key, def.toDouble()).toFloat()

    fun currentPopupGlass() = GlassPopupSettings(
        clarity = popupGlassClarityLevel.value,
        blur = popupGlassBlur.value,
        tint = popupGlassTint.value,
        shade = popupGlassShade.value,
        clarityDark = popupGlassClarityLevelDark.value,
        blurDark = popupGlassBlurDark.value,
        tintDark = popupGlassTintDark.value,
        shadeDark = popupGlassShadeDark.value,
    )

    private fun applyPopupGlass(p: GlassPopupSettings) {
        setPopupGlassClarity(false, p.clarity)
        setPopupGlassBlur(false, p.blur)
        setPopupGlassTint(false, p.tint)
        setPopupGlassShade(false, p.shade)
        setPopupGlassClarity(true, p.clarityDark)
        setPopupGlassBlur(true, p.blurDark)
        setPopupGlassTint(true, p.tintDark)
        setPopupGlassShade(true, p.shadeDark)
    }

    private fun popupGlassToJson(p: GlassPopupSettings): org.json.JSONObject =
        org.json.JSONObject()
            .putF("clarity", p.clarity).putF("blur", p.blur)
            .putF("tint", p.tint).putF("shade", p.shade)
            .putF("clarityDark", p.clarityDark).putF("blurDark", p.blurDark)
            .putF("tintDark", p.tintDark).putF("shadeDark", p.shadeDark)

    private fun popupGlassFromJson(o: org.json.JSONObject) = GlassPopupSettings(
        clarity = o.optF("clarity", POPUP_CLARITY_DEFAULT),
        blur = o.optF("blur", 1f).coerceIn(0f, 2f),
        tint = o.optF("tint", POPUP_TINT_DEFAULT_LIGHT).coerceIn(0f, 2f),
        shade = o.optF("shade", com.music.zenith.ui.components.POPUP_SHADE_DEFAULT).coerceIn(0f, 0.9f),
        clarityDark = o.optF("clarityDark", POPUP_CLARITY_DEFAULT),
        blurDark = o.optF("blurDark", 1f).coerceIn(0f, 2f),
        tintDark = o.optF("tintDark", POPUP_TINT_DEFAULT_DARK).coerceIn(0f, 2f),
        shadeDark = o.optF("shadeDark", com.music.zenith.ui.components.POPUP_SHADE_DEFAULT_DARK)
            .coerceIn(0f, 0.9f),
    )

    private fun glassUserPresetToJson(p: GlassUserPreset): org.json.JSONObject {
        val c = p.custom
        val i = p.indicator
        val b = p.bar
        val custom = org.json.JSONObject()
            .putF("blur", c.blur).putF("saturation", c.saturation).putF("tint", c.tint)
            .putF("refraction", c.refraction).putF("refractionWidth", c.refractionWidth)
            .put("depth", c.depth).putF("rainbow", c.rainbow).putF("rim", c.rim)
            .putF("shadow", c.shadow).putF("quality", c.quality)
        val indicator = org.json.JSONObject()
            .put("restLens", i.restLens).putF("restRefraction", i.restRefraction)
            .putF("restRefractionWidth", i.restRefractionWidth)
            .putF("liftRefraction", i.liftRefraction)
            .putF("liftRefractionWidth", i.liftRefractionWidth).putF("rainbow", i.rainbow)
            .put("depth", i.depth).putF("blur", i.blur).putF("saturation", i.saturation)
            .putF("brightness", i.brightness).putF("fill", i.fill).putF("rim", i.rim)
            .putF("innerShadow", i.innerShadow).putF("innerRadius", i.innerRadius)
            .putF("shadow", i.shadow).putF("lift", i.lift).putF("iconLift", i.iconLift)
            .putF("squash", i.squash)
        val bar = org.json.JSONObject()
            .putF("tabIconSize", b.tabIconSize).putF("tabPadding", b.tabPadding)
            .putF("labelGap", b.labelGap).putF("pillInset", b.pillInset)
            .putF("playerHeight", b.playerHeight).putF("playerArt", b.playerArt)
            .putF("playerTitleSize", b.playerTitleSize).putF("playerArtistSize", b.playerArtistSize)
            .putF("componentGap", b.componentGap).putF("sideMargin", b.sideMargin)
            .putF("bottomLift", b.bottomLift).putF("inlineGutter", b.inlineGutter)
            .putF("inlineGap", b.inlineGap).putF("inlineLift", b.inlineLift)
            .putF("edgeDepth", b.edgeDepth)
        return org.json.JSONObject()
            .put("id", p.id).put("name", p.name).putF("level", p.level)
            .put("frosted", p.frosted)
            .put("custom", custom).put("indicator", indicator).put("bar", bar)
            .apply { p.popup?.let { put("popup", popupGlassToJson(it)) } }
    }

    private fun glassUserPresetFromJson(o: org.json.JSONObject): GlassUserPreset {
        val c0 = GlassPreset.DEFAULT.custom
        val i0 = GlassPreset.DEFAULT.indicator
        val b0 = GlassBarLayout.DEFAULT
        val c = o.getJSONObject("custom")
        val i = o.getJSONObject("indicator")
        val b = o.getJSONObject("bar")
        return GlassUserPreset(
            id = o.getString("id"),
            name = o.getString("name"),
            level = o.optF("level", GlassPreset.DEFAULT.level).coerceIn(0f, 1f),
            frosted = o.optBoolean("frosted", false),
            custom = GlassCustom(
                blur = c.optF("blur", c0.blur),
                saturation = c.optF("saturation", c0.saturation),
                tint = c.optF("tint", c0.tint),
                refraction = c.optF("refraction", c0.refraction),
                refractionWidth = c.optF("refractionWidth", c0.refractionWidth),
                depth = c.optBoolean("depth", c0.depth),
                rainbow = c.optF("rainbow", c0.rainbow),
                rim = c.optF("rim", c0.rim),
                shadow = c.optF("shadow", c0.shadow),
                quality = c.optF("quality", c0.quality),
            ).coerced(),
            indicator = GlassIndicator(
                restLens = i.optBoolean("restLens", i0.restLens),
                restRefraction = i.optF("restRefraction", i0.restRefraction),
                restRefractionWidth = i.optF("restRefractionWidth", i0.restRefractionWidth),
                liftRefraction = i.optF("liftRefraction", i0.liftRefraction),
                liftRefractionWidth = i.optF("liftRefractionWidth", i0.liftRefractionWidth),
                rainbow = i.optF("rainbow", i0.rainbow),
                depth = i.optBoolean("depth", i0.depth),
                blur = i.optF("blur", i0.blur),
                saturation = i.optF("saturation", i0.saturation),
                brightness = i.optF("brightness", i0.brightness),
                fill = i.optF("fill", i0.fill),
                rim = i.optF("rim", i0.rim),
                innerShadow = i.optF("innerShadow", i0.innerShadow),
                innerRadius = i.optF("innerRadius", i0.innerRadius),
                shadow = i.optF("shadow", i0.shadow),
                lift = i.optF("lift", i0.lift),
                iconLift = i.optF("iconLift", i0.iconLift),
                squash = i.optF("squash", i0.squash),
            ).coerced(),
            bar = GlassBarLayout(
                tabIconSize = b.optF("tabIconSize", b0.tabIconSize),
                tabPadding = b.optF("tabPadding", b0.tabPadding),
                labelGap = b.optF("labelGap", b0.labelGap),
                pillInset = b.optF("pillInset", b0.pillInset),
                playerHeight = b.optF("playerHeight", b0.playerHeight),
                playerArt = b.optF("playerArt", b0.playerArt),
                playerTitleSize = b.optF("playerTitleSize", b0.playerTitleSize),
                playerArtistSize = b.optF("playerArtistSize", b0.playerArtistSize),
                componentGap = b.optF("componentGap", b0.componentGap),
                sideMargin = b.optF("sideMargin", b0.sideMargin),
                bottomLift = b.optF("bottomLift", b0.bottomLift),
                inlineGutter = b.optF("inlineGutter", b0.inlineGutter),
                inlineGap = b.optF("inlineGap", b0.inlineGap),
                inlineLift = b.optF("inlineLift", b0.inlineLift),
                edgeDepth = b.optF("edgeDepth", b0.edgeDepth),
            ).coerced(),
            popup = o.optJSONObject("popup")?.let(::popupGlassFromJson),
        )
    }

    /** Tema gelap yang sedang aktif, dipakai preset yang punya nilai terang dan gelap. */
    private var glassDarkTheme = false

    fun applyGlassPreset(preset: GlassPreset) {
        setGlassClarity(preset.level)
        setGlassCustom(preset.customFor(glassDarkTheme))
        setGlassIndicator(preset.indicatorFor(glassDarkTheme))
        setFrostedGlass(preset.frosted)
    }

    /** Tema berganti: kalau masih memakai preset Zenith, nilainya ikut tema baru. */
    fun syncGlassPresetTheme(dark: Boolean) {
        glassDarkTheme = dark
        val preset = GlassPreset.DEFAULT
        if (preset.matches(glassClarity.value.level, glassCustom.value, glassIndicator.value, frostedGlass.value)) {
            applyGlassPreset(preset)
        }
    }

    fun setProgressiveBlur(value: Boolean) {
        progressiveBlur.value = value
        prefs.edit().putBoolean(KEY_PROGRESSIVE_BLUR, value).apply()
    }

    fun setHighPerformanceMode(value: Boolean) {
        highPerformanceMode.value = value
        if (value) {
            reduceAnimation.value = false
            reduceDynamicBlur.value = false
        }
        val editor = prefs.edit().putBoolean(KEY_HIGH_PERFORMANCE_MODE, value)
        if (value) {
            editor.putBoolean(KEY_REDUCE_ANIMATION, false)
            editor.putBoolean(KEY_REDUCE_BLUR, false)
        }
        editor.apply()
    }

    fun setPerformanceRefreshRate(value: Int) {
        val normalized = normalizePerformanceRefreshRate(value)
        performanceRefreshRate.value = normalized
        prefs.edit().putInt(KEY_PERFORMANCE_REFRESH_RATE, normalized).apply()
    }

    fun setLyricsBlur(value: Boolean) {
        lyricsBlur.value = value
        prefs.edit().putBoolean(KEY_LYRICS_BLUR, value).apply()
    }

    fun setLiquidFlow(value: Boolean) {
        liquidFlow.value = value
        prefs.edit().putBoolean(KEY_LIQUID_FLOW, value).apply()
        if (value) {
            setGlowWave(false)
            setLuminaFlow(false)
        }
    }

    fun setGlowWave(value: Boolean) {
        glowWave.value = value
        prefs.edit().putBoolean(KEY_GLOW_WAVE, value).apply()
        if (value) {
            setLiquidFlow(false)
            setLuminaFlow(false)
        }
    }

    fun setLuminaFlow(value: Boolean) {
        luminaFlow.value = value
        prefs.edit().putBoolean(KEY_LUMINA_FLOW, value).apply()
        if (!value) return
        setLiquidFlow(false)
        setGlowWave(false)
    }

    fun setLyricsSparkle(value: Boolean) {
        lyricsSparkle.value = value
        prefs.edit().putBoolean(KEY_LYRICS_SPARKLE, value).apply()
    }

    /** Saves the offset for the track now playing right away; 0 clears its entry. */
    fun setLyricsOffsetMs(value: Int) {
        val normalized = value.coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        if (lyricsOffsetMs.value == normalized) return
        lyricsOffsetMs.value = normalized
        if (lyricsOffsetGlobal.value) {
            lyricsOffsetGlobalMs = normalized
            prefs.edit().putInt(KEY_LYRICS_OFFSET_GLOBAL_MS, normalized).apply()
            return
        }
        val trackId = lyricsOffsetTrackId ?: return
        val next = LinkedHashMap(lyricsOffsetByTrack)
        next.remove(trackId)
        if (normalized != 0) next[trackId] = normalized
        while (next.size > MAX_LYRICS_OFFSET_TRACKS) next.remove(next.keys.first())
        lyricsOffsetByTrack = next
        val json = org.json.JSONObject()
        next.forEach { (id, ms) -> json.put(id, ms) }
        prefs.edit().putString(KEY_LYRICS_OFFSET_BY_TRACK, json.toString()).apply()
    }

    /** Points [lyricsOffsetMs] at [trackId]'s own saved offset, or 0 when it has none. */
    fun setLyricsOffsetTrack(trackId: String?) {
        lyricsOffsetTrackId = trackId?.takeIf { it.isNotBlank() }
        lyricsOffsetMs.value = if (lyricsOffsetGlobal.value) {
            lyricsOffsetGlobalMs
        } else {
            lyricsOffsetTrackId?.let { lyricsOffsetByTrack[it] } ?: 0
        }
    }

    /**
     * Menyalakan: offset yang sedang tampil jadi offset semua lagu (kecuali sudah ada nilai
     * global tersimpan). Mematikan: kembali ke offset milik lagu yang sedang diputar.
     */
    fun setLyricsOffsetGlobal(value: Boolean) {
        if (lyricsOffsetGlobal.value == value) return
        lyricsOffsetGlobal.value = value
        val editor = prefs.edit().putBoolean(KEY_LYRICS_OFFSET_GLOBAL, value)
        if (value) {
            if (lyricsOffsetGlobalMs == 0) {
                lyricsOffsetGlobalMs = lyricsOffsetMs.value
                editor.putInt(KEY_LYRICS_OFFSET_GLOBAL_MS, lyricsOffsetGlobalMs)
            }
            lyricsOffsetMs.value = lyricsOffsetGlobalMs
        } else {
            lyricsOffsetMs.value = lyricsOffsetTrackId?.let { lyricsOffsetByTrack[it] } ?: 0
        }
        editor.apply()
    }

    private fun readLyricsOffsetByTrack(): Map<String, Int> {
        val raw = prefs.getString(KEY_LYRICS_OFFSET_BY_TRACK, null) ?: return emptyMap()
        return runCatching {
            val json = org.json.JSONObject(raw)
            val out = LinkedHashMap<String, Int>()
            json.keys().forEach {
                out[it] = json.getInt(it).coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
            }
            out as Map<String, Int>
        }.getOrDefault(emptyMap())
    }

    /** Blank restores "follow the app language"; see [translationLanguage]. */
    fun setTranslationLanguage(value: String) {
        translationLanguage.value = value
        prefs.edit().putString(KEY_TRANSLATION_LANGUAGE, value).apply()
    }

    private fun readAiTranslate(): AiTranslateConfig {
        val saved = prefs.getString(KEY_AI_ORDER, "").orEmpty()
            .split(',')
            .mapNotNull { AiProvider.fromId(it.trim()) }
            .distinct()
        val order = saved + AiProvider.entries.filterNot { it in saved }
        return AiTranslateConfig(
            enabled = prefs.getBoolean(KEY_AI_ENABLED, false),
            providers = order.map { provider ->
                AiProviderConfig(
                    provider = provider,
                    enabled = prefs.getBoolean("$KEY_AI_PREFIX${provider.id}_enabled", true),
                    model = prefs.getString("$KEY_AI_PREFIX${provider.id}_model", "").orEmpty(),
                    keys = parseAiKeys(authStore.aiKeys(provider.id).orEmpty()),
                )
            },
        )
    }

    private fun editAiProvider(provider: AiProvider, change: (AiProviderConfig) -> AiProviderConfig) {
        val current = aiTranslate.value
        aiTranslate.value = current.copy(
            providers = current.providers.map { if (it.provider == provider) change(it) else it },
        )
    }

    fun setAiTranslateEnabled(value: Boolean) {
        aiTranslate.value = aiTranslate.value.copy(enabled = value)
        prefs.edit().putBoolean(KEY_AI_ENABLED, value).apply()
    }

    fun setAiProviderEnabled(provider: AiProvider, value: Boolean) {
        editAiProvider(provider) { it.copy(enabled = value) }
        prefs.edit().putBoolean("$KEY_AI_PREFIX${provider.id}_enabled", value).apply()
    }

    /** Blank goes back to the provider's default model. */
    fun setAiProviderModel(provider: AiProvider, value: String) {
        val model = value.trim()
        editAiProvider(provider) { it.copy(model = model) }
        prefs.edit().putString("$KEY_AI_PREFIX${provider.id}_model", model).apply()
    }

    /** [raw] may hold several keys separated by commas, spaces or new lines; blank removes them all. */
    fun setAiProviderKeys(provider: AiProvider, raw: String) {
        val keys = parseAiKeys(raw)
        authStore.setAiKeys(provider.id, keys.joinToString("\n").ifEmpty { null })
        editAiProvider(provider) { it.copy(keys = keys) }
    }

    fun setAiProviderOrder(order: List<AiProvider>) {
        val byProvider = aiTranslate.value.providers.associateBy { it.provider }
        aiTranslate.value = aiTranslate.value.copy(providers = order.mapNotNull { byProvider[it] })
        prefs.edit().putString(KEY_AI_ORDER, order.joinToString(",") { it.id }).apply()
    }

    fun setSyncedLyrics(value: Boolean) {
        syncedLyrics.value = value
        prefs.edit().putBoolean(KEY_SYNCED_LYRICS, value).apply()
    }

    fun setLyricStrip(value: Boolean) {
        lyricStrip.value = value
        prefs.edit().putBoolean(KEY_LYRIC_STRIP, value).apply()
    }

    fun setLyricsSources(value: Set<LyricsSource>) {
        lyricsSources.value = value
        prefs.edit()
            .putString(KEY_LYRICS_SOURCES, value.joinToString(",") { it.name })
            // Everything that was on the list this choice was made from, so a
            // later build can tell a source the user turned off from one they
            // have never been shown. See [readLyricsSources].
            .putString(KEY_LYRICS_SOURCES_SEEN, LyricsSource.offered.joinToString(",") { it.name })
            .apply()
    }

    /**
     * Stored as a joined list of names rather than a string set: a name that
     * no longer exists — a source dropped in a later build — has to fall out
     * quietly, and the default when nothing has been saved is "all of them",
     * which a missing key and an empty set would otherwise be unable to tell
     * apart.
     *
     * A source *added* by an upgrade is enabled rather than left out. Absence
     * from a saved list is a decision only about the sources that list was
     * chosen from; a new one was never on it, so its absence says nothing, and
     * treating it as "off" would ship a source nobody could discover without
     * first going and looking for it. [KEY_LYRICS_SOURCES_SEEN] is what makes
     * the two cases distinguishable — before it existed, [LEGACY_SOURCES]
     * stands in as the list of everything there was to have an opinion about.
     */
    private fun readLyricsSources(): Set<LyricsSource> {
        val stored = prefs.getString(KEY_LYRICS_SOURCES, null)
            ?: return LyricsSource.offered.toSet()
        val chosen = stored.split(",").toSources()
        val seen = prefs.getString(KEY_LYRICS_SOURCES_SEEN, null)
            ?.split(",")?.toSources()
            ?: LEGACY_SOURCES
        return (chosen + LyricsSource.entries.filter { it !in seen }).filterNot { it.hidden }.toSet()
    }

    private fun List<String>.toSources(): Set<LyricsSource> =
        mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }.toSet()

    /**
     * The sources that existed before [KEY_LYRICS_SOURCES_SEEN] was written.
     * Fixed forever: it describes what an old build could have saved, so it
     * does not grow when [LyricsSource] does.
     */
    private val LEGACY_SOURCES = setOf(
        LyricsSource.LYRICS_PLUS,
        LyricsSource.PAXSENIX,
        LyricsSource.BETTER_LYRICS,
        LyricsSource.SIMP_MUSIC,
        LyricsSource.KUGOU,
        LyricsSource.LRCLIB,
        LyricsSource.MUSIXMATCH,
        LyricsSource.GENIUS,
    )

    fun setLyricsSourceOrder(value: List<LyricsSource>) {
        lyricsSourceOrder.value = value
        prefs.edit().putString(KEY_LYRICS_SOURCE_ORDER, value.joinToString(",") { it.name }).apply()
    }

    /**
     * A named source dropped from the stored order — an upgrade removed or
     * hid it since it was saved — falls out on read; one added since slots in
     * after its declared neighbour (see [LyricsSource.ordered]), so a fresh
     * install and an upgraded one agree on where a new source lands until the
     * user says otherwise.
     */
    private fun readLyricsSourceOrder(): List<LyricsSource> {
        val stored = prefs.getString(KEY_LYRICS_SOURCE_ORDER, null)
            ?: return LyricsSource.offered
        val saved = stored.split(",")
            .mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }
        return LyricsSource.ordered(saved)
    }

    fun setPrioritizeSyllableSync(value: Boolean) {
        prioritizeSyllableSync.value = value
        prefs.edit().putBoolean(KEY_PRIORITIZE_SYLLABLE_SYNC, value).apply()
    }

    fun setPaxSenixApiKey(value: String) {
        val normalized = com.music.zenith.data.lyrics.normalizePaxSenixApiKey(value)
        paxSenixApiKey.value = normalized
        prefs.edit().putString(KEY_PAXSENIX_API_KEY, normalized).apply()
        com.music.zenith.data.lyrics.PaxSenix.setApiKey(normalized)
    }

    /**
     * Puts the source list, its order and [prioritizeSyllableSync] back the
     * way a fresh install finds them. [syncedLyrics] itself is left alone —
     * this is "start over on *which* lyrics", not "turn lyrics off".
     */
    fun resetLyricsSourceSettings() {
        setLyricsSources(LyricsSource.offered.toSet())
        setLyricsSourceOrder(LyricsSource.offered)
        setPrioritizeSyllableSync(false)
    }

    fun setAnimatedCanvas(value: Boolean) {
        animatedCanvas.value = value
        prefs.edit().putBoolean(KEY_ANIMATED_CANVAS, value).apply()
    }

    fun setCanvasOverCellular(value: Boolean) {
        canvasOverCellular.value = value
        prefs.edit().putBoolean(KEY_CANVAS_OVER_CELLULAR, value).apply()
    }

    fun setSpotifyCanvasAutoHide(value: Boolean) {
        spotifyCanvasAutoHide.value = value
        prefs.edit().putBoolean(KEY_SPOTIFY_CANVAS_AUTO_HIDE, value).apply()
    }

    fun setCanvasProviderOrder(value: List<CanvasProvider>) {
        val order = CanvasProvider.ordered(value)
        canvasProviderFullOrder.value = order
        publishCanvasProviderOrder()
        prefs.edit().putString(KEY_CANVAS_PROVIDER_ORDER, order.joinToString(",") { it.name }).apply()
    }

    fun setCanvasProviderEnabled(provider: CanvasProvider, enabled: Boolean) {
        if (provider == CanvasProvider.ZENITH) return
        val disabled = if (enabled) {
            canvasDisabledProviders.value - provider
        } else {
            canvasDisabledProviders.value + provider
        }
        canvasDisabledProviders.value = disabled
        publishCanvasProviderOrder()
        prefs.edit()
            .putString(KEY_CANVAS_DISABLED_PROVIDERS, disabled.joinToString(",") { it.name })
            .apply()
    }

    fun resetCanvasProviderOrder() {
        canvasDisabledProviders.value = emptySet()
        prefs.edit().remove(KEY_CANVAS_DISABLED_PROVIDERS).apply()
        setCanvasProviderOrder(CanvasProvider.defaultOrder)
    }

    /** Urutan yang benar-benar ditanyai: hanya penyedia yang aktif. */
    private fun publishCanvasProviderOrder() {
        val disabled = canvasDisabledProviders.value
        canvasProviderOrder.value = canvasProviderFullOrder.value.filter { it !in disabled }
    }

    private fun readCanvasDisabledProviders(): Set<CanvasProvider> =
        (prefs.getString(KEY_CANVAS_DISABLED_PROVIDERS, null) ?: "BOIDU,SPOTIFY")
            .split(",")
            .mapNotNull { name -> CanvasProvider.entries.firstOrNull { it.name == name } }
            .filter { it != CanvasProvider.ZENITH }
            .toSet()

    /**
     * Nothing stored yet: an upgrade from the old switch keeps what it chose
     * (Spotify first when it was on), a fresh install gets the default order.
     */
    private fun readCanvasProviderOrder(): List<CanvasProvider> {
        val stored = prefs.getString(KEY_CANVAS_PROVIDER_ORDER, null)
            ?: return if (prioritizeSpotifyCanvas.value) CanvasProvider.spotifyFirst else CanvasProvider.defaultOrder
        val saved = stored.split(",")
            .mapNotNull { name -> CanvasProvider.entries.firstOrNull { it.name == name } }
        return CanvasProvider.ordered(saved)
    }

    fun setSignatureApiEnabled(value: Boolean) {
        signatureApiEnabled.value = value
        prefs.edit().putBoolean(KEY_SIGNATURE_API_ENABLED, value).apply()
    }

    /** Normalizes (trim + strip trailing slash); blank forgets the provider. */
    fun setSignatureApiUrl(value: String) {
        val normalized = normalizeSignatureApiUrl(value)
        signatureApiUrl.value = normalized
        prefs.edit().putString(KEY_SIGNATURE_API_URL, normalized).apply()
    }

    fun setCanvasLiveBlurPanels(value: Boolean) {
        canvasLiveBlurPanels.value = value
        prefs.edit().putBoolean(KEY_CANVAS_LIVE_BLUR_PANELS, value).apply()
    }

    fun setCanvasPanelDefaultBackdrop(value: Boolean) {
        canvasPanelDefaultBackdrop.value = value
        prefs.edit().putBoolean(KEY_CANVAS_PANEL_DEFAULT_BACKDROP, value).apply()
    }

    fun setFullBleedArtwork(value: Boolean) {
        fullBleedArtwork.value = value
        prefs.edit().putBoolean(KEY_FULL_BLEED_ARTWORK, value).apply()
    }

    /** Menyalakan legacy mesh otomatis mematikan Apple Music blur (keduanya saling eksklusif). */
    fun setLegacyMeshGradient(value: Boolean) {
        legacyMeshGradient.value = value
        val editor = prefs.edit().putBoolean(KEY_LEGACY_MESH_GRADIENT, value)
        if (value) {
            appleMusicBlur.value = false
            editor.putBoolean(KEY_APPLE_MUSIC_BLUR, false)
        }
        editor.apply()
    }

    fun setSwiftAnimation(value: Boolean) {
        swiftAnimation.value = value
        com.music.zenith.ui.player.SwiftAnimationState.enabled = value
        prefs.edit().putBoolean(KEY_SWIFT_ANIMATION, value).apply()
    }

    /** Menyalakan Apple Music blur otomatis mematikan legacy mesh (keduanya saling eksklusif). */
    fun setAppleMusicBlur(value: Boolean) {
        appleMusicBlur.value = value
        val editor = prefs.edit().putBoolean(KEY_APPLE_MUSIC_BLUR, value)
        if (value) {
            legacyMeshGradient.value = false
            editor.putBoolean(KEY_LEGACY_MESH_GRADIENT, false)
        }
        editor.apply()
    }

    /** Popup star Rockly Flow yang tidak bisa ditutup sudah pernah dilewati (hanya sekali). */
    fun rocklyStarGateDone(): Boolean = prefs.getBoolean(KEY_ROCKLY_STAR_GATE_DONE, false)

    fun markRocklyStarGateDone() {
        prefs.edit().putBoolean(KEY_ROCKLY_STAR_GATE_DONE, true).apply()
    }

    fun setLastPlayerScreen(value: LastPlayerScreen) {
        if (lastPlayerScreen.value == value) return
        lastPlayerScreen.value = value
        prefs.edit().putString(KEY_LAST_PLAYER_SCREEN, value.name).apply()
    }

    /**
     * Clamped to [DEFAULT_CACHE_LIMIT_BYTES]..[MAX_CACHE_LIMIT_BYTES] — the floor is the default, not zero.
     * Anything past [MAX_CACHE_LIMIT_BYTES] is [UNLIMITED_CACHE_LIMIT_BYTES].
     */
    fun setAudioCacheLimitBytes(value: Long) {
        val clamped = clampCacheLimit(value)
        audioCacheLimitBytes.value = clamped
        prefs.edit().putLong(KEY_CACHE_LIMIT, clamped).apply()
    }

    private fun clampCacheLimit(value: Long): Long =
        if (value > MAX_CACHE_LIMIT_BYTES) UNLIMITED_CACHE_LIMIT_BYTES
        else value.coerceAtLeast(DEFAULT_CACHE_LIMIT_BYTES)

    /** Clamped to [MIN_CANVAS_CACHE_LIMIT_BYTES]..[MAX_CANVAS_CACHE_LIMIT_BYTES]. */
    fun setCanvasCacheLimitBytes(value: Long) {
        val clamped = value.coerceIn(MIN_CANVAS_CACHE_LIMIT_BYTES, MAX_CANVAS_CACHE_LIMIT_BYTES)
        canvasCacheLimitBytes.value = clamped
        prefs.edit().putLong(KEY_CANVAS_CACHE_LIMIT, clamped).apply()
    }

    fun setShowCacheFolder(value: Boolean) {
        showCacheFolder.value = value
        prefs.edit().putBoolean(KEY_SHOW_CACHE_FOLDER, value).apply()
    }

    fun setLastfmEnabled(value: Boolean) {
        lastfmEnabled.value = value
        prefs.edit().putBoolean(KEY_LASTFM_ENABLED, value).apply()
    }

    fun setLastfmUsername(value: String) {
        lastfmUsername.value = value
        prefs.edit().putString(KEY_LASTFM_USERNAME, value).apply()
    }

    fun setLastfmSessionKey(value: String) {
        lastfmSessionKey.value = value
        prefs.edit().putString(KEY_LASTFM_SESSION_KEY, value).apply()
    }

    fun setSpotifySpdcToken(value: String) {
        spotifySpdcToken.value = value
        prefs.edit().putString(KEY_SPOTIFY_SPDC_TOKEN, value).apply()
        SpotifyToken.invalidate()
    }

    fun setLastfmScrobbleEnabled(value: Boolean) {
        lastfmScrobbleEnabled.value = value
        if (!value) lastfmNowPlaying.value = false
        prefs.edit()
            .putBoolean(KEY_LASTFM_SCROBBLE_ENABLED, value)
            .putBoolean(KEY_LASTFM_NOW_PLAYING, if (value) lastfmNowPlaying.value else false)
            .apply()
    }

    fun setLastfmNowPlaying(value: Boolean) {
        if (!lastfmScrobbleEnabled.value && value) return
        lastfmNowPlaying.value = value
        prefs.edit().putBoolean(KEY_LASTFM_NOW_PLAYING, value).apply()
    }

    fun setOutputPcmMode(value: OutputPcmMode) {
        outputPcmMode.value = value
        prefs.edit().putString(KEY_OUTPUT_PCM_MODE, value.name).apply()
    }

    fun setPreferUsbDac(value: Boolean) {
        preferUsbDac.value = value
        prefs.edit().putBoolean(KEY_PREFER_USB_DAC, value).apply()
    }

    fun setBitPerfectMode(value: BitPerfectMode) {
        bitPerfectMode.value = value
        prefs.edit().putString(KEY_BIT_PERFECT_MODE, value.name).apply()
    }

    fun setUsbAllowFixedVolume(value: Boolean) {
        usbAllowFixedVolume.value = value
        prefs.edit().putBoolean(KEY_USB_ALLOW_FIXED_VOLUME, value).apply()
    }

    fun setConvertForLimitedDac(value: Boolean) {
        convertForLimitedDac.value = value
        prefs.edit().putBoolean(KEY_CONVERT_FOR_LIMITED_DAC, value).apply()
    }

    fun setLoudnessOffOnSpeaker(value: Boolean) {
        loudnessOffOnSpeaker.value = value
        prefs.edit().putBoolean(KEY_LOUDNESS_OFF_ON_SPEAKER, value).apply()
    }

    fun setLoudnessNormalization(value: Boolean) {
        loudnessNormalization.value = value
        prefs.edit().putBoolean(KEY_LOUDNESS_NORMALIZATION, value).apply()
    }

    fun setExportDownloads(value: Boolean) {
        exportDownloads.value = value
        prefs.edit().putBoolean(KEY_EXPORT_DOWNLOADS, value).apply()
    }

    fun setSyncDownloadedPlaylists(value: Boolean) {
        syncDownloadedPlaylists.value = value
        prefs.edit().putBoolean(KEY_SYNC_DOWNLOADED_PLAYLISTS, value).apply()
    }

    fun setDownloadLikedSongs(value: Boolean) {
        downloadLikedSongs.value = value
        prefs.edit().putBoolean(KEY_DOWNLOAD_LIKED_SONGS, value).apply()
    }

    fun setLastfmPrimaryArtistOnly(value: Boolean) {
        lastfmPrimaryArtistOnly.value = value
        prefs.edit().putBoolean(KEY_LASTFM_PRIMARY_ARTIST_ONLY, value).apply()
    }

    fun setScrobbleMinDuration(value: Int) {
        scrobbleMinDuration.value = value
        prefs.edit().putInt(KEY_SCROBBLE_MIN_DURATION, value).apply()
    }

    fun setScrobbleDelayPercent(value: Float) {
        scrobbleDelayPercent.value = value
        prefs.edit().putFloat(KEY_SCROBBLE_DELAY_PERCENT, value).apply()
    }

    fun setScrobbleDelaySeconds(value: Int) {
        scrobbleDelaySeconds.value = value
        prefs.edit().putInt(KEY_SCROBBLE_DELAY_SECONDS, value).apply()
    }

    fun setListenBrainzEnabled(value: Boolean) {
        listenBrainzEnabled.value = value
        prefs.edit().putBoolean(KEY_LISTENBRAINZ_ENABLED, value).apply()
    }

    fun setListenBrainzToken(value: String) {
        listenBrainzToken.value = value
        prefs.edit().putString(KEY_LISTENBRAINZ_TOKEN, value).apply()
    }

    fun setListenBrainzPrimaryArtistOnly(value: Boolean) {
        listenBrainzPrimaryArtistOnly.value = value
        prefs.edit().putBoolean(KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY, value).apply()
    }

    /** Writes through to the encrypted store; pass "" to disconnect. */
    fun setDiscordToken(value: String) {
        discordToken.value = value
        authStore.discordToken = value.ifEmpty { null }
    }

    /** Menyimpan override profil; foto lama yang diganti ikut dihapus dari penyimpanan. */
    fun setProfileOverride(owner: String, name: String, photoPath: String) {
        val oldPhoto = profileOverride.value.photoPath
        profileOverride.value = ProfileOverride(owner, name, photoPath)
        prefs.edit()
            .putString(KEY_PROFILE_OWNER, owner)
            .putString(KEY_PROFILE_NAME, name)
            .putString(KEY_PROFILE_PHOTO, photoPath)
            .apply()
        if (oldPhoto.isNotEmpty() && oldPhoto != photoPath) runCatching { java.io.File(oldPhoto).delete() }
    }

    fun clearProfileOverride() = setProfileOverride("", "", "")

    fun setDiscordAccount(username: String, name: String, avatar: String?) {
        discordUsername.value = username
        discordName.value = name
        discordAvatar.value = avatar.orEmpty()
        prefs.edit()
            .putString(KEY_DISCORD_USERNAME, username)
            .putString(KEY_DISCORD_NAME, name)
            .putString(KEY_DISCORD_AVATAR, avatar.orEmpty())
            .apply()
    }

    fun setDiscordRpcEnabled(value: Boolean) {
        discordRpcEnabled.value = value
        prefs.edit().putBoolean(KEY_DISCORD_RPC_ENABLED, value).apply()
    }

    fun setDiscordUseDetails(value: Boolean) {
        discordUseDetails.value = value
        prefs.edit().putBoolean(KEY_DISCORD_USE_DETAILS, value).apply()
    }

    fun setDiscordShowAudioQuality(value: Boolean) {
        discordShowAudioQuality.value = value
        prefs.edit().putBoolean(KEY_DISCORD_SHOW_AUDIO_QUALITY, value).apply()
    }

    fun setDiscordAdvancedMode(value: Boolean) {
        discordAdvancedMode.value = value
        prefs.edit().putBoolean(KEY_DISCORD_ADVANCED_MODE, value).apply()
    }

    fun setDiscordStatus(value: String) {
        discordStatus.value = value
        prefs.edit().putString(KEY_DISCORD_STATUS, value).apply()
    }

    fun setDiscordActivityType(value: String) {
        discordActivityType.value = value
        prefs.edit().putString(KEY_DISCORD_ACTIVITY_TYPE, value).apply()
    }

    fun setDiscordActivityName(value: String) {
        discordActivityName.value = value
        prefs.edit().putString(KEY_DISCORD_ACTIVITY_NAME, value).apply()
    }

    fun setDiscordButton1Text(value: String) {
        discordButton1Text.value = value
        prefs.edit().putString(KEY_DISCORD_BUTTON_1_TEXT, value).apply()
    }

    fun setDiscordButton1Visible(value: Boolean) {
        discordButton1Visible.value = value
        prefs.edit().putBoolean(KEY_DISCORD_BUTTON_1_VISIBLE, value).apply()
    }

    fun setDiscordButton2Text(value: String) {
        discordButton2Text.value = value
        prefs.edit().putString(KEY_DISCORD_BUTTON_2_TEXT, value).apply()
    }

    fun setDiscordButton2Visible(value: Boolean) {
        discordButton2Visible.value = value
        prefs.edit().putBoolean(KEY_DISCORD_BUTTON_2_VISIBLE, value).apply()
    }

    fun setDiscordInfoDismissed(value: Boolean) {
        discordInfoDismissed.value = value
        prefs.edit().putBoolean(KEY_DISCORD_INFO_DISMISSED, value).apply()
    }

    fun setReplayGenres(value: Boolean) {
        replayGenres.value = value
        prefs.edit().putBoolean(KEY_REPLAY_GENRES, value).apply()
    }

    fun setFilterNonMusicAudio(value: Boolean) {
        filterNonMusicAudio.value = value
        prefs.edit().putBoolean(KEY_FILTER_NON_MUSIC_AUDIO, value).apply()
    }

    fun setLocalMusicSort(value: LocalMusicSort) {
        localMusicSort.value = value
        prefs.edit().putString(KEY_LOCAL_MUSIC_SORT, value.name).apply()
    }

    fun setDownloadedMusicSort(value: LocalMusicSort) {
        downloadedMusicSort.value = value
        prefs.edit().putString(KEY_DOWNLOADED_MUSIC_SORT, value.name).apply()
    }

    fun setLibrarySort(value: LibrarySort) {
        librarySort.value = value
        prefs.edit().putString(KEY_LIBRARY_SORT, value.name).apply()
    }

    fun setDetailSongSort(browseId: String, value: SongSort) {
        detailSongSorts.value = detailSongSorts.value + (browseId to value)
        prefs.edit().putString(
            KEY_DETAIL_SONG_SORTS,
            detailSongSorts.value.entries.joinToString(",") { (id, sort) -> "$id=${sort.name}" },
        ).apply()
    }

    fun setLocalMusicViewType(value: LibraryViewType) {
        localMusicViewType.value = value
        prefs.edit().putString(KEY_LOCAL_MUSIC_VIEW_TYPE, value.name).apply()
    }

    fun setDownloadedMusicViewType(value: LibraryViewType) {
        downloadedMusicViewType.value = value
        prefs.edit().putString(KEY_DOWNLOADED_MUSIC_VIEW_TYPE, value.name).apply()
    }

    fun setLocalMusicFolderUri(value: String) {
        localMusicFolderUri.value = value
        prefs.edit().putString(KEY_LOCAL_MUSIC_FOLDER_URI, value).apply()
    }

    fun setDownloadFolderUri(value: String) {
        downloadFolderUri.value = value
        prefs.edit().putString(KEY_DOWNLOAD_FOLDER_URI, value).apply()
    }

    fun setWebDavUrl(value: String) {
        val normalized = value.trim().trimEnd('/')
        webdavUrl.value = normalized
        prefs.edit().putString(KEY_WEBDAV_URL, normalized).apply()
        publishWebDavAuth()
    }

    fun setWebDavUsername(value: String) {
        val normalized = value.trim()
        webdavUsername.value = normalized
        prefs.edit().putString(KEY_WEBDAV_USERNAME, normalized).apply()
        publishWebDavAuth()
    }

    /** Writes through to the encrypted store; pass "" to forget. */
    fun setWebDavPassword(value: String) {
        webdavPassword.value = value
        authStore.webdavPassword = value.ifEmpty { null }
        publishWebDavAuth()
    }

    fun clearWebDav() {
        setWebDavUrl("")
        setWebDavUsername("")
        setWebDavPassword("")
    }

    fun setSmbHost(value: String) {
        val normalized = value.trim()
        smbHost.value = normalized
        prefs.edit().putString(KEY_SMB_HOST, normalized).apply()
        publishSmbAuth()
    }

    fun setSmbShare(value: String) {
        val normalized = value.trim().trim('/')
        smbShare.value = normalized
        prefs.edit().putString(KEY_SMB_SHARE, normalized).apply()
        publishSmbAuth()
    }

    fun setSmbBasePath(value: String) {
        val normalized = value.trim().trim('/')
        smbBasePath.value = normalized
        prefs.edit().putString(KEY_SMB_BASE_PATH, normalized).apply()
        publishSmbAuth()
    }

    fun setSmbUsername(value: String) {
        val normalized = value.trim()
        smbUsername.value = normalized
        prefs.edit().putString(KEY_SMB_USERNAME, normalized).apply()
        publishSmbAuth()
    }

    /** Writes through to the encrypted store; pass "" to forget. */
    fun setSmbPassword(value: String) {
        smbPassword.value = value
        authStore.smbPassword = value.ifEmpty { null }
        publishSmbAuth()
    }

    fun clearSmb() {
        setSmbHost("")
        setSmbShare("")
        setSmbBasePath("")
        setSmbUsername("")
        setSmbPassword("")
    }

    private fun publishSmbAuth() {
        if (!this::prefs.isInitialized || !this::authStore.isInitialized) return
        com.music.zenith.data.smb.SmbAuth.update(
            smbHost.value,
            smbShare.value,
            smbBasePath.value,
            smbUsername.value,
            smbPassword.value,
        )
    }

    private fun publishWebDavAuth() {
        if (!this::prefs.isInitialized || !this::authStore.isInitialized) return
        com.music.zenith.data.webdav.WebDavAuth.update(
            webdavUrl.value,
            webdavUsername.value,
            webdavPassword.value,
        )
    }

    private fun readLocalMusicSort(key: String): LocalMusicSort =
        prefs.getString(key, null)
            ?.let { saved -> LocalMusicSort.entries.firstOrNull { it.name == saved } }
            ?: LocalMusicSort.TITLE_ASC

    private fun readLibraryViewType(key: String): LibraryViewType =
        prefs.getString(key, null)
            ?.let { saved -> LibraryViewType.entries.firstOrNull { it.name == saved } }
            ?: LibraryViewType.LIST

    /**
     * Pins or unpins [browseId], returning whether it is pinned afterwards.
     *
     * Pinning past [MAX_PINNED_PLAYLISTS] is refused rather than evicting the
     * oldest pin: a silent swap would mean a playlist someone pinned on purpose
     * disappears from the row without them ever having touched it, the moment
     * they pin a sixth. Unpinning always succeeds.
     */
    fun togglePinnedPlaylist(browseId: String, card: PinnedCard? = null): Boolean {
        val current = pinnedPlaylists.value
        val updated = when {
            browseId in current -> current - browseId
            current.size >= MAX_PINNED_PLAYLISTS -> return false
            else -> current + browseId
        }
        pinnedPlaylists.value = updated
        prefs.edit().putString(KEY_PINNED_PLAYLISTS, updated.joinToString(",")).apply()
        val pinned = browseId in updated
        val cards = pinnedCards.value
        val nextCards = when {
            !pinned -> cards - browseId
            card != null -> cards + (browseId to card)
            else -> cards
        }
        if (nextCards != cards) {
            pinnedCards.value = nextCards
            prefs.edit().putString(KEY_PINNED_CARDS, encodePinnedCards(nextCards)).apply()
        }
        return pinned
    }

    private fun readDetailSongSorts(): Map<String, SongSort> =
        prefs.getString(KEY_DETAIL_SONG_SORTS, null)
            ?.split(",")
            ?.mapNotNull { entry ->
                val id = entry.substringBefore('=', "")
                val sort = SongSort.entries.firstOrNull { it.name == entry.substringAfter('=', "") }
                if (id.isBlank() || sort == null) null else id to sort
            }
            ?.toMap()
            ?: emptyMap()

    private fun readPinnedPlaylists(): List<String> {
        val stored = prefs.getString(KEY_PINNED_PLAYLISTS, null) ?: return emptyList()
        return stored.split(",").filter { it.isNotBlank() }
    }

    private fun readPinnedCards(): Map<String, PinnedCard> {
        val raw = prefs.getString(KEY_PINNED_CARDS, null) ?: return emptyMap()
        return runCatching {
            val root = org.json.JSONObject(raw)
            val cards = LinkedHashMap<String, PinnedCard>()
            val ids = root.keys()
            while (ids.hasNext()) {
                val id = ids.next()
                val entry = root.getJSONObject(id)
                cards[id] = PinnedCard(
                    title = entry.optString("t"),
                    subtitle = entry.optString("s"),
                    thumbnailUrl = entry.optString("u").takeIf { it.isNotBlank() },
                )
            }
            cards as Map<String, PinnedCard>
        }.getOrDefault(emptyMap())
    }

    private fun encodePinnedCards(cards: Map<String, PinnedCard>): String {
        val root = org.json.JSONObject()
        cards.forEach { (id, card) ->
            root.put(
                id,
                org.json.JSONObject()
                    .put("t", card.title)
                    .put("s", card.subtitle)
                    .put("u", card.thumbnailUrl ?: ""),
            )
        }
        return root.toString()
    }

    /** Signs out, once, a Discord login saved under the old Android identity. */
    private fun dropDiscordLoginFromAndroidIdentity() {
        if (authStore.discordToken.isNullOrEmpty() || authStore.discordTokenHasWebIdentity) return
        authStore.discordToken = null
        prefs.edit()
            .remove(KEY_DISCORD_USERNAME)
            .remove(KEY_DISCORD_NAME)
            .remove(KEY_DISCORD_AVATAR)
            .apply()
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching { com.music.zenith.auth.clearDiscordWebSession() }
        }
    }

    /** Forgets the account: token and cached profile. */
    fun clearDiscordAccount() {
        setDiscordToken("")
        setDiscordAccount("", "", null)
    }

    // ── Backup ──────────────────────────────────────────────────────────────

    /**
     * Every stored preference, for an export.
     *
     * Read off the preference file wholesale rather than assembled from the
     * flows above, so a setting added in a later build is in the backup the day
     * it is added instead of the day somebody remembers to list it here. What is
     * *left out* is therefore the part worth stating explicitly, and it is
     * [SECRETS]: an export is a file the user is about to put in Drive or a
     * chat, and a scrobbler session key or an API secret in it is a credential
     * that has left the device in plain text. Signing back in after a restore is
     * a minute; a leaked session key is not recoverable at all.
     *
     * The Discord token is not here for the same reason and one more: it never
     * reaches this file. It lives in the encrypted store — see [AuthStore] — and
     * so does the YouTube cookie, which means neither can be exported by
     * accident.
     */
    fun exportPrefs(): Map<String, Any?> {
        if (!this::prefs.isInitialized) return emptyMap()
        return prefs.all.filterKeys { it !in SECRETS && it !in DEVICE_LOCAL }
    }

    /**
     * Replaces the preference file with [values] and re-reads it.
     *
     * A replace, not a merge: a partial restore leaves a device holding half of
     * one configuration and half of another, which is the one outcome nobody
     * asked for. Keys in [SECRETS] survive untouched — they were never in the
     * file being restored from, and clearing them would sign the user out of
     * services the backup has nothing to say about.
     */
    fun importPrefs(values: Map<String, Any?>) {
        if (!this::prefs.isInitialized) return
        val kept = prefs.all.filterKeys { it in SECRETS || it in DEVICE_LOCAL }
        prefs.edit().apply {
            clear()
            val incoming = values.filterKeys { it !in SECRETS && it !in DEVICE_LOCAL }
            (kept + incoming).forEach { (key, value) ->
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is String -> putString(key, value)
                    is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                    else -> Unit
                }
            }
        }.apply()
        reload()
    }

    /**
     * Preferences an export must not carry — credentials, not configuration.
     * See [exportPrefs].
     */
    private val SECRETS = setOf(
        KEY_LASTFM_SESSION_KEY,
        KEY_LASTFM_API_KEY,
        KEY_LASTFM_SECRET,
        KEY_LISTENBRAINZ_TOKEN,
        KEY_SPOTIFY_SPDC_TOKEN,
        KEY_PAXSENIX_API_KEY,
    )

    /**
     * Preferences that describe *this device* rather than this configuration,
     * and so are neither exported nor overwritten by an import.
     *
     * [Downloads][com.music.zenith.download.Downloads] keeps its record of
     * what is saved in this same preference file, and that record is a list of
     * files on this phone's storage. Carrying it into a backup would restore a
     * folder full of tracks that are not here; clearing it on import would leave
     * the files on disk with nothing pointing at them, which is worse — the
     * Downloads page would read as empty while the space stayed used.
     */
    private val DEVICE_LOCAL = setOf(
        "downloaded_tracks",
        "downloaded_tracks_metadata",
        "downloaded_collections",
        KEY_LOCAL_MUSIC_FOLDER_URI,
        KEY_DOWNLOAD_FOLDER_URI,
        KEY_LAST_VERSION_CODE,
        KEY_IMAGE_CACHE_FORMAT,
        KEY_ONBOARDING_COMPLETE,
    )

    const val DEFAULT_CACHE_LIMIT_BYTES = 512L * 1024 * 1024
    const val MAX_CACHE_LIMIT_BYTES = 10L * 1024 * 1024 * 1024

    const val DEFAULT_CANVAS_CACHE_LIMIT_BYTES = 256L * 1024 * 1024

    /** Bump only when the bytes Coil keeps on disk would be wrong for a new build; see [consumeImageCacheFormat]. */
    const val IMAGE_CACHE_FORMAT = 1
    const val MIN_CANVAS_CACHE_LIMIT_BYTES = 128L * 1024 * 1024
    const val MAX_CANVAS_CACHE_LIMIT_BYTES = 5L * 1024 * 1024 * 1024

    /** The cache limit with no ceiling: only free storage bounds it. */
    const val UNLIMITED_CACHE_LIMIT_BYTES = Long.MAX_VALUE

    const val MIN_LYRICS_OFFSET_MS = -5_000
    const val MAX_LYRICS_OFFSET_MS = 5_000

    const val DEFAULT_UPGRADE_LENGTH_SLACK_SECONDS = 5
    const val MIN_UPGRADE_LENGTH_SLACK_SECONDS = 0
    const val MAX_UPGRADE_LENGTH_SLACK_SECONDS = 10

    private const val DEFAULT_PERFORMANCE_REFRESH_RATE = 120

    private fun normalizePerformanceRefreshRate(value: Int): Int =
        value.takeIf { it in 50..240 } ?: DEFAULT_PERFORMANCE_REFRESH_RATE

    fun normalizeSignatureApiUrl(raw: String): String =
        raw.trim().trimEnd('/').take(500)

    private const val KEY_QUALITY_LEGACY = "audio_quality"
    private const val KEY_QUALITY_WIFI = "audio_quality_wifi"
    private const val KEY_QUALITY_CELLULAR = "audio_quality_cellular"
    private const val KEY_UPGRADE_LENGTH_SLACK_SECONDS = "upgrade_length_slack_seconds"
    private const val KEY_QUALITY_DOWNLOAD = "audio_quality_download"
    private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
    private const val KEY_EXPORT_DOWNLOADS = "export_downloads"
    private const val KEY_SYNC_DOWNLOADED_PLAYLISTS = "sync_downloaded_playlists"
    private const val KEY_DOWNLOAD_LIKED_SONGS = "download_liked_songs"
    private const val KEY_CROSSFADE = "crossfade_seconds"
    private const val KEY_CROSSFADE_ON_SKIP = "crossfade_on_skip"
    private const val KEY_SMART_FADE = "smart_fade_enabled"
    private const val KEY_AUTOMIX_PERFORMANCE_MODE = "automix_performance_mode"
    private const val KEY_AUTOMIX_TRANSITION_LENGTH = "automix_transition_length"
    private const val KEY_AUTOMIX_TRANSITION_STYLE = "automix_transition_style"
    private const val KEY_SKIP_SILENCE = "skip_silence"
    private const val KEY_OUTPUT_PCM_MODE = "output_pcm_mode"
    private const val KEY_PREFER_USB_DAC = "prefer_usb_dac"
    private const val KEY_BIT_PERFECT_MODE = "bit_perfect_mode"
    private const val KEY_USB_ALLOW_FIXED_VOLUME = "usb_allow_fixed_volume"
    private const val KEY_CONVERT_FOR_LIMITED_DAC = "convert_for_limited_dac"
    private const val KEY_LOUDNESS_NORMALIZATION = "loudness_normalization"
    private const val KEY_LOUDNESS_OFF_ON_SPEAKER = "loudness_off_on_speaker"
    private const val KEY_DOLBY_ATMOS = "dolby_atmos"
    private const val KEY_DIRECT_SOURCE_STREAM = "direct_source_stream"
    private const val KEY_YOUTUBE_PREMIUM_AUDIO = "youtube_premium_audio"
    private const val KEY_SPATIAL_AUDIO = "spatial_audio"
    private const val KEY_SPATIAL_AUDIO_BY_TRACK = "spatial_audio_by_track"
    private const val MAX_SPATIAL_TRACKS = 5000
    private const val KEY_MIX_POINTS_BY_TRACK = "mix_points_by_track"
    private const val MAX_MIX_POINT_TRACKS = 2000
    private const val KEY_MIX_PAIR_CONFIGS = "mix_pair_configs"
    private const val KEY_MIX_PLAYLIST_IDS = "mix_playlist_ids"
    private const val KEY_MIX_SAVED_COPIES = "mix_saved_copies"
    private const val MAX_MIX_PAIR_CONFIGS = 2000
    private const val KEY_EQ_ENABLED = "equalizer_enabled"
    private const val KEY_EQ_MODE = "equalizer_mode"
    private const val KEY_EQ_TONE_X = "equalizer_tone_x"
    private const val KEY_EQ_TONE_Y = "equalizer_tone_y"
    private const val KEY_EQ_FOCUSED = "equalizer_focused"
    private const val KEY_EQ_BALANCE = "equalizer_balance"
    private const val KEY_EQ_BANDS = "equalizer_bands"
    private const val KEY_SPEED = "playback_speed"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_KEEP_VIDEO = "keep_video_mode"
    private const val KEY_ARTIST_PAGE_DARK = "artist_page_always_dark"
    private const val KEY_APP_FONT = "app_font"
    private const val KEY_ACCENT_COLOR = "accent_color"
    private const val KEY_AUTOPLAY = "autoplay"
    private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
    private const val KEY_REPEAT_MODE = "repeat_mode"
    private const val KEY_NERD_STATS = "show_nerd_stats"
    private const val KEY_LISTEN_TOGETHER_BUTTON = "show_listen_together_button"
    private const val KEY_LISTEN_TOGETHER_TAB = "show_listen_together_tab"
    private const val KEY_RADIO_TAB = "show_radio_tab"
    private const val KEY_SEARCH_TAB_SEPARATE = "search_tab_separate"
    private const val KEY_CACHE_LIMIT = "audio_cache_limit_bytes"
    private const val KEY_CANVAS_CACHE_LIMIT = "canvas_cache_limit_bytes"
    private const val KEY_REDUCE_ANIMATION = "reduce_animation"
    private const val KEY_COVER_SLIDE_ANIMATION = "cover_slide_animation"
    private const val KEY_COVER_FLUID_ANIMATION = "cover_fluid_animation"
    private const val KEY_COVER_MIX_ONLY_EFFECTS = "cover_mix_only_effects"
    private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
    private const val KEY_HIGH_PERFORMANCE_MODE = "high_performance_mode"
    private const val KEY_PERFORMANCE_REFRESH_RATE = "performance_refresh_rate"
    private const val KEY_STOP_ON_TASK_REMOVED = "stop_on_task_removed"
    private const val KEY_SMOOTH_PAUSE = "smooth_pause"
    private const val KEY_PAUSE_ON_ZERO_VOLUME = "pause_on_zero_volume"
    private const val KEY_HIDE_VOLUME_BAR = "hide_volume_bar"
    private const val KEY_HIDE_STATUS_BAR_IN_PLAYER = "hide_status_bar_in_player"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_AUTO_PLAY_ON_BLUETOOTH_CONNECTION = "auto_play_on_bluetooth_connection"
    private const val KEY_HIDE_SONG_STATUS = "hide_song_status"
    private const val KEY_SHOW_QUEUE_HISTORY = "show_queue_history"
    private const val KEY_SWIPE_TO_PLAY_NEXT = "swipe_to_play_next"
    private const val KEY_DONT_REPEAT_SUGGESTIONS = "dont_repeat_suggestions"
    private const val KEY_SMART_VERSION_ALIGNMENT = "smart_version_alignment"
    private const val KEY_AUTO_MUSIC_ONLY = "auto_music_only"
    private const val KEY_HIDE_HOME_RECENTS = "hide_home_recents"
    private const val KEY_HIDE_HOME_BRANDING = "hide_home_branding"
    private const val KEY_LYRICS_CARD_LOGO = "lyrics_card_logo"
    private const val KEY_LYRICS_CARD_QUALITY = "lyrics_card_quality"
    private const val KEY_HIDE_HOME_VIDEOS = "hide_home_videos"
    private const val KEY_HIDE_HOME_TOP_PICKS = "hide_home_top_picks"
    private const val KEY_HIDE_HOME_MOODS = "hide_home_moods"
    private const val KEY_SQUARE_VIDEO_COVERS = "square_video_covers"
    private const val KEY_STILL_VIDEO_COVERS = "still_video_covers"
    private const val KEY_HOME_LAYOUT = "home_layout"
    private const val KEY_LIBRARY_ARTISTS_ROW = "library_artists_row"
    private const val KEY_LIBRARY_LAYOUT = "library_layout"
    private const val KEY_REDUCE_BLUR = "reduce_dynamic_blur"
    private const val KEY_LIQUID_GLASS = "liquid_glass"
    private const val KEY_GLASS_OUTSIDE_NAV_BAR = "glass_outside_nav_bar"
    private const val KEY_FROSTED_GLASS = "frosted_glass"
    private const val KEY_GLASS_CLARITY = "glass_clarity"
    private const val KEY_GLASS_CLARITY_LEVEL = "glass_clarity_level"
    private const val KEY_POPUP_GLASS_CLARITY = "popup_glass_clarity"
    private const val KEY_POPUP_GLASS_BLUR = "popup_glass_blur"
    private const val KEY_POPUP_GLASS_TINT = "popup_glass_tint"
    private const val KEY_DARK_SUFFIX = "_dark"
    const val POPUP_CLARITY_DEFAULT = 1f
    const val POPUP_TINT_DEFAULT_LIGHT = 0.73f
    const val POPUP_TINT_DEFAULT_DARK = 0.40f
    private const val KEY_GLASS_BLUR = "glass_custom_blur"
    private const val KEY_GLASS_SATURATION = "glass_custom_saturation"
    private const val KEY_GLASS_TINT = "glass_custom_tint"
    private const val KEY_GLASS_REFRACTION = "glass_custom_refraction"
    private const val KEY_GLASS_REFRACTION_WIDTH = "glass_custom_refraction_width"
    private const val KEY_GLASS_DEPTH = "glass_custom_depth"
    private const val KEY_GLASS_RAINBOW = "glass_custom_rainbow"
    private const val KEY_GLASS_RIM = "glass_custom_rim"
    private const val KEY_GLASS_SHADOW = "glass_custom_shadow"
    private const val KEY_GLASS_QUALITY = "glass_custom_quality"
    private const val KEY_GIND_REST_LENS = "glass_ind_rest_lens"
    private const val KEY_GIND_REST_REFRACTION = "glass_ind_rest_refraction"
    private const val KEY_GIND_REST_WIDTH = "glass_ind_rest_width"
    private const val KEY_GIND_LIFT_REFRACTION = "glass_ind_lift_refraction"
    private const val KEY_GIND_LIFT_WIDTH = "glass_ind_lift_width"
    private const val KEY_GIND_RAINBOW = "glass_ind_rainbow"
    private const val KEY_GIND_DEPTH = "glass_ind_depth"
    private const val KEY_GIND_BLUR = "glass_ind_blur"
    private const val KEY_GIND_SATURATION = "glass_ind_saturation"
    private const val KEY_GIND_BRIGHTNESS = "glass_ind_brightness"
    private const val KEY_GIND_FILL = "glass_ind_fill"
    private const val KEY_GIND_RIM = "glass_ind_rim"
    private const val KEY_GIND_INNER_SHADOW = "glass_ind_inner_shadow"
    private const val KEY_GIND_INNER_RADIUS = "glass_ind_inner_radius"
    private const val KEY_GIND_SHADOW = "glass_ind_shadow"
    private const val KEY_GIND_LIFT = "glass_ind_lift"
    private const val KEY_GIND_ICON_LIFT = "glass_ind_icon_lift"
    private const val KEY_GIND_SQUASH = "glass_ind_squash"
    private const val KEY_GBAR_TAB_ICON = "glass_bar_tab_icon"
    private const val KEY_GBAR_TAB_PADDING = "glass_bar_tab_padding"
    private const val KEY_GBAR_LABEL_GAP = "glass_bar_label_gap"
    private const val KEY_GBAR_PILL_INSET = "glass_bar_pill_inset"
    private const val KEY_GBAR_PLAYER_HEIGHT = "glass_bar_player_height"
    private const val KEY_GBAR_PLAYER_ART = "glass_bar_player_art"
    private const val KEY_GBAR_PLAYER_TITLE = "glass_bar_player_title"
    private const val KEY_GBAR_PLAYER_ARTIST = "glass_bar_player_artist"
    private const val KEY_GBAR_COMPONENT_GAP = "glass_bar_component_gap"
    private const val KEY_GBAR_SIDE_MARGIN = "glass_bar_side_margin"
    private const val KEY_GBAR_BOTTOM_LIFT = "glass_bar_bottom_lift"
    private const val KEY_GBAR_INLINE_GUTTER = "glass_bar_inline_gutter"
    private const val KEY_GBAR_INLINE_GAP = "glass_bar_inline_gap"
    private const val KEY_GBAR_INLINE_LIFT = "glass_bar_inline_lift"
    private const val KEY_GBAR_EDGE_DEPTH = "glass_bar_edge_depth"
    private const val KEY_GLASS_USER_PRESETS = "glass_user_presets"
    private const val KEY_GLASS_IOS27_MIGRATED = "glass_ios27_migrated"
    private const val KEY_PROGRESSIVE_BLUR = "progressive_blur"
    private const val KEY_LYRICS_BLUR = "lyrics_blur"
    private const val KEY_LIQUID_FLOW = "liquid_flow_motion"
    private const val KEY_GLOW_WAVE = "lyrics_glow_wave"
    private const val KEY_LUMINA_FLOW = "lyrics_lumina_flow"
    private const val KEY_LYRICS_SPARKLE = "lyrics_sparkle"
    private const val KEY_PLAYBACK_RATE = "playback_rate"
    private const val KEY_PLAYBACK_TEMPO = "playback_tempo"
    private const val KEY_LYRICS_OFFSET_BY_TRACK = "lyrics_offset_by_track"
    private const val KEY_LYRICS_OFFSET_GLOBAL = "lyrics_offset_global"
    private const val KEY_LYRICS_OFFSET_GLOBAL_MS = "lyrics_offset_global_ms"
    private const val MAX_LYRICS_OFFSET_TRACKS = 5000
    private const val KEY_TRANSLATION_LANGUAGE = "translation_language"
    private const val KEY_AI_ENABLED = "ai_translate_enabled"
    private const val KEY_AI_ORDER = "ai_translate_order"
    private const val KEY_AI_PREFIX = "ai_translate_"
    private const val KEY_ANIMATED_CANVAS = "animated_canvas"
    private const val KEY_CANVAS_OVER_CELLULAR = "canvas_over_cellular"
    private const val KEY_SPOTIFY_CANVAS_AUTO_HIDE = "spotify_canvas_auto_hide"
    private const val KEY_PRIORITIZE_SPOTIFY_CANVAS = "prioritize_spotify_canvas"
    private const val KEY_CANVAS_PROVIDER_ORDER = "canvas_provider_order"
    private const val KEY_CANVAS_DISABLED_PROVIDERS = "canvas_disabled_providers"
    private const val KEY_SIGNATURE_API_ENABLED = "signature_api_enabled"
    private const val KEY_SIGNATURE_API_URL = "signature_api_url"
    private const val KEY_FULL_BLEED_ARTWORK = "full_bleed_artwork"
    private const val KEY_CANVAS_LIVE_BLUR_PANELS = "canvas_live_blur_panels"
    private const val KEY_CANVAS_PANEL_DEFAULT_BACKDROP = "canvas_panel_default_backdrop"
    private const val KEY_LEGACY_MESH_GRADIENT = "legacy_mesh_gradient"
    private const val KEY_APPLE_MUSIC_BLUR = "apple_music_blur"
    private const val KEY_SWIFT_ANIMATION = "swift_animation"
    private const val KEY_ROCKLY_STAR_GATE_DONE = "rockly_flow_star_gate_done"
    private const val KEY_LAST_PLAYER_SCREEN = "last_player_screen"
    private const val KEY_SYNCED_LYRICS = "synced_lyrics"
    private const val KEY_LYRIC_STRIP = "lyric_strip"
    private const val KEY_LYRICS_SOURCES = "lyrics_sources"
    private const val KEY_LYRICS_SOURCES_SEEN = "lyrics_sources_seen"
    private const val KEY_LYRICS_SOURCE_ORDER = "lyrics_source_order"
    private const val KEY_PRIORITIZE_SYLLABLE_SYNC = "prioritize_syllable_sync"
    private const val KEY_PAXSENIX_API_KEY = "paxsenix_api_key"
    private const val KEY_REPLAY_GENRES = "replay_genres"
    private const val KEY_FILTER_NON_MUSIC_AUDIO = "filter_non_music_audio"
    private const val KEY_SHOW_CACHE_FOLDER = "show_cache_folder"
    private const val KEY_LOCAL_MUSIC_SORT = "local_music_sort"
    private const val KEY_DOWNLOADED_MUSIC_SORT = "downloaded_music_sort"
    private const val KEY_LIBRARY_SORT = "library_sort"
    private const val KEY_DETAIL_SONG_SORTS = "detail_song_sorts"
    private const val KEY_LOCAL_MUSIC_VIEW_TYPE = "local_music_view_type"
    private const val KEY_DOWNLOADED_MUSIC_VIEW_TYPE = "downloaded_music_view_type"
    private const val KEY_LOCAL_MUSIC_FOLDER_URI = "local_music_folder_uri"
    private const val KEY_DOWNLOAD_FOLDER_URI = "download_folder_uri"
    private const val KEY_WEBDAV_URL = "webdav_url"
    private const val KEY_WEBDAV_USERNAME = "webdav_username"
    private const val KEY_SMB_HOST = "smb_host"
    private const val KEY_SMB_SHARE = "smb_share"
    private const val KEY_SMB_BASE_PATH = "smb_base_path"
    private const val KEY_SMB_USERNAME = "smb_username"
    private const val KEY_PINNED_PLAYLISTS = "pinned_playlists"
    private const val KEY_PINNED_CARDS = "pinned_cards"

    private const val KEY_LASTFM_ENABLED = "lastfm_enabled"
    private const val KEY_LASTFM_USERNAME = "lastfm_username"
    private const val KEY_LASTFM_SESSION_KEY = "lastfm_session_key"
    private const val KEY_LASTFM_API_KEY = "lastfm_api_key"
    private const val KEY_LASTFM_SECRET = "lastfm_secret"
    private const val KEY_LASTFM_ENDPOINT = "lastfm_endpoint"
    private const val KEY_LASTFM_SCROBBLE_ENABLED = "lastfm_scrobble_enabled"
    private const val KEY_LASTFM_NOW_PLAYING = "lastfm_now_playing"
    private const val KEY_LASTFM_PRIMARY_ARTIST_ONLY = "lastfm_primary_artist_only"
    private const val KEY_SCROBBLE_MIN_DURATION = "scrobble_min_duration"
    private const val KEY_SCROBBLE_DELAY_PERCENT = "scrobble_delay_percent"
    private const val KEY_SCROBBLE_DELAY_SECONDS = "scrobble_delay_seconds"
    private const val KEY_LISTENBRAINZ_ENABLED = "listenbrainz_enabled"
    private const val KEY_LISTENBRAINZ_TOKEN = "listenbrainz_token"
    private const val KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY = "listenbrainz_primary_artist_only"
    private const val KEY_SPOTIFY_SPDC_TOKEN = "spotify_spdc_token"

    private const val KEY_DISCORD_USERNAME = "discord_username"
    private const val KEY_PROFILE_OWNER = "profile_override_owner"
    private const val KEY_PROFILE_NAME = "profile_override_name"
    private const val KEY_PROFILE_PHOTO = "profile_override_photo"
    private const val KEY_DISCORD_NAME = "discord_name"
    private const val KEY_DISCORD_AVATAR = "discord_avatar"
    private const val KEY_DISCORD_RPC_ENABLED = "discord_rpc_enabled"
    private const val KEY_DISCORD_USE_DETAILS = "discord_use_details"
    private const val KEY_DISCORD_SHOW_AUDIO_QUALITY = "discord_show_audio_quality"
    private const val KEY_DISCORD_ADVANCED_MODE = "discord_advanced_mode"
    private const val KEY_DISCORD_STATUS = "discord_status"
    private const val KEY_DISCORD_ACTIVITY_TYPE = "discord_activity_type"
    private const val KEY_DISCORD_ACTIVITY_NAME = "discord_activity_name"
    private const val KEY_DISCORD_BUTTON_1_TEXT = "discord_button_1_text"
    private const val KEY_DISCORD_BUTTON_1_VISIBLE = "discord_button_1_visible"
    private const val KEY_DISCORD_BUTTON_2_TEXT = "discord_button_2_text"
    private const val KEY_DISCORD_BUTTON_2_VISIBLE = "discord_button_2_visible"
    private const val KEY_DISCORD_INFO_DISMISSED = "discord_info_dismissed"
    private const val KEY_LAST_VERSION_CODE = "last_version_code"
    private const val KEY_IMAGE_CACHE_FORMAT = "image_cache_format"
}



