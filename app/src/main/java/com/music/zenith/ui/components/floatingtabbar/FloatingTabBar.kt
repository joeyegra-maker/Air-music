@file:OptIn(ExperimentalSharedTransitionApi::class)

/*
 * FloatingTabBar v1.0.1 by Elyes Mansour
 * https://github.com/elyesmansour/compose-floating-tab-bar
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Vendored from the v1.0.1 tag: the published AAR is compiled against
 * Compose 1.8 and crashes with NoSuchMethodError on
 * SharedTransitionScope.sharedElement under the Compose version this app uses.
 * Compiling the source here keeps it binary-compatible.
 *
 * Local modifications on top of v1.0.1:
 * - Package renamed.
 * - InlineBar/ExpandedBar use Row/Column instead of ConstraintLayout, and the
 *   tab pill + standalone tab cluster is centered (iOS 26 style) instead of
 *   being pinned to opposite screen edges.
 * - The inline/expanded AnimatedContent is center-aligned so the collapse
 *   animation morphs around the center instead of the start edge.
 *
 * Taken from EchoMusicApp/Echo-Music, which carries the three modifications
 * listed above; Zenith's own use of it is in
 * [com.music.zenith.ui.components.GlassNavBar]. One further change here:
 *
 * - `tabBarContentModifier` is a `@Composable () -> Modifier` factory rather
 *   than a single Modifier value. It is applied to three surfaces of three
 *   different sizes (the tab pill, the circular standalone tab, the accessory),
 *   and a liquid glass Modifier carries a shape-outline cache keyed on the size
 *   it last saw — so one shared instance is invalidated by whichever surface
 *   drew last and re-creates all three outlines every frame. A factory gives
 *   each surface its own.
 * - The expanded tab group's selection pill is a lifted glass lens in motion
 *   (see [GlassSelectionPill]): a tap inflates it past the bar, carries it to
 *   the tab on a spring, squashes it with its acceleration, and sheds the glass
 *   back into a flat fill on landing. Horizontal drags pick it up the same way,
 *   resist at the ends, tick across tab boundaries, and settle on release.
 */

package com.music.zenith.ui.components.floatingtabbar

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.ui.components.GlassSpring
import com.music.zenith.ui.components.JellyPush
import com.music.zenith.ui.components.LocalGlassExport
import com.music.zenith.ui.components.backdrop.backdrops.layerBackdrop
import com.music.zenith.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.zenith.ui.components.isGlassSupported
import com.music.zenith.ui.haptics.Haptic
import com.music.zenith.ui.haptics.rememberHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Hoisted so the default is one stable lambda rather than a new one per call. */
/**
 * How much the glass pill covers the tab being drawn right now: `1` with the pill
 * centred on it, `0` once it is a full step away. Read inside a tab's icon/title
 * content to colour it by where the pill is, not by which tab is selected.
 * `NaN` where no pill is involved (the inline bar), so callers fall back to the
 * selected/unselected colour.
 */
val LocalTabPillCoverage = compositionLocalOf<() -> Float> { { Float.NaN } }

/**
 * Where the glass pill is relative to the tab being drawn, in pixels: `x` is the
 * pill centre's signed distance from the tab's centre (already flipped for RTL),
 * `y` is the pill's width. Lets a tab's icon/title be masked by the pill's real
 * horizontal extent, so the part under the pill changes colour at once.
 * [Offset.Unspecified] where no pill is involved (the inline bar).
 */
val LocalTabPillGeometry = compositionLocalOf<() -> Offset> { { Offset.Unspecified } }

/**
 * Bentuk pil indikator yang sebenarnya, dalam koordinat Row tab: pusat, lebar dan
 * tinggi hidup (termasuk stretch/squash dan lift). Dipakai ikon/label tab untuk
 * men-mask warna aktif persis mengikuti pil, bukan potongan persegi vertikal.
 * [rowCoordinates] adalah koordinat Row itu, untuk konversi ke koordinat pemakai.
 */
class TabPillMask {
    var rowCoordinates: androidx.compose.ui.layout.LayoutCoordinates? by mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null)
    var rect: () -> androidx.compose.ui.geometry.Rect by mutableStateOf<() -> androidx.compose.ui.geometry.Rect>({ androidx.compose.ui.geometry.Rect.Zero })
}

val LocalTabPillMask = compositionLocalOf<TabPillMask?> { null }

private val DefaultTabBarContentModifier: @Composable () -> Modifier = { Modifier }

private val ZeroChromeProgress: () -> Float = { 0f }

/** Bukaan player (0..1) saat bar sudah selesai menyingkir. Sisanya bar sudah di luar layar. */
private const val CHROME_PUSH_DONE_AT = 0.7f

/** Jarak ekstra supaya bar benar-benar lepas dari layar, bukan berhenti di tepinya. */
private val CHROME_PUSH_MARGIN = 64.dp

