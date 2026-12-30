package com.music.zenith.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.music.zenith.R
import com.music.zenith.ui.components.LocalLiquidGlassEnabled
import com.music.zenith.ui.components.backdrop.backdrops.layerBackdrop
import com.music.zenith.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.zenith.ui.components.glassContentColor
import com.music.zenith.ui.components.glassJelly
import com.music.zenith.ui.components.isGlassSupported
import com.music.zenith.ui.components.liquidGlass
import com.music.zenith.ui.icons.SfIcons

/** A radio detail page with a glass back button floating over its list. */
@Composable
fun RadioGlassFrame(onBack: () -> Unit, content: @Composable () -> Unit) {
    val pageColor = MaterialTheme.colorScheme.background
    // Local backdrop: the page itself sits inside the app-wide recorded layer.
    val backdrop = rememberLayerBackdrop(onDraw = { drawRect(pageColor); drawContent() })
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) { content() }
        val surface = if (useGlass) {
            Modifier.liquidGlass(CircleShape, source = backdrop)
        } else {
            Modifier.background(MaterialTheme.colorScheme.surface, CircleShape)
        }
        Box(
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 16.dp, top = 8.dp)
                .glassJelly()
                .size(44.dp)
                .then(surface)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                SfIcons.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = if (useGlass) glassContentColor() else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}