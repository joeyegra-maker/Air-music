package com.music.zenith.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.zenith.R
import com.music.zenith.data.model.DetailPage
import com.music.zenith.data.model.Song
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.data.settings.AutomixTransitionStyle
import com.music.zenith.data.settings.mixPairKey
import com.music.zenith.playback.smart.AnalysisStore
import com.music.zenith.playback.smart.TrackAnalysis
import com.music.zenith.ui.components.PAGE_GUTTER
import com.music.zenith.ui.icons.ZenithIcons
import com.music.zenith.ui.player.camelotOf
import com.music.zenith.ui.theme.ArtworkPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Status halaman mix: [isMix] true bila playlist ini ditandai Mix, [active] true setelah tombol
 * Mix ditekan. BPM, key, dan chip transisi hanya tampil saat [active], seperti Spotify.
 */
@Stable
internal class MixPageState(val isMix: Boolean, val store: AnalysisStore) {
    var active by mutableStateOf(false)
}

@Composable
internal fun rememberMixPageState(page: DetailPage): MixPageState {
    val context = LocalContext.current.applicationContext
    val ids by AppSettings.mixPlaylistIds.collectAsStateWithLifecycle()
    val isMix = page.browseId.removePrefix("VL") in ids
    val store = remember(context) { AnalysisStore { context.filesDir } }
    return remember(page.browseId, isMix) { MixPageState(isMix, store) }
}

/** Baris tombol di atas daftar lagu: Add dan Mix. */
@Composable
internal fun MixToolbar(
    state: MixPageState,
    palette: ArtworkPalette,
    onAddSongs: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onAddSongs != null) {
            MixPill(
                label = stringResource(R.string.playlist_add_songs),
                icon = ZenithIcons.Plus,
                selected = false,
                palette = palette,
                onClick = onAddSongs,
            )
        }
        MixPill(
            label = stringResource(R.string.mix_button),
            icon = Icons.Rounded.Tune,
            selected = state.active,
            palette = palette,
            onClick = { state.active = !state.active },
        )
    }
}

@Composable
private fun MixPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    palette: ArtworkPalette,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(palette.elevated)
            .border(
                width = if (selected) 1.5.dp else 0.5.dp,
                color = if (selected) palette.accent else palette.divider,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) palette.accent else palette.onBackground,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) palette.accent else palette.onBackground,
            maxLines = 1,
        )
    }
}

/** BPM dan badge Camelot satu lagu, dibaca dari analisis yang sudah tersimpan; kosong bila belum dianalisis. */
@Composable
internal fun MixTrackMeta(song: Song, state: MixPageState, palette: ArtworkPalette) {
    val analysis by produceState<TrackAnalysis?>(null, song.videoId) {
        value = withContext(Dispatchers.IO) {
            runCatching { state.store.load(song.videoId) }.getOrNull()
        }
    }
    val found = analysis?.takeIf { it.bpm > 0 } ?: return
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = "${found.bpm.roundToInt()} bpm",
            style = MaterialTheme.typography.labelMedium,
            color = palette.onBackgroundVariant,
            maxLines = 1,
        )
        camelotOf(found.key)?.let { camelot ->
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(camelot.color)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    text = camelot.code,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Chip di antara dua lagu yang menunjukkan gaya transisinya (Auto bila belum diatur). */
@Composable
internal fun MixTransitionChip(
    out: Song,
    inn: Song,
    palette: ArtworkPalette,
    onClick: (() -> Unit)? = null,
) {
    val configs by AppSettings.mixPairConfigs.collectAsStateWithLifecycle()
    val style = configs[mixPairKey(out.videoId, inn.videoId)]?.style ?: AutomixTransitionStyle.AUTO
    val label = stringResource(
        when (style) {
            AutomixTransitionStyle.AUTO -> R.string.automix_style_auto
            AutomixTransitionStyle.FILTER -> R.string.automix_style_filter
            AutomixTransitionStyle.CROSSFADE -> R.string.automix_style_crossfade
            AutomixTransitionStyle.BLEND -> R.string.automix_style_blend
        },
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = PAGE_GUTTER + 66.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(palette.elevated)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = palette.onBackgroundVariant,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = palette.onBackground,
                maxLines = 1,
            )
        }
    }
}