package com.music.zenith.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.music.zenith.ui.rememberIsForeground
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import android.graphics.Canvas as NativeCanvas

internal enum class ParticlePreset(val label: String, val count: Int) {
    OFF("Off", 0),
    LIGHT_SNOW("Little snow", 45),
    SNOW("Snow", 120),
    HEAVY_SNOW("Heavy snow", 250),
    LIGHT_RAIN("Little rain", 60),
    RAIN("Rain", 150),
    HEAVY_RAIN("Heavy rain", 300),
    SAKURA("Sakura", 36),
    LEAVES("Autumn leaves", 24),
    FIREFLIES("Fireflies", 34),
    EMBERS("Embers", 70),
    BUBBLES("Bubbles", 22),
    BALLS("Bouncing balls", 14),
    IMAGE("My image", 24),

    // Stored by ordinal in saved designs: only ever append here.
    BUTTERFLIES("Butterflies", 9),
    FOG("Mist", 14),
    BOKEH("Bokeh lights", 26),
    STARS("Twinkling stars", 70),
    SHOOTING_STARS("Shooting stars", 6),
    SPARKLES("Sparkles", 36),
    DUST("Golden dust", 110),
    MUSIC_NOTES("Music notes", 18),
    HEARTS("Hearts", 22),
    CONFETTI("Confetti", 80),
    FEATHERS("Feathers", 14),
}

internal data class ParticleConfig(
    val preset: Int = 0,
    val amount: Float = 1f,
    val size: Float = 1f,
    val speed: Float = 1f,
    val wind: Float = 0f,
    val motion: Int = 0,
    val image: String? = null,
) {
    val kind: ParticlePreset get() = ParticlePreset.entries.getOrElse(preset) { ParticlePreset.OFF }
}

private enum class Move { SNOW, RAIN, TUMBLE, FIREFLY, EMBER, BUBBLE, BOUNCE, FLOAT, BUTTERFLY, DRIFT, TWINKLE, METEOR }

private fun moveOf(config: ParticleConfig): Move = when (config.kind) {
    ParticlePreset.LIGHT_RAIN, ParticlePreset.RAIN, ParticlePreset.HEAVY_RAIN -> Move.RAIN
    ParticlePreset.SAKURA, ParticlePreset.LEAVES -> Move.TUMBLE
    ParticlePreset.FIREFLIES -> Move.FIREFLY
    ParticlePreset.EMBERS -> Move.EMBER
    ParticlePreset.BUBBLES -> Move.BUBBLE
    ParticlePreset.BALLS -> Move.BOUNCE
    ParticlePreset.BUTTERFLIES -> Move.BUTTERFLY
    ParticlePreset.FOG -> Move.DRIFT
    ParticlePreset.BOKEH, ParticlePreset.DUST -> Move.FLOAT
    ParticlePreset.STARS, ParticlePreset.SPARKLES -> Move.TWINKLE
    ParticlePreset.SHOOTING_STARS -> Move.METEOR
    ParticlePreset.MUSIC_NOTES, ParticlePreset.HEARTS -> Move.BUBBLE
    ParticlePreset.CONFETTI, ParticlePreset.FEATHERS -> Move.TUMBLE
    ParticlePreset.IMAGE -> when (config.motion) {
        1 -> Move.BUBBLE
        2 -> Move.FLOAT
        3 -> Move.BOUNCE
        else -> Move.TUMBLE
    }
    else -> Move.SNOW
}

private class Particle(val z: Float, val variant: Int) {
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var angle = Random.nextFloat() * 360f
    var spin = (Random.nextFloat() - 0.5f) * 120f
    var phase = Random.nextFloat() * 6.28f
    var flip = Random.nextFloat() * 6.28f
    var life = Random.nextFloat()
    var squash = 0f
}

private class Splash(val x: Float, val y: Float, val z: Float) {
    var age = 0f
}

