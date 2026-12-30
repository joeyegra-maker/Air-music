/*
 * The rim and outline of the liquid_glass_widgets package's iOS 27 material
 * (LiquidGlassSettings.ios27Light / ios27Dark / ios27Indicator), ported from
 * its shaders: liquid_glass_render.frag for glass that reads its own pixels
 * (see the rim parameter of drawBackdrop) and lightweight_glass.frag for a
 * rim drawn over a surface that keeps its own fill ([glassRimOverlay]).
 * Every constant below is the package's own.
 */
package com.music.zenith.ui.components.backdrop

import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.intellij.lang.annotations.Language

/**
 * [shade] is the package's rimShade (the dark hairline), [light] its rimLight
 * (the two highlight lobes) and [shadeEnds] its rimShadeEnds. [litFromTop] is
 * lightAngle +pi/2 (light material, indicator) against -pi/2 (dark material).
 */
@Immutable
data class GlassRim(
    val shade: Float,
    val light: Float,
    val shadeEnds: Float,
    val litFromTop: Boolean,
    val indicator: Boolean,
) {
    /** The highlight intensity and the lens's visibility scale both strengths. */
    fun scaled(factor: Float): GlassRim {
        val f = factor.coerceIn(0f, 1f)
        return copy(shade = shade * f, light = light * f)
    }

    companion object {
        /** ios27Light: rimShade 1, rimShadeEnds 0.3, rimLight 1, lightAngle pi/2. */
        val Light = GlassRim(1f, 1f, 0.3f, litFromTop = true, indicator = false)

        /** ios27Dark: rimShade 1, rimShadeEnds 0, rimLight 1.15, lightAngle -pi/2. */
        val Dark = GlassRim(1f, 1.15f, 0f, litFromTop = false, indicator = false)

        /** ios27Indicator: rimShade 1, rimShadeEnds 0.56, rimLight 1, lightAngle pi/2. */
        val Indicator = GlassRim(1f, 1f, 0.56f, litFromTop = true, indicator = true)

        fun surface(isLightTheme: Boolean): GlassRim = if (isLightTheme) Light else Dark
    }
}

internal fun cornerRadiiPx(
    shape: Shape,
    size: Size,
    density: Density,
    layoutDirection: LayoutDirection,
): FloatArray? {
    if (shape !is CornerBasedShape) return null
    val maxRadius = size.minDimension / 2f
    val ltr = shape is AbsoluteRoundedCornerShape || layoutDirection == LayoutDirection.Ltr
    val topLeft = (if (ltr) shape.topStart else shape.topEnd).toPx(size, density)
    val topRight = (if (ltr) shape.topEnd else shape.topStart).toPx(size, density)
    val bottomRight = (if (ltr) shape.bottomEnd else shape.bottomStart).toPx(size, density)
    val bottomLeft = (if (ltr) shape.bottomStart else shape.bottomEnd).toPx(size, density)
    return floatArrayOf(
        topLeft.coerceAtMost(maxRadius),
        topRight.coerceAtMost(maxRadius),
        bottomRight.coerceAtMost(maxRadius),
        bottomLeft.coerceAtMost(maxRadius),
    )
}

/**
 * The package's bevel thickness for a glass of [shortestSideDp], in pixels:
 * thickness 32 at 3x, capped at max(8, 0.75 * shortest side) for compact
 * size-adaptive glass (resolveEffectiveGlassThickness), scaled by dpr / 3.
 */
internal fun glassRimThicknessPx(shortestSideDp: Float, density: Float): Float {
    val cap = maxOf(8f, shortestSideDp * 0.75f)
    return minOf(32f, cap) * (density / 3f)
}

@Language("AGSL")
private const val RimSdf = """
float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0) + float2(0.000001));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}"""