private fun chromePushEase(progress: Float): Float {
    val t = (progress / CHROME_PUSH_DONE_AT).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Mode expanded: baris tab turun tepat di bawah tepi bawah panel, menjaga
 * jarak yang sama seperti saat diam. [panelDrop] (px) dari PlayerDock; kalau
 * belum bisa dihitung (NaN) dipakai kurva lama berdasarkan [progress].
 */
private fun Modifier.chromePushDown(progress: () -> Float, panelDrop: (() -> Float)?): Modifier = graphicsLayer {
    val drop = panelDrop?.invoke() ?: Float.NaN
    translationY = if (!drop.isNaN()) {
        drop
    } else {
        val e = chromePushEase(progress())
        (size.height + CHROME_PUSH_MARGIN.toPx()) * e
    }
}

/** Mode inline: tab terdorong ke kiri dan Search ke kanan mengikuti bukaan player. */
private fun Modifier.chromePushSide(
    progress: () -> Float,
    direction: Float,
    edgeTravel: ((Boolean) -> Float)?,
): Modifier = graphicsLayer {
    // Mengikuti tepi panel yang melebar (kiri atau kanan, fisik), jadi tab dan
    // Search tidak pernah menyentuh panel; jarak diamnya tetap terjaga.
    val travel = edgeTravel?.invoke(direction > 0f) ?: Float.NaN
    translationX = if (!travel.isNaN()) {
        direction * travel
    } else {
        val e = chromePushEase(progress())
        direction * (size.width + CHROME_PUSH_MARGIN.toPx()) * e
    }
}

/** Celah yang tetap dijaga antara pill mini player yang bergoyang dan tombol yang didorongnya. */
private val JELLY_PUSH_MARGIN = 10.dp

/**
 * Mode inline: tombol di sisi [direction] (-1 kiri, 1 kanan, sudah dibalik untuk RTL)
 * terdorong menjauh begitu tepi pill mini player, yang bergoyang karena jelly,
 * melewati celah [gap] di antara mereka. Dibaca saat draw saja.
 */
private fun Modifier.jellyPushSide(push: JellyPush?, direction: Float, gap: Dp): Modifier {
    if (push == null) return this
    return graphicsLayer {
        val room = (gap - JELLY_PUSH_MARGIN).toPx().coerceAtLeast(0f)
        val over = (push.advance(towardLeft = direction < 0f) - room).coerceAtLeast(0f)
        translationX = direction * over
    }
}

/**
 * A floating tab bar that can transition between inline and expanded states.
 *
 * @param isInline controls the FloatingTabBar's inline state
 * @param selectedTabKey the key of the currently selected tab
 * @param modifier the modifier to be applied to the tab bar
 * @param colors the colors used by the tab bar components
 * @param shapes the shapes used by the tab bar components
 * @param sizes the sizes and spacing used by the tab bar components
 * @param elevations the elevation values used by the tab bar components
 * @param tabBarContentModifier modifier applied to the tab bar sections containing the grouped tabs and standalone tab.
 * It is applied after the default styling (background, shadow, clip) but before any content padding.
 * @param inlineAccessory the accessory composable that appears in inline state (e.g., compact media player)
 * @param expandedAccessory the accessory composable that appears in expanded state (e.g., full media player)
 * @param contentKey optional key that when changed retriggers the content lambda
 * @param content the content defining the tabs
 */
@Composable
fun FloatingTabBar(
    isInline: Boolean,
    selectedTabKey: Any?,
    modifier: Modifier = Modifier,
    tabBarContentModifier: @Composable () -> Modifier = DefaultTabBarContentModifier,
    inlineAccessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? = null,
    expandedAccessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? = null,
    colors: FloatingTabBarColors = FloatingTabBarDefaults.colors(),
    shapes: FloatingTabBarShapes = FloatingTabBarDefaults.shapes(),
    sizes: FloatingTabBarSizes = FloatingTabBarDefaults.sizes(),
    elevations: FloatingTabBarElevations = FloatingTabBarDefaults.elevations(),
    contentKey: Any? = null,
    content: FloatingTabBarScope.() -> Unit
) {
    val scrollConnection = rememberFloatingTabBarScrollConnection(
        initialIsInline = isInline,
        inlineBehavior = FloatingTabBarInlineBehavior.Never
    )

    LaunchedEffect(isInline) {
        if (isInline) scrollConnection.inline() else scrollConnection.expand()
    }

    FloatingTabBar(
        selectedTabKey = selectedTabKey,
        scrollConnection = scrollConnection,
        modifier = modifier,
        tabBarContentModifier = tabBarContentModifier,
        inlineAccessory = inlineAccessory,
        expandedAccessory = expandedAccessory,
        colors = colors,
        shapes = shapes,
        sizes = sizes,
        elevations = elevations,
        contentKey = contentKey,
        content = content
    )
}

/**
 * A floating tab bar that transitions between inline and expanded states based on scroll behavior.
 *
 * @param selectedTabKey the key of the currently selected tab
 * @param scrollConnection the scroll connection that handles state transitions
 * @param modifier the modifier to be applied to the tab bar
 * @param colors the colors used by the tab bar components
 * @param shapes the shapes used by the tab bar components
 * @param sizes the sizes and spacing used by the tab bar components
 * @param elevations the elevation values used by the tab bar components
 * @param tabBarContentModifier modifier applied to the tab bar sections containing the grouped tabs and standalone tab.
 * It is applied after the default styling (background, shadow, clip) but before any content padding.
 * @param inlineAccessory the accessory composable that appears in inline state (e.g., compact media player)
 * @param expandedAccessory the accessory composable that appears in expanded state (e.g., full media player)
 * @param contentKey optional key that when changed retriggers the content lambda
 * @param content the content defining the tabs
 */
@Composable
fun FloatingTabBar(
    selectedTabKey: Any?,
    scrollConnection: FloatingTabBarScrollConnection,
    modifier: Modifier = Modifier,
    /** 0 = bar diam, 1 = player terbuka penuh. Dibaca saat draw saja. */
    chromeProgress: () -> Float = ZeroChromeProgress,
    /** Jarak (px) tepi kiri/kanan panel menjauh dari pill; NaN = belum diketahui. */
    chromeSidePush: ((Boolean) -> Float)? = null,
    /** Jarak (px) tepi bawah panel turun dari pill; NaN = belum diketahui. */
    chromeDownPush: (() -> Float)? = null,
    /** Goyangan jelly pill accessory inline; tab dan Search terdorong olehnya. */
    jellyPush: JellyPush? = null,
    /** true = tab terakhir (Search) dipisah jadi lingkaran sendiri hanya saat bar inline. */
    inlineSplitLast: Boolean = false,
    tabBarContentModifier: @Composable () -> Modifier = DefaultTabBarContentModifier,
    inlineAccessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? = null,
    expandedAccessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? = null,
    colors: FloatingTabBarColors = FloatingTabBarDefaults.colors(),
    shapes: FloatingTabBarShapes = FloatingTabBarDefaults.shapes(),
    sizes: FloatingTabBarSizes = FloatingTabBarDefaults.sizes(),
    elevations: FloatingTabBarElevations = FloatingTabBarDefaults.elevations(),
    contentKey: Any? = null,
    content: FloatingTabBarScope.() -> Unit
) {
    val scope = remember(contentKey, inlineSplitLast) {
        FloatingTabBarScopeImpl(inlineSplitLast).apply { content() }
    }

    val isAccessoryShared = inlineAccessory != null && expandedAccessory != null

    // Saat mengecil, bar ditarik sedikit ke atas seolah terseret halaman, lalu
    // mengendap ke bentuk inline dengan pegas. Dibaca di graphicsLayer saja.
    val pull = remember { androidx.compose.animation.core.Animatable(0f) }
    // Swift animation: seluruh bar mengecil sebentar, tanpa tarikan karet.
    val squeeze = remember { androidx.compose.animation.core.Animatable(1f) }
    // Swift animation: mengecilnya mengikuti KECEPATAN scroll ke bawah (0..1), dihaluskan dengan
    // pegas supaya berbalik arah tidak melompat. Pelan = hampir tidak mengecil, cepat = mengecil
    // penuh; berhenti scroll = kembali ke ukuran normal.
    val pullAnim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(scrollConnection) {
        androidx.compose.runtime.snapshotFlow { scrollConnection.collapseProgress }.collectLatest { target ->
            pullAnim.animateTo(
                target,
                androidx.compose.animation.core.spring(
                    dampingRatio = 1f,
                    stiffness = if (target > 0f) 900f else 380f,
                ),
            )
            // Tidak ada event scroll baru: kecepatan dianggap nol, bar kembali ke ukuran normal.
            if (target > 0f && !scrollConnection.isInline) {
                delay(90L)
                scrollConnection.consumeCollapse()
            }
        }
    }
    val pullPx = with(LocalDensity.current) { 28.dp.toPx() }
    // Bentuk yang ditampilkan menyusul scrollConnection: mini player ditarik dulu,
    // baru saat dilepas bentuknya berganti dan memantul masuk ke pil tengah.
    var shownInline by remember { mutableStateOf(scrollConnection.isInline) }
    // Satu perubahan bentuk diselesaikan penuh sebelum yang berikutnya diproses.
    // Dulu efek ini di-key ke isInline, jadi scroll bolak-balik membatalkannya di
    // tengah transisi shared element dan mini player tertinggal di ukuran/posisi
    // expanded. snapshotFlow menggabungkan perubahan di tengah jalan jadi nilai terakhir.
    LaunchedEffect(scrollConnection) {
        val loopScope = this
        androidx.compose.runtime.snapshotFlow { scrollConnection.isInline }.collect { target ->
            if (target == shownInline) {
                // Berbalik sebelum sempat dilepas: karet kembali diam, tidak tertahan tegang.
                pull.animateTo(
                    0f,
                    androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 300f),
                )
                return@collect
            }
            val swift = com.music.zenith.ui.player.SwiftAnimationState.barMotion
            if (swift != null) {
                pull.snapTo(0f)
                // Sudah mengecil mengikuti scroll: lepas dari ukuran itu (tanpa menyusut dua kali),
                // lalu bentuk berganti dan memantul kembali.
                val pulled = pullAnim.value
                if (pulled > 0.05f) {
                    squeeze.snapTo(1f - (1f - swift.speedShrinkScale) * pulled)
                    pullAnim.snapTo(0f)
                }
                shownInline = target
                scrollConnection.consumeCollapse()
                loopScope.launch {
                    // Sudah mengecil karena kecepatan scroll: lanjut dari ukuran itu, tanpa lompat.
                    squeeze.animateTo(
                        if (pulled > 0.05f) squeeze.value else swift.squeezeScale,
                        androidx.compose.animation.core.tween(if (pulled > 0.05f) 0 else swift.squeezeMillis),
                    )
                    squeeze.animateTo(
                        1f,
                        androidx.compose.animation.core.spring(
                            dampingRatio = swift.dampingRatio,
                            stiffness = swift.stiffness,
                            visibilityThreshold = 0.001f,
                        ),
                    )
                }
                delay(swift.settleMillis)
                return@collect
            }
            scrollConnection.consumeCollapse()
            // Mengecil: player penuh ditarik ke atas. Membesar: pil ditarik ke bawah.
            val amplitude = if (target) 1f else -0.7f
            pull.animateTo(
                amplitude,
                androidx.compose.animation.core.tween(190, easing = FastOutSlowInEasing),
            )
            // Dilepas: berganti bentuk, lalu memantul lewat titik awal dan mengendap.
            shownInline = target
            // Pegas balik jalan sendiri; perubahan berikutnya boleh menimpanya.
            loopScope.launch {
                pull.animateTo(
                    0f,
                    androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = 210f),
                )
            }
            // Beri waktu transisi shared element (pegas LiquidBounds + SizeTransform,
            // sekitar 0,6-0,7 detik sampai selisih < 1px) mengendap sebelum bentuk
            // berikutnya boleh berganti, supaya tidak terpotong di tengah jalan.
            delay(900L)
        }
    }

    // Hanya accessory (mini player) yang tertarik; tab dan Search tetap diam.
    val inlineWithPull: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? =
        remember(inlineAccessory, pullPx) {
            inlineAccessory?.let { acc ->
                val wrapped: @Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit =
                    { m, s -> acc(Modifier.rubberStretch(pullPx) { pull.value }.then(m), s) }
                wrapped
            }
        }
    val expandedWithPull: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? =
        remember(expandedAccessory, pullPx) {
            expandedAccessory?.let { acc ->
                val wrapped: @Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit =
                    { m, s -> acc(Modifier.rubberStretch(pullPx) { pull.value }.then(m), s) }
                wrapped
            }
        }

    SharedTransitionLayout(
        modifier = modifier.graphicsLayer {
            val pullScale = com.music.zenith.ui.player.SwiftAnimationState.barMotion
                ?.let { 1f - (1f - it.speedShrinkScale) * pullAnim.value } ?: 1f
            val barScale = squeeze.value * pullScale
            scaleX = barScale
            scaleY = barScale
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
        },
    ) {
        AnimatedContent(
            targetState = shownInline,
            transitionSpec = {
                // The container's own size follows the same spring, so the bar
                // grows and shrinks with the pieces inside it.
                (fadeIn() togetherWith fadeOut()).using(
                    androidx.compose.animation.SizeTransform(clip = false) { _, _ ->
                        val swift = com.music.zenith.ui.player.SwiftAnimationState.barMotion
                        androidx.compose.animation.core.spring(
                            dampingRatio = swift?.dampingRatio ?: 0.62f,
                            stiffness = swift?.stiffness ?: 320f,
                            visibilityThreshold = IntSize(1, 1),
                        )
                    },
                )
            },
            contentAlignment = Alignment.BottomCenter
        ) { isInline ->
            if (isInline) {
                InlineBar(
                    scope = scope,
                    chromeProgress = chromeProgress,
                    chromeSidePush = chromeSidePush,
                    jellyPush = jellyPush,
                    selectedTabKey = selectedTabKey,
                    accessory = inlineWithPull,
                    isAccessoryShared = isAccessoryShared,
                    onInlineTabClick = { scrollConnection.expand() },
                    neighbourPull = { pull.value },
                    colors = colors,
                    shapes = shapes,
                    sizes = sizes,
                    elevations = elevations,
                    tabBarContentModifier = tabBarContentModifier,
                    animatedVisibilityScope = this@AnimatedContent
                )
            } else {
                ExpandedBar(
                    scope = scope,
                    chromeProgress = chromeProgress,
                    chromeDownPush = chromeDownPush,
                    selectedTabKey = selectedTabKey,
                    accessory = expandedWithPull,
                    isAccessoryShared = isAccessoryShared,
                    colors = colors,
                    shapes = shapes,
                    sizes = sizes,
                    elevations = elevations,
                    tabBarContentModifier = tabBarContentModifier,
                    animatedVisibilityScope = this@AnimatedContent
                )
            }
        }
    }
}

