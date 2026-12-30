/*
 * The glass rendering itself is Kyant0/backdrop (Apache-2.0), vendored at
 * [com.music.zenith.ui.components.backdrop] — see that package for the
 * upstream attribution. This file is the integration glue, adapted from
 * EchoMusicApp/Echo-Music's GlassEffectConfig/Modifier.liquidGlass
 * (GPL-3.0), cut down from Echo's full per-component/vibrancy-slider config
 * to the single on/off switch Zenith exposes in Settings. It is used by the
 * floating nav bar and, while enabled, the app-wide floating top controls.
 */
package com.music.zenith.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.data.settings.GlassClarity
import com.music.zenith.data.settings.GlassCustom
import com.music.zenith.ui.components.backdrop.Backdrop
import com.music.zenith.ui.components.backdrop.GlassRim
import com.music.zenith.ui.components.backdrop.glassRimOverlay
import com.music.zenith.ui.components.backdrop.isRuntimeShaderSupported
import com.music.zenith.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.zenith.ui.components.backdrop.drawBackdrop
import com.music.zenith.ui.components.backdrop.effects.blur
import com.music.zenith.ui.components.backdrop.effects.colorControls
import com.music.zenith.ui.components.backdrop.effects.lens
import com.music.zenith.ui.components.backdrop.highlight.Highlight
import com.music.zenith.ui.components.backdrop.highlight.HighlightStyle
import com.music.zenith.ui.components.backdrop.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** Whether the liquid glass nav bar is turned on — see [AppSettings.liquidGlass]. */
val LocalLiquidGlassEnabled = staticCompositionLocalOf { false }

/**
 * Whether the nav bar and mini player themselves are glass. Equals the Liquid Glass
 * setting, while [LocalLiquidGlassEnabled] can also be on for every other surface
 * ([AppSettings.glassOutsideNavBar]).
 */
val LocalNavBarGlass = staticCompositionLocalOf { false }

/** The backdrop content (app UI) that a liquid glass surface samples from. */
val LocalAppBackdrop = staticCompositionLocalOf<Backdrop> { error("No AppBackdrop provided") }

/**
 * Backdrop yang dipakai panel menu yang sedang terbuka (still player, atau still
 * halaman). Null di luar menu. Dialog di window sendiri yang dibuka dari isi menu,
 * seperti Song Info, memakainya supaya blur-nya mengambil latar yang sama dengan
 * menu itu, bukan [LocalAppBackdrop] yang merekam halaman utama di bawah player.
 */
internal val LocalMenuBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * Where a [liquidGlass] surface composed under it also records the glass it
 * draws — the sampled, blurred and tinted backdrop, without its rim or shadow —
 * so a lens above it can refract that surface rather than the page behind it.
 * The tab bar's travelling selection pill is the one reader; see
 * [com.music.zenith.ui.components.floatingtabbar.GlassSelectionPill].
 */
internal val LocalGlassExport = compositionLocalOf<LayerBackdrop?> { null }

/**
 * The backdrop blur pipeline requires [android.graphics.RenderEffect] on a
 * [android.graphics.RenderNode], available from Android 12 (API 31).
 */
fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

private const val BLUR_RADIUS_DP = 10f
private const val LENS_HEIGHT = 0.5f
private const val LENS_AMOUNT = 0.5f
private const val LENS_MAX_DP = 48f
private const val SURFACE_OPACITY = 0.30f

private val GLASS_LIGHT_BODY = Color(0x87F8F8F8)
private val GLASS_DARK_BODY = Color(0x1FFFFFFF)
private const val GLASS_DARK_BODY_SHADE = 0.18f
private const val GLASS_LIGHT_SATURATION = 2.1f
private const val GLASS_DARK_SATURATION = 1.4f
private const val GLASS_LIGHT_SHADOW = 0.07f

private const val GLASS_FLAT_LIGHT_ALPHA = 0.528f
private const val GLASS_FLAT_DARK_ALPHA = 0.492f
private const val GLASS_FLAT_DARK_SHADE = 0.35f

private val GLASS_CONTACT_WIDTH = 0.5.dp
private val GLASS_RING_WIDTH = 0.6.dp
private val GLASS_RING_INSET = 0.8.dp

private fun Color.scaleAlpha(factor: Float): Color =
    copy(alpha = (alpha * factor).coerceIn(0f, 1f))

