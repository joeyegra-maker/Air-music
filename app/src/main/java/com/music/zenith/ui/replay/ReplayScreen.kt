package com.music.zenith.ui.replay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.zenith.R
import com.music.zenith.data.model.ROW_ART_PX
import com.music.zenith.data.model.Song
import com.music.zenith.data.model.artworkAt
import com.music.zenith.data.stats.ArtistFacts
import com.music.zenith.data.stats.ReplayPeriod
import com.music.zenith.data.stats.ReplaySummary
import com.music.zenith.ui.components.backdrop.backdrops.layerBackdrop
import com.music.zenith.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.zenith.ui.components.PAGE_GUTTER
import com.music.zenith.ui.icons.ZenithIcons

/** Whether the Replay page is being shown in dark mode (vs light). */
@Composable
private fun isDarkMode(): Boolean =
    MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * The Replay page: four headline cards, four charts and a way to play or share
 * the lot.
 *
 * ## Two ways in to the same numbers
 *
 * The headline cards also live on the Library page, where each one opens this
 * page at its matching chart. They remain here as Replay's own visual summary;
 * the ranked lists below answer the follow-up questions those cards provoke.
 *
 * ## Why the page is washed in the top song's colours
 *
 * The mesh backdrop is the player's, and that is the point: this page is about
 * one particular year of listening, and running it in the colours of the record
 * that defined that year ties the two together without a line of copy saying so.
 * It also means two people's Replays do not look alike, which a fixed brand
 * gradient could never manage.
 */