/**
 * The move every piece of the bar (tab pill, tab icon, standalone tab, mini
 * player) makes when it flips between inline and expanded: a soft spring that
 * overshoots a little and settles, so the glass reads as liquid.
 */
private val LiquidBounds = androidx.compose.animation.BoundsTransform { _, _ ->
    val swift = com.music.zenith.ui.player.SwiftAnimationState.barMotion
    androidx.compose.animation.core.spring(
        dampingRatio = swift?.dampingRatio ?: 0.62f,
        stiffness = swift?.stiffness ?: 320f,
        visibilityThreshold = androidx.compose.ui.geometry.Rect(0.5f, 0.5f, 0.5f, 0.5f),
    )
}

/**
 * A [NestedScrollConnection] that handles scroll events to transition between inline and expanded states.
 *
 * @param initialIsInline Initial state of the tab bar (inline or expanded).
 * @param scrollThresholdPx The minimum scroll distance in pixels required to trigger a state change.
 * @param inlineBehavior Defines when the tab bar should transition to inline state.
 */
class FloatingTabBarScrollConnection(
    initialIsInline: Boolean = false,
    private val scrollThresholdPx: Float,
    private val inlineBehavior: FloatingTabBarInlineBehavior = FloatingTabBarInlineBehavior.OnScrollDown,
    private val expandOnlyAtTop: Boolean = false,
    private val expandThresholdPx: Float = scrollThresholdPx,
    /** Kecepatan scroll (px per ms) yang dihitung sebagai kecepatan penuh untuk mengecilkan bar. */
    private val fullSpeedPxPerMs: Float = 3f
) : NestedScrollConnection {
    var isInline by mutableStateOf(initialIsInline)
        private set

    /** Naik setiap kali halaman menyentuh batas atas saat bar masih inline; dibaca untuk menunda expand. */
    var topSignal by mutableIntStateOf(0)
        private set

    private var accumulatedScroll = 0f

    /** Dibekukan sementara: scroll dari popup/dropdown di atas halaman tidak boleh melipat bar. */
    var frozen = false

    /** 0..1: kecepatan scroll ke bawah yang sudah dihaluskan; menentukan seberapa kecil bar. Dibaca saat draw. */
    var collapseProgress by androidx.compose.runtime.mutableFloatStateOf(0f)
        private set

    private var speedShrink = 0f
    private var lastScrollMs = 0L

    /** Dipanggil bar setelah perubahan bentuk ditangani, supaya progres mulai dari nol lagi. */
    fun consumeCollapse() {
        collapseProgress = 0f
        speedShrink = 0f
    }

    fun expand() {
        isInline = false
        accumulatedScroll = 0f
        collapseProgress = 0f
        speedShrink = 0f
    }

    fun inline() {
        isInline = true
        accumulatedScroll = 0f
        collapseProgress = 0f
        speedShrink = 0f
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (frozen) return Offset.Zero
        // If behavior is Never, don't change state
        if (inlineBehavior == FloatingTabBarInlineBehavior.Never) {
            return Offset.Zero
        }

        val scrollDelta = available.y

        // Reset accumulated scroll if changing direction
        if ((accumulatedScroll > 0 && scrollDelta < 0) || (accumulatedScroll < 0 && scrollDelta > 0)) {
            accumulatedScroll = 0f
        }

        // Accumulate scroll
        accumulatedScroll += scrollDelta

        // Kecepatan scroll (px/ms) dihaluskan; hanya geseran ke bawah yang mengecilkan bar.
        val now = SystemClock.uptimeMillis()
        val dt = (now - lastScrollMs).coerceIn(4L, 64L)
        lastScrollMs = now
        if (scrollDelta < 0f) {
            val speed = ((-scrollDelta / dt) / fullSpeedPxPerMs).coerceIn(0f, 1f)
            speedShrink += (speed - speedShrink) * 0.35f
        } else {
            speedShrink = 0f
        }

        when (inlineBehavior) {
            FloatingTabBarInlineBehavior.OnScrollDown -> {
                // Check if we've scrolled enough to trigger state change
                if (accumulatedScroll <= -scrollThresholdPx && !isInline) {
                    // Scrolling down enough - transition to inline mode
                    isInline = true
                    collapseProgress = speedShrink
                    accumulatedScroll = 0f // Reset after state change
                } else if (accumulatedScroll >= expandThresholdPx && isInline && !expandOnlyAtTop) {
                    // Scrolling up enough - transition to expanded mode
                    isInline = false
                    accumulatedScroll = 0f // Reset after state change
                }
            }

            FloatingTabBarInlineBehavior.OnScrollUp -> {
                // Check if we've scrolled enough to trigger state change
                if (accumulatedScroll >= scrollThresholdPx && !isInline) {
                    // Scrolling up enough - transition to inline mode
                    isInline = true
                    accumulatedScroll = 0f // Reset after state change
                } else if (accumulatedScroll <= -scrollThresholdPx && isInline) {
                    // Scrolling down enough - transition to expanded mode
                    isInline = false
                    accumulatedScroll = 0f // Reset after state change
                }
            }

            FloatingTabBarInlineBehavior.Never -> {
                // Already handled above, but included for completeness
            }
        }

        if (inlineBehavior == FloatingTabBarInlineBehavior.OnScrollDown && !isInline) {
            collapseProgress = if (accumulatedScroll < 0f) speedShrink else 0f
        }

        return Offset.Zero // Don't consume the scroll, let it pass through
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (frozen) return Offset.Zero
        // Scrolling up with nothing left to scroll: the page has reached its top.
        if (expandOnlyAtTop &&
            inlineBehavior == FloatingTabBarInlineBehavior.OnScrollDown &&
            isInline &&
            available.y > 0f
        ) {
            topSignal++
        }
        return Offset.Zero
    }
}

/**
 * Creates and remembers a [FloatingTabBarScrollConnection] instance.
 *
 * @param initialIsInline Initial state of the tab bar (inline or expanded). Default is false.
 * @param scrollThreshold The minimum scroll distance required to trigger a state change. Default is 50.dp.
 * @param inlineBehavior Defines when the tab bar should transition to inline state. Default is [FloatingTabBarInlineBehavior.OnScrollDown].
 * @return A remembered [FloatingTabBarScrollConnection] instance.
 */
@Composable
fun rememberFloatingTabBarScrollConnection(
    initialIsInline: Boolean = false,
    scrollThreshold: Dp = 50.dp,
    inlineBehavior: FloatingTabBarInlineBehavior = FloatingTabBarInlineBehavior.OnScrollDown,
    expandOnlyAtTop: Boolean = false,
    expandThreshold: Dp = scrollThreshold
): FloatingTabBarScrollConnection = with(LocalDensity.current) {
    val scrollThresholdPx = scrollThreshold.toPx()
    val expandThresholdPx = expandThreshold.toPx()
    // 1,2 dp/ms (~1200 dp/detik) = flick cepat; di atas itu bar sudah mengecil penuh.
    val fullSpeedPxPerMs = 1.2.dp.toPx()
    remember(scrollThresholdPx, expandThresholdPx, inlineBehavior, initialIsInline, expandOnlyAtTop, fullSpeedPxPerMs) {
        FloatingTabBarScrollConnection(
            initialIsInline,
            scrollThresholdPx,
            inlineBehavior,
            expandOnlyAtTop,
            expandThresholdPx,
            fullSpeedPxPerMs,
        )
    }
}

/**
 * Defines when the floating tab bar should transition to inline state.
 */
enum class FloatingTabBarInlineBehavior {
    /** Never transition to inline - it stays in expanded state */
    Never,

    /** Transition to inline when scrolling down */
    OnScrollDown,

    /** Transition to inline when scrolling up */
    OnScrollUp
}

