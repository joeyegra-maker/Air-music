package com.music.zenith.ui.replay

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.music.zenith.ui.components.IosMenuColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import coil3.compose.AsyncImage
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.R
import com.music.zenith.data.stats.ReplayPeriod
import com.music.zenith.ui.components.IosMenuScrollEnvironment
import com.music.zenith.ui.components.PAGE_GUTTER
import com.music.zenith.ui.components.backdrop.Backdrop
import com.music.zenith.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.zenith.ui.components.iosMenuColors
import com.music.zenith.ui.components.iosMenuJelly
import com.music.zenith.ui.components.iosMenuTouchHost
import com.music.zenith.ui.components.isGlassSupported
import com.music.zenith.ui.components.LocalLiquidGlassEnabled
import com.music.zenith.ui.components.liquidGlassRim
import com.music.zenith.ui.components.menuBackdropFrost
import com.music.zenith.ui.components.rememberJellyMenuTouch
import com.music.zenith.ui.components.touchGlow
import com.music.zenith.ui.icons.SfIcons
import kotlin.math.roundToInt

/** The period pill's height, also the room the heading keeps free for it. */
internal val PERIOD_PILL_HEIGHT = 34.dp

private val PERIOD_MENU_WIDTH = 184.dp
private val ESTIMATED_LIST_HEIGHT = 192.dp

/** Waktu popup menutup sebelum periode yang dipilih diterapkan. */
private const val CLOSE_SETTLE_MS = 280L

/**
 * Where the period pill sits, and whether its menu is open.
 *
 * The pill is drawn by [ReplayPeriodOverlay] over the list rather than inside
 * it, so growing into a menu never pushes the cards below around. The heading
 * only keeps a blank slot and reports where that slot is.
 */
@Stable
internal class ReplayPeriodMenuState {
    var open by mutableStateOf(false)
    var restY by mutableFloatStateOf(-1f)
    var rootY by mutableFloatStateOf(0f)

    /** Tinggi item daftar yang pernah terukur, untuk menghitung jarak scroll total. */
    val itemSizes = mutableMapOf<Int, Int>()
}

internal fun Modifier.replayMenuRoot(menu: ReplayPeriodMenuState): Modifier =
    onGloballyPositioned { menu.rootY = it.positionInRoot().y }

internal fun Modifier.replayPeriodAnchor(
    menu: ReplayPeriodMenuState,
    listState: LazyListState,
): Modifier = onGloballyPositioned {
    if (listState.firstVisibleItemIndex == 0) {
        menu.restY = it.positionInRoot().y + listState.firstVisibleItemScrollOffset
    }
}

/** The page's period menu, its scrim and its position, drawn over the list. */
@Composable
internal fun BoxScope.ReplayPeriodOverlay(
    menu: ReplayPeriodMenuState,
    listState: LazyListState,
    selected: ReplayPeriod,
    selectedYear: Int,
    years: List<Int>,
    onSelect: (ReplayPeriod) -> Unit,
    onSelectYear: (Int) -> Unit,
    backdrop: Backdrop?,
    glassSource: Backdrop?,
    onMenuOpenChange: (Boolean) -> Unit,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val scrolling = listState.isScrollInProgress
    LaunchedEffect(scrolling) { if (scrolling) menu.open = false }
    LaunchedEffect(menu.open) { onMenuOpenChange(menu.open) }
    DisposableEffect(Unit) { onDispose { onMenuOpenChange(false) } }
    if (menu.open) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { menu.open = false } },
        )
    }
    if (menu.restY >= 0f) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(end = PAGE_GUTTER + 4.dp)
                .offset {
                    // Jarak scroll total dari atas halaman, supaya pill terus naik
                    // bersama heading sampai keluar layar, tidak hilang mendadak.
                    listState.layoutInfo.visibleItemsInfo.forEach { menu.itemSizes[it.index] = it.size }
                    var scrolled = listState.firstVisibleItemScrollOffset
                    for (index in 0 until listState.firstVisibleItemIndex) {
                        scrolled += menu.itemSizes[index] ?: 10_000
                    }
                    IntOffset(0, (menu.restY - menu.rootY - scrolled).roundToInt())
                },
        ) {
            ReplayPeriodDropdown(
                selected = selected,
                selectedYear = selectedYear,
                years = years,
                expanded = menu.open,
                onExpandedChange = { menu.open = it },
                // Popup menutup dulu, baru periode berganti: label dan isi halaman yang
                // berubah di tengah animasi tutup membuat lebar popup melompat dan patah-patah.
                onPick = {
                    menu.open = false
                    scope.launch {
                        kotlinx.coroutines.delay(CLOSE_SETTLE_MS)
                        onSelect(it)
                    }
                },
                onPickYear = {
                    menu.open = false
                    scope.launch {
                        kotlinx.coroutines.delay(CLOSE_SETTLE_MS)
                        onSelectYear(it)
                    }
                },
                backdrop = backdrop,
                glassSource = glassSource,
            )
        }
    }
}