/** Kejernihan khusus popup, dipisah per tema terang dan gelap. */
@Composable
fun popupGlassClarity(
    dark: Boolean = MaterialTheme.colorScheme.surface.luminance() <= 0.5f,
): GlassClarity {
    val flow = if (dark) AppSettings.popupGlassClarityLevelDark else AppSettings.popupGlassClarityLevel
    val level by flow.collectAsStateWithLifecycle()
    return GlassClarity(level)
}

/** Blur dan tint popup terpisah; efek lain tetap mengikuti pengaturan app. */
@Composable
fun popupGlassCustom(
    dark: Boolean = MaterialTheme.colorScheme.surface.luminance() <= 0.5f,
): GlassCustom {
    val custom by AppSettings.glassCustom.collectAsStateWithLifecycle()
    val blurFlow = if (dark) AppSettings.popupGlassBlurDark else AppSettings.popupGlassBlur
    val tintFlow = if (dark) AppSettings.popupGlassTintDark else AppSettings.popupGlassTint
    val blur by blurFlow.collectAsStateWithLifecycle()
    val tint by tintFlow.collectAsStateWithLifecycle()
    return custom.copy(blur = blur, tint = tint)
}

/** Tint yang sama dengan permukaan [liquidGlass] milik nav bar, dilebur jadi satu warna. */
@Composable
fun navGlassTint(
    dark: Boolean = MaterialTheme.colorScheme.surface.luminance() <= 0.5f,
): Color {
    val factor = popupGlassClarity(dark).tintAlpha * popupGlassCustom(dark).tint / SURFACE_OPACITY
    return if (dark) {
        GLASS_DARK_BODY.scaleAlpha(factor).compositeOver(
            Color.Black.copy(alpha = (GLASS_DARK_BODY_SHADE * factor).coerceIn(0f, 1f)),
        )
    } else {
        GLASS_LIGHT_BODY.scaleAlpha(factor)
    }
}

private fun Modifier.glassEdgeOutline(
    shape: CornerBasedShape,
    isLightTheme: Boolean,
    intensity: Float,
    illuminated: Boolean,
): Modifier = drawWithContent {
    drawContent()
    val contactWidth = GLASS_CONTACT_WIDTH.toPx()
    if (size.width <= contactWidth || size.height <= contactWidth) return@drawWithContent
    inset(contactWidth / 2f) {
        drawOutline(
            outline = shape.createOutline(size, layoutDirection, this),
            color = Color.Black.copy(alpha = 0.5f),
            style = Stroke(width = contactWidth),
        )
    }
    val ringInset = GLASS_RING_INSET.toPx()
    if (illuminated && intensity > 0f && size.width > ringInset * 2f && size.height > ringInset * 2f) {
        inset(ringInset) {
            drawOutline(
                outline = shape.createOutline(size, layoutDirection, this),
                brush = Brush.verticalGradient(
                    0.00f to Color(0x40FFFFFF).scaleAlpha(intensity),
                    0.14f to Color(0x0DFFFFFF).scaleAlpha(intensity),
                    0.50f to Color(0x0A000000).scaleAlpha(intensity),
                    0.86f to Color(0x0DFFFFFF).scaleAlpha(intensity),
                    1.00f to Color(0x26FFFFFF).scaleAlpha(intensity),
                ),
                style = Stroke(width = GLASS_RING_WIDTH.toPx()),
            )
        }
    }
}

/**
 * The package's iOS 27 rim and outline over a surface that keeps its own fill;
 * the earlier hairline and ring where AGSL is not available (before API 33).
 */
@Composable
private fun Modifier.glassRimOrEdge(
    shape: CornerBasedShape,
    isLightTheme: Boolean,
    rim: Float,
): Modifier =
    if (isRuntimeShaderSupported()) {
        glassRimOverlay(shape, GlassRim.surface(isLightTheme).scaled(rim), isLightTheme)
    } else {
        glassEdgeOutline(shape, isLightTheme, rim, illuminated = true)
    }

/**
 * The hairline along a bar's edge, and what stands in for the glass rim
 * wherever the glass itself is not drawn.
 *
 * A surface filled with the theme's own `surface` colour has no edge of its own
 * against a dark page — it is the same near-black the page is. The glass gets
 * its edge from [Highlight], and this is that edge for everything that does not.
 */