@Composable
fun ReplayScreen(
    state: ReplayState,
    onPeriodChange: (ReplayPeriod) -> Unit,
    onOpenStory: (ReplayStoryPage) -> Unit,
    onPlaySong: (Song) -> Unit,
    /**
     * Opens the artist's page. The browse id is null for most rows — an artist
     * is counted by name, and the id only rides along when the track that
     * credited them carried one — so the caller has to be able to find the page
     * from the name alone. Same for the album below.
     */
    onOpenArtist: (String?, String) -> Unit,
    onOpenAlbum: (String?, String, String?, String?) -> Unit,
    onShare: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    landingPage: ReplayStoryPage = ReplayStoryPage.INTRO,
    /** What the period menu frosts over, and told when it opens so the host can take a still. */
    backdrop: com.music.zenith.ui.components.backdrop.Backdrop? = null,
    onMenuOpenChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val target = state.summary
    // Ringkasan yang sedang digambar. Saat periode berganti, isi lama dipudarkan
    // dulu, baru ditukar, jadi halaman tidak berkedip ketika data baru tiba.
    var shown by remember { mutableStateOf(target) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(target) {
        val current = shown
        when {
            target == null -> Unit
            current == null -> {
                shown = target
                fade.snapTo(0f)
                fade.animateTo(1f, tween(durationMillis = 450, easing = FastOutSlowInEasing))
            }
            current.period == target.period && current.anchor == target.anchor -> {
                // Data periode yang sama diperbarui: tukar tanpa animasi.
                shown = target
                if (fade.value < 1f) fade.animateTo(1f, tween(durationMillis = 200))
            }
            else -> {
                // Hanya meredup, tidak sampai kosong, supaya halaman tidak berkedip putih.
                fade.animateTo(0.35f, tween(durationMillis = 120))
                shown = target
                fade.animateTo(1f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
            }
        }
    }
    val summary = shown
    // Semua lagu story diunduh sejak halaman ini terbuka; null berarti audio sudah siap.
    var audioProgress by remember(target?.period, target?.anchor) { mutableStateOf<Float?>(0f) }
    LaunchedEffect(target) {
        target?.let { summaryToStore ->
            downloadReplaySound(context.applicationContext, summaryToStore) { audioProgress = it }
        }
    }
    val menu = remember { ReplayPeriodMenuState() }
    // Replay always opens on All time; the period picked last time is not carried over.
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (opened) return@LaunchedEffect
        opened = true
        state.onAnchorChange(java.time.LocalDate.now())
        if (state.period != ReplayPeriod.ALL_TIME) onPeriodChange(ReplayPeriod.ALL_TIME)
    }
    val periodLabel = summary?.localizedLabel(context).orEmpty()
    val artistsTitle = stringResource(R.string.replay_section_artists, periodLabel)
    val songsTitle = stringResource(R.string.replay_section_songs, periodLabel)
    val albumsTitle = stringResource(R.string.replay_section_albums, periodLabel)
    val topGenres = stringResource(R.string.top_genres)

    // Library cards open this same page, but category cards should land on the
    // corresponding chart rather than making the user find it again. Wait for
    // a loaded summary because the loading/empty layouts do not contain these
    // keyed sections yet.
    //
    // Once only per opening, though. Back from an artist or album opened off
    // this page composes it again, and landing a second time threw away
    // wherever it had been scrolled to. Saveable, so it outlives that trip —
    // the page's state is kept while it is on the back stack.
    var landed by rememberSaveable(landingPage) { mutableStateOf(false) }
    LaunchedEffect(landingPage, summary == null) {
        if (landed) return@LaunchedEffect
        val target = when {
            landingPage == ReplayStoryPage.INTRO || landingPage == ReplayStoryPage.MINUTES -> 0
            summary == null || summary.isEmpty -> 0
            else -> replayChartIndex(summary, landingPage)
        }
        listState.scrollToItem(target)
        if (summary != null) landed = true
    }

    val revealModifier = Modifier.graphicsLayer {
        alpha = fade.value
    }

    Box(modifier.fillMaxSize().replayMenuRoot(menu)) {
        val dark = isDarkMode()
        // Hanya latar yang direkam, jadi pill periode (sibling di atasnya) bisa membiaskannya
        // tanpa ikut merekam daftar yang sedang beranimasi.
        val glassSource = rememberLayerBackdrop()
        Box(Modifier.fillMaxSize().layerBackdrop(glassSource)) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            ReplayBackdrop(dark, listState)
        }

        val textColor = if (dark) Color.White else Color.Black

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            item("heading") { Heading(state, Modifier.replayPeriodAnchor(menu, listState), dark) }
            // Item selalu ada (tinggi nol saat All time) supaya bisa dianimasikan.
            item("tabs") {
                // Mengikuti ringkasan yang sedang ditampilkan, jadi baris tab mengembang
                // atau menyusut bersamaan dengan pergantian isi, bukan lebih dulu atau terlambat.
                AnimatedVisibility(
                    visible = (summary?.period ?: state.period) != ReplayPeriod.ALL_TIME,
                    enter = expandVertically(tween(260, easing = FastOutSlowInEasing)) + fadeIn(tween(260)),
                    exit = shrinkVertically(tween(260, easing = FastOutSlowInEasing)) + fadeOut(tween(160)),
                ) {
                    ReplayMonthTabs(
                        state = state,
                        textColor = textColor,
                        onPickYear = { onPeriodChange(ReplayPeriod.THIS_YEAR) },
                        onPickMonth = { month ->
                            state.onAnchorChange(java.time.LocalDate.of(state.anchor.year, month, 1))
                            onPeriodChange(ReplayPeriod.THIS_MONTH)
                        },
                    )
                }
            }


            when {
                state.loading && summary == null -> item("loading") {
                    Box(Modifier.fillMaxWidth().padding(64.dp), Alignment.Center) {
                        CircularProgressIndicator(color = textColor.copy(alpha = 0.6f))
                    }
                }
                summary == null || summary.isEmpty -> item("empty") { EmptyReplay(state.period, dark) }
                else -> {
                    fun section(key: String, content: @Composable () -> Unit) {
                        // Kunci memuat periode, supaya carousel mulai dari awal
                        // dan tidak mewarisi posisi scroll dari periode sebelumnya.
                        item("$key-${summary.period}-${summary.anchor}") { Box(revealModifier) { content() } }
                    }
                    section("headline") {
                        Column(Modifier.padding(horizontal = PAGE_GUTTER + 4.dp)) {
                            Spacer(Modifier.height(18.dp))
                            ReplayHeadline(summary, dark)
                            Spacer(Modifier.height(22.dp))
                        }
                    }
                    section("highlight") {
                        ReplayHighlightCard(audioProgress) { onOpenStory(ReplayStoryPage.INTRO) }
                    }
                    if (summary.artists.isNotEmpty()) {
                        section("artists-title") {
                            ReplaySectionHeader(artistsTitle, dark) { onOpenStory(ReplayStoryPage.ARTISTS) }
                        }
                        section("artists-row") {
                            ArtistCarousel(summary.artistRows(ARTIST_CARD_COUNT)) { index ->
                                summary.artists.getOrNull(index)?.let { onOpenArtist(it.browseId, it.title) }
                            }
                        }
                    }
                    if (summary.songs.isNotEmpty()) {
                        section("songs-title") {
                            ReplaySectionHeader(songsTitle, dark) { onOpenStory(ReplayStoryPage.SONGS) }
                        }
                        section("songs-row") {
                            SongCarousel(summary.songRows(SONG_COUNT), dark) { index ->
                                summary.songs.getOrNull(index)?.let { onPlaySong(it.song) }
                            }
                        }
                    }
                    if (summary.albums.isNotEmpty()) {
                        section("albums-title") {
                            ReplaySectionHeader(albumsTitle, dark) { onOpenStory(ReplayStoryPage.ALBUMS) }
                        }
                        section("albums-row") {
                            AlbumCarousel(summary.albumRows(CHART_LENGTH * 2), dark) { index ->
                                summary.albums.getOrNull(index)?.let {
                                    onOpenAlbum(it.browseId, it.title, it.subtitle, it.artworkUrl)
                                }
                            }
                        }
                    }
                    if (summary.genres.isNotEmpty()) {
                        section("genres-title") {
                            ReplaySectionHeader(topGenres, dark) { onOpenStory(ReplayStoryPage.GENRES) }
                        }
                        section("genres-row") { ReplayGenreCard(summary.genreRows(CHART_LENGTH), dark) }
                        section("genres-gap") { Spacer(Modifier.height(20.dp)) }
                    } else if (ArtistFacts.genresAvailable) {
                        section("genres-pending") {
                            Note(
                                text = stringResource(R.string.genres_pending),
                                dark = dark,
                                modifier = Modifier.padding(horizontal = PAGE_GUTTER + 4.dp),
                            )
                        }
                    }

                    section("habits") { Habits(summary, dark) }
                    item("end") { Spacer(Modifier.height(24.dp)) }
                }
            }
        }

        val thisYear = java.time.LocalDate.now().year
        val firstYear = (state.firstMonth?.year ?: thisYear).coerceAtMost(thisYear)
        ReplayPeriodOverlay(
            menu = menu,
            listState = listState,
            selected = state.period,
            selectedYear = state.anchor.year,
            years = (thisYear downTo firstYear).toList(),
            onSelect = onPeriodChange,
            onSelectYear = { year ->
                if (replayYearOpen(year)) {
                    state.onAnchorChange(
                        if (year == thisYear) java.time.LocalDate.now() else java.time.LocalDate.of(year, 1, 1),
                    )
                    onPeriodChange(ReplayPeriod.THIS_YEAR)
                } else {
                    // Tahun berjalan belum dibuka: masuk lewat bulan saja.
                    state.onAnchorChange(java.time.LocalDate.now())
                    onPeriodChange(ReplayPeriod.THIS_MONTH)
                }
            },
            backdrop = backdrop,
            glassSource = glassSource,
            onMenuOpenChange = onMenuOpenChange,
        )
    }
}

