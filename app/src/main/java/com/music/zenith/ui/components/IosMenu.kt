package com.music.zenith.ui.components

import android.provider.Settings
import com.music.zenith.ui.player.PlayerBackHandler
import com.music.zenith.ui.utils.containSheetGestures
import com.music.zenith.ui.components.backdrop.Backdrop
import com.music.zenith.ui.components.backdrop.drawBackdrop
import com.music.zenith.ui.components.backdrop.effects.blur
import com.music.zenith.ui.components.backdrop.effects.colorControls
import com.music.zenith.ui.components.backdrop.effects.lens
import com.music.zenith.ui.components.backdrop.highlight.Highlight
import com.music.zenith.ui.components.backdrop.highlight.HighlightStyle
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.data.settings.GlassBarMetrics
import com.music.zenith.ui.components.backdrop.backdrops.SnapshotBackdrop
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * The colours of an iOS-style menu panel: a charcoal or frost slab with its
 * own label greys, rather than the theme's surface roles — the panel floats
 * over artwork as often as over a page, and the theme's containers were tuned
 * for neither.
 */
@Immutable
data class IosMenuColors(
    val dark: Boolean,
    val fill: Color,
    val rim: Color,
    val label: Color,
    val secondaryLabel: Color,
    val separator: Color,
    /** The rounded fill under the row a finger is on. */
    val pressed: Color,
)

private val DarkMenu = IosMenuColors(
    dark = true,
    fill = Color(0xFF1C1C1E),
    rim = Color.White.copy(alpha = 0.10f),
    label = Color.White,
    secondaryLabel = Color.White.copy(alpha = 0.70f),
    separator = Color.White.copy(alpha = 0.10f),
    pressed = Color.White.copy(alpha = 0.10f),
)

private val LightMenu = IosMenuColors(
    dark = false,
    fill = Color(0xFFF6F6F7),
    rim = Color.Black.copy(alpha = 0.06f),
    label = Color.Black,
    secondaryLabel = Color.Black.copy(alpha = 0.55f),
    separator = Color.Black.copy(alpha = 0.09f),
    pressed = Color.Black.copy(alpha = 0.07f),
)

/** The panel colours for the theme in force. */
@Composable
fun iosMenuColors(): IosMenuColors =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DarkMenu else LightMenu

/** The panel's silhouette: a large, continuously curved corner. */
val IosMenuShape: Shape = RoundedCornerShape(30.dp).continuous()

/** [IosMenuShape]'s plain rounded-rect twin, for a shadow drawn while it scales. */
private val IosMenuShadowShape: Shape = RoundedCornerShape(30.dp)

/** Wide enough for "Remove from listening history" on one line or two. */
val IosMenuWidth = 256.dp

/**
 * Shadow, slab and rim — the menu's material, without its contents.
 *
 * [translucent] lets what is behind show through the slab, as iOS menus do.
 * Something behind has to be blurred for that to read as frost rather than as
 * a page seen through tinted glass, so it is only translucent when it can blur
 * what is under it, under the slab only and for as long as the panel is up:
 * [backdrop] — the player recorded live, blurred with the page's hue drawn up —
 * or else [hazeState], the page's own haze, which every page is a source of.
 *
 * "Reduce dynamic blur" turns the frost off and the slab opaque: an unblurred
 * page seen through it is exactly what the frost was there to prevent.
 */
