package com.music.zenith.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private val ink = SolidColor(Color.Black)

private fun builder(name: String) = ImageVector.Builder(
    name = name, defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
)

/** Badan speaker dengan sudut membulat, lebar 10.5 mulai dari [x]. */
private fun PathBuilder.speakerBody(x: Float) {
    moveTo(x + 1.2f, 8.6f)
    lineTo(x + 4.2f, 8.6f)
    lineTo(x + 8.8f, 4.5f)
    curveTo(x + 9.5f, 3.9f, x + 10.5f, 4.4f, x + 10.5f, 5.3f)
    lineTo(x + 10.5f, 18.7f)
    curveTo(x + 10.5f, 19.6f, x + 9.5f, 20.1f, x + 8.8f, 19.5f)
    lineTo(x + 4.2f, 15.4f)
    lineTo(x + 1.2f, 15.4f)
    curveTo(x + 0.5f, 15.4f, x, 14.9f, x, 14.2f)
    lineTo(x, 9.8f)
    curveTo(x, 9.1f, x + 0.5f, 8.6f, x + 1.2f, 8.6f)
    close()
}

/** Speaker tanpa gelombang: ujung kiri slider volume. */
val SpeakerMutedEndIcon: ImageVector by lazy {
    builder("bc_speaker_fill").apply {
        path(fill = ink) { speakerBody(7f) }
    }.build()
}

/** Speaker dengan tiga gelombang: ujung kanan slider volume. */
val SpeakerLoudEndIcon: ImageVector by lazy {
    builder("bc_speaker_wave_3").apply {
        path(fill = ink) { speakerBody(0.5f) }
        path(stroke = ink, strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round) {
            moveTo(13.8f, 9.2f)
            arcTo(4f, 4f, 0f, false, true, 13.8f, 14.8f)
            moveTo(16.3f, 6.7f)
            arcTo(7.5f, 7.5f, 0f, false, true, 16.3f, 17.3f)
            moveTo(18.8f, 4.2f)
            arcTo(11f, 11f, 0f, false, true, 18.8f, 19.8f)
        }
    }.build()
}