// ── Heading ─────────────────────────────────────────────────────────────────

@Composable
private fun Heading(
    state: ReplayState,
    periodAnchor: Modifier,
    dark: Boolean,
) {
    val textColor = if (dark) Color.White else Color.Black
    Column(Modifier.padding(horizontal = PAGE_GUTTER + 4.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.replay),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 40.sp, lineHeight = 46.sp),
                fontWeight = FontWeight.W800,
                color = textColor,
                modifier = Modifier.weight(1f),
            )
            PeriodPicker(periodAnchor)
        }
        Spacer(Modifier.height(14.dp))
    }
}

/**
 * The four stretches a Replay can cover.
 *
 * Weeks and months rather than a date range, because that is the granularity the
 * listening is actually kept at — see [com.music.zenith.data.stats.ListeningStats].
 * A "last 30 days" chip would have to be answered from monthly totals, which
 * would make it a lie for the first thirty days of every month.
 */
@Composable
private fun PeriodPicker(anchor: Modifier) {
    // The picker itself is [ReplayPeriodDropdown], drawn over the list by
    // [ReplayPeriodOverlay]; this only keeps its place in the heading.
    Spacer(anchor.size(width = 1.dp, height = PERIOD_PILL_HEIGHT))
}

// ── The cards ───────────────────────────────────────────────────────────────

