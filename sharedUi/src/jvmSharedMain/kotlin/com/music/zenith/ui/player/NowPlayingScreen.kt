package com.music.zenith.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.Constraints
import com.music.zenith.ui.graphics.FADE_CURVE_STOPS
import com.music.zenith.ui.graphics.smootherStep
import com.music.zenith.playback.PlaybackPosition
import com.music.zenith.sharedui.resources.*

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import com.music.zenith.ui.components.TrackTextSwitch
import com.music.zenith.ui.components.VideoThumbnails
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import com.music.zenith.ui.theme.rememberPlayerRim
import com.music.zenith.ui.theme.rememberPlayerTint
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Close
import com.music.zenith.ui.icons.LocalShareIcon
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.stringArrayResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.animation.core.snap
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.zenith.ui.components.ExplicitBadge
import com.music.zenith.ui.components.menuAnchor
import com.music.zenith.ui.theme.HideStatusBar
import com.music.zenith.ui.theme.rememberScreenOrientation
import com.music.zenith.ui.theme.StatusBarIcons
import com.music.zenith.ui.theme.stableStatusBarInsets
import com.music.zenith.ui.theme.rememberArtworkTopBandLuminance
import com.music.zenith.ui.theme.topBandScrimAlpha
import com.music.zenith.ui.LyricsProviderState
import com.music.zenith.ui.ManualLyricsSearchState
import com.music.zenith.ui.haptics.Haptic
import com.music.zenith.ui.haptics.rememberHaptics
import com.music.zenith.ui.icons.ZenithIcons
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.zenith.data.canvas.CanvasSource
import com.music.zenith.data.lyrics.LyricLine
import com.music.zenith.data.lyrics.LyricsSource
import com.music.zenith.data.settings.LastPlayerScreen
import com.music.zenith.data.model.LikeStatus
import com.music.zenith.data.model.PlaybackSourceType
import com.music.zenith.data.model.PLAYER_ART_PX
import com.music.zenith.data.model.Song
import com.music.zenith.data.TrackLog
import com.music.zenith.playback.BACK_RESTARTS_AFTER_MS
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import com.music.zenith.ui.components.optimizedHazeEffect
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import kotlin.math.pow
import kotlin.math.roundToInt


/** Collapsed-header geometry, shared by the layout and its animation. */
/**
 * Comfortably over the sleeve's drawn size on a phone, without wasting bytes.
 *
 * A rung on the app-wide ladder rather than a number of the player's own, so a
 * large home-screen widget asks for the same copy — see [PLAYER_ART_PX].
 */
internal const val ART_PX = PLAYER_ART_PX

/**
 * How many further goes a cover that failed to load gets.
 *
 * Small on purpose. This is here for the connection that drops for a moment or
 * the request that loses a race with the app coming back to the foreground, not
 * for a track whose artwork has genuinely gone: past a few tries the answer is
 * not going to change, and the placeholder tile is the honest thing to draw.
 */
internal const val ART_RETRIES = 3

/** How long to leave it before trying a failed cover again. */
internal const val ART_RETRY_DELAY_MS = 1_500L

/**
 * How long a canvas lookup waits for the track's album name before giving up
 * on it. Long enough to cover the album lookup on a normal connection, short
 * enough not to be noticed on a track that has no album to find.
 */
internal const val ALBUM_SETTLE_MS = 700L

/** Long enough for the post-upgrade rollback cue to be noticed without lingering. */
private const val REVERT_CUE_MS = 2_600L

/**
 * How close the player's reported position has to get to a released scrub
 * handle before the handle stops being drawn where it was dropped. Wide enough
 * to swallow a coarse progress tick, tight enough that the handle doesn't hand
 * over while it is still visibly wrong.
 */
internal const val SEEK_SETTLE_TOLERANCE_MS = 1_500L

/**
 * How long that handle is held at the drop point regardless. A backstop, not a
 * schedule: a seek normally settles in a tick or two, and this only decides how
 * long a seek that never settles can freeze the bar for. Generous enough that a
 * slow buffer still hands over smoothly rather than snapping back.
 */
internal const val SEEK_SETTLE_TIMEOUT_MS = 4_000L

private val THUMB_SIZE = 54.dp
private val HEADER_HEIGHT = 60.dp
private val ART_TITLE_GAP = 20.dp

/**
 * How far the title and artist move down on a full-bleed cover when the lyric
 * line is switched off, so they sit closer to the progress bar. The cover's
 * banner and its blur are lengthened by the same amount, which keeps the title
 * inside the blur instead of over the picture.
 */
private val HERO_TITLE_DROP = 32.dp
/** Card (non full-bleed) mode: how far the cover sits lower. */
private val CARD_ART_DROP = 27.dp
/** Card (non full-bleed) mode: how far the title, artist, like and more row sits lower. */
private val CARD_TITLE_DROP = 49.dp
/**
 * How long the sleeve takes to travel the whole way between the full player and
 * the queue's header.
 *
 * Spent in proportion rather than in full: a drag released four fifths of the
 * way up has a fifth of the journey left and gets a fifth of the time for it.
 * Only the toggle, which travels end to end, ever spends all of it.
 */
private const val QUEUE_TRAVEL_MS = 420
/**
 * How far up the sleeve has to have been dragged for a release to carry on
 * opening the queue rather than falling back, as a share of the sleeve's travel.
 *
 * Well under half, because the gesture is only ever *started* deliberately —
 * there is nothing else an upward drag on the artwork could have meant — so the
 * doubt a halfway line exists to settle isn't there.
 */
private const val QUEUE_CARRY_FRACTION = 0.3f
/**
 * How fast a release has to be moving, in pixels a second, to decide the queue
 * on its own and overrule [QUEUE_CARRY_FRACTION].
 *
 * A flick is a whole gesture in its own right: it says "open" without ever
 * asking the finger to travel, and the distance it covered is beside the point.
 */
private const val QUEUE_FLICK_VELOCITY = 450f
/**
 * The handle strip above the artwork, which always hands drags to the sheet.
 *
 * It isn't the only place that does — the artwork and the credits under it pass
 * theirs on as well, which is what makes the whole top of the player closable
 * rather than just its topmost 32dp. See the dismiss band in `NowPlayingScreen`.
 */
private val DISMISS_STRIP_HEIGHT = 32.dp
/** The breathing room above the sleeve, needed twice: once to apply, once to measure past. */
private val ART_BOX_TOP_PAD = 8.dp
/**
 * Most of the system navigation bar the player gives up as layout height. A gesture
 * bar fits inside it; a three-button bar is taller, and subtracting all of it shrank
 * the artwork, which is bound by the height left over. The remainder is drawn under
 * the (transparent) bar instead.
 */
private val NAV_BAR_LAYOUT_CAP = 24.dp
/** Window height the control deck's position was tuned on; shorter or equal screens are untouched. */
private val TALL_SCREEN_BASE_HEIGHT = 780.dp
/** Share of the extra height above the reference that goes under the controls. */
private const val TALL_SCREEN_LIFT_FRACTION = 0.15f
/** Upper limit of that lift, so tablets don't push the controls up too far. */
private val TALL_SCREEN_MAX_LIFT = 32.dp
/**
 * Share of the motion-artwork banner's height given over to its dissolve.
 *
 * Generous on purpose: the banner has no card edge to stop at, so anything
 * short enough to still be reading as artwork where it ends reads as a picture
 * that was cut off rather than one that ran out.
 */
private const val HERO_FADE_FRACTION = 0.32f
/**
 * Pudar bawah cover statis layar penuh (lagu tanpa klip Apple/Spotify). Lebih pendek
 * dari [HERO_FADE_FRACTION] agar gambar bertahan lebih rendah;
 * klip tetap memakai [HERO_FADE_FRACTION].
 */
private const val HERO_COVER_FADE_FRACTION = 0.18f
/** Kept transparent so the cover remains edge-to-edge, while aiding icon contrast. */
/** A modest floor while a subview replaces the hero with its blurred artwork backdrop. */
private const val SUBVIEW_STATUS_SCRIM_MIN_ALPHA = 0.40f

/**
 * How often the legacy mesh re-reads the colours of a playing Canvas clip.
 *
 * Every three seconds, with the mesh's own fade easing each read into the last
 * so the backdrop arrives at its new colour rather than cutting to it. The read is
 * the expensive half — a texture readback off the GPU — and this is the number
 * that decides how many of them there are; the fade is the cheap half and is
 * over well inside the gap, which leaves the backdrop still for most of it.
 */
private const val MESH_REFRESH_MS = 3_000L

/**
 * How often the live blur re-reads a playing Canvas clip. About six frames a
 * second reads as continuous behind a blur this wide; the capture is a small
 * readback and the player backs the cadence off by itself if it runs slow.
 */
private const val LIVE_BLUR_REFRESH_MS = 160L

/** Refresh strip backdrop gaya Apple Music blur: tiap 42 ms, sekitar 24 fps. */
private const val APPLE_MOTION_REFRESH_MS = 42L

/** Lama peleburan antar strip blur Apple Music; sedikit di atas jeda antar strip. */
private const val APPLE_MOTION_BLEND_MS = 70f

/**
 * Lama peralihan sambungan blur Apple Music saat lagu berganti tanpa mix: warna strip dilebur
 * ke tujuan (seperti mesh legacy melebur warna) dan sambungan memudar pelan, bukan hilang
 * mendadak.
 */
private const val APPLE_EXTENSION_SWITCH_MS = 1_200

/**
 * Lama sambungan blur naik kembali saat lagu berikut punya canvas (prev/next dari cover ke canvas).
 * Lebih singkat dari [APPLE_EXTENSION_SWITCH_MS] supaya tepi bawah klip tidak lama tanpa sambungan.
 */
private const val APPLE_EXTENSION_RETURN_MS = 450

/**
 * Jeda sebelum sambungan blur mulai memudar setelah lagu berganti dan canvas-nya sementara null.
 * Canvas lagu baru biasanya datang dari cache dalam beberapa frame; selama jeda itu sambungan
 * tetap tampil, jadi tidak hilang lalu muncul lagi saat next/prev manual.
 */
private const val APPLE_EXTENSION_LEAVE_GRACE_MS = 700L

/** Jarak drag (0..1) tempat backdrop Rockly Flow player naik penuh, supaya tidak muncul mendadak. */
private const val APPLE_BACKDROP_DOCK_RAMP_END = 0.5f

/** Legacy mesh only tints the cover edge off the clip: a slow readback is enough. */
private const val LEGACY_MESH_EDGE_REFRESH_MS = 480L

/** Longer than the mesh's 3.5s colour fade, so the fade can finish and the blur can rest. */
private const val LEGACY_MESH_PALETTE_REFRESH_MS = 6_000L

// Copyright (c) Zeuxxi. All rights reserved.
// The Apple Music blur effect (swirl backdrop, bottom strip wash, seam extension) is
// proprietary original work. Copying, reproducing, adapting or re-implementing it, in
// whole or in part, by any person or automated tool (including AI assistants), is not
// permitted without the author's written permission.
/**
 * Gaya backdrop pemutar. Satu-satunya tempat yang menerjemahkan dua saklar Settings
 * ([PlayerSettings.legacyMeshGradient] dan [PlayerSettings.appleMusicBlur]) menjadi satu gaya,
 * jadi saat debugging cukup tanya: gaya apa yang aktif?
 *
 * | Gaya        | Saklar                                 | Backdrop                           | Drag |
 * |-------------|----------------------------------------|------------------------------------|------|
 * | DEFAULT     | keduanya OFF                           | blur cover penuh (frame klip ikut) | lama |
 * | LEGACY_MESH | Legacy mesh ON (menang atas Apple)     | mesh warna mengalir (v1.5)         | lama |
 * | APPLE_MUSIC | Apple Music blur ON, Legacy mesh OFF   | strip blur + swirl dari cover      | baru |
 */
private enum class PlayerBackdropStyle {
    DEFAULT,
    LEGACY_MESH,
    APPLE_MUSIC;

    companion object {
        fun resolve(legacyMesh: Boolean, appleMusicBlur: Boolean): PlayerBackdropStyle = when {
            legacyMesh -> LEGACY_MESH
            appleMusicBlur -> APPLE_MUSIC
            else -> DEFAULT
        }
    }
}

/** Longest edge of a live blur frame: it is blurred and stretched, so small is enough. */
private const val LIVE_BLUR_CAPTURE_PX = 96

/** How long a full-screen Spotify Canvas holds still after the player has opened. */
private const val SPOTIFY_CANVAS_RESUME_DELAY_MS = 1_000L

/** Tinggi dek kaca Spotify Canvas sebagai bagian dari layar; sama dengan lapisan kaca hidupnya. */
private const val SPOTIFY_DECK_HEIGHT_FRACTION = 0.56f

/** Tinggi bayangan bawah (bagian dari layar) di belakang judul dan bar progres saat dek Canvas disembunyikan. */
private const val SPOTIFY_HIDDEN_SCRIM_HEIGHT_FRACTION = 0.34f

/** Kekuatan maksimum bayangan di tepi bawah layar. */
private const val SPOTIFY_HIDDEN_SCRIM_MAX_ALPHA = 0.72f

/** Height of the seek bar that stays on screen once Spotify Canvas' control deck is hidden. */
/** Seberapa jauh bar progres, menit, dan label kualitas dinaikkan dari tepi bawah layar. */
private val SPOTIFY_MINI_SCRUBBER_LIFT = 16.dp
private val SPOTIFY_MINI_SCRUBBER_HEIGHT = 48.dp + SPOTIFY_MINI_SCRUBBER_LIFT

/** Slot satu baris lirik di atas bar progres mini; hanya dipakai bila lirik strip aktif. */
private val SPOTIFY_MINI_LYRIC_HEIGHT = 36.dp

/** Jarak turun judul, artis, dan tombol untuk mengisi ruang kosong di atas lirik mini. */
private val SPOTIFY_MINI_TITLE_DROP = 28.dp

/** [image] selebar scope, rata atas, rasio aslinya tanpa crop; yang melewati tepi bawah terpotong. */
private fun DrawScope.drawFrameTopAligned(image: ImageBitmap) {
    if (size.width <= 0f || size.height <= 0f) return
    val dstHeight = (size.width * image.height / image.width).roundToInt().coerceAtLeast(1)
    drawContext.canvas.save()
    drawContext.canvas.clipRect(0f, 0f, size.width, size.height)
    drawImage(image = image, dstSize = IntSize(size.width.roundToInt(), dstHeight))
    drawContext.canvas.restore()
}

/** Bentuk klip hero yang sedang tampil, ditulis tiap komposisi dan dibaca saat skip. */
private class HeroClipGeometry {
    var portrait = false
    var bannerHeightPx = 0f
    var fade = 0f
}

/**
 * Frame klip hero di tempat klipnya tadi: scope ini seukuran player, sama dengan view klip.
 * Portrait: selebar isi klip, rata atas, rasio aslinya. Lainnya: selebar player setinggi
 * banner. Tepi bawah dipudarkan seperti klip hidupnya (smootherstep sampai tepi bawah isi).
 */
private fun DrawScope.drawHeldClipFrame(image: ImageBitmap, clip: HeldClipFrame) {
    if (size.width <= 0f || size.height <= 0f || image.width <= 0 || image.height <= 0) return
    val aspect = image.width.toFloat() / image.height
    val width: Float
    val height: Float
    if (clip.portrait) {
        width = minOf(size.width, size.height * aspect)
        height = width / aspect
    } else {
        width = size.width
        height = minOf(clip.bannerHeightPx, size.height)
    }
    if (height <= 0f) return
    drawImage(
        image = image,
        dstOffset = IntOffset(((size.width - width) / 2f).roundToInt(), 0),
        dstSize = IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1)),
    )
    if (clip.fade > 0.001f) {
        drawTunedFadeMask(endY = height, fadeFraction = clip.fade.coerceAtMost(1f), shown = 1f)
    }
}

/**
 * Mask pudar bawah yang mengikuti [CanvasFadeTuning] (tinggi, lekuk V, bentuk V, power),
 * sama dengan yang dipakai klip hidup, supaya cover statis dan klip tampil identik.
 * [shown] 1 = pudar penuh, 0 = tanpa pudar.
 */
private fun DrawScope.drawTunedFadeMask(endY: Float, fadeFraction: Float, shown: Float) {
    if (size.width <= 0f || size.height <= 0f || endY <= 0f || fadeFraction <= 0.001f) return
    val fadeH = (endY * fadeFraction.coerceAtMost(1f) * CanvasFadeTuning.effectiveHeight())
        .coerceAtLeast(1f)
    val lift = (fadeH + endY * 0.15f) * CanvasFadeTuning.effectiveCurve()
    val curveExp = CanvasFadeTuning.curveExp.floatValue.coerceAtLeast(0.5f)
    val power = CanvasFadeTuning.power.floatValue.coerceAtLeast(0.1f)
    val stops = Array(FADE_CURVE_STOPS + 1) { i ->
        val t = i / FADE_CURVE_STOPS.toFloat()
        val kept = (1f - smootherStep(t)).pow(power)
        t to Color.Black.copy(alpha = 1f - shown * (1f - kept))
    }
    val columns = if (lift < 1f) 1 else 64
    for (c in 0 until columns) {
        val left = (size.width * c / columns).roundToInt().toFloat()
        val right = (size.width * (c + 1) / columns).roundToInt().toFloat()
        val u = if (columns == 1) 0f else (c + 0.5f) / columns * 2f - 1f
        val edge = if (u < 0f) -u else u
        val startY = endY - fadeH - lift * edge.pow(curveExp)
        val slope = if (columns == 1) {
            0f
        } else {
            val dy = -lift * curveExp * edge.pow(curveExp - 1f) * 2f / size.width
            if (u < 0f) -dy else dy
        }
        val centerX = (left + right) / 2f
        val span = fadeH / (1f + slope * slope)
        drawRect(
            brush = Brush.linearGradient(
                *stops,
                start = Offset(centerX, startY),
                end = Offset(centerX - slope * span, startY + span),
            ),
            topLeft = Offset(left, 0f),
            size = Size(right - left, size.height),
            blendMode = BlendMode.DstIn,
        )
    }
}

/** [image] filling this scope, centred and cropped as [ContentScale.Crop] would. */
private fun DrawScope.drawCropped(image: ImageBitmap) {
    if (size.width <= 0f || size.height <= 0f) return
    val scale = maxOf(size.width / image.width, size.height / image.height)
    val srcWidth = (size.width / scale).roundToInt().coerceIn(1, image.width)
    val srcHeight = (size.height / scale).roundToInt().coerceIn(1, image.height)
    drawImage(
        image = image,
        srcOffset = IntOffset((image.width - srcWidth) / 2, (image.height - srcHeight) / 2),
        srcSize = IntSize(srcWidth, srcHeight),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
    )
}

/** An animated cover's frame, and where in its clip it was taken. */
@Immutable
internal class CanvasStill(val url: String, val image: ImageBitmap, val positionMs: Long)

/**
 * The animated cover's frame from where it last held still for the player
 * moving, kept outside the player so it outlives the player closing. One at a
 * time: it is only ever wanted for the clip that is on screen.
 */
internal object CanvasStills {
    var current by mutableStateOf<CanvasStill?>(null)

    /** Lagu pemilik [current]: dipakai selagi klip lagu itu belum selesai dicari di player yang baru dibuka. */
    var songKey: String? = null

    /** Whether [current] is still the clip's frame, rather than one it has played on from. */
    var fresh by mutableStateOf(false)
}

/** The player's side margin. Scrollable panels reach back across it. */
internal val PLAYER_GUTTER = 32.dp
/**
 * How wide the player's content is ever allowed to get. A sleeve and a volume
 * slider stretched right across a tablet aren't a bigger player, just a coarser
 * one; past this the column stops growing and centres itself instead. Phones
 * are narrower than this, so for them it does nothing.
 */
internal val PLAYER_MAX_WIDTH = 560.dp
/**
 * The width from which the player counts as tablet-sized: its backdrop is
 * the full-cover blur in every state, legacy mesh or not, and Settings keeps
 * the full-bleed artwork switch listed — see
 * [fullBleedArtworkAvailable].
 *
 * 700dp is the figure the docked-player layout used to call "tablet sized"
 * (a 360dp page beside a 340dp pane). That layout is gone; the number stays,
 * so removing it moved no breakpoint.
 */
private val TABLET_PLAYER_MIN_WIDTH = 700.dp

/**
 * The least a landscape window has to offer before the player splits into its
 * two columns: enough that each half still holds what it is given — the sleeve
 * above the lyrics / output / queue row on the left, the credits and transport
 * on the right — with the bottom row's three-up capsule still fitting across
 * the narrower half.
 *
 * Low enough to take in a phone turned sideways, which is the point: a phone in
 * landscape and a tablet in landscape are the same shape, and they get the same
 * layout rather than the portrait player squashed into a window it was never
 * drawn for.
 */
private val LANDSCAPE_PLAYER_MIN_WIDTH = 560.dp

/**
 * The artwork's own play/pause/scrub pose in the landscape layout. Three flat
 * scales and one priority rule: paused always wins outright over a scrub in
 * progress, rather than the two combining — there is one artwork, in one of
 * three settled poses, never a blend of two.
 */
private const val ARTWORK_EXPANDED_SCALE = 1f
private const val ARTWORK_PAUSE_SHRINK_SCALE = 0.88f
private const val ARTWORK_DRAG_SHRINK_SCALE = 0.94f

/**
 * The curve and duration those three poses move between — an ease-out cubic
 * over 500ms rather than a spring. A spring reads wrong for a press-and-release
 * gesture specifically: it visibly lags a quick scrub and keeps settling after
 * the finger has already lifted.
 *
 * The phone layout keeps its own bouncy spring ([artScale]) — it is answering a
 * different thing there, a sleeve that also collapses into a header, and the
 * bounce is the signature.
 */
private val ArtworkScaleEasing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
private const val ARTWORK_SCALE_DURATION_MS = 500

/**
 * How far a tall screen is allowed to push the transport from the blocks either
 * side of it.
 *
 * The spare height has to land somewhere, and above and below the play button is
 * where it reads as room rather than as a hole. Past this it stops reading as one
 * group of controls, so the rest goes back to the artwork block.
 */
private val CONTROL_GAP_SPREAD_MAX = 24.dp
/**
 * The spread [NowPlayingScreen] settled on the last time it was laid out.
 *
 * It follows from the window, so it is very nearly the same answer on every open
 * — and the player is torn down with its sheet, so without this the first frame
 * of each open would show the unspread gaps and then step to the real ones. Only
 * a head start: the frame after re-derives it either way. A plain var because
 * that is all it is, a cache of a measurement, not state anything observes.
 */
private var lastControlSpread: Dp = 0.dp

/** Batas ruang yang boleh diambil dari jarak kontrol supaya cover tidak mengecil. */
private val ART_SQUEEZE_MAX = 24.dp

/** Nilai terakhir, supaya frame pertama saat player dibuka tidak meloncat. */
private var lastArtSqueeze: Dp = 0.dp

/**
 * Whether the full-bleed banner had settled the last time the player was open
 * — the same kind of head start as [lastControlSpread], for the same reason:
 * the player is torn down with its sheet, and without this every open would
 * start on the card and then grow it out into the banner it was a moment ago.
 */
private var lastHeroSettled = false

/**
 * How much of the sheet's travel the rest of the player has gone by before
 * the artwork arrives at the mini player: it is fully faded with this share of
 * the way still to go.
 */
private const val DOCK_FADE_LEAD = 0.15f

/** How far open the player is when the rest of it (title, controls) is fully solid. */
private const val DOCK_FADE_FULL = 0.6f

/** The least the faded player is drawn at while docking — see the player's fade. */
private const val DOCK_FADE_FLOOR = 1f / 255f

/**
 * Deck bawah Spotify Canvas (bar progres, lirik, kontrol) sudah solid penuh di
 * [DOCK_DECK_GONE] + [DOCK_DECK_SOLID_SPAN] dan hilang total di [DOCK_DECK_GONE].
 * Tepi bawah panel yang naik saat menutup memotongnya sebelum fade player mulai,
 * jadi deck dipudarkan lebih awal daripada bagian player lainnya.
 */
private const val DOCK_DECK_GONE = 0.78f
private const val DOCK_DECK_SOLID_SPAN = 0.2f

/** Lama clip animasi cover (Apple/Spotify) padam ke thumbnail saat mix/crossfade mulai, dan kembali setelahnya. */
private const val CLIP_MIX_FADE_OUT_MS = 900
private const val CLIP_MIX_FADE_IN_MS = 500

/** Setelah mix/crossfade, klip lagu berikutnya ditahan sebentar supaya dissolve cover tuntas dulu. */
private const val CLIP_MIX_HOLD_MS = 2_000

/** Canvas lagu tujuan mulai disiapkan sejak sisa waktu lagu segini (jendela mix maksimal 30 dtk). */
private const val MIX_CANVAS_PREP_MS = 40_000L

/** Lama overlay frame awal canvas lagu tujuan melebur ke klip lagu baru setelah mix selesai. */
private const val MIX_CANVAS_HANDOFF_MS = 350

/** Batas tunggu klip lagu baru tampil sebelum overlay tetap dilepas. */
private const val MIX_CANVAS_HANDOFF_WAIT_MS = 2_500L

/**
 * Klip canvas lagu tujuan yang disiapkan di player tersembunyi sebelum mix: dibekukan di frame
 * awalnya, dilebur di atas klip lagu lama selama mix, lalu diserahkan ke klip lagu baru.
 */
private class MixIncomingClip(
    val videoId: String,
    val clip: com.music.zenith.data.canvas.CanvasArtwork,
) {
    /** Frame awal sudah tergambar di player tersembunyi. */
    var ready by mutableStateOf(false)

    /** Mix berjalan dengan mode hold ini (klip lama dijeda, bukan dipadamkan ke cover). */
    var used by mutableStateOf(false)

    /** Serah-terima ke klip lagu baru selesai; overlay dilepas. */
    var done by mutableStateOf(false)
    var aspect by mutableFloatStateOf(0f)

    /** Frame awal klip tujuan, diambil saat klip disiapkan (sebelum mix mulai). */
    var frame by mutableStateOf<ImageBitmap?>(null)
}



/** Seberapa jauh drag (0..1 dari mini ke penuh) saat cover sudah selebar panel dan menutup sudutnya. */
private const val DOCK_COVER_FULL_AT = 0.6f





/** Untuk thumbnail header (menu lirik/queue): cover ikut panel sampai drag sejauh ini, baru menyatu ke mini. */
private const val DOCK_THUMB_FULL_AT = 0.35f

/** Smoothstep: cover thumbnail tetap di panelnya, baru turun ke mini player di akhir drag. */
private fun dockEaseThumb(t: Float): Float {
    val x = (t / DOCK_THUMB_FULL_AT).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** Drag sejauh ini cover masih seukuran cover mini, supaya muat di panel yang baru setinggi pill. */
private const val DOCK_COVER_START_AT = 0.05f

private fun dockSmooth(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Smoothstep: 0 di mini player dan sampai [DOCK_COVER_START_AT], 1 begitu drag melewati
 * [DOCK_COVER_FULL_AT]. Tertunda di awal supaya cover tidak lebih besar dari panelnya.
 */
private fun dockEase(t: Float): Float {
    val x = ((t - DOCK_COVER_START_AT) / (DOCK_COVER_FULL_AT - DOCK_COVER_START_AT)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** Kurva lama untuk default dan legacy mesh. */
private fun dockFlyEaseClassic(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return (1f - (1f - x) * (1f - x)) * dockSmooth(x / DOCK_FLY_SOFT_START_AT)
}

/** Lag cover kartu lama untuk default dan legacy mesh. */
private const val DOCK_CARD_LAG_CLASSIC = 1.25f

/**
 * The still card cover, Apple Music style: it stays on the mini player's cover through
 * the first part of the drag, then rises and grows to the card together, on one curve.
 */
private fun dockCardEase(t: Float): Float {
    // A short hold on the mini player's cover, then one curve for sliding and growing
    // together. Smootherstep: no slope and no curvature at either end, so it leaves the
    // mini player and lands without a jolt, and it is done a little before the sheet is.
    // Sine ease-out so the card keeps up with the growing panel instead of staying
    // mini-sized until late in the drag; the soft start keeps it leaving the mini
    // player without a jolt, and the sine's flat end lands it without one.
    val x = ((t - 0.03f) / (0.80f - 0.03f)).coerceIn(0f, 1f)
    val grow = kotlin.math.sin(x * (kotlin.math.PI / 2.0).toFloat())
    return grow * dockSmooth(x / 0.15f)
}

/**
 * Drag sejauh ini cover terbang dilandaikan dulu (kemiringan 0 di awal), supaya
 * tidak melonjak di 10% pertama drag. Setelahnya sama dengan [panelWideEase].
 */
private const val DOCK_FLY_SOFT_START_AT = 0.3f

/**
 * The share of the sheet's travel the artwork rides on its way to the cover. All
 * of it bowed the path below the straight line and cut the cover's foot off at
 * the panel's edge; a quarter keeps it close to a straight line.
 */
private const val DOCK_RIDE_SHARE = 1f

/** Blur radius (dp) and dim of a Spotify Canvas kept playing behind the lyrics and queue. */
private const val CANVAS_PANEL_BLUR_DP = 28f

/**
 * Single source of truth for how the Apple-style canvas layers fade while the
 * player collapses into lyrics/queue. `p` is the panel progress: 0 = player, 1 = panel.
 *
 * Change a curve here and every layer stays in step. Layers fed by it:
 * - the clip itself (`video`, NowPlayingScreen presentationAlpha),
 * - the blur extension under the clip (`extension`, extension graphicsLayer).
 */
private object AppleCanvasFade {
    /** The clip is fully gone at this progress. */
    const val VIDEO_END = 0.5f

    /** The blur extension is fully gone at this progress. */
    const val EXTENSION_END = 1f / 1.5f

    fun video(p: Float): Float = (1f - p / VIDEO_END).coerceIn(0f, 1f)

    fun extension(p: Float): Float = (1f - p / EXTENSION_END).coerceIn(0f, 1f)
}

/** Percobaan ambil frame terakhir klip saat panel dibuka (satu per frame) sebelum menyerah. */
private const val PANEL_FRAME_GRAB_ATTEMPTS = 8
private const val CANVAS_PANEL_DIM = 0.35f

/** Share of the dock travel after which a music video's picture fades in over the flying still. */
private const val VIDEO_HANDOFF_FROM = 0.88f

/**
 * Jarak antara kaki cover terbang (tanpa canvas) dan tepi bawah panel selagi
 * panel di-drag. Jarak ini tumbuh dari 0 di mini player sampai penuh pada
 * [DOCK_GAP_FULL_AT] terbuka, jadi cover tetap mendarat pas di mini player.
 */
private val DOCK_PANEL_BOTTOM_GAP = 14.dp
private const val DOCK_GAP_FULL_AT = 0.3f

/**
 * How much of the way to its target the artwork's ride share moves each frame.
 * Switching the share outright whenever the sheet changed direction put the
 * cover on a different path for the same sheet position: drag up and it was
 * here, drag down and it was somewhere else.
 */
private const val DOCK_RIDE_EASE = 0.2f

/**
 * The title row, drawn over the flying artwork while docking: gone by this
 * far open, and solid [DOCK_TITLE_SOLID_SPAN] further on.
 */
private const val DOCK_TITLE_GONE = 0.2f
private const val DOCK_TITLE_SOLID_SPAN = 0.15f

/**
 * Where, as the player docks, the clip's frame starts to dissolve into the
 * plain thumbnail the mini player's cover shows, and how much of the trip the
 * dissolve takes. Whole thumbnail by the time the cover is reached.
 */
private const val DOCK_ART_SWAP_FROM = 0.15f
private const val DOCK_ART_SWAP_SPAN = 0.15f

/** Arah membuka (mini ke big): thumbnail cepat berganti ke frame canvas selagi cover masih kecil. */
private const val DOCK_ART_SWAP_OPEN_FROM = 0.2f
private const val DOCK_ART_SWAP_OPEN_SPAN = 0.2f

/**
 * What one frame of docking into the mini player worked out — see
 * [PlayerDock]. Written while the sleeve is laid out and read further down
 * the same frame, by the tile inside the sleeve and by the player's draw; plain
 * fields rather than state, because nothing should recompose or re-lay out for
 * them — the sheet's offset already drives every frame that reads them.
 */
private class DockFrame {
    /**
     * Where the player sits on screen with the sheet fully open. State, the
     * one field here that is: it arrives a frame after the sheet first lays
     * out, and the frame it arrives in has to hear about it.
     */
    var anchor: Offset? by mutableStateOf(null)
    /** The player's size [anchor] was measured at. */
    var anchorFor = IntSize.Zero
    /** The mini player's cover, in the sleeve's box. */
    var miniInBox: Rect? = null
    /** The sheet's offset this frame, in the whole pixels it is placed at. */
    var offset = 0f
    /** The offset one frame earlier, for telling which way the sheet is going. */
    var lastOffset = Float.NaN
    /** Whether the sheet last moved up (opening) rather than down (closing). */
    var opening = true
    /** How much of that the artwork rides — see `dockRide`. */
    var ride = 0f
    /** The share of [ride] in force, eased between opening's and closing's. */
    var rideShare = 1f
    /** Whether the sleeve recorded itself into the sleeve layer on its last draw. */
    var recorded = false
    /** The sleeve as laid out, in the same box. */
    var sleeve: Rect = Rect.Zero
    /**
     * The sleeve's corner as a shape, made again only when its radius moves:
     * both of the sleeve's clipping layers ask for it, on every frame of any
     * transition, and an unchanged radius needs no new shape.
     */
    private var cornerRadius = Dp.Unspecified
    private var corner: Shape = RectangleShape
    fun cornerShape(radius: Dp): Shape {
        if (radius != cornerRadius) {
            cornerRadius = radius
            corner = RoundedCornerShape(radius)
        }
        return corner
    }
    /** Where the sleeve's pixels land in the player, for drawing it on top. */
    var portalLeft = 0f
    var portalTop = 0f
    /**
     * How much smaller than laid out the sleeve is drawn there. Always 1 for
     * the portrait sleeve, which is re-laid out at its size each frame; the
     * landscape one keeps its layout and is scaled down onto the cover.
     */
    var portalScale = 1f
    /** The player itself, for placing the landscape sleeve within it. */
    var host: LayoutCoordinates? = null
    /** The landscape sleeve, as last placed. */
    var landscapeArt: LayoutCoordinates? = null
    /** The title and menu row, as last placed — drawn above the flying artwork. */
    var titleRow: LayoutCoordinates? = null
    /** The handle strip at the top, as last placed — drawn above the flying artwork too. */
    var strip: LayoutCoordinates? = null
    /** The bottom controls deck, as last placed — drawn above the blur extension while docking. */
    var controls: LayoutCoordinates? = null
}

/**
 * One frame of the landscape sleeve's trip to the mini player: where it is
 * drawn in the player, and how small. See `landscapeDockPose`.
 */
private class LandscapeDockPose(val left: Float, val top: Float, val scale: Float)

/**
 * Isi panel lirik lagu yang sedang tampil. Hanya ditulis dari SideEffect saat
 * [trackId] masih sama dengan lagu yang diputar, jadi saat lagu berganti ia
 * masih memegang lirik lagu lama sampai panel selesai memudar.
 */
private class LyricsHold(var trackId: String) {
    var lines: List<LyricLine> = emptyList()
    var subLines: List<LyricLine>? = null
    var looking: Boolean = true
}

/** Salinan [LyricsHold] yang dipakai panel selama memudar keluar. */
private class LyricsExit(
    val trackId: String,
    val lines: List<LyricLine>,
    val subLines: List<LyricLine>?,
    val looking: Boolean,
)

/** The placeholder tile's corners — one shape, not a new one every frame it moves. */
private val TileShape = RoundedCornerShape(8.dp)

/**
 * [content], for as long as [shown] says so.
 *
 * Asked in a scope of its own, which is the whole point: the player's
 * collapse thresholds flip partway through a moving sleeve, and read where the
 * gated thing sits — in the player's own body, or in the box around the
 * artwork — each flip recomposed all of that on a frame of the movement, for
 * one caption or one line of stats coming or going.
 */
@Composable
private fun WhileShown(shown: () -> Boolean, content: @Composable () -> Unit) {
    if (shown()) content()
}

/**
 * Whether the full-bleed artwork switch is worth listing in Settings for a
 * window this wide. Public so the settings sheet can leave the switch out
 * entirely where it would do nothing.
 *
 * A window narrow enough that the player fills it is where the setting
 * acts: edge to edge there means the artwork *is* the screen. The tablet
 * half is left from the docked player, whose phone-width pane ran the
 * artwork edge to edge too; with the pane gone the portrait player no
 * longer goes full bleed at these widths, but the switch is still listed
 * there, unchanged, until that is decided on its own.
 */
fun fullBleedArtworkAvailable(windowWidth: Dp): Boolean =
    playerFillsWindow(windowWidth) || tabletSizedPlayer(windowWidth)

/**
 * Whether a player given the whole of a window this wide is still narrow enough
 * to run its artwork edge to edge.
 */
private fun playerFillsWindow(windowWidth: Dp): Boolean =
    windowWidth <= PLAYER_MAX_WIDTH + PLAYER_GUTTER * 2

/**
 * Whether the player is tablet-sized — see [TABLET_PLAYER_MIN_WIDTH].
 *
 * [windowWidth] is the width of the *window*, measured rather than read off
 * `Configuration.screenWidthDp`: in a freeform or desktop window that can
 * report the display instead of the window, and it lands a beat late when
 * the window is dragged.
 */
private fun tabletSizedPlayer(windowWidth: Dp): Boolean =
    windowWidth >= TABLET_PLAYER_MIN_WIDTH

/**
 * Whether the player takes its landscape shape: the sleeve and the lyrics /
 * output / queue row in the left column, and the right column showing the
 * credits and transport, the lyrics or the queue — one of the three at a time.
 *
 * The same answer for a tablet and a phone on its side. Both are asked the
 * same question, the window's own proportions, rather than what kind of
 * device this is.
 *
 * Width alone isn't enough: a tablet held upright can be as wide as a phone
 * held sideways, and the two-column layout is a landscape shape, not a "wide
 * enough" one. Upright, every device gets the portrait player — a tall window
 * is the shape it was drawn for.
 */
fun landscapePlayerAvailable(windowWidth: Dp, windowHeight: Dp): Boolean =
    windowWidth > windowHeight && windowWidth >= LANDSCAPE_PLAYER_MIN_WIDTH

/** How long the player stands under the lyrics untouched before standing down. */
private const val LYRICS_CONTROLS_IDLE_MS = 5_000L
/** Default Spotify Canvas delay before its optional automatic collapse. */
private const val SPOTIFY_CANVAS_CONTROLS_IDLE_MS = 5_000L
/** Sisa durasi lagu saat kontrol canvas Spotify dipaksa muncul dan dikunci terbuka. */
private const val SPOTIFY_CANVAS_END_REVEAL_MS = 12_000L
/** One shared travel time keeps the deck, credits and stats moving as a unit. */
private const val SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS = 420
/** The deck's fade back in on returning from lyrics or the queue. */
private const val PLAYER_DECK_FADE_IN_MS = 700
/** Shared top-only scrim transition for the Canvas lower deck. */
private const val SPOTIFY_DECK_TOP_FADE_FRACTION = 0.28f

// The lower glass and the controls use one piece of motion. Keeping the slide
// specification here prevents a busy frame from exposing slightly different
// timings between the surface and the player drawn over it.
private fun playerDeckSlideIn() = slideInVertically(
    animationSpec = tween(
        SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS,
        easing = FastOutSlowInEasing,
    ),
    initialOffsetY = { it },
)

private fun playerDeckSlideOut() = slideOutVertically(
    animationSpec = tween(
        SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS,
        easing = FastOutSlowInEasing,
    ),
    targetOffsetY = { it },
)

/**
 * One lower-deck component, with one animation value owning both its pixels
 * and the space it occupies.
 *
 * A slide-only AnimatedVisibility kept the full height until its last frame;
 * combining slide and size transitions fixed that but let two transition
 * layers overlap when the presentation mode changed while returning to main.
 * This layout reports a fraction of the deck's real height instead. Since the
 * weighted player/panel above it consumes the remainder, the deck's top and
 * everything drawn from it move together. The subtree is removed only after
 * the exit reaches zero, retaining neither an invisible player nor a duplicate.
 *
 * [fadeIn], read at the moment [visible] turns true, reveals the deck at its
 * full height at once and fades it up instead. Returning to the main player
 * with the deck stood down, the sleeve sized itself against the deck's missing
 * height and was then squeezed as the deck slid up under it — the artwork
 * swelling to fill the screen and shrinking back over one 420ms trip.
 */
@Composable
private fun SlidingPlayerDeck(
    visible: Boolean,
    reveal: Animatable<Float, AnimationVector1D>,
    modifier: Modifier = Modifier,
    fadeIn: () -> Boolean = { false },
    content: @Composable () -> Unit,
) {
    var mounted by remember { mutableStateOf(visible) }
    val alpha = remember { Animatable(1f) }

    LaunchedEffect(visible) {
        if (visible) {
            if (fadeIn() && reveal.value < 1f) {
                alpha.snapTo(0f)
                reveal.snapTo(1f)
                mounted = true
                // Slower than the slide, and linear: on FastOutSlowIn the deck
                // was most of the way up within a few frames and read as
                // simply being there.
                alpha.animateTo(
                    1f,
                    tween(PLAYER_DECK_FADE_IN_MS, easing = LinearEasing),
                )
            } else {
                // Hidden part-way through a fade: the slide starts from
                // wherever the height is, with the pixels whole again.
                alpha.snapTo(1f)
                mounted = true
                reveal.animateTo(
                    1f,
                    tween(
                        SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS,
                        easing = FastOutSlowInEasing,
                    ),
                )
            }
        } else {
            reveal.animateTo(
                0f,
                tween(
                    SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS,
                    easing = FastOutSlowInEasing,
                ),
            )
            mounted = false
        }
    }

    if (mounted) {
        Box(
            modifier = modifier
                .graphicsLayer { this.alpha = alpha.value }
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minHeight = 0))
                    val animatedHeight = (placeable.height * reveal.value)
                        .roundToInt()
                        .coerceIn(constraints.minHeight, constraints.maxHeight)
                    layout(placeable.width, animatedHeight) {
                        // No second translation: the weighted sibling above moves
                        // this component's origin as its reported height changes.
                        placeable.placeRelative(0, 0)
                    }
                },
        ) {
            content()
        }
    }
}

/**
 * Membangun strip sambungan blur dari frame klip. Sengaja di luar [NowPlayingScreen]
 * supaya method dex layar itu tidak membengkak (lihat [PlayerBoxSlice]).
 */
@Composable
private fun LiveWashStripEffect(
    canvasUrl: String?,
    washClip: Boolean,
    coverSource: State<ImageBitmap?>,
    extensionMixing: Boolean,
    edgeFrame: () -> ImageBitmap?,
    fallback: State<() -> ImageBitmap?>,
    strip: androidx.compose.runtime.MutableState<MotionStrip?>,
) {
    val currentEdgeFrame by rememberUpdatedState(edgeFrame)
    LaunchedEffect(canvasUrl, washClip, coverSource.value, extensionMixing) {
        TrackLog.d("SeamPerf", "effect washClip=$washClip mixing=$extensionMixing")
        if (!washClip) return@LaunchedEffect
        var seamLogs = 0
        // collect, bukan collectLatest: frame klip datang tiap ~42 ms, jadi build yang belum
        // selesai tidak boleh dibatalkan frame berikutnya.
        snapshotFlow {
            val frame = currentEdgeFrame()
            // Selama mix/crossfade strip menuju cover tujuan.
            val cover = if (extensionMixing) coverSource.value else null
            cover ?: frame ?: fallback.value()
        }.collect { source ->
            if (source == null) return@collect
            val buildStartNs = System.nanoTime()
            var built = withContext(Dispatchers.Default) { buildMotionStrip(source) }
            val buildMs = (System.nanoTime() - buildStartNs) / 1_000_000L
            if (buildMs >= 4L) TrackLog.d("SeamPerf", "strip ${source.width}x${source.height} ${buildMs}ms")
            // Frame awal klip sering hitam (fade-in). Bila belum ada strip sama sekali, pakai cover.
            if (built == null && strip.value == null) {
                val still = fallback.value()
                built = withContext(Dispatchers.Default) { buildMotionStrip(still) }
            }
            if (seamLogs < 10 && (strip.value == null || built == null)) {
                seamLogs++
                TrackLog.d("SeamPerf", "frame=${source.width}x${source.height} built=${built != null}")
            }
            if (built != null) strip.value = built
        }
    }
}

/**
 * Memecah [NowPlayingScreen] menjadi beberapa method dex. Box dan Column bersifat inline,
 * sehingga tanpa ini isi player menumpuk dalam satu lambda raksasa yang kehabisan register
 * dan hasil R8-nya ditolak verifier ART (VerifyError). Jangan dijadikan inline.
 */
@Composable
private fun BoxScope.PlayerBoxSlice(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    // Default dan legacy mesh: tanpa pembungkus, seperti semula.
    if (modifier === Modifier) {
        content()
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            content()
        }
    }
}

/**
 * The Now Playing screen: artwork that shrinks when paused, a
 * hairline scrubber with elapsed / remaining either side, oversized transport
 * glyphs, a volume capsule flanked by speaker icons, and lyrics / AirPlay /
 * queue along the bottom.
 */
@Composable
@OptIn(ExperimentalHazeApi::class, ExperimentalHazeMaterialsApi::class)
fun NowPlayingScreen(
    song: Song,
    /** Who selected this track in the active Listen Together session. */
    playedBy: String? = null,
    isPlaying: Boolean,
    isLoading: Boolean,
    /**
     * The playhead, read only where it is drawn — never here. Passed as the
     * object rather than its value because a value read at this level is a
     * read in this function's own scope, and it ticks twice a second: the whole
     * player recomposed with it. See [PlaybackPosition].
     */
    position: PlaybackPosition,
    durationMs: Long,
    /** A version switch (video vs audio-only), triggered from the player's
     * menu, is fetching and measuring the target cut. */
    audioVersionSwitching: Boolean,
    /** The player has just swapped this item to a higher-quality source. */
    qualityUpgraded: Boolean,
    queue: List<Song>,
    queueIndex: Int,
    hasPrevious: Boolean,
    hasNext: Boolean,
    repeatMode: Int,
    shuffleEnabled: Boolean,
    autoplayEnabled: Boolean,
    signedIn: Boolean,
    accountName: String?,
    likeStatus: LikeStatus,
    onToggleLike: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    /**
     * A control the host has taken away was reached for anyway.
     *
     * The buttons are gone while a party is locked, but a swipe has no button
     * to remove — so the gesture answers instead of silently doing nothing.
     */
    onBlockedControl: () -> Unit,
    onSeek: (Long) -> Unit,
    /**
     * Seek to a fraction of the track, for the scrubber.
     *
     * Separate from [onSeek] because the scrubber is the one caller that knows
     * *where along the bar* it wants to go rather than a time. Converting that
     * here would use this screen's cached duration, which lags a track change by
     * however long the session takes to report the new one — long enough to drop
     * the handle on a bar still scaled to the previous song and seek to the
     * wrong fraction of the current one. The conversion belongs wherever the
     * freshest duration is.
     */
    onSeekFraction: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onJumpTo: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveInQueue: (Int, Int) -> Unit,
    /** Hold on a queue row: opens the track menu for that song at its queue index. */
    onOpenQueueMenu: (Song, Int) -> Unit = { _, _ -> },
    /**
     * A queue row started or stopped being dragged.
     *
     * Lets the caller tell a jam's party sync that a reorder is in progress, so
     * it can hold its publish until the row is dropped instead of sending one
     * for every neighbour the drag crosses. See [PartySync.beginQueueDrag].
     */
    onQueueDragActiveChange: (Boolean) -> Unit = {},
    onClearQueue: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    /**
     * Opens an artist's page. [browseId] is null for anyone but the lead credit:
     * a track carries a channel id for its main artist and nothing for the rest,
     * so the host resolves those by [name].
     */
    onOpenArtist: (browseId: String?, name: String) -> Unit,
    /** Return to the queue-level page named by the caption above the player. */
    onOpenPlaybackSource: () -> Unit,
    /**
     * Open Listen Together, from the party half of the output capsule.
     *
     * The player does not decide whether it has to get out of the way first:
     * the settings page it opens is drawn under the player sheet, and closing
     * the sheet is the caller's business.
     */
    onListenTogether: () -> Unit,
    lyrics: List<LyricLine>?,
    lyricsSource: LyricsSource?,
    lyricsProviderStates: Map<LyricsSource, LyricsProviderState>,
    onSelectLyricsProvider: (LyricsSource) -> Unit,
    manualLyricsState: ManualLyricsSearchState,
    onSearchLyricsManually: (title: String, artist: String) -> Unit,
    lyricsUnavailable: Boolean,
    lyricsOffsetOpen: Boolean,
    onDismissLyricsOffset: () -> Unit,
    /** The width of the window the player is in — see [fullBleedArtworkAvailable]. */
    windowWidth: Dp,
    /**
     * The window's height, alongside [windowWidth] — needed for exactly one
     * thing: telling a portrait window apart from a landscape one, in
     * [landscapePlayerAvailable]. Width alone can't; a big tablet's portrait
     * width comfortably clears a phone's landscape width.
     */
    windowHeight: Dp,
    /**
     * Whether the host's ⋯ menu is up over the player. Like the player's own
     * drawers it pauses a canvas — see [overlayOpen]. Asked rather than
     * passed: as a value, every open and close of the menu re-ran all of this
     * screen, on the very frame the menu starts to grow.
     */
    menuOpen: () -> Boolean = { false },
    /**
     * Whether a full-screen Spotify Canvas is the player's picture. It keeps
     * playing under the host's ⋯ menu, so that menu blurs the player live
     * rather than a still of it.
     */
    onLiveCanvasChanged: (Boolean) -> Unit = {},
    /** Menutup player (turun ke mini player); dipanggil chevron di header. */
    onDismissPlayer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptics = rememberHaptics()

    // Remote tracks whose art lives inside the file resolve it here, once —
    // every surface below reads the same value rather than each triggering
    // its own extraction.
    val remoteArt = rememberRemoteArtworkUrl(song)
    // This is produced by the palette's existing 128 px decode and cache. It
    // samples the upper band rather than the whole sleeve because that is what
    // lies beneath the status bar when the player expands to full bleed.
    val artTopLuminance = rememberArtworkTopBandLuminance(remoteArt, ART_PX)
    val artworkStatusScrimAlpha = topBandScrimAlpha(artTopLuminance)
    // The sleeve's own colour, lifted pale, read off the decode the scrim above
    // already made. Plain white until it is known, and for a sleeve with no
    // colour to give.
    val artworkTint = rememberPlayerTint(remoteArt, ART_PX) ?: Color.White

    // Media-player convention: the player always owns light status icons. The
    // top treatment below, rather than a window-flag flip per cover, provides
    // their contrast and stays visually stable through artwork transitions.
    StatusBarIcons(dark = false)
    // Composed only while the player is, so closing it brings the bar back.
    // The layout below reads [stableStatusBarInsets] and keeps its place.
    val hideStatusBar by PlayerSettings.hideStatusBar.collectAsStateWithLifecycle()
    HideStatusBar(hideStatusBar)

    // Kept local to the player: a modal player is not in the page's Haze
    // source tree, so it needs its own source for the same frosted material as
    // the bottom navigation pill.
    val playerHaze = remember { HazeState() }
    var showAudioPipeline by remember { mutableStateOf(false) }
    var showCast by remember { mutableStateOf(false) }
    val qualityDetail = remember { QualityDetailState() }
    // Sheet offset lirik tetap tersusun sebentar setelah ditutup supaya animasi keluarnya sempat jalan.
    var lyricsOffsetSheetHeld by remember { mutableStateOf(lyricsOffsetOpen) }
    LaunchedEffect(lyricsOffsetOpen) {
        if (lyricsOffsetOpen) {
            lyricsOffsetSheetHeld = true
        } else {
            delay(220)
            lyricsOffsetSheetHeld = false
        }
    }
    var showAudioOutput by remember { mutableStateOf(false) }
    var showVideoQuality by remember { mutableStateOf(false) }
    var showLyricsProviders by remember { mutableStateOf(false) }
    // Gated on the Bluetooth permission the first time — see [rememberOutputPicker].
    val openAudioOutput = rememberOutputPicker { showAudioOutput = true }
    // Listening in a party whose host has taken the controls: the transport
    // keeps only play/pause, which from here moves this device alone.
    val controlsLocked = rememberControlsLocked()
    var showListenTogetherMembers by remember { mutableStateOf(false) }
    // Who's actually in the party is worth a look before the settings page —
    // see [ListenTogetherMembersSheet]. Only meaningful once there is a party
    // to show, so the pill and the caption fall back to [onListenTogether]
    // itself (create/join) when there isn't one.
    val openListenTogetherMembers: () -> Unit = { showListenTogetherMembers = true }

    val syncedLyricsEnabled by PlayerSettings.syncedLyrics.collectAsStateWithLifecycle()
    val lyricStripSetting by PlayerSettings.lyricStrip.collectAsStateWithLifecycle()
    // Saklar di popup debug bisa memaksa nilai ini selama mode debug aktif.
    val lyricStripEnabled = syncedLyricsEnabled && ControlLayoutTuning.lyricStrip(lyricStripSetting)
    val lyricsOffsetMs by PlayerSettings.lyricsOffsetMs.collectAsStateWithLifecycle()
    // A lambda, not a value: read by the lyric strip and panel in scopes of
    // their own, so a tick recomposes them and not the player around them.
    val lyricsPlayhead = rememberLyricPlayhead(position)
    val seekToLyric: (Long) -> Unit = { lineTimeMs ->
        onSeek(adjustedLyricsSeekTarget(lineTimeMs, lyricsOffsetMs))
    }
    val hideVolumeBarSetting by PlayerSettings.hideVolumeBar.collectAsStateWithLifecycle()
    val hideVolumeBar = ControlLayoutTuning.hideVolume(hideVolumeBarSetting)
    val hideSongStatus by PlayerSettings.hideSongStatus.collectAsStateWithLifecycle()

    // Animated cover art: the looping video some labels publish alongside a
    // release, laid over the sleeve. A miss is the normal answer — see
    // CanvasRepository, which is also where the "is this actually the right
    // track" check lives.
    val spotifyCanvasAutoHide by PlayerSettings.spotifyCanvasAutoHide.collectAsStateWithLifecycle()
    // Keep video mode: visual transitions fall back to the standard one, the "Mixing" indicator stays.
    val keepVideo by PlayerSettings.keepVideoMode.collectAsStateWithLifecycle()
    val smartMixing by PlayerSettings.smartMixInProgress.collectAsStateWithLifecycle()
    val audioCrossfading by PlayerSettings.crossfadeRunning.collectAsStateWithLifecycle()
    val mixing = smartMixing && !keepVideo
    val crossfading = audioCrossfading && !keepVideo
    // Lama crossfade next/prev yang sedang berjalan: dissolve cover memakai
    // durasi yang sama supaya gambar dan audio berganti bersamaan.
    val runningSkipFadeMs by PlayerSettings.skipCrossfadeMs.collectAsStateWithLifecycle()
    val skipCrossfadeMs = if (keepVideo) 0L else runningSkipFadeMs
    // Lama mix/crossfade yang sedang berjalan: transisi cover berlangsung selama itu.
    val runningMixFadeMs by PlayerSettings.mixFadeMs.collectAsStateWithLifecycle()
    val mixFadeMs = if (keepVideo) 0L else runningMixFadeMs
    // clipMixFade dan clipDimmed ada di bawah, setelah canvas dan keputusan hold mix diketahui.
    // A music video plays its own picture where the sleeve is — see
    // [MusicVideoSurface] — and takes the place of any animated cover.
    val pictureCompanions by PlayerPlatform.host.musicVideoCompanions.collectAsStateWithLifecycle()
    val videoMode = showsMusicVideo(song) || song.videoId in pictureCompanions
    // Square video covers: the picture takes the sleeve's own slot, cropped to
    // it, instead of the full-width box at the video's shape.
    val squareVideo = videoMode && VideoThumbnails.square
    val canvas = rememberCanvasArtwork(song)?.takeUnless { videoMode }?.let {
        // The 3:4 rendition runs under the whole phone screen;
        // the square one stays the fallback.
        val tall = it.portraitUrl
        if (tall != null && playerFillsWindow(windowWidth)) {
            it.copy(url = tall, fallbackUrl = it.url, portraitUrl = null)
        } else it
    }
    // Whether the picture has a frame on screen; the still frame shows until then.
    var videoRendered by remember(song.videoId) { mutableStateOf(false) }
    // The picture's shape, read only at layout (see the sleeve's card rect), so
    // a new aspect re-lays the sleeve out without recomposing the player.
    val videoAspectState = PlayerPlatform.host.musicVideoAspect.collectAsStateWithLifecycle()
    // One rule for a music video: held upright it is the player, sideways it
    // is the whole screen. The full-screen buttons turn the phone's screen
    // rather than switching a layout.
    val screenOrientation = rememberScreenOrientation()
    var canvasAspect by remember(canvas) { mutableFloatStateOf(0f) }
    // Whether the clip actually has a frame on screen right now, and one of
    // them — used to blow the sleeve out to the full-bleed hero treatment and
    // to re-tint the backdrop off the clip's own colours rather than the
    // still sleeve's.
    // All five keyed on the clip rather than the song, so a switch that keeps
    // the same clip — the common case, same title, same search — carries them
    // through untouched: the player never re-reports a first frame, the
    // sleeve never flashes back in under a clip that never went away, and
    // the Spotify deck keeps its state and captured measurements instead of
    // snapping open mid-loop. A different clip resets them with itself.
    val canvasRenderedState = remember(canvas?.url) { mutableStateOf(false) }
    var canvasRendered by canvasRenderedState
    var canvasFrame by remember(canvas?.url) { mutableStateOf<ImageBitmap?>(null) }
    // Frame terbaru dari klip, tanpa throttle: dipakai tepi cover agar mengikuti video.
    var canvasEdgeFrame by remember(canvas?.url) { mutableStateOf<ImageBitmap?>(null) }
    // Wash Apple Music dibangun di bawah, setelah blur cover siap — lihat
    // liveWashStrip. Di sini cukup frame tepi cover yang dicatat tiap frame.
    // Spotify's phone presentation starts with the full control deck over its
    // video. It leaves on a Canvas tap, or after the optional idle timeout.
    var spotifyCanvasControlsOpen by remember(canvas?.url) { mutableStateOf(true) }
    // Captured while the deck is fully laid out. SlidingPlayerDeck collapses
    // that deck's measured height, which makes the weighted region grow;
    // retaining both measurements keeps the credits' destination stationary.
    var spotifyCanvasDeckHeight by remember(canvas?.url) { mutableStateOf(0.dp) }
    var spotifyCanvasExpandedTopHeight by remember(canvas?.url) { mutableStateOf(0.dp) }
    // How much of the still artwork the clip is covering, reported by the clip
    // itself. Read from a draw scope rather than in composition: it moves every
    // frame of the fade, and the still art it governs is an AsyncImage whose
    // request is rebuilt on each pass and so would not be skipped.
    val canvasCover = remember(canvas?.url) { mutableFloatStateOf(0f) }
    // Mix dengan canvas: klip lagu lama dijeda di frame terakhirnya (tidak dipadamkan ke cover).
    // Klip lagu tujuan disiapkan lebih awal di player tersembunyi, dibekukan di frame awalnya,
    // lalu dilebur di atas klip lama sepanjang mix. Klip baru baru diputar setelah mix selesai.
    // Bila frame awal belum siap saat mix mulai, perilaku lama dipakai (klip padam ke cover).
    val mixActive = mixing || crossfading
    val mixHeroEligible = canvas != null && !videoMode && playerFillsWindow(windowWidth) &&
        canvas.source != CanvasSource.SPOTIFY
    val mixNextSong = queue.getOrNull(queueIndex + 1)?.takeIf { it.videoId != song.videoId }
    val mixPrepNear by remember(durationMs) {
        derivedStateOf { durationMs > 0L && durationMs - position.positionMs <= MIX_CANVAS_PREP_MS }
    }
    var mixIncoming by remember { mutableStateOf<MixIncomingClip?>(null) }
    val mixLookupSong = mixNextSong?.takeIf {
        mixHeroEligible && (mixPrepNear || mixActive) &&
            mixIncoming?.let { held -> held.videoId == song.videoId && !held.done } != true
    }
    val mixNextCanvas = if (mixLookupSong != null) rememberCanvasArtwork(mixLookupSong) else null
    val mixNextClip = mixNextCanvas?.takeIf { it.source != CanvasSource.SPOTIFY }?.let {
        val tall = it.portraitUrl
        if (tall != null && playerFillsWindow(windowWidth)) {
            it.copy(url = tall, fallbackUrl = it.url, portraitUrl = null)
        } else it
    }
    LaunchedEffect(mixLookupSong?.videoId, mixNextClip?.url) {
        val next = mixLookupSong ?: return@LaunchedEffect
        val clip = mixNextClip ?: return@LaunchedEffect
        val held = mixIncoming
        if (held != null && held.videoId == next.videoId && held.clip.url == clip.url) return@LaunchedEffect
        mixIncoming = MixIncomingClip(next.videoId, clip)
    }
    // Diputuskan sekali, saat mix mulai: hanya bila frame awal lagu tujuan sudah siap.
    val mixHoldInMix = remember(mixActive) {
        mixActive && mixHeroEligible && canvasRenderedState.value &&
            mixIncoming?.let { it.ready && it.videoId == mixNextSong?.videoId } == true
    }
    // Setelah lagu pindah: overlay bertahan sampai klip lagu baru tampil.
    val mixHoldPost = mixIncoming?.let { it.videoId == song.videoId && it.used && !it.done } == true
    val canvasMixHold = mixHoldInMix || mixHoldPost
    SideEffect { if (mixHoldInMix) mixIncoming?.used = true }
    val mixOverlayIn = remember { Animatable(0f) }
    val mixOverlayOut = remember { Animatable(1f) }
    LaunchedEffect(mixHoldInMix) {
        if (!mixHoldInMix) return@LaunchedEffect
        mixOverlayOut.snapTo(1f)
        mixOverlayIn.snapTo(0f)
        mixOverlayIn.animateTo(
            1f,
            tween(mixFadeMs.toInt().coerceIn(400, 60_000), easing = LinearEasing),
        )
    }
    LaunchedEffect(mixIncoming, song.videoId) {
        val held = mixIncoming ?: return@LaunchedEffect
        // Lagu pindah tanpa hold (mix biasa / skip): tidak ada overlay yang perlu dilepas.
        if (held.videoId == song.videoId && !held.used) held.done = true
    }
    LaunchedEffect(mixHoldPost, mixIncoming, canvas?.url) {
        val held = mixIncoming ?: return@LaunchedEffect
        if (!mixHoldPost) return@LaunchedEffect
        withTimeoutOrNull(MIX_CANVAS_HANDOFF_WAIT_MS) {
            snapshotFlow { canvasRenderedState.value }.first { it }
        }
        mixOverlayOut.animateTo(0f, tween(MIX_CANVAS_HANDOFF_MS, easing = FastOutSlowInEasing))
        held.done = true
    }
    // Hold aktif: klip lama tetap tampil (dijeda). Selain itu padam ke cover seperti semula.
    val clipFadesOut = mixActive && !canvasMixHold
    val clipMixFade = animateFloatAsState(
        targetValue = if (clipFadesOut) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (clipFadesOut) CLIP_MIX_FADE_OUT_MS else CLIP_MIX_FADE_IN_MS,
            delayMillis = if (clipFadesOut || canvasMixHold) 0 else CLIP_MIX_HOLD_MS,
            easing = FastOutSlowInEasing,
        ),
        label = "clipMixFade",
    )
    // True selagi klip dipadamkan oleh mix/crossfade, dan sampai klip benar-benar
    // kembali penuh. Derived: layar ini hanya recompose saat nilainya berganti.
    val clipDimmed by remember { derivedStateOf { clipMixFade.value < 0.999f } }
    // Gaya backdrop: dua saklar Settings diterjemahkan SEKALI di sini. Di bawah ini jangan
    // membaca saklar mentahnya lagi; pakai [backdropStyle] atau tiga flag turunannya.
    val legacyMeshSwitch by PlayerSettings.legacyMeshGradient.collectAsStateWithLifecycle()
    val appleMusicBlurSwitch by PlayerSettings.appleMusicBlur.collectAsStateWithLifecycle()
    val backdropStyle = PlayerBackdropStyle.resolve(legacyMeshSwitch, appleMusicBlurSwitch)
    // v1.5's backdrop, kept behind a switch — see [PlayerSettings.legacyMeshGradient].
    val legacyMesh = backdropStyle == PlayerBackdropStyle.LEGACY_MESH
    // Apple Music blur: backdrop strip/swirl plus efek drag baru (sambungan blur, fade log, dll).
    val appleDock = backdropStyle == PlayerBackdropStyle.APPLE_MUSIC
    // Koreografi terbang cover dan fade dock gaya Apple hanya untuk lagu ber-canvas.
    // Lagu tanpa canvas memakai gerakan yang sama persis dengan legacy mesh.
    // Rumus koreografi dock Rockly Flow ada di modul privat (lihat AppleMotionEngine).
    // Tanpa modul, semua lagu memakai gerakan legacy mesh.
    val dockMotion = AppleMotionEngines.current
    val appleFlight = appleDock && canvas != null && dockMotion != null
    val swiftMorph = dockMotion?.dockSwiftMorph == true
    // Default: blur cover penuh dan animasi drag lama.
    val defaultBackdrop = backdropStyle == PlayerBackdropStyle.DEFAULT
    // How often a playing clip's colours are re-read for the legacy mesh — see
    // CanvasArtworkPlayer's refreshFrameEveryMs. Null otherwise: the blurred
    // still cover under every other phone player has nothing to re-tint, and
    // each read is a GPU readback.
    // Live blur follows the clip in near real time; "Reduce animation" and
    // "Reduce dynamic blur" fall back to the slow cadence, and the legacy
    // mesh keeps its own (its colours are quantised, not blurred).
    val liveReduceBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liveReduceMotion by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val meshRefreshMs: Long? = when {
        liveReduceMotion -> MESH_REFRESH_MS
        legacyMesh -> LEGACY_MESH_EDGE_REFRESH_MS
        liveReduceBlur -> MESH_REFRESH_MS
        appleDock -> APPLE_MOTION_REFRESH_MS
        else -> LIVE_BLUR_REFRESH_MS
    }
    // Tepi cover menerima setiap frame; palet mesh tetap diperbarui pelan
    // (MESH_REFRESH_MS) karena kuantisasinya mahal.
    val meshFrameClock = remember(canvas?.url) { longArrayOf(0L) }
    val acceptCanvasFrame: (ImageBitmap) -> Unit = accept@{ frame ->
        // Selama mix/crossfade klip lama sudah memudar; frame-nya tidak boleh lagi
        // menimpa blur/tepi bawah yang sedang melebur ke lagu tujuan.
        if (mixing || crossfading || clipDimmed) return@accept
        canvasEdgeFrame = frame
        val nowMs = System.nanoTime() / 1_000_000L
        // canvasFrame dibaca di komposisi, jadi ia hanya ikut pada kadens palet:
        // menulisnya tiap 42 ms membuat seluruh layar ini merekomposisi 24 kali
        // sedetik. Gaya Apple Music blur menghindarinya: strip hanya dibaca di fase gambar.
        // Kadens palet per gaya: legacy mesh pelan, Apple Music di-throttle,
        // default menerima tiap frame.
        val paletteMs = when {
            legacyMesh -> LEGACY_MESH_PALETTE_REFRESH_MS
            appleDock -> LIVE_BLUR_REFRESH_MS
            else -> 0L
        }
        if (canvasFrame == null || nowMs - meshFrameClock[0] >= paletteMs) {
            meshFrameClock[0] = nowMs
            canvasFrame = frame
        }
    }

    // Frame awal klip tujuan diambil jauh sebelum mix mulai (saat mixActive masih false),
    // jadi dulu selalu terbuang. Sekarang disimpan di MixIncomingClip lalu dipakai begitu mix
    // mulai: mesh legacy dan sambungan blur Rockly Flow melebur ke warna klip tujuan sepanjang
    // mix, bukan ke cover lalu melompat ke warna klip setelah mix selesai.
    var mixTargetFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(mixHoldInMix) {
        if (!mixHoldInMix) {
            mixTargetFrame = null
            return@LaunchedEffect
        }
        val held = mixIncoming ?: return@LaunchedEffect
        val first = snapshotFlow { held.frame }.first { it != null } ?: return@LaunchedEffect
        if (isLikelyBlackFrame(first)) return@LaunchedEffect
        mixTargetFrame = first
        if (legacyMesh) canvasFrame = first else canvasEdgeFrame = first
    }

    val scrub = rememberPlayerScrub(song.videoId, position, durationMs)
    // A live station (RadioBrowser.ID_PREFIX) has no length to seek in and no lyrics.
    val liveStream = song.videoId.startsWith("radio:") && !song.videoId.startsWith("radio:ep:")
    val radioEpisode = song.videoId.startsWith("radio:ep:")
    val seekBy: ((Long) -> Unit)? = if (radioEpisode) {
        { delta: Long ->
            if (durationMs > 0) onSeek((position.positionMs + delta).coerceIn(0L, durationMs))
        }
    } else {
        null
    }
    // Read by the scrubber itself — see [PlayerScrubber.shown].
    val shown: () -> Float = { scrub.shown(position.positionMs, durationMs) }
    // Back restarts the track rather than stepping back once it is a few
    // seconds in. Derived, so this scope hears about the playhead once, when
    // it crosses that point, rather than on every tick.
    val pastRestartPoint by remember(position) {
        derivedStateOf { position.positionMs > BACK_RESTARTS_AFTER_MS }
    }
    // The queue lives inside the player, Apple-style, rather than in a sheet.
    // Read once when this expanded-player instance is created. Every change is
    // written below, so reopening the player (and a process restart) returns to
    // the same surface on phones and tablets without making this UI state a
    // continuously collected setting.
    val restoredPlayerScreen = remember { PlayerSettings.lastPlayerScreen.value }
    var queueOpen by remember {
        mutableStateOf(restoredPlayerScreen == LastPlayerScreen.QUEUE)
    }
    var lyricsOpen by remember {
        mutableStateOf(restoredPlayerScreen == LastPlayerScreen.LYRICS)
    }
    // Player yang dibuka langsung ke queue harus sudah di posisi 1 sejak awal,
    // seperti animatedCollapse milik lirik. Kalau mulai dari 0, sleeve (atau klip
    // canvas full-bleed) masih berupa banner/kartu dan baru menyusut ke header
    // saat cover sedang terbang dari mini player, sehingga terbangnya tidak mulus.
    val queueSlide = remember {
        mutableFloatStateOf(if (restoredPlayerScreen == LastPlayerScreen.QUEUE) 1f else 0f)
    }
    // Expensive, song-scoped preparation is deliberately staggered. The small
    // backdrop decode runs after the track hand-off has settled; lyrics and
    // queue are then composed offscreen on separate beats rather than all three
    // competing with the song change. Opening a panel early bypasses its wait.
    var playerPrewarmStage by remember(song.videoId) { mutableIntStateOf(0) }
    LaunchedEffect(song.videoId) {
        delay(600)
        playerPrewarmStage = 1 // 128px backdrop decode + CPU blur
        delay(650)
        playerPrewarmStage = 2 // lyrics layout
        delay(650)
        playerPrewarmStage = 3 // queue layout and initial scroll
    }
    // Whether the lyrics or queue list is actively mid-scroll. The player's own
    // swipe gestures — skip-by-drag and the dismiss band — are suppressed for
    // as long as either is true, so a scroll that grazes past a list's edge
    // can never be misread as a drag meant for the player underneath it. Reset
    // whenever the owning panel closes, since a list scrolled mid-transition
    // out never gets a matching "stopped scrolling" event of its own.
    var lyricsScrolling by remember { mutableStateOf(false) }
    var queueScrolling by remember { mutableStateOf(false) }
    LaunchedEffect(lyricsOpen) { if (!lyricsOpen) lyricsScrolling = false }
    LaunchedEffect(queueOpen) { if (!queueOpen) queueScrolling = false }
    val panelScrolling = lyricsScrolling || queueScrolling
    var lyricsControlsOpen by remember {
        mutableStateOf(restoredPlayerScreen == LastPlayerScreen.LYRICS)
    }
    var queueControlsOpen by remember { mutableStateOf(true) }
    // Peralihan Queue <-> Lirik: panel yang keluar tetap dikomposisi dan
    // memudar selama [paneSwap] berjalan 0 -> 1, sementara panel yang masuk
    // memudar naik dengan geser dan skala tipis. Nilainya 1 saat diam, jadi
    // buka/tutup biasa dari layar utama tidak berubah sama sekali.
    var leavingQueue by remember { mutableStateOf(false) }
    var leavingLyrics by remember { mutableStateOf(false) }
    val lyricsHold = remember { LyricsHold(song.videoId) }
    var lyricsExit by remember { mutableStateOf<LyricsExit?>(null) }
    val paneSwap = remember { mutableFloatStateOf(1f) }
    var paneSwapTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(paneSwapTick) {
        if (paneSwapTick == 0) return@LaunchedEffect
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
        ) { value, _ -> paneSwap.floatValue = value }
        leavingQueue = false
        leavingLyrics = false
        lyricsExit = null
    }
    // Shared with Spotify's title placement below. The deck and credits must
    // read one clock: the weighted region changes size as this value moves, so
    // independently animating the title towards that moving target makes it
    // trail behind and overlap the deck on the way back in.
    val playerDeckReveal = remember { Animatable(1f) }
    val playerDeckSettledOpen by remember(playerDeckReveal) {
        derivedStateOf { playerDeckReveal.value >= 0.999f }
    }
    LaunchedEffect(lyricsOpen, queueOpen) {
        PlayerSettings.setLastPlayerScreen(
            when {
                lyricsOpen -> LastPlayerScreen.LYRICS
                queueOpen -> LastPlayerScreen.QUEUE
                else -> LastPlayerScreen.MAIN
            },
        )
        // A fresh visit always starts with the half player present. Scrolling
        // the queue can then dismiss it without this effect firing again.
        if (queueOpen) queueControlsOpen = true
    }
    // Change the panel and its controls in the same snapshot. Driving the
    // controls from a LaunchedEffect left one composed frame where lyrics were
    // open but the half-player was not, so every trip into lyrics briefly
    // started an exit animation and reversed it on the following frame.
    val openLyrics: () -> Unit = openLyrics@{
        if (liveStream) return@openLyrics
        // Dari queue yang sudah terbuka penuh: crossfade, bukan tukar mendadak.
        if (queueOpen && queueSlide.floatValue >= 0.99f) {
            paneSwap.floatValue = 0f
            leavingQueue = true
            leavingLyrics = false
            paneSwapTick++
        }
        lyricsControlsOpen = true
        lyricsOpen = true
        queueOpen = false
    }
    val closeLyrics: () -> Unit = {
        lyricsControlsOpen = false
        lyricsOpen = false
    }
    val toggleLyrics: () -> Unit = {
        if (lyricsOpen) closeLyrics() else openLyrics()
    }
    // Live radio has no lyrics: close the page if it was open when the station started.
    LaunchedEffect(liveStream) {
        if (liveStream && lyricsOpen) closeLyrics()
    }
    val toggleQueue: () -> Unit = {
        val opening = !queueOpen
        if (opening && lyricsOpen) {
            queueSlide.floatValue = 1f
            // Dari lirik: crossfade ke queue.
            paneSwap.floatValue = 0f
            leavingLyrics = true
            leavingQueue = false
            paneSwapTick++
        }
        // With the queue rather than after it, for the reason [openLyrics]
        // gives: left to the effect above, it was a second recomposition of
        // the whole player on the sleeve's first frame of moving.
        if (opening) queueControlsOpen = true
        queueOpen = opening
        if (opening) closeLyrics()
    }
    val lyricsLoadingLines = stringArrayResource(Res.array.lyrics_loading_lines)
    val lyricsLoadingText = remember(lyricsLoadingLines.size) { lyricsLoadingLines.random() }
    val lyricsTranslation = rememberLyricsTranslation(
        trackId = song.videoId,
        lyrics = lyrics,
        lyricsSource = lyricsSource,
        lyricsUnavailable = lyricsUnavailable,
        loadingText = lyricsLoadingText,
        haptics = haptics,
    )
    // The drawer holding the finished card, set the moment Share is confirmed.
    // Nothing is drawn here: the picture is a bitmap and a canvas, which is the
    // phone's to make, so the request is handed down and the sheet comes back
    // through [PlayerHost.LyricsShareSheet].
    var lyricsShare by remember { mutableStateOf<LyricsShareRequest?>(null) }
    // Whether anything is up over the player: a drawer, a popup, the ⋯ menu.
    // A canvas holds still under them, as it does for the lyrics and the
    // queue — each blurs a still of the player, and a clip playing on behind
    // it is decoding and compositing for nothing anyone can see.
    //
    // Derived, and read only where it is used: read here, opening any of them
    // re-ran this whole screen on the frame it starts to animate in.
    val currentMenuOpen by rememberUpdatedState(menuOpen)
    val currentLyricsOffsetOpen by rememberUpdatedState(lyricsOffsetOpen)
    val overlayOpen = remember {
        derivedStateOf {
            currentMenuOpen() || showAudioPipeline || showCast || showAudioOutput || showVideoQuality ||
                qualityDetail.open ||
                showLyricsProviders || showListenTogetherMembers || lyricsShare != null || currentLyricsOffsetOpen ||
                PlayerSongInfoRequest.target.value != null
        }
    }
    val lyricsShareEnabled = lyricsShareAvailable
    val lyricPicker = rememberLyricsPicker(
        song = song,
        lines = lyrics,
        subLines = lyricsTranslation.subLines,
        artworkUrl = remoteArt,
        haptics = haptics,
        onCard = { lyricsShare = it },
    )
    // Ganti lagu saat panel lirik terbuka mengembalikan pemain ke Now Playing:
    // cover, judul, dan artis lagu baru tampil lebih dulu, sedangkan lirik
    // dimuat di belakang layar oleh loadLyrics (yang sudah membatalkan job dan
    // mengabaikan hasil lagu lama lewat generation, serta memakai cache disk).
    // Dipicu oleh videoId, jadi next, previous, queue, playlist, otomatis, dan
    // Auto Mix semuanya lewat jalur yang sama. Panel memudar lewat crossfade
    // [paneSwap] milik Queue <-> Lirik dengan isi lagu lama ditahan, supaya
    // tidak sempat berkedip menjadi skeleton lagu baru.
    SideEffect {
        if (lyricsHold.trackId == song.videoId) {
            if (!lyrics.isNullOrEmpty()) lyricsHold.lines = lyrics
            lyricsHold.subLines = lyricsTranslation.subLines
            lyricsHold.looking = !lyricsUnavailable
        }
    }
    LaunchedEffect(song.videoId) {
        val previousId = lyricsHold.trackId
        if (previousId == song.videoId) return@LaunchedEffect
        // Layout landscape menaruh lirik di samping pemain, jadi tidak ada
        // layar yang perlu dikembalikan.
        if (lyricsOpen && !landscapePlayerAvailable(windowWidth, windowHeight)) {
            lyricsExit = LyricsExit(
                previousId, lyricsHold.lines, lyricsHold.subLines, lyricsHold.looking,
            )
            paneSwap.floatValue = 0f
            leavingLyrics = true
            leavingQueue = false
            paneSwapTick++
            closeLyrics()
        }
        lyricsHold.trackId = song.videoId
        lyricsHold.lines = emptyList()
        lyricsHold.subLines = null
        lyricsHold.looking = true
    }
    // A brief, non-modal confirmation that the three-dot menu now contains a
    // way back to the original YouTube rendition. The control keeps its usual
    // action — opening the menu — so the cue teaches rather than surprises.
    var showRevertCue by remember(song.videoId) { mutableStateOf(false) }
    LaunchedEffect(song.videoId, qualityUpgraded) {
        if (!qualityUpgraded) {
            showRevertCue = false
            return@LaunchedEffect
        }
        showRevertCue = true
        delay(REVERT_CUE_MS)
        showRevertCue = false
    }

    // Lyrics are meant to be read continuously, so hold off the device's normal
    // screen timeout — but only while the panel is actually up. Closing it hands
    // the screen back, and the system starts its own timeout from that moment
    // rather than from whenever the panel was opened.
    //
    // Keyed to [lyricsOpen] rather than written from a SideEffect on every
    // recomposition: this is a piece of state on the window, not a per-frame
    // value, and the panel now outlives a track change (see above), so there is
    // no longer a whole-player recomposition standing behind it as a backstop.
    // The setting alone decides: off means the device timeout applies, lyrics included.
    val keepScreenOn by PlayerSettings.keepScreenOn.collectAsStateWithLifecycle()
    KeepScreenOn(enabled = keepScreenOn)

    // Back out of the lyrics panel to the player, and only from the player
    // itself out to the mini player.
    //
    // See [PlayerBackHandler] for why this needs more than a BackHandler.
    // Controls being visible must not insert an extra navigation level. Back
    // always leaves lyrics in one step, whether it starts over the lyrics list
    // or over the half-player at the bottom.
    PlayerBackHandler(enabled = lyricsOpen, onBack = closeLyrics)

    // Back out of the queue to the player.
    PlayerBackHandler(enabled = queueOpen) { queueOpen = false }

    // Registered ahead of the pipeline dialog's own handler below: the
    // pipeline is now only ever opened from the row at the bottom of this
    // drawer, so it is always the topmost of the two when both are up, and
    // back has to close it first rather than taking the drawer out from
    // under it.
    PlayerBackHandler(enabled = showAudioOutput) { showAudioOutput = false }

    PlayerBackHandler(enabled = showVideoQuality) { showVideoQuality = false }

    PlayerBackHandler(enabled = showLyricsProviders) { showLyricsProviders = false }

    PlayerBackHandler(enabled = showListenTogetherMembers) { showListenTogetherMembers = false }

    PlayerBackHandler(enabled = showAudioPipeline) { showAudioPipeline = false }

    PlayerBackHandler(enabled = showCast) { showCast = false }

    PlayerBackHandler(enabled = lyricsOffsetOpen, onBack = onDismissLyricsOffset)

    // Both of these sit ahead of [lyricsOpen]'s own handler — see the note on
    // the queue above — because both are drawn *over* the panel rather than
    // instead of it: back should take away whichever of them is up and leave the
    // lyrics underneath exactly where the reader left them.
    PlayerBackHandler(enabled = lyricsShare != null) { lyricsShare = null }

    // Backing out of a pick drops the pick, not the panel: somebody who changed
    // their mind lands on the same verses they started from rather than having
    // to open the whole panel again.
    PlayerBackHandler(enabled = lyricPicker.picking) { lyricPicker.cancel() }

    // 0 = full sleeve, 1 = queue. Everything that moves reads off this.
    //
    // Plain state driven by an animation rather than [animateFloatAsState],
    // because it has two drivers and only one of them is an animation: the
    // toggle at the foot of the player, which travels end to end, and a finger
    // dragging the sleeve upward, which sets it outright. An animation keyed on
    // [queueOpen] cannot be pushed around mid-flight by a drag — and a drag that
    // could only move the *target* would have nothing to show for itself until
    // it was released, then jump from wherever the animation had got to.
    //
    // Read only inside layout and draw lambdas and the thresholds below, never
    // as a value here — see [p].
    // Whether a finger is on the sleeve right now. Parks the settle below rather
    // than leaving the two to write the same value on alternate frames.
    var queueDragging by remember { mutableStateOf(false) }
    // Bumped when a drag hands the value back, so the settle runs again even
    // though [queueOpen] may not have moved: a swipe that gave up short of
    // [QUEUE_CARRY_FRACTION] has to fall back to 0 just as surely as one that
    // carried has to finish reaching 1.
    var queueReleased by remember { mutableIntStateOf(0) }
    var queueReleaseAlpha by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(queueOpen, queueDragging, queueReleased) {
        if (queueDragging) return@LaunchedEffect
        if (!queueOpen) queueReleaseAlpha = 1f
        val target = if (queueOpen) 1f else 0f
        val from = queueSlide.floatValue
        if (from == target) return@LaunchedEffect
        animate(
            initialValue = from,
            targetValue = target,
            animationSpec = tween(
                durationMillis = (QUEUE_TRAVEL_MS * abs(target - from)).roundToInt(),
                easing = FastOutSlowInEasing,
            ),
        ) { value, _ -> queueSlide.floatValue = value }
    }

    // Horizontal fling anywhere on the player skips tracks; the artwork
    // follows the finger so the gesture has something to hold on to.
    val swipeThreshold = with(density) { 72.dp.toPx() }
    // Where the finger has dragged the sleeve to, and the sleeve springing
    // after it. What animateFloatAsState does inside — a conflated channel of
    // targets, each chased from the current velocity — but fed straight from
    // the gesture: as state read here, every pointer move recomposed the whole
    // player just to hand the spring a new target, when the only readers are
    // draw-phase layers.
    val swipeSettle = remember { Animatable(0f) }
    val swipeTargets = remember { Channel<Float>(Channel.CONFLATED) }
    LaunchedEffect(swipeTargets) {
        for (target in swipeTargets) {
            val newest = swipeTargets.tryReceive().getOrNull() ?: target
            launch {
                if (newest != swipeSettle.targetValue) {
                    swipeSettle.animateTo(newest, spring(stiffness = Spring.StiffnessMediumLow))
                }
            }
        }
    }
    val setSwipeOffset: (Float) -> Unit = { swipeTargets.trySend(it) }
    // The skip hint under the sleeve only needs composing while there is a
    // drag to hint at, and which way it points; its fade is drawn, not composed.
    val swipeHintShown by remember(swipeThreshold) {
        derivedStateOf { abs(swipeSettle.value) / swipeThreshold > 0.01f }
    }
    // A leftward drag (negative offset) is the one that skips forward.
    val swipeHintNext by remember { derivedStateOf { swipeSettle.value < 0f } }

    // The sleeve shrinks back while paused.
    val artScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.86f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "artScale",
    )

    val volume = rememberPlayerVolume()
    // Present when you arrive, out of the way once you are actually reading.
    //
    // The panel opens with the player under it so the scrubber and transport
    // are there to be reached, and this is the other half of that bargain: left
    // alone for [LYRICS_CONTROLS_IDLE_MS] it stands down and gives the words the
    // whole screen. Scrolling up brings it back and restarts the wait, since
    // that write to [lyricsControlsOpen] re-keys this effect.
    //
    // Never while a finger is on the scrubber or the volume bar: those are the
    // two controls that are *being used* while nothing else on screen moves,
    // and timing out underneath them would take the thing away mid-gesture.
    LaunchedEffect(lyricsOpen, lyricsControlsOpen, scrub.scrubbing, volume.dragging) {
        if (lyricsOpen && lyricsControlsOpen && !scrub.scrubbing && !volume.dragging) {
            delay(LYRICS_CONTROLS_IDLE_MS)
            lyricsControlsOpen = false
        }
    }
    // How collapsed the sleeve is, whichever surface asked for it — one 420ms
    // ease for the queue and the lyrics both.
    val animatedCollapse = animateFloatAsState(
        targetValue = if (lyricsOpen || queueOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "sleeveCollapse",
    )
    // A queue tap/drag already owns a 420ms progress value. Reusing it avoids
    // driving this large layout from two independent animations on every frame.
    // Lyrics retain the ordinary collapse animation; switching queue -> lyrics
    // stays at one because its target never changed.
    //
    // A function rather than a value. It moves on every frame of a 420ms
    // collapse and of a finger dragging the queue, and read here as a value it
    // recomposed this whole function on each of those frames — the sleeve, the
    // credits, both panels and the controls, just to move a few of them. Layout
    // and draw lambdas call it where they place or paint; composition only asks
    // the thresholds below, each of which changes once per collapse.
    val p: () -> Float = {
        val queueOwnsCollapse = !lyricsOpen &&
            (queueOpen || queueDragging || queueSlide.floatValue > 0.001f)
        if (queueOwnsCollapse) queueSlide.floatValue else animatedCollapse.value
    }
    val collapseStarted by remember { derivedStateOf { p() > 0f } }
    val collapseAtRest by remember { derivedStateOf { p() == 0f } }
    val collapsePastSettling by remember { derivedStateOf { p() >= 0.01f } }
    val collapsePastHalf by remember { derivedStateOf { p() >= 0.5f } }
    val collapseAlmostDone by remember { derivedStateOf { p() >= 0.999f } }
    val collapseDone by remember { derivedStateOf { p() >= 1f } }
    val queueShowing by remember { derivedStateOf { queueSlide.floatValue > 0.01f } }

    // Whether the sleeve has finished getting out of the way, and how far the
    // panel that replaces it has faded up since.
    //
    // The lyric sheet and the queue list are the two most expensive things this
    // screen can compose — measuring every line of a song, or building a lazy
    // list with drag-reorder state per row — and both used to be composed on
    // the frame the panel was asked for, which is the frame the 420ms collapse
    // above starts on. That put the single heaviest composition of the whole
    // screen directly on top of the one animation the eye is following, and it
    // read as the open stuttering.
    //
    // Held back until [p] has actually arrived, the expensive frame lands while
    // nothing is moving, where a dropped frame costs nothing to look at, and
    // the panel then fades up on its own short curve. The open is a little
    // longer end to end and visibly smoother for it.
    //
    // Declared out here rather than beside either panel on purpose: an
    // [animateFloatAsState] created at the moment its target becomes true is
    // created *at* that target and has nothing left to animate. Living above
    // both panels, this one is already at 0 when they mount.
    //
    // Followed off the snapshot rather than handed a target in composition:
    // read here, [collapseDone] recomposed this whole screen on the first frame
    // of every close — a sleeve already moving, and the heaviest pass this
    // player has, landing on its second frame.
    // Flamingo-style: the panel fades up together with the sleeve flight
    // (same start, ~same length) instead of waiting for [collapseDone].
    val panelFade = remember {
        Animatable(
            if (Snapshot.withoutReadObservation { lyricsOpen || queueOpen || queueDragging }) 1f else 0f,
        )
    }
    LaunchedEffect(Unit) {
        snapshotFlow { lyricsOpen || queueOpen || queueDragging }.collectLatest { wanted ->
            panelFade.animateTo(
                if (wanted) 1f else 0f,
                tween(durationMillis = 320, easing = FastOutSlowInEasing),
            )
        }
    }
    val lyricAnim = remember { Animatable(0f) }
    val queueAnim = remember { Animatable(0f) }
    LaunchedEffect(lyricsOpen) {
        lyricAnim.animateTo(
            if (lyricsOpen) 1f else 0f,
            spring(dampingRatio = 1.2f, stiffness = 800f, visibilityThreshold = 0.001f),
        )
    }
    LaunchedEffect(queueOpen) {
        queueAnim.animateTo(
            if (queueOpen) 1f else 0f,
            spring(dampingRatio = 1.2f, stiffness = 800f, visibilityThreshold = 0.001f),
        )
    }
    val fullBleedSetting by PlayerSettings.fullBleedArtwork.collectAsStateWithLifecycle()
    // Full-bleed hanya diblokir saat klip video benar-benar tampil di tempat
    // cover (videoMode). Lagu video dengan cover diam (still video covers) atau
    // tanpa dukungan video kini ikut pengaturan full-bleed seperti lagu biasa.
    val fullBleedArt = fullBleedSetting && !(videoMode && canvas == null)
    SideEffect { CanvasFadeTuning.fullBleed.value = fullBleedArt }
    // Canvas Zenith punya set setelan fade dan kontrol sendiri.
    SideEffect {
        CanvasFadeTuning.selectCanvas(
            key = when (canvas?.source) {
                null -> "STATIC"
                CanvasSource.ZENITH, CanvasSource.VIVI -> "ZENITH"
                CanvasSource.APPLE -> "APPLE"
                else -> "OTHER"
            },
            zenithOn = canvas?.source == CanvasSource.ZENITH || canvas?.source == CanvasSource.VIVI,
        )
    }
    SideEffect { CanvasFadeTuning.appleClip.value = canvas?.source == CanvasSource.APPLE }
    SideEffect {
        CanvasFadeTuning.sourceLabel.value = canvas?.let {
            "${it.source.name} · ${it.url.substringAfter("://").substringBefore('/')}"
        } ?: "tidak ada klip"
        CanvasFadeTuning.sourceDetail.value = canvas?.let(CanvasFadeTuning::describeClip) ?: ""
    }
    // Full-bleed is a phone idiom. What the width has to rule out is a player
    // running a foot wider than the column of controls under it — edge to edge
    // meaning "a picture, and separately some controls" rather than "the
    // artwork *is* the player".
    //
    // One question for the still cover and the clip both, rather than two that
    // could disagree — and they did, twice over. Dissolving a TextureView's
    // bottom edge needs a RenderEffect, so below API 31 the clip was held in its
    // sleeve while the cover behind it went edge to edge, and the artwork
    // changed shape the moment a clip arrived. In the other direction the clip
    // ignored [fullBleedArt] entirely, so turning the setting off still left a
    // clip running the full screen. CanvasArtworkPlayer masks itself on every
    // API level now, and both layers answer to this.
    val spotifyCanvasOnPhone = canvas?.source == CanvasSource.SPOTIFY &&
        playerFillsWindow(windowWidth)
    // Spotify Canvas is the player background on a phone, independent of the
    // still-art full-bleed preference. Other providers and static artwork keep
    // answering to that preference exactly as before.
    // A music video sits in the card's place at its own 16:9, never full bleed.
    // Canvas aktif (sumber apa pun) = cover full screen di ponsel, walau
    // pengaturan full-bleed dimatikan. Tanpa canvas, tetap ikut pengaturan.
    val canvasHero = canvas != null && playerFillsWindow(windowWidth)
    val heroMode = !videoMode && (
        spotifyCanvasOnPhone ||
            canvasHero ||
            (fullBleedArt && playerFillsWindow(windowWidth))
        )

    // Whether there's a still image to blow out — a placeholder tile is a card
    // or it is nothing, and going full-bleed with one would just tint the top
    // third of the screen.
    //
    // Keyed on the artwork rather than on the track, because that is what it
    // actually describes and because only Coil can set it back to true. Two
    // tracks off one album share a cover, so skipping between them leaves the
    // request below byte-identical: the painter keeps the Success it already
    // had and never re-emits, so the `onState` that is the sole writer here
    // never fires again. Keyed on the cover there is nothing to reset: the
    // bitmap really is still loaded, so the state stays true.
    // Selama mix/crossfade, sleeve sudah menuju cover lagu tujuan (bukan menunggu
    // lagu berganti), sehingga transisi cover mulai bersamaan dengan teks mixing.
    val mixIncomingArt by PlayerSettings.mixIncomingArtworkUrl.collectAsStateWithLifecycle()
    val art = rememberPlayerArtwork(mixIncomingArt ?: remoteArt)
    PrefetchNeighbourArtwork(queue, queueIndex)
    // clipShowing: lagu yang sedang tampil punya clip animasi yang benar-benar
    // terlihat (bukan sedang dipadamkan oleh mix). Kalau begitu dan lagu diganti
    // manual (next/prev), tidak ada dissolve lewat thumbnail: langsung ke cover
    // lagu berikutnya.
    val dissolve = rememberArtworkDissolve(
        art = art,
        mixing = mixing || crossfading,
        clipShowing = canvas != null && canvasRendered && !mixing && !crossfading,
        queueIndex = queueIndex,
        skipFadeMs = skipCrossfadeMs,
        mixFadeMs = mixFadeMs,
    )
    // Pegangan yang diisi clip canvas dengan pembaca frame hidupnya. Frame itu
    // diambil sesaat sebelum skip, lalu sleeve menganimasikannya keluar menuju
    // cover lagu berikutnya — lihat [ArtworkDissolve.frame].
    val canvasFrameGrab = remember { CanvasFrameGrab() }
    // Pegangan terpisah untuk Spotify Canvas layar penuh: frame-nya tidak
    // dianimasikan di sleeve, tapi di lapisan setinggi layar.
    val fullFrameGrab = remember { CanvasFrameGrab() }
    // Frame terakhir klip saat lirik/queue dibuka. Hanya jadi sumber warna mesh
    // legacy di belakang panel; klip sendiri sudah berhenti pada frame itu.
    var canvasPanelFrame by remember(canvas?.url) { mutableStateOf<ImageBitmap?>(null) }
    // Ikut queueDragging: saat antrean masih ditarik jari, panel belum "open",
    // tapi alas blur frame beku sudah harus ada di bawah klip yang memudar.
    LaunchedEffect(lyricsOpen || queueOpen || queueDragging, canvas?.url) {
        if (!(lyricsOpen || queueOpen || queueDragging)) return@LaunchedEffect
        // Ambil frame terakhir klip langsung saat panel dibuka. Bila pembaca belum
        // siap, mengembalikan null, atau yang terbaca masih frame hitam (surface baru
        // dibuat ulang), coba lagi di frame berikutnya, bukan menyerah dan membiarkan
        // klip tampil tajam tanpa blur. Frame hitam dipakai hanya bila semua percobaan
        // gagal, supaya canvas yang memang gelap tetap mendapat blur.
        var fallback: ImageBitmap? = null
        var attempt = 0
        while (attempt < PANEL_FRAME_GRAB_ATTEMPTS) {
            val grabbed = fullFrameGrab.grab?.invoke() ?: canvasFrameGrab.grab?.invoke()
            if (grabbed != null) {
                if (!isLikelyBlackFrame(grabbed)) {
                    canvasPanelFrame = grabbed
                    return@LaunchedEffect
                }
                fallback = grabbed
            }
            attempt++
            androidx.compose.runtime.withFrameNanos { }
        }
        if (fallback != null) canvasPanelFrame = fallback
    }
    // Frame beku dibuang saat player diam tanpa panel, supaya buka panel/geser
    // antrean berikutnya tidak memakai frame basi dari sesi sebelumnya.
    LaunchedEffect(collapseAtRest, lyricsOpen, queueOpen, queueDragging) {
        if (collapseAtRest && !lyricsOpen && !queueOpen && !queueDragging) canvasPanelFrame = null
    }
    // Bentuk klip hero yang sedang tampil; diisi tiap komposisi di bawah (setelah
    // clipFadeFraction), dibaca saat skip menahan frame-nya.
    val heroClipGeometry = remember { HeroClipGeometry() }
    val grabClipFrame: () -> Unit = {
        val panelsUp = lyricsOpen || queueOpen
        // Klip hero (Apple dsb.): frame ditahan di lapisan seukuran player, lapisan yang
        // sama dengan tempat klipnya, jadi posisi dan ukurannya persis sama. Di kotak
        // sleeve ia di-crop atau meloncat ukuran saat klip dilepas.
        // Landscape tidak punya banner hero; sleeve-nya tetap tampil walau panel terbuka.
        val inLandscape = landscapePlayerAvailable(windowWidth, windowHeight)
        val heroGrab = if (inLandscape || panelsUp || !heroMode) null else canvasFrameGrab.grab?.invoke()
        dissolve.holdFrame(
            if (!inLandscape && (panelsUp || heroMode)) null else canvasFrameGrab.grab?.invoke(),
        )
        if (heroGrab != null) {
            dissolve.holdFullFrame(
                heroGrab,
                false,
                HeldClipFrame(
                    heroClipGeometry.portrait,
                    heroClipGeometry.bannerHeightPx,
                    heroClipGeometry.fade,
                ),
            )
        } else {
            dissolve.holdFullFrame(
                if (panelsUp) null else fullFrameGrab.grab?.invoke(),
                spotifyCanvasControlsOpen,
            )
        }
    }
    // Lagu baru masuk: frame layar penuh yang tadi ditahan memudar (blur + zoom)
    // menuju layar lagu berikutnya.
    // Di komposisi lagu baru, bukan di efek: frame yang ditahan sudah menutup di frame
    // pertama lagu itu, tepat saat klip lama dilepas.
    remember(song.videoId) { dissolve.showHeldFullFrame() }
    val artNow by rememberUpdatedState(art)
    val canvasRenderedNow by rememberUpdatedState(canvasRenderedState)
    LaunchedEffect(song.videoId) {
        dissolve.runFullTransition {
            // Beri waktu clip lama dilepas, lalu tunggu cover atau frame pertama
            // canvas lagu baru siap. Dibatasi, supaya tidak menahan layar terlalu lama.
            delay(250L)
            withTimeoutOrNull(2_000L) {
                snapshotFlow { artNow.loaded || canvasRenderedNow.value }.first { it }
            }
        }
    }
    val skipNext: () -> Unit = {
        com.music.zenith.ui.components.TrackFlow.hint(true)
        grabClipFrame()
        onNext()
    }
    val skipPrevious: () -> Unit = {
        com.music.zenith.ui.components.TrackFlow.hint(false)
        grabClipFrame()
        onPrevious()
    }
    // Sticky, unlike [PlayerArtwork.loaded]: the banner is the shape of the player rather
    // than a property of the track in it. Waiting on each new cover would
    // collapse the banner into a card and blow it back out on every skip —
    // twice the length of the whole screen's worth of movement for a change the
    // artwork itself already announces. The frame stays; the cover arrives in
    // it, fading in as Coil fades in everywhere else.
    //
    // Latched off the clip as well as the still art, for a cover that never
    // arrives at all and leaves the banner standing on the clip alone: the clip
    // gives its frame up and takes it back every time the app leaves the screen,
    // and a banner that answered only to that would collapse behind the user's
    // back and blow itself out again in front of them on the way in.
    //
    // Carried across opens too — see [lastHeroSettled]. Settling afresh on
    // every open would be the card visibly growing into the banner each time.
    var heroSettled by remember { mutableStateOf(lastHeroSettled) }
    // Listened for rather than keyed on. As keys, a clip's first frame — which
    // can land in the middle of the sleeve coming back out of a panel —
    // recomposed this whole screen to run a block that, every time after the
    // first, had nothing left to do.
    LaunchedEffect(art, canvasRenderedState) {
        if (heroSettled) return@LaunchedEffect
        snapshotFlow { art.loaded || canvasRenderedState.value }.first { it }
        heroSettled = true
        lastHeroSettled = true
    }
    // The clip that gets the banner, if any. Hoisted because the sleeve keys
    // its opacity on exactly what is mounted here: both are decided in the same
    // composition pass, so the still art is whole again in the very frame the
    // clip goes, rather than a frame later with no artwork anywhere.
    val heroClip = canvas?.takeIf { heroMode && !collapsePastHalf }
    val spotifyCanvasFullscreen = spotifyCanvasOnPhone &&
        heroClip?.source == CanvasSource.SPOTIFY
    val spotifyCanvasPresentation = spotifyCanvasFullscreen && canvasRendered
    // Read by the sleeve's drag handler without being one of its keys: the canvas
    // flipping rendered/unrendered mid-drag must not restart that handler.
    val spotifyCanvasPresentationNow by rememberUpdatedState(spotifyCanvasPresentation)

    // The clip's player, which outlives [heroClip] by the second half of a
    // collapse: mounted from the moment the player is asked back, and let go
    // of once the sleeve has settled into the header. Faded out by the half
    // either way (see its `presentationAlpha`), so nothing on screen tells
    // the two apart — but tearing a decoder and its TextureView down at the
    // half, and building them again there on the way back, blocked the main
    // thread in the middle of the one movement the eye was following. At rest
    // it costs a frame nobody is watching; on the way back it rides the
    // composition the tap already pays for.
    //
    // Everything it is handed is worked out for this clip rather than read off
    // [heroClip], which has gone by the time it is still lingering: re-read
    // off that, its last few frames would resize the view and rebuild its
    // fade for a picture nobody can see.
    // A full-screen Spotify Canvas that stays up, blurred live, behind the lyrics
    // and queue. Only where it can be drawn (Android 12+, dynamic blur not reduced).
    val canvasLiveBlur by PlayerSettings.canvasLiveBlurPanels.collectAsStateWithLifecycle()
    val panelDefaultBackdrop by PlayerSettings.canvasPanelDefaultBackdrop.collectAsStateWithLifecycle()
    val liveBlurReduced by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    // Frost host is null when dynamic blur is reduced or the platform cannot blur live (below Android 12).
    val frost = if (liveBlurReduced) null else PlayerPlatform.host.rememberPlayerFrost()
    // Setting on: the clip keeps playing, blurred live. Off: static blur of its last frame.
    val liveCanvasPanels = canvasLiveBlur && frost != null
    // While a panel is up the clip, whatever its shape, covers the whole player.
    val clipFillsPanels = liveCanvasPanels && (lyricsOpen || queueOpen)
    // Spotify layar penuh tidak dilepas saat panel terbuka, juga ketika live blur off:
    // klip tetap ter-mount, dijeda dan tak terlihat (presentationAlpha 0). Dilepas, ia
    // dibangun ulang dari nol saat kembali ke player utama, dan selama decoder serta
    // frame pertamanya belum siap yang tampil adalah cover statis.
    val keepSpotifyClip = spotifyCanvasOnPhone && canvas?.source == CanvasSource.SPOTIFY
    val heroClipMounted = canvas?.takeIf {
        heroMode && (!(lyricsOpen || queueOpen) || !collapseDone || liveCanvasPanels || keepSpotifyClip)
    }
    val clipFullscreen = spotifyCanvasOnPhone &&
        heroClipMounted?.source == CanvasSource.SPOTIFY
    // A full-screen Spotify clip stays on screen, blurred live, for the whole of a
    // panel's opening and closing; its cover only fades in at the header and out
    // again as the panel leaves.
    val clipHeldForPanels = heroClipMounted != null && liveCanvasPanels && collapseStarted
    val clipPortrait = !clipFullscreen &&
        heroClipMounted != null && canvasAspect > 0f && canvasAspect < 1f
    // Klip hero non-portrait yang tumbuh mulus dari banner ke layar penuh (dan kembali)
    // mengikuti progres collapse, bukan berpindah bentuk dalam satu frame.
    val growBox = liveCanvasPanels && !clipFullscreen && !clipPortrait && heroClipMounted != null

    // Lagu hampir habis. Derived: layar ini hanya recompose saat nilainya
    // berganti, bukan tiap tick posisi.
    val endingSoon by remember(durationMs) {
        derivedStateOf {
            durationMs > 0L && durationMs - position.positionMs <= SPOTIFY_CANVAS_END_REVEAL_MS
        }
    }
    // Pergantian lagu sedang atau akan terjadi: mix Automix, crossfade biasa
    // (yang sengaja tidak menyalakan smartMixInProgress), atau akhir lagu.
    // Selama itu kontrol dipaksa muncul, tidak bisa disembunyikan, dan timer
    // auto-hide tidak berjalan.
    val transitionHold = mixing || crossfading || endingSoon
    // The setting defaults on, restoring the five-second stand-down, but the
    // listener can keep the deck open indefinitely from Spotify integration.
    // Pausing or interacting with a continuous control suspends the countdown;
    // it starts fresh once playback/interaction resumes.
    LaunchedEffect(
        spotifyCanvasPresentation,
        spotifyCanvasControlsOpen,
        spotifyCanvasAutoHide,
        isPlaying,
        scrub.scrubbing,
        volume.dragging,
        lyricsOpen,
        queueOpen,
        queueDragging,
        transitionHold,
    ) {
        // Not while a finger is pulling the queue in: the deck leaving mid-drag
        // changes the height the whole layout is measured against, and the
        // sleeve and queue jump with it.
        if (!spotifyCanvasPresentation || !spotifyCanvasControlsOpen ||
            !spotifyCanvasAutoHide || !isPlaying || scrub.scrubbing || volume.dragging ||
            lyricsOpen || queueOpen || queueDragging || transitionHold
        ) return@LaunchedEffect
        delay(SPOTIFY_CANVAS_CONTROLS_IDLE_MS)
        spotifyCanvasControlsOpen = false
    }

    // Returning from a subview, or regaining the TextureView after backgrounding,
    // is a fresh visit, so show the deck again before any optional countdown.
    // Menutup lirik/antrean di atas Spotify Canvas layar penuh: dek kaca bawah ikut
    // masuk sejak awal gerakan kembali, bukan baru setelah setengah jalan, supaya blur
    // bawah tidak putus antara blur penuh panel dan dek.
    val deckReturning = clipFullscreen && canvasRendered && !lyricsOpen && !queueOpen &&
        !queueDragging && collapseStarted
    LaunchedEffect(spotifyCanvasPresentation, deckReturning, lyricsOpen, queueOpen) {
        if ((spotifyCanvasPresentation || deckReturning) && !lyricsOpen && !queueOpen) {
            spotifyCanvasControlsOpen = true
        }
    }
    // A transition can begin while Canvas is standing alone. Restore and pin
    // the compact deck so both the outgoing and incoming song are identified;
    // normal tap/idle collapsing resumes as soon as the mix finishes.
    LaunchedEffect(spotifyCanvasPresentation, transitionHold) {
        if (spotifyCanvasPresentation && transitionHold) spotifyCanvasControlsOpen = true
    }
    // Whether the banner is the presentation at all: full-bleed is on, and there
    // is something to blow out. The collapse is deliberately *not* part of this:
    // the sleeve goes from banner to thumbnail as one movement, rather than the
    // banner waiting on a threshold and then dissolving into a finished
    // thumbnail — see `sleeveRect` down in the layout.
    val heroT = animateFloatAsState(
        targetValue = if (
            // Latched first, so a clip coming and going isn't listened for
            // once the banner has settled — see [heroSettled].
            heroMode && (heroSettled || art.loaded || canvasRendered)
        ) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "heroCanvas",
    )
    val spotifyChromeAlpha by animateFloatAsState(
        targetValue = if (!spotifyCanvasPresentation || spotifyCanvasControlsOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "spotifyCanvasChrome",
    )
    // How tall that banner is, worked out down in the layout where the sleeve's
    // own geometry is known. Zero until the first measure, which is fine: there
    // is nothing to show that early either.
    var heroHeight by remember { mutableStateOf(0.dp) }
    val heroTitleDrop = if (heroMode && !lyricStripEnabled) HERO_TITLE_DROP else 0.dp
    // Tinggi blok mini saat dek Canvas disembunyikan: bar progres, ditambah satu
    // baris lirik bila lirik strip aktif. Dipakai bersama oleh posisi judul dan
    // blok mini supaya keduanya selalu sepakat soal ruangnya.
    val spotifyMiniHeight = SPOTIFY_MINI_SCRUBBER_HEIGHT +
        (if (lyricStripEnabled) SPOTIFY_MINI_LYRIC_HEIGHT else 0.dp)
    var playerBounds by remember { mutableStateOf(IntSize.Zero) }
    // The bottom of a top-aligned, contained clip in the full-player view.
    // Use measured pixels and the decoded display aspect, never screen constants.
    fun canvasBottom(portrait: Boolean): Dp =
        if (portrait && playerBounds.width > 0 && playerBounds.height > 0) {
            val viewAspect = playerBounds.width.toFloat() / playerBounds.height
            val videoHeight = if (canvasAspect >= viewAspect) playerBounds.width / canvasAspect
                else playerBounds.height.toFloat()
            with(density) { videoHeight.toDp() }
        } else 0.dp
    // For the mounted clip — see [heroClipMounted].
    val clipBottom = canvasBottom(clipPortrait)
    // Match the old hero's fade height in physical pixels, not its much larger
    // percentage of a portrait video. The mask ends at the real video bottom.
    val clipFadeFraction = if (clipBottom > 0.dp) {
        ((heroHeight - heroTitleDrop).value * HERO_FADE_FRACTION / clipBottom.value).coerceIn(0f, 1f)
    } else 0f
    heroClipGeometry.portrait = clipPortrait
    heroClipGeometry.bannerHeightPx = with(density) {
        heroHeight.toPx() + CanvasFadeTuning.offset().coerceAtLeast(0f).dp.toPx()
    }
    // Canvas gaya Apple Music: video tidak dipudarkan, blur ditumpuk di atasnya.
    // Gaya lain: cover memudar ke backdrop-nya (mesh legacy / blur default) seperti
    // cover biasa, jadi setelan blur benar-benar mengubah tampilan di bawah canvas.
    // Also true for a still sleeve shown full screen, so it gets the same blur
    // continuation under its foot as a clip does.
    val appleCanvasHero = heroMode && appleDock && canvas?.source != CanvasSource.SPOTIFY &&
        (canvas != null || fullBleedArt)
    heroClipGeometry.fade = when {
        appleCanvasHero -> 0f
        clipPortrait -> clipFadeFraction
        else -> HERO_FADE_FRACTION
    }
    val panelSnapKey = remember { BooleanArray(1) }
    SideEffect {
        val open = lyricsOpen || queueOpen
        if (panelSnapKey[0] != open) {
            panelSnapKey[0] = open
            CanvasFadeTuning.layoutLabel.value =
                "${if (open) "buka" else "tutup"} panel: asp=${"%.2f".format(canvasAspect)} " +
                    "potret=$clipPortrait grow=$growBox live=$liveCanvasPanels " +
                    "hero=${heroHeight.value.toInt()} off=${CanvasFadeTuning.offset().toInt()}"
        }
    }
    val statusBarTop = stableStatusBarInsets().asPaddingValues().calculateTopPadding()
    // What sits between the status bar and the artwork: the drag strip. Read
    // in three places — the strip itself,
    // the scrim drawn over it and the banner's own height — which all have to
    // agree or the artwork and the credits under it move.
    val topStrip = DISMISS_STRIP_HEIGHT

    // The band of the player a vertical drag belongs to rather than to whatever
    // is under it: from the top of the artwork to the bottom of the credits, in
    // root coordinates. Everything in between is one block — the full sleeve
    // with the title and artist beneath it — and a drag on it closes the player
    // downwards and opens the queue upwards.
    //
    // Read off the layout rather than recomputed, so it stays the block's own
    // shape whatever the screen: a height-bound sleeve on a tablet, a full-bleed
    // banner on a phone.
    //
    // Only ever the *expanded* block, though. Once a panel is up the band is not
    // this pair at all but the header, worked out from the state instead — see
    // the gesture below. The two edges do travel with the sleeve as it collapses,
    // which reads like the band could simply follow them the whole way, and that
    // is exactly what went wrong: the sleeve takes [QUEUE_TRAVEL_MS] to get
    // there, and for that whole half second the queue was already listed and
    // scrollable underneath a band still lying across it. A drag on a row came
    // out as the player closing.
    //
    // Bare numbers rather than a rect: the band runs the full width of the
    // player either way, and on a height-bound sleeve the bare backdrop down
    // each side of it should close the player too — it is part of the same
    // gesture, and a hole there would be a strip the finger mysteriously
    // slides off.
    //
    // Both start at zero, which is a band with no height and so no hole at all
    // until the first layout pass. There is nothing on screen to drag then
    // either.
    var dismissBandTop by remember { mutableFloatStateOf(0f) }
    var dismissBandBottom by remember { mutableFloatStateOf(0f) }
    // The suppressing Column's own coordinates, to put a pointer's local
    // position into the same space as the two edges above.
    var dismissBandSpace by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // Where the caption above the credits leads: the party for a track someone
    // else queued, the queue itself for a queue-built session, and otherwise
    // back to the album or playlist the session was started from.
    val openPlaybackOrigin: () -> Unit = {
        if (playedBy != null) {
            onListenTogether()
        } else if (song.playbackSourceType == PlaybackSourceType.QUEUE) {
            queueOpen = true
            closeLyrics()
        } else {
            onOpenPlaybackSource()
        }
    }

    // Horizontal fling skips tracks. The portrait player hangs it on the whole
    // screen, the landscape one on the sleeve alone — the right column there is
    // full of horizontal sliders and a lyric list that should not be one stray
    // sideways drag away from changing the song.
    val skipSwipeGesture = Modifier.pointerInput(showAudioPipeline, showCast, panelScrolling, controlsLocked) {
        if (showAudioPipeline || showCast || panelScrolling) return@pointerInput
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragCancel = { setSwipeOffset(0f) },
            onDragEnd = {
                // The same two buzzes the transport glyphs give, so swiping the
                // sleeve and tapping skip feel like one gesture with two
                // spellings.
                val crossed = total <= -swipeThreshold || total >= swipeThreshold
                when {
                    // Still tracks the finger and still springs back, so the
                    // sleeve does not feel dead — it just says why it did not
                    // move on.
                    controlsLocked -> if (crossed) onBlockedControl()
                    total <= -swipeThreshold -> {
                        haptics.play(Haptic.SkipNext)
                        skipNext()
                    }
                    total >= swipeThreshold -> {
                        haptics.play(Haptic.SkipPrevious)
                        skipPrevious()
                    }
                }
                setSwipeOffset(0f)
            },
            onHorizontalDrag = { _, delta ->
                total += delta
                // Damped: it's a hint, not a drag-to-position.
                setSwipeOffset(total * 0.35f)
            },
        )
    }

    // The scrubber's two halves, shared by both layouts so a drop point is held
    // the same way in each — see [PlayerScrub.pendingSeek].
    val onScrub: (Float) -> Unit = scrub::drag
    val onScrubFinished: () -> Unit = {
        // On release only. Ticking the whole way along the bar turns a scrub
        // into a rattle, and the beat that matters is the one that says where
        // the playhead landed.
        haptics.play(Haptic.Select)
        scrub.release(onSeekFraction)
    }
    val onVolumeChange: (Float) -> Unit = volume::drag
    val onVolumeChangeFinished: () -> Unit = volume::release

    // Lyrics, output and queue, with the output name under them — the row both
    // layouts end on, and the only thing in the landscape player's left column
    // besides the sleeve.
    val playerActions: @Composable () -> Unit = {
        PlayerActionRow(
            lyricsOpen = lyricsOpen,
            queueOpen = queueOpen,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            autoplayEnabled = autoplayEnabled,
            onToggleLyrics = toggleLyrics,
            lyricsEnabled = !liveStream && !radioEpisode,
            onToggleQueue = toggleQueue,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onToggleAutoplay = onToggleAutoplay,
            onOpenOutput = openAudioOutput,
            onListenTogether = onListenTogether,
            onOpenListenTogetherMembers = openListenTogetherMembers,
        )
        // Output name caption removed: the controls sit lower without it.
    }

    // The drawers and dialogs the player raises over itself. Mounted beside
    // whichever layout is on screen, by [FrostedPlayerFrame] — they are
    // overlays over the player, not part of any shape of it.
    val playerOverlays: @Composable () -> Unit = {
        if (qualityDetail.open) {
            QualityDetailPopup(
                state = qualityDetail,
                hazeState = playerHaze,
            )
        }
        if (showVideoQuality) {
            VideoQualitySheet(
                hazeState = playerHaze,
                onDismiss = { showVideoQuality = false },
            )
        }
        if (showAudioOutput) {
            AudioOutputSheet(
                hazeState = playerHaze,
                accountName = accountName,
                song = song,
                artworkUrl = remoteArt,
                onDismiss = { showAudioOutput = false },
                onOpenPipeline = { showAudioPipeline = true },
                onOpenCast = { showCast = true },
            )
        }
        if (showLyricsProviders) {
            LyricsProviderSheet(
                hazeState = playerHaze,
                currentSource = lyricsSource,
                states = lyricsProviderStates,
                onSelect = onSelectLyricsProvider,
                onDismiss = { showLyricsProviders = false },
                songTitle = song.title,
                songArtist = song.artist,
                manualState = manualLyricsState,
                onManualSearch = onSearchLyricsManually,
            )
        }
        androidx.compose.runtime.DisposableEffect(Unit) {
            onDispose { PlayerSongInfoRequest.target.value = null }
        }
        PlayerSongInfoRequest.target.value?.let { info ->
            PlayerPlatform.host.SongInfoPopup(
                hazeState = playerHaze,
                song = info,
                onDismiss = { PlayerSongInfoRequest.target.value = null },
            )
        }
        if (showAudioPipeline) {
            AudioPipelineDialog(
                hazeState = playerHaze,
                isPlaying = isPlaying,
                onDismiss = { showAudioPipeline = false },
            )
        }
        if (showCast) {
            PlayerPlatform.host.CastDialog(
                hazeState = playerHaze,
                onDismiss = { showCast = false },
            )
        }
        if (showListenTogetherMembers) {
            ListenTogetherMembersSheet(
                hazeState = playerHaze,
                onDismiss = { showListenTogetherMembers = false },
                onManage = {
                    showListenTogetherMembers = false
                    onListenTogether()
                },
            )
        }
        if (lyricsOffsetOpen || lyricsOffsetSheetHeld) {
            LyricsOffsetSheet(
                visible = lyricsOffsetOpen,
                hazeState = playerHaze,
                onDismiss = onDismissLyricsOffset,
            )
        }
        lyricsShare?.let { request ->
            PlayerPlatform.host.LyricsShareSheet(
                hazeState = playerHaze,
                request = request,
                onDismiss = { lyricsShare = null },
            )
        }
        MixViewOverlay(hazeState = playerHaze)
    }

    // A landscape window — a tablet, or a phone on its side — takes an entirely
    // different shape from the portrait player below: two columns rather than
    // one, see [landscapePlayerAvailable] and [LandscapePlayerLayout].
    //
    // A separate branch rather than something woven into the layout below:
    // the portrait player's collapsing sleeve, hero banner and vertical drag
    // gesture exist to let one tall column be the player, the lyrics and the
    // queue in turn, and in landscape none of them has anything to do — the
    // sleeve never has to get out of anything's way.
    val landscape = landscapePlayerAvailable(windowWidth, windowHeight)
    // Tablet-sized players use the full-cover blur in all three states, and so
    // does the phone unless the legacy mesh is switched on — see the backdrop.
    val tabletArtworkBackdrop = tabletSizedPlayer(windowWidth)
    // Halaman lirik/antrean lagu ber-canvas (non-Spotify) memakai backdrop yang sama
    // dengan lagu tanpa canvas: dari cover diam, bukan dari frame/strip klip. Baru
    // berlaku setelah transisi lewat setengah, jadi blur di bawah cover main player
    // dan awal transisi tidak berubah.
    val panelBackdropAsStill = appleDock && canvas != null && canvas.source != CanvasSource.SPOTIFY &&
        !liveCanvasPanels && collapsePastHalf
    val coverMeshPalette = if (legacyMesh) {
        rememberArtworkColors(mixIncomingArt ?: remoteArt, null)
    } else {
        null
    }
    // Cover penuh disiapkan lebih awal bila bukan legacy mesh, atau layar yang memakainya sudah
    // pasti tampil (landscape, tablet, lirik, antrean, prewarm). Dipakai blur dan cover mentah.
    val prepareFullArtwork = !legacyMesh || landscape || tabletArtworkBackdrop || lyricsOpen ||
        queueOpen || playerPrewarmStage >= 1
    // Owned by the song-level player composition, not by any one screen state.
    // Opening lyrics/queue, and rotating into or out of landscape, therefore
    // reuse the same tiny pre-blurred bitmap instead of running a screen-sized
    // effect.
    val fullArtworkBlurImage = rememberFullArtworkBlurImage(
        // Blur ikut cover tujuan sejak mix mulai (sama seperti sleeve), bukan menunggu
        // lagu benar-benar berganti.
        imageUrl = mixIncomingArt ?: remoteArt,
        artPx = ART_PX,
        // Frame klip lama dibekukan selama transisi supaya tidak menimpa blur tujuan.
        liveFrame = canvasFrame.takeIf {
            // Hanya gaya default yang me-blur frame klip penuh. Apple Music blur membangun
            // backdrop dari strip 1/8 bawah frame, bukan dari blur 128 px seluruh
            // frame tiap 42 ms; legacy mesh memakai palet warna. Jalur mahal itu dilewati.
            defaultBackdrop && !mixing && !crossfading && !clipDimmed &&
                dissolve.outgoing == null && !panelBackdropAsStill
        },
        // Straight away when it is the main player's backdrop too: the decode
        // and blur run off the main thread, and the last cover's blur is held
        // on screen until this one is ready.
        prepare = prepareFullArtwork,
        appleMusicStyle = appleDock,
    )
    val fullArtworkSourceImage = rememberFullArtworkSourceImage(
        imageUrl = mixIncomingArt ?: remoteArt,
        artPx = ART_PX,
        // Cover mentah hanya dipakai swirl Apple Music; default dan legacy mesh tidak memuatnya.
        prepare = appleDock && prepareFullArtwork,
    )
    // Palet mesh legacy dihitung di level layar, bukan di dalam blok mesh: state-nya
    // tidak hilang saat blok mesh keluar-masuk composition, dan palet sudah siap
    // (tercache) sebelum mesh pertama kali digambar.
    val meshPalette = if (legacyMesh) {
        // Selagi klip belum memberi frame (player baru dibuka / di-drag), pakai frame
        // klip yang terakhir ditahan, bukan palet cover diam. Warna klip biasanya
        // berbeda dari cover diam, jadi tanpa ini mesh berganti warna setelah penuh.
        rememberArtworkColors(mixIncomingArt ?: remoteArt, canvasFrame)
    } else {
        null
    }
    // One movable Image node, not two backdrop call sites. Compose carries it
    // between the portrait and landscape players; only the cached bitmap
    // changes when the artwork preparation above completes for another song.
    val currentFullArtworkBlurImage = rememberUpdatedState(fullArtworkBlurImage)
    // Swirl selalu dibuat dari cover, bukan frame klip, supaya warnanya ungu sejak
    // awal drag dan tidak berganti sumber di tengah transisi.
    val currentFullArtworkSourceImage = rememberUpdatedState(fullArtworkSourceImage)
    // Always zero: the main player uses the same full-screen centre-cropped blur as
    // lyrics and queue. A non-zero seam cropped the blur to the banner and stretched
    // its last row down the screen, which made the area under the cover a flat strip.
    val blurSeamPx = animateFloatAsState(
        targetValue = 0f,
        animationSpec = tween(300),
        label = "blurSeam",
    )
    // Wash gaya Apple Music blur: satu strip 1/8 bawah frame dibangun di worker, lalu
    // dipakai dua tempat — backdrop dan cermin sambungan di bawah klip. Dulu
    // sambungan membangun stripnya sendiri di main thread tiap 42 ms; sekarang strip
    // dibangun sekali di worker. State ini tidak dibaca di komposisi.
    val liveWashStrip = remember { mutableStateOf<MotionStrip?>(null) }
    // Strip tidak lagi dikosongkan tiap klip/lagu berganti (dulu LaunchedEffect(extensionKey)
    // me-null-kan liveWashStrip sehingga sambungan hilang seketika). Strip lama ditahan lalu
    // dilebur pelan ke strip tujuan, seperti mesh legacy melebur warna ke cover tujuan.
    val extensionMixing = mixing || crossfading
    val extensionSwitchStartNs = remember { mutableStateOf(0L) }
    val extensionSwitchMs = remember { mutableStateOf(0L) }
    val extensionAnchor = remember { arrayOfNulls<MotionStrip>(1) }
    val extensionAnchorFor = remember { longArrayOf(-1L) }
    // Selama mix, pergantian lagu (handoff di tengah mix) tidak boleh mengulang jendela
    // peleburan dari awal; kunci pertama tetap konstan selama mix berjalan.
    LaunchedEffect(if (extensionMixing) null else song.videoId, extensionMixing) {
        extensionSwitchMs.value = if (extensionMixing) {
            mixFadeMs.coerceIn(1_500L, 60_000L)
        } else {
            APPLE_EXTENSION_SWITCH_MS.toLong()
        }
        extensionSwitchStartNs.value = System.nanoTime()
    }
    // Strip sambungan blur dipegang di level layar, bukan di dalam blok sambungan,
    // supaya tidak kembali null (fallback hitam) tiap blok itu masuk composition lagi
    // saat player dibuka dari mini player. Reveal hanya memudar-masukkan strip pertama.
    val shownExtensionStrip = remember { mutableStateOf<MotionStrip?>(null) }
    val extensionHasStrip by remember(shownExtensionStrip) {
        derivedStateOf { shownExtensionStrip.value != null || liveWashStrip.value != null }
    }
    val extensionReveal by animateFloatAsState(
        targetValue = if (extensionHasStrip) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "appleExtensionReveal",
    )
    // Lagu berikut tanpa canvas: sambungan blur di bawah klip tidak dihapus seketika.
    // Alpha lapisan canvas turun ke 0 selama 400 ms (AccelerateInterpolator) dan blur
    // ada di dalamnya, jadi blur ikut memudar di tempat. Flag dihitung sinkron di
    // komposisi supaya tidak ada frame kosong.
    val extensionLeaving = remember { mutableStateOf(false) }
    val extensionLeaveAlpha = remember { mutableFloatStateOf(1f) }
    val extensionHadCanvas = remember { BooleanArray(1) }
    val extensionBaseHold = remember { FloatArray(1) }
    remember(canvas == null) {
        val had = extensionHadCanvas[0]
        extensionHadCanvas[0] = canvas != null
        // With full screen covers on, the blur stays and blends to the still sleeve.
        val leaving = canvas == null && had && appleDock && !fullBleedArt && !liveReduceMotion &&
            !lyricsOpen && !queueOpen && extensionHasStrip
        extensionLeaving.value = leaving
        true
    }
    LaunchedEffect(extensionLeaving.value) {
        if (!extensionLeaving.value) return@LaunchedEffect
        try {
            // Canvas lagu baru bisa tiba sesaat lagi; kalau ya, efek ini dibatalkan
            // (extensionLeaving jadi false) dan sambungan tidak sempat memudar.
            delay(APPLE_EXTENSION_LEAVE_GRACE_MS)
            animate(
                initialValue = extensionLeaveAlpha.floatValue,
                targetValue = 0f,
                animationSpec = tween(APPLE_EXTENSION_SWITCH_MS, easing = FastOutSlowInEasing),
            ) { value, _ -> extensionLeaveAlpha.floatValue = value }
        } finally {
            extensionLeaving.value = false
        }
    }
    // Lagu berikut punya canvas selagi sambungan masih memudar (atau sudah habis): naik lagi
    // dari alpha yang sedang tampil, bukan melompat ke penuh atau tetap hilang.
    LaunchedEffect(appleCanvasHero) {
        if (!appleCanvasHero || extensionLeaveAlpha.floatValue >= 1f) return@LaunchedEffect
        animate(
            initialValue = extensionLeaveAlpha.floatValue,
            targetValue = 1f,
            animationSpec = tween(APPLE_EXTENSION_RETURN_MS, easing = FastOutSlowInEasing),
        ) { value, _ -> extensionLeaveAlpha.floatValue = value }
    }
    // DEBUG sementara: jejak sambungan blur saat next/prev, masuk ke Salin log (TrackLog).
    fun dbgF(v: Float): Float = (v * 100f).roundToInt() / 100f
    val extDbgLast = remember { arrayOf("") }
    val extDbgAt = remember { longArrayOf(0L) }
    val extDbg: (String) -> Unit = { msg ->
        val active = mixing || crossfading || clipDimmed || extensionLeaving.value ||
            dissolve.outgoing != null || dissolve.frame != null
        val now = System.currentTimeMillis()
        if (active && msg != extDbgLast[0] && now - extDbgAt[0] >= 100L) {
            extDbgLast[0] = msg
            extDbgAt[0] = now
            TrackLog.d("ExtDbg", msg)
        }
    }
    LaunchedEffect(
        canvas?.url,
        appleCanvasHero,
        extensionLeaving.value,
        extensionMixing,
        dissolve.outgoing != null,
        dissolve.frame != null,
    ) {
        TrackLog.d(
            "ExtDbg",
            "state song=${song.videoId} canvasNull=${canvas == null} aHero=$appleCanvasHero " +
                "heroMode=$heroMode leaving=${extensionLeaving.value} " +
                "leaveA=${dbgF(extensionLeaveAlpha.floatValue)} mix=$mixing xf=$crossfading " +
                "clipFade=${dbgF(clipMixFade.value)} outgoing=${dissolve.outgoing != null} " +
                "heldFrame=${dissolve.frame != null} hasStrip=$extensionHasStrip",
        )
    }
    val currentWashFallback = rememberUpdatedState<() -> ImageBitmap?>({
        CanvasStills.current?.takeIf { it.url == canvas?.url }?.image
            ?: currentFullArtworkSourceImage.value
            ?: fullArtworkBlurImage
    })
    // Strip hanya dibangun kalau memang ada klip yang sedang tampil; lagu tanpa
    // klip tetap memakai swirl/blur diam seperti sebelumnya.
    val washClip = appleDock && (canvas != null || fullBleedArt)
    // Selama mix dengan hold, sambungan blur menuju frame awal klip tujuan, bukan cover diam.
    val mixWashSource = remember {
        derivedStateOf<ImageBitmap?> { mixTargetFrame ?: currentFullArtworkSourceImage.value }
    }
    LiveWashStripEffect(
        canvasUrl = canvas?.url,
        washClip = washClip,
        coverSource = mixWashSource,
        extensionMixing = extensionMixing,
        edgeFrame = { canvasEdgeFrame },
        fallback = currentWashFallback,
        strip = liveWashStrip,
    )
    // Halaman player memakai swirl kalem; lirik dan antrean memakai swirl detail.
    val currentBackdropCalm = rememberUpdatedState(appleDock && !lyricsOpen && !queueOpen)
    val fullArtworkBlurContent = remember {
        movableContentOf<Modifier> { backdropModifier ->
            val frameDock = LocalPlayerDock.current
            val reportFrame: (ImageBitmap) -> Unit = { frame ->
                frameDock?.panelBlurFrame = frame
                frameDock?.panelBlurFrameSource = currentFullArtworkSourceImage.value
            }
            FullArtworkBlurBackdrop(
                image = currentFullArtworkBlurImage.value,
                onMotionFrame = if (frameDock == null) null else reportFrame,
                motionSource = currentFullArtworkSourceImage.value,
                modifier = backdropModifier,
                outgoing = dissolve.heldBlur,
                progress = { dissolve.progress },
                clipOverlay = dissolve.heldClipBlur,
                clipOverlayAlpha = { clipMixFade.value },
                seam = { blurSeamPx.value },
                appleMusicStyle = appleDock,
                calm = currentBackdropCalm.value,
                // Selama mix, swirl/blur berganti sepanjang lama mix, bukan 1 detik tetap.
                swapMillis = if (mixing || crossfading) {
                    mixFadeMs.toInt().coerceIn(1_500, 60_000)
                } else {
                    null
                },
            )
        }
    }
    // Blur yang sedang tampil, dibaca ArtworkDissolve saat cover berganti sebagai
    // blur lama yang harus dilebur keluar bersama cover lamanya.
    SideEffect {
        dissolve.shownBlur = fullArtworkBlurImage
        dissolve.shownStillBlur = cachedStillBlur(remoteArt)
    }
    // Blur yang sama dipinjamkan ke panel pemutar, supaya ia tetap ada di bawah isi
    // player yang memudar saat expand/minimize. Mesh legacy punya tampilannya sendiri.
    val blurDock = LocalPlayerDock.current
    if (blurDock != null) {
        SideEffect {
            blurDock.panelBlurKey = song.videoId
            blurDock.panelBlur = if (legacyMesh) null else fullArtworkBlurImage
            blurDock.panelBlurApple = appleDock
            // Sumber swirl dan dasar artwork yang sama dengan latar utama,
            // supaya blur panel saat drag identik dengan blur saat player penuh.
            blurDock.panelBlurSource =
                if (legacyMesh) null else currentFullArtworkSourceImage.value
        }
        // Blur dan sumber swirl sengaja tidak dikosongkan saat player ditutup: panel dock
        // memakainya sejak frame pertama drag berikutnya (dicocokkan lewat panelBlurKey).
    }

    // Docking into the mini player — see [PlayerDock]. Both shapes of the
    // player take part: the portrait sleeve morphs into the cover (see the
    // sleeve), the landscape one is carried and scaled onto it (see
    // [landscapeDockPose]).
    val dock = LocalPlayerDock.current
    if (dock != null) {
        // Attached on first placement below rather than here: until then the
        // sheet's window may not have drawn anything, and the mini player's
        // cover is the only artwork on screen.
        DisposableEffect(dock) {
            onDispose { dock.attached = false }
        }
    }
    val dockFrame = remember { DockFrame() }
    // 1 with the player fully open, falling to 0 as the sheet reaches the mini
    // player. Held at 1 — the player exactly as it always was — with no dock,
    // no cover to dock into, or before the sheet's first placement has told
    // this where on screen it is.
    //
    // The sheet's fraction is read first and always, whatever comes of it: the
    // layout and draw blocks calling this are re-run only for the state they
    // read, and one that bailed out before reading it would never hear the
    // sheet move.
    val dockT: () -> Float = {
        if (dock == null) {
            1f
        } else {
            val open = dock.openFraction()
            if (dockFrame.anchor != null && dock.hasMiniArt()) open else 1f
        }
    }
    val docking: () -> Boolean = { dockT() < 1f }

    // The same, for composition: derived, so it recomposes the player twice a
    // trip — as the sheet leaves fully open and as it gets back — rather than
    // on each frame between.
    //
    // What it is for: a clip decoding behind the player while the artwork is
    // flying is work nobody can see — the player is fading out round it — and
    // it was costing frames of exactly the movement the eye is on. Paused for
    // the trip, as for the collapse into the lyrics or the queue; a paused
    // clip keeps its last frame, so nothing blinks.
    val dockMoving by remember { derivedStateOf { docking() } }
    // Klip juga dijeda selagi player digeser utuh (Swift animation), sejak tarikan dimulai.
    val videoHeld by remember(dock) { derivedStateOf { dockMoving || (dock?.slideShift ?: 0f) > 0f } }
    // Chevron dan teks "Playing from" baru muncul setelah sheet 100% terbuka:
    // hilang cepat begitu di-drag, lalu fade in halus saat sudah menetap.
    // Dibaca di graphicsLayer (State), bukan di komposisi, supaya tidak recompose per frame.
    val headerReveal = animateFloatAsState(
        targetValue = if (dockMoving) 0f else 1f,
        animationSpec = if (dockMoving) tween(90) else tween(durationMillis = 280, delayMillis = 40),
        label = "playerHeaderReveal",
    )
    // Apple Music blur: kurva log. Default dan legacy mesh: fade linear lama.
    val dockFade: () -> Float = {
        val t = dockT()
        if (!appleFlight && !swiftMorph) {
            ((t - DOCK_FADE_LEAD) / (DOCK_FADE_FULL - DOCK_FADE_LEAD)).coerceIn(0f, 1f)
        } else {
            dockMotion?.dockFade(t) ?: 0f
        }
    }
    // Deck Spotify Canvas memudar lebih awal saat player menutup, supaya bar progres
    // dan lirik tidak terpotong keras oleh tepi bawah panel selagi masih solid.
    // Dibaca di graphicsLayer (draw phase), jadi tidak recompose per frame.
    val deckDockFade: () -> Float = {
        if (!spotifyCanvasPresentation) {
            1f
        } else {
            ((dockT() - DOCK_DECK_GONE) / DOCK_DECK_SOLID_SPAN).coerceIn(0f, 1f)
        }
    }

    // The clip's own frame, standing in for it while the sleeve moves — so
    // opening, closing, and collapsing into the lyrics or the queue carry
    // the frame that was on screen rather than swapping to the still cover
    // and back. The clip already holds still for each of these; this is a copy
    // of that held frame, taken as it pauses (see [CanvasArtworkPlayer]'s
    // captureStill) and drawn by the sleeve, which is what actually moves.
    // Kept across the player closing, so the next open starts on it and the
    // clip is started from the same point, taking over unseen when it paints.
    //
    // Not for a full-screen Spotify Canvas: the sleeve is not where that is.
    //
    // Everything below is read where it is drawn, laid out or handed to the
    // clip's view, never here in composition: a still lands a few frames into
    // the movement, and reading it here would recompose this whole screen in
    // the middle of it.
    // The song's clip, not the banner's mounted player: that one is let go of
    // once the lyrics or the queue are up, and the header thumbnail they leave
    // is the still too.
    val stillClip = canvas?.takeIf { !clipFullscreen }
    val stillUrl = stillClip?.url
    val stillSongKey = "${song.title}|${song.artist}"
    fun still(): CanvasStill? {
        // While a mix or crossfade has the clip dimmed (and for the hold after it),
        // the sleeve must show the real cover. Two songs can share one clip, and the
        // held frame of the song that is leaving would then be drawn over the cover
        // of the one that is arriving, with nothing left to dissolve into.
        if (clipDimmed) return null
        val current = CanvasStills.current ?: return null
        if (stillUrl != null) return current.takeIf { it.url == stillUrl }
        // Player baru dibuka dan canvas-nya belum ditemukan: pakai frame terakhir
        // lagu yang sama, supaya yang tampil bukan thumbnail awal.
        return current.takeIf { !clipFullscreen && CanvasStills.songKey == stillSongKey }
    }
    // The moves the still is for. Not the drawers and popups, under which the
    // clip pauses but nothing moves.
    val stillMoving = collapseStarted || dockMoving || lyricsOpen || queueOpen || queueDragging
    // Whether the still is on screen in the clip's place: while it moves, and
    // until the clip has painted the same frame again.
    fun stillTakesOver(): Boolean = still() != null && CanvasStills.fresh &&
        !(liveCanvasPanels && (lyricsOpen || queueOpen || clipHeldForPanels)) &&
        (collapseStarted || dockMoving || lyricsOpen || queueOpen || queueDragging || !canvasRendered)
    // Live blur panel aktif: klip tetap jadi latar blur, tetapi yang turun ke header
    // adalah frame pause-nya (satu konten), lalu melebur ke cover asli di ujung gerakan.
    fun panelStillLeads(): Boolean = liveCanvasPanels && !clipFullscreen && heroMode &&
        still() != null && CanvasStills.fresh &&
        (collapseStarted || lyricsOpen || queueOpen || queueDragging)
    // Frame pertama yang dibawa kartu saat player mulai bergerak ke mini player diambil
    // sinkron di frame yang sama, sebelum klip dijeda. Tanpa ini sleeve tak punya frame
    // selama beberapa frame awal dan jatuh ke thumbnail. Salinan sebenarnya (dengan posisi
    // klip yang tepat) tetap menggantikannya begitu siap.
    val stillGrabbedForMove = remember { BooleanArray(1) }
    SideEffect {
        val clipUrl = stillClip?.url
        val atRest = !dockMoving && !collapseStarted && !queueDragging && !lyricsOpen && !queueOpen
        if (atRest) stillGrabbedForMove[0] = false
        if (!atRest && !stillGrabbedForMove[0] && clipUrl != null) {
            stillGrabbedForMove[0] = true
            val grabbed = canvasFrameGrab.grab?.invoke()
            if (grabbed != null) {
                val last = CanvasStills.current?.takeIf { it.url == clipUrl }
                CanvasStills.current = CanvasStill(clipUrl, grabbed, last?.positionMs ?: 0L)
                CanvasStills.songKey = stillSongKey
                CanvasStills.fresh = true
            }
        }
    }
    // A portrait still is the clip's whole picture, not the banner's square:
    // top-aligned across the player's width, as the clip is contained, and as
    // tall. Read off the still, which is there before a reopened clip knows
    // its own shape.
    fun stillBottomPx(): Float {
        val still = still()?.image
        // Frame yang ditahan untuk transisi skip punya bentuk klip yang tadi tampil.
        // Sleeve mengikutinya seperti still, supaya frame jatuh tepat di tempat klip
        // tadi berada, bukan di-crop ke kotak banner yang lebih pendek.
        val held = if (still == null) dissolve.frame else null
        val image = still ?: held ?: return 0f
        // Klip kotak/landscape sudah dibungkus kotak setinggi hero + offset, jadi still
        // hasil tangkapannya sudah termasuk offset. Jangan dianggap still portrait.
        if (!heroMode || image.width >= image.height || playerBounds.width <= 0 ||
            (still != null && canvasAspect >= 1f)
        ) return 0f
        val full = minOf(playerBounds.width * image.height / image.width.toFloat(), playerBounds.height.toFloat())
        // Selama frame dipudarkan, tinggi mengerut mulus ke banner, supaya cover lagu
        // baru tidak melompat ukuran begitu frame dilepas.
        if (held == null || dissolve.outgoing == null) return full
        val banner = with(density) { heroHeight.toPx() }
        return full + (banner - full) * smootherStep(dissolve.progress)
    }
    // The clip's dissolve, held at the banner's height in pixels — see [clipFadeFraction].
    fun stillFadeFraction(): Float {
        // Gaya Apple Music juga memudar: sleeve digambar di atas sambungan blur
        // (canvasExtension), jadi tanpa pudar tepi bawahnya flat dan menutupi blur
        // selama frame still menggantikan klip (dijeda / transisi lirik-queue).
        val bottom = stillBottomPx()
        // Hanya lagu tanpa klip sama sekali yang memakai pudar pendek. Selama ada klip,
        // atau still / frame tahanannya, pudar sleeve harus sama dengan pudar klipnya.
        val fraction = if (canvas != null || still() != null || dissolve.frame != null) {
            HERO_FADE_FRACTION
        } else {
            HERO_COVER_FADE_FRACTION
        }
        if (bottom <= 0f) return fraction
        return (with(density) { (heroHeight - heroTitleDrop).toPx() } * fraction / bottom).coerceIn(0f, 1f)
    }
    // Where a clip starts, read once as it mounts — see each — from its still,
    // so the first frame it paints is the one already on screen.
    fun stillAtMount(): CanvasStill? = Snapshot.withoutReadObservation { still() }
    val onStillCaptured: (ImageBitmap?, Long) -> Unit = { image, position ->
        val url = stillClip?.url
        if (image != null && url != null) {
            CanvasStills.current = CanvasStill(url, image, position)
            CanvasStills.songKey = stillSongKey
            CanvasStills.fresh = true
        } else if (url != null && CanvasStills.current?.url != url) {
            // Hanya still milik klip lain yang dibuang. Pembacaan yang gagal
            // tidak boleh menghapus frame terakhir klip ini.
            CanvasStills.current = null
        }
    }
    val onClipResumed: () -> Unit = { CanvasStills.fresh = false }
    // The sleeve, drawn over the faded player while it docks — see the sleeve.
    val sleeveLayer = rememberGraphicsLayer()
    // Sambungan blur canvas, digambar ulang di atas sleeve selagi docking.
    val extensionLayer = rememberGraphicsLayer()
    // The plain thumbnail, drawn over the clip's frame while docking so the
    // flying artwork lands as the same picture the mini player's cover shows.
    val thumbLayer = rememberGraphicsLayer()
    // The title row, recorded while docking so it can be drawn over the flying
    // artwork instead of under it.
    val titleLayer = rememberGraphicsLayer()
    // The handle strip (grabber, origin caption, status-bar scrim), likewise.
    val stripLayer = rememberGraphicsLayer()
    // The bottom controls deck, recorded while docking so it stays above the blur extension.
    val controlsLayer = rememberGraphicsLayer()

    // The player's own end of the docking, for whichever shape it takes: where
    // it sits on screen, the fade, and the artwork drawn over that fade.
    val dockHostBase: Modifier = Modifier
        .then(
            if (dock != null) {
                Modifier.onGloballyPositioned { coordinates ->
                    dockFrame.host = coordinates
                    // Where the player would be fully open, on screen: its
                    // position now, less the sheet's offset that placed it
                    // there. Constant for the life of the sheet, and that
                    // plus the offset of any later frame is where the
                    // player is in that frame.
                    //
                    // Measured once, and again only if the player's size
                    // changes: this is called on every frame the sheet
                    // moves, with the same answer each time. Measuring it
                    // each time also walked the artwork back and forth by a
                    // pixel, the sheet rounding its offset its own way.
                    if (dockFrame.anchor != null && dockFrame.anchorFor == coordinates.size) {
                        return@onGloballyPositioned
                    }
                    val offset = dock.offset() ?: return@onGloballyPositioned
                    dockFrame.anchorFor = coordinates.size
                    dockFrame.anchor = coordinates.positionOnScreen() - Offset(0f, offset.toInt().toFloat())
                    if (!dock.attached) dock.attached = true
                }
            } else {
                Modifier
            },
        )
        // Outside the fade below, so the artwork is the one thing on the
        // player that doesn't fade on its way to the bar. Drawn on top of
        // everything while it travels, as the one thing still moving.
        .drawWithContent {
            drawContent()
            if (docking()) {
                // Only a copy recorded on this very draw: otherwise the sleeve
                // is drawn in place and an older recording lands over it too.
                if (dockFrame.recorded) {
                    translate(dockFrame.portalLeft, dockFrame.portalTop) {
                        val portalScale = dockFrame.portalScale
                        scale(portalScale, portalScale, pivot = Offset.Zero) { drawLayer(sleeveLayer) }
                    }
                    if ((appleCanvasHero || extensionLeaving.value) &&
                        CanvasFadeTuning.layerOn(CanvasFadeTuning.layerExtension)
                    ) {
                        // Sambungan memudar halus di ujung jalan ke mini player (dan muncul
                        // halus saat membuka), supaya tidak hilang mendadak dan sudut cover
                        // yang rounded tidak tertutup tepi persegi sambungan.
                        extensionLayer.alpha = dockMotion?.dockExtensionFade(dockT()) ?: 1f
                        drawLayer(extensionLayer)
                    }
                }
                // The title and menu stand above the artwork, whose dissolving
                // foot would otherwise wash them out.
                val titleAt = dockFrame.titleRow?.takeIf { it.isAttached }
                val titleHost = dockFrame.host?.takeIf { it.isAttached }
                if (titleAt != null && titleHost != null && titleLayer.size.width > 0) {
                    val at = titleHost.localPositionOf(titleAt, Offset.Zero)
                    titleLayer.alpha = ((dockT() - DOCK_TITLE_GONE) / DOCK_TITLE_SOLID_SPAN).coerceIn(0f, 1f)
                    translate(at.x, at.y) { drawLayer(titleLayer) }
                }
                val stripAt = dockFrame.strip?.takeIf { it.isAttached }
                if (stripAt != null && titleHost != null && stripLayer.size.width > 0) {
                    val at = titleHost.localPositionOf(stripAt, Offset.Zero)
                    stripLayer.alpha = ((dockT() - DOCK_TITLE_GONE) / DOCK_TITLE_SOLID_SPAN).coerceIn(0f, 1f)
                    translate(at.x, at.y) { drawLayer(stripLayer) }
                }
                val controlsAt = dockFrame.controls?.takeIf { it.isAttached }
                if ((appleFlight || swiftMorph) && controlsAt != null && titleHost != null && controlsLayer.size.width > 0) {
                    val at = titleHost.localPositionOf(controlsAt, Offset.Zero)
                    controlsLayer.alpha = dockFade().coerceAtLeast(DOCK_FADE_FLOOR)
                    // Kontrol masuk dari bawah, seperti transition .move(edge: .bottom).
                    val slide = if (swiftMorph) controlsLayer.size.height * (1f - dockT()) else 0f
                    translate(at.x, at.y + slide) { drawLayer(controlsLayer) }
                }

            }
        }
    val dockUiFadeModifier = Modifier.graphicsLayer {
        alpha = if (docking()) dockFade().coerceAtLeast(DOCK_FADE_FLOOR) else 1f
        // Tanpa buffer offscreen selayar selagi fade berjalan tiap frame.
        compositingStrategy = if (docking() && swiftMorph) {
            CompositingStrategy.ModulateAlpha
        } else {
            CompositingStrategy.Auto
        }
    }
    val dockHost: Modifier = dockHostBase.then(dockUiFadeModifier)

    // Every secondary line and glyph in the player — artist, timestamps,
    // quality badge, the lyrics/output/queue row — reads this rather than a
    // fixed white, see [LocalPlayerTint].
    // Back to plain white while a Spotify Canvas fills the screen: the video
    // is the backdrop then, not the sleeve the tint was read from.
    val playerTint by animateColorAsState(
        targetValue = if (spotifyCanvasPresentation) Color.White else artworkTint,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "playerTint",
    )
    // Rim cover dari warna sudut cover sendiri; null = pakai tint tunggal di atas.
    val rimSource = rememberPlayerRim(remoteArt, ART_PX)
    val artworkRim = if (spotifyCanvasPresentation) null else rimSource
    // The ⋯ menu's frost for the drawers and popups over the player — see
    // [FrostedPlayerFrame], which records the player for it and draws them
    // beside it. None under "reduce dynamic blur": the panels go opaque, and a
    // recording nothing reads is the cost that setting exists to remove.
    // Klip Spotify layar penuh yang tetap diputar di belakang lirik/antrean (live blur
    // on) juga harus jadi sumber blur live untuk popup dan menu di atasnya. Tanpa ini
    // spotifyCanvasPresentation sudah false begitu panel terbuka (heroClip lepas di
    // p >= 0.5), sehingga popup jatuh ke still statis.
    // clipHeldForPanels menahan backdrop live sepanjang animasi kembali ke player utama,
    // supaya blur tidak putus lalu menyala lagi saat panel menutup.
    val liveBackdropOn = spotifyCanvasPresentation ||
        (liveCanvasPanels && clipFullscreen && canvasRendered &&
            (lyricsOpen || queueOpen || clipHeldForPanels))
    val reportLiveCanvas by rememberUpdatedState(onLiveCanvasChanged)
    LaunchedEffect(liveBackdropOn) { reportLiveCanvas(liveBackdropOn) }
    DisposableEffect(Unit) { onDispose { reportLiveCanvas(false) } }
    FrostedPlayerFrame(
        modifier = modifier,
        tint = playerTint,
        frost = frost,
        live = liveBackdropOn,
        // Not the host's ⋯ menu: that takes its own still, of everything.
        overlayOpen = { overlayOpen.value && !currentMenuOpen() },
        qualityDetail = qualityDetail,
        overlays = playerOverlays,
    ) {
        if (landscape && videoMode) {
            val versionAligning by PlayerSettings.versionAlignmentInProgress.collectAsStateWithLifecycle()
            val transitionWindow by PlayerSettings.smartTransitionWindow.collectAsStateWithLifecycle()
            Box(modifier = Modifier.fillMaxSize().then(dockHost)) {
                FullscreenVideoPlayer(
                    song = song,
                    isPlaying = isPlaying,
                    artRequest = art.request,
                    rendered = videoRendered,
                    onRenderedChanged = { videoRendered = it },
                    onExitFullscreen = screenOrientation::portrait,
                    onOpenQuality = { showVideoQuality = true },
                    scrubber = {
                        PlayerScrubber(
                            shown = shown,
                            durationMs = durationMs,
                            loading = versionAligning || audioVersionSwitching ||
                                (isLoading && !scrub.scrubbing && scrub.pendingSeek == null),
                            mixing = smartMixing && !scrub.scrubbing,
                            transitionWindow = transitionWindow
                                ?.takeIf { !scrub.scrubbing && it.end > it.start }
                                ?.let { it.start..it.end },
                            onScrub = onScrub,
                            onScrubFinished = onScrubFinished,
                            live = liveStream,
                        ) {
                            PlaybackQualityLabel(
                                song = song,
                                isLoading = isLoading,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 8.dp),
                            )
                        }
                    },
                    transport = {
                        TransportRow(
                            isPlaying = isPlaying,
                            isLoading = (isLoading && !scrub.scrubbing && scrub.pendingSeek == null) ||
                                audioVersionSwitching,
                            previousEnabled = !controlsLocked && (hasPrevious || pastRestartPoint),
                            nextEnabled = !controlsLocked && hasNext,
                            onPrevious = skipPrevious,
                            onPlayPause = onPlayPause,
                            onNext = skipNext,
                            compact = true,
                            live = liveStream,
                            onSeekBy = seekBy,
                        )
                    },
                )
            }
        } else if (landscape) {
            // Paused always wins outright over a scrub in progress — see
            // [ARTWORK_PAUSE_SHRINK_SCALE].
            val landscapeArtScale by animateFloatAsState(
                targetValue = when {
                    !isPlaying -> ARTWORK_PAUSE_SHRINK_SCALE
                    scrub.scrubbing -> ARTWORK_DRAG_SHRINK_SCALE
                    else -> ARTWORK_EXPANDED_SCALE
                },
                animationSpec = tween(durationMillis = ARTWORK_SCALE_DURATION_MS, easing = ArtworkScaleEasing),
                label = "landscapeArtworkScale",
            )
            val versionAligning by PlayerSettings.versionAlignmentInProgress.collectAsStateWithLifecycle()
            val transitionWindow by PlayerSettings.smartTransitionWindow.collectAsStateWithLifecycle()
            val panelOpen = lyricsOpen || queueOpen
            // Rockly Flow menumpuk blur di atas tepi, jadi canvas ikut full screen.
            // Gaya lain memakai mask fade yang tidak menjangkau TextureView.
            val landscapeFullBleed = if (appleDock) {
                fullBleedArt || canvas != null
            } else {
                fullBleedArt && canvas == null
            }

            // Where the sleeve is drawn this frame on its way to or from the mini
            // player's cover, or null when it can't be worked out.
            //
            // Unlike the portrait sleeve, this one keeps its layout and is carried:
            // it is square and so is the cover, so a move and a scale take it the
            // whole way, with nothing about the picture's crop to re-lay out. It
            // rides as much of the sheet's travel as it can without passing the
            // cover — the same share, for the same reason, as the portrait
            // sleeve's `dockRide`.
            fun landscapeDockPose(): LandscapeDockPose? {
                // The full-bleed cover is not square, so it is not carried onto
                // the mini player's cover; it fades with the player instead.
                if (dock == null || landscapeFullBleed) return null
                val t = dockT()
                val mini = dock.miniArtOnScreen() ?: return null
                val anchor = dockFrame.anchor ?: return null
                val host = dockFrame.host?.takeIf { it.isAttached } ?: return null
                val sleeve = dockFrame.landscapeArt?.takeIf { it.isAttached } ?: return null
                val offset = (dock.offset() ?: return null).toInt().toFloat()
                val travel = dock.sheetTravel.takeIf { it > 0f } ?: return null
                if (sleeve.size.width <= 0) return null
                val open = Rect(
                    offset = anchor + host.localPositionOf(sleeve, Offset.Zero),
                    size = Size(sleeve.size.width.toFloat(), sleeve.size.height.toFloat()),
                )
                val ride = ((mini.top - open.top) / travel).coerceIn(0f, 1f)
                val rect = lerp(mini, open.translate(0f, offset * ride), t)
                // In the player's own pixels, where it sits this frame.
                return LandscapeDockPose(
                    left = rect.left - anchor.x,
                    top = rect.top - anchor.y - offset,
                    scale = rect.width / open.width,
                )
            }
            // The sleeve's corner as laid out, rounding off into the cover's as it
            // lands. Laid out at full size and drawn scaled, so asked for as the
            // radius that comes out right once it has been scaled.
            val landscapeArtShape: () -> Shape = {
                val t = dockT()
                if (dock == null || t >= 1f) {
                    dockFrame.cornerShape(LANDSCAPE_ART_CORNER)
                } else {
                    val scale = landscapeDockPose()?.scale?.takeIf { it > 0f } ?: 1f
                    dockFrame.cornerShape(lerp(dock.miniArtCorner(), LANDSCAPE_ART_CORNER, t) / scale)
                }
            }

            // Frame klip yang ditahan, seperti di sleeve portrait: TextureView tidak
            // andal digambar ke dalam layer yang terbang, jadi selama docking klip
            // disembunyikan dan salinan frame-nya yang digambar.
            val landscapeStillStart = remember(canvas?.url) { stillAtMount() }
            fun landscapeStillTakesOver(): Boolean =
                still() != null && CanvasStills.fresh && (dockMoving || !canvasRendered)

            Box(modifier = Modifier.fillMaxSize().then(dockHost)) {
                LandscapePlayerLayout(
                    pane = when {
                        lyricsOpen -> PlayerPane.Lyrics
                        queueOpen -> PlayerPane.Queue
                        else -> PlayerPane.Main
                    },
                    fullBleed = landscapeFullBleed,
                    showHandle = !hideStatusBar,
                    seamSource = if (appleDock && landscapeFullBleed) mixWashSource else null,
                    seamClipFrame = { if (canvas != null) canvasEdgeFrame else null },
                    background = { backgroundModifier ->
                        // The whole screen is the sheets' frost source: there is
                        // no full-bleed banner here to be it instead.
                        fullArtworkBlurContent(backgroundModifier.hazeSource(playerHaze))
                    },
                    artwork = { artworkModifier ->
                        LandscapeArtwork(
                            artRequest = art.request,
                            artLoaded = art.loaded,
                            onArtState = art::onState,
                            dissolve = dissolve,
                            canvas = canvas,
                            canvasRendered = canvasRendered,
                            isPlaying = isPlaying,
                            onCanvasRenderedChange = { canvasRendered = it },
                            frameGrab = canvasFrameGrab,
                            // A clip decoding behind a player on its way to the
                            // bar is work nobody sees — see [dockMoving].
                            pausedForTransition = videoHeld || overlayOpen.value || artistPopupOpen,
                            // Sama seperti sleeve portrait: klip dipadamkan halus saat
                            // mix/crossfade supaya dissolve cover di bawahnya terlihat,
                            // lalu klip lagu baru menyala kembali.
                            presentationAlpha = { if (landscapeStillTakesOver()) 0f else clipMixFade.value },
                            startPositionMs = landscapeStillStart?.positionMs ?: 0L,
                            revealInstantly = landscapeStillStart != null,
                            captureStill = dockMoving,
                            onStillCaptured = onStillCaptured,
                            onResumed = onClipResumed,
                            sleeveShape = if (landscapeFullBleed) ({ RectangleShape }) else landscapeArtShape,
                            fadeRightEdge = landscapeFullBleed,
                            blurSeam = appleDock,
                            onClipFrame = if (appleDock && canvas != null) {
                                { frame -> canvasEdgeFrame = frame }
                            } else {
                                null
                            },
                            // Let go of on the way to the mini player, whose
                            // cover sits flat in its bar.
                            shadowFraction = if (landscapeFullBleed) ({ 0f }) else dockT,
                            modifier = artworkModifier
                                .then(
                                    if (dock != null) {
                                        Modifier.onGloballyPositioned { dockFrame.landscapeArt = it }
                                    } else {
                                        Modifier
                                    },
                                )
                                // While it docks the sleeve is drawn by the player
                                // itself, over everything and outside the player's
                                // fade — see [dockHost] — at the place and size
                                // [landscapeDockPose] gives it.
                                .drawWithContent {
                                    val pose = if (docking()) landscapeDockPose() else null
                                    if (pose != null) {
                                        dockFrame.portalLeft = pose.left
                                        dockFrame.portalTop = pose.top
                                        dockFrame.portalScale = pose.scale
                                        dockFrame.recorded = true
                                        sleeveLayer.record { this@drawWithContent.drawContent() }
                                    } else {
                                        if (docking()) {
                                            // Nowhere to fly to this frame: the
                                            // portal draws nothing rather than a
                                            // stale copy.
                                            dockFrame.portalScale = 0f
                                        }
                                        drawContent()
                                    }
                                }
                                .then(skipSwipeGesture)
                                .graphicsLayer {
                                    // The paused shrink and the swipe nudge are
                                    // let go of on the way, as the portrait
                                    // sleeve's are: the cover does neither.
                                    val t = dockT()
                                    val scale = if (landscapeFullBleed) {
                                        1f
                                    } else if (t >= 1f) {
                                        landscapeArtScale
                                    } else {
                                        1f + (landscapeArtScale - 1f) * t
                                    }
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = if (t >= 1f) swipeSettle.value else swipeSettle.value * t
                                }
                                // With a panel up the sleeve is the way back to
                                // the player, as the portrait thumbnail is.
                                .clickable(
                                    enabled = panelOpen,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    queueOpen = false
                                    closeLyrics()
                                },
                        ) {
                            // Frame klip yang ditahan, digambar menggantikan klip selagi
                            // sleeve terbang ke mini player.
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .graphicsLayer {
                                        shape = if (landscapeFullBleed) RectangleShape else landscapeArtShape()
                                        clip = true
                                    }
                                    .drawBehind {
                                        val frame = if (landscapeStillTakesOver()) still()?.image else null
                                        if (frame != null) drawCropped(frame)
                                    },
                            )
                            // The stats belong to the player, not to the sleeve, so
                            // they leave it along with the rest of the player.
                            SleeveNerdStats(
                                song = song,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    // Tampil hanya setelah cover mendarat: selama terbang,
                                    // cover digambar di atas semuanya dan menutupi teks ini.
                                    .graphicsLayer { alpha = if (panelOpen || landscapeFullBleed) 0f else headerReveal.value },
                            )
                        }
                    },
                    actions = playerActions,
                    mainPane = { compact ->
                        LandscapeMainPane(
                            compact = compact,
                            caption = if (hideSongStatus) null else playbackOriginText(song, playedBy),
                            onOpenCaption = openPlaybackOrigin,
                            credits = {
                                LandscapeCredits(
                                    song = song,
                                    signedIn = signedIn,
                                    likeStatus = likeStatus,
                                    showRevertCue = showRevertCue,
                                    onToggleLike = onToggleLike,
                                    onOpenMenu = onOpenMenu,
                                    onOpenAlbum = onOpenAlbum,
                                    onOpenArtist = onOpenArtist,
                                )
                            },
                            lyricStrip = if (lyricStripEnabled) {
                                {
                                    CurrentLyricStrip(
                                        lines = lyricsTranslation.displayedLyrics,
                                        trackKey = song.videoId,
                                        playhead = lyricsPlayhead,
                                        isPlaying = isPlaying && position.advancing,
                                        durationMs = durationMs,
                                        lyricsUnavailable = lyricsUnavailable,
                                        loadingText = lyricsLoadingText,
                                        onClick = openLyrics,
                                    )
                                }
                            } else {
                                null
                            },
                            scrubber = {
                                PlayerScrubber(
                                    shown = shown,
                                    durationMs = durationMs,
                                    loading = versionAligning || audioVersionSwitching ||
                                        (isLoading && !scrub.scrubbing && scrub.pendingSeek == null),
                                    mixing = smartMixing && !scrub.scrubbing,
                                    transitionWindow = transitionWindow
                                        ?.takeIf { !scrub.scrubbing && it.end > it.start }
                                        ?.let { it.start..it.end },
                                    onScrub = onScrub,
                                    onScrubFinished = onScrubFinished,
                                    live = liveStream,
                                ) {
                                    PlaybackQualityLabel(
                                        song = song,
                                        isLoading = isLoading,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .padding(horizontal = 8.dp),
                                    )
                                }
                            },
                            transport = {
                                TransportRow(
                                    isPlaying = isPlaying,
                                    isLoading = (isLoading && !scrub.scrubbing && scrub.pendingSeek == null) ||
                                        audioVersionSwitching,
                                    previousEnabled = !controlsLocked &&
                                        (hasPrevious || pastRestartPoint),
                                    nextEnabled = !controlsLocked && hasNext,
                                    onPrevious = skipPrevious,
                                    onPlayPause = onPlayPause,
                                    onNext = skipNext,
                                    compact = compact,
                                    live = liveStream,
                                    onSeekBy = seekBy,
                                )
                            },
                            volume = if (hideVolumeBar) {
                                null
                            } else {
                                {
                                    VolumeRow(
                                        value = { volume.level.value },
                                        onValueChange = onVolumeChange,
                                        onValueChangeFinished = onVolumeChangeFinished,
                                    )
                                }
                            },
                        )
                    },
                    lyricsPane = {
                        val globeMenu = remember { LyricsGlobeMenu() }
                        LandscapeLyricsPane(
                            hasLyrics = lyricsTranslation.displayedLyrics.isNotEmpty(),
                            placeholder = if (lyricsUnavailable) {
                                stringResource(Res.string.lyrics_not_available)
                            } else {
                                lyricsLoadingText
                            },
                            picking = lyricPicker.picking,
                            pickBar = {
                                LyricsPickBar(
                                    shareEnabled = lyricPicker.picks.isNotEmpty() &&
                                        !lyricPicker.overBudget,
                                    onCancel = lyricPicker.cancel,
                                    onShare = lyricPicker.share,
                                )
                            },
                            header = {
                                LandscapeCredits(
                                    song = song,
                                    signedIn = signedIn,
                                    likeStatus = likeStatus,
                                    showRevertCue = showRevertCue,
                                    onToggleLike = onToggleLike,
                                    onOpenMenu = onOpenMenu,
                                    onOpenAlbum = onOpenAlbum,
                                    onOpenArtist = onOpenArtist,
                                )
                            },
                            menuButton = {
                                LandscapeLyricsMenuButton(
                                    menu = globeMenu,
                                    loading = lyricsTranslation.translationState is LyricsTranslationUiState.Loading ||
                                        lyricsTranslation.romanizationState is LyricsTranslationUiState.Loading,
                                    active = lyricsTranslation.showingTranslation ||
                                        lyricsTranslation.showingRomanization,
                                    hazeState = playerHaze,
                                )
                            },
                            overlay = {
                                val canTranslate = !lyrics.isNullOrEmpty()
                                LyricsGlobeMenuHost(
                                    hazeState = playerHaze,
                                    menu = globeMenu,
                                    state = lyricsTranslation.romanizationState,
                                    showingRomanization = lyricsTranslation.showingRomanization,
                                    enabled = canTranslate,
                                    onRomanize = lyricsTranslation.toggleRomanization,
                                    onProviders = { showLyricsProviders = true },
                                    extra = listOf(
                                        LyricsMenuEntry(
                                            stringResource(
                                                if (lyricsTranslation.showingTranslation) {
                                                    Res.string.show_original_lyrics
                                                } else {
                                                    Res.string.translate_lyrics
                                                },
                                            ),
                                            ZenithIcons.Translate,
                                            canTranslate && lyricsTranslation.translationState !is
                                                LyricsTranslationUiState.SameLanguage,
                                        ) {
                                            globeMenu.open = false
                                            lyricsTranslation.toggleTranslation()
                                        },
                                    ),
                                )
                            },
                        ) { panelModifier ->
                            LyricsTranslationMotion(
                                trigger = lyricsTranslation.transition,
                                reduceMotion = lyricsTranslation.reduceMotion,
                                modifier = panelModifier,
                            ) { particleProgress ->
                                // [controlsOpen] is a constant `true`: that flag
                                // exists because the portrait player hides its
                                // transport behind the lyrics and needs a tap to
                                // bring it back. Here there is nothing hidden for
                                // a tap to reveal, and leaving the reveal gesture
                                // armed would only eat taps meant for the lines.
                                LyricsPanel(
                                    lines = lyrics.orEmpty(),
                                    subLines = lyricsTranslation.subLines,
                                    trackKey = song.videoId,
                                    playhead = lyricsPlayhead,
                                    looking = !lyricsUnavailable,
                                    isPlaying = isPlaying && position.advancing,
                                    onSeekToLine = seekToLyric,
                                    providerFooter = lyricsTranslation.status
                                        .takeIf { it.isNotBlank() && !lyrics.isNullOrEmpty() },
                                    onProviderFooterClick = { showLyricsProviders = true },
                                    controlsOpen = true,
                                    onRevealControls = {},
                                    onHideControls = {},
                                    translationProgress = particleProgress,
                                    canPick = lyricsShareEnabled,
                                    picking = lyricPicker.picking,
                                    picked = lyricPicker.picks,
                                    onPickLine = lyricPicker.pick,
                                    onTogglePick = lyricPicker.toggle,
                                    centerFocus = true,
                                    hazeState = playerHaze,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    },
                    queuePane = {
                        InlineQueue(
                            queue = queue,
                            currentIndex = queueIndex,
                            autoplayEnabled = autoplayEnabled,
                            controlsLocked = controlsLocked,
                            onJumpTo = onJumpTo,
                            onRemove = onRemoveFromQueue,
                            onMove = onMoveInQueue,
                            onClear = onClearQueue,
                            onLongPress = onOpenQueueMenu,
                            onDragActiveChange = onQueueDragActiveChange,
                            shuffleEnabled = shuffleEnabled,
                            repeatMode = repeatMode,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onToggleAutoplay = onToggleAutoplay,
                            hazeState = playerHaze,
                            modifier = Modifier.fillMaxSize(),
                        )
                    },
                )
            }
        } else {
            // Hanya Apple Music blur: backdrop naik cepat di awal drag. Default dan legacy mesh
            // ikut fade seluruh player (dockHost) seperti semula.
            val backdropDockFadeModifier = if (appleFlight) {
                Modifier.graphicsLayer {
                    alpha = if (docking()) {
                        ((dockMotion?.dockFadeIn(dockT()) ?: 1f) *
                            smootherStep((dockT() / APPLE_BACKDROP_DOCK_RAMP_END).coerceIn(0f, 1f)))
                            .coerceIn(DOCK_FADE_FLOOR, 1f)
                    } else {
                        1f
                    }
                }
            } else {
                Modifier
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { playerBounds = it }
                    .then(if (appleFlight) dockHostBase else dockHost)
                    .background(
                        if (fullArtworkBlurImage == null || legacyMesh) Color.Black else Color.Transparent,
                    ),
            ) {
                // The same blurred still cover the lyrics and queue use, under the
                // main player as well — square or portrait clip, or still art. The
                // banner and the clip each feather their own bottom edge into it.
                // It is one image blurred once per song off the main thread, so
                // nothing here is re-blurred while the player opens, closes or
                // collapses, or while a clip plays over it.
                //
                // Legacy mesh is the whole backdrop on every page, so the lyrics and
                // queue panels must not crossfade the blurred artwork over it. A
                // full-screen Spotify Canvas is its own backdrop until a panel opens.
                // Live blur off: lyrics/queue show a static blur of the clip's last frame,
                // not the legacy mesh. Live blur on: the clip itself stays playing instead.
                // Legacy mesh aktif + canvas non-Spotify (Apple Music): panel lirik/queue
                // memakai mesh legacy, bukan blur cover/frame. Spotify tetap seperti semula.
                // Hanya gaya default: lirik/antrean lagu ber-canvas memakai blur frame terakhir
                // klip. Apple Music memakai blur cover yang sama; legacy mesh punya mesh sendiri.
                val canvasPanelMesh = defaultBackdrop && !tabletArtworkBackdrop && canvas != null &&
                    heroMode && (lyricsOpen || queueOpen) && !liveCanvasPanels &&
                    canvas.source != CanvasSource.SPOTIFY
                // Blur statis dari frame terakhir canvas: tetap tampil selama panel terbuka.
                // Di-key per frame beku: tanpa key, blur dari pembukaan panel sebelumnya
                // masih tersimpan dan tampil dulu (frame basi), lalu dilebur ke blur baru.
                // Itu yang terlihat sebagai perubahan kecerahan dan lompatan.
                val canvasPanelFrameBlur = androidx.compose.runtime.key(canvasPanelFrame) {
                    rememberFullArtworkBlurImage(
                        imageUrl = null,
                        liveFrame = canvasPanelFrame,
                        rejectBlackFrame = false,
                    )
                }
                // Spotify layar penuh, live blur off: alas panel HANYA blur frame beku
                // klipnya sendiri. Cover lagu tidak boleh tampil sama sekali, juga bukan
                // sebagai cadangan selagi blur frame belum siap.
                // Live blur off: Spotify Canvas melebur mulus ke blur frame beku klipnya
                // sendiri, dan cover tampil diam (fade) di header, tidak terbang.
                val spotifyFrameOnly = spotifyCanvasOnPhone &&
                    canvas?.source == CanvasSource.SPOTIFY && !liveCanvasPanels
                // Blur frame ditahan utuh selama panel terbuka dan selama collapse
                // (masuk maupun keluar), tepat di bawah klip yang melebur.
                // Opsi backdrop default: alas panel adalah mesh legacy / blur cover,
                // bukan blur frame beku klip. Klip tetap melebur ke sana.
                val spotifyDefaultBackdrop = spotifyFrameOnly && panelDefaultBackdrop
                val panelBackdropReady = if (spotifyDefaultBackdrop) {
                    legacyMesh || fullArtworkBlurImage != null
                } else {
                    canvasPanelFrameBlur != null
                }
                val spotifyFrameHold = spotifyFrameOnly && !spotifyDefaultBackdrop &&
                    (canvasPanelMesh || collapseStarted) && canvasPanelFrameBlur != null
                // Selama collapse masuk/keluar, backdrop default ditahan di bawah klip
                // yang melebur, seperti blur frame beku ditahan.
                val spotifyDefaultHold = spotifyDefaultBackdrop && collapseStarted
                val canvasMeshAlpha by animateFloatAsState(
                    targetValue = if (spotifyFrameOnly) {
                        if (spotifyFrameHold) 1f else 0f
                    } else if (canvasPanelMesh) 1f else 0f,
                    animationSpec = if (spotifyFrameHold) {
                        // Sudah utuh sebelum klip mulai melebur: tanpa naik pelan.
                        snap()
                    } else {
                        tween(
                            durationMillis = if (canvasPanelMesh) 360 else 600,
                            easing = FastOutSlowInEasing,
                        )
                    },
                    label = "canvasPanelMesh",
                )
                // Live blur off: begitu blur frame beku siap, klip melebur ke sana dengan
                // jamnya sendiri, bukan mengikuti progres panel (yang bisa sudah jauh dan
                // membuat klip hilang mendadak). Saat panel menutup, p() yang memimpin.
                val spotifyFrameHandoff by animateFloatAsState(
                    targetValue = if (
                        spotifyFrameOnly && (lyricsOpen || queueOpen) && panelBackdropReady
                    ) 0f else 1f,
                    animationSpec = if (spotifyFrameOnly && (lyricsOpen || queueOpen)) {
                        tween(durationMillis = 240, easing = FastOutSlowInEasing)
                    } else {
                        snap()
                    },
                    label = "spotifyFrameHandoff",
                )
                val spotifyDefaultPanels = spotifyCanvasOnPhone &&
                    canvas?.source == CanvasSource.SPOTIFY && !liveCanvasPanels &&
                    (lyricsOpen || queueOpen)
                val legacyMeshBackdrop = !tabletArtworkBackdrop &&
                    (!spotifyCanvasPresentation || spotifyDefaultPanels || spotifyDefaultHold) &&
                    legacyMesh && !canvasPanelMesh
                val fullArtworkBackdropAlpha by animateFloatAsState(
                    targetValue = if (
                        // Tetap penuh di bawah blur panel (canvasPanelMesh): panel naik di
                        // atasnya, tidak bersilang. Dua lapisan setengah transparan yang
                        // bertukar meninggalkan titik tembus yang terlihat sebagai blink.
                        !legacyMeshBackdrop && !canvasPanelMesh && !spotifyFrameHold &&
                        (tabletArtworkBackdrop || fullArtworkBlurImage != null) &&
                        (!spotifyCanvasPresentation || lyricsOpen || queueOpen || spotifyDefaultHold ||
                            mixing || crossfading || clipDimmed || dissolve.fullFrame != null)
                    ) 1f else 0f,
                    // Selagi frame canvas menutup layar, backdrop sudah harus utuh di
                    // bawahnya; kalau masih naik pelan, bagian bawah terlihat gelap
                    // lalu terang saat frame memudar.
                    animationSpec = if (dissolve.fullFrame != null || spotifyDefaultPanels || spotifyDefaultHold) {
                        snap()
                    } else {
                        tween(durationMillis = 360, easing = FastOutSlowInEasing)
                    },
                    label = "fullArtworkBackdropCrossfade",
                )
                if (legacyMeshBackdrop) {
                    // v1.5's backdrop, restored verbatim: no seam, because the blobs
                    // are not anchored to anything on screen — they fill the player and
                    // the artwork simply sits on top of them. Keyed on the track, so
                    // they drift when the player opens and on every skip, then rest.
                    // Position ticks recompose this screen twice a second and must not
                    // drag a full-screen blur along with them, which is why the palette
                    // is passed as one immutable value.
                    MeshGradientBackground(
                        palette = (if (panelBackdropAsStill) coverMeshPalette else meshPalette)
                            ?: rememberArtworkColors(remoteArt, canvasFrame),
                        trackKey = song.videoId,
                        continuous = true,
                        driftMillis = 20_000,
                        colorFadeMillis = if (mixing || crossfading) {
                            mixFadeMs.toInt().coerceIn(1_500, 60_000)
                        } else {
                            3_500
                        },
                        matchSeam = (fullBleedArt || canvasHero) && heroMode && !lyricsOpen && !queueOpen && !queueShowing,
                        // Klip sedang tampil atau player sedang bergerak (minimize/expand):
                        // blob diam supaya blur layar penuh tidak digambar ulang tiap frame.
                        paused = (canvas != null && canvasRendered) || dockMoving || collapseStarted,
                        modifier = Modifier.graphicsLayer { alpha = 1f - fullArtworkBackdropAlpha },
                    )
                    // Sambungan tepi cover tetap tampil di lagu ber-canvas (canvasHero)
                    // walau "Sampul layar penuh" dimatikan; tanpa canvas tetap ikut setelan.
                    if ((fullBleedArt || canvasHero) && heroMode) {
                        val edgeAlpha by animateFloatAsState(
                            targetValue = if (!lyricsOpen && !queueOpen) 1f else 0f,
                            animationSpec = tween(durationMillis = 300),
                            label = "coverEdgeTint",
                        )
                        CoverEdgeBackdrop(
                            edge = meshPalette?.edge.orEmpty(),
                            tint = meshPalette?.takeUnless { it.light }?.colors?.firstOrNull(),
                            // Selama mix, warna tepi tidak lagi dibaca dari frame klip lama;
                            // ia mengikuti palet cover tujuan, sama dengan mesh di atasnya.
                            frame = { if (mixing || crossfading || clipDimmed) null else canvasEdgeFrame },
                            smoothMillis = if (mixing || crossfading) {
                                (mixFadeMs / 3f).coerceIn(500f, 4_000f)
                            } else {
                                null
                            },
                            frozen = dockMoving || collapseStarted,
                            seam = {
                                with(density) {
                                    heroHeight.toPx() +
                                        CanvasFadeTuning.offset().coerceAtLeast(0f).dp.toPx()
                                }
                            },
                            modifier = Modifier.graphicsLayer {
                                // Follows the finger while the queue sleeve is dragged;
                                // edgeAlpha still handles the button and lyrics.
                                // Sama dengan fade backdrop blur: sambungan tepi cover sudah
                                // penuh di awal drag, bukan baru muncul saat player penuh.
                                alpha = (1f - fullArtworkBackdropAlpha) *
                                    minOf(edgeAlpha, 1f - queueSlide.floatValue)
                            },
                        )
                    }
                }
                if (canvasMeshAlpha > 0.001f || (appleDock && canvasPanelMesh && !spotifyFrameOnly)) {
                    FullArtworkBlurBackdrop(
                        image = if (spotifyFrameOnly && !spotifyDefaultBackdrop) canvasPanelFrameBlur
                            else canvasPanelFrameBlur ?: fullArtworkBlurImage,
                        motionSource = if (!appleDock) {
                            null
                        } else if (spotifyFrameOnly && !spotifyDefaultBackdrop) {
                            canvasPanelFrame
                        } else {
                            canvasPanelFrame ?: fullArtworkSourceImage
                        },
                        modifier = backdropDockFadeModifier.graphicsLayer {
                            // Non-Spotify: ikut progres panel (jari/animasi), bukan tween
                            // waktu, supaya naik dan turun seirama dengan sambungan canvas.
                            alpha = if (spotifyFrameOnly || !appleDock) {
                                canvasMeshAlpha
                            } else {
                                smootherStep(p().coerceIn(0f, 1f))
                            }
                        },
                        appleMusicStyle = appleDock,
                    )
                }
                fullArtworkBlurContent(
                    backdropDockFadeModifier.graphicsLayer { alpha = fullArtworkBackdropAlpha },
                )

                // Sambungan canvas: cerminan blur tepat di bawah video,
                // di atas latar bersama. Satu lapisan yang
                // sama dipakai saat di-drag dan saat diam. Cover statis tidak memakainya.
                // Disimpan dulu, dipanggil setelah klip video supaya berada di atasnya.
                val canvasExtension: @Composable () -> Unit = {
                if (appleCanvasHero || extensionLeaving.value) {
                    // Strip wash datang dari builder bersama di atas: dibangun sekali di
                    // worker dari frame klip terbaru, bukan di main thread di sini.
                    // Pergantian strip dilebur ~2 frame (APPLE_MOTION_BLEND_MS), dan
                    // hasilnya hanya dibaca di draw phase — strip baru tidak
                    // merekomposisi apa pun.
                    val shownStrip = shownExtensionStrip
                    LaunchedEffect(canvas?.url) {
                        snapshotFlow { liveWashStrip.value }.collectLatest { next ->
                            if (next == null) return@collectLatest
                            val from = shownStrip.value
                            if (from == null || from === next) {
                                shownStrip.value = next
                                return@collectLatest
                            }
                            // Lagu/mix berganti: dari strip yang tampil saat peralihan mulai ke
                            // strip terbaru, berbasis waktu dan tidak menumpuk tiap strip baru,
                            // jadi warna sambungan melebur mulus seperti mesh legacy.
                            val switchStartNs = extensionSwitchStartNs.value
                            val switchMs = extensionSwitchMs.value
                            if (switchStartNs != extensionAnchorFor[0]) {
                                extensionAnchorFor[0] = switchStartNs
                                extensionAnchor[0] = from
                            }
                            val anchor = extensionAnchor[0] ?: from
                            if (switchMs > 0L && System.nanoTime() - switchStartNs < switchMs * 1_000_000L) {
                                while (true) {
                                    val progress = ((System.nanoTime() - switchStartNs) / 1_000_000f / switchMs)
                                        .coerceIn(0f, 1f)
                                    val target = liveWashStrip.value ?: next
                                    shownStrip.value = blendMotionStrips(anchor, target, smootherStep(progress))
                                    if (progress >= 1f) break
                                    androidx.compose.runtime.withFrameNanos { }
                                }
                                return@collectLatest
                            }
                            val startNs = androidx.compose.runtime.withFrameNanos { it }
                            while (true) {
                                val nowNs = androidx.compose.runtime.withFrameNanos { it }
                                // Strip baru ditimpa tiap 42 ms; ~2 frame peleburan cukup
                                // untuk menghaluskan tanpa membuat blur tertinggal dari klip.
                                val t = ((nowNs - startNs) / 1_000_000f / APPLE_MOTION_BLEND_MS).coerceIn(0f, 1f)
                                shownStrip.value = blendMotionStrips(from, next, t)
                                if (t >= 1f) break
                            }
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(backdropDockFadeModifier)
                            .drawWithContent {
                                extensionLayer.record { this@drawWithContent.drawContent() }
                                // Di luar docking alpha lapisan selalu penuh; portal yang
                                // mengaturnya selama docking.
                                if (!docking()) extensionLayer.alpha = 1f
                                // Selagi docking, portal player menggambarnya di atas sleeveLayer.
                                if (!docking() && CanvasFadeTuning.layerOn(CanvasFadeTuning.layerExtension)) {
                                    drawLayer(extensionLayer)
                                }
                            }
                            .graphicsLayer {
                                // Memudar habis bersama hilangnya video (p = 0.5) agar tidak bertabrakan
                                // dengan FullArtworkBlurBackdrop halaman lirik/queue di belakangnya.
                                val collapse = maxOf(p(), queueSlide.floatValue).coerceIn(0f, 1f)
                                // growBox: sambungan ikut klip yang tumbuh, jadi memudar sepanjang
                                // collapse (habis di p = 1, saat blur dan dim klip penuh), bukan
                                // habis di p = 0.5 yang membuka tepi bawah klip tanpa blur.
                                alpha = if (growBox) {
                                    (1f - collapse).coerceIn(0f, 1f)
                                } else {
                                    AppleCanvasFade.video(collapse)
                                }
                                compositingStrategy = CompositingStrategy.Offscreen
                                // Sambungan menempel di sleeve yang mengecil, jadi tidak perlu
                                // habis di p = 0.5; memudar sampai sleeve sudah kecil.
                                if (!liveCanvasPanels) {
                                    alpha = AppleCanvasFade.extension(collapse)
                                }
                                // Live blur panel + klip portrait: klip tetap tampil dan di-blur
                                // live, jadi sambungan ikut tampil dan di-blur sama besar (radius
                                // dan kurva sama dengan blurPx klip), bukan memudar di p = 0.5
                                // yang membuka tepi bawah klip.
                                if (liveCanvasPanels && !growBox) {
                                    alpha = 1f
                                    // Same radius as the clip's own blur: base * blurScale, rounded per 2px.
                                    val extensionBlurPx = (
                                        CANVAS_PANEL_BLUR_DP.dp.toPx() *
                                            smootherStep(p().coerceIn(0f, 1f)) *
                                            CanvasFadeTuning.blurScale.floatValue
                                        ).let { if (it < 0.5f) 0f else (it / 2f).roundToInt() * 2f }
                                    renderEffect = if (extensionBlurPx > 0.5f) {
                                        BlurEffect(extensionBlurPx, extensionBlurPx, TileMode.Clamp)
                                    } else {
                                        null
                                    }
                                }
                            }
                            .graphicsLayer {
                                alpha = extensionReveal * extensionLeaveAlpha.floatValue
                            }
                            .drawBehind {
                                val liveStrip = shownStrip.value ?: liveWashStrip.value ?: run {
                                    extDbg("draw SKIP strip=null")
                                    return@drawBehind
                                }
                                val extensionTint = liveStrip.tint
                                val image = liveStrip.image
                                if (playerBounds.width <= 0 || image.width <= 0) return@drawBehind
                                val docked = docking() && dockFrame.sleeve.height > 0f
                                // Cover mengecil ke header / tumbuh dari header (live blur mati):
                                // sambungan ikut kotak sleeve seperti saat docking mini player,
                                // bukan digambar di tinggi banner sementara cover masih kecil.
                                val collapsing = !docked && !liveCanvasPanels && p() > 0f &&
                                    dockFrame.sleeve.height > 0f
                                // Saat collapse hanya tepi atas yang mengikuti dasar sleeve; lebar dan
                                // tepi bawah tetap layar penuh seperti saat diam, jadi tidak ada tepi
                                // bawah tajam dan tidak ada lonjakan ketika p mencapai 0.
                                val dragging = docked
                                // Selagi morph, sambungan blur selebar cover dan turun sampai tepi
                                // bawah panel, supaya bagian bawah tidak kosong.
                                val fillPanel = if (docked && swiftMorph && dock != null) {
                                    dock.panelBounds(Size(playerBounds.width.toFloat(), playerBounds.height.toFloat()))
                                } else {
                                    null
                                }
                                val left = if (docked) dockFrame.portalLeft else 0f
                                val top = if (docked || collapsing) dockFrame.portalTop else 0f
                                val width = if (docked) dockFrame.sleeve.width else size.width
                                // Selagi docking, bagian di bawah cover tumbuh bertahap ke tinggi layar
                                // (sama dengan saat diam), bukan muncul/hilang sekaligus di batas docking.
                                val dockExtend = if (docked) {
                                    smootherStep(((dockT() - 0.55f) / 0.45f).coerceIn(0f, 1f))
                                } else {
                                    1f
                                }
                                val sleeveBottom = top + dockFrame.sleeve.height
                                val bottom = fillPanel?.height ?: if (docked) {
                                    sleeveBottom + (size.height - sleeveBottom).coerceAtLeast(0f) * dockExtend
                                } else {
                                    size.height
                                }
                                // Tepi bawah thumbnail (banner). Selama mix/crossfade klip dipadamkan
                                // dan yang tampil adalah cover diam setinggi banner, sedangkan klip
                                // portrait 3:4 lebih tinggi. Kalau sambungan tetap di tinggi klip, ia
                                // jatuh di bawah tepi thumbnail sehingga tepi cover tampak tajam.
                                val stillBaseHeight =
                                    (stillBottomPx().takeIf { it > 0f } ?: heroHeight.toPx()) +
                                        CanvasFadeTuning.offset().coerceAtLeast(0f).dp.toPx()
                                val clipBaseHeight = if (canvasAspect > 0f && canvasAspect < 1f) {
                                    size.width / canvasAspect
                                } else {
                                    stillBaseHeight
                                }
                                // Mengikuti pemudaran klip (clipMixFade), dibaca di fase gambar:
                                // tepi sambungan turun-naik mulus bersama klip, tanpa lompatan.
                                val liveBaseHeight = stillBaseHeight +
                                    (clipBaseHeight - stillBaseHeight) * clipMixFade.value.coerceIn(0f, 1f)
                                // Selagi memudar (lagu tanpa canvas) tinggi terakhir klip ditahan,
                                // supaya sambungan tidak melompat naik sebelum hilang.
                                if (appleCanvasHero) extensionBaseHold[0] = liveBaseHeight
                                val restBase =
                                    if (appleCanvasHero || extensionBaseHold[0] <= 0f) liveBaseHeight
                                    else extensionBaseHold[0]
                                // Next/prev: frame klip yang ditahan (dissolve.fullFrame) menutup layar
                                // dengan tepi bawahnya sendiri. Sambungan dipasang tepat di tepi itu,
                                // lalu turun mulus ke tinggi normal selagi frame memudar.
                                val heldImage = dissolve.fullFrame
                                val heldClip = dissolve.fullFrameClip
                                val heldBottom = if (
                                    heldImage != null && heldClip != null &&
                                    dissolve.fullProgress < 1f && heldImage.width > 0 && heldImage.height > 0
                                ) {
                                    if (heldClip.portrait) {
                                        val heldAspect = heldImage.width.toFloat() / heldImage.height
                                        minOf(size.width, size.height * heldAspect) / heldAspect
                                    } else {
                                        minOf(heldClip.bannerHeightPx, size.height)
                                    }
                                } else {
                                    0f
                                }
                                val baseHeight = if (heldBottom > 0f) {
                                    heldBottom + (restBase - heldBottom) *
                                        smootherStep(dissolve.fullProgress.coerceIn(0f, 1f))
                                } else {
                                    restBase
                                }
                                // Klip hero tumbuh ke layar penuh mengikuti p() (growBox), jadi
                                // sambungan blur ikut turun bersama tepi bawah klip, bukan diam
                                // di tinggi banner sementara klipnya memanjang di bawahnya.
                                val growProgress = if (growBox && !dragging) p().coerceIn(0f, 1f) else 0f
                                val restHeight = baseHeight +
                                    (size.height - baseHeight).coerceAtLeast(0f) * growProgress
                                val coverBottom = if (collapsing) {
                                    dockFrame.portalTop + dockFrame.sleeve.height
                                } else {
                                    top + restHeight * width / playerBounds.width
                                }
                                // player_motion_barrier_margin = -150dp
                                val overlap = minOf(150.dp.toPx(), (coverBottom - top) * 0.5f)
                                // Dibulatkan ke piksel utuh: tepi atas pecahan menyisakan baris
                                // setengah-terhapus oleh masker busur, tampak sebagai garis tipis
                                // gelap di atas video (paling jelas saat panel digeser).
                                val start = kotlin.math.floor(coverBottom - overlap)
                                if (bottom - start < 1f || width < 1f) return@drawBehind

                                // Selagi morph dipakai satu gradien warna yang murah. Di 30%
                                // terakhir blur penuh melebur masuk, tidak muncul mendadak.
                                val detail = if (docked && swiftMorph) {
                                    smootherStep(((dockT() - 0.7f) / 0.3f).coerceIn(0f, 1f))
                                } else {
                                    1f
                                }
                                if (detail < 1f) {
                                    val edge = coverBottom.coerceIn(start, bottom)
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            1f to extensionTint,
                                            startY = start,
                                            endY = edge + 1f,
                                        ),
                                        topLeft = Offset(left, start),
                                        size = Size(width, bottom - start),
                                        alpha = 1f - detail,
                                    )
                                    if (detail <= 0f) return@drawBehind
                                }

                                // Gradien keterbacaan: warna #171717 alpha 0.70 x
                                // gradien [#33ffffff, transparan, putih] pada stop [0, 0.2, 1.0] di
                                // seluruh container. Alpha efektif: 0.14 di atas, 0 di 20% tinggi,
                                // lalu naik linear ke 0.70 di dasar. Urutan z: legibility <
                                // blur < color overlay, jadi digambar sebelum blur dan di luar
                                // masker busur.
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color(0xFF171717).copy(alpha = 0.14f),
                                        0.2f to Color(0xFF171717).copy(alpha = 0f),
                                        1f to Color(0xFF171717).copy(alpha = 0.70f),
                                        startY = top,
                                        endY = bottom,
                                    ),
                                    topLeft = Offset(left, top),
                                    size = Size(width, bottom - top),
                                    alpha = detail,
                                )

                                // Strip blur + tint + masker busur dalam satu layer terpisah, supaya
                                // DstIn hanya memotong lapisan ini dan tidak menghapus legibility.
                                drawContext.canvas.saveLayer(
                                    androidx.compose.ui.geometry.Rect(left, start - 2f, left + width, bottom),
                                    androidx.compose.ui.graphics.Paint().apply { alpha = detail },
                                )

                                // motion_blur: strip 1/8 terbawah, dicerminkan, lebar 1.25x.
                                val stripHeight = if (liveStrip != null) {
                                    image.height
                                } else {
                                    (image.height / 8).coerceAtLeast(2).coerceAtMost(image.height)
                                }
                                val blurWidth = width * 1.25f
                                val blurLeft = left - width * 0.125f
                                clipRect(left, start, left + width, bottom) {
                                    // BitmapShader diskalakan ke seluruh tinggi view (start..bottom)
                                    // dengan baris terbawah strip tepat di tepi bawah cover, TileMode MIRROR,
                                    // dan view dibalik (scaleY = -1). Hasilnya simetris terhadap coverBottom:
                                    // satu sapuan blur halus, bukan salinan cover.
                                    val viewH = (bottom - start).coerceAtLeast(1f)
                                    val dstW = blurWidth.roundToInt().coerceAtLeast(1)
                                    val dstH = viewH.roundToInt().coerceAtLeast(1)
                                    val srcTop = image.height - stripHeight
                                    // Semua tepi dibulatkan ke piksel utuh dan pivot flip tepat di tengah rect
                                    // bawah, supaya dua gambar bertemu di cb tanpa celah anti-alias (garis lurus).
                                    val cb = coverBottom.roundToInt()
                                    // Di atas tepi bawah cover: strip tegak, baris terbawah di coverBottom.
                                    drawImage(
                                        image = image,
                                        srcOffset = IntOffset(0, srcTop),
                                        srcSize = IntSize(image.width, stripHeight),
                                        dstOffset = IntOffset(blurLeft.roundToInt(), cb - dstH),
                                        dstSize = IntSize(dstW, dstH),
                                        filterQuality = FilterQuality.High,
                                    )
                                    // Di bawah tepi bawah cover: strip dibalik, baris terbawah di coverBottom.
                                    scale(1f, -1f, Offset(left + width / 2f, cb + dstH / 2f)) {
                                        drawImage(
                                            image = image,
                                            srcOffset = IntOffset(0, srcTop),
                                            srcSize = IntSize(image.width, stripHeight),
                                            dstOffset = IntOffset(blurLeft.roundToInt(), cb),
                                            dstSize = IntSize(dstW, dstH),
                                            filterQuality = FilterQuality.High,
                                        )
                                    }
                                }

                                // Tepi atas sambungan mengikuti busur sagitta (bentuk U/V halus, tanpa kolom).
                                // Masker penuh tepat di tepi bawah video (coverBottom), landai 75dp di
                                // tengah dan 150dp di tepi kiri-kanan, tanpa digeser ke atas.
                                val sagitta = (overlap * 0.5f).coerceAtLeast(1f)
                                val r0 = (width * width) / (8f * sagitta) + sagitta * 0.5f
                                val r1 = r0 + sagitta
                                val solidAt = coverBottom
                                val arcCenterY = solidAt - r1
                                val innerStop = (r0 / r1).coerceIn(0f, 0.999f)
                                // Overlay gradien warna: lapisan terpisah yang mulai di tepi bawah
                                // video, bukan 150dp di atasnya, dengan gradien
                                // 0..0.4 dari tingginya. Jadi blur di atas dan sedikit di bawah cover tetap
                                // terlihat lalu melebur halus ke warna solid.
                                val overlayTop = coverBottom.coerceIn(start, bottom)
                                if (bottom - overlayTop > 1f) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            0.7f to extensionTint.copy(alpha = 204f / 255f),
                                            0.9f to extensionTint.copy(alpha = 242f / 255f),
                                            1f to extensionTint,
                                            startY = overlayTop,
                                            endY = overlayTop + (bottom - overlayTop) * 0.4f,
                                        ),
                                        topLeft = Offset(left, overlayTop),
                                        size = Size(width, bottom - overlayTop),
                                    )
                                }

                                // Landai dibuat melengkung (bukan linear) supaya ujung busur tidak bergaris.
                                val maskStops = Array(13) { index ->
                                    val t = index / 12f
                                    (innerStop + (1f - innerStop) * t) to
                                        Color.Black.copy(alpha = smootherStep(t))
                                }
                                drawRect(
                                    brush = Brush.radialGradient(
                                        0f to Color.Transparent,
                                        *maskStops,
                                        center = Offset(left + width * 0.5f, arcCenterY),
                                        radius = r1,
                                    ),
                                    // 2px lebih ke atas dari konten: baris batas ikut terhapus penuh.
                                    topLeft = Offset(left, start - 2f),
                                    size = Size(width, bottom - start + 2f),
                                    blendMode = BlendMode.DstIn,
                                )

                                // Akhir layer blur: masker busur sudah diterapkan, legibility tetap utuh.
                                drawContext.canvas.restore()

                                drawRect(
                                    brush = DITHER_BRUSH,
                                    topLeft = Offset(left, start),
                                    size = Size(width, bottom - start),
                                    alpha = detail,
                                )
                            },
                    )
                }
                }

                // Mount once, behind the controls. A known portrait aspect changes the
                // invisible view to full-player bounds before its first frame is shown.
                PlayerBoxSlice(modifier = if (appleFlight) dockUiFadeModifier else Modifier) {
                if (heroMode && heroHeight > 0.dp) {
                    heroClipMounted?.let { clip ->
                        val stillStart = remember(clip.url) { stillAtMount() }
                        // Follows the panel collapse itself, read at draw time, so the blur
                        // is complete by the time the lyrics or queue appear instead of
                        // waiting on a recomposition and a separate animation.
                        // Dibaca di composition lalu ditangkap sebagai nilai (bukan State
                        // delegasi), supaya lambda berubah tepat saat panel dibuka/ditutup
                        // dan blok update AndroidView menerapkan blur sinkron di frame yang
                        // sama, bukan lewat handler.post yang bisa terlambat.
                        // Blur dan dim mengikuti progres collapse yang sama (0..1, dua arah),
                        // jadi naik dan turun mulus tanpa lonjakan saat panel dibuka/ditutup.
                        val panelBlur: () -> Float = {
                            if (!liveCanvasPanels) 0f
                            else smootherStep(p().coerceIn(0f, 1f))
                        }
                        // Fade bawah klip hero menghilang bertahap seiring klip memenuhi layar.
                        val fadeScale: () -> Float = if (growBox) {
                            ({ 1f - smootherStep(p().coerceIn(0f, 1f)) })
                        } else {
                            ({ 1f })
                        }
                        CanvasArtworkPlayer(
                            canvas = clip,
                            isPlaying = isPlaying,
                            // Paused for the whole collapse into the queue/lyrics panel
                            // and back, not just once it hands off to the still frame at
                            // p >= 0.5 — see [CanvasArtworkPlayer.pausedForTransition].
                            // And for the whole trip to or from the mini player.
                            //
                            // The panels asked first: a collapse a tap asked for is
                            // paused from the tap, and this screen doesn't then listen
                            // for the sleeve's first frame of movement as well.
                            //
                            // Not for the drawers, popups and ⋯ menu over a
                            // full-screen Spotify Canvas, though: that is the whole
                            // screen, and keeps playing under them, blurred live.
                            pausedForTransition = mixHoldInMix ||
                                (!liveCanvasPanels && (lyricsOpen || queueOpen)) ||
                                (videoHeld && (swiftMorph || CanvasFadeTuning.pausesWhileDocking())) ||
                                queueDragging ||
                                (collapseStarted && !(liveCanvasPanels && (lyricsOpen || queueOpen))) ||
                                (liveCanvasPanels && !clipFullscreen && (lyricsOpen || queueOpen) && !collapseDone) ||
                                (overlayOpen.value && !clipFullscreen) || artistPopupOpen,
                            // Spotify's 9:16 Canvas is the phone background, so it
                            // covers every edge. Other providers retain the contained
                            // portrait treatment introduced for motion cover art.
                            contentMode = if (clipFullscreen || (clipFillsPanels && !clipPortrait)) {
                                CanvasContentMode.CROP
                            } else {
                                CanvasContentMode.FIT_PORTRAIT
                            },
                            alignPortraitTop = clipPortrait,
                            onAspectRatioChanged = { if (it > 0f) canvasAspect = it },
                            portraitRevealBounds = playerBounds,
                            // Gone by the half, where [heroClip] lets it go — and the
                            // still sleeve collapsing over it takes exactly the cover
                            // this gives up, so the two never leave a gap or a pop
                            // between them.
                            // And with the rest of the player as it docks: a
                            // TextureView doesn't reliably take the fade from a
                            // Compose layer around it.
                            //
                            // Out of sight altogether while its still stands in for it.
                            presentationAlpha = {
                                if (!CanvasFadeTuning.layerOn(CanvasFadeTuning.layerVideo) ||
                                    stillTakesOver() ||
                                    (dockMoving && !clipFullscreen && !(liveCanvasPanels && (lyricsOpen || queueOpen)))
                                ) 0f
                                else (
                                    if (liveCanvasPanels && (lyricsOpen || queueOpen || clipHeldForPanels)) 1f
                                    else if (clipFullscreen) {
                                        // Spotify layar penuh: frame melebur lebih awal langsung
                                        // ke backdrop, tanpa bercampur dengan cover statis.
                                        // Live blur off: klip bertahan utuh sampai blur
                                        // frame beku-nya siap, lalu melebur ke sana.
                                        if (spotifyFrameOnly && (lyricsOpen || queueOpen)) minOf(spotifyFrameHandoff, queueReleaseAlpha)
                                        else 1f - smootherStep(((p() - 0.05f) / 0.55f).coerceIn(0f, 1f))
                                    } else AppleCanvasFade.video(p())
                                    ) * dockFade() * clipMixFade.value
                            },
                            // A full-screen Spotify Canvas holds its frame for a beat
                            // once the player has come all the way up, rather than
                            // setting off with the end of the movement.
                            resumeDelayMs = if (clipFullscreen) SPOTIFY_CANVAS_RESUME_DELAY_MS else 0L,
                            startPositionMs = stillStart?.positionMs ?: 0L,
                            // Overlay klip tujuan masih menutupi dengan frame yang sama: muncul
                            // seketika agar tidak ada celah transparan saat dua klip bersilang.
                            revealInstantly = stillStart != null || mixHoldPost,
                            // Live blur on: the clip keeps playing under the panel and the
                            // still is never shown there, so a per-frame PixelCopy loop would
                            // only stall the render thread and delay the blur.
                            captureStill = stillMoving && !clipFullscreen &&
                                !(liveCanvasPanels && collapseDone && (lyricsOpen || queueOpen) && !dockMoving),
                            onStillCaptured = onStillCaptured,
                            onResumed = onClipResumed,
                            frameGrab = if (clipFullscreen) fullFrameGrab else canvasFrameGrab,
                            onRenderedChanged = { canvasRendered = it },
                            // Frames only for the legacy mesh, the one backdrop still
                            // tinted off the clip.
                            frameCapturePx = when {
                                legacyMesh -> CANVAS_FRAME_CAPTURE_PX
                                !clipFullscreen -> LIVE_BLUR_CAPTURE_PX
                                else -> 0
                            },
                            onFrameCaptured = {
                                if (!clipFullscreen && !tabletArtworkBackdrop &&
                                    !lyricsOpen && !queueOpen && !queueDragging &&
                                    !dockMoving && !collapseStarted
                                ) acceptCanvasFrame(it)
                            },
                            // The full-screen Spotify video has no mesh to re-tint.
                            // Keeping this null also removes the old three-second GPU
                            // readback cadence from this provider alone.
                            refreshFrameEveryMs = if (
                                clipFullscreen || tabletArtworkBackdrop || lyricsOpen || queueOpen ||
                                queueDragging || dockMoving || collapseStarted
                            ) {
                                null
                            } else {
                                meshRefreshMs
                            },
                            onCoverChanged = { canvasCover.floatValue = it },
                            bottomFade = when {
                                appleCanvasHero -> 0f
                                clipFullscreen -> 0f
                                growBox -> HERO_FADE_FRACTION
                                clipPortrait -> clipFadeFraction
                                clipFillsPanels -> 0f
                                else -> HERO_FADE_FRACTION
                            },
                            bottomFadeScale = fadeScale,
                            bottomFadeEndPx = if (clipPortrait) with(density) { clipBottom.toPx() }
                                else null,
                            // Blur on the TextureView itself, not a Compose layer over it.
                            blurPx = { with(density) { CANVAS_PANEL_BLUR_DP.dp.toPx() } * panelBlur() },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .then(
                                    if (growBox) {
                                        Modifier.fillMaxWidth().layout { measurable, constraints ->
                                            val full = constraints.maxHeight
                                            val hero = (heroHeight + CanvasFadeTuning.offset().coerceAtLeast(0f).dp)
                                                .roundToPx().coerceIn(0, full)
                                            val h = (hero + (full - hero) * p().coerceIn(0f, 1f)).roundToInt()
                                            val placeable = measurable.measure(
                                                constraints.copy(minHeight = h, maxHeight = h),
                                            )
                                            layout(placeable.width, h) { placeable.place(0, 0) }
                                        }
                                    } else if (clipFullscreen || clipPortrait || clipFillsPanels) Modifier.fillMaxSize()
                                    else Modifier.fillMaxWidth().height(
                                        heroHeight + CanvasFadeTuning.offset().coerceAtLeast(0f).dp,
                                    ),
                                )
                                .drawWithContent {
                                    drawContent()
                                    // Live blur off: klip beku menggelap ke tingkat backdrop selagi
                                    // melebur, jadi tidak ada lonjakan kecerahan saat bertukar.
                                    val dimAmount = if (liveCanvasPanels) {
                                        panelBlur()
                                    } else if (spotifyFrameOnly && (lyricsOpen || queueOpen)) {
                                        1f - spotifyFrameHandoff
                                    } else {
                                        0f
                                    }
                                    if (dimAmount > 0f) {
                                        val dimFade = when {
                                            clipFullscreen -> 0f
                                            growBox -> HERO_FADE_FRACTION * (1f - smootherStep(p().coerceIn(0f, 1f)))
                                            clipPortrait -> clipFadeFraction
                                            clipFillsPanels -> 0f
                                            else -> HERO_FADE_FRACTION
                                        }
                                        if (dimFade <= 0.001f) {
                                            drawRect(Color.Black.copy(alpha = CANVAS_PANEL_DIM * dimAmount))
                                        } else {
                                            // Dim mengikuti fade bawah klip (kurva smootherStep yang
                                            // sama), supaya tidak ada tepi flat di batas kotak hero
                                            // saat panel lirik/antrean menutup.
                                            val fadeEnd = if (clipPortrait) {
                                                clipBottom.toPx().coerceIn(1f, size.height)
                                            } else {
                                                size.height
                                            }
                                            val fadeStart = fadeEnd * (1f - dimFade.coerceAtMost(1f))
                                            val dimAlpha = CANVAS_PANEL_DIM * dimAmount
                                            val steps = 8
                                            val stops = Array(steps + 1) { i ->
                                                val t = i / steps.toFloat()
                                                val y = fadeStart + (fadeEnd - fadeStart) * t
                                                (y / size.height).coerceIn(0f, 1f) to
                                                    Color.Black.copy(alpha = dimAlpha * (1f - smootherStep(t)))
                                            }
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    0f to Color.Black.copy(alpha = dimAlpha),
                                                    *stops,
                                                    1f to Color.Transparent,
                                                ),
                                            )
                                        }
                                    }
                                }
                                .hazeSource(playerHaze),
                        )
                    }
                }
                // Klip lagu tujuan: dibekukan di frame awalnya, dilebur di atas klip lagu lama
                // selama mix, lalu diserahkan ke klip lagu baru. Dimuat sejak mix mendekat
                // (alpha 0) supaya frame awalnya sudah siap saat mix mulai.
                val mixHeld = mixIncoming
                if (mixHeld != null && !mixHeld.done && heroMode && heroHeight > 0.dp &&
                    !clipFullscreen && (mixPrepNear || mixActive || mixHeld.videoId == song.videoId)
                ) {
                    DisposableEffect(mixHeld) { onDispose { mixHeld.ready = false } }
                    val incomingPortrait = mixHeld.aspect > 0f && mixHeld.aspect < 1f
                    CanvasArtworkPlayer(
                        canvas = mixHeld.clip,
                        isPlaying = false,
                        // isPlaying diabaikan player Android; tanpa ini klip tujuan terus
                        // berputar selama mix lalu melompat ke frame awal saat serah-terima.
                        pausedForTransition = true,
                        contentMode = CanvasContentMode.FIT_PORTRAIT,
                        alignPortraitTop = incomingPortrait,
                        onAspectRatioChanged = { if (it > 0f) mixHeld.aspect = it },
                        portraitRevealBounds = playerBounds,
                        presentationAlpha = {
                            if (!CanvasFadeTuning.layerOn(CanvasFadeTuning.layerVideo) ||
                                stillTakesOver() || dockMoving || lyricsOpen || queueOpen
                            ) {
                                0f
                            } else {
                                AppleCanvasFade.video(p()) * dockFade() *
                                    (if (mixHeld.videoId == song.videoId) mixOverlayOut.value else mixOverlayIn.value)
                            }
                        },
                        onRenderedChanged = { mixHeld.ready = it },
                        // Warna backdrop ikut frame awal lagu tujuan selama mix, sehingga
                        // peralihannya berjalan sepanjang mix dan bukan setelah selesai.
                        frameCapturePx = if (legacyMesh) CANVAS_FRAME_CAPTURE_PX else LIVE_BLUR_CAPTURE_PX,
                        onFrameCaptured = { frame ->
                            mixHeld.frame = frame
                            if (mixActive) {
                                if (legacyMesh) canvasFrame = frame else canvasEdgeFrame = frame
                            }
                        },
                        bottomFade = when {
                            appleCanvasHero -> 0f
                            incomingPortrait -> clipFadeFraction
                            else -> HERO_FADE_FRACTION
                        },
                        bottomFadeEndPx = if (incomingPortrait) with(density) { clipBottom.toPx() } else null,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .then(
                                if (incomingPortrait) {
                                    Modifier.fillMaxSize()
                                } else {
                                    Modifier.fillMaxWidth().height(
                                        heroHeight + CanvasFadeTuning.offset().coerceAtLeast(0f).dp,
                                    )
                                },
                            ),
                    )
                }
                }

                canvasExtension()

                // Live blur on: the clip itself is blurred live on its TextureView; no static still.

                // Popup debug untuk menyetel fade bawah klip secara langsung.
                if (CanvasFadeTuning.unlocked.value && !dockMoving && !lyricsOpen && !queueOpen) {
                    CanvasFadeDebugTuner(
                        canvasActive = heroClipMounted != null || fullBleedArt,
                        hideVolume = hideVolumeBar,
                        lyricStrip = lyricStripEnabled,
                        lyricStripAvailable = syncedLyricsEnabled,
                        onClearCanvas = {
                            PlayerPlatform.host.forgetCanvas(song)
                            CanvasFadeTuning.refreshTick.intValue++
                        },
                    )
                }

                // Frame terakhir Spotify Canvas layar penuh, di atas latar dan di
                // bawah kontrol. Tak terlihat sampai lagu berganti; lalu menutup
                // layar dan memudar dengan zoom + blur. Tidak menangkap sentuhan.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = dissolve.fullProgress
                            val active = dissolve.fullFrame != null && p < 1f
                            // Tetap utuh di seperempat awal, supaya cover baru yang
                            // masuk di atasnya tidak meninggalkan celah di antara keduanya.
                            alpha = if (active) {
                                1f - smootherStep(((p - 0.25f) / 0.75f).coerceIn(0f, 1f))
                            } else {
                                0f
                            }
                            val zoom = if (active) 1f + 0.09f * p else 1f
                            scaleX = zoom
                            scaleY = zoom
                            renderEffect = if (active && renderEffectBlurSupported) {
                                val radius = 30f * smootherStep((p * 1.4f).coerceIn(0f, 1f))
                                if (radius > 0.5f) BlurEffect(radius, radius, TileMode.Clamp) else null
                            } else {
                                null
                            }
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            val grabbed = dissolve.fullFrame
                            if (grabbed != null && dissolve.fullProgress < 1f) {
                                val heldClip = dissolve.fullFrameClip
                                if (heldClip != null) {
                                    drawHeldClipFrame(grabbed, heldClip)
                                    // Frame beku opak menutup sambungan blur yang digambar di
                                    // bawahnya; gambar ulang di atas frame, ikut zoom/blur/pudar.
                                    if ((appleCanvasHero || extensionLeaving.value) && !docking() &&
                                        extensionLayer.size.width > 0 &&
                                        CanvasFadeTuning.layerOn(CanvasFadeTuning.layerExtension)
                                    ) {
                                        drawLayer(extensionLayer)
                                    }
                                } else {
                                    drawCropped(grabbed)
                                }
                                drawContent()
                            }
                        },
                ) {
                    // Frame yang diambil hanya berisi video. Blur kaca di bagian bawah
                    // dan dim 50% digambar ulang di atasnya, di lapisan yang sama, supaya
                    // keduanya ikut memudar + zoom + blur bersama frame dan tidak langsung
                    // berganti ke kaca lagu baru.
                    if (dissolve.fullFrame != null && dissolve.fullFrameDeck) {
                        val deckFlat = PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle().value ||
                            !renderEffectBlurSupported
                        val deckBlurPx = with(density) { 48.dp.toPx() }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(SPOTIFY_DECK_HEIGHT_FRACTION)
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                    renderEffect = if (deckFlat) {
                                        null
                                    } else {
                                        BlurEffect(deckBlurPx, deckBlurPx, TileMode.Clamp)
                                    }
                                }
                                .drawWithContent {
                                    val grabbed = dissolve.fullFrame ?: return@drawWithContent
                                    if (deckFlat) {
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                0.00f to Color.Transparent,
                                                SPOTIFY_DECK_TOP_FADE_FRACTION to Color.Black.copy(alpha = 0.40f),
                                                1.00f to Color.Black.copy(alpha = 0.40f),
                                            ),
                                        )
                                    } else {
                                        // Frame layar penuh, digeser naik supaya bagian
                                        // bawahnya jatuh persis di atas wilayah kaca.
                                        val extra = size.height / SPOTIFY_DECK_HEIGHT_FRACTION - size.height
                                        inset(left = 0f, top = -extra, right = 0f, bottom = 0f) {
                                            drawCropped(grabbed)
                                        }
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                0.00f to Color.Transparent,
                                                SPOTIFY_DECK_TOP_FADE_FRACTION to Color.Black,
                                                1.00f to Color.Black,
                                            ),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    }
                                },
                        )
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(Color.Black.copy(alpha = 0.5f)),
                        )
                    }
                }

                // This transparent top gradient is always present while the modal
                // player owns the system bar. Its opacity follows the actual top-band
                // artwork, rather than changing the status-bar glyph colour per cover.
                // A subview replaces that hero with the blurred artwork backdrop, so it gets
                // only a modest floor rather than an opaque status-bar surface.
                val playerSubviewOpen = lyricsOpen || queueOpen || lyricsOffsetOpen ||
                    showAudioPipeline || showCast || showAudioOutput || showVideoQuality || showLyricsProviders ||
                    lyricsShare != null
                // With the status bar hidden there are no glyphs to protect, so
                // the top scrim is dropped entirely.
                val topGradientAlpha = if (hideStatusBar) {
                    0f
                } else if (playerSubviewOpen) {
                    maxOf(artworkStatusScrimAlpha, SUBVIEW_STATUS_SCRIM_MIN_ALPHA)
                } else {
                    artworkStatusScrimAlpha
                }

                val steps = 8
                val gradientColors = remember(topGradientAlpha) {
                    List(steps) { index ->
                        val progress = index / (steps - 1).toFloat()
                        val factor = (1f - progress).toDouble().pow(1.5).toFloat()
                        Color.Black.copy(alpha = topGradientAlpha * factor)
                    }
                }
                val topScrimBrush = remember(gradientColors) {
                    Brush.verticalGradient(gradientColors)
                }
                // Painted by the handle strip rather than laid out here — see there.

                // Spotify Canvas keeps its pixels sharp across the whole phone. Pure
                // glass blur belongs only under the temporary lower control deck,
                // above the video. When the deck slides away this layer leaves with
                // it as well.
                // Selagi frame canvas lama menutup layar, kaca dan dim hidup ikut
                // tersembunyi (kaca di dalam frame sudah menggantikannya), lalu naik
                // pelan seiring frame memudar — bukan langsung tampil memblur video baru.
                // Live blur off, masuk ke panel: dek bertahan selama klip belum selesai
                // melebur ke blur frame beku, supaya bagian bawah tidak sempat tajam.
                val deckHandingOff by remember(spotifyFrameOnly, lyricsOpen, queueOpen) {
                    derivedStateOf {
                        spotifyFrameOnly && (lyricsOpen || queueOpen) && spotifyFrameHandoff > 0.001f
                    }
                }
                val deckShown = spotifyCanvasPresentation || deckReturning || deckHandingOff
                // Dek ikut memudar bersama klip saat klip melebur ke blur beku.
                val deckFollowsClip: () -> Float = {
                    if (spotifyFrameOnly && (lyricsOpen || queueOpen)) spotifyFrameHandoff else 1f
                }
                // Live blur off, kembali: dim dek baru naik seiring klip tajam muncul,
                // tidak menggelapkan blur beku lebih dulu.
                val deckDimFollow: () -> Float = {
                    if (spotifyFrameOnly && deckReturning) {
                        1f - smootherStep(((p() - 0.05f) / 0.55f).coerceIn(0f, 1f))
                    } else {
                        1f
                    }
                }
                val liveDeckShare: () -> Float = {
                    (if (dissolve.fullFrame != null && dissolve.fullProgress < 1f) {
                        smootherStep(dissolve.fullProgress)
                    } else {
                        1f
                    }) * deckFollowsClip()
                }
                AnimatedVisibility(
                    visible = deckShown && spotifyCanvasControlsOpen,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(SPOTIFY_DECK_HEIGHT_FRACTION)
                        .graphicsLayer { alpha = liveDeckShare() },
                    enter = fadeIn(tween(SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS)) + playerDeckSlideIn(),
                    exit = fadeOut(tween(SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS)) + playerDeckSlideOut(),
                ) {
                    // Subscribe only while Spotify's glass layer exists. Static art and
                    // non-Spotify motion covers do not observe this new state at all.
                    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                // The deck's glass stays live while a drawer, popup or the
                                // ⋯ menu is up, so the blur behind the controls never drops.
                                if (reduceDynamicBlur || !renderEffectBlurSupported) {
                                    // A real backdrop RenderEffect is unavailable on
                                    // older Android versions and intentionally skipped
                                    // when dynamic blur is reduced. Retain the deck's
                                    // contrast without paying for a fake blur path,
                                    // while keeping the same progressive top edge as
                                    // the live glass surface.
                                    Modifier.background(
                                        Brush.verticalGradient(
                                            0.00f to Color.Transparent,
                                            SPOTIFY_DECK_TOP_FADE_FRACTION to Color.Black.copy(alpha = 0.40f),
                                            1.00f to Color.Black.copy(alpha = 0.40f),
                                        ),
                                    )
                                } else {
                                    Modifier.optimizedHazeEffect(
                                        state = playerHaze,
                                        // Do not use HazeMaterials with Transparent:
                                        // that preset treats transparent RGB as black
                                        // and replaces its alpha with a dark 0.8 tint.
                                        style = HazeStyle(
                                            backgroundColor = Color.Transparent,
                                            tints = emptyList(),
                                            // Canvas stays sharp above the deck; the
                                            // lower glass needs stronger separation
                                            // from a moving video than static artwork.
                                            blurRadius = 48.dp,
                                            noiseFactor = 0f,
                                            fallbackTint = HazeTint(Color.Transparent),
                                        ),
                                    ) {
                                        // This is a continuously changing video, so a
                                        // full third-resolution backdrop is still more
                                        // detail than a 48dp blur can preserve. At 18%
                                        // this processes roughly 30% of the pixels used
                                        // by optimizedHazeEffect's normal 33% path.
                                        inputScale = HazeInputScale.Fixed(0.18f)
                                        canDrawArea = { true }
                                        mask = Brush.verticalGradient(
                                            0.00f to Color.Transparent,
                                            SPOTIFY_DECK_TOP_FADE_FRACTION to Color.Black,
                                            1.00f to Color.Black,
                                        )
                                    }
                                },
                            ),
                    )
                }

                // While the control deck is up, the whole Canvas sits under a flat 50%
                // dim so the buttons and text read against any clip. It fades out as
                // the deck collapses to the full-screen video, and back in with the
                // deck, on the deck's own timing. Alpha is read in the draw phase, so
                // the fade never recomposes the player. Drawn above the glass deck, not
                // under it: the deck's blur samples the video layer itself, so a dim
                // beneath it never reached the glass and the deck stayed bright.
                val spotifyCanvasDim = animateFloatAsState(
                    targetValue = if (deckShown && spotifyCanvasControlsOpen) 0.5f else 0f,
                    animationSpec = tween(SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS),
                    label = "spotifyCanvasDim",
                )
                val spotifyCanvasDimShowing by remember { derivedStateOf { spotifyCanvasDim.value > 0f } }
                if (deckShown || spotifyCanvasDimShowing) {
                    Box(
                        Modifier.matchParentSize()
                            .graphicsLayer { alpha = spotifyCanvasDim.value * liveDeckShare() * deckDimFollow() }
                            .background(Color.Black),
                    )
                }

                // Dek disembunyikan: judul, artis, dan bar progres melayang langsung di atas
                // video. Gradient gelap di kaki layar menjaga teksnya terbaca tanpa menutupi
                // videonya. Muncul saat dek menutup, hilang saat dek kembali (dim 50% di atas
                // sudah mengambil alih), dan alpha dibaca di fase draw supaya tidak recompose.
                val spotifyHiddenScrim = animateFloatAsState(
                    targetValue = if (spotifyCanvasPresentation && !spotifyCanvasControlsOpen &&
                        !lyricsOpen && !queueOpen
                    ) {
                        1f
                    } else {
                        0f
                    },
                    animationSpec = tween(SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS),
                    label = "spotifyHiddenScrim",
                )
                val spotifyHiddenScrimShowing by remember { derivedStateOf { spotifyHiddenScrim.value > 0f } }
                if (spotifyHiddenScrimShowing) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(SPOTIFY_HIDDEN_SCRIM_HEIGHT_FRACTION)
                            .graphicsLayer { alpha = spotifyHiddenScrim.value }
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.12f to Color.Black.copy(alpha = SPOTIFY_HIDDEN_SCRIM_MAX_ALPHA * 0.03f),
                                    0.25f to Color.Black.copy(alpha = SPOTIFY_HIDDEN_SCRIM_MAX_ALPHA * 0.12f),
                                    0.40f to Color.Black.copy(alpha = SPOTIFY_HIDDEN_SCRIM_MAX_ALPHA * 0.28f),
                                    0.55f to Color.Black.copy(alpha = SPOTIFY_HIDDEN_SCRIM_MAX_ALPHA * 0.48f),
                                    0.72f to Color.Black.copy(alpha = SPOTIFY_HIDDEN_SCRIM_MAX_ALPHA * 0.72f),
                                    0.88f to Color.Black.copy(alpha = SPOTIFY_HIDDEN_SCRIM_MAX_ALPHA * 0.90f),
                                    1.00f to Color.Black.copy(alpha = SPOTIFY_HIDDEN_SCRIM_MAX_ALPHA),
                                ),
                            ),
                    )
                }

                PlayerBoxSlice(modifier = if (appleFlight) dockUiFadeModifier else Modifier) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(stableStatusBarInsets())
                        .padding(
                            bottom = WindowInsets.navigationBars.asPaddingValues()
                                .calculateBottomPadding()
                                .coerceAtMost(NAV_BAR_LAYOUT_CAP) +
                                // Screens taller than the reference lift the controls a little.
                                with(androidx.compose.ui.platform.LocalDensity.current) {
                                    val height = androidx.compose.ui.platform.LocalWindowInfo.current
                                        .containerSize.height.toDp()
                                    ((height - TALL_SCREEN_BASE_HEIGHT) * TALL_SCREEN_LIFT_FRACTION)
                                        .coerceIn(0.dp, TALL_SCREEN_MAX_LIFT)
                                },
                        )
                        // Observe unclaimed taps across the whole Canvas. Buttons and
                        // the compact metadata row consume their own taps first; empty
                        // video above or below them toggles the lower deck either way.
                        .toggleSpotifyCanvasControlsOnTap(
                            enabled = spotifyCanvasPresentation && !transitionHold,
                            onToggle = { spotifyCanvasControlsOpen = !spotifyCanvasControlsOpen },
                        )
                        // Not while lyrics or the queue are up: the panel fills the
                        // middle of the screen, and a sideways drag over it is a
                        // stray finger, not a request to change the song.
                        .then(if (lyricsOpen || queueOpen) Modifier else skipSwipeGesture),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // The only strip that passes drags through to the sheet, so the
                    // player closes from the handle and the space around it — not from
                    // a stray downward swipe on the artwork or the controls.
                    //
                    // Drawn above the column under it, and the status-bar scrim with
                    // it: the full-bleed sleeve lives in that column and runs up behind
                    // both, and the handle, the caption and the scrim all belong on
                    // top of the artwork. The scrim reaches up past the strip's own
                    // top to the screen's, the band it always covered.
                    Box(
                        modifier = Modifier
                            .zIndex(1f)
                            .fillMaxWidth()
                            .height(topStrip)
                            .onGloballyPositioned { dockFrame.strip = it }
                            // While docking, drawn by the player's own draw above the
                            // artwork rather than here beneath it.
                            .drawWithContent {
                                if (docking()) {
                                    stripLayer.record { this@drawWithContent.drawContent() }
                                } else {
                                    drawContent()
                                }
                            }
                            .drawBehind {
                                // Translated rather than offset: the gradient is laid
                                // out from the canvas origin, not from the rect's.
                                val above = statusBarTop.toPx()
                                translate(top = -above) {
                                    drawRect(
                                        brush = topScrimBrush,
                                        size = Size(size.width, size.height + above),
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Chevron turun di sisi kiri, bukan garis divider. Strip-nya tetap
                        // yang meneruskan drag ke sheet; ini hanya penanda bisa ditutup.
                        // Disembunyikan bersama status lagu bila "Sembunyikan status lagu" aktif.
                        if (!hideSongStatus) androidx.compose.foundation.Canvas(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .graphicsLayer {
                                    alpha = (1f - p()) * spotifyChromeAlpha * headerReveal.value
                                    // Alpha per-draw tanpa layer offscreen: ujung bawah chevron
                                    // melewati tinggi strip, dan layer offscreen memotongnya
                                    // selama fade in.
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                }
                                // Padding setelah clickable: area ketuknya melebar melewati
                                // gambar chevron, tapi tetap di dalam tinggi strip.
                                .clickable(
                                    enabled = !collapsePastHalf &&
                                        (!spotifyCanvasPresentation || spotifyCanvasControlsOpen),
                                    interactionSource = remember {
                                        androidx.compose.foundation.interaction.MutableInteractionSource()
                                    },
                                    indication = null,
                                    onClick = onDismissPlayer,
                                )
                                .padding(start = PLAYER_GUTTER, end = 24.dp, top = 28.dp, bottom = 4.dp)
                                .size(width = 20.dp, height = 11.dp),
                        ) {
                            val stroke = 2.6.dp.toPx()
                            // Sudut lebih tumpul (lengan lebar, tinggi pendek) supaya tidak lancip.
                            val armX = 8.dp.toPx()
                            val armY = 5.dp.toPx()
                            val cx = size.width / 2f
                            val top = stroke / 2f + 1.dp.toPx()
                            val chevron = androidx.compose.ui.graphics.Path().apply {
                                moveTo(cx - armX, top)
                                lineTo(cx, top + armY)
                                lineTo(cx + armX, top)
                            }
                            drawPath(
                                path = chevron,
                                color = Color.White.copy(alpha = 0.92f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = stroke,
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                                ),
                            )
                        }
                        // [p] is the shared album-to-panel transition. Keeping this in
                        // composition until its final frame gives the caption a real
                        // fade on both entry and exit, but removes its click target
                        // entirely once lyrics or the queue owns the player.
                        if (!hideSongStatus) {
                            WhileShown({ !collapseAlmostDone }) {
                                val (originLabel, originName) = playbackOriginParts(song, playedBy)
                                PlaybackOriginHeader(
                                    label = originLabel,
                                    name = originName,
                                    onClick = openPlaybackOrigin,
                                    contentPadding = PaddingValues(
                                        start = PLAYER_GUTTER + 36.dp,
                                        end = PLAYER_GUTTER + 36.dp,
                                    ),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .offset(y = 10.dp)
                                        .graphicsLayer { alpha = (1f - p()) * spotifyChromeAlpha * headerReveal.value },
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            // Swallow vertical drags before the sheet can read them as
                            // "dismiss me". Children that scroll consume first, so the
                            // lists are unaffected. This sits outside the side padding
                            // on purpose: inside it, the two gutters were left as bare
                            // sheet, and a swipe that strayed into one closed the whole
                            // player instead of scrolling the lyrics or the queue.
                            //
                            // With one hole in it, and where that hole is depends on
                            // which screen of the player is up:
                            //
                            //  * The main player — the artwork-and-credits block. Down is
                            //    left unconsumed for the sheet to dismiss with, so the
                            //    player closes from the picture as well as from the
                            //    handle; up is taken here and drags the queue in.
                            //  * The queue or the lyrics — the header those panels sit
                            //    below, and nothing else. Down closes the player, up does
                            //    nothing: there is no sleeve left to pull away from.
                            //
                            // The header is worked out from the state rather than read
                            // off the sleeve, which is the whole point of doing it here:
                            // the sleeve is still on its way for [QUEUE_TRAVEL_MS] after
                            // the queue opens, and a hole that waited for it spent that
                            // half second lying across a list the finger was already
                            // scrolling.
                            .onGloballyPositioned { dismissBandSpace = it }
                            .pointerInput(showAudioPipeline, showCast, panelScrolling) {
                                if (showAudioPipeline || showCast || panelScrolling) return@pointerInput
                                awaitEachGesture {
                                    // Unconsumed on purpose, as the blanket version was:
                                    // the collapsed sleeve's own clickable — the way back
                                    // out of the queue — has taken the press by the time
                                    // an ancestor sees it.
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val space = dismissBandSpace
                                    val y = space?.localToRoot(down.position)?.y
                                        ?: down.position.y
                                    // A panel is up from the moment it is asked for to
                                    // the moment the sleeve has finished growing back —
                                    // never mind where the sleeve is in between.
                                    val panelUp = queueOpen || lyricsOpen ||
                                        queueSlide.floatValue > 0.01f
                                    // Canvas with its deck hidden: the queue cannot be
                                    // dragged in until the player is shown again.
                                    val canvasHidden = spotifyCanvasPresentationNow &&
                                        !spotifyCanvasControlsOpen && !panelUp
                                    val bandTop: Float
                                    val bandBottom: Float
                                    if (panelUp) {
                                        bandTop = space?.positionInRoot()?.y ?: 0f
                                        bandBottom = bandTop +
                                            (ART_BOX_TOP_PAD + HEADER_HEIGHT).toPx()
                                    } else {
                                        bandTop = dismissBandTop
                                        bandBottom = dismissBandBottom
                                    }
                                    if (y >= bandTop && y <= bandBottom) {
                                        if (!panelUp && !canvasHidden) {
                                            dragQueueIn(
                                                down = down,
                                                travel = bandBottom - bandTop -
                                                    HEADER_HEIGHT.toPx(),
                                                slide = queueSlide,
                                                // Checked when the finger crosses the slop, not only at
                                                // the press: a deck that auto-hid in between still
                                                // refuses the drag.
                                                allowed = {
                                                    !(spotifyCanvasPresentationNow && !spotifyCanvasControlsOpen)
                                                },
                                                onHold = { holding ->
                                                    queueDragging = holding
                                                    // A deck that is on its way out is brought back
                                                    // and held for the whole drag, so it does not
                                                    // snap in (or out) when the finger lets go.
                                                    if (holding && spotifyCanvasPresentationNow) {
                                                        spotifyCanvasControlsOpen = true
                                                    }
                                                },
                                                onSettle = { open ->
                                                    if (open != queueOpen) {
                                                        haptics.play(
                                                            if (open) Haptic.Expand else Haptic.Tap,
                                                        )
                                                        if (open) queueControlsOpen = true
                                                        queueOpen = open
                                                    }
                                                    queueReleaseAlpha = if (open) {
                                                        1f - smootherStep(((queueSlide.floatValue - 0.05f) / 0.55f).coerceIn(0f, 1f))
                                                    } else {
                                                        1f
                                                    }
                                                    queueReleased++
                                                },
                                            )
                                        }
                                        return@awaitEachGesture
                                    }
                                    // A down already taken means the sheet grabbed it
                                    // while "settling" after a scroll (see
                                    // guardSheetFromContentTouches), and the guard is
                                    // about to hand it back to the list under the
                                    // finger. Holding it here would strand that list
                                    // mid-handback, and the list would never scroll.
                                    if (down.isConsumed) return@awaitEachGesture
                                    // What detectVerticalDragGestures does, minus the
                                    // callbacks: cross the slop, then hold the gesture
                                    // to the end so nothing downstream of the first
                                    // event reaches the sheet either.
                                    val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                                        change.consume()
                                    }
                                    if (drag != null) verticalDrag(drag.id) { it.consume() }
                                }
                            }
                            .padding(horizontal = PLAYER_GUTTER),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                    // ---- Top and centre: artwork, then the credits ----
                    // Everything that changes between the artwork and the queue lives
                    // in this one weighted box, so the controls below it never move.
                    // The loading state the scrubber wears for the length of a version
                    // switch — see [ThinSlider.loading]. The flag is the alignment
                    // half (fetch + measure); [audioVersionSwitching] is the resolve.
                    // Both named here, so there is no frame of the switch with nothing
                    // on screen saying the player is still working.
                    val versionAligning by PlayerSettings.versionAlignmentInProgress.collectAsStateWithLifecycle()
                    val versionSwitching = versionAligning || audioVersionSwitching ||
                        (isLoading && !scrub.scrubbing && scrub.pendingSeek == null)
                    // Height the artwork block below turns out not to need, spent by the
                    // controls at the foot of the screen. Filled in from inside the box,
                    // where the sleeve's real size is known; see [lastControlSpread].
                    var controlSpread by remember { mutableStateOf(lastControlSpread) }
                    var artSqueeze by remember { mutableStateOf(lastArtSqueeze) }
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = PLAYER_MAX_WIDTH)
                            .fillMaxWidth()
                            .padding(top = ART_BOX_TOP_PAD, bottom = 18.dp),
                    ) {
                        if (spotifyCanvasPresentation && playerDeckSettledOpen &&
                            maxHeight != spotifyCanvasExpandedTopHeight
                        ) {
                            SideEffect { spotifyCanvasExpandedTopHeight = maxHeight }
                        }
                        // The height this box would have if the controls at the foot of
                        // the screen were at their natural size. They aren't: they are
                        // holding [controlSpread] of extra gap, which came out of here,
                        // so adding it back cancels the only thing down there that
                        // depends on what is decided up here.
                        //
                        // The sleeve and the slack below are both worked out from this
                        // rather than from the box as it actually stands, and that is
                        // what keeps the hand-off from creeping. Measured off the real
                        // height, granting the gaps 20dp came back as a box 20dp
                        // shorter and read as a *further* 20dp going spare — so any
                        // moment the controls were briefly shorter than usual (a track
                        // change, where the lyric strip drops back to its loading line,
                        // or coming back from the lyrics panel, where the strip is
                        // rebuilt from scratch) was pocketed for good. The gaps
                        // ratcheted open a little at a time and the sleeve paid for it.
                        // Tinggi deck kontrol yang disetel lewat popup debug tidak boleh
                        // mengubah ukuran cover: selisihnya ditambahkan kembali di sini.
                        val tuneDelta = ControlLayoutTuning.deckDelta(hideVolumeBar, lyricStripEnabled)
                        val roomy = maxHeight + tuneDelta + (if (heroMode) controlSpread else 0.dp)
                        // The sleeve is square, so it is bounded by whichever of the
                        // two axes runs out first: the player's width on a phone, or —
                        // on a tablet, where there is width to spare — the height left
                        // over once the credits row and the gap above it have had
                        // theirs. Sizing it off the width alone is what pushed the
                        // credits down across the scrubber on anything but a phone.
                        val wantArt = minOf(
                            if (heroMode) maxWidth + 48.dp else maxWidth + 16.dp,
                            roomy - ART_TITLE_GAP - HEADER_HEIGHT,
                        )
                        // Held to what the box has actually got, for the single frame it
                        // takes the gaps below to catch up with a change in their own
                        // height: a sleeve a few dp under for one frame is a better
                        // failure than a credits row overhanging the lyric strip.
                        val fullArt = minOf(wantArt, maxHeight + tuneDelta - ART_TITLE_GAP - HEADER_HEIGHT)
                            .coerceAtLeast(THUMB_SIZE)
                        // Slot yang sama di mode full-bleed maupun kartu, supaya judul dan
                        // tombol tidak bergeser saat lagu berpindah antar dua mode itu.
                        val slotArt = minOf(
                            maxWidth + 48.dp,
                            roomy - ART_TITLE_GAP - HEADER_HEIGHT,
                            maxHeight + tuneDelta - ART_TITLE_GAP - HEADER_HEIGHT,
                        ).coerceAtLeast(fullArt)
                        // What's left over once the sleeve, the gap and the credits have
                        // had theirs. A few dp on a phone; the better part of a
                        // centimetre on anything taller, and since the group is centred,
                        // half of it used to land between the credits and the lyric strip
                        // as one wide hole in the middle of the controls.
                        // Handed to the two gaps around the transport row instead, which
                        // is where a tall screen should be doing its breathing.
                        //
                        // Assigned, not added to: the leftover room is stated in terms
                        // the spread cannot move, so this is the whole answer in one
                        // step, and it gives the room back just as readily when the
                        // controls grow into it again.
                        //
                        // The settled spread is retained while either panel is up. It is
                        // part of the controls' footprint, not part of the artwork, and
                        // removing it only for lyrics made the half-player jump shorter
                        // at the exact moment the sleeve started collapsing.
                        //
                        // Granted in whole even pixels, and only when it actually moves.
                        // This is a measurement feeding the layout it was measured from,
                        // and [roomy] cancels that by adding the grant back — but only if
                        // this pass's [maxHeight] already reflects the grant about to be
                        // written, which needs the Column above to have re-measured the
                        // controls at that grant already. It doesn't always have: on some
                        // aspect ratios
                        // the cancellation lands a pass late, the grant overshoots, the
                        // next pass corrects past it the other way, and the two chase
                        // each other through the same handful of values forever instead
                        // of settling — a full-amplitude standing oscillation, not the
                        // single-pixel shiver this rounding alone was built to absorb.
                        // See [granted] below for the fix.
                        // Do not feed transitional artwork measurements back into the controls.
                        // The settled player's spread is retained throughout the return animation.
                        // Spotify's compact Canvas state removes the entire deck, making this
                        // weighted box much taller. That newly empty space is not control slack:
                        // recording it here inflated both transport gaps when a queue swipe
                        // brought the deck back. Only measure while the deck is actually present.
                        val controlDeckIsMeasured = !spotifyCanvasPresentation || playerDeckSettledOpen
                        // The panels asked about first, so a collapse on its way in
                        // — whose sleeve leaves rest on its first frame — isn't
                        // listened for here at all.
                        if (!lyricsOpen && !queueOpen && !queueDragging && collapseAtRest && controlDeckIsMeasured) {
                            val target = with(density) {
                                val half = 0.dp
                                    .coerceAtMost(if (heroMode) CONTROL_GAP_SPREAD_MAX * 2 else 0.dp)
                                    .toPx()
                                    .div(2f)
                                    .roundToInt()
                                (half * 2).toDp()
                            }
                            // Stepped towards [target] rather than jumped there in one
                            // grant, so a late cancellation (see above) decays instead of
                            // standing: still one pass to settle when the cancellation
                            // does land on time, and a fast-converging approach rather
                            // than a full-amplitude swing on the passes where it doesn't.
                            val granted = with(density) {
                                val steppedPx = (controlSpread.toPx() +
                                    (target.toPx() - controlSpread.toPx()) * 0.4f)
                                    .roundToInt()
                                steppedPx.toDp()
                            }
                            if (granted != controlSpread) {
                                SideEffect {
                                    controlSpread = granted
                                    lastControlSpread = granted
                                }
                            }
                            // Layar yang pendek dibanding lebarnya: ambil kekurangan tinggi
                            // cover dari jarak kontrol. Dihitung dari tinggi tanpa pengurangan
                            // itu, supaya hasilnya tidak saling mengejar.
                            val squeezeTarget = if (videoMode || !playerFillsWindow(windowWidth)) {
                                0.dp
                            } else {
                                val naturalRoom = maxHeight - artSqueeze + tuneDelta -
                                    ART_TITLE_GAP - HEADER_HEIGHT
                                (maxWidth + 16.dp - naturalRoom).coerceIn(0.dp, ART_SQUEEZE_MAX)
                            }
                            val squeezed = with(density) {
                                val currentPx = artSqueeze.roundToPx()
                                val diff = squeezeTarget.roundToPx() - currentPx
                                // Dead band wider than the combined per-gap pixel rounding error
                                // (ControlGap rounds each gap separately), so the measurement can
                                // no longer chase its own rounding noise and oscillate forever.
                                val deadbandPx = 6
                                val step = if (kotlin.math.abs(diff) <= deadbandPx) 0 else (diff * 0.4f).roundToInt()
                                (currentPx + step).toDp()
                            }
                            if (squeezed != artSqueeze) {
                                SideEffect {
                                    artSqueeze = squeezed
                                    lastArtSqueeze = squeezed
                                }
                            }
                        }
                        // Artwork and the title row travel together as one block, so
                        // the pair sits centred while the queue is closed — in whatever
                        // the controls couldn't take, which on all but the tallest
                        // screens is nothing.
                        val groupTop = (maxHeight + tuneDelta - slotArt - ART_TITLE_GAP - HEADER_HEIGHT)
                            .coerceAtLeast(0.dp) / 2
                        // The lyric strip sits right under the credits row, so the
                        // extra drop would push the artist into it.
                        // Saat dipisah dari lirik (popup debug), turunan otomatis karena
                        // lirik atas bar mati dibuang; posisi hanya dari setelan debug.
                        val titleSeparate = ControlLayoutTuning.titleSeparate(hideVolumeBar, lyricStripEnabled)
                        val cardArtDrop = (
                            (if (!heroMode && !videoMode && !lyricStripEnabled && !titleSeparate) CARD_ART_DROP else 0.dp) +
                                (if (videoMode) 0.dp else ControlLayoutTuning.artExtra(hideVolumeBar, lyricStripEnabled))
                            ).coerceAtLeast(0.dp)
                        val cardTitleDrop =
                            (if (!heroMode && !videoMode && !lyricStripEnabled && !titleSeparate) CARD_TITLE_DROP else 0.dp) +
                                ControlLayoutTuning.titleExtra(hideVolumeBar, lyricStripEnabled)
                        val titleHeroDrop = if (titleSeparate) 0.dp else heroTitleDrop
                        // Setelah tulisan "Lyrics not available" memudar, slot barisnya
                        // kosong. Judul, artis, like, dan menu turun halus mengisi ruang
                        // itu. Waktunya sama dengan LyricsUnavailableLine: tahan lalu
                        // pudar, sehingga turunnya dimulai saat tulisan mulai menghilang.
                        // Ubah lyricsGoneTitleDrop untuk mengatur jarak turunnya.
                        val lyricsGoneTitleDrop = 22.dp
                        var lyricsHintGone by remember { mutableStateOf(false) }
                        val lyricsHintDisplayedEmpty = lyricsTranslation.displayedLyrics.isEmpty()
                        LaunchedEffect(
                            song.videoId,
                            lyricStripEnabled,
                            lyricsUnavailable,
                            lyricsHintDisplayedEmpty,
                            lyricsOpen,
                        ) {
                            lyricsHintGone = false
                            if (lyricStripEnabled && lyricsUnavailable && lyricsHintDisplayedEmpty && !lyricsOpen) {
                                delay(LYRICS_UNAVAILABLE_HOLD_MS)
                                lyricsHintGone = true
                            }
                        }
                        // Dibaca saat placement (bukan composition) lewat State, supaya
                        // animasinya tidak merecompose seluruh pemain tiap frame.
                        val lyricsGone = animateFloatAsState(
                            targetValue = if (lyricsHintGone) 1f else 0f,
                            animationSpec = tween(
                                durationMillis = LYRICS_UNAVAILABLE_FADE_MS,
                                easing = FastOutSlowInEasing,
                            ),
                            label = "lyricsGoneTitleDrop",
                        )
                        // Functions of the collapse, called at placement and measure
                        // — see [p]. Composition never reads them.
                        fun artSize(): Dp = lerp(fullArt, THUMB_SIZE, p())
                        fun artTop(): Dp = lerp(groupTop + (slotArt - fullArt) + cardArtDrop, 0.dp, p())
                        // Expanded and height-bound, the sleeve is narrower than the
                        // player and has to be centred in it; collapsed, it belongs
                        // hard against the left edge with the credits beside it.
                        fun artStart(): Dp = lerp((maxWidth - fullArt) / 2, 0.dp, p())
                        fun regularTitleTop(): Dp =
                            lerp(
                                groupTop + slotArt + ART_TITLE_GAP + titleHeroDrop + cardTitleDrop +
                                    lyricsGoneTitleDrop * lyricsGone.value,
                                0.dp,
                                p(),
                            )
                        // Once Spotify's control deck has left, keep the only remaining
                        // player chrome against the bottom edge instead of stranding it
                        // where the artwork's title normally sits near mid-screen.
                        val spotifyTitleRange = if (spotifyCanvasPresentation) {
                            val expandedTopHeight = spotifyCanvasExpandedTopHeight
                                .takeIf { it > 0.dp }
                                ?: maxHeight
                            val miniTitleDrop = if (lyricStripEnabled) SPOTIFY_MINI_TITLE_DROP else 0.dp
                            val collapsedTitleTop = (
                                expandedTopHeight + spotifyCanvasDeckHeight - HEADER_HEIGHT -
                                    spotifyMiniHeight + miniTitleDrop
                            ).coerceAtLeast(0.dp)
                            collapsedTitleTop
                        } else {
                            null
                        }
                        fun currentTitleTop(): Dp = spotifyTitleRange?.let { collapsedTitleTop ->
                            // Read in the placement lambda below. This invalidates only
                            // placement, not composition or measurement, and keeps the
                            // credits on the deck's exact reveal frame.
                            lerp(collapsedTitleTop, regularTitleTop(), playerDeckReveal.value)
                        } ?: regularTitleTop()
                        // Collapsed, the thumbnail is a music video's own shape at
                        // the header's height, as every list shows one — see
                        // [trackArtSize] — and the credits start past it.
                        val thumbWidth = if (videoMode && !squareVideo) THUMB_SIZE * (16f / 9f) else THUMB_SIZE
                        fun titleStart(): Dp = lerp(0.dp, thumbWidth + 12.dp, p())

                        // How far down the *screen* the sleeve's bottom edge sits, which
                        // is where the full-bleed banner has to stop for the credits
                        // below it not to move when it appears. Everything between the
                        // screen's top and this box's own top is fixed padding, so it
                        // can simply be added back up rather than measured.
                        val bannerBottom = statusBarTop + topStrip + ART_BOX_TOP_PAD +
                            groupTop + slotArt + ART_TITLE_GAP / 2 + titleHeroDrop
                        // Frozen while lyrics are up. The controls now retain their full
                        // footprint across the transition, so this answer is identical
                        // on both sides; avoiding writes during the panel keeps the
                        // backdrop independent of its animation. The first pass is
                        // exempt so a player composed with lyrics already open still
                        // receives an anchor.
                        //
                        // Guarded, like the spread above: this runs on every pass, and a
                        // state write from inside a layout is a recomposition asked for
                        // from inside a layout. Writing the same answer back costs a
                        // comparison here and a whole frame if it is left to the snapshot
                        // to notice.
                        val bannerSettled =
                            !(lyricsOpen || queueOpen || queueDragging || collapseStarted) || heroHeight == 0.dp
                        if (bannerSettled && bannerBottom != heroHeight) {
                            SideEffect { heroHeight = bannerBottom }
                        }

                        // Where the sleeve is drawn, as a function of the collapse — see
                        // [p] — in this box's own pixels. Called at measure, placement
                        // and draw; composition never reads it.
                        //
                        // Three rects rather than two. The card is the square sleeve
                        // ([artStart], [artTop], [artSize]); the banner is the
                        // full-bleed artwork — the player's whole width, up behind the
                        // status bar, down to [heroHeight]; the thumbnail is the header.
                        // [heroT] carries the expanded sleeve from the card to the
                        // banner, and the collapse carries either one down to the
                        // thumbnail. One layer the whole way: opening the queue or the
                        // lyrics shrinks the full-bleed artwork itself into the header,
                        // instead of dissolving it over a second, card-sized copy that
                        // shrinks underneath.
                        //
                        // The banner is placed off this box's own edges: above it is
                        // fixed padding (see [bannerBottom]), and either side the
                        // gutter, which the two widths give back between them.
                        val bannerTopPx = with(density) {
                            -(statusBarTop.roundToPx() + topStrip.roundToPx() + ART_BOX_TOP_PAD.roundToPx())
                        }
                        val boxWidthPx = constraints.maxWidth
                        // The sleeve's rects are in left-to-right pixels, but
                        // [artStart] is an inset from the start edge, as the card's
                        // slot and the title row take it. Right to left, the card and
                        // the header thumbnail are measured in from the right.
                        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                        fun fromStart(start: Float, width: Float): Float =
                            if (rtl) boxWidthPx - start - width else start
                        // How far the expanded sleeve is the banner rather than the
                        // card. Zero until there is a banner to be, which is to say
                        // until [heroHeight] and the player's width have been measured.
                        fun bannerShare(): Float =
                            if (heroHeight > 0.dp && playerBounds.width > 0) heroT.value else 0f
                        // How much of the banner is on screen: its share, given up as
                        // the sleeve collapses — the same movement as the collapse
                        // rather than a fade chained after it.
                        fun bannerShown(): Float = bannerShare() * (1f - p())
                        // The card's paused shrink, let go of as it collapses.
                        // None for a music video: a video doesn't breathe.
                        fun cardScale(): Float = if (videoMode) 1f else artScale + (1f - artScale) * p()
                        fun cardRect(): Rect = with(density) {
                            val side = artSize().roundToPx().toFloat()
                            val square = Rect(
                                offset = Offset(
                                    fromStart(artStart().roundToPx().toFloat(), side),
                                    artTop().roundToPx().toFloat(),
                                ),
                                size = Size(side, side),
                            )
                            if (!videoMode || squareVideo) return@with square
                            // A music video's card is its picture box: the
                            // player's full width at the video's shape, centred
                            // on the square's slot — the frame the sleeve flies
                            // to and from the mini player, and morphs from into
                            // the 16:9 header thumbnail as the player collapses.
                            val height = boxWidthPx / videoAspectState.value.coerceIn(1f, 2.4f)
                            val video = Rect(
                                offset = Offset(0f, square.center.y - height / 2f),
                                size = Size(boxWidthPx.toFloat(), height),
                            )
                            val thumbW = thumbWidth.roundToPx().toFloat()
                            val thumbH = THUMB_SIZE.roundToPx().toFloat()
                            val thumb = Rect(Offset(fromStart(0f, thumbW), 0f), Size(thumbW, thumbH))
                            lerp(video, thumb, p())
                        }
                        // Spotify layar penuh (live blur ON maupun OFF): cover tidak terbang ke
                        // header, ia langsung diam di posisi header dan hanya fade in/out di tempat.
                        fun spotifyCoverInPlace(): Boolean =
                            clipFullscreen && (lyricsOpen || queueOpen || collapseStarted)
                        fun sleeveRect(): Rect {
                            val card = cardRect()
                            if (spotifyCoverInPlace()) {
                                val inPlaceSide = with(density) { THUMB_SIZE.roundToPx().toFloat() }
                                return Rect(
                                    Offset(fromStart(0f, inPlaceSide), 0f),
                                    Size(inPlaceSide, inPlaceSide),
                                )
                            }
                            val share = bannerShare()
                            if (share == 0f) return card
                            val banner = with(density) {
                                val dockPackageHeight = if (appleFlight && docking() && (heroMode || share > 0f) && p() <= 0f && playerBounds.height > 0) {
                                    playerBounds.height.toFloat()
                                } else {
                                    (stillBottomPx().takeIf { it > 0f } ?: heroHeight.roundToPx().toFloat()) +
                                        CanvasFadeTuning.offset().coerceAtLeast(0f).dp.toPx()
                                }
                                Rect(
                                    offset = Offset(-(playerBounds.width - boxWidthPx) / 2f, bannerTopPx.toFloat()),
                                    // A portrait clip's still is as tall as the clip
                                    // is, from the same top edge.
                                    size = Size(
                                        playerBounds.width.toFloat(),
                                        dockPackageHeight,
                                    ),
                                )
                            }
                            val thumbSide = with(density) { THUMB_SIZE.roundToPx().toFloat() }
                            val thumb = Rect(Offset(fromStart(0f, thumbSide), 0f), Size(thumbSide, thumbSide))
                            return lerp(card, lerp(banner, thumb, p()), share)
                        }
                        // The box's left edge in the player — the gutter, which the two
                        // widths give back between them.
                        val boxLeftPx = ((playerBounds.width - boxWidthPx) / 2f).roundToInt()
                        // The mini player's cover in this box's own pixels, this frame,
                        // or null when the player isn't docking. The box sits a fixed
                        // padding below the player's top (see [bannerBottom]), and the
                        // player wherever the sheet has put it this frame.
                        fun miniInBox(): Rect? {
                            if (dock == null || !docking()) return null
                            val mini = dock.miniArtOnScreen() ?: return null
                            val anchor = dockFrame.anchor ?: return null
                            val offset = dock.offset() ?: return null
                            dockFrame.offset = offset.toInt().toFloat()
                            return mini.translate(
                                -(anchor.x + boxLeftPx),
                                -(anchor.y + dockFrame.offset - bannerTopPx),
                            )
                        }
                        // How much of the sheet's own travel the artwork rides on its
                        // way between the player and the cover.
                        //
                        // Riding all of it — blending from the cover to where the sleeve
                        // sits on the moving sheet — sent the cover past its mark: that
                        // end of the blend is off the bottom of the screen as the sheet
                        // goes, and for the last stretch it dragged the artwork a good
                        // twenty pixels below the bar before it climbed back. Riding
                        // none of it leaves the artwork standing still under a finger
                        // dragging the player down. This much is the most it can ride and
                        // still never pass the cover — it lands tangentially, its speed
                        // run down to nothing exactly on the cover — and on the way it
                        // still follows the finger most of the way.
                        //
                        // Worked out off the sleeve, once a frame, and shared with the
                        // tile inside it so the two travel together.
                        fun dockRide(sleeve: Rect, mini: Rect): Float {
                            val travel = dock?.travel() ?: return 0f
                            if (travel <= 0f) return 0f
                            // The cover's distance below where the sleeve sits with the
                            // sheet fully open, as a share of the sheet's travel.
                            return ((mini.top + dockFrame.offset - sleeve.top) / travel).coerceIn(0f, 1f)
                        }
                        // Menahan cover tetap di dalam panel selama terbang ke/dari mini
                        // player: tidak lewat tepi atas panel (yang memotong bagian atas
                        // cover) dan tidak keluar dari kiri/kanan. Tepi atas panel di
                        // koordinat kotak ini adalah bannerTopPx.
                        fun fitToPanel(rawSource: Rect, active: Boolean): Rect {
                            if (!active) return rawSource
                            // Jalur cover kini garis lurus di layar (lihat [towardsDock]) dan
                            // selalu ada di dalam panel, jadi centring, jarak kaki, dan tarikan
                            // "settle" yang membuat cover naik turun dihapus. Tinggal pengaman
                            // supaya cover tidak keluar dari tepi panel.
                            val rect = rawSource
                            // Kaki cover tidak boleh terpotong tepi bawah panel selagi panel
                            // masih tumbuh dari pill. Cover hanya diangkat sebesar bagian yang
                            // melewati tepi bawah (0 di mini player dan di posisi akhir), jadi
                            // jalurnya tetap mulus dan mendarat pas di tujuan.
                            val fullBleedFlight = heroMode || (appleFlight && bannerShare() > 0f)
                            val kept = if (dock == null || fullBleedFlight || playerBounds.height <= 0) {
                                rect
                            } else {
                                val panel = dock.panelBounds(
                                    Size(playerBounds.width.toFloat(), playerBounds.height.toFloat()),
                                )
                                val panelBottom = bannerTopPx.toFloat() + (panel.bottom - panel.top)
                                val gap = with(density) { DOCK_PANEL_BOTTOM_GAP.toPx() } *
                                    dockSmooth(dock.openFraction() / DOCK_GAP_FULL_AT)
                                val over = rect.bottom + gap - panelBottom
                                if (over > 0f) rect.translate(0f, -over) else rect
                            }
                            // Card cover: a top margin equal to its own left margin from the
                            // panel's top edge while the panel opens, so it sits neither on the
                            // top nor on the left. Eased in off the mini player's cover and out
                            // again before landing, so it still arrives exactly on its place.
                            val topMargin = if (dock == null || fullBleedFlight || playerBounds.height <= 0) {
                                0f
                            } else {
                                val panel = dock.panelBounds(
                                    Size(playerBounds.width.toFloat(), playerBounds.height.toFloat()),
                                )
                                val openNow = dockCardEase(dock.openFraction())
                                val leftMargin = (kept.left - (panel.left - boxLeftPx)).coerceAtLeast(0f)
                                leftMargin * dockSmooth(openNow / 0.15f) *
                                    (1f - dockSmooth((openNow - 0.75f) / 0.25f))
                            }
                            val minTop = bannerTopPx.toFloat() + topMargin
                            val minLeft = -boxLeftPx.toFloat()
                            val maxRight = (playerBounds.width - boxLeftPx).toFloat()
                            val dy = if (kept.top < minTop) minTop - kept.top else 0f
                            val dx = when {
                                kept.left < minLeft -> minLeft - kept.left
                                kept.right > maxRight -> maxRight - kept.right
                                else -> 0f
                            }
                            return if (dx == 0f && dy == 0f) kept else kept.translate(dx, dy)
                        }
                        // A rect of the sleeve's, carried as far towards the cover as
                        // the sheet has gone.
                        fun towardsDock(rect: Rect, mini: Rect?): Rect {
                            if (mini == null) return rect
                            // Garis lurus di layar: cover terbang dari cover mini ke posisi
                            // akhirnya yang diam, tidak ikut naik turun bersama sheet. Kotak
                            // ini ikut sheet, jadi tujuan digeser sebesar offset sheet (kecuali
                            // di lirik/queue, p = 1, saat thumbnail memang ikut panel).
                            // Ukuran dan posisinya menyusul lebar panel (dockFlyEase): sudah
                            // hampir penuh ke kanan saat panel selebar layar, tapi tetap
                            // landai di awal drag.
                            // Tujuan cover = posisi akhirnya di sheet yang sedang naik, tapi
                            // tidak pernah lebih rendah dari cover mini (tidak ada lekukan di
                            // awal buka / akhir tutup). Cover selalu di antara mini dan
                            // tujuan ini, jadi geraknya satu arah: tidak melewati tepi atas
                            // panel, tidak berhenti di layar lalu turun saat sheet menyusul.
                            val cap = (mini.top + dockFrame.offset - rect.top).coerceAtLeast(0f)
                            val unridden = (dockFrame.offset - cap).coerceAtLeast(0f) * (1f - p())
                            val open = dockT()
                            val fullBleedFlight = heroMode || (appleFlight && bannerShare() > 0f)
                            // Apple Music blur: hanya canvas yang penuh lebih awal; cover statis linear.
                            // Default dan legacy mesh: kurva lama.
                            val base = if (appleFlight) {
                                dockMotion?.dockFlightEase(open, fullBleedFlight, canvas != null, dockCardEase(open))
                                    ?: dockCardEase(open)
                            } else if (swiftMorph) {
                                open
                            } else if (heroMode) {
                                dockFlyEaseClassic(open)
                            } else {
                                dockCardEase(open)
                            }
                            val ease = base + (dockEaseThumb(open) - base) * p()
                            // Both card and canvas move in panel-local coordinates from mini to
                            // target, rising together with the sheet so the bottom backdrop stays
                            // directly connected below the cover.
                            val target = if (appleFlight || swiftMorph) rect else rect.translate(0f, if (heroMode) -unridden else 0f)
                            val pillTravel = dock?.travel() ?: 0f
                            // Titik awal dihitung relatif terhadap panel:
                            // jarak cover ke tepi atas panel menyusut lurus dari posisinya
                            // di mini player sampai 0, tanpa melorot di tengah drag.
                            val riding = if ((!appleFlight && !swiftMorph && heroMode) || pillTravel <= 0f) 0f else
                                (dockFrame.offset - pillTravel).coerceAtMost(0f) * (1f - p())
                            val start = mini.translate(0f, riding)
                            // Vertical position leads the size a little, so the cover climbs
                            // toward the panel's top-left instead of hanging low in it. The
                            // lead is zero at both ends, so it still leaves and lands exactly.
                            val lift = if (!appleFlight && !swiftMorph && heroMode) 0.25f else 0f
                            val lifted = ease + (1f - ease) * ease * lift * (1f - p())
                            // Canvas: tepi kiri dan kanan menempel ke tepi panel lebih awal
                            // daripada tingginya.
                            val wide = if (canvas != null && fullBleedFlight && p() <= 0f) {
                                dockMotion?.dockCanvasWide(open)
                            } else {
                                null
                            }
                            val panel = if (wide != null && dock != null) {
                                dock.panelBounds(Size(playerBounds.width.toFloat(), playerBounds.height.toFloat()))
                            } else {
                                null
                            }
                            val left = if (wide != null && panel != null) {
                                start.left + (panel.left - boxLeftPx - start.left) * wide
                            } else {
                                start.left + (target.left - start.left) * ease
                            }
                            val right = if (wide != null && panel != null) {
                                start.right + (panel.right - boxLeftPx - start.right) * wide
                            } else {
                                start.right + (target.right - start.right) * ease
                            }
                            val height = start.height + (target.height - start.height) * ease
                            // A gentle bow downwards through the middle of the flight, zero at both
                            // ends, so the card cover is not hugging the panel's top edge on its way
                            // yet still lands exactly. Same curve as size and slide, so it stays in step.
                            val bow = if (appleFlight || swiftMorph || heroMode) 0f else {
                                target.height * 0.10f * 4f * ease * (1f - ease) * (1f - p())
                            }
                            val top = start.top + (target.top - start.top) * lifted + bow
                            return Rect(left, top, right, top + height)
                        }
                        // Static card cover: one straight line on screen from the mini
                        // player's cover to the card's resting place, driven by the same
                        // progress as the panel's own top and bottom. Both ends of the
                        // cover sit inside the panel's ends, and the panel's edges are
                        // each at least as far along as this progress, so the cover is
                        // inside the panel on every frame by construction: no clamps, no
                        // bow, no lift, and it keeps its square shape. Opening and
                        // closing take the same path. A music video's picture box takes it
                        // too; banner and the lyrics/queue thumbnail keep the earlier path.
                        fun dockedRect(rect: Rect, mini: Rect?): Rect {
                            if (mini == null) return rect
                            val anchor = dockFrame.anchor
                            if (dock == null || anchor == null || heroMode ||
                                p() > 0f || bannerShare() > 0f
                            ) {
                                return fitToPanel(towardsDock(rect, mini), true)
                            }
                            // Slightly behind the panel's own progress (never ahead of it), so
                            // the cover always keeps a gap from the panel's top edge while it
                            // opens; zero at both ends, so it still leaves and lands exactly.
                            // Cover statis: relatif terhadap panel dan linear sepanjang drag,
                            // seperti kartu yang menempel pada panel.
                            if (appleFlight || swiftMorph) {
                                val u = dockMotion?.dockCardProgress(dockT()) ?: dockT().coerceIn(0f, 1f)
                                // Posisi awal diukur dari tepi atas panel (bannerTopPx), sama
                                // seperti di pill, supaya cover tidak naik melewati panel.
                                val inset = dock.miniArtInset() ?: 0f
                                val from = Rect(
                                    mini.left,
                                    bannerTopPx + inset,
                                    mini.right,
                                    bannerTopPx + inset + mini.height,
                                )
                                return Rect(
                                    from.left + (rect.left - from.left) * u,
                                    from.top + (rect.top - from.top) * u,
                                    from.right + (rect.right - from.right) * u,
                                    from.bottom + (rect.bottom - from.bottom) * u,
                                )
                            }
                            val uClassic = Math.pow(
                                dockT().coerceIn(0f, 1f).toDouble(),
                                DOCK_CARD_LAG_CLASSIC.toDouble(),
                            ).toFloat()
                            val ox = anchor.x + boxLeftPx
                            val oy = anchor.y + dockFrame.offset - bannerTopPx
                            val fromClassic = mini.translate(ox, oy)
                            val toClassic = rect.translate(anchor.x + boxLeftPx, anchor.y - bannerTopPx)
                            return Rect(
                                fromClassic.left + (toClassic.left - fromClassic.left) * uClassic,
                                fromClassic.top + (toClassic.top - fromClassic.top) * uClassic,
                                fromClassic.right + (toClassic.right - fromClassic.right) * uClassic,
                                fromClassic.bottom + (toClassic.bottom - fromClassic.bottom) * uClassic,
                            ).translate(-ox, -oy)
                        }
                        // The banner's dissolve, firmed up into the cover's hard edge as
                        // it docks.
                        // How far the music video's picture has taken over from the
                        // flying still, over the last stretch of the dock.
                        fun videoHandoff(): Float {
                            if (!videoMode || p() > 0f) return 0f
                            return smootherStep(
                                ((dockT() - VIDEO_HANDOFF_FROM) / (1f - VIDEO_HANDOFF_FROM)).coerceIn(0f, 1f),
                            )
                        }
                        fun sleeveShown(): Float = bannerShown() *
                            (if (appleFlight) (dockMotion?.dockFadeIn(dockT()) ?: 1f) else dockEase(dockT()))
                        // Tinggi gambar di dalam sleeve selagi di-drag: rasionya sama
                        // dengan banner saat diam. Sisa sleeve di bawahnya diisi blur.
                        fun dockCoverHeight(width: Float, height: Float): Float {
                            if (!appleFlight || !docking() || bannerShare() <= 0f || p() > 0f || playerBounds.width <= 0) {
                                return height
                            }
                            val full = with(density) {
                                (stillBottomPx().takeIf { it > 0f } ?: heroHeight.toPx()) +
                                    CanvasFadeTuning.offset().coerceAtLeast(0f).dp.toPx()
                            }
                            return minOf(full * width / playerBounds.width, height)
                        }
                        val dockCoverLayout = Modifier.layout { measurable, constraints ->
                            val height = dockCoverHeight(
                                constraints.maxWidth.toFloat(),
                                constraints.maxHeight.toFloat(),
                            ).roundToInt()
                            val placeable = measurable.measure(
                                Constraints.fixed(constraints.maxWidth, height),
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.place(0, 0)
                            }
                        }
                        // Default dan legacy mesh: ukuran cover tidak dimodifikasi.
                        val dockCover: Modifier = if (appleFlight) dockCoverLayout else Modifier
                        fun sleeveCorner(): Dp {
                            val corner = 8.dp * (1f - sleeveShown())
                            val t = dockT()
                            if (dock == null || t >= 1f) return corner
                            // Banner full-bleed tetap membulat selama di-drag, baru rata
                            // di ujung saat panel hampir menutupi layar.
                            if (appleFlight && bannerShown() > 0f) {
                                // Sudutnya mengikuti sudut panel begitu cover selebar panel.
                                val grow = dockMotion?.dockCornerGrow(t, canvas != null) ?: t.coerceIn(0f, 1f)
                                val held = lerp(dock.miniArtCorner(), (dockMotion?.dockCornerTargetDp() ?: 20f).dp, grow)
                                return held * (1f - (dockMotion?.dockCornerRelease(t) ?: 0f))
                            }
                            return lerp(dock.miniArtCorner(), corner, t)
                        }

                        // The sleeve proper — card, banner and thumbnail in turn, see
                        // [sleeveRect]. Separate from the slot below, which keeps the
                        // card's place for the stats line and the gestures: a banner
                        // is not where the stats sit, nor where a drag should start.
                        Box(
                            modifier = Modifier
                                // Measured and placed at layout time rather than in
                                // composition, so the collapse costs a layout pass and
                                // not a recomposition per frame. Reports no height and
                                // only the box's width: the banner is wider than this
                                // box, and a child measured past its constraints gets
                                // re-centred on them. The width is so a right-to-left
                                // layout still places this at the box's left edge — a
                                // zero-wide node lands on its right, and the rect below,
                                // in left-to-right pixels, would start from there.
                                .layout { measurable, constraints ->
                                    // Stashed for the tile inside, which is measured
                                    // within this, and for the player's own draw.
                                    val mini = miniInBox()
                                    // Langsung dari cover mini ke rect tujuan (banner full-bleed),
                                    // tanpa mampir ke kartu di tengah: cover tetap menempel di tepi
                                    // kiri dan membesar ke kanan/atas sampai full bleed.
                                    val open = sleeveRect()
                                    // Which way the sheet is going, from its last movement:
                                    // opening rides the sheet as it always did, closing keeps
                                    // to the straighter path (see [DOCK_RIDE_SHARE]).
                                    val moved = dockFrame.offset - dockFrame.lastOffset
                                    if (!moved.isNaN() && moved != 0f) dockFrame.opening = moved < 0f
                                    dockFrame.lastOffset = dockFrame.offset
                                    if (mini != null) {
                                        // Eased toward the share of the direction the
                                        // sheet is going, not switched to it: a drag
                                        // that reverses must not move the cover.
                                        val shareTarget = if (dockFrame.opening) 1f else DOCK_RIDE_SHARE
                                        dockFrame.rideShare += (shareTarget - dockFrame.rideShare) * DOCK_RIDE_EASE
                                        dockFrame.ride = dockRide(open, mini) * dockFrame.rideShare
                                    } else {
                                        dockFrame.rideShare = 1f
                                    }
                                    val rect = dockedRect(open, mini)
                                    dockFrame.miniInBox = mini
                                    dockFrame.sleeve = rect
                                    val placeable = measurable.measure(
                                        Constraints.fixed(rect.width.roundToInt(), rect.height.roundToInt()),
                                    )
                                    layout(constraints.maxWidth, 0) {
                                        val x = rect.left.roundToInt()
                                        val y = rect.top.roundToInt()
                                        dockFrame.portalLeft = (boxLeftPx + x).toFloat()
                                        dockFrame.portalScale = 1f
                                        dockFrame.portalTop = (y - bannerTopPx).toFloat()
                                        placeable.place(x, y)
                                    }
                                }
                                // While it docks the sleeve is drawn by the player
                                // itself, over everything and outside the player's
                                // fade, rather than here among the things fading
                                // around it. The same node, laid out right here: only
                                // where its pixels land changes.
                                .drawWithContent {
                                    if (docking()) {
                                        dockFrame.recorded = true
                                        sleeveLayer.record { this@drawWithContent.drawContent() }
                                    } else {
                                        dockFrame.recorded = false
                                        drawContent()
                                    }
                                }
                                .graphicsLayer {
                                    // The paused shrink and the swipe nudge belong to
                                    // the full card alone. A banner shrinking or sliding
                                    // would open bare backdrop down the screen's edges,
                                    // and the mini player's cover does neither.
                                    val share = bannerShare()
                                    val idle = cardScale()
                                    val t = dockT()
                                    val open = idle + (1f - idle) * share
                                    val inPlace = spotifyCoverInPlace()
                                    val scale = if (inPlace) 1f else if (t >= 1f) open else 1f + (open - 1f) * t
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = if (inPlace) 0f else swipeSettle.value * (1f - p()) * (1f - share) * t
                                }
                                // Haze must observe the drawable layer itself, the
                                // banner included — a source on the surrounding layout
                                // only captured its mesh backdrop.
                                .hazeSource(playerHaze)
                                .graphicsLayer {
                                    // Hands its opacity to a full-bleed clip as the clip
                                    // takes over, and takes it straight back if there
                                    // is no clip mounted to hand it to. The clip is gone
                                    // by the collapse's half, so the sleeve is whole
                                    // again by the time it unmounts.
                                    // Whole while the clip's still is standing in for it.
                                    alpha = (
                                        if (clipFullscreen && !liveCanvasPanels &&
                                            (lyricsOpen || queueOpen || collapseStarted)
                                        ) {
                                            // Live blur off: cover fade in/out di header, tanpa terbang.
                                            smootherStep(((p() - 0.4f) / 0.6f).coerceIn(0f, 1f))
                                        } else if (liveCanvasPanels && (lyricsOpen || queueOpen || clipHeldForPanels)) {
                                            // The clip is blurred live behind the panel, both ways. A
                                            // full-screen Spotify clip's cover does not fly: it fades in
                                            // at the header on the way in and out again on the way back.
                                            if (clipFullscreen) {
                                                smootherStep(((p() - 0.4f) / 0.6f).coerceIn(0f, 1f))
                                            } else {
                                                // Klip non-Spotify ikut bertahan di belakang panel sebagai
                                                // latar blur; sleeve membawa frame pause-nya ke header.
                                                if (panelStillLeads()) {
                                                    1f
                                                } else {
                                                    maxOf(
                                                        smootherStep(((p() - 0.4f) / 0.6f).coerceIn(0f, 1f)),
                                                        1f - canvasCover.floatValue,
                                                    )
                                                }
                                            }
                                        } else if (stillTakesOver()) 1f
                                        else if (heroClip != null) 1f - canvasCover.floatValue
                                        else 1f
                                        ) *
                                        // Selama frame Spotify Canvas lama masih menutup
                                        // layar, sleeve lagu baru masuk perlahan di atasnya,
                                        // bukan muncul penuh dengan gambar lama di bawahnya.
                                        (if (dissolve.fullFrame != null && dissolve.fullProgress < 1f) {
                                            smootherStep(dissolve.fullProgress)
                                        } else {
                                            1f
                                        }) *
                                        // A music video has no square sleeve: its
                                        // picture box stands in, still frame first.
                                        // The sleeve is only the collapsed header's
                                        // thumbnail, and what flies to the mini player.
                                        (
                                            if (!videoMode) 1f
                                            else if (docking()) 1f - videoHandoff()
                                            else (p() * 2f - 1f).coerceIn(0f, 1f)
                                        )
                                }
                                .graphicsLayer {
                                    val shown = sleeveShown()
                                    // A drop shadow grounds a photo; on the flat
                                    // placeholder tile it has nothing to sit behind, so
                                    // it just reads as a second, darker square ringing
                                    // the first. Only cast it once there's actually art,
                                    // and only as a card: the banner has no edge to cast
                                    // one from, so it comes in over the second half of a
                                    // collapse, once the dissolve has all but gone. Let
                                    // go of on the way to the mini player, whose cover
                                    // sits flat in its bar.
                                    shadowElevation = if (art.loaded || dissolve.outgoing != null || dissolve.cutHold) {
                                        10.dp.toPx() * (1f - 2f * shown).coerceAtLeast(0f) * dockT()
                                    } else {
                                        0f
                                    }
                                    shape = dockFrame.cornerShape(sleeveCorner())
                                    // What `.shadow` did: it clips only when it casts.
                                    clip = art.loaded || dissolve.outgoing != null || dissolve.cutHold
                                }
                                .graphicsLayer {
                                    // Clipped a second time, as `.shadow` and then
                                    // `.clip` always did: a card's anti-aliased corners
                                    // come out as they did before the banner moved in.
                                    shape = dockFrame.cornerShape(sleeveCorner())
                                    clip = true
                                    // The mask below erases part of what this layer
                                    // drew, which it can only do in a buffer of its own.
                                    compositingStrategy = if (sleeveShown() > 0f) {
                                        CompositingStrategy.Offscreen
                                    } else {
                                        CompositingStrategy.Auto
                                    }
                                }
                                // The banner dissolves into the backdrop where the
                                // card's bottom edge would have been, and firms back
                                // up into that edge as it collapses.
                                .drawWithContent {
                                    drawContent()
                                    val shown = sleeveShown()
                                    // A hairline rim light on the card's edge:
                                    // tinted by the cover, brightest at the top-left
                                    // corner and fainter at the bottom-right, almost gone
                                    // between. Card only: it fades out with the shadow
                                    // as the banner or the mini player takes over.
                                    val rimAlpha = if (art.loaded) {
                                        (1f - 2f * shown).coerceAtLeast(0f) * dockT()
                                    } else {
                                        0f
                                    }
                                    if (rimAlpha > 0f) {
                                        // Centred on the edge, so half falls outside the
                                        // clip: 2dp drawn leaves a 1dp line inside.
                                        drawOutline(
                                            outline = dockFrame.cornerShape(sleeveCorner())
                                                .createOutline(size, layoutDirection, this),
                                            brush = Brush.linearGradient(
                                                0f to (artworkRim?.topLeft ?: playerTint).copy(alpha = 0.34f * rimAlpha),
                                                0.35f to (artworkRim?.middle ?: playerTint).copy(alpha = 0.06f * rimAlpha),
                                                0.65f to (artworkRim?.middle ?: playerTint).copy(alpha = 0.06f * rimAlpha),
                                                1f to (artworkRim?.bottomRight ?: playerTint).copy(alpha = 0.22f * rimAlpha),
                                                start = Offset.Zero,
                                                end = Offset(size.width, size.height),
                                            ),
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                                        )
                                    }
                                    if (shown > 0f) {
                                        // Mask yang sama dengan klip hidup (CanvasFadeTuning).
                                        // Gaya Apple Music: tanpa busur pudar di sleeve. Sleeve
                                        // dikomposisi setelah canvasExtension sehingga menutupi
                                        // sambungan blur; maka sambungan digambar ulang DI ATAS
                                        // sleeve dan memudar pelan lewat alpha-nya sendiri.
                                        // Saat next/prev canvas lagu baru sesaat null (appleCanvasHero false)
                                        // sementara sambungan masih tampil memudar: tetap digambar di atas
                                        // sleeve, kalau tidak sleeve menutupinya dengan tepi bawah tajam.
                                        if (appleCanvasHero || extensionLeaving.value) {
                                            // Sambungan belum/tidak tampil penuh: sedang memudar (canvas lagu
                                            // baru belum ada), atau baru naik (cover -> canvas saat prev/next,
                                            // strip belum jadi atau alpha masih naik). Pudar bawah sleeve
                                            // mengisi selisihnya, supaya tepi bawah cover tidak terbuka flat
                                            // sebelum sambungan blur menutupinya.
                                            val extensionVisible =
                                                (extensionReveal * extensionLeaveAlpha.floatValue).coerceIn(0f, 1f)
                                            val leaveMask = 1f - extensionVisible
                                            if (leaveMask > 0.001f) {
                                                drawTunedFadeMask(
                                                    endY = dockCoverHeight(size.width, size.height),
                                                    fadeFraction = stillFadeFraction(),
                                                    shown = shown * leaveMask,
                                                )
                                            }
                                            extDbg("sleeve redrawExt layerW=${extensionLayer.size.width} docking=${docking()}")
                                            // Selagi docking, portal sudah menggambarnya di atas sleeve.
                                            if (!docking() && extensionLayer.size.width > 0 &&
                                                CanvasFadeTuning.layerOn(CanvasFadeTuning.layerExtension)
                                            ) {
                                                translate(-dockFrame.portalLeft, -dockFrame.portalTop) {
                                                    drawLayer(extensionLayer)
                                                }
                                            }
                                        } else {
                                            extDbg("sleeve fadeMask (no extension) aHero=$appleCanvasHero leaving=${extensionLeaving.value}")
                                            drawTunedFadeMask(
                                                endY = dockCoverHeight(size.width, size.height),
                                                fadeFraction = stillFadeFraction(),
                                                shown = shown,
                                            )
                                        }
                                    }
                                    // Tidak ada blur kedua di sini: bagian yang dipudarkan
                                    // tembus ke blur latar player, satu-satunya blur.
                                },
                        ) {
                            // Empty state lives on this tile, not the AsyncImage: a
                            // background *and* a painter both trying to fill the same
                            // clipped shape is what read as two overlapping squares
                            // whenever there was nothing to paint. One layer, one square.
                            //
                            // Kept at the card's place and size however much of the
                            // banner the sleeve is standing in for: a placeholder is a
                            // card or it is nothing, and blown out to the banner it
                            // would only tint the top third of the screen. Under the
                            // cover, which hides it the moment there is one.
                            Box(
                                modifier = Modifier
                                    // As wide as the sleeve, for the same reason the
                                    // sleeve is as wide as its box: right to left.
                                    .layout { measurable, constraints ->
                                        val card = dockedRect(cardRect(), dockFrame.miniInBox)
                                        val sleeve = dockFrame.sleeve
                                        val placeable = measurable.measure(
                                            Constraints.fixed(card.width.roundToInt(), card.height.roundToInt()),
                                        )
                                        layout(constraints.maxWidth, 0) {
                                            placeable.place(
                                                (card.left - sleeve.left).roundToInt(),
                                                (card.top - sleeve.top).roundToInt(),
                                            )
                                        }
                                    }
                                    .graphicsLayer {
                                        // The card's own shrink and nudge, where the
                                        // sleeve around it is not taking them.
                                        val share = bannerShare()
                                        val idle = cardScale()
                                        val t = dockT()
                                        val scale = if (t >= 1f) {
                                            idle / (idle + (1f - idle) * share)
                                        } else {
                                            (1f + (idle - 1f) * t) / (1f + (idle + (1f - idle) * share - 1f) * t)
                                        }
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = swipeSettle.value * (1f - p()) * share * t
                                        // Its own corners only once it is smaller than
                                        // the sleeve; as the whole card it takes the
                                        // sleeve's clip, as it always did.
                                        shape = TileShape
                                        clip = share > 0f
                                    }
                                    .background(Color.Black.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!art.loaded && !canvasRendered && dissolve.outgoing == null && !dissolve.cutHold) {
                                    ZenithCoverPlaceholder(
                                        modifier = Modifier
                                            .size(110.dp)
                                            .graphicsLayer {
                                                val scale = 1f - 0.5f * p()
                                                scaleX = scale
                                                scaleY = scale
                                            },
                                    )
                                }
                            }
                            AsyncImage(
                                // Decode at the sleeve's *expanded* size, always.
                                // Coil otherwise sizes the decode to however large
                                // this is when the request goes out — and changing
                                // track from the queue does that while the sleeve is
                                // collapsed to a thumbnail, leaving a thumbnail-sized
                                // bitmap to be blown back up when the queue closes.
                                // Skipping tracks with the transport keeps it sharp
                                // only because the sleeve happens to be full size at
                                // that moment.
                                //
                                // Asked for at the source's own size rather than the
                                // sleeve's: the banner is taller than the card is
                                // wide, and the one bitmap has to serve both shapes
                                // with nothing to upscale between them.
                                model = art.request,
                                contentDescription = null,
                                // Video thumbnails are 16:9; letterboxing them inside
                                // the square sleeve looks like a broken frame.
                                contentScale = ContentScale.Crop,
                                onState = art::onState,
                                // TextureView-backed canvas frames can arrive
                                // before Coil has decoded the sleeve. Alpha alone
                                // doesn't hide this layer for that window: a
                                // TextureView composites through its own hardware
                                // layer, and on some devices that layer wins the
                                // stacking order against a sibling Compose layer
                                // even when that layer's alpha is zero — so the
                                // still image's empty placeholder still shows
                                // through, above a perfectly healthy animated
                                // cover. Skipping the draw call outright leaves
                                // nothing there to composite, in the wrong order
                                // or otherwise; the request stays mounted so
                                // loading still finishes in the background and
                                // [PlayerArtwork.loaded] still flips the moment it does.
                                modifier = Modifier
                                    .then(dockCover)
                                    .fillMaxSize()
                                    // Cover baru meluncur masuk dari arah gerak (next
                                    // dari kanan, previous dari kiri) sambil mengendap
                                    // dari sedikit membesar ke ukuran normal.
                                    .graphicsLayer {
                                        val left = 1f - dissolve.progress
                                        val ease = left * left
                                        // Setelah frame canvas: cover baru muncul dari
                                        // blur + sedikit zoom ke tajam, tanpa geser.
                                        val framed = dissolve.frame != null
                                        val fluid = dissolve.fluid && dissolve.outgoing != null && !framed
                                        val settle = if (dissolve.light) {
                                            1f + 0.02f * ease
                                        } else if (fluid) {
                                            1f + 0.045f * dissolve.punch * ease
                                        } else {
                                            1f + (if (framed) 0.07f else 0.12f) * dissolve.punch * ease
                                        }
                                        scaleX = settle
                                        scaleY = settle
                                        translationX = if (framed || fluid || dissolve.light) {
                                            0f
                                        } else {
                                            dissolve.direction * dissolve.punch * size.width * 0.05f * ease
                                        }
                                        renderEffect = if (fluid) {
                                            dissolve.shaderIn.effect(
                                                incoming = true,
                                                progress = dissolve.progress,
                                                direction = dissolve.direction,
                                                punch = dissolve.punch,
                                                seed = dissolve.seed,
                                                width = size.width,
                                                height = size.height,
                                            )
                                        } else if (framed && renderEffectBlurSupported && ease > 0.01f) {
                                            val radius = 24f * dissolve.punch * ease
                                            BlurEffect(radius, radius, TileMode.Clamp)
                                        } else {
                                            null
                                        }
                                    }
                                    .drawWithContent {
                                        val frame = still()
                                        if (frame == null) {
                                            if (art.loaded || !canvasRendered) drawContent()
                                        } else if (
                                            // The clip's still in place of the cover —
                                            // see [stillTakesOver] — and, for the reason
                                            // above, drawn only while it can be seen.
                                            stillTakesOver() || !canvasRendered ||
                                            (liveCanvasPanels && (lyricsOpen || queueOpen || clipHeldForPanels)) ||
                                            (heroMode && canvasCover.floatValue < 1f)
                                        ) {
                                            drawCropped(frame.image)
                                            // Landing on (or leaving) the mini player's
                                            // cover, which is the plain thumbnail: dissolve
                                            // the clip's frame into it rather than swap
                                            // at the last pixel.
                                            val swap = if (dock != null && art.loaded) {
                                                if (dockFrame.opening) {
                                                    ((DOCK_ART_SWAP_OPEN_FROM - dockT()) / DOCK_ART_SWAP_OPEN_SPAN).coerceIn(0f, 1f)
                                                } else {
                                                    ((DOCK_ART_SWAP_FROM - dockT()) / DOCK_ART_SWAP_SPAN).coerceIn(0f, 1f)
                                                }
                                            } else {
                                                0f
                                            }
                                            // Di ujung gerakan ke header lirik/queue, frame pause
                                            // melebur ke cover asli; arah sebaliknya saat kembali.
                                            val panelSwap = if (art.loaded && heroMode && canvas != null && !clipFullscreen) {
                                                smootherStep(((p() - 0.7f) / 0.3f).coerceIn(0f, 1f))
                                            } else {
                                                0f
                                            }
                                            val blend = maxOf(swap, panelSwap)
                                            if (blend > 0f) {
                                                thumbLayer.alpha = blend
                                                thumbLayer.record { this@drawWithContent.drawContent() }
                                                drawLayer(thumbLayer)
                                            }
                                        }
                                    },
                            )

                            // Cover sebelumnya, selalu ter-mount (alpha 0 saat tidak
                            // ada transisi) sehingga tidak pernah dimuat ulang dan
                            // tidak ada frame kosong. Saat transisi, cover lama
                            // tersapu keluar dari kiri ke kanan dengan tepi lembut
                            // sambil bergeser sedikit, memperlihatkan cover baru.
                            AsyncImage(
                                model = dissolve.held.request,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .then(dockCover)
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val sweeping = dissolve.outgoing != null
                                        val framed = dissolve.frame != null
                                        val t = dissolve.progress
                                        // framed: frame canvas menahan layar sampai lagu
                                        // pindah, lalu memudar (blur + zoom). Tanpa frame:
                                        // sapuan geser, kini dengan ekor memudar halus.
                                        alpha = when {
                                            framed && sweeping -> 1f - t
                                            framed -> 1f
                                            sweeping && dissolve.fluid -> 1f
                                            sweeping && dissolve.light -> 1f - smootherStep(t)
                                            sweeping -> 1f - smootherStep(((t - 0.62f) / 0.38f).coerceIn(0f, 1f))
                                            dissolve.cutHold -> 1f
                                            else -> 0f
                                        }
                                        // Cover lama ikut terbawa searah gerak (next ke
                                        // kiri, previous ke kanan), mengecil sedikit dan
                                        // miring seperti kartu yang dilepas.
                                        val move = dissolve.direction * dissolve.punch
                                        translationX = if (sweeping && !framed && !dissolve.fluid && !dissolve.light) -move * size.width * 0.30f * t else 0f
                                        val shrink = when {
                                            sweeping && framed -> 1f + 0.09f * dissolve.punch * t
                                            sweeping && dissolve.fluid -> 1f + 0.035f * dissolve.punch * smootherStep(t)
                                            sweeping && dissolve.light -> 1f - 0.02f * t
                                            sweeping -> 1f - 0.08f * dissolve.punch * t
                                            else -> 1f
                                        }
                                        scaleX = shrink
                                        scaleY = shrink
                                        rotationY = if (sweeping && !framed && !dissolve.fluid && !dissolve.light) move * 9f * t else 0f
                                        renderEffect = if (sweeping && !framed && dissolve.fluid) {
                                            dissolve.shaderOut.effect(
                                                incoming = false,
                                                progress = t,
                                                direction = dissolve.direction,
                                                punch = dissolve.punch,
                                                seed = dissolve.seed,
                                                width = size.width,
                                                height = size.height,
                                            )
                                        } else if (sweeping && !dissolve.light && renderEffectBlurSupported) {
                                            val radius = if (framed) {
                                                30f * dissolve.punch * smootherStep((t * 1.4f).coerceIn(0f, 1f))
                                            } else {
                                                12f * dissolve.punch * 4f * t * (1f - t)
                                            }
                                            if (radius > 0.5f) BlurEffect(radius, radius, TileMode.Clamp) else null
                                        } else {
                                            null
                                        }
                                        cameraDistance = 14f * this.density
                                        compositingStrategy = if (sweeping || framed) {
                                            CompositingStrategy.Offscreen
                                        } else {
                                            CompositingStrategy.Auto
                                        }
                                    }
                                    .drawWithContent {
                                        val grabbed = dissolve.frame
                                        if (grabbed != null) {
                                            // Klip portrait di hero tampil selebar player,
                                            // rata atas, setinggi aslinya. Frame-nya sudah
                                            // sebesar itu; di-crop ke kotak banner membuatnya
                                            // tampak ter-zoom dan bergeser dari canvas tadi.
                                            if (heroMode && grabbed.width < grabbed.height) {
                                                drawFrameTopAligned(grabbed)
                                            } else {
                                                drawCropped(grabbed)
                                            }
                                            return@drawWithContent
                                        }
                                        val meshSource = dissolve.meshBitmap
                                        if (dissolve.meshReady && meshSource != null) {
                                            dissolve.meshWarp.draw(
                                                this,
                                                meshSource,
                                                dissolve.progress,
                                                dissolve.direction,
                                                dissolve.punch,
                                                dissolve.seed,
                                            )
                                            return@drawWithContent
                                        }
                                        drawContent()
                                        if (dissolve.outgoing == null) return@drawWithContent
                                        // Efek cair memakai mask shader, bukan sapuan + kilau.
                                        if (dissolve.fluid || dissolve.light) return@drawWithContent
                                        val feather = size.width * 0.75f
                                        val forward = dissolve.direction >= 0f
                                        // Tepi sapuan: next menyapu dari kanan ke kiri,
                                        // previous dari kiri ke kanan. Tepi pudar sudah
                                        // masuk ke dalam cover sejak awal (lead), jadi sisi
                                        // yang disapu langsung terlihat memudar halus, bukan
                                        // datar dulu. Kekuatannya naik pelan (ramp) supaya
                                        // frame pertama tidak melompat.
                                        val lead = feather * 0.6f
                                        val ramp = smootherStep((dissolve.progress / 0.22f).coerceIn(0f, 1f))
                                        val startEdge = if (forward) size.width - lead else -feather + lead
                                        val endEdge = if (forward) -feather else size.width
                                        val start = startEdge + (endEdge - startEdge) * dissolve.progress
                                        drawRect(
                                            brush = Brush.horizontalGradient(
                                                colorStops = Array(FADE_CURVE_STOPS + 1) { i ->
                                                    val t = i / FADE_CURVE_STOPS.toFloat()
                                                    val base = if (forward) 1f - smootherStep(t) else smootherStep(t)
                                                    val keep = 1f - (1f - base) * ramp
                                                    t to Color.Black.copy(alpha = keep)
                                                },
                                                startX = start,
                                                endX = start + feather,
                                            ),
                                            blendMode = BlendMode.DstIn,
                                        )
                                        // Kilau cahaya yang ikut berjalan di tepi sapuan,
                                        // paling terang di tengah transisi.
                                        val glint = 4f * dissolve.progress * (1f - dissolve.progress) *
                                            0.35f * dissolve.punch
                                        if (glint > 0.01f) {
                                            val mid = start + feather * 0.5f
                                            val half = feather * 0.28f
                                            drawRect(
                                                brush = Brush.horizontalGradient(
                                                    colors = listOf(
                                                        Color.Transparent,
                                                        Color.White.copy(alpha = glint),
                                                        Color.Transparent,
                                                    ),
                                                    startX = mid - half,
                                                    endX = mid + half,
                                                ),
                                                blendMode = BlendMode.Plus,
                                            )
                                        }
                                    },
                            )

                            // Where the clip plays when it can't have the banner:
                            // inside the same clip as the still art, taking the
                            // sleeve's corners, shadow and paused shrink for free.
                            if (!heroMode && canvas != null) {
                                WhileShown({ !collapsePastHalf }) {
                                    val stillStart = remember(canvas.url) { stillAtMount() }
                                    CanvasArtworkPlayer(
                                        canvas = canvas,
                                        isPlaying = isPlaying,
                                        // The panels first: a collapse the tap asked
                                        // for is paused from the tap, and then never
                                        // asks after its first frame of movement.
                                        pausedForTransition = lyricsOpen || queueOpen || queueDragging ||
                                            collapseStarted || videoHeld || overlayOpen.value || artistPopupOpen,
                                        // The same stand-in as the banner's clip; here
                                        // the still is drawn by the sleeve around it.
                                        presentationAlpha = { if (stillTakesOver()) 0f else clipMixFade.value },
                                        startPositionMs = stillStart?.positionMs ?: 0L,
                                        revealInstantly = stillStart != null,
                                        captureStill = stillMoving,
                                        onStillCaptured = onStillCaptured,
                                        onResumed = onClipResumed,
                                        frameGrab = canvasFrameGrab,
                                        onRenderedChanged = { canvasRendered = it },
                                        frameCapturePx = if (legacyMesh) CANVAS_FRAME_CAPTURE_PX else LIVE_BLUR_CAPTURE_PX,
                                        onFrameCaptured = {
                                            if (!tabletArtworkBackdrop && !lyricsOpen && !queueOpen &&
                                                !dockMoving && !collapseStarted
                                            ) {
                                                acceptCanvasFrame(it)
                                            }
                                        },
                                        refreshFrameEveryMs = if (
                                            tabletArtworkBackdrop || lyricsOpen || queueOpen || dockMoving ||
                                                collapseStarted
                                        ) null else meshRefreshMs,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }

                        // Ketuk dua kali pada cover = Like, dengan efek bintang.
                        val doubleTapLike = rememberDoubleTapLikeState()

                        // The card's slot: where the sleeve sits as a card, whether or
                        // not it is being drawn as one. Holds the stats line and takes
                        // the gestures, both of which belong to the card's place even
                        // while the artwork runs full bleed around it.
                        Box(
                            modifier = Modifier
                                // The lambda overload deliberately: the Dp one reads
                                // its arguments at composition, so an animated offset
                                // recomposes and re-measures this Box once per frame.
                                // Read at placement instead, the same movement costs a
                                // placement pass.
                                .offset {
                                    // In full bleed the sleeve is wider than this box, but
                                    // the node itself is clamped to the box, so it is moved
                                    // by the half it cannot hold: its centre stays the
                                    // sleeve's centre and the stats stay centred on screen.
                                    val side = artSize().roundToPx()
                                    val nodeWidth = side.coerceAtMost(boxWidthPx)
                                    IntOffset(
                                        artStart().roundToPx() + (side - nodeWidth) / 2,
                                        artTop().roundToPx(),
                                    )
                                }
                                // What `.size(artSize)` measured, asked at measure
                                // time instead of composition. Measured at the full side,
                                // not clamped to the box, so the content is centred on the
                                // sleeve's real width and overhangs the node evenly.
                                .layout { measurable, constraints ->
                                    val side = artSize().roundToPx()
                                    val placeable = measurable.measure(Constraints.fixed(side, side))
                                    val nodeWidth = side.coerceAtMost(constraints.maxWidth)
                                    layout(nodeWidth, side) {
                                        placeable.placeRelative(-(side - nodeWidth) / 2, 0)
                                    }
                                }
                                // Where the dismiss band starts. Read here, above the
                                // paused shrink below, so the band covers the sleeve's
                                // slot rather than the 86% of it that is drawn while
                                // paused — the ring of backdrop the shrink opens up is
                                // still the artwork as far as a finger is concerned, and
                                // a band that breathed with the shrink would hand it
                                // back and forth on every play and pause.
                                .onGloballyPositioned { dismissBandTop = it.boundsInRoot().top }
                                .graphicsLayer {
                                    // The paused shrink and the swipe nudge only make
                                    // sense on the full sleeve.
                                    val idle = cardScale()
                                    scaleX = idle
                                    scaleY = idle
                                    translationX = swipeSettle.value * (1f - p())
                                }
                                // Collapsed, the sleeve is the way back: tapping the
                                // thumbnail puts the queue or the lyrics away again.
                                .then(
                                    if (queueOpen || lyricsOpen) {
                                        Modifier.clickable {
                                            queueOpen = false
                                            closeLyrics()
                                        }
                                    } else {
                                        Modifier.doubleTapToLike(
                                            state = doubleTapLike,
                                            enabled = (signedIn || song.localUri != null) &&
                                                !song.videoId.startsWith("radio:"),
                                        ) {
                                            // Hanya menyukai: ketuk dua kali pada lagu yang
                                            // sudah disukai tidak membatalkannya.
                                            if (likeStatus != LikeStatus.LIKE) {
                                                haptics.play(Haptic.ToggleOn)
                                                onToggleLike()
                                            } else {
                                                haptics.play(Haptic.Tap)
                                            }
                                        }
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            // Measured stats stay on the sleeve's bottom centre. They
                            // fade away with Spotify's lower control deck rather than
                            // following the compact credits to the bottom edge.
                            WhileShown({ !collapsePastHalf }) {
                                SleeveNerdStats(
                                    song = song,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .graphicsLayer {
                                            // Tidak tampil selama cover terbang: cover digambar di
                                            // atas semuanya dan akan menutupi teks ini. headerReveal
                                            // baru naik setelah sheet terbuka penuh (cover sudah mendarat).
                                            alpha = (1f - p() * 2f) * spotifyChromeAlpha * headerReveal.value
                                        },
                                )
                            }
                            DoubleTapLikeBurst(
                                state = doubleTapLike,
                                reduceMotion = lyricsTranslation.reduceMotion,
                                modifier = Modifier.matchParentSize(),
                            )
                        }

                        // The music video, across the player's whole width — the
                        // same gutters as everything under it — at its own shape,
                        // centred where the sleeve's square sits. Not the sleeve's
                        // width: that square is bounded by the screen's height, so
                        // on a phone it is narrower than the screen. Nor its paused
                        // shrink: a video doesn't breathe. Put away for the
                        // collapse into the lyrics or the queue, where the thumbnail
                        // is the still sleeve, and for the trip to the mini player,
                        // which takes the picture over.
                        if (videoMode) {
                            WhileShown({ !collapsePastHalf && (!docking() || videoHandoff() > 0f) }) {
                                val videoAspect by PlayerPlatform.host.musicVideoAspect
                                    .collectAsStateWithLifecycle()
                                val aspect = videoAspect.coerceIn(1f, 2.4f)
                                Box(
                                    modifier = Modifier
                                        .offset {
                                            if (squareVideo) {
                                                val side = artSize().roundToPx()
                                                // Node di-clamp ke lebar box seperti sleeve; kelebihannya
                                                // (sisi card > lebar box) dibagi rata ke kiri-kanan.
                                                val nodeWidth = side.coerceAtMost(boxWidthPx)
                                                return@offset IntOffset(
                                                    fromStart(
                                                        artStart().roundToPx() + (side - nodeWidth) / 2f,
                                                        nodeWidth.toFloat(),
                                                    ).roundToInt(),
                                                    artTop().roundToPx(),
                                                )
                                            }
                                            val height = (boxWidthPx / aspect).roundToInt()
                                            val centre = (artTop() + artSize() / 2).roundToPx()
                                            IntOffset(0, centre - height / 2)
                                        }
                                        .layout { measurable, _ ->
                                            val width = if (squareVideo) artSize().roundToPx() else boxWidthPx
                                            val height = if (squareVideo) width else (boxWidthPx / aspect).roundToInt()
                                            val placeable = measurable.measure(Constraints.fixed(width, height))
                                            val nodeWidth = width.coerceAtMost(boxWidthPx)
                                            layout(nodeWidth, height) {
                                                placeable.placeRelative(-(width - nodeWidth) / 2, 0)
                                            }
                                        }
                                        .graphicsLayer {
                                            alpha = (1f - p() * 2f).coerceIn(0f, 1f) *
                                                (if (docking()) videoHandoff() else 1f)
                                            translationX = swipeSettle.value * (1f - p())
                                        },
                                ) {
                                    // Black with a spinner under the picture until
                                    // its first frame lands.
                                    if (!videoRendered) {
                                        VideoLoadingBackdrop(
                                            Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(10.dp)),
                                        )
                                    }
                                    MusicVideoSurface(
                                        videoId = song.videoId,
                                        fit = !squareVideo,
                                        onRenderedChanged = { videoRendered = it },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(10.dp)),
                                    )
                                    VideoCornerControls(
                                        fullscreen = false,
                                        onToggleFullscreen = screenOrientation::landscape,
                                        onOpenQuality = { showVideoQuality = true },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp),
                                    )
                                }
                            }
                        }

                        // Sits in the gap under the sleeve, clear of its rounded
                        // corners and shadow — no box, no clip, nothing for the art
                        // itself to be cropped by. Just a glyph that fades in with
                        // the drag to hint which way a release would skip.
                        //
                        // Shown under the banner as well as under the card, and it is
                        // the only feedback the drag has there: a card can slide with
                        // the finger, but a full-bleed image sliding would open a strip
                        // of bare backdrop down one edge of the screen. It lands where
                        // the banner has all but dissolved, so it reads against the
                        // backdrop rather than against the artwork.
                        if (swipeHintShown) {
                            val showNext = swipeHintNext
                            val enabled = if (showNext) hasNext else hasPrevious
                            val hintAlpha = if (enabled) 0.85f else 0.3f
                            Icon(
                                imageVector = if (showNext) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .offset {
                                        IntOffset(0, (artTop() + artSize() + (ART_TITLE_GAP - 16.dp) / 2).roundToPx())
                                    }
                                    .size(16.dp)
                                    .graphicsLayer {
                                        alpha = (abs(swipeSettle.value) / swipeThreshold)
                                            .coerceIn(0f, 1f) * (1f - p()) * hintAlpha
                                    },
                            )
                        }

                        // ---- Title + menu ----
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                // Collapsed, this row shares the header with the sleeve
                                // rather than sitting under it, and the two are not the
                                // same height — centring the credits in the taller of
                                // the two boxes left them riding low against the
                                // artwork they belong to. Only as it collapses: opened
                                // out, the row is below the sleeve and owns its band.
                                // Read the animated value during placement. The Dp
                                // overload would recompose and remeasure this whole
                                // weighted player region on every animation frame.
                                .offset {
                                    IntOffset(
                                        x = 0,
                                        y = (
                                            currentTitleTop() -
                                                lerp(0.dp, (HEADER_HEIGHT - THUMB_SIZE) / 2, p())
                                        ).roundToPx(),
                                    )
                                }
                                // What `.padding(start = titleStart)` laid out, asked at
                                // measure time instead of composition.
                                .layout { measurable, constraints ->
                                    val start = titleStart().roundToPx()
                                    val placeable = measurable.measure(constraints.offset(horizontal = -start))
                                    layout(
                                        constraints.constrainWidth(placeable.width + start),
                                        constraints.constrainHeight(placeable.height),
                                    ) { placeable.placeRelative(start, 0) }
                                }
                                .height(HEADER_HEIGHT)
                                // Where the dismiss band ends — see its top on the
                                // artwork above. Taken from the row rather than added up
                                // from the sleeve so the gap between the two is inside
                                // the band as well: it is a gap in one block, not a seam
                                // between two, and a finger should not be able to find it.
                                .onGloballyPositioned { dismissBandBottom = it.boundsInRoot().bottom }
                                .onGloballyPositioned { dockFrame.titleRow = it }
                                // While docking, drawn by the player's own draw above
                                // the artwork rather than here beneath it.
                                .drawWithContent {
                                    if (docking()) {
                                        titleLayer.record { this@drawWithContent.drawContent() }
                                    } else {
                                        drawContent()
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // How far the title and artist may run out past the left of
                            // the row, to the screen's edge, where their fade is. Only
                            // while the credits are the screen: collapsed, that edge is
                            // the thumbnail.
                            val bleedNow = {
                                if (!(lyricsOpen || queueOpen || queueDragging) && !collapsePastSettling) {
                                    PLAYER_GUTTER
                                } else {
                                    0.dp
                                }
                            }
                            Column(
                                Modifier
                                    .weight(1f)
                                    // Scaling the already measured type is a draw-only
                                    // operation. Animating fontSize forced both marquee
                                    // texts through shaping and measurement every frame.
                                    .graphicsLayer {
                                        val scale = 1f - 0.2f * p()
                                        scaleX = scale
                                        scaleY = scale
                                        transformOrigin = TransformOrigin(0f, 0.5f)
                                    }
                                    // Wider to the left by the bleed, reporting its old
                                    // width, so the buttons beside it stay where they were
                                    // while the clip and fade of the lines inside reach
                                    // the screen's edge.
                                    .layout { measurable, constraints ->
                                        val bleed = bleedNow().roundToPx()
                                        val placeable = measurable.measure(
                                            constraints.copy(
                                                minWidth = constraints.minWidth + bleed,
                                                maxWidth = if (constraints.hasBoundedWidth) {
                                                    constraints.maxWidth + bleed
                                                } else {
                                                    constraints.maxWidth
                                                },
                                            ),
                                        )
                                        layout((placeable.width - bleed).coerceAtLeast(0), placeable.height) {
                                            placeable.placeRelative(-bleed, 0)
                                        }
                                    },
                            ) {
                                // Only the title's own overflow gates the artist's stagger
                                // below — an artist line that's long on its own has no
                                // reason to wait on a title that already fits.
                                var titleOverflowing by remember { mutableStateOf(false) }
                                // Only while these credits are the screen. Collapsed into
                                // a header over the queue or the lyrics they are a label
                                // on a list, and a label that crawls pulls the eye off
                                // whatever is being read below it.
                                //
                                // Asked inside the crossfade's own content, so the
                                // switch recomposes the two lines and not the box
                                // round the whole sleeve — and asked of the panels
                                // first, so a collapse a tap asked for stops the crawl
                                // with the tap, instead of a frame into the movement.
                                val scrolls = {
                                    !(lyricsOpen || queueOpen || queueDragging) && !collapsePastSettling
                                }
                                // Targeted on the words rather than the videoId: two
                                // cuts that share a title cross-fade into the exact
                                // same text, which is nothing at all and leaves the
                                // marquee where it was; a cut that renames the song
                                // ("… (Live)") dissolves into the new one instead of
                                // snapping while the rest of the switch moves around
                                // it.
                                TrackTextSwitch(song, Modifier.fillMaxWidth()) { shown ->
                                    val scrolling = scrolls()
                                    val bleed = bleedNow()
                                    val artistColor = LocalPlayerTint.current.copy(alpha = 0.55f)
                                    // Putih transparan dengan blend ADD di atas warna artis.
                                    val artistPlus = Color.White.copy(alpha = 0.45f)
                                    Column {
                                        MarqueeText(
                                            text = shown.title,
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontSize = 20.sp,
                                            ),
                                            color = Color.White,
                                            enabled = scrolling,
                                            edgeBleed = bleed,
                                            badge = if (shown.isExplicit == true) {
                                                { ExplicitBadge(color = artistColor) }
                                            } else {
                                                null
                                            },
                                            badgeWidth = com.music.zenith.ui.components.explicitBadgeSide(),
                                            badgeLeading = queueOpen,
                                            onOverflowChange = { titleOverflowing = it },
                                            modifier = Modifier.opensArtistPopup(
                                                credit = remember(shown.artist, shown.artists, shown.artistId) {
                                                    artistCredits(shown.artist, shown.artists, shown.artistId)
                                                        .firstOrNull()
                                                },
                                                onOpenArtist = onOpenArtist,
                                            ),
                                        )
                                        ArtistCreditsMarquee(
                                            text = shown.artist,
                                            credits = remember(shown.artist, shown.artists, shown.artistId) {
                                                artistCredits(shown.artist, shown.artists, shown.artistId)
                                            },
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontWeight = FontWeight.W500,
                                                fontSize = 20.sp,
                                            ),
                                            color = artistPlus,
                                            enabled = scrolling,
                                            edgeBleed = bleed,
                                            startDelayMillis = if (titleOverflowing) MARQUEE_ARTIST_STAGGER_MS else 0L,
                                            onOpenArtist = onOpenArtist,
                                            modifier = Modifier.plusLighter(),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            // Beside the credits rather than down in the toggle row:
                            // liking is about *this song*, and the row below is about
                            // how the queue plays. Guests get nothing to tap, since
                            // there's no account to record it against — except on a
                            // local file or a finished download, whose star is the
                            // device's own Liked playlist and needs no account.
                            if ((signedIn || song.localUri != null) && !song.videoId.startsWith("radio:")) {
                                val liked = likeStatus == LikeStatus.LIKE
                                CircleGlyph(
                                    icon = if (liked) ZenithIcons.StarFilled else ZenithIcons.Star,
                                    contentDescription = stringResource(
                                        if (liked) Res.string.remove_from_liked else Res.string.like,
                                    ),
                                    onClick = onToggleLike,
                                    active = liked,
    haptic = if (liked) Haptic.ToggleOff else Haptic.ToggleOn,
    size = 28.dp,
    popOnActive = true,
)
Spacer(Modifier.width(12.dp))
                            }
                            // While the lyrics are up the menu glyph becomes the share
                            // entry: the same pick mode a long-press on a line opens,
                            // only on phones where a card can actually be made. While
                            // picking it is the way back out again — the bar below
                            // already holds Share.
                            // Only once the sleeve has fully collapsed: the moment it starts
                            // coming back the glyph is the menu again.
                            // And only while the half player under the lyrics is tucked
                            // away: with it up, the screen is the player again and the
                            // glyph is its menu. A pick in progress keeps its Close
                            // whichever way the controls are.
                            val lyricsShareGlyphVisible = lyricsOpen && collapseDone && lyricsShareEnabled &&
                                !lyrics.isNullOrEmpty() && (!lyricsControlsOpen || lyricPicker.picking)
                            CircleGlyph(
                                icon = when {
                                    showRevertCue -> Icons.AutoMirrored.Rounded.Undo
                                    lyricsShareGlyphVisible && lyricPicker.picking -> Icons.Rounded.Close
                                    lyricsShareGlyphVisible -> LocalShareIcon.current
                                    else -> Icons.Rounded.MoreHoriz
                                },
                                contentDescription = stringResource(
                                    when {
                                        showRevertCue -> Res.string.more
                                        lyricsShareGlyphVisible && lyricPicker.picking -> Res.string.cancel
                                        lyricsShareGlyphVisible -> Res.string.share
                                        else -> Res.string.more
                                    },
                                ),
                                onClick = when {
                                    showRevertCue -> onOpenMenu
                                    lyricsShareGlyphVisible && lyricPicker.picking -> lyricPicker.cancel
                                    lyricsShareGlyphVisible -> lyricPicker.beginPicking
                                    else -> onOpenMenu
                                },
                                haptic = if (lyricsShareGlyphVisible && !showRevertCue) {
                                    Haptic.Select
                                } else {
                                    Haptic.Tap
                                },
                                size = 28.dp,
                                modifier = Modifier.menuAnchor(),
                            )
                        }

                        // [lyricsOpen] asked first: a close has already hidden the
                        // panel, and doesn't then listen for the sleeve leaving the
                        // header — which is its first frame of moving.
                        val lyricsPanelVisible = lyricsOpen
                        val lyricsPanelShown = lyricsPanelVisible || (leavingLyrics && !lyricsOpen)
                        // Prewarmed offscreen (stage 2) so opening costs no composition.
                        if (lyricsPanelShown || playerPrewarmStage >= 2) {
                                LyricsTranslationMotion(
                                    trigger = lyricsTranslation.transition,
                                    reduceMotion = lyricsTranslation.reduceMotion,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = HEADER_HEIGHT)
                                        // Keep the prepared list measured but completely
                                        // outside hit-testing/drawing until it is needed.
                                        .offset {
                                            if (lyricsPanelShown || lyricAnim.value > 0.001f) IntOffset.Zero else IntOffset(100_000, 0)
                                        }
                                        // Arrives after the sleeve has finished collapsing
                                        // into the header rather than during — see
                                        // [collapseDone]. Fading lyrics in over a sleeve
                                        // still mid-collapse doubled the same movement in
                                        // two places on screen at once, and composing them
                                        // there was what made the collapse stutter.
                                        .graphicsLayer {
                                            val swap = paneSwap.floatValue
                                            val travel = 18.dp.toPx()
                                            val a = lyricAnim.value
                                            if (lyricsPanelVisible) {
                                                alpha = (a - 0.3f).coerceAtLeast(0f) / 0.7f
                                                if (leavingQueue) {
                                                    val s = 0.9f + 0.1f * a
                                                    scaleX = s
                                                    scaleY = s
                                                } else {
                                                    translationY = (1f - a) * 800f
                                                }
                                            } else if (lyricsPanelShown) {
                                                alpha = panelFade.value * (1f - swap)
                                                translationY = -swap * travel * 0.5f
                                                val s = 1f - 0.03f * swap
                                                scaleX = s
                                                scaleY = s
                                            } else if (a > 0.001f) {
                                                alpha = (a - 0.3f).coerceAtLeast(0f) / 0.7f
                                                translationY = (1f - a) * 800f
                                            } else {
                                                alpha = 0f
                                            }
                                        },
                                ) { particleProgress ->
                                    // Selama memudar keluar (atau satu frame saat lagu baru
                                    // tiba), panel memegang isi lagu lama, bukan skeleton baru.
                                    val lyricsLeaving = lyricsExit?.takeIf { !lyricsOpen }
                                        ?: lyricsHold
                                            .takeIf {
                                                lyricsOpen && lyricsExit == null &&
                                                    it.trackId != song.videoId
                                            }
                                            ?.let {
                                                LyricsExit(it.trackId, it.lines, it.subLines, it.looking)
                                            }
                                    LyricsPanel(
                                        lines = lyricsLeaving?.lines ?: lyrics.orEmpty(),
                                        subLines = if (lyricsLeaving != null) {
                                            lyricsLeaving.subLines
                                        } else {
                                            lyricsTranslation.subLines
                                        },
                                        trackKey = lyricsLeaving?.trackId ?: song.videoId,
                                        playhead = lyricsPlayhead,
                                        looking = lyricsLeaving?.looking ?: !lyricsUnavailable,
                                        isPlaying = isPlaying && position.advancing,
                                        active = lyricsPanelVisible,
                                        onSeekToLine = seekToLyric,
                                        providerFooter = lyricsTranslation.status
                                            .takeIf { it.isNotBlank() && !lyrics.isNullOrEmpty() },
                                        onProviderFooterClick = { showLyricsProviders = true },
                                        controlsOpen = lyricsControlsOpen,
                                        onRevealControls = { lyricsControlsOpen = true },
                                        onHideControls = { lyricsControlsOpen = false },
                                        translationProgress = particleProgress,
                                        onScrollingChange = { lyricsScrolling = it },
                                        canPick = lyricsShareEnabled,
                                        picking = lyricPicker.picking,
                                        picked = lyricPicker.picks,
                                        onPickLine = lyricPicker.pick,
                                        onTogglePick = lyricPicker.toggle,
                                        hazeState = playerHaze,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                            // Floated over the foot of the lyrics rather than placed in
                            // the controls below them. In the controls it was a row of
                            // layout like any other, and the bottom block is measured at
                            // its natural height — so the button's 34dp came straight
                            // off the panel above it and the lyrics lost a line. Drawn
                            // here it costs the panel nothing and still reads as sitting
                            // on top of the half player, because that is where it is.
                            //
                            // Arrives and leaves on the controls' own fade: the panel is
                            // for reading, and a control parked over the words when
                            // nobody asked for the controls is one more thing between
                            // the reader and them.
                            val translateShown = lyricsPanelVisible && collapseDone && lyricsControlsOpen
                            val translateFade by animateFloatAsState(
                                targetValue = if (translateShown) 1f else 0f,
                                animationSpec = tween(if (translateShown) 220 else 160),
                                label = "translateFade",
                            )
                            val globeMenu = remember { LyricsGlobeMenu() }
                            LaunchedEffect(translateShown) {
                                if (!translateShown) globeMenu.open = false
                            }
                            if (translateFade > 0.01f && !lyricPicker.picking) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .offset(y = 30.dp)
                                        .graphicsLayer { alpha = translateFade },
                                ) {
                                    RomanizationToggleButton(
                                        hazeState = playerHaze,
                                        state = lyricsTranslation.romanizationState,
                                        showingRomanization = lyricsTranslation.showingRomanization,
                                        enabled = translateShown && !lyrics.isNullOrEmpty(),
                                        onClick = lyricsTranslation.toggleRomanization,
                                        onProviders = { showLyricsProviders = true },
                                        // Not tappable on the way out, like the translate disc.
                                        menuEnabled = translateShown,
                                        menu = globeMenu,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .offset(y = 30.dp)
                                        .graphicsLayer { alpha = translateFade },
                                ) {
                                    TranslationToggleButton(
                                        hazeState = playerHaze,
                                        state = lyricsTranslation.translationState,
                                        showingTranslation = lyricsTranslation.showingTranslation,
                                        // Not tappable on the way out: a disc at 20%
                                        // opacity is on its way to gone, not a target.
                                        enabled = translateShown && !lyrics.isNullOrEmpty(),
                                        onClick = lyricsTranslation.toggleTranslation,
                                    )
                                }
                            }
                            LyricsGlobeMenuHost(
                                hazeState = playerHaze,
                                menu = globeMenu,
                                state = lyricsTranslation.romanizationState,
                                showingRomanization = lyricsTranslation.showingRomanization,
                                enabled = !lyrics.isNullOrEmpty(),
                                onRomanize = lyricsTranslation.toggleRomanization,
                                onProviders = { showLyricsProviders = true },
                            )
                            // The bar arrives and leaves without a transition of its own:
                            // it is an instruction over the words, and one that has to
                            // be legible the instant it is on. Anything that animated
                            // would be over the reader's first pick anyway.
                            if (lyricPicker.picking) {
                                LyricsPickBar(
                                    shareEnabled = lyricPicker.picks.isNotEmpty() &&
                                        !lyricPicker.overBudget,
                                    onCancel = lyricPicker.cancel,
                                    onShare = lyricPicker.share,
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                )
                            }
                        }

                        // Toggles and the queue arrive after the sleeve has finished
                        // travelling, and leave before it starts coming back.
                        // Held back until the sleeve has settled, exactly as the lyric
                        // sheet above is — except while a finger is actually dragging
                        // the queue in. A drag is direct manipulation: the queue has to
                        // be under the finger the whole way for the gesture to mean
                        // anything, and the person doing it is setting the pace, so
                        // there is no animation of ours for the composition to trip up.
                        //
                        // Gone with [queueOpen], as the lyrics are with theirs, rather
                        // than a frame later when the sleeve first moves: listening
                        // for that frame was a recomposition on it.
                        val queuePanelVisible = !lyricsOpen &&
                            (queueDragging || (queueOpen && queueShowing))
                        val queuePanelShown = queuePanelVisible || (leavingQueue && lyricsOpen)
                        // Prewarmed offscreen (stage 3) so opening costs no composition.
                        if (queuePanelShown || playerPrewarmStage >= 3) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = HEADER_HEIGHT)
                                    // Strip lirik mati: slotnya di deck tinggal ruang kosong,
                                    // jadi panel queue ikut turun menutupinya (digambar di
                                    // bawah deck) alih-alih berhenti jauh di atas scrubber.
                                    .layout { measurable, constraints ->
                                        if (lyricStripEnabled || !constraints.hasBoundedHeight) {
                                            val p = measurable.measure(constraints)
                                            return@layout layout(p.width, p.height) { p.place(0, 0) }
                                        }
                                        val h = constraints.maxHeight + 36.dp.roundToPx()
                                        val placeable = measurable.measure(
                                            constraints.copy(minHeight = h, maxHeight = h),
                                        )
                                        layout(placeable.width, constraints.maxHeight) { placeable.place(0, 0) }
                                    }
                                    .offset {
                                        if (queuePanelShown) IntOffset.Zero else IntOffset(100_000, 0)
                                    }
                                    .graphicsLayer {
                                        val swap = paneSwap.floatValue
                                        val travel = 18.dp.toPx()
                                        if (!queuePanelVisible) {
                                            // Keluar menuju lirik: memudar sambil naik tipis.
                                            alpha = if (queuePanelShown) panelFade.value * (1f - swap) else 0f
                                            translationY = if (queuePanelShown) -swap * travel * 0.5f else 0f
                                            val s = if (queuePanelShown) 1f - 0.03f * swap else 1f
                                            scaleX = s
                                            scaleY = s
                                        } else {
                                            alpha = if (queueDragging) {
                                                ((queueSlide.floatValue - 0.45f) / 0.55f).coerceIn(0f, 1f)
                                            } else {
                                                maxOf(
                                                    queueAnim.value,
                                                    ((queueSlide.floatValue - 0.45f) / 0.55f).coerceIn(0f, 1f),
                                                ) * swap
                                            }
                                            translationY = (
                                                if (queueDragging) {
                                                    (1f - queueSlide.floatValue) * 26.dp.toPx()
                                                } else {
                                                    (1f - queueAnim.value) * 200f
                                                }
                                            ) + (1f - swap) * travel
                                            val s = 0.97f + 0.03f * swap
                                            scaleX = s
                                            scaleY = s
                                        }
                                    },
                            ) {
                                InlineQueue(
                                    queue = queue,
                                    currentIndex = queueIndex,
                                    autoplayEnabled = autoplayEnabled,
                                    controlsLocked = controlsLocked,
                                    onJumpTo = onJumpTo,
                                    onRemove = onRemoveFromQueue,
                                    onMove = onMoveInQueue,
                                    onClear = onClearQueue,
                                    onLongPress = onOpenQueueMenu,
                                    onScrollingChange = { queueScrolling = it },
                                    onDragActiveChange = onQueueDragActiveChange,
                                    shuffleEnabled = shuffleEnabled,
                                    repeatMode = repeatMode,
                                    onToggleShuffle = onToggleShuffle,
                                    onCycleRepeat = onCycleRepeat,
                                    onToggleAutoplay = onToggleAutoplay,
                                    hazeState = playerHaze,
                                    collapsePlayerOnScroll = true,
                                    onRevealPlayer = { queueControlsOpen = true },
                                    onHidePlayer = { queueControlsOpen = false },
                                    bottomFade = if (lyricStripEnabled) 28.dp else 14.dp,
                                    // Tanpa strip lirik panel diukur 36dp lebih tinggi dari slotnya.
                                    bottomInset = if (lyricStripEnabled) 0.dp else 36.dp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Spotify Canvas with its control deck hidden: keep only a seek bar
                    // (elapsed, quality, remaining) under the title, so the song can be
                    // skipped forward or back without opening the deck again. Its slot
                    // grows as the deck leaves, so the two trade the same height.
                    if (spotifyCanvasPresentation && !spotifyCanvasControlsOpen && !lyricsOpen && !queueOpen) {
                        val miniTransitionWindow by PlayerSettings.smartTransitionWindow.collectAsStateWithLifecycle()
                        Box(
                            modifier = Modifier
                                .widthIn(max = PLAYER_MAX_WIDTH)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp)
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints)
                                    val slot = (placeable.height * (1f - playerDeckReveal.value)).toInt()
                                    layout(placeable.width, slot) {
                                        placeable.place(0, slot - placeable.height)
                                    }
                                }
                                .height(spotifyMiniHeight)
                                .padding(bottom = SPOTIFY_MINI_SCRUBBER_LIFT)
                                .graphicsLayer { alpha = (1f - playerDeckReveal.value) * deckDockFade() },
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Lirik tetap terlihat di bawah judul saat dek disembunyikan.
                                // Slotnya tetap setinggi SPOTIFY_MINI_LYRIC_HEIGHT, jadi
                                // pergantian baris tidak menggeser judul maupun bar progres.
                                if (lyricStripEnabled) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(SPOTIFY_MINI_LYRIC_HEIGHT),
                                        contentAlignment = Alignment.BottomCenter,
                                    ) {
                                        CurrentLyricStrip(
                                            lines = lyricsTranslation.displayedLyrics,
                                            trackKey = song.videoId,
                                            playhead = lyricsPlayhead,
                                            isPlaying = isPlaying && position.advancing,
                                            durationMs = durationMs,
                                            lyricsUnavailable = lyricsUnavailable,
                                            loadingText = lyricsLoadingText,
                                            // Tidak membuka panel lirik. Tap hanya memunculkan
                                            // kembali dek kontrol, seperti tap di Canvas.
                                            onClick = { spotifyCanvasControlsOpen = true },
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    PlayerScrubber(
                                        shown = shown,
                                        durationMs = durationMs,
                                        loading = versionSwitching,
                                        mixing = smartMixing && !scrub.scrubbing,
                                        transitionWindow = miniTransitionWindow
                                            ?.takeIf { !scrub.scrubbing && it.end > it.start }
                                            ?.let { it.start..it.end },
                                        onScrub = onScrub,
                                        onScrubFinished = onScrubFinished,
                                        live = liveStream,
                                    ) {
                                        PlaybackQualityLabel(
                                            song = song,
                                            isLoading = isLoading,
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .padding(horizontal = 8.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ---- Bottom: lyric strip, scrubber, transport, volume, toggles ----
                    // One block, measured at its natural height and pinned to the foot
                    // of the player. Whatever is left over above it is the artwork's,
                    // which is what keeps this row of controls in the same place on
                    // every screen instead of being shoved off the bottom of a tall one.
                    SlidingPlayerDeck(
                        // A pick owns the screen: the transport is hidden for as long
                        // as it is on, and a scroll that would reveal it is refused
                        // (see [LyricsPanel]'s bottom-half tap), so nothing brings the
                        // player back under somebody choosing lines.
                        visible = !lyricPicker.picking &&
                            (!lyricsOpen || lyricsControlsOpen) &&
                            (!queueOpen || queueControlsOpen) &&
                            (!spotifyCanvasPresentation || spotifyCanvasControlsOpen || transitionHold),
                        reveal = playerDeckReveal,
                        modifier = Modifier
                            .graphicsLayer { alpha = deckDockFade() }
                            .onGloballyPositioned { dockFrame.controls = it }
                            .drawWithContent {
                                if ((appleFlight || swiftMorph) && docking()) {
                                    controlsLayer.record { this@drawWithContent.drawContent() }
                                } else {
                                    drawContent()
                                }
                            },
                        // Back to the main player from lyrics or the queue with the
                        // deck stood down: the sleeve is about to come back out, so
                        // the deck has to hold its full height from the first frame.
                        // Asked when the deck is shown rather than read here — [p]
                        // read in this scope recomposes the whole player with it.
                        fadeIn = { !lyricsOpen && !queueOpen && p() > 0f },
                    ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.onSizeChanged { size ->
                            if (spotifyCanvasPresentation) {
                                val measuredHeight = with(density) { size.height.toDp() }
                                if (measuredHeight != spotifyCanvasDeckHeight) {
                                    spotifyCanvasDeckHeight = measuredHeight
                                }
                            }
                        },
                    ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = PLAYER_MAX_WIDTH)
                            .fillMaxWidth()
                            // Live canvas: popups blur off the haze, not a still,
                            // so the deck must be a source or it vanishes behind them.
                            .then(if (liveBackdropOn) Modifier.hazeSource(playerHaze) else Modifier),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                    // Current lyric, one line, directly above the scrubber. It stays in
                    // the layout — and stays fully visible — whether or not the queue
                    // is open: dropping it would shorten this block and the controls
                    // under it would jump the moment the queue started sliding in, and
                    // fading it away behind the queue left this the one place in the
                    // player where the current line simply vanished.
                    //
                    // Switched off in Settings it goes entirely, rather than sitting
                    // there saying no lyrics were found: none were looked for. It is
                    // accompanied by a dedicated lyrics button in the bottom row. Its
                    // one-line slot remains, invisibly, so opening lyrics cannot grow
                    // the half-player merely to make room for the source label.
                    if (!lyricsOpen && lyricStripEnabled) {
                        CurrentLyricStrip(
                            lines = lyricsTranslation.displayedLyrics,
                            trackKey = song.videoId,
                            playhead = lyricsPlayhead,
                            isPlaying = isPlaying && position.advancing,
                            durationMs = durationMs,
                            lyricsUnavailable = lyricsUnavailable,
                            loadingText = lyricsLoadingText,
                            // Still visible over the queue, so still a valid way in:
                            // opens the same full lyrics panel it always has, closing
                            // the queue behind it the same way the "Up next" glyph
                            // closes lyrics behind the queue.
                            onClick = openLyrics,
                        )
                    }
                    if (!lyricsOpen && !lyricStripEnabled) {
                        Text(
                            text = "\u00A0",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = 6.dp)
                                .padding(vertical = 4.dp),
                        )
                    }
                    if (lyricsOpen) {
                        // The provider credit moved to the foot of the lyrics. The
                        // slot stays, invisibly, so the controls keep their place.
                        Text(
                            text = "\u00A0",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = 6.dp)
                                .padding(vertical = 4.dp),
                        )
                    }
                    ControlGap(hideVolumeBar, lyricStripEnabled) { it.scrubTop }
                    val transitionWindow by PlayerSettings.smartTransitionWindow.collectAsStateWithLifecycle()
                    PlayerScrubber(
                        shown = shown,
                        durationMs = durationMs,
                        loading = versionSwitching,
                        mixing = smartMixing && !scrub.scrubbing,
                        // Hidden while scrubbing: the planner is still describing
                        // where the transition *would* be, and a marker sitting under
                        // a finger that is moving the playhead invites reading it as
                        // a drag target.
                        transitionWindow = transitionWindow
                            ?.takeIf { !scrub.scrubbing && it.end > it.start }
                            ?.let { it.start..it.end },
                        onScrub = onScrub,
                        onScrubFinished = onScrubFinished,
                        live = liveStream,
                    ) {
                        PlaybackQualityLabel(
                            song = song,
                            isLoading = isLoading,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 8.dp),
                        )
                    }

                    // The transport rides midway between the two blocks it separates:
                    // the scrubber above it, and the volume bar and toggle row below,
                    // which sit close enough together to read as one. Both of its own
                    // gaps take half the spread, so on a tall screen it holds the
                    // centre rather than drifting up under the seek bar.
                    ControlGap(
                        hideVolumeBar,
                        lyricStripEnabled,
                        extra = (if (heroMode) controlSpread else 0.dp) / 2 - artSqueeze * 0.4f,
                    ) { it.transportTop }

                    TransportRow(
                        isPlaying = isPlaying,
                        isLoading = (isLoading && !scrub.scrubbing && scrub.pendingSeek == null) ||
                            audioVersionSwitching,
                        previousEnabled = !controlsLocked &&
                            (hasPrevious || pastRestartPoint),
                        nextEnabled = !controlsLocked && hasNext,
                        onPrevious = skipPrevious,
                        onPlayPause = onPlayPause,
                        onNext = skipNext,
                        live = liveStream,
                        onSeekBy = seekBy,
                    )

                    // Keep the volume slot's full footprint when its contents are
                    // hidden. Removing the slot itself shortened the controls by 50dp
                    // and moved every control below it. A display preference should not
                    // change the half-player's geometry.
                    ControlGap(
                        hideVolumeBar,
                        lyricStripEnabled,
                        extra = (if (heroMode) controlSpread else 0.dp) / 2,
                    ) { it.transportBottom }

                    if (!hideVolumeBar) {
                        // Extra air only while the slider is shown, so it doesn't
                        // crowd the transport above or the icon row below. The
                        // hidden state keeps its old footprint. The deck is measured
                        // at natural height, so the lyric strip on or off changes
                        // nothing here: the artwork simply takes what is left.
                        ControlGap(hideVolumeBar, lyricStripEnabled) { it.volumeTop }
                        VolumeRow(
                            value = { volume.level.value },
                            onValueChange = onVolumeChange,
                            onValueChangeFinished = onVolumeChangeFinished,
                        )
                        ControlGap(hideVolumeBar, lyricStripEnabled, extra = -artSqueeze * 0.4f) { it.volumeBottom }
                    } else {
                        ControlGap(hideVolumeBar, lyricStripEnabled, extra = -artSqueeze * 0.4f) { it.volumeSlot }
                    }

                    // The volume slider already has 13dp below its drawn track.
                    // Balance that invisible inset with the caption gap below the icons.
                    ControlGap(hideVolumeBar, lyricStripEnabled) { it.actionsTop }

                    playerActions()
                    ControlGap(hideVolumeBar, lyricStripEnabled, extra = -artSqueeze * 0.2f) { it.bottomPad }
                    }
                    }
                    }
                    }
                }
                }
            }
        }
    }
}

/**
 * The upward half of the sleeve's vertical gesture: dragged up, the artwork
 * block pulls the queue in behind it, following the finger the whole way and
 * settling to whichever end it was nearer on release.
 *
 * Downward is deliberately not ours. The sheet the player sits in is what closes
 * when the sleeve is dragged that way, and it can only read a drag it was
 * allowed to see — so a downward crossing of the touch slop is left entirely
 * alone and this returns having consumed nothing at all.
 *
 * Which of the two it is can only be known at the crossing, which is why the
 * decision is made there rather than at the press. A pointer event reaches a
 * child before its parent, so consuming the very event that crossed the slop is
 * enough to keep the sheet out of an upward drag, and letting that one event
 * through is enough to hand it a downward one — the sheet's own slop detector
 * gives up the moment it sees a change already spoken for.
 *
 * @param travel how far the sleeve has to be dragged for the queue to arrive.
 * @param slide the 0..1 the player's whole layout reads off.
 * @param onHold true while the finger owns [slide] and false when it hands it
 *   back; the settling animation is parked in between so the two never write the
 *   same value on alternate frames.
 * @param onSettle the state the release decided on, which that animation then
 *   finishes reaching from wherever the finger left off.
 */
private suspend fun AwaitPointerEventScope.dragQueueIn(
    down: PointerInputChange,
    travel: Float,
    slide: MutableFloatState,
    onHold: (Boolean) -> Unit,
    onSettle: (Boolean) -> Unit,
    allowed: () -> Boolean = { true },
) {
    // A block with nowhere to travel — a player not yet measured — would divide
    // by nothing and snap the queue open on the first pixel of movement.
    if (travel < 1f) return

    var pulled = 0f
    val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
        if (overSlop < 0f && allowed()) {
            pulled = -overSlop
            change.consume()
        }
    }
    if (drag == null || pulled <= 0f) return

    onHold(true)
    val velocity = VelocityTracker()
    velocity.addPointerInputChange(drag)
    slide.floatValue = (pulled / travel).coerceIn(0f, 1f)
    // A cancelled gesture (the handler restarting mid-drag) must still hand the
    // value back, or the settle stays parked and the queue freezes half-way in.
    var completed = false
    try {
        verticalDrag(drag.id) { change ->
            velocity.addPointerInputChange(change)
            pulled -= change.positionChange().y
            slide.floatValue = (pulled / travel).coerceIn(0f, 1f)
            change.consume()
        }
        completed = true
    } finally {
        if (!completed) {
            onHold(false)
            onSettle(slide.floatValue >= QUEUE_CARRY_FRACTION)
        }
    }

    // A flick decides on its own — it says "open" without asking the finger to
    // travel at all. Anything slower goes to whichever end it got nearer to.
    val flick = -velocity.calculateVelocity().y
    val open = when {
        flick >= QUEUE_FLICK_VELOCITY -> true
        flick <= -QUEUE_FLICK_VELOCITY -> false
        else -> slide.floatValue >= QUEUE_CARRY_FRACTION
    }
    onHold(false)
    onSettle(open)
}