interface FloatingTabBarScope {
    /**
     * Adds a regular tab to the floating tab bar.
     *
     * @param key Unique identifier for the tab
     * @param title Composable content for the tab title
     * @param icon Composable content for the tab icon
     * @param onClick Callback invoked when the tab is clicked
     * @param indication Optional indication provider for touch feedback, defaults to LocalIndication.current
     */
    fun tab(
        key: Any,
        title: @Composable () -> Unit,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)? = { LocalIndication.current }
    )

    /**
     * Adds a standalone tab to the floating tab bar.
     *
     * Note: Calling this method more than once will override the previous standalone tab value.
     *
     * @param key Unique identifier for the standalone tab
     * @param icon Composable content for the tab icon
     * @param onClick Callback invoked when the tab is clicked
     * @param indication Optional indication provider for touch feedback, defaults to LocalIndication.current
     */
    fun standaloneTab(
        key: Any,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)? = { LocalIndication.current }
    )
}

@Composable
private fun SharedTransitionScope.InlineBar(
    scope: FloatingTabBarScopeImpl,
    chromeProgress: () -> Float,
    chromeSidePush: ((Boolean) -> Float)?,
    jellyPush: JellyPush?,
    selectedTabKey: Any?,
    accessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)?,
    isAccessoryShared: Boolean,
    onInlineTabClick: () -> Unit,
    colors: FloatingTabBarColors,
    shapes: FloatingTabBarShapes,
    sizes: FloatingTabBarSizes,
    elevations: FloatingTabBarElevations,
    tabBarContentModifier: @Composable () -> Modifier,
    animatedVisibilityScope: AnimatedVisibilityScope,
    neighbourPull: () -> Float = { 0f }
) {
    val inlineTab = scope.getInlineTab(selectedTabKey)
    val standaloneTab = scope.inlineStandaloneTab
    val hasInlineTab = inlineTab != null
    // Tab menyingkir ke sisi awalnya, Search ke sisi akhirnya.
    val startSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f

    // Lingkaran Search hasil pecahan (mode Search tidak terpisah) muncul menyusul:
    // pil tab masih lebar di awal transisi, jadi lingkaran yang langsung penuh
    // menimpa ujung pil dan terlihat menyembul keluar. Ia dimunculkan setelah pil
    // mengecil, tumbuh dari tengah. Hanya berlaku saat masuk ke bentuk inline.
    val splitReveal by animatedVisibilityScope.transition.animateFloat(
        transitionSpec = {
            androidx.compose.animation.core.tween(
                durationMillis = 300,
                delayMillis = 150,
                easing = FastOutSlowInEasing,
            )
        },
        label = "splitSearchReveal",
    ) { state -> if (state == EnterExitState.Visible) 1f else 0f }

    // With an accessory the row spans the full width ([tab][accessory][standalone],
    // iOS 26 Apple Music style); without one, the cluster is packed and centered.
    Row(
        horizontalArrangement = Arrangement.spacedBy(sizes.inlineComponentSpacing),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(sizes.inlineBarPadding)
            .then(if (accessory == null) Modifier.wrapContentWidth() else Modifier)
            .height(IntrinsicSize.Max)
    ) {
        if (hasInlineTab) {
            InlineTab(
                inlineTab = inlineTab,
                onInlineTabClick = onInlineTabClick,
                shapes = shapes,
                sizes = sizes,
                colors = colors,
                elevations = elevations,
                animatedVisibilityScope = animatedVisibilityScope,
                tabBarContentModifier = tabBarContentModifier,
                modifier = Modifier
                    .chromePushSide(chromeProgress, startSign, chromeSidePush)
                    .jellyPushSide(jellyPush, startSign, sizes.inlineComponentSpacing)
                    .neighbourPull(neighbourPull, startSign)
            )
        }

        if (accessory != null) {
            InlineAccessory(
                accessory = accessory,
                isAccessoryShared = isAccessoryShared,
                shapes = shapes,
                colors = colors,
                elevations = elevations,
                animatedVisibilityScope = animatedVisibilityScope,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }

        if (standaloneTab != null) {
            InlineStandaloneTab(
                standaloneTab = standaloneTab,
                shapes = shapes,
                colors = colors,
                elevations = elevations,
                animatedVisibilityScope = animatedVisibilityScope,
                tabBarContentModifier = tabBarContentModifier,
                sharedIconKey = if (scope.standaloneTab == null) SPLIT_SEARCH_ICON_KEY else null,
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .chromePushSide(chromeProgress, -startSign, chromeSidePush)
                    .jellyPushSide(jellyPush, -startSign, sizes.inlineComponentSpacing)
                    .neighbourPull(neighbourPull, -startSign)
                    // A circle split off the last tab has no twin in the expanded bar,
                    // so it is not a shared element and would stay under the mini
                    // player, which is lifted into the overlay. Lift it there too,
                    // above the accessory, as the matched Search circle is.
                    .then(
                        if (scope.standaloneTab == null) {
                            Modifier.renderInSharedTransitionScopeOverlay(
                                zIndexInOverlay = 1f,
                                // Saat bar ini keluar (menuju expanded) lingkaran ini tidak punya
                                // kembaran, jadi di overlay ia tidak ikut memudar dan menggantung
                                // sampai transisi selesai. Digambar di tempat agar fadeOut berlaku.
                                renderInOverlay = {
                                    isTransitionActive &&
                                        animatedVisibilityScope.transition.targetState ==
                                        androidx.compose.animation.EnterExitState.Visible
                                },
                            )
                        } else {
                            Modifier
                        },
                    )
                    .then(
                        if (scope.standaloneTab == null) {
                            Modifier.graphicsLayer {
                                val entering = animatedVisibilityScope.transition.targetState ==
                                    EnterExitState.Visible
                                val reveal = if (entering) splitReveal else 1f
                                val s = 0.6f + 0.4f * reveal
                                alpha = reveal
                                scaleX = s
                                scaleY = s
                            }
                        } else {
                            Modifier
                        },
                    )
            )
        }
    }
}

@Composable
private fun SharedTransitionScope.InlineTab(
    inlineTab: FloatingTabBarTab,
    onInlineTabClick: () -> Unit,
    shapes: FloatingTabBarShapes,
    sizes: FloatingTabBarSizes,
    colors: FloatingTabBarColors,
    elevations: FloatingTabBarElevations,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier,
    tabBarContentModifier: @Composable () -> Modifier
) {
    Box(
        modifier = modifier
            .sharedElement(
                sharedContentState = rememberSharedContentState("tabGroup"),
                boundsTransform = LiquidBounds,
                animatedVisibilityScope = animatedVisibilityScope,
                zIndexInOverlay = 1f
            )
            .shadow(
                shape = shapes.tabBarShape,
                elevation = elevations.inlineElevation
            )
            .background(
                color = colors.backgroundColor,
                shape = shapes.tabBarShape
            )
            .then(tabBarContentModifier())
            .clip(shapes.tabBarShape)
            .clickable(
                // Sentuhan pertama hanya membuka bar ke bentuk expanded (mini
                // player kembali di atas). Pindah tab baru terjadi di sentuhan
                // berikutnya, lewat pil tab yang sudah terbuka.
                onClick = { onInlineTabClick() },
                indication = inlineTab.indication?.invoke(),
                interactionSource = remember { MutableInteractionSource() }
            )
            .padding(sizes.tabInlineContentPadding)
    ) {
        Tab(
            icon = {
                Box(
                    Modifier.sharedElement(
                        sharedContentState = rememberSharedContentState("tab#${inlineTab.key}-icon"),
                        boundsTransform = LiquidBounds,
                        animatedVisibilityScope = animatedVisibilityScope,
                        zIndexInOverlay = 1f
                    )
                ) {
                    inlineTab.icon()
                }
            },
            title = { inlineTab.title() },
            isInline = true
        )
    }
}

@Composable
private fun SharedTransitionScope.InlineStandaloneTab(
    standaloneTab: FloatingTabBarTab,
    shapes: FloatingTabBarShapes,
    colors: FloatingTabBarColors,
    elevations: FloatingTabBarElevations,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier,
    tabBarContentModifier: @Composable () -> Modifier,
    sharedIconKey: Any? = null,
) {
    StandaloneTabBody(
        standaloneTab = standaloneTab,
        isInline = true,
        shapes = shapes,
        colors = colors,
        elevation = elevations.inlineElevation,
        animatedVisibilityScope = animatedVisibilityScope,
        tabBarContentModifier = tabBarContentModifier,
        sharedIconKey = sharedIconKey,
        modifier = modifier,
    )
}

/** Kunci shared element ikon Search: tab expanded <-> lingkaran inline (mode Search tidak terpisah). */
private const val SPLIT_SEARCH_ICON_KEY = "standaloneTab-split-icon"

/** Minimum time a tap keeps the lens lifted, so a quick tap still shows it rising. */
private const val MIN_LIFT_HOLD_MS = 260L

/** How long a press waits for the tab's click to change the selection before the pill is set back down. */
private const val TAP_SELECT_GRACE_MS = 140L

/** How much the whole circle swells while the lens is lifted. */
private const val STANDALONE_SWELL = 0.05f

/**
 * The standalone tab (Search) in both bar states. A press lifts the same glass
 * lens the tab pill uses: it inflates past the circle on springs, refracts the
 * circle's own glass and glyph, and sheds back to nothing on release. The
 * circle swells with it, riding the lens's own lift spring.
 */
@Composable
private fun SharedTransitionScope.StandaloneTabBody(
    standaloneTab: FloatingTabBarTab,
    isInline: Boolean,
    shapes: FloatingTabBarShapes,
    colors: FloatingTabBarColors,
    elevation: Dp,
    animatedVisibilityScope: AnimatedVisibilityScope,
    tabBarContentModifier: @Composable () -> Modifier,
    modifier: Modifier,
    sharedIconKey: Any? = null,
) {
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    // Slower and softer than the tab pill: a Search tap lifts, holds and settles
    // over a longer, rounder spring rather than a quick pop.
    val pill = remember { GlassPillMotion(coroutineScope, 0, slow = 1.6) }
    val glassIndicator by AppSettings.glassIndicator.collectAsStateWithLifecycle()
    pill.reduceMotion = reduceAnimation
    pill.squashScale = glassIndicator.squash
    val barGlass = rememberLayerBackdrop()
    val iconLayer = rememberLayerBackdrop()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressedAt = remember { LongArray(1) }

    LaunchedEffect(pressed, reduceAnimation) {
        if (reduceAnimation) return@LaunchedEffect
        if (pressed) {
            pressedAt[0] = SystemClock.uptimeMillis()
            pill.startDrag()
        } else {
            val held = SystemClock.uptimeMillis() - pressedAt[0]
            if (held < MIN_LIFT_HOLD_MS) delay(MIN_LIFT_HOLD_MS - held)
            pill.release(0)
        }
    }

    Box(
        modifier = modifier
            .sharedElement(
                sharedContentState = rememberSharedContentState("standaloneTab"),
                boundsTransform = LiquidBounds,
                animatedVisibilityScope = animatedVisibilityScope,
                zIndexInOverlay = 1f
            )
            .graphicsLayer {
                val swell = if (reduceAnimation) 0f else pill.liftY.coerceAtLeast(0f)
                scaleX = 1f + STANDALONE_SWELL * swell
                scaleY = 1f + STANDALONE_SWELL * swell
            }
    ) {
        CompositionLocalProvider(LocalGlassExport provides barGlass) {
            Tab(
                icon = {
                    Box(
                        if (sharedIconKey != null) {
                            Modifier.sharedElement(
                                sharedContentState = rememberSharedContentState(sharedIconKey),
                                boundsTransform = LiquidBounds,
                                animatedVisibilityScope = animatedVisibilityScope,
                                zIndexInOverlay = 2f
                            )
                        } else {
                            Modifier
                        }
                    ) {
                        Box(Modifier.layerBackdrop(iconLayer)) { standaloneTab.icon() }
                    }
                },
                title = standaloneTab.title,
                isInline = isInline,
                isStandalone = true,
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        shape = shapes.standaloneTabShape,
                        elevation = elevation
                    )
                    .background(
                        color = colors.backgroundColor,
                        shape = shapes.standaloneTabShape
                    )
                    .then(tabBarContentModifier())
                    .clip(shapes.standaloneTabShape)
                    .clickable(
                        onClick = standaloneTab.onClick,
                        indication = standaloneTab.indication?.invoke(),
                        interactionSource = interactionSource
                    )
            )
        }

        // No selection pill / lens on the standalone Search tab: pressing it only
        // gives the light swell above, never the indicator drawn over the circle.
    }
}