/**
 * The wallet of cards, wherever it is drawn.
 *
 * It lives on the Library page rather than here — see [ReplayScreen]'s note on
 * where each half of Replay belongs — but it is defined alongside the page it
 * summarises, because the two have to keep saying the same thing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReplayCardRow(
    cards: List<ReplayHeroCard>,
    onCardClick: (ReplayStoryPage) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = PAGE_GUTTER + 4.dp),
) {
    val rowState = rememberLazyListState()
    LazyRow(
        modifier = modifier,
        state = rowState,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
    ) {
        items(cards, key = { it.label }) { card ->
            ReplayCreditCard(
                label = card.label,
                value = card.value,
                detail = card.detail,
                artworkUrl = card.artworkUrl,
                onClick = { onCardClick(card.page) },
                modifier = Modifier.width(190.dp),
            )
        }
    }
}

/**
 * Lazy-list index of a chart title after the heading, card row and Replay action.
 * Each preceding chart contributes its title, visible rows and trailing gap.
 */
private fun replayChartIndex(summary: ReplaySummary, page: ReplayStoryPage): Int {
    val artists = summary.artists.isNotEmpty()
    val songs = summary.songs.isNotEmpty()
    // The heading and the play button come first; each chart after them is a
    // title row plus one carousel row.
    fun span(present: Boolean): Int = if (present) 2 else 0

    // Heading, tab bulan (tinggi nol saat All time), headline, lalu tombol Highlight Reel.
    val base = 4
    return when (page) {
        ReplayStoryPage.ARTISTS -> base
        ReplayStoryPage.SONGS -> base + span(artists)
        ReplayStoryPage.ALBUMS -> base + span(artists) + span(songs)
        else -> 0
    }
}

// ── Tail ────────────────────────────────────────────────────────────────────

@Composable
private fun Habits(summary: ReplaySummary, dark: Boolean) {
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = PAGE_GUTTER + 4.dp)) {
        SectionTitleInline(stringResource(R.string.listening_shape), dark)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(stringResource(R.string.songs), summary.distinctSongs.toString(), dark, Modifier.weight(1f))
            StatTile(stringResource(R.string.artists), summary.distinctArtists.toString(), dark, Modifier.weight(1f))
            StatTile(stringResource(R.string.albums), summary.distinctAlbums.toString(), dark, Modifier.weight(1f))
        }
        summary.peakHour?.let {
            Spacer(Modifier.height(10.dp))
            Note(stringResource(R.string.listen_most_around, formatHour(context, it)), dark)
        }
        summary.busiestDay?.let {
            Spacer(Modifier.height(6.dp))
            Note(
                stringResource(
                    R.string.biggest_day_note,
                    formatDay(context, it),
                    formatListening(context, summary.busiestDayMs),
                ),
                dark,
            )
        }
    }
}

@Composable
private fun SectionTitleInline(text: String, dark: Boolean) {
    val textColor = if (dark) Color.White else Color.Black
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.W800,
        color = textColor,
        modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
    )
}

@Composable
private fun StatTile(label: String, value: String, dark: Boolean, modifier: Modifier = Modifier) {
    val textColor = if (dark) Color.White else Color.Black
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(textColor.copy(alpha = 0.09f))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.W800,
            color = textColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor.copy(alpha = 0.55f),
            letterSpacing = 1.sp,
        )
    }
}

@Composable
private fun Note(text: String, dark: Boolean, modifier: Modifier = Modifier) {
    val textColor = if (dark) Color.White else Color.Black
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = textColor.copy(alpha = 0.6f),
        modifier = modifier,
    )
}

