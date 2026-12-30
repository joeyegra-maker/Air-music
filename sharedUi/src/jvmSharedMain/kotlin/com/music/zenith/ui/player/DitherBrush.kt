package com.music.zenith.ui.player

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import kotlin.random.Random

private const val DITHER_SIZE = 64

/** Butiran putih 0..3 level yang diulang, untuk memecah pita warna pada gradien gelap. */
internal val DITHER_BRUSH: ShaderBrush by lazy {
    val bitmap = ImageBitmap(DITHER_SIZE, DITHER_SIZE)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply { isAntiAlias = false }
    val random = Random(7)
    for (y in 0 until DITHER_SIZE) {
        for (x in 0 until DITHER_SIZE) {
            paint.color = Color.White.copy(alpha = random.nextInt(4) / 255f)
            canvas.drawRect(Rect(x.toFloat(), y.toFloat(), x + 1f, y + 1f), paint)
        }
    }
    ShaderBrush(ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated))
}