/** liquid_glass_render.frag: hairline (rimShade) and rim light (rimLight) on the glass's own pixels. */
@Language("AGSL")
internal const val GlassRimShaderString = """
uniform shader content;

uniform float2 size;
uniform float4 cornerRadii;
uniform float dprScale;
uniform float thickness;
uniform float3 rimConfig;
uniform float indicator;
uniform float2 lightDir;

$RimSdf

half4 main(float2 coord) {
    half4 src = content.eval(coord);
    float2 halfSize = size * 0.5;
    float2 p = coord - halfSize;
    float radius = radiusAt(p, cornerRadii);
    float rimDist = -sdRoundedRect(p, halfSize, radius);
    if (rimDist < 0.0 || rimDist >= thickness || src.a <= 0.0) {
        return src;
    }

    float2 g = gradSdRoundedRect(p, halfSize, radius);
    float gl = length(g);
    float2 n = gl > 0.0001 ? g / gl : float2(0.0);
    float litness = dot(n, lightDir);
    bool isIndicator = indicator > 0.5;
    float rimProgress = rimDist / thickness;
    float normalizedHeight = sqrt(max(0.0, rimProgress * (2.0 - rimProgress)));

    float3 rgb = src.rgb / src.a;
    float backdropLuma = clamp(dot(rgb, float3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);

    float hairline = 0.0;
    if (rimConfig.x > 0.001 || (isIndicator && rimConfig.y > 0.001)) {
        hairline = 1.0 - smoothstep(0.75 * dprScale, 2.0 * dprScale, rimDist);
        hairline *= 1.0 - step(0.999, normalizedHeight);
    }

    if (rimConfig.y > 0.001 && rimDist < 30.0 * dprScale) {
        float lit = max(litness, 0.0);
        float opp = max(-litness, 0.0);
        float litWeight = isIndicator ? 0.84 : 1.0;
        float oppWeight = isIndicator ? 1.02 : 0.85;
        float lobe = litWeight * lit * lit * lit + oppWeight * opp * opp * opp;
        float inset = max(0.0, rimDist - 2.25 * dprScale) / dprScale;
        float core = exp(-inset / 1.5);
        float tail = exp(-inset / 8.0);
        float ease = pow(1.0 - backdropLuma, 0.3);
        float rimBoost = isIndicator ? 1.32 : 1.0;
        float tailWeight = isIndicator ? 0.055 : 0.035;
        float rimLight = rimConfig.y * rimBoost * lobe * ease
            * (0.175 * core + tailWeight * tail) * (1.0 - hairline);
        rgb = clamp(rgb + float3(rimLight), 0.0, 1.0);
    }

    if (hairline > 0.0) {
        float acrossRaw = max(1.0 - litness * litness, 0.0);
        float across = isIndicator ? pow(acrossRaw, 1.75) : acrossRaw;
        float brightBackdrop = smoothstep(0.35, 0.70, backdropLuma);
        float shadeStrength = rimConfig.x;
        float shadeEnds = rimConfig.z;
        if (isIndicator) {
            shadeStrength = mix(rimConfig.x, max(rimConfig.x, rimConfig.y * 1.15) * 1.12, brightBackdrop);
            shadeEnds = mix(rimConfig.z * 0.35, max(rimConfig.z, 0.68), brightBackdrop);
        }
        float shade = shadeStrength * 0.314 * mix(shadeEnds, 1.0, across);
        rgb = max(rgb - float3(shade * hairline), 0.0);
    }

    return half4(half3(rgb * src.a), src.a);
}"""

/** lightweight_glass.frag: the same rim as an alpha overlay, for a surface with its own fill. */
@Language("AGSL")
private const val GlassRimOverlayShaderString = """
uniform float2 size;
uniform float4 cornerRadii;
uniform float density;
uniform float3 rimConfig;
uniform float2 lightDir;
uniform float lightBackdrop;

$RimSdf

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 p = coord - halfSize;
    float radius = radiusAt(p, cornerRadii);
    float inside = -sdRoundedRect(p, halfSize, radius);
    float d = inside / density;
    if (inside < 0.0 || d >= 10.0) {
        return half4(0.0);
    }

    float2 g = gradSdRoundedRect(p, halfSize, radius);
    float gl = length(g);
    float2 n = gl > 0.0001 ? g / gl : float2(0.0);
    float along = dot(n, lightDir);
    float lit = max(along, 0.0);
    float opp = max(-along, 0.0);
    float lobe = lit * lit * lit + 0.85 * opp * opp * opp;
    float across = max(0.0, 1.0 - along * along);
    float isLight = step(0.5, lightBackdrop);

    float hairline = mix(1.0 - smoothstep(0.30, 1.10, d), 1.0 - smoothstep(0.6, 0.85, d), isLight);
    float gate = 1.0 - hairline * step(0.001, rimConfig.x);
    float inset = max(d - 0.75, 0.0);
    float core = exp(-inset / 1.5);
    float tail = exp(-inset / 5.5);
    float ease = mix(0.92, 0.58, isLight);
    float rimLight = clamp(rimConfig.y * lobe * ease * (0.165 * core + 0.038 * tail) * gate, 0.0, 1.0);

    float rimShade = 0.0;
    if (rimConfig.x > 0.001 && d < 2.0) {
        float shadeWeight = mix(0.22, 0.314, isLight);
        rimShade = clamp(rimConfig.x * shadeWeight * mix(rimConfig.z, 1.0, across) * hairline, 0.0, 1.0);
    }

    float c = rimLight * (1.0 - rimShade);
    return half4(half3(c), half(rimLight + rimShade - rimLight * rimShade));
}"""

/**
 * The package's rim drawn over a surface that keeps its own fill. [lightBackdrop]
 * is the package's uBackdropLuma split: 0.85 on a light platform, 0.15 on a dark one.
 */
@Composable
fun Modifier.glassRimOverlay(
    shape: CornerBasedShape,
    rim: GlassRim,
    lightBackdrop: Boolean,
): Modifier {
    if (!isRuntimeShaderSupported() || (rim.shade <= 0f && rim.light <= 0f)) return this
    val shader = remember { RuntimeShader(GlassRimOverlayShaderString) }
    return drawWithContent {
        drawContent()
        val radii = cornerRadiiPx(shape, size, this, layoutDirection) ?: return@drawWithContent
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("cornerRadii", radii)
        shader.setFloatUniform("density", density)
        shader.setFloatUniform("rimConfig", rim.shade, rim.light, rim.shadeEnds)
        shader.setFloatUniform("lightDir", 0f, if (rim.litFromTop) -1f else 1f)
        shader.setFloatUniform("lightBackdrop", if (lightBackdrop) 0.85f else 0.15f)
        drawRect(brush = ShaderBrush(shader.asAndroidRuntimeShader()), size = size)
    }
}