@Composable
private fun EmptyReplay(period: ReplayPeriod, dark: Boolean) {
    val emptyColor = if (dark) Color.White else Color.Black
    val emptyVariant = if (dark) Color.White.copy(alpha = 0.4f) else Color.Black.copy(alpha = 0.4f)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = ZenithIcons.Clock,
            contentDescription = null,
            tint = emptyVariant,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.not_enough_listening),
            style = MaterialTheme.typography.titleLarge,
            color = emptyColor,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = when (period) {
                ReplayPeriod.THIS_WEEK -> stringResource(R.string.not_enough_this_week)
                ReplayPeriod.THIS_MONTH -> stringResource(R.string.not_enough_this_month)
                else -> stringResource(R.string.replay_empty_description)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = emptyColor.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * How far down each chart the page goes.
 *
 * Five. Ten was the first guess and it made the page a scroll of forty rows
 * whose second half nobody has an opinion about — a top five is a result, and a
 * top ten is a list.
 */
private const val CHART_LENGTH = 5

private const val ARTIST_CARD_COUNT = 10
private const val SONG_COUNT = 9
private const val SONGS_PER_COLUMN = 3
private const val CARD_IMAGE_PX = 640
private val BACKDROP_HEIGHT = 520.dp
/**
 * The soft multicolour wash behind the top of the page, fading into the page
 * colour. It scrolls away with the heading rather than staying fixed.
 */
@Composable
private fun ReplayBackdrop(dark: Boolean, listState: LazyListState) {
    val page = MaterialTheme.colorScheme.background
    val strength = if (dark) 0.8f else 1f
    // Heights of the items seen so far, to turn the list position into a scroll distance.
    val itemSizes = remember(listState) { mutableMapOf<Int, Int>() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(BACKDROP_HEIGHT)
            .graphicsLayer {
                listState.layoutInfo.visibleItemsInfo.forEach { itemSizes[it.index] = it.size }
                var scrolled = listState.firstVisibleItemScrollOffset.toFloat()
                for (index in 0 until listState.firstVisibleItemIndex) {
                    // An item never measured means the list jumped far past the backdrop.
                    scrolled += itemSizes[index]?.toFloat() ?: size.height
                    if (scrolled >= size.height) break
                }
                translationY = -scrolled.coerceAtMost(size.height)
            }
            .drawBehind {
                val w = size.width
                val h = size.height
                fun glow(color: Color, cx: Float, cy: Float, r: Float, a: Float) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(color.copy(alpha = a * strength), color.copy(alpha = 0f)),
                            center = Offset(w * cx, h * cy),
                            radius = w * r,
                        ),
                    )
                }
                // Digambar dari lapisan terbawah: merah muda dulu, hijau mint paling atas.
                glow(Color(0xFFF0407A), 1.04f, 0.36f, 0.74f, 1.00f)
                glow(Color(0xFF5A4CF0), 0.92f, 0.08f, 1.00f, 1.00f)
                glow(Color(0xFF3E9BF2), 0.42f, 0.00f, 0.80f, 0.90f)
                glow(Color(0xFF6FE8C4), 0.00f, 0.03f, 1.14f, 1.00f)
                drawRect(Brush.verticalGradient(0.35f to page.copy(alpha = 0f), 0.92f to page))
            },
    )
}

