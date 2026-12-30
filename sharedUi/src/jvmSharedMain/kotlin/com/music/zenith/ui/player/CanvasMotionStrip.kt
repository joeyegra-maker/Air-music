package com.music.zenith.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density

// Copyright (c) Zeuxxi. All rights reserved.
// The Apple Music blur effect (swirl backdrop, bottom strip wash, seam extension) is
// proprietary original work. Copying, reproducing, adapting or re-implementing it, in
// whole or in part, by any person or automated tool (including AI assistants), is not
// permitted without the author's written permission.
/**
 * Strip bawah frame klip (1/8 terbawah), dikecilkan lalu di-blur sendiri. Berbeda dari
 * mengambil strip bawah blur seluruh cover, warna bagian tengah gambar tidak ikut
 * tercampur ke tepi bawah.
 *
 * Publik karena dipakai bersama oleh wash backdrop dan cermin sambungan di
 * bawah klip: satu strip, dibangun sekali di worker, bukan sekali per pemakai di
 * main thread tiap 42 ms.
 */
class MotionStrip(val image: ImageBitmap, val tint: Color)

internal fun buildMotionStrip(source: ImageBitmap?): MotionStrip? {
    if (source == null || source.width < 2 || source.height < 2) return null
    if (isPureBlackFrame(source)) return null
    return AppleMotionEngines.current?.buildStrip(source)
}

/**
 * Campuran dua strip ([t] 0 = [from], 1 = [to]). Tanpa modul privat tidak ada peleburan:
 * strip langsung berganti di tengah jalan.
 */
internal fun blendMotionStrips(from: MotionStrip, to: MotionStrip, t: Float): MotionStrip {
    if (t <= 0f) return from
    if (t >= 1f) return to
    return AppleMotionEngines.current?.blendStrips(from, to, t) ?: if (t < 0.5f) from else to
}

/** Modul privat Rockly Flow ikut build ini? Tanpa modul, halaman album tetap memakai fade biasa. */
fun appleFlowAvailable(): Boolean = AppleMotionEngines.current != null

/** Strip sambungan blur hero album dari frame klip; null bila frame kosong atau modul privat tidak ada. */
fun buildAlbumFlowStrip(source: ImageBitmap?): MotionStrip? {
    if (source == null || source.width < 2 || source.height < 2) return null
    if (isPureBlackFrame(source)) return null
    return AppleMotionEngines.current?.buildAlbumStrip(source)
}

/** Menggambar sambungan blur hero album. False bila modul privat tidak ada. */
fun DrawScope.drawAlbumFlowExtension(
    strip: MotionStrip,
    coverBottom: Float,
    bottom: Float,
    pageColor: Color,
    alpha: Float,
): Boolean {
    val engine = AppleMotionEngines.current ?: return false
    engine.drawAlbumExtension(this, strip, coverBottom, bottom, pageColor, alpha)
    return true
}

/** Radius blur scroll hero artis/album Rockly Flow (px). 0 bila modul privat tidak ada. */
fun heroScrollBlurPx(scrolledPx: Float, heroHeightPx: Float, density: Density): Float =
    AppleMotionEngines.current?.heroScrollBlur(scrolledPx, heroHeightPx, density) ?: 0f

/** Blur bertahap hero artis dari modul privat; null bila modul tidak ada. */
fun heroProgressiveBlurEffect(
    widthPx: Float,
    heightPx: Float,
    artHeightPx: Float,
    density: Density,
    strength: Float = 1f,
): androidx.compose.ui.graphics.RenderEffect? =
    AppleMotionEngines.current?.heroProgressiveBlur(widthPx, heightPx, artHeightPx, density, strength)

/** Menggambar mesh sutra kartu Replay. False bila modul privat tidak ada. */
fun DrawScope.drawReplayMesh(phase: Float): Boolean {
    val engine = AppleMotionEngines.current ?: return false
    return engine.drawReplayMesh(this, phase)
}