internal val GLASS_EDGE_WIDTH = 0.5.dp
internal val GLASS_EDGE_COLOR = Color.White.copy(alpha = 0.10f)

/**
 * Tepi kaca yang seragam di tema terang dan gelap: garis kontak gelap tipis yang
 * lebih kuat di sisi kiri dan kanan, dan kilau putih di sisi atas dan bawah.
 * Di tema terang garis lebih jelas supaya kaca tetap terbaca di halaman putih.
 */
@Composable
fun Modifier.glassEdge(shape: CornerBasedShape, strength: Float = 1f): Modifier {
    val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val side = 0.45f
    val mid = if (isLight) 0.09f else 0.10f
    val topShine = (if (isLight) 0.60f else 0.32f) * strength
    val bottomShine = (if (isLight) 0.38f else 0.18f) * strength
    return drawWithContent {
        drawContent()
        val contact = 0.5.dp.toPx()
        if (size.width <= contact * 2f || size.height <= contact * 2f) return@drawWithContent
        inset(contact / 2f) {
            drawOutline(
                outline = shape.createOutline(size, layoutDirection, this),
                brush = Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = side),
                    0.28f to Color.Black.copy(alpha = mid),
                    0.72f to Color.Black.copy(alpha = mid),
                    1f to Color.Black.copy(alpha = side),
                ),
                style = Stroke(width = contact),
            )
        }
        val ring = 0.8.dp.toPx()
        if (size.width > ring * 2f && size.height > ring * 2f) {
            inset(ring) {
                drawOutline(
                    outline = shape.createOutline(size, layoutDirection, this),
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = topShine),
                        0.2f to Color.White.copy(alpha = 0.04f),
                        0.8f to Color.White.copy(alpha = 0.04f),
                        1f to Color.White.copy(alpha = bottomShine),
                    ),
                    style = Stroke(width = ring),
                )
            }
        }
    }
}

/**
 * Hairline untuk bar non-glass (navbar, mini player, pil atas).
 * Di tema terang tepi putih tidak terlihat di atas halaman putih, jadi
 * dipakai garis gelap tipis; di tema gelap tetap [GLASS_EDGE_COLOR].
 */
@Composable
internal fun navEdgeColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.Black.copy(alpha = 0.14f)
    } else {
        GLASS_EDGE_COLOR
    }

/**
 * Bayangan lembut di bawah bar non-glass, hanya di tema terang, supaya bar
 * terangkat dari halaman putih seperti Apple Music. Tema gelap: tanpa bayangan.
 */
@Composable
internal fun Modifier.navLightShadow(
    shape: androidx.compose.ui.graphics.Shape,
    elevation: androidx.compose.ui.unit.Dp = 10.dp,
): Modifier =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.20f),
            spotColor = Color.Black.copy(alpha = 0.28f),
        )
    } else {
        this
    }

/**
 * Icon and label colour for content sitting on a glass surface.
 *
 * Glass shows whatever is behind it rather than the theme's surface colour, so
 * the usual onSurface greys have nothing dependable to sit against. Pure black
 * or white off the theme's luminance is the only tint that holds against
 * arbitrary artwork, and it is what Echo's own glass nav bar uses.
 */
@Composable
fun glassContentColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.Black else Color.White

/**
 * Selected-tab indicator colour for a glass surface: white in both themes.
 *
 * In light theme that is the inverse of [glassContentColor], a bright lift
 * behind a dark glyph. In dark theme it is a faint white lift over the bar's
 * dark glass rather than a black scrim pressed into it — the selected tab is
 * raised out of the bar, as on iOS, not sunk.
 */
@Composable
fun glassIndicatorColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.White.copy(alpha = LIGHT_INDICATOR_OPACITY)
    } else {
        Color.White.copy(alpha = DARK_INDICATOR_OPACITY)
    }

/** The selected tab's pill in dark theme, a step whiter than the bar. */
private const val DARK_INDICATOR_OPACITY = 0.30f

/** The selected tab's pill in light theme. */
private const val LIGHT_INDICATOR_OPACITY = 0.65f

/**
 * A lightweight visual match for liquid glass over a stable background.
 *
 * This keeps the same translucent tint, directional highlight and hairline as
 * [liquidGlass], but intentionally performs no backdrop capture, blur, lens
 * refraction or shadow rendering. When Liquid Glass is disabled or unsupported,
 * [fallbackColor] preserves the control's existing filled appearance.
 */
