package com.music.zenith.ui.preview

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.music.zenith.ui.components.BottomFadeScrim
import com.music.zenith.ui.components.FrostedTopBar
import com.music.zenith.ui.components.TopFadeBlur
import com.music.zenith.ui.theme.ZenithTheme

/*
 * Design previews for the two bars and the surfaces behind them.
 *
 * In `src/debug` rather than `src/main` on purpose: the sample data and the
 * scaffolding below are worth nothing to a shipped APK, and the `ui-tooling`
 * renderer that draws them is itself a `debugImplementation`. Android Studio
 * picks these up on any *Debug variant, which is the one being worked in.
 *
 * WHAT THESE DO AND DO NOT SHOW
 *
 * [BottomFadeScrim] is a plain shader over a rect, so what the preview draws is
 * exactly what the device draws — the gradient can be judged here.
 *
 * [TopFadeBlur] cannot. Haze blurs by way of RenderEffect
 * against a real window, and the preview renderer has none, so the effect comes
 * out as a flat pane or as nothing at all. These previews are the place to
 * settle the bar's layout, type and colour; the blur itself has to be read on a
 * device — `./gradlew :app:installDevDebug`.
 */

/**
 * The scrim alone, over a flat field.
 *
 * This shows the ramp itself, which is what banding would be visible in.
 */
@Preview(name = "Scrim ramp · dark", widthDp = 300, heightDp = 260)
@Preview(
    name = "Scrim ramp · light",
    widthDp = 300,
    heightDp = 260,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun ScrimRampPreview() {
    ZenithTheme {
        Box(Modifier.fillMaxSize()) {
            // A mid grey under it: the ramp reads as a ramp against this,
            // whereas over the theme's own background it is invisible by
            // construction — it is fading *to* that colour.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF7A7A7E)),
            )
            BottomFadeScrim(modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * The bar's two backdrops side by side.
 *
 * The regular blurred state and Reduce dynamic blur share this exact footprint
 * and hairline. Haze does not render in Preview, so these samples concentrate
 * on the bar's own paint and layout.
 */
@Preview(name = "Top bar · backdrops", device = "id:pixel_8", showBackground = true)
@Composable
private fun TopBarBackdropPreview() {
    ZenithTheme(darkTheme = true) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Box(Modifier.height(160.dp)) {
                FrostedTopBar(title = "At rest", scrolled = { false })
            }
            Box(Modifier.height(160.dp)) {
                FrostedTopBar(title = "Scrolled", scrolled = { true })
            }
            Box(Modifier.height(160.dp)) {
                FrostedTopBar(title = "Pushed page", scrolled = { true }, onBack = {})
            }
        }
    }
}