private class ParticleSim(private val move: Move, count: Int) {
    // Sorted far to near, so closer particles are painted over distant ones.
    private val items = List(count) {
        val r = Random.nextFloat()
        Particle(0.25f + 0.75f * r * r, Random.nextInt(12))
    }.sortedBy { it.z }
    private val splashes = ArrayList<Splash>()
    private val matrix = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var w = 0f
    private var h = 0f
    private var time = 0f

    private val unit get() = w / 400f

    fun resize(width: Float, height: Float) {
        if (width == w && height == h) return
        w = width
        h = height
        items.forEach { spawn(it, initial = true) }
    }

    private fun spawn(p: Particle, initial: Boolean) {
        p.x = Random.nextFloat() * w
        p.y = when {
            initial -> Random.nextFloat() * h
            move == Move.EMBER || move == Move.BUBBLE -> h + Random.nextFloat() * h * 0.15f
            else -> -Random.nextFloat() * h * 0.15f - 30f * unit
        }
        p.vx = (Random.nextFloat() - 0.5f) * 140f * unit
        p.vy = if (move == Move.BOUNCE) 0f else (Random.nextFloat() - 0.5f) * 30f * unit
        p.life = if (initial) Random.nextFloat() else 1f
        when (move) {
            Move.DRIFT -> p.y = h * (0.4f + Random.nextFloat() * 0.6f)
            Move.TWINKLE -> p.y = Random.nextFloat() * h * 0.8f
            Move.METEOR -> {
                p.x = w * (0.2f + Random.nextFloat())
                p.y = Random.nextFloat() * h * 0.4f
                // A negative life is the wait before the next streak.
                p.life = -Random.nextFloat() * 7f
            }
            else -> Unit
        }
    }