@Composable
private fun SharedTransitionScope.InlineAccessory(
    accessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)?,
    isAccessoryShared: Boolean,
    colors: FloatingTabBarColors,
    shapes: FloatingTabBarShapes,
    elevations: FloatingTabBarElevations,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier
) {
    accessory?.let { accessory ->
        Box(
            modifier = modifier
                .then(
                    if (isAccessoryShared) {
                        Modifier.sharedElement(
                            sharedContentState = rememberSharedContentState("accessory"),
                            boundsTransform = LiquidBounds,
                            animatedVisibilityScope = animatedVisibilityScope
                        )
                    } else {
                        Modifier.animateEnterExitAccessory(
                            sharedTransitionScope = this,
                            animatedVisibilityScope = animatedVisibilityScope
                        )
                    }
                )
        ) {
            accessory(
                Modifier
                    .fillMaxSize()
                    .shadow(
                        shape = shapes.accessoryShape,
                        elevation = elevations.inlineElevation
                    )
                    .background(color = colors.accessoryBackgroundColor, shapes.accessoryShape),
                animatedVisibilityScope
            )
        }
    }
}

@Composable
private fun SharedTransitionScope.ExpandedBar(
    scope: FloatingTabBarScopeImpl,
    chromeProgress: () -> Float,
    chromeDownPush: (() -> Float)?,
    selectedTabKey: Any?,
    accessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)?,
    isAccessoryShared: Boolean,
    colors: FloatingTabBarColors,
    shapes: FloatingTabBarShapes,
    sizes: FloatingTabBarSizes,
    elevations: FloatingTabBarElevations,
    tabBarContentModifier: @Composable () -> Modifier,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    val standaloneTab = scope.standaloneTab
    val hasTabGroup = scope.tabs.isNotEmpty()

    // The accessory spans the full width above the tab row; the tab pill and the
    // standalone tab are packed together and centered (iOS 26 style).
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(sizes.componentSpacing),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (accessory != null) {
            ExpandedAccessory(
                accessory = accessory,
                isAccessoryShared = isAccessoryShared,
                shapes = shapes,
                colors = colors,
                elevations = elevations,
                animatedVisibilityScope = animatedVisibilityScope,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Full width, and the tab pill takes whatever the standalone tab leaves,
        // so the expanded bar measures the same as the app's plain nav bar
        // instead of shrinking to a narrow centred cluster. It also removes the
        // overflow this row used to be able to hit: the pill is now given a
        // width to divide rather than growing past the screen to fit its labels.
        Row(
            horizontalArrangement = Arrangement.spacedBy(sizes.componentSpacing),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
                .chromePushDown(chromeProgress, chromeDownPush)
        ) {
            if (hasTabGroup) {
                ExpandedTabs(
                    scope = scope,
                    selectedTabKey = selectedTabKey,
                    shapes = shapes,
                    sizes = sizes,
                    colors = colors,
                    elevations = elevations,
                    animatedVisibilityScope = animatedVisibilityScope,
                    tabBarContentModifier = tabBarContentModifier,
                    // Di atas lingkaran Search: indikator yang terangkat melewati tepi pill
                    // tetap tergambar utuh, tidak tertimpa atau terpotong lingkaran.
                    modifier = Modifier.weight(1f).zIndex(1f)
                )
            }

            if (standaloneTab != null) {
                ExpandedStandaloneTab(
                    standaloneTab = standaloneTab,
                    shapes = shapes,
                    colors = colors,
                    elevations = elevations,
                    animatedVisibilityScope = animatedVisibilityScope,
                    tabBarContentModifier = tabBarContentModifier,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f)
                )
            }
        }
    }
}