@Composable
fun Modifier.iosMenuPanel(
    colors: IosMenuColors = iosMenuColors(),
    translucent: Boolean = false,
    backdrop: Backdrop? = null,
    hazeState: HazeState? = null,
    /** Paints the slab in this instead, as the held-item menu does to match its item's plate. */
    fillOverride: Color? = null,
    rimOverride: Color? = null,
    /** False where the caller casts [iosMenuShadow] itself, apart from the panel. */
    castsShadow: Boolean = true,
    /** Opasitas slab di atas frost (0..1); null memakai bawaan menu. */
    frostAlpha: Float? = null,
    /** Menambah rim Liquid Glass app di tepi panel. */
    glassRim: Boolean = true,
    /** Tint abu-abu netral ala Apple Music (hanya tema gelap dan saat frost aktif). */
    neutralTint: Boolean = false,
    /** Tint netral versi gelap pekat untuk tema aplikasi gelap (abu terang dipakai di tema terang). */
    darkNeutral: Boolean = false,
): Modifier {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    // Backdrop kaca hanya direkam saat Liquid Glass aktif. Saat mati, popup memakai
    // frost datar ala navbar non-glass (Haze + hairline), bukan kaca refraksi.
    val glassOn = LocalLiquidGlassEnabled.current && isGlassSupported()
    val blurs = translucent && !reduceDynamicBlur
    // A page snapshot draws nothing until its still has landed, which on a
    // busy page can take longer than the menu waits. Over it the slab alone
    // is 20% see-through and the page shows crisp through it, so the page's
    // live haze (or the opaque slab) stands in until the still is in.
    val stillMissing = backdrop is SnapshotBackdrop && !backdrop.hasStill
    val backdropFrost = glassOn && blurs && backdrop != null && !stillMissing
    val hazeFrost = blurs && !backdropFrost && hazeState != null
    // Tint netral: pelat abu terang semi-transparan di atas frost yang saturasinya
    // diturunkan. Tanpa frost (blur dikurangi / still belum ada) slab tetap charcoal.
    val grayTint = glassOn && neutralTint && fillOverride == null && (backdropFrost || hazeFrost)
    val frostFill = if (grayTint) {
        if (darkNeutral) NeutralDarkGlassFill else NeutralGlassFill
    } else {
        colors.fill
    }
    val navTint = navGlassTint(colors.dark)
    val fill = fillOverride ?: if (glassOn && (backdropFrost || hazeFrost)) {
        navTint
    } else if (backdropFrost || hazeFrost) {
        frostFill.copy(
            alpha = if (!glassOn) FLAT_MENU_FROST_ALPHA else frostAlpha ?: if (grayTint) {
                if (darkNeutral) 0.55f else 0.50f
            } else if (colors.dark) {
                0.80f
            } else {
                0.72f
            },
        )
    } else {
        colors.fill
    }
    val shadowed = if (castsShadow) iosMenuShadow() else this
    val surface = if (hazeFrost) {
        val style = remember(colors, fill) {
            menuFrost(if (glassOn && fillOverride == null) fill else frostFill, alpha = fill.alpha)
        }
        shadowed.clip(IosMenuShape).optimizedHazeEffect(state = hazeState, style = style)
    } else if (backdropFrost) {
        // Resep kaca yang sama persis dengan nav bar, termasuk slider glass app.
        liquidGlass(
            shape = RoundedCornerShape(30.dp),
            source = backdrop,
            clarityOverride = popupGlassClarity(),
            customOverride = popupGlassCustom(),
            edgeDepth = GlassBarMetrics.layout.edgeDepth,
        )
    } else {
        shadowed.clip(IosMenuShape).background(fill)
    }
    // Half strength in light theme so the dark text stays readable.
    val clipped = surface.clip(IosMenuShape).popupShade(if (colors.dark) 1f else 0.5f)
    // liquidGlass sudah membawa rim sendiri; rim dan border tambahan membuatnya beda.
    if (backdropFrost) return clipped
    val rimmed = if (glassRim && glassOn) {
        clipped.liquidGlassRim(
            RoundedCornerShape(30.dp).continuous(),
            strength = if (colors.dark) POPUP_RIM_STRENGTH_DARK else 1f,
        )
    } else {
        clipped
    }
    return rimmed.border(0.5.dp, rimOverride ?: if (glassOn) colors.rim else navEdgeColor(), IosMenuShape)
}

/** The shadow the menu panel casts. */
fun Modifier.iosMenuShadow(shape: Shape = IosMenuShape): Modifier = shadow(
    elevation = 24.dp,
    shape = shape,
    ambientColor = Color.Black.copy(alpha = 0.30f),
    spotColor = Color.Black.copy(alpha = 0.30f),
)

/**
 * The menu panel's frost drawn from a recorded [backdrop], in [shape] under
 * [fill] — the panel's own, and the player's drawers' and popups', so the two
 * are one material (see [com.music.zenith.ui.player.PlayerFrost]).
 */
