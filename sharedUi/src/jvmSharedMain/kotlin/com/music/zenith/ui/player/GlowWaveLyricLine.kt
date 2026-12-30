/*
 * Word animation adapted from Morphe (Copyright 2026 Morphe),
 * https://github.com/MorpheApp/morphe-patches, GPLv3.
 * Modified and rewritten for Compose in Zenith. See NOTICE-lyrics-animation.txt.
 */
package com.music.zenith.ui.player

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextMotion
import com.music.zenith.data.lyrics.LyricLine
import kotlin.math.PI
import kotlin.math.exp

/** One independently animated word, or one letter of a held word. */
private class WavePiece(
    val layout: TextLayoutResult,
    val x: Float,
    val y: Float,
    val word: Int,
    val from: Int,
    val to: Int,
    val rtl: Boolean,
    val emphasis: WaveEmphasis?,
)

private class WaveEmphasis(
    val delayMs: Float,
    val holdSec: Float,
    val responseSec: Float,
    val amplitude: Float,
    val glow: Float,
    /** -1 for the first letter, 1 for the last. */
    val side: Float,
)

private fun Char.isRightToLeft(): Boolean =
    code in 0x0590..0x08FF || code in 0xFB1D..0xFEFF

/** Scripts whose letters join or stack must not be drawn one by one. */
private fun Char.canStandAlone(): Boolean =
    !isSurrogate() && (code < 0x0590 || code >= 0x3000)

private fun spring(seconds: Float, response: Float): Float {
    if (seconds <= 0f) return 0f
    val x = (2.0 * PI).toFloat() * seconds / response
    return 1f - (1f + x) * exp(-x)
}

/** Glow strength over the life of one letter: quick rise, long release. */
private fun glowCurve(t: Float): Float = when {
    t <= 0f || t >= 1f -> 0f
    t < 0.15f -> 0.8f * (t / 0.15f)
    t < 0.30f -> 0.8f + 0.2f * ((t - 0.15f) / 0.15f)
    t < 0.60f -> 1f - 0.7f * ((t - 0.30f) / 0.30f)
    else -> 0.3f * ((1f - t) / 0.40f)
}

private fun buildPieces(
    line: LyricLine,
    layout: TextLayoutResult,
    style: TextStyle,
    measurer: TextMeasurer,
): List<WavePiece> {
    val text = layout.layoutInput.text.text
    val spans = line.wordSpans
    val pieces = ArrayList<WavePiece>()

    fun add(from: Int, to: Int, word: Int, emphasis: WaveEmphasis?) {
        val piece = measurer.measure(
            text = text.substring(from, to),
            // Sub-pixel glyph placement, so slow movement does not snap.
            style = style.copy(textMotion = TextMotion.Animated),
            softWrap = false,
            maxLines = 1,
        )
        var left = Float.MAX_VALUE
        for (index in from until to) left = minOf(left, layout.getBoundingBox(index).left)
        val baseline = layout.getLineBaseline(layout.getLineForOffset(from))
        val wordStart = spans[word].first
        pieces += WavePiece(
            layout = piece,
            x = left,
            y = baseline - piece.firstBaseline,
            word = word,
            from = from - wordStart,
            to = to - wordStart,
            rtl = text[from].isRightToLeft(),
            emphasis = emphasis,
        )
    }

    for (index in line.words.indices) {
        // Punctuation between words travels with the word before it.
        var start = if (index == 0) 0 else spans[index].first.coerceIn(0, text.length)
        var end = spans.getOrNull(index + 1)?.first?.coerceIn(0, text.length) ?: text.length
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        if (start >= end) continue

        val word = line.words[index]
        val duration = word.endMs - word.startMs
        val count = end - start
        val oneRow = layout.getLineForOffset(start) == layout.getLineForOffset(end - 1)
        val held = oneRow && duration >= 1000L && count <= 7 &&
            (start until end).all { text[it].canStandAlone() }

        if (held) {
            val seconds = duration / 1000f
            val delay = minOf(seconds / count * 0.4f, 0.4f)
            val half = maxOf(1f, (count - 1) / 2f)
            for (letter in 0 until count) {
                add(
                    start + letter,
                    start + letter + 1,
                    index,
                    WaveEmphasis(
                        delayMs = (letter + 1) * delay * 1000f,
                        holdSec = 2f * seconds / count,
                        responseSec = seconds.coerceAtMost(3f),
                        amplitude = (seconds - 1f).coerceIn(0f, 1f),
                        glow = 0.45f * ((seconds - 1f) / 0.5f).coerceIn(0f, 1f),
                        side = (letter - (count - 1) / 2f) / half,
                    ),
                )
            }
        } else {
            // A word wrapped over two rows is drawn row by row.
            var from = start
            while (from < end) {
                val row = layout.getLineForOffset(from)
                var to = from + 1
                while (to < end && layout.getLineForOffset(to) == row) to++
                add(from, to, index, null)
                from = to
            }
        }
    }
    return pieces
}

