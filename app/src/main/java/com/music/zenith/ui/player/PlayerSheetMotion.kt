package com.music.zenith.ui.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.WindowInfo
import com.music.zenith.ui.components.MiniPlayerPull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * The spring every open and close runs on: critically damped, so it never
 * bounces, with about 0.45s of response — the way Apple Music's player sheet
 * moves. Unlike a timed ease it has no fast end: it leaves briskly and then
 * spends most of its time settling, slower and slower, into place, which is
 * where the eye is following the artwork home.
 */
// Softer than before: 300 made the whole trip over in about a third of a
// second, too fast to follow the cover. Still critically damped (no bounce),
// just a longer, gentler settle.
private const val SLIDE_STIFFNESS = 150f

/** Close enough to stop, in pixels — rather than a spring's whole long tail. */
private const val SLIDE_SETTLED_PX = 0.5f

/** How long a sheet waits to be laid out before an open starts regardless. */
private const val LAYOUT_WAIT_MS = 300L

/**
 * Where the player sheet stands while the app moves it, rather than M3.
 *
 * M3's sheet can only be told to show or hide, on its own curve, and has no
 * way to be told where to stand. That covers neither the pull up from the
 * mini player, which has to follow the finger, nor an open and close slow
 * enough to watch the artwork travel. So for all three the sheet is left open
 * and [held] says where its content really is: how far below fully open, in
 * pixels. The [PlayerDock] reads [position], so the artwork flies the same way however
 * the player is being moved.
 *
 * Opened with [open] from a tap, pulled with [drag] / [release], closed with
 * [close] — which the sheet itself is routed through too, for a drag released
 * low, a back press or a tap on the scrim (see the sheet's `confirmValueChange`).
 */
