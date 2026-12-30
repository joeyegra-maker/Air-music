package com.music.zenith.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
/** The thumb at rest: plain drawing, so a column of switches stays cheap to scroll. */
@Composable
internal fun RestingThumb(modifier: Modifier = Modifier) {
    Box(modifier.shadow(2.dp, CircleShape).background(Color.White, CircleShape))
}