/**
 * The period picker as ONE glass box, as on the Charts page: the capsule widens
 * and drops down into the list of periods, and folds back on close.
 */
@Composable
internal fun ReplayPeriodDropdown(
    selected: ReplayPeriod,
    selectedYear: Int,
    years: List<Int>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onPick: (ReplayPeriod) -> Unit,
    onPickYear: (Int) -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    /** Latar halaman yang dibiaskan pill saat tertutup. */
    glassSource: Backdrop? = null,
) {
    val context = LocalContext.current
    val colors = iosMenuColors()
    val dark = colors.dark
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val still = backdrop as? SnapshotBackdrop
    // Tertutup, hanya latar halaman yang ada di bawah pill, jadi sumber latar yang
    // ringan cukup. Selama menu terbuka dan menutup, foto halaman dipakai supaya
    // teks di bawahnya ikut dibiaskan. Materialnya sama di kedua keadaan.
    val frostSource: Backdrop? = if (still != null && still.hasStill) backdrop else glassSource ?: backdrop
    val frost = frostSource != null && !reduceDynamicBlur && isGlassSupported() &&
        (frostSource !== backdrop || still == null || still.hasStill)
    val density = LocalDensity.current
    val progress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
        label = "replayPeriodDropdown",
    )
    val p = progress.coerceIn(0f, 1f)
    BackHandler(enabled = expanded) { onExpandedChange(false) }
    val touch = rememberJellyMenuTouch()
    val useGlass = glassSource != null && LocalLiquidGlassEnabled.current &&
        isGlassSupported() && !reduceDynamicBlur


    val currentYear = java.time.LocalDate.now().year
    val label = if (selected == ReplayPeriod.THIS_YEAR || selected == ReplayPeriod.THIS_MONTH) {
        if (selectedYear == currentYear) context.getString(R.string.this_year) else selectedYear.toString()
    } else {
        selected.localizedChip(context)
    }
    // Lebar pill tertutup dihitung dari teks labelnya, bukan diukur dari layout yang
    // sedang bergerak. Dulu label yang berganti saat popup menutup memicu pengukuran
    // ulang di tengah animasi, dan popup sempat melebar menutupi judul "Replay".
    val measurer = rememberTextMeasurer()
    val labelStyle = remember {
        TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    }
    val labelWidth = with(density) {
        measurer.measure(label, labelStyle, maxLines = 1).size.width.toDp()
    }
    val collapsedWidth by animateDpAsState(
        targetValue = labelWidth + 54.dp,
        animationSpec = tween(durationMillis = 220),
        label = "replayPillWidth",
    )
    var listHeight by remember { mutableStateOf(ESTIMATED_LIST_HEIGHT) }
    val shape = remember { RoundedCornerShape(24.dp) }
    val slab = if (frost) com.music.zenith.ui.components.navGlassTint(colors.dark) else colors.fill
    // Netral, bukan ungu: warna latar di belakang pill yang menentukan rona tombol.
    val glassFill = Color.White.copy(alpha = if (dark) 0.12f else 0.26f)
    // Tertutup memakai tint tipis, menebal menjadi slab saat popup terbuka.
    val fill = lerpColor(glassFill, slab, p)
    val sheen = if (frost) 0f else 1f - p
    val edge = if (frost) {
        colors.rim
    } else {
        lerpColor(Color.White.copy(alpha = if (dark) 0.14f else 0.32f), colors.rim, p)
    }
    val widthModifier = if (collapsedWidth > 0.dp) {
        Modifier.width(lerpDp(collapsedWidth, maxOf(collapsedWidth, PERIOD_MENU_WIDTH), p))
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .iosMenuJelly(touch, 1f, 0f)
            .then(widthModifier)
            .shadow(lerpDp(0.dp, 20.dp, p), shape, clip = false)
            .clip(shape)
            .then(
                    // Pill dan popup: blur saja tanpa lensa, rim tetap.
                    Modifier
                        .then(
                            if (frost && frostSource != null) {
                                Modifier.menuBackdropFrost(frostSource, shape, fill)
                            } else {
                                Modifier.background(fill, shape)
                            },
                        )
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = (if (dark) 0.12f else 0.22f) * sheen),
                                    Color.White.copy(alpha = (if (dark) 0.02f else 0.04f) * sheen),
                                ),
                            ),
                            shape,
                        )
                        .border(0.5.dp, edge, shape)
                        .then(
                            if (useGlass) {
                                // Rim yang sama dengan tombol back.
                                Modifier
                                    .liquidGlassRim(shape)
                                    .border(
                                        0.6.dp,
                                        Brush.linearGradient(
                                            0.00f to Color.White.copy(alpha = if (dark) 0.55f else 0.9f),
                                            0.20f to Color.Transparent,
                                            0.80f to Color.Transparent,
                                            1.00f to Color.White.copy(alpha = if (dark) 0.38f else 0.63f),
                                        ),
                                        shape,
                                    )
                            } else {
                                Modifier
                            },
                        ),
            )
            .touchGlow()
            .iosMenuTouchHost(touch, colors.pressed),
    ) {
        IosMenuScrollEnvironment(touch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PERIOD_PILL_HEIGHT)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { onExpandedChange(!expanded) },
                    )
                    .padding(start = 18.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    color = colors.label,
                    // A fixed line height trimmed on both sides, so the text's
                    // centre is the line's centre and sits level with the chevron.
                    style = TextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.Both,
                        ),
                    ),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp),
                )
                DownChevron(
                    color = colors.label.copy(alpha = 0.75f),
                    modifier = Modifier.graphicsLayer { rotationZ = 180f * p },
                )
            }
            if (p > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(lerpDp(0.dp, listHeight, p))
                        .clipToBounds()
                        .graphicsLayer { alpha = ((p - 0.1f) / 0.6f).coerceIn(0f, 1f) },
                ) {
                    Column(
                        Modifier
                            .wrapContentHeight(Alignment.Top, unbounded = true)
                            // Measured before the padding, so the bottom inset counts in the height.
                            .onSizeChanged { listHeight = with(density) { it.height.toDp() } }
                            .padding(bottom = 8.dp),
                    ) {
                        PeriodMenuDivider(colors)
                        years.forEach { year ->
                            PeriodMenuRow(
                                label = if (year == currentYear) {
                                    context.getString(R.string.this_year)
                                } else {
                                    year.toString()
                                },
                                selected = (selected == ReplayPeriod.THIS_YEAR || selected == ReplayPeriod.THIS_MONTH) &&
                                    year == selectedYear,
                                colors = colors,
                                onClick = { onPickYear(year) },
                            )
                        }
                        PeriodMenuDivider(colors)
                        PeriodMenuRow(
                            label = ReplayPeriod.ALL_TIME.localizedChip(context),
                            selected = selected == ReplayPeriod.ALL_TIME,
                            colors = colors,
                            onClick = { onPick(ReplayPeriod.ALL_TIME) },
                        )
                    }
                }
            }
        }
    }
}

