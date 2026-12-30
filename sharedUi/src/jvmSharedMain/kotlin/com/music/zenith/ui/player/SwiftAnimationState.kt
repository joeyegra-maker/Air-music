package com.music.zenith.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Nilai gerak bar; angkanya diisi modul privat. */
data class SwiftBarMotion(
    val squeezeScale: Float,
    val squeezeMillis: Int,
    val dampingRatio: Float,
    val stiffness: Float,
    val settleMillis: Long,
    val scrollThresholdDp: Float,
    /** Skala bar (nav bar + mini player) saat scroll ke bawah mencapai kecepatan penuh. */
    val speedShrinkScale: Float = 0.9f,
)

/** Saklar "Swift animation"; nilainya diisi pengaturan aplikasi. */
object SwiftAnimationState {
    var enabled by mutableStateOf(true)

    /** Null saat saklar mati atau modul privat tidak ada. */
    val barMotion: SwiftBarMotion?
        get() = if (enabled) AppleMotionEngines.current?.barMotion() else null

    /** Animasinya ada di modul privat; tanpa modul itu saklarnya tidak ditampilkan. */
    val available: Boolean get() = AppleMotionEngines.current != null
}