    fun step(dt: Float, wind: Float, tilt: Float) {
        if (w <= 0f) return
        time += dt
        val u = unit
        // Layered sines give gusts that never visibly repeat.
        val gust = (wind * 160f + sin(time * 0.37f) * 22f + sin(time * 1.13f + 1.7f) * 12f + tilt * 60f) * u
        val margin = if (move == Move.DRIFT) 320f * u else 40f * u
        items.forEach { p ->
            val d = p.z
            when (move) {
                Move.SNOW -> {
                    p.x += (gust * d + sin(p.phase + time * (0.8f + d)) * 20f * u * d) * dt
                    p.y += (28f + 80f * d) * u * dt
                    p.angle += p.spin * 0.4f * dt
                }
                Move.RAIN -> {
                    p.vx = gust * d * 2.5f
                    p.vy = (650f + 750f * d) * u
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    val floor = h * (0.78f + 0.22f * d)
                    if (p.y > floor) {
                        if (d > 0.5f && splashes.size < 60) splashes.add(Splash(p.x, floor, d))
                        spawn(p, initial = false)
                    }
                }
                Move.TUMBLE -> {
                    p.flip += dt * (1.2f + d * 2.2f)
                    p.angle += p.spin * dt
                    p.x += (gust * d * 1.4f + sin(p.phase + time * 1.4f) * 45f * u * d) * dt
                    p.y += (25f + 60f * d) * u * (0.6f + 0.6f * abs(cos(p.flip))) * dt
                }
                Move.FIREFLY, Move.FLOAT -> {
                    p.vx = (p.vx + (Random.nextFloat() - 0.5f) * 260f * u * dt) * (1f - 0.6f * dt)
                    p.vy = (p.vy + (Random.nextFloat() - 0.5f) * 260f * u * dt) * (1f - 0.6f * dt)
                    p.x += (p.vx + gust * 0.25f) * d * dt
                    p.y += (p.vy + sin(p.phase + time) * 10f * u) * d * dt
                    p.angle += p.spin * 0.25f * dt
                    if (p.y < -margin) p.y = h + margin
                    if (p.y > h + margin) p.y = -margin
                }
                Move.EMBER -> {
                    p.x += (gust * d + sin(p.phase + time * 3f) * 28f * u) * dt
                    p.y -= (45f + 100f * d) * u * dt
                    p.life -= dt * 0.22f
                    if (p.life <= 0f) spawn(p, initial = false)
                }
                Move.BUBBLE -> {
                    p.x += (gust * d * 0.6f + sin(p.phase + time * 2f) * 16f * u) * dt
                    p.y -= (25f + 55f * d) * u * dt
                    p.angle = sin(p.phase + time) * 12f
                }
                Move.BUTTERFLY -> {
                    p.vx = (p.vx + (Random.nextFloat() - 0.5f) * 520f * u * dt).coerceIn(-90f * u, 90f * u)
                    p.vy = (p.vy + (Random.nextFloat() - 0.5f) * 420f * u * dt).coerceIn(-55f * u, 55f * u)
                    p.x += (p.vx + gust * 0.2f) * d * dt
                    p.y += (p.vy + sin(time * 7f + p.phase) * 38f * u) * d * dt
                    if (p.y < h * 0.05f) p.vy = abs(p.vy)
                    if (p.y > h * 0.95f) p.vy = -abs(p.vy)
                }
                Move.DRIFT -> {
                    p.x += ((10f + 24f * d) * u + gust * 0.2f) * dt
                    p.y += sin(time * 0.3f + p.phase) * 5f * u * dt
                }
                Move.TWINKLE -> {
                    p.life -= dt * (0.2f + 0.35f * d)
                    if (p.life <= 0f) spawn(p, initial = false)
                }
                Move.METEOR -> {
                    p.life += dt
                    if (p.life > 0f) {
                        p.x -= (520f + 300f * d) * u * dt
                        p.y += (260f + 150f * d) * u * dt
                    }
                    if (p.life > 1.1f) spawn(p, initial = false)
                }
                Move.BOUNCE -> {
                    p.vy += 900f * u * dt
                    p.x += (p.vx + gust * 0.3f) * d * dt
                    p.y += p.vy * d * dt
                    p.angle += p.vx / u * dt
                    p.squash = (p.squash - dt * 5f).coerceAtLeast(0f)
                    val floor = h * (0.84f + 0.13f * d)
                    if (p.y > floor) {
                        p.y = floor
                        p.squash = (abs(p.vy) / (900f * u)).coerceAtMost(1f)
                        p.vy = -abs(p.vy) * 0.8f
                        if (abs(p.vy) < 140f * u) p.vy = -(500f + Random.nextFloat() * 420f) * u
                    }
                    if ((p.x < 0f && p.vx < 0f) || (p.x > w && p.vx > 0f)) p.vx = -p.vx
                }
            }
            if (move != Move.BOUNCE && move != Move.METEOR) {
                if (p.x < -margin) p.x += w + margin * 2f
                if (p.x > w + margin) p.x -= w + margin * 2f
            }
            val gone = when (move) {
                Move.SNOW, Move.TUMBLE -> p.y > h + margin
                Move.EMBER, Move.BUBBLE -> p.y < -margin
                else -> false
            }
            if (gone) spawn(p, initial = false)
        }
        splashes.forEach { it.age += dt }
        splashes.removeAll { it.age > 0.28f }
    }