/** Hairline di dalam menu, selebar teks: mulai dan berakhir di garis yang sama dengan judul pill. */
@Composable
private fun PeriodMenuDivider(colors: IosMenuColors) {
    Box(
        Modifier
            .padding(horizontal = 18.dp, vertical = 4.dp)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(colors.separator),
    )
}

/**
 * Satu baris menu periode. Teks mulai di x yang sama dengan judul pill (8dp
 * inset + 10dp padding = 18dp) dan centang berada di kanan, tepat di bawah
 * chevron, bukan di kolom ikon kiri yang membuat teks menjorok.
 */
@Composable
private fun PeriodMenuRow(
    label: String,
    selected: Boolean,
    colors: IosMenuColors,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                when {
                    pressed -> colors.pressed
                    selected -> colors.pressed.copy(alpha = colors.pressed.alpha * 0.6f)
                    else -> Color.Transparent
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .height(44.dp)
            .padding(start = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = colors.label,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = SfIcons.Check,
                contentDescription = null,
                tint = colors.label,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** The single down chevron of an iOS pop-up button, drawn rather than loaded. */
@Composable
private fun DownChevron(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 11.dp, height = 6.dp)) {
        val stroke = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width / 2f, size.height)
            lineTo(size.width, 0f)
        }
        drawPath(path, color, style = stroke)
    }
}