fun Modifier.menuBackdropFrost(
    backdrop: Backdrop,
    shape: Shape,
    fill: Color,
    saturation: Float = 1.8f,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        // iOS menus carry the page's hue through more strongly than the page
        // has it.
        colorControls(saturation = saturation)
        blur(MENU_BLUR.toPx() * MENU_BACKDROP_SCALE)
    },
    highlight = null,
    shadow = null,
    onDrawSurface = { drawRect(fill) },
    // Sampled small: the blur hides the upscale, and the effect then runs over
    // a fraction of the pixels.
    backdropScale = MENU_BACKDROP_SCALE,
)

private val MENU_BLUR = 24.dp

/** Abu-abu netral untuk tint menu ala Apple Music: pelat terang semi-transparan di atas frost. */
private val NeutralGlassFill = Color(0xFF8E8E93)

/** Versi sedikit lebih gelap dari tint netral terang, dipakai saat tema aplikasi gelap. */
private val NeutralDarkGlassFill = Color(0xFF5C5C61)

/** Saturasi frost untuk tint netral: warna sampul tidak lagi menjadikan menu cokelat atau biru. */
private const val NEUTRAL_GLASS_SATURATION = 0.4f
private const val MENU_BACKDROP_SCALE = 0.25f

/** Resolusi sampling kaca refraksi: lebih tajam dari frost menu supaya tepi lensa terbaca. */
private const val REFRACT_BACKDROP_SCALE = 0.5f

/**
 * Kaca refraksi bernilai tetap ala popup Apple Music: abu netral, blur sedang,
 * tepi membias latar, dan rim terang di atas. Sengaja TIDAK membaca pengaturan
 * glass app (glassCustom, glassClarity, frostedGlass), jadi tampilannya sama
 * berapa pun slider-nya. Lensa hanya aktif di API 33+; di bawah itu tinggal frost.
 */
fun Modifier.refractiveMenuGlass(
    backdrop: Backdrop,
    shape: CornerBasedShape,
    dark: Boolean,
    /** Warna slab; null memakai abu netral bawaan. */
    fillOverride: Color? = null,
): Modifier {
    val fill = fillOverride ?: (if (dark) NeutralDarkGlassFill else NeutralGlassFill)
        .copy(alpha = if (dark) 0.50f else 0.42f)
    val lensOk = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
    val rim = Highlight.Default.copy(
        width = 0.6.dp,
        blurRadius = 0.3.dp,
        alpha = 0.7f,
        style = HighlightStyle.Default(angle = 90f),
    )
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = 0.6f)
            blur(16.dp.toPx() * REFRACT_BACKDROP_SCALE)
            if (lensOk) {
                lens(
                    refractionHeight = 16.dp.toPx() * REFRACT_BACKDROP_SCALE,
                    refractionAmount = 24.dp.toPx() * REFRACT_BACKDROP_SCALE,
                    depthEffect = true,
                    chromaticAberration = false,
                )
            }
        },
        highlight = { if (lensOk) rim else null },
        shadow = null,
        onDrawSurface = { drawRect(fill) },
        backdropScale = REFRACT_BACKDROP_SCALE,
    )
}

/** The longest a menu waits for its frost's still before growing without it. */
private const val STILL_WAIT_MS = 150L

/** Pekat slab menu di atas frost Haze saat Liquid Glass mati, supaya isi halaman tidak tembus tajam. */
private const val FLAT_MENU_FROST_ALPHA = 0.90f

/** Where [IosMenuPopover] settles relative to the button that opened it. */
enum class IosMenuPlacement {
    /** Trailing edge on the anchor's, docked to the bottom or hung down from the top. */
    Auto,

    /** Leading edge on the anchor's, sitting just above it. */
    AboveStart,

    /** Leading edge on the anchor's, hanging just below it. */
    BelowStart,

    /** Trailing edge on the anchor's, hanging just below it. */
    BelowEnd,
}

/** The break between groups: a hairline inset from the panel's edges, with air either side. */
@Composable
fun IosMenuSeparator(colors: IosMenuColors = iosMenuColors()) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(17.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.separator),
        )
    }
}