@Composable
private fun SharedTransitionScope.ExpandedAccessory(
    accessory: @Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit,
    isAccessoryShared: Boolean,
    colors: FloatingTabBarColors,
    shapes: FloatingTabBarShapes,
    elevations: FloatingTabBarElevations,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier
) {
    Box(
        modifier = modifier
            .then(
                if (isAccessoryShared) {
                    Modifier.sharedElement(
                        sharedContentState = rememberSharedContentState("accessory"),
                        boundsTransform = LiquidBounds,
                        animatedVisibilityScope = animatedVisibilityScope
                    )
                } else {
                    Modifier.animateEnterExitAccessory(
                        sharedTransitionScope = this,
                        animatedVisibilityScope = animatedVisibilityScope
                    )
                }
            )
    ) {
        accessory(
            Modifier
                .shadow(
                    shape = shapes.accessoryShape,
                    elevation = elevations.expandedElevation
                )
                .background(color = colors.accessoryBackgroundColor, shapes.accessoryShape),
            animatedVisibilityScope
        )
    }
}
@Composable
private fun SharedTransitionScope.ExpandedTabs(
    scope: FloatingTabBarScopeImpl,
    selectedTabKey: Any?,
    shapes: FloatingTabBarShapes,
    sizes: FloatingTabBarSizes,
    colors: FloatingTabBarColors,
    elevations: FloatingTabBarElevations,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier,
    tabBarContentModifier: @Composable () -> Modifier
) {
    val inlineTab = scope.getInlineTab(selectedTabKey)
    val selectedTabIndex = scope.tabs.indexOfFirst { it.key == selectedTabKey }
    val currentSelectedTabIndex by rememberUpdatedState(selectedTabIndex)
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val selectionSpec: AnimationSpec<Float> = if (reduceAnimation) {
        snap()
    } else {
        GlassSpring
    }
    val haptics = rememberHaptics()

    val coroutineScope = rememberCoroutineScope()
    val pill = remember { GlassPillMotion(coroutineScope, selectedTabIndex.coerceAtLeast(0)) }
    val glassIndicator by AppSettings.glassIndicator.collectAsStateWithLifecycle()
    pill.reduceMotion = reduceAnimation
    pill.squashScale = glassIndicator.squash
    // The lens samples the recorded page, and "reduce dynamic blur" stops that
    // recording. There the flat pill carries the whole motion on its own.
    val glassPill = isGlassSupported() && !reduceDynamicBlur &&
        com.music.zenith.ui.components.LocalNavBarGlass.current
    val barGlass = rememberLayerBackdrop()
    val tabRow = rememberLayerBackdrop()

    var rowSize by remember { mutableStateOf(IntSize.Zero) }
    var lastHapticTab by remember { mutableIntStateOf(selectedTabIndex) }
    var lastSelectedTabIndex by remember { mutableIntStateOf(selectedTabIndex) }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val tabCount = scope.tabs.size
    val tabSpacingPx = with(density) { sizes.tabSpacing.toPx() }
    val tabWidthPx = if (rowSize.width > 0 && tabCount > 0) {
        (rowSize.width - tabSpacingPx * (tabCount - 1)) / tabCount
    } else {
        0f
    }
    val tabStepPx = if (rowSize.width > 0 && tabCount > 0) {
        (rowSize.width + tabSpacingPx) / tabCount
    } else {
        0f
    }
    pill.stepDp = tabStepPx / density.density
    // For the row's drag, which runs in one coroutine for the life of the row
    // and would otherwise keep the step from its first touch.
    val currentTabStepPx by rememberUpdatedState(tabStepPx)
    val currentIsRtl by rememberUpdatedState(isRtl)
    val currentTabWidthPx by rememberUpdatedState(tabWidthPx)
    // The gesture blocks below run for the life of the row; reading [scope] directly
    // would keep the tab list of the first composition (e.g. Search as a standalone
    // tab, capping the indicator at Library) after "separate Search" is switched.
    val currentScope by rememberUpdatedState(scope)
    // The tab a finger last landed on, so a drag can tell whether it began on the selected one.
    val pressedTab = remember { IntArray(1) { -1 } }

    // The pill rests in its tab's cell and lifts to stand [PILL_GROW_HEIGHT]
    // taller than the whole bar, keeping the cell's proportions as it grows.
    val contentPadding = sizes.tabBarContentPadding
    val padLeftPx = with(density) { contentPadding.calculateLeftPadding(layoutDirection).toPx() }
    val padTopPx = with(density) { contentPadding.calculateTopPadding().toPx() }
    val padBottomPx = with(density) { contentPadding.calculateBottomPadding().toPx() }
    val rowHeightPx = rowSize.height.toFloat()
    val restSize = Size(tabWidthPx, rowHeightPx)
    val liftedHeightPx = rowHeightPx + padTopPx + padBottomPx +
        with(density) { PILL_GROW_HEIGHT.toPx() * glassIndicator.lift }
    val liftedSize = if (rowHeightPx > 0f) {
        Size(liftedHeightPx * tabWidthPx / rowHeightPx, liftedHeightPx)
    } else {
        restSize
    }
    // Where the pill's centre is in the row, for a position in tab steps.
    val pillCenterInRow: (Float) -> Offset = { position ->
        val x = position * tabStepPx + tabWidthPx / 2f
        Offset(if (isRtl) rowSize.width - x else x, rowHeightPx / 2f)
    }
    val showPill = selectedTabIndex >= 0 && tabWidthPx > 0f
    // Geser tepi depan lensa saat ditarik melewati ujung, searah tarikan (dibalik untuk RTL).
    val overShiftPx: () -> Float = {
        (if (isRtl) -1f else 1f) * pill.over * (tabWidthPx * 0.3f + tabStepPx * 0.1f)
    }
    // Bentuk pil yang sedang tergambar (flat atau lensa glass), dalam koordinat Row.
    val pillMask = remember { TabPillMask() }
    pillMask.rect = {
        if (currentSelectedTabIndex < 0 || tabWidthPx <= 0f) {
            androidx.compose.ui.geometry.Rect.Zero
        } else {
            val glassShown = glassPill && !pill.isFlat
            val s = if (glassShown) {
                pill.liveSize(restSize, liftedSize)
            } else {
                pill.flatSize(restSize, liftedSize)
            }
            val base = pillCenterInRow(pill.position)
            val c = if (glassShown) Offset(base.x + overShiftPx(), base.y) else base
            androidx.compose.ui.geometry.Rect(
                c.x - s.width / 2f,
                c.y - s.height / 2f,
                c.x + s.width / 2f,
                c.y + s.height / 2f,
            )
        }
    }

    LaunchedEffect(selectedTabIndex) {
        if (selectedTabIndex >= 0) {
            // Back from the standalone tab (Search): the pill flies in from where
            // that tab sits, one step past the last tab, instead of just appearing.
            if (lastSelectedTabIndex < 0) {
                pill.enterFrom((tabCount - 1).toDouble(), selectedTabIndex)
            } else {
                pill.animateTo(selectedTabIndex)
            }
        }
        lastSelectedTabIndex = selectedTabIndex
        lastHapticTab = selectedTabIndex
    }

    // Unclipped: the lifted pill stands past the bar's edges, so it is drawn
    // here, over the bar, rather than inside the bar's clip.
    Box(
        modifier = modifier
            .sharedElement(
                sharedContentState = rememberSharedContentState("tabGroup"),
                boundsTransform = LiquidBounds,
                animatedVisibilityScope = animatedVisibilityScope,
                zIndexInOverlay = 1f
            )
            // The whole bar swells a little while the pill is lifted (a drag, or a
            // tap carrying it to another tab). It rides the pill's own lift spring,
            // so the two grow together and the bar eases back as the pill lands.
            .graphicsLayer {
                val swell = if (reduceAnimation) 0f else pill.liftY.coerceAtLeast(0f)
                scaleX = 1f + 0.03f * swell
                scaleY = 1f + 0.06f * swell
            }
    ) {
        // The bar's glass is exported for the lens to refract.
        CompositionLocalProvider(LocalGlassExport provides barGlass) {
            Box(
                modifier = Modifier
                    .shadow(
                        shape = shapes.tabBarShape,
                        elevation = elevations.expandedElevation,
                        clip = false
                    )
                    .background(
                        color = colors.backgroundColor,
                        shape = shapes.tabBarShape
                    )
                    .then(tabBarContentModifier())
                    .padding(contentPadding)
            ) {
                if (showPill && (!glassPill || pill.isFlat || pill.flatVisible)) {
                    FlatSelectionPill(
                        color = colors.indicatorColor,
                        barGlass = barGlass,
                        modifier = Modifier
                            .matchParentSize()
                            .pillPlacement(
                                center = { pillCenterInRow(pill.position) },
                                size = { pill.flatSize(restSize, liftedSize) },
                            ),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(sizes.tabSpacing),
                    modifier = Modifier
                        .animateContentSize()
                        .fillMaxWidth()
                        .onSizeChanged { rowSize = it }
                        .onGloballyPositioned { pillMask.rowCoordinates = it }
                        .layerBackdrop(tabRow)
                        // A press lifts the pill the moment the finger lands, as a drag does,
                        // and letting go sets it back down. Watched on the Initial pass and
                        // never consumed, so the tabs' own clicks and the drag below still run.
                        .pointerInput(Unit) {
                            val slop = viewConfiguration.touchSlop
                            var pending: Job? = null
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                if (currentSelectedTabIndex < 0 || currentTabStepPx <= 0f) return@awaitEachGesture
                                pending?.cancel()
                                val pressedAt = SystemClock.uptimeMillis()
                                val x = if (currentIsRtl) size.width - down.position.x else down.position.x
                                val tapped = (x / currentTabStepPx).toInt().coerceIn(0, currentScope.tabs.lastIndex)
                                pressedTab[0] = tapped
                                // Only the selected tab's pill lifts under a finger; pressing
                                // another tab leaves the indicator alone until the tap carries it over.
                                if (tapped != currentSelectedTabIndex) {
                                    // A previous tap's release was cancelled above; a pill it
                                    // left lifted must not stay up (stuck on the old tab) while
                                    // the finger is on another one.
                                    if (pill.isHeld) pill.release(currentSelectedTabIndex)
                                    return@awaitEachGesture
                                }
                                pill.startDrag()
                                var dragged = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    if (abs(change.position.x - down.position.x) > slop) dragged = true
                                }
                                // Tap on the selected tab: hold the lift long enough to be seen.
                                // Tap on another one: the click moves the selection and the travel
                                // takes the pill over. A drag is released by its own handler below.
                                val wait = if (!dragged && tapped == currentSelectedTabIndex) {
                                    (MIN_LIFT_HOLD_MS - (SystemClock.uptimeMillis() - pressedAt)).coerceAtLeast(0L)
                                } else {
                                    TAP_SELECT_GRACE_MS
                                }
                                // Safety net: if nothing took the pill over, put it down.
                                pending = coroutineScope.launch {
                                    if (wait > 0L) delay(wait)
                                    if (pill.isHeld) pill.release(currentSelectedTabIndex)
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            var totalDrag = 0f
                            var dragStartIndex = currentSelectedTabIndex
                            var direction = 1f
                            var step = 0f
                            // Decided per drag, not once for the coroutine: on the
                            // standalone tab there is no pill in this row to pick up,
                            // but that is no reason to stop listening for good.
                            var holding = false
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    step = currentTabStepPx
                                    holding = currentSelectedTabIndex >= 0 && step > 0f &&
                                        pressedTab[0] == currentSelectedTabIndex
                                    if (!holding) return@detectHorizontalDragGestures
                                    // In tab order, whichever way the row runs.
                                    direction = if (currentIsRtl) -1f else 1f
                                    totalDrag = 0f
                                    dragStartIndex = currentSelectedTabIndex
                                    pill.startDrag()
                                },
                                onDragCancel = {
                                    if (holding) pill.release(currentSelectedTabIndex)
                                    holding = false
                                },
                                onDragEnd = {
                                    if (!holding) return@detectHorizontalDragGestures
                                    holding = false
                                    val standalone = currentScope.standaloneTab
                                    val dragMax = currentScope.tabs.lastIndex.toFloat() +
                                        (if (standalone != null) STANDALONE_DRAG_REACH else 0f)
                                    val absoluteIndexFloat = (dragStartIndex + totalDrag / step)
                                        .coerceIn(0f, dragMax)
                                    // Carried past the last tab, the indicator was dragged onto
                                    // the standalone tab (Search): choose it.
                                    if (standalone != null &&
                                        absoluteIndexFloat > currentScope.tabs.lastIndex + 0.5f
                                    ) {
                                        pill.release(currentScope.tabs.lastIndex)
                                        standalone.onClick()
                                        return@detectHorizontalDragGestures
                                    }
                                    val newIndex = absoluteIndexFloat.roundToInt()
                                        .coerceAtMost(currentScope.tabs.lastIndex)
                                    pill.release(newIndex)
                                    if (newIndex != currentSelectedTabIndex) {
                                        currentScope.tabs[newIndex].onClick()
                                    }
                                },
                                onHorizontalDrag = { _, delta ->
                                    if (!holding) return@detectHorizontalDragGestures
                                    totalDrag += delta * direction
                                    val dragMax = currentScope.tabs.lastIndex.toFloat() +
                                        (if (currentScope.standaloneTab != null) STANDALONE_DRAG_REACH else 0f)
                                    val rawIndex = dragStartIndex + totalDrag / step
                                    val absoluteIndexFloat = rawIndex.coerceIn(0f, dragMax)
                                    // Mentok di ujung tapi jari masih menarik: lensa tertarik
                                    // seperti karet, lalu memantul kembali saat dilepas.
                                    pill.pullOver(rubberOvershoot(rawIndex - absoluteIndexFloat))
                                    pill.dragTo(absoluteIndexFloat)

                                    val approximateTab = absoluteIndexFloat.roundToInt()
                                    if (approximateTab != lastHapticTab) {
                                        haptics.play(Haptic.Tick)
                                        lastHapticTab = approximateTab
                                    }
                                }
                            )
                        }
                ) {
                    scope.tabs.forEachIndexed { tabIndex, tab ->
                        val isSelected = tab.key == selectedTabKey
                        val tabCoverage = remember(tabIndex) {
                            {
                                // Tanpa tab terpilih (mis. Search, tab standalone) pill
                                // disembunyikan, tapi posisi terakhirnya tetap di tab
                                // sebelumnya. Tanpa pengecekan ini ikon tab itu tetap
                                // berwarna aktif.
                                if (currentSelectedTabIndex < 0) {
                                    0f
                                } else {
                                    (1f - abs(pill.position - tabIndex)).coerceIn(0f, 1f)
                                }
                            }
                        }
                        val tabPillGeometry = remember(tabIndex) {
                            {
                                if (currentSelectedTabIndex < 0) {
                                    // Pill hidden: far enough away to cover nothing.
                                    Offset(1_000_000f, 0f)
                                } else {
                                    val dx = (pill.position - tabIndex) * currentTabStepPx
                                    Offset(if (currentIsRtl) -dx else dx, currentTabWidthPx)
                                }
                            }
                        }
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.08f else 1f,
                            animationSpec = selectionSpec,
                            label = "glassTabScale"
                        )
                        Tab(
                            icon = {
                                Box(
                                    modifier = (if (tab.key == inlineTab?.key) {
                                        Modifier.sharedElement(
                                            sharedContentState = rememberSharedContentState("tab#${tab.key}-icon"),
                                            boundsTransform = LiquidBounds,
                                            animatedVisibilityScope = animatedVisibilityScope,
                                            zIndexInOverlay = 1f
                                        )
                                    } else if (scope.standaloneTab == null &&
                                        tab.key == scope.inlineStandaloneTab?.key
                                    ) {
                                        // Search dipecah jadi lingkaran saat inline: ikonnya dibagi
                                        // dengan ikon lingkaran supaya meluncur, bukan memudar lalu muncul.
                                        Modifier.sharedElement(
                                            sharedContentState = rememberSharedContentState(SPLIT_SEARCH_ICON_KEY),
                                            boundsTransform = LiquidBounds,
                                            animatedVisibilityScope = animatedVisibilityScope,
                                            zIndexInOverlay = 2f
                                        )
                                    } else {
                                        Modifier.animateEnterExitTab(
                                            sharedTransitionScope = this@ExpandedTabs,
                                            animatedVisibilityScope = animatedVisibilityScope
                                        )
                                    }).graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                                ) {
                                    CompositionLocalProvider(
                                        LocalTabPillCoverage provides tabCoverage,
                                        LocalTabPillGeometry provides tabPillGeometry,
                                        LocalTabPillMask provides pillMask,
                                    ) {
                                        tab.icon()
                                    }
                                }
                            },
                            title = {
                                Box(
                                    Modifier.animateEnterExitTab(
                                        sharedTransitionScope = this@ExpandedTabs,
                                        animatedVisibilityScope = animatedVisibilityScope
                                    )
                                ) {
                                    CompositionLocalProvider(
                                        LocalTabPillCoverage provides tabCoverage,
                                        LocalTabPillGeometry provides tabPillGeometry,
                                        LocalTabPillMask provides pillMask,
                                    ) {
                                        tab.title()
                                    }
                                }
                            },
                            isInline = false,
                            // An equal share of the pill each, the way the plain nav bar
                            // divides its own width, rather than each tab being as wide as
                            // its label happens to be.
                            modifier = Modifier
                                .weight(1f)
                                .skipToLookaheadSize()
                                .clip(shapes.tabShape)
                                .clickable(
                                    onClick = tab.onClick,
                                    indication = tab.indication?.invoke(),
                                    interactionSource = remember { MutableInteractionSource() }
                                )
                                .padding(sizes.tabExpandedContentPadding)
                        )
                    }
                }
            }
        }

        if (glassPill && showPill && !pill.isFlat) {
            GlassSelectionPill(
                motion = pill,
                fillColor = colors.indicatorColor,
                barGlass = barGlass,
                tabRow = tabRow,
                iconTint = colors.selectedContentColor,
                modifier = Modifier
                    .matchParentSize()
                    .pillPlacement(
                        center = {
                            pillCenterInRow(pill.position) + Offset(padLeftPx + overShiftPx(), padTopPx)
                        },
                        size = { pill.liveSize(restSize, liftedSize) },
                    ),
            )
        }
    }
}

