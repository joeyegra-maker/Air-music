/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package com.music.zenith.ui.components.backdrop.effects

import androidx.annotation.FloatRange
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.unit.Density
import com.music.zenith.ui.components.backdrop.BackdropEffectScopeImpl
import androidx.compose.ui.util.fastCoerceAtMost
import com.music.zenith.ui.components.backdrop.BackdropEffectScope
import com.music.zenith.ui.components.backdrop.internal.RoundedRectRefractionShaderString
import com.music.zenith.ui.components.backdrop.internal.RoundedRectRefractionWithDispersionShaderString
import com.music.zenith.ui.components.backdrop.internal.RuntimeShaderEffect
import com.music.zenith.ui.components.backdrop.isRuntimeShaderSupported

fun BackdropEffectScope.lens(
    @FloatRange(from = 0.0) refractionHeight: Float,
    @FloatRange(from = 0.0) refractionAmount: Float,
    depthEffect: Boolean = false,
    chromaticAberration: Boolean = false,
    @FloatRange(from = 0.0) chromaticStrength: Float = 1f
) {
    if (!isRuntimeShaderSupported()) return
    if (refractionHeight <= 0f || refractionAmount <= 0f) return

    if (padding > 0f) {
        padding = (padding - refractionHeight).fastCoerceAtLeast(0f)
    }

    val cornerRadii = cornerRadii
    val effect =
        if (cornerRadii != null) {
            val shader =
                if (!chromaticAberration) {
                    obtainRuntimeShader(
                        "Refraction",
                        RoundedRectRefractionShaderString
                    )
                } else {
                    obtainRuntimeShader(
                        "RefractionWithDispersion",
                        RoundedRectRefractionWithDispersionShaderString
                    )
                }
            shader.apply {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("offset", -padding, -padding)
                setFloatUniform("cornerRadii", cornerRadii)
                setFloatUniform("refractionHeight", refractionHeight)
                setFloatUniform("refractionAmount", -refractionAmount)
                setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
                if (chromaticAberration) {
                    setFloatUniform("chromaticAberration", chromaticStrength)
                }
            }
            RuntimeShaderEffect(shader, "content")
        } else {
            throwUnsupportedSDFException()
        }
    effect(effect)
}

// Vendored change: support for io.github.kyant0:shapes' RoundedRectangularShape was
// dropped so the vendored sources have no external dependency; this app only passes
// CornerBasedShape here.
private val BackdropEffectScope.cornerRadii: FloatArray?
    get() {
        val shape = shape as? CornerBasedShape ?: return null
        val size = size
        val maxRadius = size.minDimension / 2f
        val scale = (this as? BackdropEffectScopeImpl)?.contentScale ?: 1f
        val scaled = Density(density * scale, fontScale)
        val mirror = shape !is AbsoluteRoundedCornerShape && layoutDirection != LayoutDirection.Ltr
        val topStart = shape.topStart.toPx(size, scaled).fastCoerceAtMost(maxRadius)
        val topEnd = shape.topEnd.toPx(size, scaled).fastCoerceAtMost(maxRadius)
        val bottomEnd = shape.bottomEnd.toPx(size, scaled).fastCoerceAtMost(maxRadius)
        val bottomStart = shape.bottomStart.toPx(size, scaled).fastCoerceAtMost(maxRadius)
        return if (mirror) {
            floatArrayOf(topEnd, topStart, bottomStart, bottomEnd)
        } else {
            floatArrayOf(topStart, topEnd, bottomEnd, bottomStart)
        }
    }

private fun throwUnsupportedSDFException(): Nothing {
    throw UnsupportedOperationException(
        "Only RoundedRectangularShape or CornerBasedShape is supported in lens effects."
    )
}