    fun draw(canvas: NativeCanvas, sprites: List<Bitmap>, kind: ParticlePreset, size: Float) {
        if (sprites.isEmpty()) return
        val u = unit
        val additive = when (kind) {
            ParticlePreset.FIREFLIES, ParticlePreset.EMBERS, ParticlePreset.BOKEH, ParticlePreset.STARS,
            ParticlePreset.SPARKLES, ParticlePreset.SHOOTING_STARS, ParticlePreset.DUST,
            -> true
            else -> false
        }
        paint.xfermode = if (additive) PorterDuffXfermode(PorterDuff.Mode.ADD) else null
        items.forEach { p ->
            val d = p.z
            var sprite = sprites[p.variant % sprites.size]
            var extent: Float
            var sx = 1f
            var sy = 1f
            var angle = p.angle
            var alpha = 0.45f + 0.55f * d
            when (kind) {
                ParticlePreset.LIGHT_SNOW, ParticlePreset.SNOW, ParticlePreset.HEAVY_SNOW -> {
                    val crystal = d > 0.7f && p.variant % 3 == 0
                    sprite = sprites[if (crystal) 1 else 0]
                    extent = (3f + 10f * d) * if (crystal) 1.5f else 1f
                    // Very close flakes drift out of focus.
                    if (d > 0.93f && !crystal) {
                        extent *= 2.2f
                        alpha = 0.45f
                    }
                }
                ParticlePreset.LIGHT_RAIN, ParticlePreset.RAIN, ParticlePreset.HEAVY_RAIN -> {
                    extent = 16f + 34f * d
                    sx = 0.6f + 0.5f * d
                    angle = -Math.toDegrees(kotlin.math.atan2(p.vx.toDouble(), p.vy.toDouble())).toFloat()
                    alpha = 0.2f + 0.5f * d
                }
                ParticlePreset.SAKURA -> extent = 7f + 13f * d
                ParticlePreset.LEAVES -> extent = 12f + 20f * d
                ParticlePreset.FIREFLIES -> {
                    val pulse = sin(time * 1.6f + p.phase * 3f) * 0.5f + 0.5f
                    extent = 10f + 18f * d
                    alpha = 0.1f + 0.9f * pulse * pulse
                }
                ParticlePreset.EMBERS -> {
                    extent = 4f + 9f * d
                    alpha = (p.life * (0.75f + 0.25f * sin(time * 17f + p.phase * 9f))).coerceIn(0f, 1f)
                }
                ParticlePreset.BUBBLES -> {
                    extent = 14f + 34f * d
                    sx = 1f + sin(time * 4f + p.phase) * 0.035f
                    sy = 2f - sx
                }
                ParticlePreset.BALLS -> extent = 16f + 20f * d
                ParticlePreset.BUTTERFLIES -> {
                    extent = 20f + 20f * d
                    // Wings folding and opening, seen from above.
                    sx = 0.15f + 0.85f * abs(sin(time * 13f + p.phase * 2f))
                    angle = (p.vx / u * 0.3f).coerceIn(-30f, 30f)
                }
                ParticlePreset.FOG -> {
                    extent = 110f + 90f * d
                    sx = 1.3f
                    angle = 0f
                    alpha = 0.16f + 0.16f * d
                }
                ParticlePreset.BOKEH -> {
                    extent = 18f + 60f * d
                    alpha = 0.1f + 0.28f * (sin(time * 0.8f + p.phase * 3f) * 0.5f + 0.5f)
                }
                ParticlePreset.STARS -> {
                    extent = 5f + 11f * d
                    angle = 0f
                    alpha = (sin(p.life * 3.14f) * (0.75f + 0.25f * sin(time * 5f + p.phase * 7f))).coerceIn(0f, 1f)
                }
                ParticlePreset.SPARKLES -> {
                    val burst = sin(p.life * 3.14f).coerceIn(0f, 1f)
                    extent = 10f + 22f * d
                    sx = burst
                    sy = burst
                    angle = p.life * 90f
                    alpha = burst
                }
                ParticlePreset.SHOOTING_STARS -> {
                    if (p.life < 0f) return@forEach
                    extent = 70f + 70f * d
                    angle = 63f
                    alpha = sin(p.life / 1.1f * 3.14f).coerceIn(0f, 1f)
                }
                ParticlePreset.DUST -> {
                    extent = 2f + 6f * d
                    alpha = 0.2f + 0.6f * abs(sin(time + p.phase))
                }
                ParticlePreset.MUSIC_NOTES -> extent = 16f + 22f * d
                ParticlePreset.HEARTS -> extent = 12f + 22f * d
                ParticlePreset.CONFETTI -> extent = 8f + 9f * d
                ParticlePreset.FEATHERS -> extent = 24f + 28f * d
                else -> extent = 18f + 38f * d
            }
            if (move == Move.TUMBLE) {
                val c = cos(p.flip)
                sx *= if (abs(c) < 0.15f) 0.15f else c
            }
            if (move == Move.BOUNCE) {
                sx *= 1f + p.squash * 0.25f
                sy *= 1f - p.squash * 0.25f
            }
            val scale = extent * u * size / sprite.height
            matrix.reset()
            matrix.postTranslate(-sprite.width / 2f, -sprite.height / 2f)
            matrix.postScale(scale * sx, scale * sy)
            matrix.postRotate(angle)
            matrix.postTranslate(p.x, p.y)
            paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
            canvas.drawBitmap(sprite, matrix, paint)
        }
        splashes.forEach { s ->
            val t = s.age / 0.28f
            val r = (2f + 9f * t) * u * s.z * size
            ring.strokeWidth = u * s.z
            ring.color = 0xFFDDEBFF.toInt()
            ring.alpha = ((1f - t) * 150f).toInt()
            canvas.drawOval(s.x - r, s.y - r * 0.3f, s.x + r, s.y + r * 0.3f, ring)
        }
    }
}