/** "You've listened for over N minutes since 2015." with the amount in bold. */
@Composable
private fun ReplayHeadline(summary: ReplaySummary, dark: Boolean) {
    val context = LocalContext.current
    val textColor = if (dark) Color.White else Color.Black
    val amount = stringResource(R.string.replay_minutes_amount, formatMinutes(summary.totalMs))
    val full = when (summary.period) {
        ReplayPeriod.ALL_TIME -> stringResource(
            R.string.replay_head_since,
            amount,
            summary.since?.take(4) ?: summary.anchor.year.toString(),
        )
        ReplayPeriod.THIS_WEEK -> stringResource(R.string.replay_head_week, amount)
        else -> stringResource(R.string.replay_head_in, amount, summary.localizedLabel(context))
    }
    val text = remember(full, amount, textColor) {
        buildAnnotatedString {
            append(full)
            val start = full.indexOf(amount)
            if (start >= 0) {
                addStyle(SpanStyle(color = textColor, fontWeight = FontWeight.W800), start, start + amount.length)
            }
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.headlineLarge.copy(
            fontSize = 36.sp,
            lineHeight = 44.sp,
            fontWeight = FontWeight.W700,
            letterSpacing = (-0.5).sp,
        ),
        color = textColor.copy(alpha = 0.5f),
    )
}



@Composable
private fun ReplaySectionHeader(title: String, dark: Boolean, onClick: () -> Unit) {
    val textColor = if (dark) Color.White else Color.Black
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = PAGE_GUTTER + 4.dp, end = PAGE_GUTTER + 4.dp, top = 28.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
            fontWeight = FontWeight.W700,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            imageVector = ZenithIcons.ChevronRight,
            contentDescription = null,
            tint = textColor.copy(alpha = 0.5f),
            modifier = Modifier.padding(start = 4.dp).size(18.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistCarousel(rows: List<ReplayRow>, onClick: (Int) -> Unit) {
    val cardWidth = minOf((LocalConfiguration.current.screenWidthDp * 0.6f).dp, 300.dp)
    val rowState = rememberLazyListState()
    LazyRow(
        state = rowState,
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER + 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
    ) {
        items(rows, key = { it.key }) { row ->
            ArtistCard(row, cardWidth) { onClick(row.rank - 1) }
        }
    }
}

/**
 * Baris tab seperti Apple Music: tahun penuh, lalu Jan sampai Des. Bulan yang
 * belum terjadi atau sebelum data pertama dipudarkan dan tidak bisa dipilih.
 */
@Composable
private fun ReplayMonthTabs(
    state: ReplayState,
    textColor: Color,
    onPickYear: () -> Unit,
    onPickMonth: (Int) -> Unit,
) {
    val year = state.anchor.year
    val now = java.time.YearMonth.now()
    val first = state.firstMonth
    val selectedMonth = if (state.period == ReplayPeriod.THIS_MONTH) state.anchor.monthValue else 0
    val names = remember {
        java.time.Month.values().map {
            it.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
                .replaceFirstChar { c -> c.uppercase() }
        }
    }
    val tabsState = rememberLazyListState(initialFirstVisibleItemIndex = selectedMonth)
    LaunchedEffect(selectedMonth) { tabsState.animateScrollToItem(selectedMonth) }
    LazyRow(
        state = tabsState,
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER + 4.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "year") {
            ReplayTab(
                label = year.toString(),
                selected = state.period == ReplayPeriod.THIS_YEAR,
                enabled = replayYearOpen(year),
                textColor = textColor,
                onClick = onPickYear,
            )
        }
        items(12, key = { "month-$it" }) { index ->
            val month = index + 1
            val ym = java.time.YearMonth.of(year, month)
            val enabled = !ym.isAfter(now) && (first == null || !ym.isBefore(first))
            ReplayTab(
                label = names[index],
                selected = selectedMonth == month,
                enabled = enabled,
                textColor = textColor,
                onClick = { onPickMonth(month) },
            )
        }
    }
}

@Composable
private fun ReplayTab(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    textColor: Color,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        fontSize = 22.sp,
        fontWeight = FontWeight.W700,
        color = textColor.copy(
            alpha = when {
                selected -> 1f
                enabled -> 0.38f
                else -> 0.16f
            },
        ),
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
    )
}

/** Batang equalizer yang bergerak selama audio story disiapkan. */
@Composable
private fun ReplayEqualizer(color: Color) {
    val transition = rememberInfiniteTransition(label = "replayEqualizer")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "replayEqualizerPhase",
    )
    Canvas(Modifier.size(16.dp)) {
        val bar = size.width / 7f
        // Fase tiap batang berbeda supaya geraknya seperti gelombang.
        listOf(0f, 2.1f, 4.0f, 1.2f).forEachIndexed { index, offset ->
            val level = 0.3f + 0.7f * ((kotlin.math.sin(phase + offset) + 1f) / 2f)
            val height = size.height * level
            drawRoundRect(
                color = color,
                topLeft = Offset(index * bar * 2f, size.height - height),
                size = Size(bar, height),
                cornerRadius = CornerRadius(bar / 2f),
            )
        }
    }
}