/** The tiles across the top of a menu: the actions reached for most, side by side. */
@Composable
fun IosMenuQuickActions(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** One tile of [IosMenuQuickActions]: the glyph over a short label. */
@Composable
fun RowScope.IosMenuQuickAction(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = iosMenuColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val color = if (enabled) colors.label else colors.secondaryLabel
    val touch = LocalIosMenuTouch.current
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .iosMenuTouchTarget(enabled, 16.dp, onClick)
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed && touch == null) colors.pressed else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: color,
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One line of an iOS-style menu: the glyph leading in a fixed column, so the
 * labels line up whether a row has one or not, then the label with an
 * optional dimmer line under it, and an optional value at the far end.
 *
 * Pressing paints a rounded fill under the row rather than a ripple, the way
 * the panel's own platform does it.
 */
@Composable
fun IosMenuRow(
    label: String,
    icon: ImageVector?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    iconTint: Color? = null,
    labelColor: Color? = null,
    valueColor: Color? = null,
    enabled: Boolean = true,
    /** Baris lebih rapat (tinggi minimum 36dp) untuk menu pendek. */
    compact: Boolean = false,
    /** Lebih rapat lagi dari [compact] (tinggi minimum 32dp). */
    dense: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = iosMenuColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha = if (enabled) 1f else 0.4f
    val foreground = labelColor ?: colors.label
    val touch = LocalIosMenuTouch.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .iosMenuTouchTarget(enabled, 14.dp, onClick)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed && touch == null) colors.pressed else Color.Transparent)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .heightIn(min = if (dense) 30.dp else if (compact) 36.dp else 44.dp)
            .padding(
                start = 12.dp,
                end = 14.dp,
                top = if (dense) 3.dp else if (compact) 7.dp else 11.dp,
                bottom = if (dense) 3.dp else if (compact) 7.dp else 11.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = (iconTint ?: foreground).copy(alpha = alpha),
                    modifier = Modifier.size(if (dense) 20.dp else 21.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                color = foreground.copy(alpha = alpha),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = if (dense) 16.sp else 17.sp,
                    lineHeight = if (dense) 20.sp else 21.sp,
                    letterSpacing = (-0.3).sp,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (description != null) {
                Text(
                    text = description,
                    color = colors.secondaryLabel.copy(alpha = colors.secondaryLabel.alpha * alpha),
                    fontSize = if (dense) 13.sp else 14.sp,
                    lineHeight = if (dense) 16.sp else 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                color = (valueColor ?: colors.secondaryLabel).copy(alpha = alpha),
                fontSize = 15.sp,
                maxLines = 1,
            )
        }
        trailing?.invoke()
    }
}

/**
 * A menu hung off a button rather than lifted out of a list — every ⋮ and ⋯ in
 * the app opens its menu this way. The iOS panel lines its trailing edge up
 * with [anchor]'s and grows out of the corner nearest the button: for one in
 * the lower half of the screen, as the player's ⋯ is, it settles at the bottom
 * and grows from its bottom corner; for one higher up, a row's ⋮ near the top
 * of a list, it hangs down from the button's top and grows from its top
 * corner. With no anchor it takes the bottom end.
 *
 * Drawn in place, over whatever it is composed on top of — the player puts it
 * inside its own sheet, so [backdrop], the player recorded live, can be
 * blurred under the panel; over a page, [hazeState] is the page's haze and
 * does the same (see [iosMenuPanel]). Both of the app's accessibility
 * switches hold: "Reduce animation" (or the system's animator scale at zero)
 * makes the growth a short fade, and "Reduce dynamic blur" an opaque slab.
 *
 * [item] is non-null while the menu is wanted. The last one is kept so the
 * panel can play its way out after the caller has already let go of it, the
 * same arrangement [HeldContextMenu] uses.
 */
