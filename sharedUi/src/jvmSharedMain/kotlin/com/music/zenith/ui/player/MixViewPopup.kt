package com.music.zenith.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.rememberUpdatedState
import com.music.zenith.data.settings.MixCurvePoint
import com.music.zenith.data.settings.curveAt
import com.music.zenith.data.settings.MixLane
import com.music.zenith.data.settings.curveOf
import com.music.zenith.data.settings.restLevel
import com.music.zenith.data.settings.withCurve
import kotlin.math.abs
import kotlin.math.hypot
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.music.zenith.ui.graphics.toImageBitmap
import com.music.zenith.ui.graphics.forPixelAccess
import coil3.request.SuccessResult
import coil3.request.ImageRequest
import coil3.compose.LocalPlatformContext
import coil3.SingletonImageLoader
import com.music.zenith.data.settings.AutomixTransitionStyle
import com.music.zenith.data.settings.MixBarChoices
import com.music.zenith.data.settings.MixDeck
import com.music.zenith.data.settings.MixPairConfig
import com.music.zenith.data.settings.mixPairKey
import com.music.zenith.data.settings.MixTransitionView
import com.music.zenith.sharedui.resources.*
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.graphicsLayer
import com.music.zenith.ui.utils.containSheetGestures
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val PopupColor = Color(0xFF0D0D0D)
private val PopupMaxWidth = 480.dp

/** The decks' geometry: the whole well, each deck, and the gap between them. */
private val DecksHeight = 288.dp
private val DeckHeight = 110.dp
private val DeckTop = 16.dp
private val DeckBottomInset = 34.dp

/** The DJ deck palette: lows, mids, highs, the transition frame and the faders. */
private val LowColor = Color(0xFF2E45E6)
private val MidColor = Color(0xFFE08B35)
private val HighColor = Color(0xFFF1DDC4)

/** One deck's waveform layers, lows outermost. */
private class WaveColors(val low: Color, val mid: Color, val high: Color)

/** The reference palette, until a cover's own colours are in. */
private val DefaultWaveColors = WaveColors(LowColor, MidColor, HighColor)
private val FrameColor = Color(0xFF3A9BDC)
private val FaderColor = Color(0xFFF2C230)
private val PanelColor = Color(0xFF1E1E1E)
private val ChipColor = Color(0xFF2A2A2A)
private val SecondaryText = Color.White.copy(alpha = 0.55f)

/**
 * Where the blend sits across the deck's width. Matches the controller's
 * MIX_VIEW_CONTEXT: the waveforms cover the overlap plus 0.24 of it either side.
 */
private const val ContextFraction = 0.24f
private const val BoxStart = ContextFraction / (1f + 2f * ContextFraction)
private const val BoxEnd = 1f - BoxStart

/** Opacity of audio either side of the blend that is not sounding: the incoming lead-in, the outgoing tail. */
private const val SilentAlpha = 0.32f

/**
 * The Automix mix view: both tracks' waveforms, lows in blue, mids orange and
 * highs cream, laid over each other where the blend overlaps them, with the
 * faders the blend rides drawn in yellow and the playhead moving through it.
 *
 * A popup card over a dimmed player, opened from the "Mixing" label. [view] is
 * held by the caller while it closes; [visible] is what opens and closes it.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
internal fun MixViewPopup(
    view: MixTransitionView,
    visible: Boolean,
    /** False once the blend has finished: the popup stays up on its last frame, without a playhead. */
    live: Boolean,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = PlayerSettings.smartMixProgress.collectAsStateWithLifecycle()
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { shown = visible }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn(tween(180)) + scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.96f),
            exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.98f),
        ) {
            // Halaman penuh: latar solid tanpa haze/blur, jadi tidak ada efek blur yang ikut digambar ulang.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PopupColor)
                    .containSheetGestures()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = {},
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(ChipColor)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.size(12.dp)) {
                            val stroke = 2.dp.toPx()
                            drawLine(Color.White, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = stroke)
                            drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = stroke)
                        }
                    }
                }
                val customizable by PlayerSettings.mixCustomizablePair.collectAsStateWithLifecycle()
                val canEdit = customizable == mixPairKey(view.outId, view.inId)
                if (!canEdit) {
                    androidx.compose.material3.Text(
                        text = "Edit transisi custom hanya di playlist Mix",
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    )
                }
                MixViewContent(view, progress, live, editable = canEdit)
            }
        }
    }
}


private val EffectsAccent = Color(0xFFE48CF0)

/** Warna garis tiap lane: volume kuning, EQ hijau, filter biru, efek ungu. */
private fun laneColor(lane: MixLane): Color = when (lane) {
    MixLane.VOLUME -> FaderColor
    MixLane.EQ -> Color(0xFF4CD08A)
    MixLane.FILTER -> FrameColor
    MixLane.EFFECT -> EffectsAccent
}

/**
 * The popup's body: the outgoing track, both decks, the incoming track. [editable], it also
 * carries every control of the transition on this same page, under the waveforms.
 */
