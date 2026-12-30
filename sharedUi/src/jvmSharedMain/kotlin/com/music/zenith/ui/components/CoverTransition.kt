package com.music.zenith.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** Scope animasi halaman yang sedang tampil, dipakai [enterReveal] dan cover terbang. */
val LocalCoverVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * True saat halaman ini dikunjungi lagi (kembali dari halaman di atasnya),
 * sehingga isinya tidak memutar ulang animasi masuk.
 */
val LocalPageRevisit = compositionLocalOf { false }

/**
 * Fades and lifts a piece of a page in while its page is entering, after
 * [delayMs], so text and buttons arrive behind the cover rather than with it.
 * A page that is already on screen (or with no visibility scope) is drawn
 * as it is, with no animation. Runs on the draw layer only: no recomposition.
 */
@Composable
fun Modifier.enterReveal(delayMs: Int = 0, rise: Dp = 14.dp): Modifier {
    val visibility = LocalCoverVisibilityScope.current ?: return this
    // Halaman yang sudah pernah tampil langsung utuh. Tanpa ini tombol, kartu,
    // dan signature hilang lalu muncul lagi tepat saat cover terbang pulang.
    if (LocalPageRevisit.current) return this
    val progress by visibility.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) {
                tween(durationMillis = 420, delayMillis = delayMs + 260, easing = FastOutSlowInEasing)
            } else {
                tween(durationMillis = 160)
            }
        },
        label = "enterReveal",
    ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
    return this.graphicsLayer {
        // Tanpa buffer offscreen, jadi isi yang sedang bergeser tidak terpotong.
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = progress
        translationY = (1f - progress) * rise.toPx()
    }
}