@Composable
fun <T : Any> IosMenuPopover(
    item: T?,
    anchor: Rect?,
    onDismiss: () -> Unit,
    backdrop: Backdrop? = null,
    hazeState: HazeState? = null,
    placement: IosMenuPlacement = IosMenuPlacement.Auto,
    dimBackground: Boolean = true,
    glassRim: Boolean = true,
    frostAlpha: Float? = null,
    neutralTint: Boolean = true,
    startOffset: Dp = 0.dp,
    morphAlphaRamp: Float? = null,
    compact: Boolean = false,
    /** Lebar panel; menu kecil seperti popup artis memakai nilai lebih sempit. */
    menuWidth: Dp = IosMenuWidth,
    /** True saat menutup karena sebuah baris dipilih: panel hilang seketika, tanpa animasi menyusut. */
    instantClose: Boolean = false,
    content: @Composable (T) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // Tint netral ala Apple Music: kaca abu-abu, dan saat tema aplikasi terang
    // teks serta ikon menu berwarna hitam.
    if (neutralTint && scheme.background.luminance() >= 0.5f) {
        MaterialTheme(
            colorScheme = scheme.copy(
                background = Color.White,
                onBackground = Color.Black,
                surface = Color(0xFFF6F6F7),
                onSurface = Color.Black,
                surfaceVariant = Color(0xFFE5E5EA),
                onSurfaceVariant = Color.Black.copy(alpha = 0.55f),
            ),
        ) {
            IosMenuPopoverImpl(
                item = item,
                anchor = anchor,
                onDismiss = onDismiss,
                backdrop = backdrop,
                hazeState = hazeState,
                placement = placement,
                dimBackground = dimBackground,
                glassRim = glassRim,
                frostAlpha = frostAlpha,
                neutralTint = neutralTint,
                startOffset = startOffset,
                morphAlphaRamp = morphAlphaRamp,
                compact = compact,
                menuWidth = menuWidth,
                instantClose = instantClose,
                content = content,
            )
        }
    } else {
        IosMenuPopoverImpl(
            item = item,
            darkNeutral = true,
            anchor = anchor,
            onDismiss = onDismiss,
            backdrop = backdrop,
            hazeState = hazeState,
            placement = placement,
            dimBackground = dimBackground,
            glassRim = glassRim,
            frostAlpha = frostAlpha,
            neutralTint = neutralTint,
            startOffset = startOffset,
            morphAlphaRamp = morphAlphaRamp,
            compact = compact,
            menuWidth = menuWidth,
            instantClose = instantClose,
            content = content,
        )
    }
}