@Composable
fun Modifier.lightweightLiquidGlass(
    shape: CornerBasedShape,
    fallbackColor: Color,
): Modifier {
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val isLightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val custom by AppSettings.glassCustom.collectAsStateWithLifecycle()
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val glassTint = if (isLightTheme) {
        Color.White.copy(alpha = (GLASS_FLAT_LIGHT_ALPHA * custom.tint).coerceIn(0f, 1f))
    } else {
        surfaceHigh
            .copy(alpha = (GLASS_FLAT_DARK_ALPHA * custom.tint).coerceIn(0f, 1f))
            .compositeOver(Color.Black.copy(alpha = GLASS_FLAT_DARK_SHADE))
    }

    return clip(shape)
        .background(
            color = if (useGlass) glassTint else fallbackColor,
            shape = shape,
        )
        .then(
            if (useGlass) {
                Modifier.glassRimOrEdge(shape, isLightTheme, custom.rim).glassEdge(shape)
            } else {
                Modifier.border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
            },
        )
}

/**
 * Just the rim of liquid glass — the directional [Highlight] that catches the
 * light along a glass edge — for a control that keeps its own fill.
 *
 * Over a flat, stable page the blur and lens of [liquidGlass] would sample a
 * single colour and change nothing a reader could see; the rim is the part
 * that reads as glass. No backdrop capture, so it costs a stroke. Nothing at
 * all while Liquid Glass is off or unsupported.
 */
@Composable
fun Modifier.liquidGlassRim(shape: CornerBasedShape, strength: Float = 1f): Modifier {
    if (!LocalLiquidGlassEnabled.current || !isGlassSupported()) return this
    val custom by AppSettings.glassCustom.collectAsStateWithLifecycle()
    val isLightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    return glassRimOrEdge(shape, isLightTheme, custom.rim * strength).glassEdge(shape, strength)
}

/**
 * How much of the app-wide glass rim a popup card keeps. A popup sits on a
 * dimmed player, where the rim a button or bar wears at full strength reads as
 * a bright white outline round the whole card.
 */
const val POPUP_RIM_STRENGTH = 0.45f

/**
 * Kekuatan rim kartu popup menurut tema. Di tema gelap, kilau putih atas dan bawah
 * jauh lebih mencolok di atas player yang redup, jadi dibuat jauh lebih tipis.
 */
@Composable
fun popupRimStrength(): Float =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) POPUP_RIM_STRENGTH else POPUP_RIM_STRENGTH_DARK

/** Kekuatan rim kartu popup dan menu di tema gelap. */
const val POPUP_RIM_STRENGTH_DARK = 0.16f

/**
 * Renders this composable as a liquid glass surface sampling [LocalAppBackdrop]:
 * vibrancy, blur and lens refraction, then a theme-adaptive surface tint (light
 * glass on light theme, dark on dark). Returns the receiver unchanged on devices
 * without RenderEffect support — callers should still gate on [isGlassSupported]
 * to fall back to the regular Haze treatment there.
 *
 * Under "reduce dynamic blur" the surface is filled solid instead, which is what
 * that setting promises everywhere else in the app. It is checked here rather
 * than at each call site so there is one answer to it: [MainActivity] also stops
 * recording the backdrop layer when it is on, and a surface that still tried to
 * sample would be sampling a layer nothing is drawing into.
 *
 * [shape] is restricted to [CornerBasedShape] because the backdrop's lens effect
 * throws for any other shape type.
 */