@Composable
private fun SharedTransitionScope.ExpandedStandaloneTab(
    standaloneTab: FloatingTabBarTab,
    shapes: FloatingTabBarShapes,
    colors: FloatingTabBarColors,
    elevations: FloatingTabBarElevations,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier,
    tabBarContentModifier: @Composable () -> Modifier
) {
    StandaloneTabBody(
        standaloneTab = standaloneTab,
        isInline = false,
        shapes = shapes,
        colors = colors,
        elevation = elevations.expandedElevation,
        animatedVisibilityScope = animatedVisibilityScope,
        tabBarContentModifier = tabBarContentModifier,
        modifier = modifier,
    )
}

@Composable
private fun Tab(
    icon: @Composable () -> Unit,
    title: @Composable () -> Unit,
    isInline: Boolean,
    modifier: Modifier = Modifier,
    isStandalone: Boolean = false
) {
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        icon()
        if (!isStandalone && !isInline) {
            title()
        }
    }
}

/**
 * A custom modifier that provides smooth enter/exit animations without clipping shadows or other content.
 * This is an alternative to animateEnterExit that uses renderInSharedTransitionScopeOverlay to prevent clipping.
 */
@Composable
private fun Modifier.animateEnterExitAccessory(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
): Modifier = with(sharedTransitionScope) {
    with(animatedVisibilityScope) {
        val animatedAlpha by transition.animateFloat { targetState ->
            when (targetState) {
                EnterExitState.Visible -> 1f
                else -> 0f
            }
        }

        this@animateEnterExitAccessory
            .renderInSharedTransitionScopeOverlay()
            .graphicsLayer(
                compositingStrategy = CompositingStrategy.ModulateAlpha,
                alpha = animatedAlpha
            )
    }
}

/**
 * A custom modifier that provides smooth enter/exit animations with fade and blur effects.
 */