private fun sprite(width: Int, height: Int, draw: NativeCanvas.(Paint) -> Unit): Bitmap =
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        NativeCanvas(it).draw(Paint(Paint.ANTI_ALIAS_FLAG))
    }

private fun glow(colors: IntArray, stops: FloatArray): Bitmap = sprite(64, 64) { paint ->
    paint.shader = RadialGradient(32f, 32f, 32f, colors, stops, Shader.TileMode.CLAMP)
    drawCircle(32f, 32f, 32f, paint)
}

private fun flake(): Bitmap = sprite(96, 96) { paint ->
    paint.color = 0xFFF4FAFF.toInt()
    paint.strokeWidth = 5f
    paint.strokeCap = Paint.Cap.ROUND
    repeat(6) {
        save()
        rotate(it * 60f, 48f, 48f)
        drawLine(48f, 48f, 48f, 6f, paint)
        drawLine(48f, 24f, 37f, 13f, paint)
        drawLine(48f, 24f, 59f, 13f, paint)
        restore()
    }
}

private fun streak(): Bitmap = sprite(6, 128) { paint ->
    paint.shader = LinearGradient(
        0f, 0f, 0f, 128f, 0x00CFE3FF, 0xFFE8F2FF.toInt(), Shader.TileMode.CLAMP,
    )
    drawRoundRect(1.5f, 0f, 4.5f, 128f, 1.5f, 1.5f, paint)
}

private fun petal(light: Int, dark: Int): Bitmap = sprite(64, 80) { paint ->
    val path = Path().apply {
        moveTo(32f, 78f)
        cubicTo(2f, 56f, 0f, 16f, 22f, 4f)
        lineTo(32f, 14f)
        lineTo(42f, 4f)
        cubicTo(64f, 16f, 62f, 56f, 32f, 78f)
        close()
    }
    paint.shader = LinearGradient(32f, 0f, 32f, 80f, light, dark, Shader.TileMode.CLAMP)
    drawPath(path, paint)
}

private fun leaf(light: Int, dark: Int): Bitmap = sprite(64, 96) { paint ->
    val path = Path().apply {
        moveTo(32f, 2f)
        cubicTo(70f, 28f, 62f, 66f, 32f, 82f)
        cubicTo(2f, 66f, -6f, 28f, 32f, 2f)
        close()
    }
    paint.shader = LinearGradient(0f, 0f, 64f, 82f, light, dark, Shader.TileMode.CLAMP)
    drawPath(path, paint)
    paint.shader = null
    paint.color = 0x885A2A0A.toInt()
    paint.strokeWidth = 2.5f
    drawLine(32f, 10f, 32f, 94f, paint)
    listOf(28f, 44f, 60f).forEach { y ->
        drawLine(32f, y, 16f, y - 12f, paint)
        drawLine(32f, y, 48f, y - 12f, paint)
    }
}