@Composable
internal fun MixViewContent(
    view: MixTransitionView,
    progress: State<Float>,
    live: Boolean = true,
    editable: Boolean = false,
) {

    var lane by remember { mutableStateOf(MixLane.VOLUME) }
    Column(
        modifier = if (editable) {
            Modifier.widthIn(max = PopupMaxWidth).fillMaxWidth().verticalScroll(rememberScrollState())
        } else {
            Modifier
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DeckHeader(view.outgoing, Modifier.padding(horizontal = 14.dp))
        if (editable && view.outId.isNotEmpty() && view.inId.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EditorChip(stringResource(Res.string.mix_edit_volume), lane == MixLane.VOLUME, Modifier.weight(1f)) {
                    lane = MixLane.VOLUME
                }
                EditorChip(stringResource(Res.string.mix_edit_eq), lane == MixLane.EQ, Modifier.weight(1f)) {
                    lane = MixLane.EQ
                }
                EditorChip("Filter", lane == MixLane.FILTER, Modifier.weight(1f)) {
                    lane = MixLane.FILTER
                }
                EditorChip(stringResource(Res.string.mix_edit_effects), lane == MixLane.EFFECT, Modifier.weight(1f)) {
                    lane = MixLane.EFFECT
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        MixDecks(
            view, progress, live,

            editable = editable && view.outId.isNotEmpty() && view.inId.isNotEmpty(),
            lane = lane,
        )
        Spacer(Modifier.height(12.dp))
        if (editable && view.outId.isNotEmpty() && view.inId.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            LanePresets(view, lane)
        }
        Spacer(Modifier.height(12.dp))
        DeckHeader(view.incoming, Modifier.padding(horizontal = 14.dp))
        if (editable && view.outId.isNotEmpty() && view.inId.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            MixEditorControls(view)
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Everything a transition can be told, on the one page: its length in bars, its style (and what
 * the style does to volume, EQ and effects) and where it leaves and enters. Each choice is saved
 * for this pair of songs alone and takes hold at once: the planner re-reads it and the waveform
 * above redraws. A pair without a choice of its own follows the global Automix settings.
 */
@Composable
private fun MixEditorControls(view: MixTransitionView) {
    val configs by PlayerSettings.mixPairConfigs.collectAsStateWithLifecycle()
    val globalStyle by PlayerSettings.automixTransitionStyle.collectAsStateWithLifecycle()
    val globalLength by PlayerSettings.automixTransitionLength.collectAsStateWithLifecycle()
    val config = configs[mixPairKey(view.outId, view.inId)]
    val style = config?.style ?: globalStyle
    val bars = config?.bars ?: globalLength.phraseBars
    fun save(newBars: Int = bars, newStyle: AutomixTransitionStyle = style) {
        PlayerSettings.setMixPairConfig(
            view.outId, view.inId,
            (config ?: MixPairConfig()).copy(bars = newBars, style = newStyle),
        )
    }
    // One bar of the outgoing grid is how far a point moves; two seconds when there is no grid.
    val barSeconds = if (view.beats > 0) (view.outEnd - view.outStart) / view.beats * 4.0 else 2.0
    val outLimit = (view.outgoing.durationMs / 1000.0).takeIf { it > 0.0 } ?: Double.MAX_VALUE

    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Column {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MixBarChoices.forEach { choice ->
                        EditorChip(
                            text = if (choice == 0) {
                                stringResource(Res.string.mix_edit_auto)
                            } else {
                                stringResource(Res.string.mix_view_bars, choice)
                            },
                            selected = bars == choice,
                            modifier = Modifier.weight(1f),
                        ) { save(newBars = choice) }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        EffectsPanel(style, view)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorChip(stringResource(Res.string.mix_edit_auto), style == AutomixTransitionStyle.AUTO, Modifier.weight(1f)) {
                save(newStyle = AutomixTransitionStyle.AUTO)
            }
            EditorChip(stringResource(Res.string.mix_edit_preset_fade), style == AutomixTransitionStyle.CROSSFADE, Modifier.weight(1f)) {
                save(newStyle = AutomixTransitionStyle.CROSSFADE)
            }
            EditorChip(stringResource(Res.string.mix_edit_preset_rise), style == AutomixTransitionStyle.FILTER, Modifier.weight(1f)) {
                save(newStyle = AutomixTransitionStyle.FILTER)
            }
            EditorChip(stringResource(Res.string.mix_edit_preset_blend), style == AutomixTransitionStyle.BLEND, Modifier.weight(1f)) {
                save(newStyle = AutomixTransitionStyle.BLEND)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PointStepper(
                label = stringResource(Res.string.mix_edit_out_point),
                value = clockOf(view.outEnd),
                modifier = Modifier.weight(1f),
                onMinus = { PlayerSettings.setMixPoint(view.outId, true, (view.outEnd - barSeconds).coerceAtLeast(1.0)) },
                onPlus = { PlayerSettings.setMixPoint(view.outId, true, (view.outEnd + barSeconds).coerceAtMost(outLimit)) },
            )
            PointStepper(
                label = stringResource(Res.string.mix_edit_in_point),
                value = clockOf(view.inStart),
                modifier = Modifier.weight(1f),
                onMinus = { PlayerSettings.setMixPoint(view.inId, false, (view.inStart - barSeconds).coerceAtLeast(0.0)) },
                onPlus = { PlayerSettings.setMixPoint(view.inId, false, view.inStart + barSeconds) },
            )
        }
        Spacer(Modifier.height(10.dp))
        EditorChip(stringResource(Res.string.mix_edit_reset), false, Modifier.fillMaxWidth()) {
            PlayerSettings.setMixPairConfig(view.outId, view.inId, null)
            PlayerSettings.setMixPoint(view.outId, true, null)
            PlayerSettings.setMixPoint(view.inId, false, null)
        }
    }
}

/** What the chosen style does to the volume, the EQ and the effects, in the DJ software's three colours. */
@Composable
private fun EffectsPanel(style: AutomixTransitionStyle, view: MixTransitionView) {
    val auto = stringResource(Res.string.mix_edit_auto)
    val none = stringResource(Res.string.mix_edit_val_none)
    val (volume, eq, effects) = when (style) {
        AutomixTransitionStyle.CROSSFADE -> Triple(
            stringResource(Res.string.mix_edit_val_crossfade),
            stringResource(Res.string.mix_edit_val_flat),
            none,
        )
        AutomixTransitionStyle.FILTER -> Triple(
            stringResource(Res.string.mix_edit_val_rise),
            stringResource(Res.string.mix_edit_val_bass_cut),
            stringResource(Res.string.mix_edit_val_filter_sweep),
        )
        AutomixTransitionStyle.BLEND -> Triple(
            stringResource(Res.string.mix_edit_val_overlap),
            stringResource(Res.string.mix_edit_val_bass_swap),
            none,
        )
        AutomixTransitionStyle.AUTO -> Triple(
            auto,
            if (view.bassSwapAt >= 0f) stringResource(Res.string.mix_edit_val_bass_swap) else auto,
            auto,
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        EffectCell(stringResource(Res.string.mix_edit_volume), volume, FrameColor, Modifier.weight(1f))
        EffectCell(stringResource(Res.string.mix_edit_eq), eq, FaderColor, Modifier.weight(1f))
        EffectCell(stringResource(Res.string.mix_edit_effects), effects, EffectsAccent, Modifier.weight(1f))
    }
}

@Composable
private fun EffectCell(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(text = value, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A choice: filled white while chosen, the dark chip otherwise. */
@Composable
private fun EditorChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) Color.White else ChipColor, tween(160), label = "mixChipFill")
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(fill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) Color(0xFF151515) else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** Preset kurva satu lane: [out] untuk lagu keluar, [inn] untuk lagu masuk; null berarti kurva dihapus. */
private class LanePreset(val name: String, val out: List<MixCurvePoint>?, val inn: List<MixCurvePoint>?)

private fun pts(vararg xy: Float): List<MixCurvePoint> =
    List(xy.size / 2) { MixCurvePoint(xy[it * 2], xy[it * 2 + 1]) }

private fun lanePresets(lane: MixLane): List<LanePreset> = when (lane) {
    MixLane.VOLUME -> listOf(
        LanePreset(
            "Fade",
            pts(0f, 1f, 0.25f, 0.92f, 0.5f, 0.7f, 0.75f, 0.35f, 1f, 0f),
            pts(0f, 0f, 0.25f, 0.35f, 0.5f, 0.7f, 0.75f, 0.92f, 1f, 1f),
        ),
        LanePreset(
            "Cepat",
            pts(0f, 1f, 0.4f, 1f, 0.6f, 0f, 1f, 0f),
            pts(0f, 0f, 0.4f, 0f, 0.6f, 1f, 1f, 1f),
        ),
        LanePreset(
            "Masuk dulu",
            pts(0f, 1f, 0.6f, 1f, 0.8f, 0.4f, 1f, 0f),
            pts(0f, 0f, 0.2f, 0.6f, 0.4f, 1f, 1f, 1f),
        ),
        LanePreset(
            "Potong",
            pts(0f, 1f, 0.48f, 1f, 0.52f, 0f, 1f, 0f),
            pts(0f, 0f, 0.48f, 0f, 0.52f, 1f, 1f, 1f),
        ),
    )
    MixLane.EQ -> listOf(
        LanePreset(
            "Bass swap",
            pts(0f, 1f, 0.48f, 1f, 0.52f, 0f, 1f, 0f),
            pts(0f, 0f, 0.48f, 0f, 0.52f, 1f, 1f, 1f),
        ),
        LanePreset(
            "Awal",
            pts(0f, 1f, 0.15f, 1f, 0.3f, 0f, 1f, 0f),
            pts(0f, 0f, 0.3f, 0f, 0.5f, 1f, 1f, 1f),
        ),
        LanePreset(
            "Halus",
            pts(0f, 1f, 0.5f, 0.5f, 1f, 0f),
            pts(0f, 0f, 0.5f, 0.5f, 1f, 1f),
        ),
        LanePreset(
            "Akhir",
            pts(0f, 1f, 0.6f, 1f, 0.8f, 0f, 1f, 0f),
            pts(0f, 0f, 0.7f, 0f, 0.9f, 1f, 1f, 1f),
        ),
    )
    MixLane.FILTER -> listOf(
        LanePreset(
            "Redam",
            pts(0f, 1f, 0.5f, 0.55f, 1f, 0.05f),
            pts(0f, 1f, 0.5f, 1f, 1f, 1f),
        ),
        LanePreset(
            "Buka",
            pts(0f, 1f, 0.5f, 1f, 1f, 1f),
            pts(0f, 0f, 0.5f, 0.45f, 1f, 1f),
        ),
        LanePreset(
            "Sapuan",
            pts(0f, 1f, 0.5f, 0.5f, 1f, 0f),
            pts(0f, 0f, 0.5f, 0.5f, 1f, 1f),
        ),
        LanePreset(
            "Lambat",
            pts(0f, 1f, 0.3f, 0.85f, 0.6f, 0.45f, 1f, 0f),
            pts(0f, 0f, 0.4f, 0.55f, 0.7f, 0.9f, 1f, 1f),
        ),
    )
    MixLane.EFFECT -> listOf(
        LanePreset("Echo akhir", pts(0f, 0f, 0.6f, 0f, 0.85f, 0.7f, 1f, 0.9f), null),
        LanePreset("Puncak", pts(0f, 0f, 0.5f, 0.9f, 1f, 0f), null),
        LanePreset("Tipis", pts(0f, 0.35f, 0.5f, 0.35f, 1f, 0.35f), null),
        LanePreset("Mati", null, null),
    )
}

/** Baris preset siap pakai untuk [lane] yang sedang diedit; satu ketukan mengisi kurva keluar dan masuk. */
@Composable
private fun LanePresets(view: MixTransitionView, lane: MixLane) {
    val presets = remember(lane) { lanePresets(lane) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        presets.forEach { preset ->
            EditorChip(preset.name, false, Modifier.weight(1f)) {
                val config = PlayerSettings.mixPairConfigs.value[mixPairKey(view.outId, view.inId)] ?: MixPairConfig()
                PlayerSettings.setMixPairConfig(
                    view.outId, view.inId,
                    config.withCurve(lane, true, preset.out).withCurve(lane, false, preset.inn),
                )
            }
        }
    }
}

/** A point in a track, with a step back and a step forward by a bar. */
@Composable
private fun PointStepper(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ChipColor)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = label, color = SecondaryText, fontSize = 11.sp, maxLines = 1)
            Text(text = value, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        StepButton("\u2212", onMinus)
        Spacer(Modifier.width(4.dp))
        StepButton("+", onPlus)
    }
}

@Composable
private fun StepButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    }
}

private fun clockOf(seconds: Double): String {
    val total = seconds.toInt().coerceAtLeast(0)
    return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60)
}

@Composable
private fun DeckHeader(deck: MixDeck, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = deck.artworkUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = deck.title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = deck.artist,
                color = SecondaryText,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (deck.bpm > 0) {
                Text(
                    text = stringResource(Res.string.mix_view_bpm, deck.bpm.roundToInt()),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(5.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                camelotOf(deck.key)?.let { camelot ->
                    Text(
                        text = camelot.code,
                        color = Color(0xFF151515),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(camelot.color)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = formatDeckDuration(deck.durationMs),
                    color = SecondaryText,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

/** The two waveform decks, the transition frame across them, and the blend's length under them. */
@Composable
private fun MixDecks(
    view: MixTransitionView,
    progress: State<Float>,
    live: Boolean,
    onBarsClick: (() -> Unit)? = null,
    editable: Boolean = false,
    lane: MixLane = MixLane.VOLUME,
) {
    val outColors = rememberWaveColors(view.outgoing.artworkUrl)
    val inColors = rememberWaveColors(view.incoming.artworkUrl)
    // Geser waveform selama drag; kembali ke 0 begitu tampilan baru (titik baru) datang.
    var outShift by remember(view.outStart, view.outEnd) { mutableStateOf(0f) }
    var inShift by remember(view.inStart, view.inEnd) { mutableStateOf(0f) }
    val configs by PlayerSettings.mixPairConfigs.collectAsStateWithLifecycle()
    val pair = if (editable) configs[mixPairKey(view.outId, view.inId)] else null
    var liveOut by remember(lane, pair?.curveOf(lane, true)) { mutableStateOf<List<MixCurvePoint>?>(null) }
    var liveIn by remember(lane, pair?.curveOf(lane, false)) { mutableStateOf<List<MixCurvePoint>?>(null) }
    val outDots = if (editable) liveOut ?: pair?.curveOf(lane, true) else null
    val inDots = if (editable) liveIn ?: pair?.curveOf(lane, false) else null
    // Garis lane yang sedang diedit; volume selalu tetap dipakai untuk meredupkan waveform.
    val outBase = remember(lane, view.fadeOut) {
        if (lane == MixLane.VOLUME) view.fadeOut else FloatArray(32) { lane.restLevel() }
    }
    val inBase = remember(lane, view.fadeIn) {
        if (lane == MixLane.VOLUME) view.fadeIn else FloatArray(32) { lane.restLevel() }
    }
    val outLine = remember(outDots, outBase) { dotsToFader(outDots, outBase) ?: outBase }
    val inLine = remember(inDots, inBase) { dotsToFader(inDots, inBase) ?: inBase }
    val volOut = remember(pair?.fadeOut, view.fadeOut) { dotsToFader(pair?.fadeOut, view.fadeOut) }
    val volIn = remember(pair?.fadeIn, view.fadeIn) { dotsToFader(pair?.fadeIn, view.fadeIn) }
    val outFader = if (lane == MixLane.VOLUME) outLine else volOut
    val inFader = if (lane == MixLane.VOLUME) inLine else volIn
    // Garis semua lane lain ikut tampil tipis (tanpa titik) supaya gabungan efek terlihat sekaligus.
    val ghosts = remember(editable, pair, lane, volOut, volIn, view.fadeOut, view.fadeIn) {
        if (!editable) {
            emptyList<GhostLine>()
        } else {
            val list = ArrayList<GhostLine>()
            for (other in MixLane.values()) {
                if (other == lane) continue
                for (outgoing in booleanArrayOf(true, false)) {
                    val line: FloatArray? = if (other == MixLane.VOLUME) {
                        (if (outgoing) volOut else volIn) ?: (if (outgoing) view.fadeOut else view.fadeIn)
                    } else {
                        dotsToFader(pair?.curveOf(other, outgoing), FloatArray(32) { other.restLevel() })
                    }
                    if (line != null) list.add(GhostLine(outgoing, laneColor(other), line))
                }
            }
            list
        }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(DecksHeight)
            .clipToBounds(),
    ) {
        val width = maxWidth
        val panelStart = width * BoxStart
        val panelWidth = width * (BoxEnd - BoxStart)
        // The grey well behind the overlap, from above the top deck to under the chip.
        Box(
            Modifier
                .offset(x = panelStart, y = 0.dp)
                .width(panelWidth)
                .height(DecksHeight - 20.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(PanelColor.copy(alpha = 0.85f)),
        )
        // Waveform tiap deck di layer sendiri: geseran hanya mengubah translationX di fase layer,
        // jadi tidak ada gambar ulang per frame dan drag tetap ringan.
        val waveOutFader = volOut ?: view.fadeOut
        val waveInFader = volIn ?: view.fadeIn
        // Layer waveform selebar 3 layar: sisi kiri/kanan yang belum terlihat sudah tergambar,
        // jadi geseran hanya memindahkan tekstur dan tidak ada gambar ulang per frame.
        Canvas(Modifier.waveLayer { outShift }) {
            val bleed = size.width / 3f
            inset(bleed, 0f, bleed, 0f) {
                drawDeck(
                    view, outgoing = true, top = DeckTop.toPx(), height = DeckHeight.toPx(), colors = outColors,
                    faderOverride = waveOutFader, drawOverlay = false, bleed = bleed,
                )
            }
        }
        Canvas(Modifier.waveLayer { inShift }) {
            val bleed = size.width / 3f
            inset(bleed, 0f, bleed, 0f) {
                val deckHeight = DeckHeight.toPx()
                val bottomDeck = size.height - DeckBottomInset.toPx() - deckHeight
                drawDeck(
                    view, outgoing = false, top = bottomDeck, height = deckHeight, colors = inColors,
                    faderOverride = waveInFader, drawOverlay = false, bleed = bleed,
                )
            }
        }
        // Bingkai, garis fader, dan titik kurva: tetap diam saat waveform digeser.
        Canvas(Modifier.fillMaxSize().graphicsLayer { }) {
            val deckHeight = DeckHeight.toPx()
            val topDeck = DeckTop.toPx()
            val bottomDeck = size.height - DeckBottomInset.toPx() - deckHeight
            ghosts.forEach { ghost ->
                drawLaneGhost(if (ghost.outgoing) topDeck else bottomDeck, deckHeight, ghost.line, ghost.color)
            }
            drawDeck(
                view, outgoing = true, top = topDeck, height = deckHeight, colors = outColors,
                dots = outDots, faderOverride = outFader,
                laneLine = outLine, lineColor = laneColor(lane), drawWave = false,
            )
            drawDeck(
                view, outgoing = false, top = bottomDeck, height = deckHeight, colors = inColors,
                dots = inDots, faderOverride = inFader,
                laneLine = inLine, lineColor = laneColor(lane), drawWave = false,
            )
        }
        // Pratinjau selalu jalan: mulai sendiri, diulang terus, dan dimulai ulang setelah titik,
        // panjang, atau kurva berubah. Tombol henti menahannya sampai tombol putar ditekan lagi,
        // dan selama waveform digeser pratinjau berhenti supaya decode dan mixer tidak berebut CPU.
        var previewPaused by remember(view.outId, view.inId) { mutableStateOf(false) }
        val dragging by remember(view.outStart, view.outEnd, view.inStart, view.inEnd) {
            androidx.compose.runtime.derivedStateOf { outShift != 0f || inShift != 0f }
        }
        if (editable) {
            val previewing by PlayerSettings.mixPreviewPlaying.collectAsStateWithLifecycle()
            var startedKey by remember { mutableStateOf<Any?>(null) }
            val editKey = listOf(view.outId, view.inId, view.outStart, view.outEnd, view.inStart, pair)
            val ready = view.outgoing.low.isNotEmpty() && view.incoming.low.isNotEmpty()
            LaunchedEffect(editKey, previewing, ready, previewPaused, dragging) {
                if (!ready || previewPaused) return@LaunchedEffect
                if (dragging) {
                    if (previewing) PlayerSettings.requestMixPreview(view.outId, view.inId, null)
                    // Jaga-jaga bila geseran tidak mengubah titik: pratinjau tetap kembali.
                    kotlinx.coroutines.delay(4_000)
                }
                kotlinx.coroutines.delay(450)
                if (previewing) {
                    if (startedKey != editKey) PlayerSettings.requestMixPreview(view.outId, view.inId, null)
                } else {
                    startedKey = editKey
                    PlayerSettings.requestMixPreview(
                        view.outId, view.inId,
                        mixPreviewFrom(view),
                    )
                }
            }
            DisposableEffect(view.outId, view.inId) {
                onDispose { PlayerSettings.requestMixPreview(view.outId, view.inId, null) }
            }
        }
        // The playhead, through both decks at once: they are the same moment.
        // Gone once the blend is over rather than parked at its end.
        if (live) {
            Canvas(Modifier.fillMaxSize()) {
                val deckHeight = DeckHeight.toPx()
                val topDeck = DeckTop.toPx()
                val bottomDeck = size.height - DeckBottomInset.toPx() - deckHeight
                // Progres boleh negatif/lebih dari 1: pratinjau berjalan dari tepi kiri sampai tepi kanan blok.
                val x = size.width * (BoxStart + (BoxEnd - BoxStart) *
                    progress.value.coerceIn(-ContextFraction, 1f + ContextFraction))
                drawLine(
                    color = Color.White.copy(alpha = 0.9f),
                    start = Offset(x, topDeck - 6.dp.toPx()),
                    end = Offset(x, bottomDeck + deckHeight + 6.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
        }
        // Sentuhan: geser waveform untuk memindah titik mix (menempel ke beat), ketuk garis kuning untuk
        // menambah titik, geser titik untuk membentuk kurva, tekan lama titik untuk menghapusnya.
        if (editable) {
            val density = LocalDensity.current
            val widthPx = with(density) { width.toPx() }
            val deckPx = with(density) { DeckHeight.toPx() }
            DeckTouch(
                view = view, outgoing = true, widthPx = widthPx, heightPx = deckPx,
                dots = outDots, fader = outLine, lane = lane,
                onShift = { outShift = it }, onLive = { liveOut = it },
                modifier = Modifier.offset(y = DeckTop).fillMaxWidth().height(DeckHeight),
            )
            DeckTouch(
                view = view, outgoing = false, widthPx = widthPx, heightPx = deckPx,
                dots = inDots, fader = inLine, lane = lane,
                onShift = { inShift = it }, onLive = { liveIn = it },
                modifier = Modifier
                    .offset(y = DecksHeight - DeckBottomInset - DeckHeight)
                    .fillMaxWidth()
                    .height(DeckHeight),
            )
        }
        // Tombol pratinjau di antara dua deck: memutar mix ini sungguhan, dari beberapa detik sebelum blend.
        if (editable) {
            MixPreviewButton(
                view = view,
                onPausedChange = { previewPaused = it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(
                        y = DeckTop + DeckHeight +
                            (DecksHeight - DeckBottomInset - DeckHeight - DeckTop - DeckHeight) / 2 - 15.dp,
                    ),
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(x = width * ((BoxStart + BoxEnd) / 2f) - width / 2)
                .clip(RoundedCornerShape(14.dp))
                .background(ChipColor)
                .then(if (onBarsClick != null) Modifier.clickable(onClick = onBarsClick) else Modifier)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            val bars = (view.beats / 4f).roundToInt().coerceAtLeast(1)
            Text(
                text = when {
                    view.beats <= 0 -> stringResource(Res.string.mix_view_seconds, (view.outEnd - view.outStart).roundToInt())
                    bars == 1 -> stringResource(Res.string.mix_view_one_bar)
                    else -> stringResource(Res.string.mix_view_bars, bars)
                } + if (onBarsClick != null) " \u25BE" else "",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/**
 * One deck: the waveform across the whole width, its frame over the blend,
 * the beat grid inside the frame and the fader line along it.
 *
 * The outgoing frame is open on the left — the track was already playing — and
 * the incoming one on the right, where it plays on; the fader runs along the
 * frame's edge between full (the centre line) and silent (its floor).
 */
private fun DrawScope.drawDeck(
    view: MixTransitionView,
    outgoing: Boolean,
    top: Float,
    height: Float,
    colors: WaveColors,
    shift: Float = 0f,
    bleed: Float = 0f,
    dots: List<MixCurvePoint>? = null,
    faderOverride: FloatArray? = null,
    laneLine: FloatArray? = null,
    lineColor: Color = FaderColor,
    drawWave: Boolean = true,
    drawOverlay: Boolean = true,
) {
    val deck = if (outgoing) view.outgoing else view.incoming
    val boxLeft = size.width * BoxStart
    val boxRight = size.width * BoxEnd
    val boxWidth = boxRight - boxLeft
    val centre = top + height / 2f
    val floor = top + height
    val half = height / 2f * 0.86f
    val fader = faderOverride ?: if (outgoing) view.fadeOut else view.fadeIn

    // The beat grid, under everything.
    if (drawWave) clipRect(boxLeft, top, boxRight, floor) {
        view.beatMarks.forEachIndexed { index, mark ->
            val x = boxLeft + boxWidth * mark
            drawLine(
                color = Color.White.copy(alpha = if (index % 4 == 0) 0.14f else 0.06f),
                start = Offset(x, top),
                end = Offset(x, floor),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }

    val bins = deck.low.size
    // The span of this track the popup shows: the blend plus its context either side.
    val (blendStart, blendEnd) = if (outgoing) view.outStart to view.outEnd else view.inStart to view.inEnd
    val context = (blendEnd - blendStart) * ContextFraction
    val shownStart = blendStart - context
    val pxPerSecond = (size.width / ((blendEnd - blendStart) + 2 * context)).toFloat()
    // Grid beat diperpanjang ke luar bingkai (tempo dianggap tetap), ikut bergeser bersama waveform.
    if (drawWave && view.beats > 0 && view.beatMarks.isNotEmpty()) {
        val beatPx = ((blendEnd - blendStart) / view.beats * pxPerSecond).toFloat()
        if (beatPx > 3f) {
            val anchor = boxLeft + boxWidth * view.beatMarks[0] + shift
            var k = kotlin.math.floor((-bleed - anchor) / beatPx).toInt()
            while (true) {
                val x = anchor + k * beatPx
                if (x > size.width + bleed) break
                if (x >= -bleed && (x < boxLeft - 1f || x > boxRight + 1f)) {
                    drawLine(
                        color = Color.White.copy(alpha = if (k % 4 == 0) 0.16f else 0.08f),
                        start = Offset(x, top),
                        end = Offset(x, floor),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                k++
            }
        }
    }
    if (!drawWave) {
        // Layer overlay saja: waveform digambar di layer lain.
    } else if (bins > 0 && deck.waveEnd > deck.waveStart) {
        val secondsPerBin = (deck.waveEnd - deck.waveStart) / bins
        val column = (secondsPerBin * pxPerSecond).toFloat()
        val swap = view.bassSwapAt
        // Gabung bin yang lebih rapat dari ~2,5px jadi satu kolom: jumlah rect per frame turun drastis.
        val stride = (2.5f / column.coerceAtLeast(0.01f)).toInt().coerceAtLeast(1)
        var bin = 0
        while (bin < bins) {
            val first = bin
            val last = minOf(bin + stride, bins)
            bin = last
            val x = ((deck.waveStart + first * secondsPerBin - shownStart) * pxPerSecond).toFloat() + shift
            val span = column * (last - first)
            if (x + span < -bleed || x > size.width + bleed) continue
            val mid = x + span / 2f
            val inBlend = mid in boxLeft..boxRight
            val blend = ((mid - boxLeft) / boxWidth).coerceIn(0f, 1f)
            val silent = if (outgoing) mid > boxRight else mid < boxLeft
            val alpha = when {
                silent -> SilentAlpha
                inBlend -> 0.55f + 0.45f * sample(fader, blend)
                else -> 1f
            }
            // The low end belongs to one deck at a time across a bass swap.
            val lowsOn = when {
                swap < 0f || !inBlend -> true
                outgoing -> blend < swap
                else -> blend >= swap
            }
            var lo = 0f
            var mi = 0f
            var hi = 0f
            for (b in first until last) {
                if (deck.low[b] > lo) lo = deck.low[b]
                if (deck.mid[b] > mi) mi = deck.mid[b]
                if (deck.high[b] > hi) hi = deck.high[b]
            }
            val width = span + 0.6f
            if (lowsOn) bar(x, width, centre, lo * half, colors.low.copy(alpha = alpha))
            bar(x, width, centre, mi * half, colors.mid.copy(alpha = alpha))
            bar(x, width, centre, hi * half, colors.high.copy(alpha = alpha))
        }
    } else {
        // Still decoding: a flat line where the waveform will be.
        drawLine(
            color = colors.mid.copy(alpha = 0.35f),
            start = Offset(0f, centre),
            end = Offset(size.width, centre),
            strokeWidth = 1.dp.toPx(),
        )
    }

    if (!drawOverlay) return
    // The frame: top edge, and the side where this track starts or ends.
    val frame = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round)
    val edge = Path().apply {
        if (outgoing) {
            moveTo(boxLeft, top)
            lineTo(boxRight, top)
            lineTo(boxRight, floor)
        } else {
            moveTo(boxLeft, floor)
            lineTo(boxLeft, top)
            lineTo(boxRight, top)
        }
    }
    drawPath(edge, FrameColor, style = frame)

    // The fader (or the lane being edited), along the frame.
    val shown = laneLine ?: fader
    if (shown.isNotEmpty()) {
        val linePath = Path()
        shown.forEachIndexed { index, level ->
            val x = boxLeft + boxWidth * index / (shown.size - 1).coerceAtLeast(1)
            val y = floor - (floor - centre) * level
            if (index == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
        }
        drawPath(linePath, lineColor, style = frame)
    }

    // Titik kurva buatan pendengar, untuk digeser atau dihapus.
    dots?.forEach { point ->
        val center = Offset(boxLeft + boxWidth * point.x, floor - (floor - centre) * point.y)
        drawCircle(Color.Black.copy(alpha = 0.55f), radius = 9.dp.toPx(), center = center)
        drawCircle(Color.White, radius = 7.dp.toPx(), center = center)
        drawCircle(FaderColor, radius = 4.5.dp.toPx(), center = center)
    }
}

/**
 * Layer waveform selebar tiga kali layar, diposisikan supaya bagian tengahnya menutupi layar.
 * Digambar sekali ke tekstur; [shift] (px) hanya dibaca di fase layer sehingga geseran murah.
 */
private fun Modifier.waveLayer(shift: () -> Float): Modifier = this
    .layout { measurable, constraints ->
        val w = constraints.maxWidth
        val placeable = measurable.measure(Constraints.fixed(w * 3, constraints.maxHeight))
        layout(w, constraints.maxHeight) { placeable.place(-w, 0) }
    }
    .graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
        translationX = shift()
    }

/** Detik tempat pratinjau mulai: tepi kiri waveform, supaya garis putar menyapu seluruh blok. */
private fun mixPreviewFrom(view: MixTransitionView): Double =
    (view.outStart - (view.outEnd - view.outStart).coerceAtLeast(0.5) * ContextFraction).coerceAtLeast(0.0)

/** Garis satu lane (tipis, tanpa titik) untuk satu deck. */
private class GhostLine(val outgoing: Boolean, val color: Color, val line: FloatArray)

private fun DrawScope.drawLaneGhost(top: Float, height: Float, line: FloatArray, color: Color) {
    if (line.size < 2) return
    val boxLeft = size.width * BoxStart
    val boxWidth = size.width * (BoxEnd - BoxStart)
    val centre = top + height / 2f
    val floor = top + height
    val path = Path()
    line.forEachIndexed { index, level ->
        val x = boxLeft + boxWidth * index / (line.size - 1)
        val y = floor - (floor - centre) * level
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color.copy(alpha = 0.45f), style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round))
}

/** Tombol putar/henti pratinjau suara transisi, di celah antara deck keluar dan deck masuk. */
@Composable
private fun MixPreviewButton(
    view: MixTransitionView,
    modifier: Modifier = Modifier,
    onPausedChange: (Boolean) -> Unit = {},
) {
    val playing by PlayerSettings.mixPreviewPlaying.collectAsStateWithLifecycle()
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(15.dp))
            .clickable {
                // Sedang main berarti ini tombol henti: tahan pratinjau agar tidak mulai sendiri lagi.
                onPausedChange(playing)
                PlayerSettings.requestMixPreview(
                    view.outId,
                    view.inId,
                    if (playing) null else mixPreviewFrom(view),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(12.dp)) {
            if (playing) {
                drawRect(Color.White, size = Size(size.width, size.height))
            } else {
                val triangle = Path().apply {
                    moveTo(size.width * 0.15f, 0f)
                    lineTo(size.width, size.height / 2f)
                    lineTo(size.width * 0.15f, size.height)
                    close()
                }
                drawPath(triangle, Color.White)
            }
        }
    }
}

/** Kurva titik [dots] sebagai larik fader seukuran [base]; null bila tidak ada titik. */
private fun dotsToFader(dots: List<MixCurvePoint>?, base: FloatArray): FloatArray? {
    if (dots == null) return null
    val n = base.size.coerceAtLeast(32)
    return FloatArray(n) { dots.curveAt(it / (n - 1f)) }
}

private fun seedCurve(fader: FloatArray): List<MixCurvePoint> =
    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).map { MixCurvePoint(it, sample(fader, it)) }

private fun saveCurve(view: MixTransitionView, outgoing: Boolean, lane: MixLane, points: List<MixCurvePoint>?) {
    val config = PlayerSettings.mixPairConfigs.value[mixPairKey(view.outId, view.inId)] ?: MixPairConfig()
    PlayerSettings.setMixPairConfig(view.outId, view.inId, config.withCurve(lane, outgoing, points))
}

/** Pindahkan titik mix keluar/masuk sebesar [shiftPx] geseran waveform (waveform mengikuti jari). */
private fun commitShift(view: MixTransitionView, outgoing: Boolean, shiftPx: Float, widthPx: Float) {
    val span = if (outgoing) view.outEnd - view.outStart else view.inEnd - view.inStart
    if (span <= 0.0 || shiftPx == 0f) return
    val pxPerSecond = widthPx / (span * (1f + 2f * ContextFraction))
    val delta = -shiftPx / pxPerSecond
    if (outgoing) {
        val limit = (view.outgoing.durationMs / 1000.0).takeIf { it > 0.0 } ?: Double.MAX_VALUE
        PlayerSettings.setMixPoint(view.outId, true, (view.outEnd + delta).coerceIn(1.0, limit))
    } else {
        PlayerSettings.setMixPoint(view.inId, false, (view.inStart + delta).coerceAtLeast(0.0))
    }
}

private fun addCurveDot(
    view: MixTransitionView,
    outgoing: Boolean,
    lane: MixLane,
    fader: FloatArray,
    dots: List<MixCurvePoint>?,
    f: Float,
) {
    val base = dots ?: seedCurve(fader)
    if (base.any { abs(it.x - f) < 0.04f }) return
    saveCurve(view, outgoing, lane, (base + MixCurvePoint(f, sample(fader, f))).sortedBy { it.x })
}

/**
 * Lapisan sentuh satu deck: geser di waveform memindah titik mix (menempel ke beat), ketuk garis
 * kuning menambah titik, geser titik membentuk kurva, tekan lama titik menghapusnya.
 */
@Composable
private fun DeckTouch(
    view: MixTransitionView,
    outgoing: Boolean,
    widthPx: Float,
    heightPx: Float,
    dots: List<MixCurvePoint>?,
    fader: FloatArray,
    lane: MixLane,
    onShift: (Float) -> Unit,
    onLive: (List<MixCurvePoint>?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewNow by rememberUpdatedState(view)
    val dotsNow by rememberUpdatedState(dots)
    val faderNow by rememberUpdatedState(fader)
    val laneNow by rememberUpdatedState(lane)
    fun fracOf(x: Float) = (x / widthPx - BoxStart) / (BoxEnd - BoxStart)
    fun xOf(f: Float) = widthPx * (BoxStart + (BoxEnd - BoxStart) * f)
    fun yOf(level: Float) = heightPx - heightPx / 2f * level
    fun levelAt(y: Float) = ((heightPx - y) / (heightPx / 2f)).coerceIn(0f, 1f)
    // Free drag: the mix point follows the finger exactly, no beat snapping.
    fun snapped(px: Float): Float = px
    Box(
        modifier
            .pointerInput(view.outId, view.inId, outgoing) {
                val hit = 28.dp.toPx()
                detectTapGestures(
                    onTap = { pos ->
                        val f = fracOf(pos.x)
                        if (f in 0f..1f && abs(pos.y - yOf(sample(faderNow, f))) <= hit) {
                            addCurveDot(viewNow, outgoing, laneNow, faderNow, dotsNow, f)
                        }
                    },
                    onLongPress = { pos ->
                        val pts = dotsNow
                        if (pts != null) {
                            var best = hit
                            var found = -1
                            for (i in 1 until pts.lastIndex) {
                                val d = hypot(xOf(pts[i].x) - pos.x, yOf(pts[i].y) - pos.y)
                                if (d < best) {
                                    best = d
                                    found = i
                                }
                            }
                            if (found >= 0) {
                                val next = pts.filterIndexed { index, _ -> index != found }
                                saveCurve(viewNow, outgoing, laneNow, if (next.size <= 2) null else next)
                            }
                        }
                    },
                )
            }
            .pointerInput(view.outId, view.inId, outgoing) {
                val hit = 28.dp.toPx()
                var grab = -1
                var working: List<MixCurvePoint>? = null
                var travelled = 0f
                detectDragGestures(
                    onDragStart = { pos ->
                        grab = -1
                        working = null
                        travelled = 0f
                        val pts = dotsNow
                        if (pts != null) {
                            var best = hit
                            pts.forEachIndexed { i, p ->
                                val d = hypot(xOf(p.x) - pos.x, yOf(p.y) - pos.y)
                                if (d < best) {
                                    best = d
                                    grab = i
                                }
                            }
                            if (grab >= 0) working = pts
                        }
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        val pts = working
                        if (grab >= 0 && pts != null) {
                            val nx = when (grab) {
                                0 -> 0f
                                pts.lastIndex -> 1f
                                else -> fracOf(change.position.x)
                                    .coerceIn(pts[grab - 1].x + 0.02f, pts[grab + 1].x - 0.02f)
                            }
                            val next = pts.toMutableList()
                            next[grab] = MixCurvePoint(nx, levelAt(change.position.y))
                            working = next
                            onLive(next)
                        } else {
                            travelled += amount.x
                            onShift(snapped(travelled))
                        }
                    },
                    onDragEnd = {
                        val pts = working
                        if (grab >= 0 && pts != null) {
                            saveCurve(viewNow, outgoing, laneNow, pts)
                        } else {
                            val shift = snapped(travelled)
                            if (shift == 0f) onShift(0f) else commitShift(viewNow, outgoing, shift, widthPx)
                        }
                        grab = -1
                        working = null
                    },
                    onDragCancel = {
                        grab = -1
                        working = null
                        onShift(0f)
                        onLive(null)
                    },
                )
            },
    )
}

/**
 * A deck's waveform colours taken from its cover: the most vivid colour on the
 * outside (the lows), the colour furthest from it in hue in the middle, and a
 * pale tint of the first at the core. Each is lifted so it reads on the dark
 * card whatever the sleeve; a black-and-white sleeve gets greys.
 *
 * The reference palette holds until the cover's own colours are actually
 * known, then crossfades into them — never through a stand-in palette, which
 * is what made them look like they snapped in a few seconds late. Kept per
 * cover for the process, so reopening the popup on the same blend is instant.
 */
@Composable
private fun rememberWaveColors(artworkUrl: String?): WaveColors {
    val context = LocalPlatformContext.current
    var target by remember(artworkUrl) {
        mutableStateOf(artworkUrl?.let { WaveColorCache[it] } ?: DefaultWaveColors)
    }
    LaunchedEffect(artworkUrl) {
        val url = artworkUrl ?: return@LaunchedEffect
        if (WaveColorCache[url] != null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(128)
            .forPixelAccess()
            .build()
        val bitmap = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)
            ?.image?.toImageBitmap() ?: return@LaunchedEffect
        val colors = withContext(Dispatchers.Default) { waveColorsOf(artworkMeshColors(bitmap)) }
        WaveColorCache[url] = colors
        target = colors
    }
    val fade = tween<Color>(WAVE_COLOR_FADE_MS, easing = FastOutSlowInEasing)
    val low by animateColorAsState(target.low, fade, label = "waveLow")
    val mid by animateColorAsState(target.mid, fade, label = "waveMid")
    val high by animateColorAsState(target.high, fade, label = "waveHigh")
    return WaveColors(low, mid, high)
}

/** Cover colours already worked out, by artwork URL. Two covers a blend; a handful a session. */
private val WaveColorCache = java.util.concurrent.ConcurrentHashMap<String, WaveColors>()

/** How long a deck's waveform takes to crossfade into its cover's colours. */
private const val WAVE_COLOR_FADE_MS = 900

private fun waveColorsOf(colors: List<Color>): WaveColors {
    val hsv = colors.map { hsvOf(it) }
    if (hsv.isEmpty()) return DefaultWaveColors
    val vivid = hsv.maxBy { it[1] * (0.4f + it[2]) }
    // A sleeve with no real colour in it: draw it in greys rather than tint them.
    if (vivid[1] < GREY_SATURATION) {
        return WaveColors(Color(0xFF7D7D86), Color(0xFFB9B9C2), Color(0xFFF2F2F5))
    }
    val contrast = hsv
        .filter { it !== vivid && it[1] >= GREY_SATURATION }
        .maxByOrNull { hueDistance(it[0], vivid[0]) * it[1] }
        ?.takeIf { hueDistance(it[0], vivid[0]) >= MIN_HUE_GAP }
        ?.get(0)
        // Nothing far enough round the wheel: a neighbour of the main hue, so the layers still part.
        ?: ((vivid[0] + 40f) % 360f)
    return WaveColors(
        low = Color.hsv(vivid[0], vivid[1].coerceIn(0.55f, 0.9f), 0.88f),
        mid = Color.hsv(contrast, 0.62f, 0.95f),
        high = Color.hsv(vivid[0], 0.16f, 1f),
    )
}

/** Below this saturation a colour reads as grey. */
private const val GREY_SATURATION = 0.14f

/** The least hue gap, in degrees, that keeps the mids apart from the lows. */
private const val MIN_HUE_GAP = 35f

private fun hueDistance(a: Float, b: Float): Float {
    val d = kotlin.math.abs(a - b) % 360f
    return if (d > 180f) 360f - d else d
}

/** [color] as hue (degrees), saturation and value. */
private fun hsvOf(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val hue = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * ((b - r) / delta + 2f)
        else -> 60f * ((r - g) / delta + 4f)
    }.let { if (it < 0f) it + 360f else it }
    return floatArrayOf(hue, if (max == 0f) 0f else delta / max, max)
}

/** One mirrored column of a waveform layer. */
private fun DrawScope.bar(x: Float, width: Float, centre: Float, extent: Float, color: Color) {
    if (extent <= 0.3f) return
    drawRect(color, topLeft = Offset(x, centre - extent), size = Size(width, extent * 2f))
}

/** [curve] read at [at] 0..1, linearly between its samples. */
private fun sample(curve: FloatArray, at: Float): Float {
    if (curve.isEmpty()) return 1f
    val position = at * (curve.size - 1)
    val index = position.toInt().coerceIn(0, curve.size - 1)
    val next = (index + 1).coerceAtMost(curve.size - 1)
    return curve[index] + (curve[next] - curve[index]) * (position - index)
}

private fun formatDeckDuration(ms: Long): String {
    if (ms <= 0L) return ""
    val seconds = ms / 1000
    return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
}

class Camelot(val code: String, val color: Color)

/** Pitch classes as the analyzer spells them, sharps and flats both. */
private val PitchClasses = mapOf(
    "C" to 0, "C♯" to 1, "D♭" to 1, "D" to 2, "D♯" to 3, "E♭" to 3, "E" to 4, "F" to 5,
    "F♯" to 6, "G♭" to 6, "G" to 7, "G♯" to 8, "A♭" to 8, "A" to 9, "A♯" to 10, "B♭" to 10, "B" to 11,
)

/** Camelot wheel numbers by pitch class: major keys are the B ring, minor keys the A ring. */
private val MajorCamelot = intArrayOf(8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1)
private val MinorCamelot = intArrayOf(5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10)

/** The wheel's hue for each number, 1 through 12. */
private val CamelotHues = floatArrayOf(165f, 135f, 100f, 55f, 30f, 10f, 345f, 310f, 280f, 245f, 215f, 190f)

/** "F minor" → 4A, tinted the way DJ software colours its key wheel; null for a key it cannot read. */
fun camelotOf(key: String): Camelot? {
    val parts = key.trim().replace('#', '♯').replace('b', '♭').split(' ')
    if (parts.size != 2) return null
    val pitch = PitchClasses[parts[0].replaceFirstChar { it.uppercase() }] ?: return null
    val minor = when (parts[1].lowercase(Locale.ROOT)) {
        "minor" -> true
        "major" -> false
        else -> return null
    }
    val number = if (minor) MinorCamelot[pitch] else MajorCamelot[pitch]
    val hue = CamelotHues[number - 1]
    val color = if (minor) Color.hsv(hue, 0.32f, 0.93f) else Color.hsv(hue, 0.62f, 0.9f)
    return Camelot("$number${if (minor) "A" else "B"}", color)
}

/**
 * Whether the mix popup has been asked for. Set by tapping the "Mixing" label
 * under the scrubber, cleared on dismiss. One player per process, so one flag.
 */
object MixViewRequest {
    var open by mutableStateOf(false)
}

/**
 * Shows [MixViewPopup] while [MixViewRequest] asks for it. Stays up past the
 * end of the blend, on its last frame, until dismissed — a blend can be over in
 * a few seconds, and the popup closing on its own under a reader is worse.
 *
 * Collects everything itself, so a blend's waveforms arriving recompose this
 * and not the player it is mounted in.
 */
@Composable
internal fun MixViewOverlay(hazeState: HazeState) {
    val view by PlayerSettings.smartMixView.collectAsStateWithLifecycle()
    val preview by PlayerSettings.mixPreview.collectAsStateWithLifecycle()
    val previewPlaying by PlayerSettings.mixPreviewPlaying.collectAsStateWithLifecycle()
    var held by remember { mutableStateOf<MixTransitionView?>(null) }
    val open = MixViewRequest.open
    val current = view
    LaunchedEffect(current, open) {
        if (current != null) {
            held = current
        } else if (!open) {
            // Kept through the close animation, then let go.
            delay(240)
            held = null
        }
    }
    // The controller lays the next blend out for the editor only while it is open.
    LaunchedEffect(open) { PlayerSettings.setMixEditorWanted(open) }
    DisposableEffect(Unit) { onDispose { PlayerSettings.setMixEditorWanted(false) } }
    // Nothing to show: a tap that raced the blend's end, or a stale request. The preview
    // comes a tick after the request, so it is given a moment before the request is dropped.
    LaunchedEffect(open, held, current, preview) {
        if (open && held == null && current == null && preview == null) {
            delay(2_500)
            MixViewRequest.open = false
        }
    }
    PlayerBackHandler(enabled = open) { MixViewRequest.open = false }
    val shown = held ?: preview ?: return
    MixViewPopup(
        view = shown,
        visible = open,
        live = current != null || previewPlaying,
        hazeState = hazeState,
        onDismiss = { MixViewRequest.open = false },
    )
}