@Composable
internal fun GlowWaveLyricLine(
    line: LyricLine,
    clock: MutableLongState,
    style: TextStyle,
    dimAlpha: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    var layout by remember(line, style) { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer()
    val pieces = remember(line, layout) {
        layout?.let { buildPieces(line, it, style, measurer) }.orEmpty()
    }
    // Stops changing outside the line's window, so idle lines do not redraw.
    val position = remember(line, clock) {
        derivedStateOf { clock.longValue.coerceIn(line.timeMs - 1, line.endMs + 6000) }
    }

    Text(
        text = line.text,
        style = style.copy(textMotion = TextMotion.Animated),
        color = Color.Transparent,
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            val now = position.value
            val em = style.fontSize.toPx()
            val lit = color
            val unlit = color.copy(alpha = color.alpha * dimAlpha)
            val settle = 1f - ((now - line.endMs) / 600f).coerceIn(0f, 1f)

            for (piece in pieces) {
                val word = line.words[piece.word]
                val progress = ((word.charsSungAt(now) - piece.from) / (piece.to - piece.from))
                    .coerceIn(0f, 1f)

                val rise = ((now - word.startMs) / maxOf(300L, word.endMs - word.startMs).toFloat())
                    .coerceIn(0f, 1f)
                var dy = -0.05f * em * rise * rise * (3f - 2f * rise) * settle
                var dx = 0f
                var grow = 1f
                var glow = 0f

                piece.emphasis?.let {
                    val seconds = (now - word.startMs - it.delayMs) / 1000f
                    val lift = spring(seconds, it.responseSec)
                    val pulse = lift * (1f - spring(seconds - it.holdSec, it.responseSec))
                    grow = 1f + 0.1f * it.amplitude * pulse
                    dx = it.side * 0.05f * em * it.amplitude * pulse
                    dy -= (0.05f * it.amplitude * pulse + 0.035f * lift * settle) * em
                    glow = it.glow * glowCurve(seconds / (it.holdSec + 2f * it.responseSec))
                }

                val width = piece.layout.size.width.toFloat()
                val soft = em * 0.3f
                val edge = progress * (width + 2f * soft) - soft
                val brush = if (piece.rtl) {
                    Brush.horizontalGradient(
                        colors = listOf(unlit, lit),
                        startX = width - edge - soft,
                        endX = width - edge + soft,
                    )
                } else {
                    Brush.horizontalGradient(
                        colors = listOf(lit, unlit),
                        startX = edge - soft,
                        endX = edge + soft,
                    )
                }
                val shadow = if (glow > 0.01f) {
                    Shadow(color = lit.copy(alpha = glow), blurRadius = em * 0.15f)
                } else {
                    Shadow.None
                }

                withTransform({
                    translate(left = dx, top = dy)
                    scale(
                        scaleX = grow,
                        scaleY = grow,
                        pivot = Offset(
                            piece.x + width / 2f,
                            piece.y + piece.layout.size.height / 2f,
                        ),
                    )
                }) {
                    drawText(
                        textLayoutResult = piece.layout,
                        brush = brush,
                        topLeft = Offset(piece.x, piece.y),
                        shadow = shadow,
                    )
                }
            }
        },
    )
}