private fun bubble(): Bitmap = sprite(128, 128) { paint ->
    paint.shader = RadialGradient(
        64f, 64f, 63f,
        intArrayOf(0x00FFFFFF, 0x12BFE9FF, 0x66C9B6FF, 0xCCE8FBFF.toInt(), 0x00FFFFFF),
        floatArrayOf(0f, 0.65f, 0.88f, 0.96f, 1f),
        Shader.TileMode.CLAMP,
    )
    drawCircle(64f, 64f, 63f, paint)
    paint.shader = null
    paint.color = 0xDDFFFFFF.toInt()
    drawOval(30f, 24f, 56f, 42f, paint)
    paint.color = 0x77FFFFFF
    drawCircle(92f, 94f, 6f, paint)
}

private fun ball(light: Int, dark: Int): Bitmap = sprite(96, 96) { paint ->
    paint.shader = RadialGradient(34f, 30f, 72f, light, dark, Shader.TileMode.CLAMP)
    drawCircle(48f, 48f, 46f, paint)
    paint.shader = null
    paint.color = 0x99FFFFFF.toInt()
    drawOval(24f, 18f, 44f, 32f, paint)
}

private fun userImage(path: String): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 256) sample *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

private fun spritesFor(kind: ParticlePreset, image: String?): List<Bitmap> = when (kind) {
    ParticlePreset.OFF -> emptyList()
    ParticlePreset.LIGHT_SNOW, ParticlePreset.SNOW, ParticlePreset.HEAVY_SNOW -> listOf(
        glow(intArrayOf(-1, 0xCCF2F8FF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.45f, 1f)),
        flake(),
    )
    ParticlePreset.LIGHT_RAIN, ParticlePreset.RAIN, ParticlePreset.HEAVY_RAIN -> listOf(streak())
    ParticlePreset.SAKURA -> listOf(
        petal(0xFFFFE3EC.toInt(), 0xFFF48FB1.toInt()),
        petal(0xFFFFF4F7.toInt(), 0xFFF8BBD0.toInt()),
    )
    ParticlePreset.LEAVES -> listOf(
        leaf(0xFFFFB347.toInt(), 0xFFC1440E.toInt()),
        leaf(0xFFE8C547.toInt(), 0xFFB5651D.toInt()),
        leaf(0xFFD9542B.toInt(), 0xFF7B1F0C.toInt()),
    )
    ParticlePreset.FIREFLIES -> listOf(
        glow(intArrayOf(-1, 0xFFE6FF7A.toInt(), 0x55B6E83A, 0x00B6E83A), floatArrayOf(0f, 0.14f, 0.4f, 1f)),
    )
    ParticlePreset.EMBERS -> listOf(
        glow(intArrayOf(0xFFFFF3C4.toInt(), 0xFFFF8A1F.toInt(), 0x55FF3D00, 0x00FF3D00), floatArrayOf(0f, 0.25f, 0.55f, 1f)),
    )
    ParticlePreset.BUBBLES -> listOf(bubble())
    ParticlePreset.BALLS -> listOf(
        ball(0xFFFF8A80.toInt(), 0xFFB71C1C.toInt()),
        ball(0xFF82B1FF.toInt(), 0xFF0D47A1.toInt()),
        ball(0xFFFFE57F.toInt(), 0xFFFF6F00.toInt()),
    )
    ParticlePreset.IMAGE -> listOfNotNull(image?.let(::userImage))
    ParticlePreset.BUTTERFLIES -> listOf(
        butterfly(0xFFFFB300.toInt(), 0xFFE65100.toInt()),
        butterfly(0xFF81D4FA.toInt(), 0xFF1565C0.toInt()),
        butterfly(0xFFF8BBD0.toInt(), 0xFF8E24AA.toInt()),
    )
    ParticlePreset.FOG -> List(3) { mist(it) }
    ParticlePreset.BOKEH -> listOf(0xFFD180, 0xFF80AB, 0x80D8FF, 0xFFFFFF).map { rgb ->
        val color = rgb or 0xFF000000.toInt()
        glow(
            intArrayOf(color and 0x99FFFFFF.toInt(), color and 0xBBFFFFFF.toInt(), color and 0x00FFFFFF),
            floatArrayOf(0f, 0.82f, 1f),
        )
    }
    ParticlePreset.STARS, ParticlePreset.SPARKLES -> listOf(star(0xFFFFFFFF.toInt()), star(0xFFFFE9A8.toInt()))
    ParticlePreset.SHOOTING_STARS -> listOf(streak())
    ParticlePreset.DUST -> listOf(
        glow(intArrayOf(0xFFFFF4D0.toInt(), 0xAAFFD36B.toInt(), 0x00FFC107), floatArrayOf(0f, 0.4f, 1f)),
    )
    ParticlePreset.MUSIC_NOTES -> listOf(note(double = false), note(double = true))
    ParticlePreset.HEARTS -> listOf(
        heart(0xFFFF8A9E.toInt(), 0xFFE91E63.toInt()),
        heart(0xFFFF8A80.toInt(), 0xFFD50000.toInt()),
    )
    ParticlePreset.CONFETTI -> listOf(0xFF5252, 0xFFD740, 0x69F0AE, 0x40C4FF, 0xE040FB).map {
        confetti(it or 0xFF000000.toInt())
    }
    ParticlePreset.FEATHERS -> listOf(feather())
}