@Stable
class PlayerSheetMotion(
    private val scope: CoroutineScope,
    private val dock: PlayerDock,
    private val shown: () -> Boolean,
    private val setShown: (Boolean) -> Unit,
) : MiniPlayerPull {
    /** NaN while the sheet stands where M3 put it. */
    var held by mutableFloatStateOf(Float.NaN)
        private set

    /** Whether the app, not the sheet, is placing the player. */
    val holding: Boolean get() = !held.isNaN()

    // When the current pull started and how far the finger has taken it — for
    // a flick whose own release speed came through as nothing: a short, fast
    // swipe can lift with no speed on its last event at all.
    private var pullStartNanos = 0L
    private var pullStartAt = 0f

    /** Set by the host once the sheet has been laid out at all. */
    var laidOut by mutableStateOf(false)

    /**
     * The window, for its height before the sheet has ever been measured.
     * Held rather than its height read off it: read in composition, that
     * height subscribed the app's whole root to window resizes.
     */
    var windowInfo: WindowInfo? = null

    /** How fast a release has to be, in pixels a second, to be a flick. */
    var flingVelocity = 0f

    private var settle: Job? = null

    /**
     * Whether the player is already on its way down. A second close — back
     * pressed twice, say — restarted the slide from a standstill where it
     * stood, a visible stall halfway home.
     */
    private var closing = false

    private fun travel(): Float =
        dock.travel().takeIf { it > 0f } ?: (windowInfo?.containerSize?.height ?: 0).toFloat()

    // No sheet of M3's any more: the player is a panel in the page's own
    // window, so while the app is not holding it, it is simply fully open.
    private fun sheetOffset(): Float = if (shown() && laidOut) 0f else Float.NaN

    /** How far below fully open the player is: what [PlayerDock] is told. */
    fun position(): Float = if (holding) held else sheetOffset()

    /** A tap on the mini player. */
    fun open() {
        if (shown()) {
            // Tapped while still on its way down: back up from where it is.
            if (closing && holding) {
                settle?.cancel()
                reopening()
                val from = held
                settle = scope.launch {
                    launch { animate(dock.slideShift, 0f) { value, _ -> dock.slideShift = value } }
                    slide(from = from, to = 0f)
                    held = Float.NaN
                }
            }
            return
        }
        settle?.cancel()
        closing = false
        val travel = travel()
        held = travel
        // Raised already open: [held] is what slides it up.
        setShown(true)
        settle = scope.launch {
            // The sheet's window takes a frame or two to exist. Started before
            // then, the first stretch of the slide would happen to nothing.
            withTimeoutOrNull(LAYOUT_WAIT_MS) { snapshotFlow { laidOut }.first { it } }
            slide(from = travel, to = 0f)
            held = Float.NaN
        }
    }

    /** A close caught before it finished: the player is staying up after all. */
    private fun reopening() {
        closing = false
    }

    /** From the sheet: whatever asked for it to hide, this is how it goes. */
    fun close() {
        if (!shown() || closing) return
        closing = true
        settle?.cancel()
        if (dock.slideShift > 0f) {
            collapseFromSlide()
            return
        }
        val from = position().takeUnless { it.isNaN() } ?: run {
            dismissQuietly()
            return
        }
        held = from
        settle = scope.launch {
            slide(from = from, to = travel())
            dismissQuietly()
        }
    }

    override fun drag(delta: Float) {
        if (!holding) {
            // Only upwards starts one, and only from a closed player: a
            // downward drag on the bar has nothing to pull.
            if (delta >= 0f || shown()) return
            settle?.cancel()
            closing = false
            dock.slideShift = 0f
            held = travel()
            pullStartAt = held
            pullStartNanos = System.nanoTime()
            setShown(true)
        }
        settle?.cancel()
        held = (held + delta).coerceIn(0f, travel())
    }

    override fun release(velocity: Float) {
        if (!holding) return
        val travel = travel()
        // The finger's speed as it lifted, or across the whole pull if that
        // was faster — see [pullStartNanos].
        val seconds = (System.nanoTime() - pullStartNanos) / 1e9f
        val average = if (seconds > 0f) (held - pullStartAt) / seconds else 0f
        val speed = if (abs(average) > abs(velocity)) average else velocity
        val flick = abs(speed) >= flingVelocity
        // A flick decides on its own, either way; otherwise it is where the
        // finger left it.
        // Tarikan turun dari player terbuka boleh punya ambang sendiri.
        val pulledDown = if (pullStartAt < travel / 2f) {
            dock.keepsOpenAfterPull(held, velocity, travel)
        } else {
            null
        }
        val open = pulledDown ?: if (flick) speed < 0f else held < travel / 2f
        if (!open) {
            closing = true
        } else if (closing) {
            // Caught by the mini player on its way down and pulled back up.
            reopening()
        }
        val from = held
        settle = scope.launch {
            // The finger's own speed goes into the spring, so the player
            // carries on as it was moving and then settles — a flick fast,
            // a slow pull gently.
            slide(from = from, to = if (open) 0f else travel, velocity = speed)
            if (open) held = Float.NaN else dismissQuietly()
        }
    }

    private var dismissPull = false

    /** Whether a finger is pulling the open player down. */
    val pulling: Boolean get() = dismissPull

    /**
     * A finger pulling the open player down by [delta] pixels (negative: back
     * up). Returns how much of it the player took, for a nested scroll that
     * has to hand the rest on. Only a downward pull starts one.
     */
    fun pullBy(delta: Float): Float {
        if (!shown() || closing) return 0f
        if (!dismissPull) {
            if (delta <= 0f) return 0f
            settle?.cancel()
            dismissPull = true
            if (!holding) held = 0f
            pullStartAt = held
            pullStartNanos = System.nanoTime()
        }
        if (dock.slidesWhilePulled && held <= 0f) {
            val shift = dock.slideShift
            dock.slideShift = (shift + delta).coerceIn(0f, travel())
            return dock.slideShift - shift
        }
        val before = held
        held = (held + delta).coerceIn(0f, travel())
        return held - before
    }

    /** The finger lifted off a pull down: it goes home or it goes, as any other pull does. */
    fun releasePull(velocity: Float) {
        if (!dismissPull) return
        dismissPull = false
        if (dock.slideShift > 0f) releaseSlide(velocity) else release(velocity)
    }

    /** Lepas dari geseran utuh: kembali ke atas, atau morph ke pill dari posisi sekarang. */
    private fun releaseSlide(velocity: Float) {
        val pulled = dock.slideShift
        val travel = travel()
        val open = dock.keepsOpenAfterPull(pulled, velocity, travel) ?: (pulled < travel / 2f)
        if (open) {
            settle = scope.launch {
                animate(
                    initialValue = pulled,
                    targetValue = 0f,
                    animationSpec = slideSpring(SLIDE_SETTLED_PX),
                ) { value, _ -> dock.slideShift = value }
                held = Float.NaN
            }
        } else {
            closing = true
            collapseFromSlide()
        }
    }

    /** Morph ke pill dan geserannya habis bersamaan, dalam satu progres. */
    private fun collapseFromSlide() {
        val shift = dock.slideShift
        val travel = travel()
        held = 0f
        settle = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = slideSpring(SLIDE_SETTLED_PX / travel.coerceAtLeast(1f)),
            ) { value, _ ->
                val s = value.coerceIn(0f, 1f)
                held = travel * s
                dock.slideShift = shift * (1f - s)
            }
            dismissQuietly()
        }
    }

    private fun slideSpring(threshold: Float) = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = dock.slideStiffness() ?: SLIDE_STIFFNESS,
        visibilityThreshold = threshold,
    )

    /** From the host, once the sheet has left composition. */
    fun onSheetGone() {
        closing = false
        settle?.cancel()
        held = Float.NaN
        laidOut = false
        dismissPull = false
        dock.slideShift = 0f
    }

    private suspend fun slide(from: Float, to: Float, velocity: Float = 0f) {
        val travel = travel()
        animate(
            initialValue = from,
            targetValue = to,
            initialVelocity = velocity,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = dock.slideStiffness() ?: SLIDE_STIFFNESS,
                visibilityThreshold = SLIDE_SETTLED_PX,
            ),
        ) { value, _ ->
            // Critically damped never bounces from rest, but thrown hard
            // enough at its target it can pass it once: never past open or
            // past the bar.
            held = value.coerceIn(0f, travel)
        }
    }

    /** Gone. */
    private fun dismissQuietly() {
        // The pill comes back while the panel is still there to cover for it.
        dock.releasePanel()
        setShown(false)
    }
}
