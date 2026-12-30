package com.music.zenith.ui.screens

import com.music.zenith.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import com.music.zenith.ui.player.PlayerBackHandler
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.zenith.data.model.RadioShelf
import com.music.zenith.data.model.RadioShelfKind
import com.music.zenith.data.model.RadioStation
import com.music.zenith.data.model.UiState
import com.music.zenith.ui.components.EditorialShelfSkeleton
import com.music.zenith.ui.components.ElasticRefreshState
import com.music.zenith.ui.components.MessageState
import com.music.zenith.ui.components.PAGE_GUTTER
import com.music.zenith.ui.components.PullToRefresh
import com.music.zenith.ui.components.SHELF_CARD_WIDTH
import com.music.zenith.ui.components.ShelfRow
import com.music.zenith.ui.components.ShelfSkeleton
import com.music.zenith.ui.components.instantPressClickable
import com.music.zenith.ui.components.shelfStagger

/*
 * The Radio tab, laid out the way Apple Music's is: the big heading, one
 * featured live station as a tall gradient card, then shelves of square
 * station tiles. Press, stagger, skeleton and pull-to-refresh motion are the
 * app's own shared components.
 */

private val RadioLogoShape = RoundedCornerShape(18.dp)
private val RadioGridShape = RoundedCornerShape(16.dp)
private val RadioWideShape = RoundedCornerShape(20.dp)
private val RadioTileShape = RoundedCornerShape(14.dp)

/** Stations in the opening grid: three columns, two rows, like Apple's Radio tab. */
private const val RADIO_GRID_COLUMNS = 3
private const val RADIO_GRID_COUNT = 6

private val RadioTones = listOf(
    Color(0xFFFF5A3C), Color(0xFFFF4F8B), Color(0xFF8F5BFF), Color(0xFF3D7BFF),
    Color(0xFFFFA11F), Color(0xFF18B5D6), Color(0xFF1FCB8A), Color(0xFFE5484D),
)

private fun radioTone(name: String): Color =
    RadioTones[(name.hashCode() and Int.MAX_VALUE) % RadioTones.size]

private fun stationSubtitle(station: RadioStation): String =
    listOf(station.genre.replaceFirstChar { it.uppercase() }, station.country)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

@Composable
fun RadioScreen(
    state: UiState<List<RadioShelf>>,
    listState: LazyListState,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: ElasticRefreshState,
    contentPadding: PaddingValues,
    onStationClick: (RadioStation) -> Unit,
    modifier: Modifier = Modifier,
    /** The station playing now, by [RadioStation.id]; null when something else is. */
    playingStationId: String? = null,
    isPlaying: Boolean = false,
    showTitle: Boolean = true,
    /** Platform chrome around a detail page; without it a plain back row is shown. */
    detailFrame: (@Composable (() -> Unit, @Composable () -> Unit) -> Unit)? = null,
) {
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val expanded = (state as? UiState.Success)?.data?.firstOrNull { it.key == expandedKey }
    PlayerBackHandler(enabled = expanded != null) { expandedKey = null }
    if (expanded != null) {
        RadioShowAll(
            shelf = expanded,
            contentPadding = contentPadding,
            playingStationId = playingStationId,
            isPlaying = isPlaying,
            onBack = { expandedKey = null },
            onStationClick = onStationClick,
            modifier = modifier,
            detailFrame = detailFrame,
        )
        return
    }

    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        topInset = contentPadding.calculateTopPadding(),
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = if (showTitle) {
                PaddingValues(
                    top = (contentPadding.calculateTopPadding() - HOME_TITLE_LIFT).coerceAtLeast(0.dp),
                    bottom = contentPadding.calculateBottomPadding(),
                )
            } else {
                contentPadding
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            if (showTitle) {
                item(key = "radio-title") {
                    Text(
                        text = stringResource(Res.string.radio),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(
                            start = PAGE_GUTTER,
                            end = PAGE_GUTTER,
                            top = 8.dp,
                            bottom = 14.dp,
                        ),
                    )
                }
            }
            when (state) {
                UiState.Loading -> {
                    item(key = "radio-skeleton-hero") { EditorialShelfSkeleton() }
                    item(key = "radio-skeleton-shelf") { ShelfSkeleton(index = 1) }
                }
                is UiState.Error -> item(key = "radio-error") {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                is UiState.Success -> radioShelves(
                    shelves = state.data,
                    playingStationId = playingStationId,
                    isPlaying = isPlaying,
                    onStationClick = onStationClick,
                    onShowAll = { expandedKey = it },
                )
            }
        }
    }
}