/** Tombol pill berwarna di bawah headline. Tap membuka story. */
@Composable
private fun ReplayHighlightCard(progress: Float?, onClick: () -> Unit) {
    // Netral dan transparan: ikut tema terang/gelap, warna latar tetap tembus.
    val content = MaterialTheme.colorScheme.onBackground
    Row(
        Modifier
            .padding(horizontal = PAGE_GUTTER + 4.dp)
            .padding(top = 4.dp, bottom = 8.dp)
            .clip(CircleShape)
            .background(content.copy(alpha = 0.07f))
            .clickable(enabled = progress == null, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (progress == null) {
            Icon(
                imageVector = ZenithIcons.Play,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(16.dp),
            )
        } else {
            ReplayEqualizer(content)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (progress == null) "Highlight Reel" else stringResource(R.string.replay_preparing_audio),
            fontSize = 16.sp,
            fontWeight = FontWeight.W700,
            color = if (progress == null) content else content.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun ArtistCard(row: ReplayRow, width: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .width(width)
            .aspectRatio(0.75f)
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xFF1C1C1E))
            .clickable(onClick = onClick),
    ) {
        if (row.artworkUrl != null) {
            AsyncImage(
                model = row.artworkUrl.artworkAt(CARD_IMAGE_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val hue = (row.title.hashCode().toFloat() % 360f + 360f) % 360f
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color.hsl(hue, 0.5f, 0.42f), Color.hsl((hue + 40f) % 360f, 0.55f, 0.28f)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = row.title.take(1).uppercase(),
                    fontSize = 96.sp,
                    fontWeight = FontWeight.W800,
                    color = Color.White.copy(alpha = 0.35f),
                )
            }
        }
        if (row.artworkUrl != null) {
            ReplayCardBottomBlur(
                model = row.artworkUrl.artworkAt(CARD_IMAGE_PX),
                cardWidth = width,
                cardHeight = width / 0.75f,
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        0.78f to Color.Black.copy(alpha = 0.28f),
                        1f to Color.Black.copy(alpha = 0.62f),
                    ),
                ),
        )
        Text(
            text = row.rank.toString(),
            style = MaterialTheme.typography.displayMedium.copy(
                fontSize = 60.sp,
                shadow = Shadow(color = Color.Black.copy(alpha = 0.35f), blurRadius = 16f),
            ),
            fontWeight = FontWeight.W800,
            color = Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 8.dp),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 12.dp, end = 12.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.W600,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.replay_minutes_amount, grouped(row.ms / 60_000)),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongCarousel(rows: List<ReplayRow>, dark: Boolean, onClick: (Int) -> Unit) {
    val columns = rows.chunked(SONGS_PER_COLUMN)
    val columnWidth = (LocalConfiguration.current.screenWidthDp - 72).dp
    val rowState = rememberLazyListState()
    LazyRow(
        state = rowState,
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER + 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
    ) {
        items(columns, key = { it.first().key }) { column ->
            Column(Modifier.width(columnWidth)) {
                column.forEach { row ->
                    SongRow(row, dark) { onClick(row.rank - 1) }
                }
            }
        }
    }
}

@Composable
private fun SongRow(row: ReplayRow, dark: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val textColor = if (dark) Color.White else Color.Black
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = row.rank.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.W800,
            color = textColor,
            modifier = Modifier.width(30.dp),
        )
        if (row.artworkUrl != null) {
            AsyncImage(
                model = row.artworkUrl.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(shape),
            )
        } else {
            InitialTile(row.title, 56.dp, shape)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.W600,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(row.subtitle, context.replayCount(row.plays, R.plurals.replay_play_count))
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = textColor.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AlbumCarousel(rows: List<ReplayRow>, dark: Boolean, onClick: (Int) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER + 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(rows, key = { it.key }) { row ->
            AlbumCard(row, 156.dp, dark) { onClick(row.rank - 1) }
        }
    }
}

@Composable
private fun AlbumCard(row: ReplayRow, width: Dp, dark: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val textColor = if (dark) Color.White else Color.Black
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.width(width).clip(shape).clickable(onClick = onClick)) {
        if (row.artworkUrl != null) {
            AsyncImage(
                model = row.artworkUrl.artworkAt(CARD_IMAGE_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width).clip(shape),
            )
        } else {
            InitialTile(row.title, width, shape)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = row.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.W600,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = row.subtitle ?: formatListening(context, row.ms),
            style = MaterialTheme.typography.bodyMedium,
            color = textColor.copy(alpha = 0.55f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