@Composable
private fun Modifier.animateEnterExitTab(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
): Modifier = with(sharedTransitionScope) {
    with(animatedVisibilityScope) {
        val enterStartFraction = 0.5f
        val enterEndFraction = 0.8f
        val durationMs = 150

        val animatedAlpha by transition.animateFloat(
            transitionSpec = {
                keyframes {
                    durationMillis = durationMs
                    if (targetState == EnterExitState.Visible) {
                        0f atFraction enterStartFraction using FastOutSlowInEasing
                        1f atFraction enterEndFraction
                    }
                }
            }
        ) { targetState ->
            when (targetState) {
                EnterExitState.Visible -> 1f
                else -> 0f
            }
        }

        // 12dp, down from the library's 50. A tab glyph is 28dp across, so a 50dp
        // radius is twice the thing it is blurring — everything past about half
        // the element's width has already dissolved it to nothing and is spent
        // on a wider and wider sample of empty space. 12 reaches the same nothing
        // over a quarter of the area, and there are six of these running at once
        // in the middle of the fold, over glass that is sampling the screen.
        val blurRadius = with(LocalDensity.current) { 12.dp.toPx() }
        val animatedBlur by transition.animateFloat(
            transitionSpec = {
                keyframes {
                    durationMillis = durationMs
                    if (targetState == EnterExitState.Visible) {
                        blurRadius atFraction enterStartFraction using FastOutSlowInEasing
                        0f atFraction enterEndFraction
                    }
                }
            }
        ) { targetState ->
            when (targetState) {
                EnterExitState.Visible -> 0f
                else -> blurRadius
            }
        }

        graphicsLayer {
            alpha = animatedAlpha
            // Null at rest, rather than a zero-radius BlurEffect. A layer holding
            // any render effect at all is composited offscreen for as long as it
            // holds one, so the library's unconditional BlurEffect(0, 0) bought
            // every tab glyph and every tab label a permanent offscreen buffer to
            // pay for a blur of nothing — on a bar that is on screen the whole
            // time the app is.
            renderEffect =
                if (animatedBlur > 0f) BlurEffect(animatedBlur, animatedBlur) else null
        }
    }
}

/** Jarak maksimum, dalam langkah tab, indikator boleh tertarik melewati ujung pill. */
private const val OVERSHOOT_LIMIT = 0.3f

/** Hambatan karet: makin jauh ditarik melewati ujung, makin berat, mendekati [OVERSHOOT_LIMIT]. */
private fun rubberOvershoot(over: Float): Float {
    if (over == 0f) return 0f
    val r = abs(over) / OVERSHOOT_LIMIT
    val v = OVERSHOOT_LIMIT * (r / (r + 1f))
    return if (over < 0f) -v else v
}

/** How far past the last tab, in tab steps, a drag may carry the indicator towards the standalone tab. */
private const val STANDALONE_DRAG_REACH = 0f

private class FloatingTabBarScopeImpl(
    private val inlineSplitLast: Boolean = false,
) : FloatingTabBarScope {
    val tabs = mutableStateListOf<FloatingTabBarTab>()
    var standaloneTab: FloatingTabBarTab? by mutableStateOf(null)
        private set
    private var inlineTab: FloatingTabBarTab? = null

    /**
     * Standalone tab untuk bentuk inline. Jika tidak ada standalone asli,
     * tab terakhir dipisah jadi lingkaran (ikon saja) saat [inlineSplitLast] aktif.
     * Bentuk expanded tetap memakai [standaloneTab] (satu pil).
     */
    val inlineStandaloneTab: FloatingTabBarTab?
        get() = standaloneTab ?: if (inlineSplitLast && tabs.size > 1) {
            tabs.last().let { t ->
                FloatingTabBarTab(
                    key = t.key,
                    title = {},
                    icon = t.icon,
                    onClick = t.onClick,
                    indication = t.indication
                )
            }
        } else {
            null
        }

    fun getInlineTab(selectedTabKey: Any?): FloatingTabBarTab? {
        return if (selectedTabKey != inlineStandaloneTab?.key) {
            val selectedTab = tabs.find { it.key == selectedTabKey }
            if (selectedTab != null) {
                inlineTab = selectedTab
                selectedTab
            } else {
                inlineTab ?: tabs.firstOrNull()
            }
        } else {
            inlineTab ?: tabs.firstOrNull()
        }
    }

    override fun tab(
        key: Any,
        title: @Composable () -> Unit,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)?
    ) {
        tabs.add(
            FloatingTabBarTab(
                key = key,
                title = title,
                icon = icon,
                onClick = onClick,
                indication = indication
            )
        )
    }
    
    override fun standaloneTab(
        key: Any,
        icon: @Composable () -> Unit,
        onClick: () -> Unit,
        indication: (@Composable () -> Indication)?
    ) {
        standaloneTab = FloatingTabBarTab(
            key = key,
            title = {},
            icon = icon,
            onClick = onClick,
            indication = indication
        )
    }
}

private data class FloatingTabBarTab(
    val key: Any,
    val title: @Composable () -> Unit,
    val icon: @Composable () -> Unit,
    val onClick: () -> Unit,
    val indication: (@Composable () -> Indication)?
)

/**
 * Represents the colors used in [FloatingTabBar].
 */
@Immutable
data class FloatingTabBarColors(
    val backgroundColor: Color,
    val accessoryBackgroundColor: Color,
    val indicatorColor: Color,
    /** Colour the tab row is masked to inside the lifted glass pill; Unspecified keeps each tab's own colour. */
    val selectedContentColor: Color = Color.Unspecified,
)

/**
 * Represents the shapes used in [FloatingTabBar].
 */
@Immutable
data class FloatingTabBarShapes(
    val tabBarShape: Shape,
    val tabShape: Shape,
    val standaloneTabShape: Shape,
    val accessoryShape: Shape,
)

/**
 * Represents the elevations used in [FloatingTabBar].
 */
@Immutable
data class FloatingTabBarElevations(
    val inlineElevation: Dp,
    val expandedElevation: Dp,
)

/**
 * Represents the sizes and spacing used in [FloatingTabBar].
 */
@Immutable
data class FloatingTabBarSizes(
    val tabBarContentPadding: PaddingValues,
    val tabInlineContentPadding: PaddingValues,
    val tabExpandedContentPadding: PaddingValues,
    val componentSpacing: Dp,
    val tabSpacing: Dp,
    val inlineComponentSpacing: Dp = componentSpacing,
    val inlineBarPadding: PaddingValues = PaddingValues(),
)

/**
 * Contains the default values used by [FloatingTabBar].
 */
object FloatingTabBarDefaults {
    /**
     * Creates a [FloatingTabBarColors] that represents the default colors used in a [FloatingTabBar].
     *
     * @param backgroundColor the color used for the tab bar background
     * @param accessoryBackgroundColor the color used for the accessory background
     * @param indicatorColor the color used behind the selected tab in expanded state
     */
    @Composable
    fun colors(
        backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
        accessoryBackgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
        indicatorColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        selectedContentColor: Color = Color.Unspecified,
    ): FloatingTabBarColors = FloatingTabBarColors(
        backgroundColor = backgroundColor,
        accessoryBackgroundColor = accessoryBackgroundColor,
        indicatorColor = indicatorColor,
        selectedContentColor = selectedContentColor,
    )

    /**
     * Creates a [FloatingTabBarShapes] that represents the default shapes used in a [FloatingTabBar].
     *
     * @param tabBarShape the shape used to clip the tab bar
     * @param tabShape the shape used to clip individual tabs. Can be useful for example to control the click ripple effect shape
     * @param standaloneTabShape the shape used to clip the standalone tab
     * @param accessoryShape the shape used to clip the accessory container
     */
    @Composable
    fun shapes(
        tabBarShape: Shape = RoundedCornerShape(100),
        tabShape: Shape = RoundedCornerShape(100),
        standaloneTabShape: Shape = CircleShape,
        accessoryShape: Shape = RoundedCornerShape(100),
    ): FloatingTabBarShapes = FloatingTabBarShapes(
        tabBarShape = tabBarShape,
        tabShape = tabShape,
        standaloneTabShape = standaloneTabShape,
        accessoryShape = accessoryShape,
    )

    /**
     * Creates a [FloatingTabBarSizes] that represents the default sizes used in a [FloatingTabBar].
     *
     * @param tabBarContentPadding the padding applied to the tab bar content. This also applies to the standalone tab content.
     * @param tabInlineContentPadding the padding applied to tabs in inline state
     * @param tabExpandedContentPadding the padding applied to tabs in expanded state
     * @param componentSpacing the spacing between components
     * @param tabSpacing the spacing between tabs in expanded state
     * @param inlineComponentSpacing the spacing between components in inline state
     * @param inlineBarPadding padding around the whole bar in inline state, inside the bar's own
     */
    @Composable
    fun sizes(
        tabBarContentPadding: PaddingValues = PaddingValues(vertical = 4.dp, horizontal = 4.dp),
        tabInlineContentPadding: PaddingValues = PaddingValues(10.dp),
        tabExpandedContentPadding: PaddingValues = PaddingValues(vertical = 6.dp, horizontal = 20.dp),
        componentSpacing: Dp = 8.dp,
        tabSpacing: Dp = 0.dp,
        inlineComponentSpacing: Dp = componentSpacing,
        inlineBarPadding: PaddingValues = PaddingValues(),
    ): FloatingTabBarSizes = FloatingTabBarSizes(
        tabBarContentPadding = tabBarContentPadding,
        tabInlineContentPadding = tabInlineContentPadding,
        tabExpandedContentPadding = tabExpandedContentPadding,
        componentSpacing = componentSpacing,
        tabSpacing = tabSpacing,
        inlineComponentSpacing = inlineComponentSpacing,
        inlineBarPadding = inlineBarPadding,
    )

    /**
     * Creates a [FloatingTabBarElevations] that represents the default elevations used in a [FloatingTabBar].
     *
     * @param inlineElevation the elevation used for tabs in inline state
     * @param expandedElevation the elevation used for tabs in expanded state
     */
    @Composable
    fun elevations(
        inlineElevation: Dp = 6.dp,
        expandedElevation: Dp = 12.dp,
    ): FloatingTabBarElevations = FloatingTabBarElevations(
        inlineElevation = inlineElevation,
        expandedElevation = expandedElevation,
    )
}