private fun LazyListScope.radioShelves(
    shelves: List<RadioShelf>,
    playingStationId: String?,
    isPlaying: Boolean,
    onStationClick: (RadioStation) -> Unit,
    onShowAll: (String) -> Unit,
) {
    val first = shelves.firstOrNull()?.stations.orEmpty()
    if (first.isEmpty()) {
        item(key = "radio-empty") { MessageState(stringResource(Res.string.radio_unavailable)) }
        return
    }
    if (shelves.first().kind == RadioShelfKind.LIVE) {
        item(key = "radio-live-title") { SectionHeader(shelves.first().title) }
    }
    item(key = "radio-grid") {
        RadioGrid(
            stations = first.take(RADIO_GRID_COUNT),
            playingStationId = playingStationId,
            isPlaying = isPlaying,
            onStationClick = onStationClick,
        )
    }
    shelves.forEachIndexed { index, shelf ->
        val stations = if (index == 0) shelf.stations.drop(RADIO_GRID_COUNT) else shelf.stations
        if (stations.isEmpty()) return@forEachIndexed
        if (shelf.kind == RadioShelfKind.EPISODES) {
            item(key = "radio-episodes:$index") {
                RadioEpisodeShelf(shelf, playingStationId, isPlaying, onStationClick) {
                    onShowAll(shelf.key)
                }
            }
            return@forEachIndexed
        }
        item(key = "radio-shelf:$index") {
            RadioShelfRow(
                shelf = shelf,
                stations = stations,
                rowKey = "radio:$index",
                playingStationId = playingStationId,
                isPlaying = isPlaying,
                onStationClick = onStationClick,
                wide = index == 0,
                // Arrow only on Top and Local; genre rows stay plain.
                onShowAll = if (shelf.kind == RadioShelfKind.GENRE) {
                    null
                } else {
                    { onShowAll(shelf.key) }
                },
            )
        }
    }
}

@Composable
private fun RadioShelfRow(
    shelf: RadioShelf,
    stations: List<RadioStation>,
    rowKey: String,
    playingStationId: String?,
    isPlaying: Boolean,
    onStationClick: (RadioStation) -> Unit,
    wide: Boolean = false,
    onShowAll: (() -> Unit)? = null,
) {
    val title = when (shelf.kind) {
        RadioShelfKind.TOP -> stringResource(Res.string.radio_top_stations)
        RadioShelfKind.LOCAL -> stringResource(Res.string.radio_local_stations)
        RadioShelfKind.GENRE -> stringResource(Res.string.radio_genre_stations, shelf.title)
        RadioShelfKind.LIVE, RadioShelfKind.EPISODES -> shelf.title
    }
    val rowState = rememberShelfListState(rowKey)
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(title, onShowAll = onShowAll)
        BoxWithConstraints {
            // The wide card leaves the next one peeking in, as "On Air Now" does.
            val cardWidth = minOf(maxWidth * 0.84f, 340.dp)
            ShelfRow(
                contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(if (wide) 12.dp else 14.dp),
                state = rowState,
            ) {
                itemsIndexed(stations, key = { _, station -> station.id }) { index, station ->
                    val active = station.id == playingStationId
                    if (wide) {
                        RadioWideCard(
                            station = station,
                            active = active,
                            playing = active && isPlaying,
                            onClick = { onStationClick(station) },
                            modifier = Modifier.shelfStagger(index).width(cardWidth),
                        )
                    } else {
                        RadioTile(
                            station = station,
                            active = active,
                            playing = active && isPlaying,
                            onClick = { onStationClick(station) },
                            modifier = Modifier.shelfStagger(index),
                        )
                    }
                }
            }
        }
    }
}