private fun butterfly(light: Int, dark: Int): Bitmap = sprite(128, 96) { paint ->
    val wings = Path().apply {
        moveTo(64f, 46f)
        cubicTo(78f, 4f, 124f, -2f, 123f, 24f)
        cubicTo(122f, 46f, 94f, 52f, 64f, 50f)
        cubicTo(102f, 50f, 114f, 68f, 102f, 82f)
        cubicTo(86f, 98f, 68f, 76f, 64f, 52f)
        close()
    }
    repeat(2) { side ->
        save()
        if (side == 1) scale(-1f, 1f, 64f, 48f)
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(64f, 48f, 62f, light, dark, Shader.TileMode.CLAMP)
        drawPath(wings, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = 0xFF2B1408.toInt()
        drawPath(wings, paint)
        drawLine(64f, 48f, 110f, 18f, paint)
        drawLine(64f, 52f, 98f, 76f, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xFFFFFFFF.toInt()
        drawCircle(114f, 22f, 2.5f, paint)
        drawCircle(110f, 34f, 2f, paint)
        drawCircle(98f, 76f, 2.5f, paint)
        restore()
    }
    paint.style = Paint.Style.FILL
    paint.color = 0xFF241008.toInt()
    drawOval(60f, 28f, 68f, 76f, paint)
    paint.strokeWidth = 2f
    drawLine(63f, 30f, 52f, 10f, paint)
    drawLine(65f, 30f, 76f, 10f, paint)
}

private fun mist(seed: Int): Bitmap = sprite(256, 128) { paint ->
    val random = Random(seed)
    repeat(18) {
        val r = 24f + random.nextFloat() * 26f
        val x = r + random.nextFloat() * (256f - r * 2f)
        val y = r + random.nextFloat() * (128f - r * 2f)
        paint.shader = RadialGradient(x, y, r, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        drawCircle(x, y, r, paint)
    }
}

private fun star(color: Int): Bitmap = sprite(96, 96) { paint ->
    paint.shader = RadialGradient(48f, 48f, 24f, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
    drawCircle(48f, 48f, 24f, paint)
    paint.shader = null
    paint.color = color
    val rays = Path().apply {
        moveTo(48f, 0f)
        quadTo(50f, 46f, 96f, 48f)
        quadTo(50f, 50f, 48f, 96f)
        quadTo(46f, 50f, 0f, 48f)
        quadTo(46f, 46f, 48f, 0f)
        close()
    }
    drawPath(rays, paint)
}

private fun note(double: Boolean): Bitmap = sprite(80, 96) { paint ->
    paint.color = 0xFFFFFFFF.toInt()
    paint.setShadowLayer(5f, 0f, 2f, 0x99000000.toInt())
    drawOval(8f, 66f, 34f, 86f, paint)
    drawRect(29f, 14f, 34f, 76f, paint)
    if (double) {
        drawOval(46f, 58f, 72f, 78f, paint)
        drawRect(67f, 6f, 72f, 68f, paint)
        val beam = Path().apply {
            moveTo(29f, 14f)
            lineTo(72f, 6f)
            lineTo(72f, 20f)
            lineTo(29f, 28f)
            close()
        }
        drawPath(beam, paint)
    } else {
        val tail = Path().apply {
            moveTo(34f, 14f)
            cubicTo(40f, 32f, 66f, 30f, 58f, 56f)
            cubicTo(58f, 38f, 44f, 36f, 34f, 34f)
            close()
        }
        drawPath(tail, paint)
    }
}

private fun heart(light: Int, dark: Int): Bitmap = sprite(96, 96) { paint ->
    val path = Path().apply {
        moveTo(48f, 86f)
        cubicTo(-14f, 46f, 14f, -4f, 48f, 26f)
        cubicTo(82f, -4f, 110f, 46f, 48f, 86f)
        close()
    }
    paint.shader = LinearGradient(16f, 10f, 70f, 86f, light, dark, Shader.TileMode.CLAMP)
    drawPath(path, paint)
    paint.shader = null
    paint.color = 0x88FFFFFF.toInt()
    drawOval(20f, 24f, 34f, 36f, paint)
}

private fun confetti(color: Int): Bitmap = sprite(32, 48) { paint ->
    paint.color = color
    drawRoundRect(3f, 2f, 29f, 46f, 3f, 3f, paint)
}

private fun feather(): Bitmap = sprite(64, 128) { paint ->
    val path = Path().apply {
        moveTo(32f, 4f)
        cubicTo(60f, 26f, 58f, 76f, 34f, 108f)
        cubicTo(8f, 82f, 6f, 30f, 32f, 4f)
        close()
    }
    paint.shader = LinearGradient(0f, 0f, 64f, 100f, 0xFFFFFFFF.toInt(), 0xFFC9D3E0.toInt(), Shader.TileMode.CLAMP)
    drawPath(path, paint)
    paint.shader = null
    paint.color = 0xAA8895A8.toInt()
    paint.strokeWidth = 2f
    drawLine(32f, 10f, 34f, 126f, paint)
    for (y in 28..88 step 12) {
        drawLine(33f, y + 10f, 17f, y.toFloat(), paint)
        drawLine(33f, y + 10f, 50f, y.toFloat(), paint)
    }
}

@Composable
internal fun ParticleField(
    config: ParticleConfig,
    tilt: () -> Float,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val kind = config.kind
    if (kind == ParticlePreset.OFF) return
    val sprites = remember(kind, config.image) { spritesFor(kind, config.image) }
    val sim = remember(kind, config.motion, config.amount) {
        ParticleSim(moveOf(config), (kind.count * config.amount).toInt().coerceAtLeast(1))
    }
    val latest by rememberUpdatedState(config)
    val latestTilt by rememberUpdatedState(tilt)
    var frame by remember { mutableLongStateOf(0L) }
    val running = animate && rememberIsForeground()
    LaunchedEffect(sim, running) {
        var last = 0L
        while (running) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
                    sim.step(dt * latest.speed, latest.wind, latestTilt())
                }
                last = now
                frame = now
            }
        }
    }
    Canvas(modifier) {
        // Read here so a new frame only redraws, without recomposing.
        frame
        sim.resize(size.width, size.height)
        drawIntoCanvas { sim.draw(it.nativeCanvas, sprites, kind, config.size) }
    }
}