@Composable
private fun <T : Any> IosMenuPopoverImpl(
    item: T?,
    anchor: Rect?,
    onDismiss: () -> Unit,
    backdrop: Backdrop? = null,
    hazeState: HazeState? = null,
    placement: IosMenuPlacement = IosMenuPlacement.Auto,
    dimBackground: Boolean = true,
    /** Menambah rim Liquid Glass app di tepi panel. */
    glassRim: Boolean = true,
    frostAlpha: Float? = null,
    /** Tint abu-abu netral ala Apple Music, bukan tint warna sampul. */
    neutralTint: Boolean = false,
    /** True bila tema aplikasi gelap: kaca netral dibuat lebih gelap dan pekat. */
    darkNeutral: Boolean = false,
    /** Shifts an [IosMenuPlacement.AboveStart] panel sideways from the anchor's leading edge; negative is left. */
    startOffset: Dp = 0.dp,
    /** Kecepatan fade-in panel saat morph; null memakai bawaan. Makin kecil makin halus dari tombol. */
    morphAlphaRamp: Float? = null,
    /** Panel lebih pendek: padding atas-bawah panel dikurangi. */
    compact: Boolean = false,
    /** Lebar panel. */
    menuWidth: Dp = IosMenuWidth,
    instantClose: Boolean = false,
    content: @Composable (T) -> Unit,
) {
    var last by remember { mutableStateOf<Pair<T, Rect?>?>(null) }
    val requested = item?.let { it to anchor }
    if (requested != null && requested.first != last?.first) {
        SideEffect { last = requested }
    }
    val shown = requested ?: last ?: return
    val (menuItem, menuAnchor) = shown
    val open = item != null
    // Tombol ⋮ atau ⋯ yang membuka panel menyingkir selama panel terbuka (lihat [menuAnchor]).
    DisposableEffect(open, menuAnchor) {
        if (open) MenuAnchor.hideTriggerAt(menuAnchor)
        onDispose { MenuAnchor.showTriggerAt(menuAnchor) }
    }

    val context = LocalContext.current
    val glassOn = LocalLiquidGlassEnabled.current && isGlassSupported()
    val appReduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val systemAnimationsOff = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val reduceMotion = appReduceAnimation || systemAnimationsOff

    val progress = remember { Animatable(0f) }
    // The same window morph the alerts use: the panel grows out of the ⋮ or ⋯
    // that opened it and folds back into it.
    val morphSpec = remember(morphAlphaRamp) {
        if (morphAlphaRamp == null) MacOSPopupSpec() else MacOSPopupSpec(alphaRamp = morphAlphaRamp)
    }
    LaunchedEffect(open) {
        if (open) {
            // The opening frame is the heaviest the menu has: every row
            // composed and measured, the player pausing its canvas, and the
            // still the frost blurs taken and read back. Grown from that frame,
            // the spring — which runs on the clock — jumps across it. So the
            // panel waits, unseen, for that frame and the still to be done;
            // not when it is coming back from part-way out. Only a still
            // the panel will frost with is waited for: with no glass, or the
            // blur reduced, none is taken.
            if (progress.value == 0f) {
                withFrameNanos { }
                withFrameNanos { }
                (backdrop as? SnapshotBackdrop)?.takeIf {
                    glassOn && !AppSettings.reduceDynamicBlur.value
                }?.let { still ->
                    withTimeoutOrNull(STILL_WAIT_MS) { snapshotFlow { still.hasStill }.first { it } }
                }
            }
            progress.animateTo(
                1f,
                if (reduceMotion) {
                    tween(durationMillis = 120, easing = LinearEasing)
                } else {
                    morphSpec.openSpring
                },
            )
        } else {
            if (instantClose) {
                progress.snapTo(0f)
            } else if (reduceMotion) {
                progress.animateTo(0f, tween(durationMillis = 100, easing = FastOutSlowInEasing))
            } else {
                progress.animateTo(0f, morphSpec.closeSpring)
            }
            last = null
        }
    }

    // Not a plain BackHandler: inside the player's sheet that loses to the
    // sheet's own dismiss, and back would take the player down under the menu.
    PlayerBackHandler(enabled = open, onBack = onDismiss)

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scrim = Color.Black.copy(alpha = if (dark) 0.30f else 0.14f)
    val touch = rememberIosMenuTouch(reduceMotion)
    val pressedColor = iosMenuColors().pressed
    val insets = WindowInsets.safeDrawing
    var overlayOffset by remember { mutableStateOf(Offset.Zero) }

    Layout(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayOffset = it.positionInWindow() }
            // Nothing under the menu moves while it is up: a drag that the
            // rows didn't take would otherwise reach the sheet the player is
            // in and pull the whole player down. Taps still go through.
            .containSheetGestures(),
        content = {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                    .background(if (dimBackground) scrim else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = open,
                        onClick = onDismiss,
                    ),
            )
            // The panel's shadow, cast by a plate of its own behind it: the
            // panel is drawn into a layer of its own size (see the placement
            // below), which would cut a shadow of its own off at its edges.
            // Cast from a plain rounded rect: a shadow that size is a blur
            // deep enough that the continuous corner can't be told from it,
            // and the GPU draws a rounded rect's straight off, where a path's
            // is a mask the size of the panel rasterized on the CPU — again
            // at each new scale, every frame of the growth.
            Box(Modifier.iosMenuShadow(IosMenuShadowShape))
            Box(
                Modifier
                    // Taps between rows land on the panel, not the scrim under it.
                    .pointerInput(Unit) {}
                    .iosMenuPanel(
                        translucent = true,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        castsShadow = false,
                        frostAlpha = frostAlpha,
                        glassRim = glassRim,
                        neutralTint = neutralTint,
                        darkNeutral = darkNeutral,
                    )
                    .touchGlow(),
                propagateMinConstraints = true,
            ) {
                // The rows in a layer of their own. The frost under them is
                // drawn again on every frame of the growth — it holds the
                // still in place while the panel scales over it — and drawn
                // in the same layer, every label and glyph went with it, each
                // frame at a new scale: rasterized again and uploaded again on
                // the render thread. Apart, they are drawn once, full size,
                // and only scaled.
                Column(
                    Modifier
                        // A row that changes height once its data arrives (a loading
                        // row gaining its second line, a row dropping out) eases the
                        // panel to its new size instead of snapping it.
                        .animateContentSize(
                            animationSpec = if (reduceMotion) {
                                tween(durationMillis = 0)
                            } else {
                                spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                )
                            },
                        )
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            // The rows fade in once the panel has grown, and out before it folds.
                            if (!reduceMotion) {
                                val span = (morphSpec.contentFadeEnd - morphSpec.contentFadeStart).coerceAtLeast(0.01f)
                                alpha = ((progress.value - morphSpec.contentFadeStart) / span).coerceIn(0f, 1f)
                            }
                        }
                        .iosMenuTouchHost(touch, pressedColor)
                        .padding(vertical = if (compact) 5.dp else 8.dp),
                ) {
                    IosMenuScrollEnvironment(touch) {
                        CompositionLocalProvider(LocalMenuBackdrop provides backdrop) {
                            content(menuItem)
                        }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val margin = 14.dp.roundToPx()
        val top = insets.getTop(this) + 8.dp.roundToPx()
        val bottom = height - insets.getBottom(this) - 12.dp.roundToPx()

        val scrimPlaceable = measurables[0].measure(Constraints.fixed(width, height))
        val panelWidth = menuWidth.roundToPx().coerceAtMost(width - margin * 2)
        val panel = measurables[2].measure(
            Constraints(minWidth = panelWidth, maxWidth = panelWidth, maxHeight = (bottom - top).coerceAtLeast(0)),
        )
        val shadowPlate = measurables[1].measure(Constraints.fixed(panel.width, panel.height))
        val anchorBounds = menuAnchor?.translate(-overlayOffset)
        val above = placement == IosMenuPlacement.AboveStart && anchorBounds != null
        val below = (placement == IosMenuPlacement.BelowStart || placement == IosMenuPlacement.BelowEnd) &&
            anchorBounds != null
        val right = anchorBounds?.right?.roundToInt() ?: (width - margin)
        val startX = when {
            above && anchorBounds != null -> anchorBounds.left.roundToInt() + startOffset.roundToPx()
            below && placement == IosMenuPlacement.BelowStart -> anchorBounds!!.left.roundToInt()
            else -> right - panel.width
        }
        // Menu di atas tombol (AboveStart): batas kiri dihitung di ruang window, bukan
        // di ruang overlay. Overlay yang sudah mepet tombol membuat margin 14dp
        // mendorong menu ke kanan dari tepi kiri tombol.
        val minX = if (above || below) margin - overlayOffset.x.roundToInt() else margin
        val panelX = startX
            .coerceIn(minX, (width - margin - panel.width).coerceAtLeast(minX))
        val lowest = (bottom - panel.height).coerceAtLeast(top)
        val hangsDown = !above && !below && anchorBounds != null && anchorBounds.center.y < height / 2f
        val panelY = when {
            above && anchorBounds != null ->
                (anchorBounds.top.roundToInt() - 10.dp.roundToPx() - panel.height).coerceIn(top, lowest)
            below -> (anchorBounds!!.bottom.roundToInt() + 10.dp.roundToPx()).coerceIn(top, lowest)
            hangsDown -> anchorBounds!!.top.roundToInt().coerceIn(top, lowest)
            else -> lowest
        }

        val cardRect = Rect(
            panelX.toFloat(),
            panelY.toFloat(),
            (panelX + panel.width).toFloat(),
            (panelY + panel.height).toFloat(),
        )
        // With no button to grow from, the panel grows out of its own corner.
        val originRect = anchorBounds ?: Rect(
            cardRect.right - 44.dp.toPx(),
            cardRect.bottom - 44.dp.toPx(),
            cardRect.right,
            cardRect.bottom,
        )
        val growth: GraphicsLayerScope.(Boolean) -> Unit = { clipToMorph ->
            val p = progress.value
            if (reduceMotion) {
                alpha = (p * 2.5f).coerceIn(0f, 1f)
            } else {
                applyMacOSMorph(morphSpec, p, originRect, cardRect, 30.dp.toPx(), clipToMorph)
                applyIosMenuJelly(touch, 1f, 0.5f, 0.5f)
            }
        }
        layout(width, height) {
            scrimPlaceable.place(0, 0)
            shadowPlate.placeWithLayer(panelX, panelY) { growth(false) }
            panel.placeWithLayer(panelX, panelY) {
                growth(true)
                // Drawn full size into a layer of its own, and only that
                // picture scaled. Scaled as it was drawn, the panel's
                // continuous corners — a path, not a rounded rect — were
                // rasterized again on the CPU for its clips and rim at every
                // new scale, and uploaded again, frame after frame of the
                // growth. At one size the masks are made once and kept.
                compositingStrategy = CompositingStrategy.Offscreen
            }
        }
    }
}