/** Three episodes per page, with the next page peeking in from the right. */
@Composable
private fun RadioEpisodeShelf(
    shelf: RadioShelf,
    playingStationId: String?,
    isPlaying: Boolean,
    onStationClick: (RadioStation) -> Unit,
    onShowAll: () -> Unit,
) {
    // The row stays short; the arrow opens the full list.
    val pages = remember(shelf.stations) { shelf.stations.take(12).chunked(3) }
    val pagerState = rememberPagerState { pages.size }
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(shelf.title, onShowAll = onShowAll)
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            pageSpacing = 12.dp,
            verticalAlignment = Alignment.Top,
        ) { page ->
            Column {
                pages[page].forEachIndexed { index, episode ->
                    val active = episode.id == playingStationId
                    RadioEpisodeRow(
                        episode = episode,
                        active = active,
                        playing = active && isPlaying,
                        divider = index < pages[page].lastIndex,
                        onClick = { onStationClick(episode) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RadioEpisodeRow(
    episode: RadioStation,
    active: Boolean,
    playing: Boolean,
    divider: Boolean,
    onClick: () -> Unit,
) {
    val tone = remember(episode.name) { radioTone(episode.name) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .instantPressClickable(shape = RadioTileShape, onClick = onClick)
            .padding(top = 6.dp),
    ) {
        Box(Modifier.size(110.dp).clip(RoundedCornerShape(6.dp))) {
            RadioCover(episode, tone)
            if (active) {
                PlayDisc(
                    playing = playing,
                    size = 28.dp,
                    tint = tone,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                )
            }
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Column(Modifier.height(116.dp), verticalArrangement = Arrangement.Center) {
                Text(episode.date, style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = episode.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (episode.explicit) {
                        Text(
                            text = "E",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(muted)
                                .padding(horizontal = 4.dp),
                        )
                    }
                }
                Text(
                    text = episode.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (divider) HorizontalDivider(color = muted.copy(alpha = 0.25f))
        }
    }
}

/** Top and Local carry no title, and two shelves can share a kind. */
private val RadioShelf.key: String get() = "$kind:$title"

@Composable
private fun RadioShowAll(
    shelf: RadioShelf,
    contentPadding: PaddingValues,
    playingStationId: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onStationClick: (RadioStation) -> Unit,
    modifier: Modifier = Modifier,
    detailFrame: (@Composable (() -> Unit, @Composable () -> Unit) -> Unit)? = null,
) {
    val title = when (shelf.kind) {
        RadioShelfKind.TOP -> stringResource(Res.string.radio_top_stations)
        RadioShelfKind.LOCAL -> stringResource(Res.string.radio_local_stations)
        else -> shelf.title
    }
    val padding = if (detailFrame == null) {
        contentPadding
    } else {
        PaddingValues(
            top = contentPadding.calculateTopPadding() + 56.dp,
            bottom = contentPadding.calculateBottomPadding(),
        )
    }
    val list: @Composable () -> Unit = {
        LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = padding) {
            item(key = "radio-all-header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PAGE_GUTTER, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (detailFrame == null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp).clickable(onClick = onBack),
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
            items(shelf.more, key = { it.id }) { station ->
                val active = station.id == playingStationId
                Box(Modifier.padding(horizontal = PAGE_GUTTER, vertical = 3.dp)) {
                    if (shelf.kind == RadioShelfKind.EPISODES) {
                        RadioEpisodeRow(
                            episode = station,
                            active = active,
                            playing = active && isPlaying,
                            divider = station.id != shelf.more.last().id,
                            onClick = { onStationClick(station) },
                        )
                    } else {
                        RadioListRow(
                            station = station,
                            active = active,
                            playing = active && isPlaying,
                            onClick = { onStationClick(station) },
                        )
                    }
                }
            }
        }
    }
    if (detailFrame != null) detailFrame(onBack, list) else list()
}

@Composable
private fun RadioListRow(
    station: RadioStation,
    active: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
) {
    val tone = remember(station.name) { radioTone(station.name) }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RadioTileShape)
                .instantPressClickable(shape = RadioTileShape, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(60.dp).clip(RoundedCornerShape(10.dp))) {
                RadioCover(station, tone, initialSize = 24, plate = true)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stationSubtitle(station),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (active) {
                PlayDisc(playing = playing, size = 30.dp, tint = tone)
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 72.dp, top = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
        )
    }
}

@Composable
private fun RadioGrid(
    stations: List<RadioStation>,
    playingStationId: String?,
    isPlaying: Boolean,
    onStationClick: (RadioStation) -> Unit,
) {
    Column(
        Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER, bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        stations.chunked(RADIO_GRID_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { station ->
                    val active = station.id == playingStationId
                    RadioGridCard(
                        station = station,
                        active = active,
                        playing = active && isPlaying,
                        onClick = { onStationClick(station) },
                        modifier = Modifier.weight(1f),
                    )
                }
                // A short last row keeps its cards the size of a full row's.
                repeat(RADIO_GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RadioGridCard(
    station: RadioStation,
    active: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = remember(station.name) { radioTone(station.name) }
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RadioGridShape)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RadioGridShape)
            .instantPressClickable(shape = RadioGridShape, onClick = onClick),
    ) {
        RadioCover(station, tone)
        // A cover without a logo has no name on it, so the card says it.
        if (station.artworkUrl == null) {
            Text(
                text = station.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
            )
        }
        if (active) {
            PlayDisc(
                playing = playing,
                size = 28.dp,
                tint = tone,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            )
        }
    }
}

@Composable
private fun RadioWideCard(
    station: RadioStation,
    active: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = remember(station.name) { radioTone(station.name) }
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RadioWideShape)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RadioWideShape)
            .instantPressClickable(shape = RadioWideShape, onClick = onClick),
    ) {
        RadioCover(station, tone)
        LiveBadge(Modifier.align(Alignment.TopStart).padding(12.dp), compact = true)
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color(0xFF3A3A3C).copy(alpha = 0.82f))
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.radio_live) +
                        station.genre.takeIf { it.isNotBlank() }
                            ?.let { " · " + it.replaceFirstChar { c -> c.uppercase() } }
                            .orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (station.country.isNotBlank()) {
                    Text(
                        text = station.country,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (active) {
                Spacer(Modifier.width(10.dp))
                PlayDisc(playing = playing, size = 34.dp, tint = tone)
            }
        }
    }
}

@Composable
private fun RadioTile(
    station: RadioStation,
    active: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = remember(station.name) { radioTone(station.name) }
    val deep = remember(tone) { lerp(tone, Color.Black, 0.55f) }
    Column(modifier.width(SHELF_CARD_WIDTH)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RadioTileShape)
                .background(Brush.linearGradient(listOf(tone, deep)))
                .instantPressClickable(shape = RadioTileShape, onClick = onClick),
        ) {
            RadioCover(station, tone)
            LiveBadge(Modifier.align(Alignment.TopStart).padding(8.dp), compact = true)
            if (active) {
                PlayDisc(
                    playing = playing,
                    size = 30.dp,
                    tint = tone,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                )
            }
        }
        Text(
            text = station.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = stationSubtitle(station),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RadioCover(
    station: RadioStation,
    tone: Color,
    modifier: Modifier = Modifier,
    initialSize: Int = 44,
    /** A plain light plate behind the logo, instead of the colour gradient. */
    plate: Boolean = false,
) {
    // Favicons are often tiny, so they sit inset on a white plate instead of
    // being stretched. The initial stays until the logo has really loaded.
    var loaded by remember(station.artworkUrl) { mutableStateOf(false) }
    // SomaFM and podcast art is real cover art, so it fills the whole tile.
    val fullBleed = station.id.startsWith("soma:") || station.id.startsWith("ep:")
    Box(
        modifier
            .fillMaxSize()
            .background(
                if (plate) {
                    Brush.linearGradient(listOf(Color(0xFFF5F5F7), Color(0xFFF5F5F7)))
                } else {
                    Brush.linearGradient(listOf(tone, lerp(tone, Color.Black, 0.55f)))
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Text(
                text = station.name.take(1).uppercase(),
                fontSize = initialSize.sp,
                fontWeight = FontWeight.Black,
                color = if (plate) tone else Color.White.copy(alpha = 0.92f),
            )
        }
        if (station.artworkUrl != null) {
            AsyncImage(
                model = station.artworkUrl,
                contentDescription = null,
                contentScale = if (fullBleed) ContentScale.Crop else ContentScale.Fit,
                onSuccess = { loaded = true },
                modifier = if (fullBleed) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize(if (plate) 0.76f else 0.58f)
                        .clip(RadioLogoShape)
                        .background(if (loaded) Color.White else Color.Transparent)
                },
            )
        }
    }
}

@Composable
private fun PlayDisc(playing: Boolean, size: Dp, tint: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.58f),
        )
    }
}

@Composable
private fun LiveBadge(modifier: Modifier = Modifier, compact: Boolean = false) {
    val pulse = rememberInfiniteTransition(label = "radioLive").animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "radioLiveDot",
    )
    Row(
        modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.28f))
            .padding(horizontal = if (compact) 7.dp else 10.dp, vertical = if (compact) 3.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(if (compact) 5.dp else 7.dp)
                .graphicsLayer { alpha = pulse.value }
                .background(Color(0xFFFF3B30), CircleShape),
        )
        Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
        Text(
            text = stringResource(Res.string.radio_live),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = Color.White,
        )
    }
}