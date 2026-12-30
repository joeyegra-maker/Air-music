package com.music.zenith.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val SKIP_MS = 30_000L

/** A live stream has no timeline: two fading rails around the word LIVE. */
@Composable
internal fun LiveBar() {
    val solid = Color.White.copy(alpha = 0.22f)
    Row(
        Modifier.fillMaxWidth().height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val rail = Modifier.weight(1f).height(7.dp).clip(CircleShape)
        Box(rail.background(Brush.horizontalGradient(listOf(solid, Color.Transparent))))
        Text(
            text = "LIVE",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        Box(rail.background(Brush.horizontalGradient(listOf(Color.Transparent, solid))))
    }
}

/** Live radio gets a single stop button; episodes get 30 second jumps. */
@Composable
internal fun RadioTransport(
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onSeekBy: ((Long) -> Unit)?,
    compact: Boolean,
) {
    val playSize = if (compact) 58.dp else 78.dp
    val skipSize = if (compact) 36.dp else 46.dp
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onSeekBy != null) {
            RadioGlyph(Icons.Rounded.Replay30, "Back 30 seconds", skipSize) { onSeekBy(-SKIP_MS) }
        }
        val icon = when {
            !isPlaying -> Icons.Rounded.PlayArrow
            onSeekBy != null -> Icons.Rounded.Pause
            else -> Icons.Rounded.Stop
        }
        val label = when {
            !isPlaying -> "Play"
            onSeekBy != null -> "Pause"
            else -> "Stop"
        }
        RadioGlyph(icon, label, playSize, onPlayPause)
        if (onSeekBy != null) {
            RadioGlyph(Icons.Rounded.Forward30, "Forward 30 seconds", skipSize) { onSeekBy(SKIP_MS) }
        }
    }
}

@Composable
private fun RadioGlyph(icon: ImageVector, label: String, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size + 6.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(size))
    }
}