@Composable
fun Modifier.liquidGlass(
    shape: CornerBasedShape,
    /** Drawn over the glass in place of the theme's default tint, when set. */
    surfaceTint: Color? = null,
    /** False keeps the blur, tint and rim but skips the lens that bends what is behind. */
    refract: Boolean = true,
    /** Sampled in place of [LocalAppBackdrop], for glass over something the page behind is not. */
    source: Backdrop? = null,
    /** Replaces the app-wide glass clarity for this surface only, when set. */
    clarityOverride: GlassClarity? = null,
    /** Replaces the app-wide custom glass values for this surface only, when set. */
    customOverride: GlassCustom? = null,
    /** Replaces the app-wide frosted setting for this surface only, when set. */
    frostedOverride: Boolean? = null,
    /** 1 = tepi bawaan; lebih besar melebarkan lensa tepi, menebalkan rim dan menambah inner glow. */
    edgeDepth: Float = 1f,
): Modifier {
    if (!isGlassSupported()) return this
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val appFrosted by AppSettings.frostedGlass.collectAsStateWithLifecycle()
    val appClarity by AppSettings.glassClarity.collectAsStateWithLifecycle()
    val appCustom by AppSettings.glassCustom.collectAsStateWithLifecycle()
    val frosted = frostedOverride ?: appFrosted
    val clarity = clarityOverride ?: appClarity
    val custom = customOverride ?: appCustom
    if (reduceDynamicBlur) {
        return background(MaterialTheme.colorScheme.surface, shape)
            .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
    }
    val backdrop = source ?: LocalAppBackdrop.current
    val exportedBackdrop = if (source == null) LocalGlassExport.current else null
    val density = LocalDensity.current
    val resolution = (clarity.resolutionScale * custom.quality).coerceIn(0.2f, 1f)
    val blurPx = with(density) { BLUR_RADIUS_DP.dp.toPx() } * resolution * clarity.blurScale * custom.blur
    val edgeBoost = edgeDepth.coerceAtLeast(1f)
    val lensHeightPx = with(density) { (LENS_HEIGHT * LENS_MAX_DP).dp.toPx() } * resolution *
        custom.refractionWidth * edgeBoost
    val lensAmountPx = with(density) { (LENS_AMOUNT * LENS_MAX_DP).dp.toPx() } * resolution *
        clarity.lensScale * custom.refraction * (1f + (edgeBoost - 1f) * 0.5f)
    val rainbowStrength = custom.rainbowStrength(false)
    val isLightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val useLens = !frosted && refract && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val highlightSpec = remember(custom.rim, edgeBoost) {
        val rimWidth = 0.6.dp * (1f + (edgeBoost - 1f) * 0.4f)
        Highlight.Default.copy(
            width = rimWidth,
            blurRadius = rimWidth / 2f,
            alpha = custom.rim,
            style = HighlightStyle.Default(angle = 90f),
        )
    }
    val shadowSpec = remember(custom.shadow, isLightTheme) {
        if (isLightTheme) {
            Shadow(
                radius = 10.dp,
                offset = DpOffset(0.dp, 7.dp),
                color = Color.Black.copy(alpha = (GLASS_LIGHT_SHADOW * custom.shadow).coerceIn(0f, 1f)),
            )
        } else {
            null
        }
    }
    val tintFactor = clarity.tintAlpha * custom.tint / SURFACE_OPACITY
    val baseSaturation = if (isLightTheme) GLASS_LIGHT_SATURATION else GLASS_DARK_SATURATION
    val saturation = (if (frosted) 1.15f else baseSaturation * clarity.saturation / 1.5f) * custom.saturation

    val packageRim = isRuntimeShaderSupported()
    val rimSpec = remember(isLightTheme, custom.rim) { GlassRim.surface(isLightTheme).scaled(custom.rim) }
    val rimBlock: (() -> GlassRim?)? = if (packageRim) remember(rimSpec) { { rimSpec } } else null
    val glass = drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = saturation)
            blur(if (frosted) blurPx * 1.4f else blurPx)
            if (useLens) {
                lens(
                    refractionHeight = lensHeightPx,
                    refractionAmount = lensAmountPx,
                    depthEffect = custom.depth,
                    chromaticAberration = rainbowStrength > 0f,
                    chromaticStrength = rainbowStrength,
                )
            }
        },
        highlight = { if (useLens) highlightSpec else null },
        shadow = { shadowSpec },
        innerShadow = null,
        onDrawSurface = {
            val override = surfaceTint
            if (override != null) {
                drawRect(color = override, size = size)
            } else if (isLightTheme) {
                drawRect(color = GLASS_LIGHT_BODY.scaleAlpha(tintFactor), size = size)
            } else {
                drawRect(color = Color.Black.copy(alpha = (GLASS_DARK_BODY_SHADE * tintFactor).coerceIn(0f, 1f)), size = size)
                drawRect(color = GLASS_DARK_BODY.scaleAlpha(tintFactor), size = size)
            }
        },
        exportedBackdrop = exportedBackdrop,
        backdropScale = resolution,
        rim = rimBlock,
    )
    return if (packageRim) glass.glassEdge(shape) else glass.glassEdgeOutline(shape, isLightTheme, custom.rim, illuminated = !useLens)
}