/**
 * The foot of an artist card, as on Apple Music: the artwork again, blurred,
 * faded in from the middle of the card down, so the name and minutes sit on
 * frosted picture rather than on a flat dark ramp.
 */
@Composable
internal fun BoxScope.ReplayCardBottomBlur(model: Any?, cardWidth: Dp, cardHeight: Dp) {
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(cardHeight * 0.40f)
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Black),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .requiredSize(cardWidth, cardHeight)
                .blur(26.dp),
        )
    }
}

/**
 * Top genres as one rounded card: a visible rank on every row (the shared
 * RankBadge draws ranks 2+ in white, which vanishes on a light page), a tile in
 * the genre's colour, and a bar showing its share of the top genre's time.
 */
@Composable
internal fun ReplayGenreCard(rows: List<ReplayRow>, dark: Boolean) {
    val textColor = if (dark) Color.White else Color.Black
    val maxMs = (rows.maxOfOrNull { it.ms } ?: 1L).coerceAtLeast(1L)
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .padding(horizontal = PAGE_GUTTER + 4.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(textColor.copy(alpha = if (dark) 0.07f else 0.045f), shape)
            .padding(vertical = 6.dp),
    ) {
        rows.forEachIndexed { index, row ->
            ReplayGenreRow(row, (row.ms.toFloat() / maxMs).coerceIn(0.04f, 1f), textColor, index)
            if (index < rows.lastIndex) {
                Box(
                    Modifier
                        .padding(start = 108.dp, end = 16.dp)
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(textColor.copy(alpha = 0.10f)),
                )
            }
        }
    }
}

@Composable
private fun ReplayGenreRow(row: ReplayRow, share: Float, textColor: Color, index: Int) {
    val context = LocalContext.current
    val hue = (row.title.hashCode().toFloat() % 360f + 360f) % 360f
    val accent = Color.hsl(hue, 0.70f, 0.55f)
    val accentSoft = Color.hsl((hue + 28f) % 360f, 0.75f, 0.68f)
    val plays = context.replayCount(row.plays, R.plurals.replay_play_count)

    // Bar terisi dari kosong, baris demi baris, saat daftar muncul.
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(index * 70L)
        armed = true
    }
    val fill by animateFloatAsState(
        targetValue = if (armed) share else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = 800,
            easing = androidx.compose.animation.core.FastOutSlowInEasing,
        ),
        label = "replayGenreBar",
    )

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = row.rank.toString(),
            fontSize = 22.sp,
            fontWeight = FontWeight.W800,
            color = textColor.copy(alpha = if (row.rank == 1) 0.95f else 0.38f),
            modifier = Modifier.width(28.dp),
        )
        InitialTile(row.title, 50.dp, RoundedCornerShape(14.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = row.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.W700,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatListening(context, row.ms),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.W600,
                    color = textColor.copy(alpha = 0.7f),
                    maxLines = 1,
                )
            }
            Text(
                text = plays,
                fontSize = 13.sp,
                color = textColor.copy(alpha = 0.55f),
                maxLines = 1,
            )
            Spacer(Modifier.height(9.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(textColor.copy(alpha = 0.08f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fill)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(accent, accentSoft))),
                )
            }
        }
    }
}
