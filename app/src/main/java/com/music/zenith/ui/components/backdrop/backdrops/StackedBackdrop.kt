package com.music.zenith.ui.components.backdrop.backdrops

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import com.music.zenith.ui.components.backdrop.Backdrop

/**
 * Two backdrops drawn one over the other, [bottom] first. Used where glass must
 * see the page and something that is recorded separately from it (the floating
 * bars), since a [LayerBackdrop] only knows the content passed through its own modifier.
 */
@Composable
fun rememberStackedBackdrop(bottom: Backdrop, top: Backdrop): Backdrop =
    remember(bottom, top) { StackedBackdrop(bottom, top) }

@Immutable
private class StackedBackdrop(
    private val bottom: Backdrop,
    private val top: Backdrop,
) : Backdrop {

    override val isCoordinatesDependent: Boolean =
        bottom.isCoordinatesDependent || top.isCoordinatesDependent

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(bottom) { drawBackdrop(density, coordinates, layerBlock) }
        with(top) { drawBackdrop(density, coordinates, layerBlock) }
    }
}