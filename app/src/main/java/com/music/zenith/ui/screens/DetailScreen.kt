package com.music.zenith.ui.screens

import com.music.zenith.ui.components.trackArtSize
import android.os.Build
import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.music.zenith.R

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable

import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import com.music.zenith.ui.components.GLASS_JELLY_PRESS_WIDE
import com.music.zenith.ui.components.PageChromeAccent
import com.music.zenith.ui.theme.legibleOn
import com.music.zenith.ui.components.PageChromeTint
import com.music.zenith.ui.components.GlassAlertDialog
import com.music.zenith.ui.components.AlertAction
import com.music.zenith.ui.components.AlertRule
import com.music.zenith.ui.components.rememberMacOSPopupState
import com.music.zenith.data.stats.ArtistFacts
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.music.zenith.ui.components.glassJelly
import com.music.zenith.ui.components.liquidGlassRim
import com.music.zenith.ui.components.LocalLiquidGlassEnabled
import com.music.zenith.ui.components.isGlassSupported
import androidx.compose.ui.draw.shadow
import com.music.zenith.ui.components.continuous
import com.music.zenith.ui.components.FadingText
import com.music.zenith.ui.components.longPressMenuClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import com.music.zenith.data.model.LibraryState
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberOverscrollEffect
import com.music.zenith.ui.utils.PullDownOverscrollEffect
import com.music.zenith.ui.utils.rememberIosOverscrollEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.zenith.ui.components.coverFlightSource
import com.music.zenith.ui.components.LocalSettledMosaic
import com.music.zenith.ui.graphics.forPixelAccess
import com.music.zenith.ui.graphics.paletteSwatches
import com.music.zenith.ui.graphics.toImageBitmap
import androidx.core.graphics.ColorUtils
import com.music.zenith.ui.components.coverFlightTarget
import com.music.zenith.ui.components.coverFlightClip
import com.music.zenith.ui.components.coverFlightClipRendered
import com.music.zenith.ui.components.RegisterCoverFlightGrab
import com.music.zenith.ui.player.CanvasFrameGrab
import com.music.zenith.ui.components.rememberCoverFlightTap
import com.music.zenith.ui.components.enterReveal
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.Crossfade
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.clipPath
import coil3.compose.LocalPlatformContext
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.transformations
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import com.music.zenith.data.LocalGroups
import com.music.zenith.data.OfflinePlaylists
import com.music.zenith.data.matchesSearch
import com.music.zenith.data.sortedForLibrary
import com.music.zenith.data.useTrackTags
import com.music.zenith.ui.components.CoverPlaceholder
import com.music.zenith.data.canvas.AppleArtistArt
import com.music.zenith.data.DebugLog as Log
import com.music.zenith.data.canvas.AppleAlbumInfoRepository
import com.music.zenith.data.canvas.audioQualityLabel
import com.music.zenith.sharedui.resources.Res as SharedRes
import com.music.zenith.sharedui.resources.ic_lossless
import org.jetbrains.compose.resources.painterResource
import com.music.zenith.data.canvas.AppleArtistArtRepository
import com.music.zenith.data.canvas.releaseDateText
import com.music.zenith.data.canvas.appleCatalogue
import com.music.zenith.data.canvas.AlbumLogo
import com.music.zenith.data.canvas.AlbumLogoPaperTransformation
import com.music.zenith.data.canvas.LogoImageLoader
import com.music.zenith.data.canvas.AlbumLogoRepository
import com.music.zenith.data.canvas.ArtistSignature
import com.music.zenith.data.canvas.ArtistSignatureRepository
import com.music.zenith.data.canvas.SignatureInkTransformation
import com.music.zenith.data.canvas.keyColors
import com.music.zenith.data.canvas.CanvasArtwork
import com.music.zenith.data.canvas.CanvasRepository
import com.music.zenith.data.model.BrowseType
import com.music.zenith.data.model.DetailPage
import com.music.zenith.data.model.CARD_ART_PX
import com.music.zenith.data.model.HEADER_ART_PX
import com.music.zenith.data.model.ROW_ART_PX
import com.music.zenith.data.model.popularTrackIds
import com.music.zenith.data.model.HomeShelf
import com.music.zenith.data.model.ShelfItem
import com.music.zenith.data.settings.SongSort
import com.music.zenith.data.model.Song
import com.music.zenith.data.model.SubscriptionState
import com.music.zenith.data.model.UiState
import com.music.zenith.data.model.artworkAt
import com.music.zenith.data.model.durationMillis
import com.music.zenith.data.model.playingRowMatcher
import com.music.zenith.data.settings.AppSettings
import com.music.zenith.ui.components.DownloadedBadge
import com.music.zenith.ui.components.ExplicitSongTitle
import com.music.zenith.ui.components.LIBRARY_GRID_SPACING
import com.music.zenith.ui.components.MessageState
import com.music.zenith.ui.components.PAGE_GUTTER
import com.music.zenith.ui.components.NUMBERED_ROW_DIVIDER_INSET
import com.music.zenith.ui.components.RowMoreButton
import com.music.zenith.ui.components.ROW_DIVIDER_INSET
import com.music.zenith.ui.components.SHELF_CARD_WIDTH
import com.music.zenith.ui.components.SongRow
import com.music.zenith.ui.components.SearchPlayingBars
import com.music.zenith.ui.components.libraryGrid
import com.music.zenith.ui.components.lightweightLiquidGlass
import com.music.zenith.ui.components.thumbnailBorder
import com.music.zenith.ui.components.detailSkeleton
import com.music.zenith.ui.components.isLosslessQuality
import com.music.zenith.ui.components.topBarContentPadding
import com.music.zenith.ui.components.trackColumnWidth
import com.music.zenith.ui.haptics.Haptic
import com.music.zenith.ui.haptics.rememberHaptics
import com.music.zenith.ui.icons.ZenithIcons
import com.music.zenith.ui.player.CanvasArtworkPlayer
import com.music.zenith.ui.player.appleFlowAvailable
import com.music.zenith.ui.player.heroScrollBlurPx
import com.music.zenith.ui.player.heroProgressiveBlurEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import com.music.zenith.ui.theme.ArtworkPalette
import com.music.zenith.ui.theme.rememberArtworkPalette
import kotlin.math.roundToInt
import java.util.Locale
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.drawscope.clipRect
import com.music.zenith.data.YtMusicRepository

private const val MAX_ARTIST_SONGS = 20
private const val SONGS_PER_COLUMN = 4
private const val ARTIST_ROW_MAX_ITEMS = 5

/** Content that arrives after the page is already up fades in instead of popping in. */
private fun androidx.compose.foundation.lazy.LazyItemScope.arriveFade(): Modifier =
    Modifier.animateItem(
        fadeInSpec = androidx.compose.animation.core.tween(
            durationMillis = 380,
            easing = androidx.compose.animation.core.FastOutSlowInEasing,
        ),
        placementSpec = null,
        fadeOutSpec = null,
    )

/** The artist photo, very slightly taller than it is wide. */
private const val ARTIST_PHOTO_RATIO = 0.95f

/** The framed sleeve on a release page, as a fraction of the page width. */
private const val SLEEVE_FRACTION = 0.76f

/** ...and of its height, so a landscape window still shows the title under it. */
private const val SLEEVE_MAX_HEIGHT = 0.5f

private val SLEEVE_CORNER = 20.dp
private val SLEEVE_SHAPE = RoundedCornerShape(SLEEVE_CORNER)
private val SLEEVE_SHADOW = 18.dp

/** Shuffle and Add to Library either side of the release page's Play pill. */
private val RELEASE_SIDE_BUTTON = 50.dp
private val RELEASE_ACTION_GAP = 14.dp

/**
 * Past this the Play pill stops growing, so neither a tablet nor a wide phone
 * gets a bar. Termasuk gutter kiri-kanan (24dp per sisi): sisa ~288dp untuk
 * Shuffle, Play, dan Add, sehingga Play ~160dp dan tombol samping ~41dp dari
 * tepi layar 360dp, seperti Apple Music.
 */
private val RELEASE_ACTIONS_MAX_WIDTH = 336.dp
/**
 * Where the search field sits once it is open — directly under the header,
 * which is item zero. The one place that has to know, so that opening the
 * search can carry the page up to it.
 */
private const val SEARCH_ITEM_INDEX = 1

/** The inset the header text and the action pills share. */
private val HEADER_GUTTER = PAGE_GUTTER + 8.dp

/** Extra breathing room for the editorial copy on album and artist pages. */
private val ABOUT_GUTTER = PAGE_GUTTER + 6.dp

/** The artist bio and everything below it: the page edge every page shares. */
private val ARTIST_CONTENT_GUTTER = PAGE_GUTTER

/**
 * How far past the foot of the artist photo the name is allowed to hang.
 *
 * Sat flush to the bottom of the picture it lands wherever the picture happens
 * to be busy, and on a photo with anything going on down there the name reads
 * as part of it rather than as a caption to it. Dropped clear, it sits on the
 * blurred colour instead, which has nothing in it to compete.
 */
private val HEADER_DROP = 44.dp

/** How far the artist name/logo and everything under it sit above the usual [HEADER_DROP]. */
private val ARTIST_HEADER_LIFT = 64.dp

/** The artist action row: a large Play flanked by two smaller glass circles. */
private val ARTIST_PLAY_BUTTON = 70.dp

/** A larger share of a smaller circle than the release headers' 0.44. */
private const val ARTIST_PLAY_ICON_SCALE = 0.56f
private val ARTIST_SIDE_BUTTON = 52.dp
private val ARTIST_ACTION_GAP = 24.dp

/** The title logo's widest share of the page, and tallest share of the photo. */
private const val ARTIST_LOGO_WIDTH = 0.82f

/** The signature closing the About section. */
private val ABOUT_LOGO_HEIGHT = 56.dp

/** A signature is drawn at this share of a title logo's size. */
private const val SIGNATURE_SCALE = 0.9f
private const val ARTIST_LOGO_MAX_HEIGHT = 0.30f

private const val LOGO_RETRIES = 2
private const val LOGO_RETRY_DELAY_MS = 800L

/** Vector signatures decode at this width so small files stay crisp laid out large. */
private const val SVG_DECODE_WIDTH = 1600

/** An album title logo's widest share of the page, and its tallest height in dp. */
private const val ALBUM_LOGO_WIDTH = 0.7f
private const val ALBUM_LOGO_MAX_HEIGHT_DP = 96

/** A GIF logo is a full 16:9 frame the uploader already framed, so it gets the whole width and a taller cap. */
private const val ALBUM_GIF_MAX_HEIGHT_DP = 200

/** Height the header reserves for a framed logo (one title line); the logo itself overflows upward. */
internal const val ALBUM_LOGO_SLOT_DP = 40

private const val ALBUM_GIF_TRIM_BOTTOM = 0.08f

private val CREDIT_SEPARATOR = Regex(""",\s|\s&\s|\s(?:x|and|feat\.?|ft\.?|with)\s""", RegexOption.IGNORE_CASE)

/** Whether this reads as several artists credited together rather than one name. */
private fun String.looksLikeCredit() = CREDIT_SEPARATOR.containsMatchIn(this)

/**
 * Album / artist / playlist page. Rendered inside the main content area
 * rather than as a sheet, so the tab bar and mini player stay visible.
 *
 * The page paints itself in the artwork's own colours — one solid tint behind
 * everything, secondary text in a lighter shade of the same hue, and an accent
 * taken off the sleeve for whatever is playing. See [rememberArtworkPalette]
 * for how those are derived and kept legible.
 *
 * A release is one layer: the list, sleeve and all, on a flat colour. An
 * artist page adds [PageBackground] under it — the photograph, dissolving into
 * the tint — since that picture runs edge to edge up under the bar. Nothing in
 * either is re-blurred while the page scrolls.
 */
@Composable
fun DetailScreen(
    page: DetailPage,
    currentSong: Song?,
    isPlaying: Boolean,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
    /** The Play button: the songs from the top, in order. */
    onPlay: (List<Song>) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    onSectionItemClick: (ShelfItem) -> Unit,
    onArtistClick: (String, String) -> Unit,
    onAddSuggested: (Song) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    activeShelf: HomeShelf? = null,
    onActiveShelfChange: (HomeShelf?) -> Unit = {},
    /**
     * Holding one of the album cards on an artist page — the same menu the
     * shelves on every other tab open, so a release can be queued from
     * wherever it is seen rather than only from its own page.
     */
    onSectionItemLongPress: ((ShelfItem) -> Unit)? = null,
    /**
     * Whether the filter box is open under the header. Owned by the caller
     * because the control that opens it sits in the top bar, beside the sort
     * and overflow buttons, not on this page.
     */
    searching: Boolean = false,
    onSearchingChange: (Boolean) -> Unit = {},
    /**
     * Saves this release to the account's library, or takes it out —
     * [DetailPage.library] says which way round. Null hides the control
     * entirely, which is the answer for a guest and for the pages YouTube never
     * offers to save; there is nothing to show a signed-out user here that
     * wouldn't just be refused.
     */
    onToggleLibrary: (() -> Unit)? = null,
    /**
     * Subscribes to this artist's channel, or unsubscribes —
     * [DetailPage.subscription] says which way round. The artist page's answer
     * to [onToggleLibrary], and null in the same circumstances: a guest, or a
     * page whose header never offered the button.
     */
    onToggleSubscription: (() -> Unit)? = null,
    /** Library state of releases shown as cards on this page, by browse id. */
    releaseLibrary: Map<String, LibraryState> = emptyMap(),
    onLoadReleaseLibrary: ((String) -> Unit)? = null,
    /** Null where saving isn't offered — a guest. */
    onToggleReleaseLibrary: ((String) -> Unit)? = null,
    /**
     * How the track list is ordered — the release's own running order by
     * default, or alphabetical. Owned by the caller rather than this page
     * because the control for it lives in the top bar, alongside the account
     * photo, not in this header.
     */
    songSort: SongSort = SongSort.DEFAULT,
    /**
     * Set when this page is a device folder — Downloads, Local Music and the
     * like. The header is the same as any playlist's; under it, instead of one
     * running order, come the folder's Songs / Artists / Albums tabs. See
     * [LocalFolder].
     */
    folder: LocalFolder? = null,
    /**
     * Set while this playlist's songs are being rearranged: drawn in place of
     * the track list, over the same page colour, and handed the page's
     * [ArtworkPalette] so it reads as this page rather than a sheet over it.
     */
    reorder: (@Composable (ArtworkPalette) -> Unit)? = null,
    /** Membuka popup tambah lagu. Hanya diberikan untuk playlist milik akun; null menyembunyikan tombolnya. */
    onAddSongs: (() -> Unit)? = null,
    /** Mengetuk chip transisi di halaman mix: daftar lagu dan indeks lagu keluar. Null membuat chip hanya tampilan. */
    onEditMixTransition: ((List<Song>, Int) -> Unit)? = null,
) {
    val mixPage = rememberMixPageState(page)
    val rawSongs = (page.songs as? UiState.Success)?.data.orEmpty()
    // A folder keeps its own sort — the one its top bar menu sets — rather
    // than the per-page one a release takes.
    val folderSort = folder?.sort
    val songs = remember(rawSongs, songSort, folderSort) {
        if (folderSort != null) rawSongs.sortedForLibrary(folderSort) else rawSongs.sortedForDetail(songSort)
    }
    // What a numbered row shows regardless of [songSort] — an album's track
    // numbers are the sleeve's own and must not relabel themselves to match
    // wherever a sort put the row. An album grouped off a device's files
    // numbers from its tags where they say, since a release with a track
    // missing must not renumber the rest.
    val originalTrackNumbers = remember(rawSongs) {
        val byTag = rawSongs.useTrackTags()
        rawSongs.withIndex().associate { (i, s) -> s.videoId to ((if (byTag) s.trackNumber else null) ?: (i + 1)) }
    }
    // Lagu paling populer di album ini (jumlah putar tertinggi), ditandai titik kecil.
    val popularIds = remember(rawSongs, page.type) {
        if (page.type == BrowseType.ALBUM) rawSongs.popularTrackIds() else emptySet()
    }
    val isArtist = page.type == BrowseType.ARTIST
    // Hero full-bleed menjulur ke bawah teks, jadi cover terbang menutupi teks
    // di sana. Teks di halaman seperti ini menunggu cover mendarat.
    val textAfterFlight = page.isAlbumHero() || page.isMixHero() || page.isLikedMusic() ||
        page.covers.isNotEmpty() || page.isFolderCover()
    // Whether the top release card's album is already saved isn't on the shelf
    // item; it is read off the album once, as soon as the card is known.
    val topReleaseId = if (isArtist) page.sections.topRelease()?.browseId else null
    LaunchedEffect(topReleaseId) { topReleaseId?.let { onLoadReleaseLibrary?.invoke(it) } }
    // Apple Music's hero photo and title logo for this artist, found by name and
    // confirmed by a shared title in both catalogues — so it waits for the
    // page's songs. Null until (and unless) it arrives; the YouTube header
    // stands in meanwhile.
    var appleArt by remember(page.browseId) {
        mutableStateOf(if (isArtist) AppleArtistArtRepository.cached(page.browseId) else null)
    }
    val songsLoading = page.songs is UiState.Loading
    LaunchedEffect(page.browseId, page.title, songsLoading) {
        if (isArtist && !songsLoading) {
            appleArt = AppleArtistArtRepository.artFor(page.browseId, page.title) { page.appleCatalogue() } ?: appleArt
        }
    }
    // Secondary provider: handwritten signature from the user's own
    // artist-signature API. Drawn only when Apple has no title logo.
    val signatureEnabled by AppSettings.signatureApiEnabled.collectAsStateWithLifecycle()
    val signatureBaseUrl by AppSettings.signatureApiUrl.collectAsStateWithLifecycle()
    val signatureUpdates by ArtistSignatureRepository.updates.collectAsStateWithLifecycle()
    // Diisi dari cache sejak frame pertama, supaya kembali ke halaman ini tidak
    // sempat menampilkan nama polos sebelum signature muncul lagi.
    var signature by remember(page.browseId) {
        mutableStateOf(
            ArtistSignatureRepository.cached(
                page.title,
                ArtistSignatureRepository.effectiveBaseUrl(signatureEnabled, signatureBaseUrl),
            ).takeIf { isArtist },
        )
    }
    // Opened from a track, the title is the whole credit ("A, B & C") until the
    // page loads and swaps in the one artist's name. Searching a credit finds
    // nobody, so a title that reads as several artists waits for that swap; any
    // other name starts the moment the page opens.
    val nameSettled = !page.title.looksLikeCredit() || page.songs !is UiState.Loading
    LaunchedEffect(page.browseId, page.title, nameSettled, signatureEnabled, signatureBaseUrl, signatureUpdates) {
        if (!isArtist || !nameSettled) return@LaunchedEffect
        val base = ArtistSignatureRepository.effectiveBaseUrl(signatureEnabled, signatureBaseUrl)
        if (base == null) {
            signature = null
            return@LaunchedEffect
        }
        // Bounded retries with backoff: a sleeping self-hosted API needs
        // ~30-60s to wake (Render free tier), and a single miss here would
        // otherwise stand until the page is reopened. Genuine misses aren't
        // cached, so retrying is cheap. Covers roughly a full wake cycle.
        val backoff = listOf(0L, 5_000L, 15_000L, 30_000L)
        for (wait in backoff) {
            if (wait > 0) delay(wait)
            // Tiap halaman dibuka API ditanya sekali, supaya signature yang diganti di web
            // ikut berganti. Signature dari cache disk sudah tampil sejak frame pertama.
            val fresh = ArtistSignatureRepository.refresh(page.title, base)
            if (fresh != null) {
                signature = fresh.signature
                return@LaunchedEffect
            }
            // API gagal (mis. belum bangun): bila cache sudah tampil, tidak perlu mengulang.
            if (signature != null) return@LaunchedEffect
        }
    }
    // Liked Music: warna halaman diambil dari tint cover hero (cache yang sama dengan
    // LikedFluidBackground), bukan dari thumbnail halaman yang baru ada setelah daftar
    // lagu datang. Jadi halaman tidak mulai hitam lalu loncat ke warna lain.
    val isLikedPage = page.isLikedMusic()
    val likedCovers = if (isLikedPage) rememberLikedCovers(page.browseId, songs) else emptyList()
    val likedTint = if (isLikedPage) rememberMostPlayedTint(likedCovers, LIKED_COLORS) else null
    // The album logo loads further down, so its colour is handed back up here.
    var albumPageColor by remember(page.browseId) { mutableStateOf<Int?>(null) }
    val albumCustom = if (page.canCustomize()) {
        AlbumCustomizer.effective(LocalContext.current, page.browseId)
    } else {
        null
    }
    val customPageColor = (if (isArtist) signature?.pageColor ?: signature?.companion?.pageColor else albumCustom?.pageColor ?: albumPageColor)
        ?.let { Color(it) }
    val palette = rememberArtworkPalette(
        // Folder perangkat (Local, Downloads, Cached) tidak punya sampul sendiri:
        // warnanya diambil dari cover lagu pertama, sama dengan hero, supaya
        // halamannya menyatu seperti halaman artis.
        imageUrl = if (isLikedPage) {
            null
        } else {
            appleArt?.heroUrl ?: page.thumbnailUrl
                ?: if (page.isFolderCover()) songs.firstOrNull { it.thumbnailUrl != null }?.thumbnailUrl else null
        },
        keyColors = customPageColor?.let {
            com.music.zenith.ui.theme.ArtworkKeyColors(background = it, accent = appleArt?.keyColors()?.accent ?: it)
        } ?: appleArt?.keyColors() ?: page.mix?.let { mixKeyColors(it) }
            ?: likedTint?.let { com.music.zenith.ui.theme.ArtworkKeyColors(background = it[1], accent = it[2]) },
    )
    // Fade atas/bawah di level app memakai warna yang sama dengan halaman ini.
    // Halaman artis ikut, supaya fade-nya gelap saat halaman artis dipaksa gelap.
    // Setiap halaman detail melaporkan warnanya sendiri. Album dan mix berwarna
    // wash penuh; lainnya memakai background.
    val chromeTint = if (page.isAlbumHero() || page.isMixHero()) palette.wash else palette.background
    SideEffect { PageChromeTint.set(page.browseId, chromeTint) }
    // Apple tidak punya art untuk artis ini: foto header YouTube dan warna halaman
    // dititipkan ke Song Info supaya salinannya bisa dipakai preview web.
    val ytPhoto = page.thumbnailUrl
    SideEffect {
        if (isArtist && appleArt == null && ytPhoto != null && palette.ready) {
            com.music.zenith.ui.components.ArtistPageSnapshot.set(
                browseId = page.browseId,
                name = page.title,
                photoUrl = ytPhoto,
                wash = palette.wash,
                elevated = palette.elevated,
                accent = palette.accent,
            )
        } else {
            com.music.zenith.ui.components.ArtistPageSnapshot.clear(page.browseId)
        }
    }
    androidx.compose.runtime.DisposableEffect(page.browseId) {
        onDispose { com.music.zenith.ui.components.ArtistPageSnapshot.clear(page.browseId) }
    }
    // Cadangan untuk preview web saat Apple Music tidak punya album ini.
    SideEffect {
        if (page.type == BrowseType.ALBUM && ytPhoto != null && palette.ready) {
            com.music.zenith.ui.components.ArtistPageSnapshot.setAlbum(
                title = page.title,
                coverUrl = ytPhoto.artworkAt(HEADER_ART_PX) ?: ytPhoto,
                wash = palette.wash,
                elevated = palette.elevated,
            )
        }
    }
    // Halaman artis dengan logo (Apple Music atau komunitas): warna dari server
    // juga dipakai tombol back, share, tab aktif, dan mini player.
    val chromeAccentColor: Color? = if (isArtist) {
        val communityLogo = signature?.takeIf { it.framed }
        val apple = appleArt
        when {
            communityLogo != null ->
                (communityLogo.accent ?: apple?.keyColor)?.let { Color(it) }
            apple?.logoUrl != null -> apple.keyColor?.let { Color(it) }
            else -> null
        }
        } else {
            null
        }
        val pageDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val legibleChromeAccent = remember(chromeAccentColor, palette.wash, pageDark) {
            chromeAccentColor?.legibleOn(palette.wash, pageDark)
        }
        SideEffect {
            if (page.type != BrowseType.ALBUM && !page.canCustomize()) {
                PageChromeAccent.set(page.browseId, legibleChromeAccent)
            }
        }
        if (page.canCustomize()) AlbumCustomizerHost(page.browseId, page.title)

        // Narrowing the running order in place — the release equivalent of the
    // filter box on the Local Music tab, and the one thing a long track list
    // needs that scrolling can't give it. [searching] says whether it is open;
    // the text itself is the page's, and goes when the box does: a filter left
    // on an album that was closed and reopened would be a page that appears to
    // have lost most of its tracks.
    var query by rememberSaveable(page.browseId) { mutableStateOf("") }
    // Whether the field still owes the keyboard an appearance. Held here rather
    // than in the field, which is a row in a lazy list: scrolled out of sight it
    // is disposed, and a field that asks for focus every time it is composed
    // would throw the keyboard back up each time it scrolled into view.
    var focusSearch by remember(page.browseId) { mutableStateOf(false) }
    val closeSearch = { onSearchingChange(false) }
    // Back closes the search first — this handler is registered after the one
    // that pops the page, so it is the one that answers while it's enabled.
    BackHandler(enabled = searching) { closeSearch() }

    // Each surviving row still knows where it sat in the full running order, so
    // an album's track numbers stay the album's rather than becoming positions
    // in the filtered list.
    val matches = remember(songs, query) { songs.matching(query) }
    // What a tap plays: the filtered set of tracks currently standing in the
    // list. When no filter is active, matches contains the full running order
    // and plays the complete release/playlist from the tapped position.
    val queue = remember(matches) { matches.map { it.value } }
    val suggested = remember(page.suggestedSongs, query) {
        page.suggestedSongs.matching(query).map { it.value }
    }

    // A device folder's tab and Downloads selection. The selection answers
    // Back before the search does: it is registered after it, so it is asked
    // first while it is on.
    val folderState = folder?.state
    val folderGroups = if (folder != null && folderState != null) {
        rememberLocalFolderGroups(page.browseId, folder, folderState.tab, rawSongs, query)
    } else {
        emptyList()
    }
    BackHandler(enabled = folderState?.selecting == true) { folderState?.clear() }

    // Popup "Tentang artis", dibuka dari tombol i di baris aksi.
    // Popup digambar oleh [ArtistInfoOverlay]; tutup bila halaman ini ditinggalkan.
    androidx.compose.runtime.DisposableEffect(page.browseId) {
        onDispose { artistInfoRequest = null }
    }

    // What marks a row as already downloaded, tinted from the sleeve like the
    // rest of the page. Null on any page that is itself a reading of this
    // device — the Downloads folder, one downloaded playlist — where every row
    // qualifies and the badge would be decoration rather than information.
    val downloadedTint = palette.accent.takeUnless { page.browseId.startsWith("local:") }

    // Animated cover art on the header, the same feature the player has.
    // Albums only: a playlist's artwork is a collage and an artist page's is a
    // photograph, and neither is something a label publishes a canvas for.
    val canvasEnabled by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val canvasProviderOrder by AppSettings.canvasProviderOrder.collectAsStateWithLifecycle()
    // The credit line the header shows is the artist as far as the catalogue
    // services are concerned. A browse card's subtitle sometimes omits it, in
    // which case the tracks themselves know who it is.
    val credit = page.headerLines(songs.size).first.ifBlank { songs.firstOrNull()?.artist.orEmpty() }
    // Starts from the clip the card was playing when it was tapped, so the page
    // has it from its first frame instead of looking it up after the cover lands.
    var canvas by remember(page.browseId) {
        mutableStateOf<CanvasArtwork?>(coverFlightClip(page.browseId)?.takeIf { canvasEnabled })
    }
    LaunchedEffect(page.browseId, page.title, credit, canvasEnabled, canvasProviderOrder) {
        // An artist's clip is set below, by the lookup that finds it.
        if (isArtist) return@LaunchedEffect
        if (!canvasEnabled || page.type != BrowseType.ALBUM) {
            canvas = null
            return@LaunchedEffect
        }
        // As on the player: the credit fills in once the tracks load, so this
        // can run twice. Keep a clip that is already playing if the second
        // pass comes back empty.
        // The same clip as the one handed over is left running, not rebuilt.
        val found = CanvasRepository.canvasForAlbum(page.title, credit)
        if (found != null && found.url != canvas?.url) canvas = found
    }
    // Tanggal rilis lengkap dan baris ℗ dari Apple, hanya untuk album. Tahun dari
    // subtitle tampil lebih dulu; jawaban Apple menggantinya begitu datang.
    var albumInfo by remember(page.browseId) {
        mutableStateOf(AppleAlbumInfoRepository.cached(page.browseId))
    }
    LaunchedEffect(page.browseId, page.title, credit, songsLoading) {
        if (page.type == BrowseType.ALBUM && folder == null &&
            !page.browseId.startsWith("local:") && !songsLoading && credit.isNotBlank()
        ) {
            albumInfo = AppleAlbumInfoRepository.infoFor(
                page.browseId, page.title, credit, songs.size,
            ) ?: albumInfo
        }
    }
    // Logo judul album dari API yang sama dengan signature artis. Menggantikan
    // teks judul di header album bila ada; teks tetap jadi cadangan.
    val albumLogoBase = ArtistSignatureRepository.effectiveBaseUrl(signatureEnabled, signatureBaseUrl)
    val isCatalogAlbumPage = page.type == BrowseType.ALBUM && folder == null &&
        !page.browseId.startsWith("local:")
    var albumLogo by remember(page.browseId) {
        mutableStateOf(
            if (isCatalogAlbumPage) AlbumLogoRepository.cached(page.title, credit, albumLogoBase) else null,
        )
    }
    SideEffect { albumPageColor = albumLogo?.pageColor }
    // Halaman album: back, tab aktif, dan mini player ikut warna ikon custom edit,
    // atau warna logo dari API (manual di web, atau dibaca dari logo), seperti halaman artis.
    val albumChromeAccent = if (page.type == BrowseType.ALBUM || page.canCustomize()) {
        (albumCustom?.iconColor?.let { Color(it) }
            ?: albumLogo.takeIf { albumCustom?.logo == null }
                ?.let { logoInkOf(it) })
            ?.legibleOn(palette.wash, pageDark)
    } else {
        null
    }
    SideEffect {
        if (page.type == BrowseType.ALBUM || page.canCustomize()) {
            PageChromeAccent.set(page.browseId, albumChromeAccent)
        }
    }
    LaunchedEffect(page.browseId, page.title, credit, songsLoading, albumLogoBase) {
        if (!isCatalogAlbumPage || songsLoading || credit.isBlank()) return@LaunchedEffect
        if (albumLogoBase == null) {
            albumLogo = null
            return@LaunchedEffect
        }
        val backoff = listOf(0L, 5_000L, 15_000L, 30_000L)
        for (wait in backoff) {
            if (wait > 0) delay(wait)
            // Tiap halaman dibuka API ditanya sekali, supaya logo yang diganti di web
            // ikut berganti. Logo dari cache disk sudah tampil sejak frame pertama.
            val fresh = AlbumLogoRepository.refresh(page.title, credit, albumLogoBase)
            if (fresh != null) {
                albumLogo = fresh.logo
                return@LaunchedEffect
            }
            // API gagal (mis. belum bangun): bila logo cache sudah tampil, tidak perlu mengulang.
            if (albumLogo != null) return@LaunchedEffect
        }
    }

    // An artist's clip comes with the same Apple lookup as its photograph.
    val artistVideo = appleArt?.videoUrl
    LaunchedEffect(artistVideo, canvasEnabled) {
        if (!isArtist) return@LaunchedEffect
        canvas = when {
            !canvasEnabled -> null
            // Not found yet: keep the clip the card handed over.
            artistVideo == null -> canvas
            artistVideo == canvas?.url -> canvas
            else -> CanvasArtwork(url = artistVideo)
        }
    }

    // Opening the search carries the page up to it, so the field lands just
    // clear of the frosted bar with the tracks under it rather than at the foot
    // of a screen still filled with artwork. Done as an effect rather than in
    // the tap, so the row it scrolls to is already in the list by the time it
    // runs.
    val searchStop = with(LocalDensity.current) { topBarContentPadding().roundToPx() }
    LaunchedEffect(searching) {
        if (searching) {
            focusSearch = true
            listState.animateScrollToItem(SEARCH_ITEM_INDEX, -searchStop)
        } else {
            query = ""
        }
    }

    AnimatedContent(
        targetState = activeShelf,
        transitionSpec = {
            fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
        },
        label = "artist_shelf_transition",
        modifier = modifier.fillMaxSize(),
    ) { targetShelf ->
        if (targetShelf == null) {
            // An artist's photograph dissolves into [ArtworkPalette.wash]; a
            // release's sleeve sits framed on one flat colour with nothing to
            // dissolve, so it takes the same [ArtworkPalette.background] the
            // bars at either end of the screen are already fading into.
            // [palette] already eases into the artwork's colour (see
            // rememberArtworkPalette). A second ease here lagged behind every
            // other surface painted from it, and the two showed as mismatched squares.
            // Album full-bleed seperti foto artis: halamannya memakai wash yang
            // sama dengan tempat kaki cover larut, bukan latar bingkai polos.
            val basePageColor = if (isArtist || page.isAlbumHero() || page.isMixHero()) {
                palette.wash
            } else {
                palette.background
            }
            BoxWithConstraints(
                Modifier.fillMaxSize().drawBehind { drawRect(basePageColor) },
            ) {
                // Measured rather than read off the window. The player runs
                // full-screen at every window size, so this page's own width in
                // landscape is the *whole* window. Straight off that width, the ratio hands back
                // a picture taller than the window itself — the artwork and track list
                // end up scrolled out of sight beneath what reads as a blank page.
                // Capping against the window's own height is what keeps the ratio's
                // math honest once the width it's fed is no longer guaranteed to be
                // the narrow one it was written for.
                val artHeight = (maxWidth / ARTIST_PHOTO_RATIO).coerceAtMost(maxHeight * 0.6f)
                val sleeveSize = (maxWidth * SLEEVE_FRACTION).coerceAtMost(maxHeight * SLEEVE_MAX_HEIGHT)
                // A folder's grid view: the same column count the Library's
                // "Show all" grids reach at this width.
                val gridColumns = libraryGrid(maxWidth - PAGE_GUTTER * 2).columns
                // Liked Music: tarikan ke bawah dibatasi kecil, jadi seni ekstra di
                // atas hero cukup tipis dan lubang tidak pernah terlihat.
                val listOverscroll = if (isArtist || page.isLikedMusic() || page.covers.isNotEmpty() || page.isFolderCover() || page.isAlbumHero() || page.isMixHero()) {
                    rememberIosOverscrollEffect(LIKED_MAX_PULL)
                } else {
                    rememberOverscrollEffect()
                }

                // The artist photo is drawn behind the list rather than in it, so
                // both need to agree on its height without being able to ask each
                // other — see [artHeight]. A release has no such layer: its sleeve
                // is an ordinary item at the top of the list.
                if (isArtist) {
                    PageBackground(
                        page = page,
                        palette = palette,
                        canvas = canvas,
                        artHeight = artHeight,
                        listState = listState,
                        heroUrl = appleArt?.heroUrl,
                        pull = { (listOverscroll as? PullDownOverscrollEffect)?.pullDownPx ?: 0f },
                        modifier = Modifier.matchParentSize(),
                    )
                }

                if (reorder != null) {
                    reorder(palette)
                } else LazyColumn(
                    state = listState,
                    overscrollEffect = listOverscroll,
                    modifier = Modifier.fillMaxSize(),
                    // The artist photo runs edge-to-edge up under the glass bar;
                    // a release header clears the bar itself, see [ReleaseHeader].
                    contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                ) {
            item(key = "header") {
                if (isArtist) {
                    ArtistHeader(page = page, palette = palette, artHeight = artHeight, appleArt = appleArt, signature = signature)
                } else {
                    ReleaseHeader(
                        page = page,
                        palette = palette,
                        sleeveSize = sleeveSize,
                        heroHeight = artHeight * 0.92f,
                        pull = { (listOverscroll as? PullDownOverscrollEffect)?.pullDownPx ?: 0f },
                        scrolled = { listState.headerScrolledPx() },
                        albumGenre = albumInfo?.genre,
                        albumQuality = albumInfo?.audioQualityLabel(),
                        albumLogo = albumLogo,
                        canvas = canvas,
                        songs = songs,
                        onPlay = { onPlay(songs) },
                        onShuffle = { onShuffle(songs) },
                        // A folder's credit says where its tracks live, not who made them.
                        onArtistClick = onArtistClick.takeIf { folder == null },
                        onToggleLibrary = onToggleLibrary,
                        onDownloadAll = folder?.onDownload?.let { download -> { download(songs) } },
                        onAddSongs = onAddSongs,
                    )
                }
            }

            if (searching) {
                item(key = "search") {
                    DetailSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        onClose = closeSearch,
                        autoFocus = focusSearch,
                        onFocused = { focusSearch = false },
                        palette = palette,
                        type = page.type,
                    )
                }
            }

            val description = page.description

            if (songs.isNotEmpty() && isArtist) {
                item(key = "actions") {
                    Column(arriveFade()) {
                    ActionRow(
                        onPlay = { onPlay(songs) },
                        onInfo = {
                            artistInfoRequest = ArtistInfoRequest(
                                page = page,
                                palette = palette,
                                photoUrl = page.thumbnailUrl ?: appleArt?.heroUrl,
                                signature = when {
                                    signature?.framed == true -> signature?.companion
                                    appleArt?.logoUrl != null -> signature
                                    else -> null
                                },
                            )
                        },
                        subscription = page.subscription?.takeIf { onToggleSubscription != null },
                        onToggleSubscription = onToggleSubscription,
                        bottomSpace = 22.dp,
                        playColor = (signature?.takeIf { it.framed }?.accent?.let { Color(it) }
                            ?: appleArt?.keyColor?.let { Color(it) })
                            ?.legibleOn(palette.wash, pageDark),
                    )
                    }
                }
            }

            // The first release on the shelves below, pulled out as a card of its own.
            val topRelease = if (isArtist) page.sections.topRelease() else null
            if (topRelease != null) {
                item(key = "top-release") {
                    Column(arriveFade()) {
                    TopReleaseCard(
                        item = topRelease,
                        palette = palette,
                        onClick = { onSectionItemClick(topRelease) },
                        onLongPress = onSectionItemLongPress?.let { { it(topRelease) } },
                        saved = topRelease.browseId?.let { releaseLibrary[it]?.saved },
                        onToggleSaved = onToggleReleaseLibrary?.let { toggle ->
                            topRelease.browseId?.let { id -> { toggle(id) } }
                        },
                    )
                    }
                }
            }

            // YouTube's own editorial blurb — an album or an artist only, per
            // [DetailPage.description]. A playlist never carries one, and the
            // section is skipped for it even on the rare response that does.
            //
            // On an artist page it closes the page, after the shelves, rather
            // than sitting between the action row and the songs.
            // The artist's counts close it, under the text, so a page whose blurb is
            // empty still gets the section for them.
            val hasStats = isArtist &&
                (page.subscriberCountText != null || page.monthlyListenerCount != null)
            // The header holds Apple's logo here, so the ink goes at the foot of the page instead.
            // A logo upload takes the header; the artist's regular signature then closes the page.
            val aboutSignature = when {
                !isArtist -> null
                signature?.framed == true -> signature?.companion
                appleArt?.logoUrl != null -> signature
                else -> null
            }
            val showAbout = (!description.isNullOrBlank() &&
                (page.type == BrowseType.ALBUM || isArtist)) || hasStats || aboutSignature != null
            fun LazyListScope.aboutItem() {
                if (!showAbout) return
                item(key = "about") {
                    // Clear of the last shelf above it.
                    Box(
                        Modifier
                            .padding(top = if (isArtist) 28.dp else 0.dp)
                            .then(
                                if (isArtist) {
                                    Modifier
                                } else {
                                    Modifier.flightReveal(320, afterFlight = textAfterFlight)
                                },
                            ),
                    ) {
                    AboutSection(
                        title = stringResource(
                            if (isArtist) R.string.about_artist else R.string.about_album,
                        ),
                        text = description?.takeIf { it.isNotBlank() },
                        palette = palette,
                        horizontalPadding = if (isArtist) ARTIST_CONTENT_GUTTER else ABOUT_GUTTER,
                        compact = !isArtist,
                        stats = if (hasStats) {
                            {
                                ArtistStatsRow(
                                    subscriberCountText = page.subscriberCountText,
                                    monthlyListenerCount = page.monthlyListenerCount,
                                    palette = palette,
                                )
                            }
                        } else {
                            null
                        },
                        footer = aboutSignature?.let { sig ->
                            {
                                AboutSignature(
                                    signature = sig,
                                    name = page.title,
                                    palette = palette,
                                    horizontalPadding = ARTIST_CONTENT_GUTTER,
                                )
                            }
                        },
                    )
                    }
                }
            }
            if (!isArtist) aboutItem()

            when (val state = page.songs) {
                is UiState.Loading -> detailSkeleton(isArtist)
                is UiState.Error -> item { MessageState(state.message) }
                is UiState.Success -> if (folder != null && folderState != null) {
                    localFolderItems(
                        afterFlight = page.covers.isNotEmpty(),
                        folder = folder,
                        state = folderState,
                        songs = queue,
                        groups = folderGroups,
                        query = query,
                        columns = gridColumns,
                        palette = palette,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        onSongClick = onSongClick,
                        onSongLongPress = onSongLongPress,
                        onSongSwipe = onSongSwipe,
                    )
                } else if (isArtist) {
                    // An artist's full song list would bury the album shelves, so
                    // it pages sideways four at a time and stops at twenty.
                    item(key = "artist-songs") {
                        val top = state.data.take(MAX_ARTIST_SONGS)
                        val isCurrentRow = playingRowMatcher(top, currentSong)
                        Column(arriveFade()) {
                        SectionHeading(
                            title = stringResource(R.string.top_songs),
                            palette = palette,
                            horizontalPadding = ARTIST_CONTENT_GUTTER,
                        )
                        BoxWithConstraints {
                            val columnWidth = trackColumnWidth(maxWidth)
                            val topSongsState = rememberLazyListState()
                            LazyRow(
                                state = topSongsState,
                                contentPadding = PaddingValues(horizontal = ARTIST_CONTENT_GUTTER),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                flingBehavior = rememberSnapFlingBehavior(lazyListState = topSongsState),
                            ) {
                                items(top.chunked(SONGS_PER_COLUMN)) { column ->
                                    Column(Modifier.width(columnWidth)) {
                                        column.forEach { song ->
                                            CompactSongRow(
                                                song = song,
                                                palette = palette,
                                                onClick = { onSongClick(top, top.indexOf(song)) },
                                                onLongPress = { onSongLongPress(song) },
                                                downloadedTint = downloadedTint,
                                                isCurrent = isCurrentRow(song),
                                                isPlaying = isCurrentRow(song) && isPlaying,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                } else {
                    // Every row on an album carries the same sleeve, which is
                    // already the largest thing on the page — Apple Music
                    // numbers those rows instead, and so does this.
                    val numbered = page.type == BrowseType.ALBUM
                    val isCurrentRow = playingRowMatcher(matches.map { it.value }, currentSong)
                    // A device artist page lists its songs album by album; any
                    // other sort would scatter the albums, so it drops the headings.
                    val groupByAlbum = folder == null && songSort == SongSort.DEFAULT &&
                        LocalGroups.isArtist(page.browseId)
                    if (mixPage.isMix && state.data.isNotEmpty()) {
                        item(key = "mix-toolbar") {
                            MixToolbar(state = mixPage, palette = palette, onAddSongs = onAddSongs)
                        }
                    }
                    if (matches.isEmpty() && state.data.isNotEmpty()) {
                        item(key = "no-matches") {
                            MessageState(stringResource(R.string.nothing_matches, query))
                        }
                    }
                    itemsIndexed(
                        items = matches,
                        key = { _, entry -> "${entry.index}_${entry.value.videoId}" },
                        contentType = { _, _ -> "song-row" },
                    ) { position, entry ->
                        // The first rows arrive one after another; later ones, composed
                        // while scrolling, are already visible and draw as they are.
                        Column(
                            Modifier.flightReveal(
                                delayMs = 340 + position.coerceAtMost(8) * 30,
                                afterFlight = textAfterFlight,
                            ),
                        ) {
                        val song = entry.value
                        val isCurrent = isCurrentRow(song)
                        if (groupByAlbum) {
                            val album = song.albumName?.trim().orEmpty()
                            val previous = matches.getOrNull(position - 1)?.value?.albumName?.trim().orEmpty()
                            if (position == 0 || album != previous) {
                                AlbumGroupHeader(
                                    title = album.ifEmpty { stringResource(R.string.local_artist_other_songs) },
                                    palette = palette,
                                )
                            }
                        }
                        SongRow(
                            song = if (numbered) {
                                song
                            } else {
                                song.copy(thumbnailUrl = song.thumbnailUrl ?: page.thumbnailUrl)
                            },
                            onClick = {
                                onSongClick(queue, position)
                            },
                            onLongPress = { onSongLongPress(song) },
                            onSwipeToQueue = { onSongSwipe(song) },
                            rowBackground = Color.Transparent,
                            // The track's place on the release, not its place in
                            // what the filter — or a sort — left standing.
                            trackNumber = originalTrackNumbers[song.videoId].takeIf { numbered },
                            popular = numbered && song.videoId in popularIds,
                            popularTint = albumLogo?.takeIf { isCatalogAlbumPage }?.let { logoInkOf(it) },
                            subtitleColor = palette.onBackgroundVariant,
                            // Apple Music: no artist line when it is the album's own
                            // artist, and no per-row duration on an album.
                            hideArtistOf = credit.takeIf { numbered && it.isNotBlank() },
                            showDuration = !numbered,
                            downloadedTint = downloadedTint,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            activeTint = palette.accent,
                            searchPlayingStyle = true,
                            trailing = if (mixPage.active) {
                                { MixTrackMeta(song, mixPage, palette) }
                            } else {
                                null
                            },
                            swipeTint = if (isArtist) {
                                appleArt?.keyColor?.let { Color(it) }
                            } else {
                                albumLogo?.takeIf { isCatalogAlbumPage }?.let { logoInkOf(it) }
                            },
                        )
                        if (mixPage.active && query.isBlank() && position < matches.lastIndex) {
                            MixTransitionChip(
                                out = song,
                                inn = matches[position + 1].value,
                                palette = palette,
                                onClick = onEditMixTransition?.let { edit -> { edit(queue, position) } },
                            )
                        }
                        if (position < matches.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(
                                    start = if (numbered) NUMBERED_ROW_DIVIDER_INSET else ROW_DIVIDER_INSET,
                                ),
                                thickness = 0.5.dp,
                                color = palette.divider,
                            )
                        }
                        }
                    }
                }
            }

            // Info album di bawah daftar lagu: tahun, jumlah lagu, total durasi.
            if (page.type == BrowseType.ALBUM && folder == null) {
                val albumSongs = (page.songs as? UiState.Success)?.data.orEmpty()
                if (albumSongs.isNotEmpty()) {
                    item(key = "album-info") {
                        // Menyusul baris lagu terakhir, tidak mendahuluinya.
                        Box(
                            Modifier.flightReveal(
                                delayMs = 370 + matches.size.coerceAtMost(8) * 30,
                                afterFlight = textAfterFlight,
                            ),
                        ) {
                            AlbumInfoFooter(
                                releaseDate = albumInfo?.releaseDateText(),
                                year = RELEASE_YEAR.find(page.subtitle)?.value,
                                copyright = albumInfo?.copyright,
                                songs = albumSongs,
                                palette = palette,
                            )
                        }
                    }
                }
            }

            // Tracks YouTube offers to round the playlist out, never folded
            // into the list above — see [DetailPage.suggestedSongs].
            if (suggested.isNotEmpty()) {
                item(key = "suggested-heading") {
                    SectionHeading(stringResource(R.string.suggested), palette)
                }
                val isSuggestedCurrent = playingRowMatcher(suggested, currentSong)
                itemsIndexed(
                    suggested,
                    key = { _, song -> "suggested-${song.videoId}" },
                ) { index, song ->
                    SuggestedSongRow(
                        song = song,
                        palette = palette,
                        onClick = { onSongClick(suggested, index) },
                        onLongPress = { onSongLongPress(song) },
                        onAdd = { onAddSuggested(song) },
                        downloadedTint = downloadedTint,
                        isCurrent = isSuggestedCurrent(song),
                        isPlaying = isSuggestedCurrent(song) && isPlaying,
                    )
                    if (index < suggested.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = ROW_DIVIDER_INSET),
                            thickness = 0.5.dp,
                            color = palette.divider,
                        )
                    }
                }
            }

            // Albums / Singles & EPs carousels (artist pages).
            items(page.sections, contentType = { "section-shelf" }) { shelf ->
                val canShowAll = shelf.items.size > ARTIST_ROW_MAX_ITEMS
                val displayItems = remember(shelf.items) {
                    if (canShowAll) shelf.items.take(ARTIST_ROW_MAX_ITEMS) else shelf.items
                }
                Column(Modifier.padding(top = 22.dp)) {
                    SectionHeading(
                        title = shelf.title,
                        palette = palette,
                        onShowAll = if (canShowAll) { { onActiveShelfChange(shelf) } } else null,
                        horizontalPadding = ARTIST_CONTENT_GUTTER,
                    )
                    val carouselState = rememberLazyListState()
                    LazyRow(
                        state = carouselState,
                        contentPadding = PaddingValues(horizontal = ARTIST_CONTENT_GUTTER),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        flingBehavior = rememberSnapFlingBehavior(lazyListState = carouselState),
                    ) {
                        items(displayItems) { item ->
                            SectionCard(
                                item = item,
                                palette = palette,
                                onClick = { onSectionItemClick(item) },
                                onLongPress = onSectionItemLongPress?.let { { it(item) } },
                                modifier = Modifier.width(if (item.isVideo) VIDEO_CARD_WIDTH else SHELF_CARD_WIDTH),
                            )
                        }
                    }
                }
            }
        }

                if (folder != null && folderState != null && folderState.selecting) {
                    LocalFolderSelectionBar(
                        folder = folder,
                        state = folderState,
                        songs = songs,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = topBarContentPadding(), start = PAGE_GUTTER, end = PAGE_GUTTER),
                    )
                }

    }
} else {
    ArtistShelfGridPage(
        shelf = targetShelf,
        palette = palette,
        onItemClick = onSectionItemClick,
        onItemLongPress = onSectionItemLongPress,
        contentPadding = contentPadding,
    )
}
}
}

/**
 * An album or playlist, laid out as Apple Music does: the sleeve framed in the
 * middle of the page, the title, credit and meta under it, then Shuffle, a
 * labelled Play pill and Add to Library across one row.
 *
 * One flat page colour behind all of it — the sleeve is a picture *on* the
 * page, not the page's top edge, so there is nothing to blend into and no
 * layer drawn behind the list. Search, sort and the overflow menu are the top
 * bar's, not this header's.
 */
@Composable
private fun ReleaseHeader(
    page: DetailPage,
    palette: ArtworkPalette,
    sleeveSize: Dp,
    canvas: CanvasArtwork?,
    songs: List<Song>,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onArtistClick: ((String, String) -> Unit)?,
    onToggleLibrary: (() -> Unit)?,
    /** The Cached songs folder's: saves every track on it to Downloads. Null hides it. */
    onDownloadAll: (() -> Unit)? = null,
    /** Tombol "Add songs" di bawah baris aksi; juga tampil saat playlist masih kosong. */
    onAddSongs: (() -> Unit)? = null,
    /** Tinggi hero full-bleed, hanya dipakai halaman Liked Music. */
    heroHeight: Dp = sleeveSize * 1.2f,
    /** Genre yang Apple catat untuk album ini; tampil menggantikan label "Album". */
    albumGenre: String? = null,
    /** "Hi-Res Lossless" / "Lossless" dari katalog Apple, setelah tahun di baris info. */
    albumQuality: String? = null,
    /** Logo judul album dari API signature; menggantikan teks judul bila ada. */
    albumLogo: AlbumLogo? = null,
    /** How far the list is pulled past its top right now, in px; the hero zooms by it. */
    pull: () -> Float = { 0f },
    /** Seberapa jauh header sudah ter-scroll ke atas, px; hero album Rockly Flow blur karenanya. */
    scrolled: () -> Float = { 0f },
) {
    val (credit, listMeta) = page.headerLines(songs.size, songs.playtime())
    // Apple Music: "Jazz • 2023". Jumlah lagu dan durasi pindah ke kaki halaman.
    val isCatalogAlbum = page.type == BrowseType.ALBUM && !page.browseId.startsWith("local:")
    // Kualitas dipisah dari teks meta supaya bisa diberi icon sendiri.
    val albumQualityShown = albumQuality.takeIf { isCatalogAlbum }
    // Folder perangkat (Downloads, Cache, Lokal): jumlah lagu Lossless / Hi-Res
    // ikut di baris meta, seperti baris kualitas di header album.
    val losslessCount = remember(songs, page.browseId) {
        if (page.browseId.startsWith("local:") || page.browseId == CACHE_FOLDER_BROWSE_ID) {
            songs.count { it.isLosslessQuality() }
        } else {
            0
        }
    }
    val meta = listOf(
        if (isCatalogAlbum) page.albumMeta(albumGenre) else listMeta,
        if (losslessCount > 0) "$losslessCount Lossless" else "",
    ).filter { it.isNotBlank() }.joinToString(" · ")
    // Liked Music dan Most Played tidak memakai sleeve berbingkai: seninya full-bleed.
    val albumHero = page.isAlbumHero()
    val mixHero = page.isMixHero()
    // A video the listener uploaded replaces the provider's clip on the album header,
    // and follows the same animated canvas on/off setting.
    val canvasOn by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val heroVideo = AlbumCustomizer.effective(LocalContext.current, page.browseId)
        ?.takeIf { canvasOn && page.canCustomize() && it.video != null }
    val fullBleed = page.isLikedMusic() || page.covers.isNotEmpty() || page.isFolderCover() || albumHero || mixHero
    // Every row on a release carries the same credit — see [pageCredit] — so
    // the first one speaks for the whole page, the same source the rows'
    // own long-press "Open artist" already reads from.
    val artist = songs.firstOrNull().takeUnless { mixHero }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Clear of the floating bar, which the sleeve no longer runs under.
            // Hero full-bleed justru naik sampai di bawah bar.
            .padding(top = if (fullBleed) 0.dp else topBarContentPadding(), bottom = if (mixHero) 22.dp else 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (page.covers.isNotEmpty()) {
            MostPlayedHero(
                page = page,
                palette = palette,
                height = heroHeight * 1.3f,
                scrolled = scrolled,
                modifier = Modifier.zoomOnPull(pull),
            )
        } else if (page.isFolderCover()) {
            FolderCoverHero(
                page = page,
                palette = palette,
                songs = songs,
                height = heroHeight,
                scrolled = scrolled,
                modifier = Modifier.zoomOnPull(pull),
            )
        } else if (albumHero) {
            AlbumHero(
                page = page,
                // Kaki hero, jahitan, dan wash target terbang semuanya membaca
                // palette.background di dalam AlbumHero; diganti wash di sini
                // supaya ketiganya sama dengan warna halaman di atas.
                palette = palette.copy(background = palette.wash),
                canvas = heroVideo?.video?.let { v -> CanvasArtwork(url = "file://$v") } ?: canvas,
                canvasScale = heroVideo?.videoScale ?: 1f,
                canvasX = heroVideo?.videoX ?: 0f,
                canvasY = heroVideo?.videoY ?: 0f,
                height = heroHeight * ALBUM_HERO_HEIGHT_SCALE,
                scrolled = scrolled,
                modifier = Modifier.zoomOnPull(pull),
            )
        } else if (mixHero) {
            MixHero(
                page = page,
                // Sama seperti AlbumHero: kaki hero dan wash target terbang memakai warna halaman.
                palette = palette.copy(background = palette.wash),
                height = heroHeight * ALBUM_HERO_HEIGHT_SCALE,
                scrolled = scrolled,
                modifier = Modifier.zoomOnPull(pull),
            )
        } else if (fullBleed) {
            LikedMusicHero(
                page = page,
                palette = palette,
                songs = songs,
                height = heroHeight,
                scrolled = scrolled,
                modifier = Modifier.zoomOnPull(pull),
            )
        } else Box(
            Modifier
                .coverFlightTarget(page.browseId, SLEEVE_CORNER)
                .size(sleeveSize)
                .shadow(SLEEVE_SHADOW, SLEEVE_SHAPE)
                .background(palette.elevated)
                .thumbnailBorder(SLEEVE_SHAPE),
        ) {
            // A cover that isn't there, or wouldn't load — a device folder, a
            // playlist with nothing on it yet, files with no picture — gets a
            // placeholder sleeve rather than an empty square. Not shown while a
            // real one is still on its way, so a loading cover doesn't flash
            // a glyph first.
            // Halaman folder Downloads, Local Music dan Cached songs tidak punya
            // sampul sendiri, jadi memakai sampul lagu pertama di halamannya.
            val coverUrl = page.thumbnailUrl ?: if (
                page.browseId == "local:downloads" ||
                page.browseId == "local:all" ||
                page.browseId == CACHE_FOLDER_BROWSE_ID
            ) {
                songs.firstOrNull { it.thumbnailUrl != null }?.thumbnailUrl
            } else {
                null
            }
            var artFailed by remember(coverUrl) { mutableStateOf(false) }
            if (coverUrl == null || artFailed) {
                CoverPlaceholder(
                    icon = page.placeholderIcon(),
                    base = palette.elevated,
                    tint = palette.onBackgroundVariant,
                    modifier = Modifier.matchParentSize(),
                )
            }
            // The card's own picture, already in the cache, underneath: the cover
            // is on screen from the first frame of the flight, instead of an
            // empty sleeve flying over until the larger one has downloaded.
            AsyncImage(
                model = coverUrl.artworkAt(CARD_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            AsyncImage(
                model = coverUrl.artworkAt(HEADER_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = { artFailed = it is AsyncImagePainter.State.Error },
                modifier = Modifier.matchParentSize(),
            )
            // Halaman Most Played: sleeve-nya kolase statis yang sama dengan kartu,
            // jadi cover yang terbang mendarat di atas dirinya sendiri.
            if (page.covers.isNotEmpty()) {
                MostPlayedArt(
                    covers = page.covers,
                    motion = true,
                    modifier = Modifier.matchParentSize().clip(SLEEVE_SHAPE),
                )
            }
            // Halaman Made for You Mix: sleeve-nya blob cairan yang sama dengan kartu.
            page.mix?.let { mixTitle ->
                MixFluidArt(
                    title = mixTitle,
                    modifier = Modifier.matchParentSize().clip(SLEEVE_SHAPE),
                )
                // Teks/logo sampul ikut muncul pelan setelah cover mendarat.
                MixCoverOverlay(
                    title = mixTitle,
                    subtitle = "",
                    modifier = Modifier
                        .matchParentSize()
                        .clip(SLEEVE_SHAPE)
                        .flightReveal(delayMs = 0, rise = 0.dp, afterFlight = true),
                )
            }
            // Animated cover art, inside the same frame. Always running:
            // unlike the player's sleeve there is no transport here to follow,
            // and the page is only up while it's being read.
            canvas?.let { clip ->
                val frameGrab = remember(clip) { CanvasFrameGrab() }
                RegisterCoverFlightGrab(page.browseId, frameGrab)
                // The clip eases in once it is actually drawing, instead of
                // popping over the still the moment it is composed.
                var clipShown by remember(clip) { mutableStateOf(false) }
                val clipAlpha by animateFloatAsState(
                    targetValue = if (clipShown) 1f else 0f,
                    animationSpec = tween(400),
                    label = "artistClipFade",
                )
                CanvasArtworkPlayer(
                    canvas = clip,
                    isPlaying = true,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = clipAlpha },
                    onRenderedChanged = {
                        clipShown = it
                        if (it) coverFlightClipRendered(page.browseId)
                    },
                    frameGrab = frameGrab,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        var logoShown by remember(albumLogo?.imageUrl) { mutableStateOf(false) }
        var logoFailed by remember(albumLogo?.imageUrl) { mutableStateOf(false) }
        val titleLogo = albumLogo.takeIf { isCatalogAlbum && !logoFailed }
        var logoColor by remember(albumLogo?.imageUrl, albumLogo?.accent) {
            mutableStateOf(albumLogo?.let { logoInkOf(it) })
        }
        val custom = if (page.canCustomize()) AlbumCustomizer.effective(LocalContext.current, page.browseId) else null
        // White until the logo's colour is read, and wherever there is no logo.
        val pageDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val playColor by animateColorAsState(
            // Slightly paler than the logo's ink so the buttons don't glare. Custom and
            // logo colours are then made legible on the page, like the artist page.
            targetValue = (custom?.iconColor?.let { Color(it) } ?: logoColor?.takeIf { titleLogo != null }
                ?.let { ink ->
                    // A manual colour from the web keeps its hue and is not lightened.
                    if (albumLogo?.accent != null) ink
                    else androidx.compose.ui.graphics.lerp(ink, Color(0xFFD8D8D8), 0.25f)
                })
                ?.legibleOn(palette.wash, pageDark)
                ?: if (pageDark) Color.White else Color.Black,
            animationSpec = if (AlbumCustomizer.picker?.tintFollowsDrag() == true) {
                androidx.compose.animation.core.snap()
            } else {
                tween(260)
            },
            label = "albumPlayColor",
        )
        // Ikon tombol samping mengikuti warna logo; null berarti warna bawaan.
        val sideTint = playColor.takeIf { custom?.iconColor != null || (logoColor != null && titleLogo != null) }
        val logoHandle = rememberLogoPickerHandle(
            browseId = page.browseId,
            enabled = page.canCustomize(),
            title = page.title,
            originalFramed = titleLogo != null && (titleLogo.format == "gif" || titleLogo.framed),
        ) {
            if (titleLogo != null) {
                AlbumTitleLogo(
                    logo = titleLogo,
                    title = page.title,
                    tint = palette.onBackground,
                    onShown = {},
                    onFailed = {},
                    modifier = Modifier.padding(horizontal = HEADER_GUTTER),
                )
            } else {
                Text(
                    text = page.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.onBackground,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = HEADER_GUTTER),
                )
            }
        }
        if (custom?.logo != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .flightReveal(150, afterFlight = fullBleed)
                    .then(logoHandle.anchor),
            ) {
                CustomAlbumLogo(
                    browseId = page.browseId,
                    data = custom,
                    title = page.title,
                    imageModifier = logoHandle.press,
                )
            }
        } else Box(
            modifier = logoHandle.anchor.then(logoHandle.press).logoParallax(custom),
            contentAlignment = Alignment.Center,
        ) {
            if (titleLogo != null) {
                AlbumTitleLogo(
                    logo = titleLogo,
                    title = page.title,
                    tint = palette.onBackground,
                    onShown = { logoShown = true },
                    onFailed = { logoFailed = true },
                    onColor = { logoColor = it },
                    modifier = Modifier
                        .flightReveal(150, afterFlight = fullBleed)
                        .padding(horizontal = HEADER_GUTTER),
                )
            }
            if (titleLogo == null || !logoShown) {
                Text(
                    text = page.title,
                    style = if (mixHero) {
                        MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 23.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        MaterialTheme.typography.headlineMedium
                    },
                    color = if (mixHero) Color.White else palette.onBackground,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.flightReveal(150, afterFlight = fullBleed).padding(horizontal = HEADER_GUTTER),
                )
            }
        }
        // Mix: "Zenith Music for <nama>", menggantikan daftar artis.
        val creditLine = if (mixHero) mixCredit() else credit
        if (creditLine.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = creditLine,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Normal,
                    fontSize = if (mixHero) 23.sp else 19.sp,
                ),
                color = if (mixHero) Color.White else palette.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .flightReveal(200, afterFlight = fullBleed)
                    .lateReveal(40)
                    .padding(horizontal = HEADER_GUTTER)
                    .let { m ->
                        val id = artist?.artistId
                        if (id == null || onArtistClick == null) {
                            m
                        } else {
                            m.clip(RoundedCornerShape(6.dp))
                                .clickable { onArtistClick(id, artist.artist) }
                        }
                    },
            )
        }
        // Mix: baris "Updated ..." menggantikan meta. Daftar diambil utuh dari halaman, bukan hasil sort.
        val mixSongs = (page.songs as? UiState.Success)?.data.orEmpty()
        if (mixHero && mixSongs.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = mixUpdatedLabel(page.browseId, mixSongs),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                color = palette.onBackgroundVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.flightReveal(240, afterFlight = fullBleed).lateReveal(80),
            )
        }
        if (!mixHero && (meta.isNotBlank() || albumQualityShown != null)) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.flightReveal(240, afterFlight = fullBleed).lateReveal(80).padding(horizontal = HEADER_GUTTER),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val metaStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Light)
                if (meta.isNotBlank()) {
                    Text(
                        text = if (albumQualityShown != null) "$meta • " else meta,
                        style = metaStyle,
                        color = palette.onBackgroundVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (albumQualityShown != null) {
                    // Gelombang lossless yang sama dengan badge di player.
                    Icon(
                        painter = painterResource(SharedRes.drawable.ic_lossless),
                        contentDescription = null,
                        tint = palette.onBackgroundVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = albumQualityShown,
                        style = metaStyle,
                        color = palette.onBackgroundVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        // Only where YouTube said the release can be saved and the caller
        // is willing to take the write — see [onToggleLibrary].
        val library = page.library?.takeIf { onToggleLibrary != null }
        // Playlist sendiri (tanpa tombol library maupun unduh semua): Add songs ikut
        // satu baris dengan Shuffle dan Play, sebagai lingkaran di kanan.
        val addSongsInRow = onAddSongs != null && onDownloadAll == null &&
            (page.browseId.startsWith("local:") || library == null)
        if (mixHero && songs.isNotEmpty()) {
            Spacer(Modifier.height(26.dp))
            MixActions(
                onPlay = onPlay,
                onShuffle = onShuffle,
                tint = palette.accent,
                modifier = Modifier
                    .flightReveal(290, afterFlight = fullBleed)
                    .lateReveal(130),
            )
        } else if (songs.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .flightReveal(290, afterFlight = fullBleed)
                    .lateReveal(130)
                    .widthIn(max = RELEASE_ACTIONS_MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(horizontal = HEADER_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(RELEASE_ACTION_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (page.browseId.startsWith("local:") || library == null) {
                    if (addSongsInRow && onAddSongs != null) {
                        CircleIconButton(
                            icon = ZenithIcons.Shuffle,
                            contentDescription = stringResource(R.string.shuffle),
                            onClick = onShuffle,
                            haptic = Haptic.Resume,
                            size = RELEASE_SIDE_BUTTON,
                            tint = sideTint,
                        )
                        ActionPill(
                            icon = ZenithIcons.Play,
                            label = stringResource(R.string.play),
                            onClick = onPlay,
                            filled = true,
                            fillColor = playColor,
                            size = RELEASE_SIDE_BUTTON,
                            modifier = Modifier.weight(1f),
                        )
                        CircleIconButton(
                            icon = ZenithIcons.Plus,
                            contentDescription = stringResource(R.string.playlist_add_songs),
                            onClick = onAddSongs,
                            tint = sideTint,
                            size = RELEASE_SIDE_BUTTON,
                        )
                        return@Row
                    }
                    // Already on this device — a folder, a download, a local
                    // playlist — so there is no library to add it to, and a
                    // greyed-out plus would only promise one. Apple Music's
                    // own pair for that case: Play and Shuffle, side by side.
                    ActionPill(
                        icon = ZenithIcons.Play,
                        label = stringResource(R.string.play),
                        onClick = onPlay,
                        filled = true,
                        fillColor = playColor,
                        size = RELEASE_SIDE_BUTTON,
                        modifier = Modifier.weight(1f),
                    )
                    ActionPill(
                        icon = ZenithIcons.Shuffle,
                        label = stringResource(R.string.shuffle),
                        onClick = onShuffle,
                        filled = false,
                        size = RELEASE_SIDE_BUTTON,
                        modifier = Modifier.weight(1f),
                    )
                    // The song cache's copies, saved to Downloads in one go —
                    // from disk, so it works offline. See [LocalFolder.onDownload].
                    onDownloadAll?.let {
                        CircleIconButton(
                            icon = Icons.Rounded.Download,
                            contentDescription = stringResource(R.string.download_all),
                            onClick = it,
                            size = RELEASE_SIDE_BUTTON,
                        )
                    }
                    return@Row
                }
                CircleIconButton(
                    icon = ZenithIcons.Shuffle,
                    contentDescription = stringResource(R.string.shuffle),
                    onClick = onShuffle,
                    haptic = Haptic.Resume,
                    size = RELEASE_SIDE_BUTTON,
                    tint = sideTint,
                )
                ActionPill(
                    icon = ZenithIcons.Play,
                    label = stringResource(R.string.play),
                    onClick = onPlay,
                    filled = true,
                    fillColor = playColor,
                    size = RELEASE_SIDE_BUTTON,
                    modifier = Modifier.weight(1f),
                )
                if (library != null) {
                    CircleIconButton(
                        // A tick, not a filled-in plus: the pair reads as
                        // "not yet / done", which is what the state is.
                        icon = if (library.saved) ZenithIcons.Check else ZenithIcons.Plus,
                        contentDescription = if (library.saved) {
                            stringResource(R.string.remove_from_library)
                        } else {
                            stringResource(R.string.add_to_library)
                        },
                        onClick = { onToggleLibrary?.invoke() },
                        haptic = if (library.saved) Haptic.ToggleOff else Haptic.ToggleOn,
                        size = RELEASE_SIDE_BUTTON,
                        tint = sideTint,
                    )
                }
            }
        }

        // Halaman Made for You Mix: deskripsi di bawah Play dan Shuffle, seperti Apple Music.
        page.mix?.let { mixTitle ->
            Spacer(Modifier.height(20.dp))
            MixDescription(
                title = page.title,
                text = mixDescription(mixTitle),
                modifier = Modifier
                    .flightReveal(320, afterFlight = fullBleed)
                    .lateReveal(160)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
            )
        }

        // Di luar blok "songs.isNotEmpty()" di atas: playlist yang baru dibuat
        // masih kosong, dan baris Shuffle/Play belum ada, tapi tombol ini harus.
        // Dengan lagu, tombol ini sudah ada di baris aksi (addSongsInRow); pil lebar
        // hanya untuk playlist kosong atau saat baris itu sudah dipakai tombol lain.
        // Hanya setelah daftar lagu selesai dimuat: selama Loading, songs masih
        // kosong dan pil ini sempat muncul lalu hilang saat lagu datang.
        if (onAddSongs != null && page.songs is UiState.Success &&
            !(addSongsInRow && songs.isNotEmpty())
        ) {
            Spacer(Modifier.height(if (songs.isEmpty()) 18.dp else 10.dp))
            ActionPill(
                icon = ZenithIcons.Plus,
                label = stringResource(R.string.playlist_add_songs),
                onClick = onAddSongs,
                filled = songs.isEmpty(),
                size = RELEASE_SIDE_BUTTON,
                modifier = Modifier
                    .flightReveal(290, afterFlight = fullBleed)
                    .widthIn(max = RELEASE_ACTIONS_MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(horizontal = HEADER_GUTTER),
            )
        }
    }
}

/**
 * The filter box, shown under the header while the top bar's search button is on.
 *
 * Live rather than submit-on-enter, and for the same reason the Local Music
 * one is (see `LocalSearchField`): the list it narrows is already in memory, so
 * there is nothing for a submit action to wait for.
 *
 * Glass rather than a filled field — it is one of the header's controls that
 * happens to be typed into, and it sits close enough to the circles that a
 * Material text field beside them would read as a different app's furniture.
 */
@Composable
private fun DetailSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    autoFocus: Boolean,
    onFocused: () -> Unit,
    palette: ArtworkPalette,
    type: BrowseType,
) {
    // Opened by a tap on a button, which is as clear a statement of intent as
    // the keyboard is going to get — so it comes up with the field rather than
    // making the tap land twice. Once only: see [autoFocus]'s owner.
    val focus = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focus.requestFocus()
            onFocused()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HEADER_GUTTER)
            .padding(bottom = 10.dp)
            .glassJelly(GLASS_JELLY_PRESS_WIDE)
            .height(46.dp)
            .clip(CircleShape)
            // The recipe the Play, Shuffle and Add songs pills above it wear:
            // a light fill, the glass rim the floating bars have, and the
            // bright top edge. Rim only, since over the page's flat tint a
            // blurred fill would look the same.
            .background(Color.White.copy(alpha = LIGHT_FILL_ALPHA), CircleShape)
            .liquidGlassRim(CircleShape)
            .border(1.dp, Color.White.copy(alpha = TOP_RELEASE_EDGE_ALPHA), CircleShape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = ZenithIcons.Search,
            contentDescription = null,
            tint = palette.onBackgroundVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_this_list),
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.onBackground),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )
        }
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                // Clearing and closing are the same gesture: an empty filter
                // showing an unfiltered list is a row of furniture with nothing
                // left to do.
                .clickable { if (query.isEmpty()) onClose() else onQueryChange("") },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(
                    if (query.isEmpty()) R.string.close_search else R.string.clear_search,
                ),
                tint = palette.onBackgroundVariant,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/**
 * Orders [Song]s by a text field with the locale's own collation, so accented
 * and non-Latin names land where a reader expects. A blank value sorts after
 * every named one: a playlist full of tracks with no album must not open with them.
 */
private fun textOrder(key: (Song) -> String?): Comparator<Song> {
    val collator = java.text.Collator.getInstance().apply { strength = java.text.Collator.SECONDARY }
    return Comparator { a, b ->
        val x = key(a)?.trim().orEmpty()
        val y = key(b)?.trim().orEmpty()
        when {
            x.isEmpty() && y.isEmpty() -> 0
            x.isEmpty() -> 1
            y.isEmpty() -> -1
            else -> collator.compare(x, y)
        }
    }
}

/** Sorts by [keys] in turn; what they leave tied keeps its place in the running order. */
private fun List<Song>.sortedByKeys(vararg keys: (Song) -> String?): List<Song> {
    val orders = keys.map { textOrder(it) }
    return withIndex()
        .sortedWith(
            Comparator { a, b ->
                orders.firstNotNullOfOrNull { order ->
                    order.compare(a.value, b.value).takeIf { it != 0 }
                } ?: a.index.compareTo(b.index)
            },
        )
        .map { it.value }
}

internal fun List<Song>.sortedForDetail(sort: SongSort): List<Song> = when (sort) {
    SongSort.DEFAULT -> this
    SongSort.TITLE_ASC -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    SongSort.TITLE_DESC -> sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
    SongSort.ARTIST_ASC -> sortedByKeys({ it.artist }, { it.albumName })
    SongSort.ALBUM_ASC -> sortedByKeys({ it.albumName })
    // A catalogue row carries no added date, so its place in the running
    // order stands in for one: a playlist is appended to as songs are added,
    // and reversed that puts the most recent addition on top. Rows that do
    // carry a MediaStore timestamp — device tracks, downloads — are dated
    // properly, with the position order left to break the ties.
    SongSort.DATE_ADDED_ASC -> withIndex()
        .sortedWith(
            compareBy<IndexedValue<Song>> { (_, song) ->
                song.localDateAddedSeconds ?: Long.MAX_VALUE
            }.thenBy { (position, _) -> position },
        )
        .map { it.value }
    SongSort.DATE_ADDED_DESC -> withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<Song>> { (_, song) ->
                song.localDateAddedSeconds ?: Long.MIN_VALUE
            }.thenByDescending { (position, _) -> position },
        )
        .map { it.value }
}

/**
 * The rows a typed query leaves standing, each still carrying its place in the
 * full list — see the track numbers on an album, which are the release's own
 * and not positions in whatever the filter left.
 */
internal fun List<Song>.matching(query: String): List<IndexedValue<Song>> {
    val all = withIndex().toList()
    if (query.isBlank()) return all
    return all.filter { (_, song) -> song.matchesSearch(query) }
}

/**
 * An artist: their name across the foot of the photo [PageBackground] is
 * drawing behind this.
 *
 * The photograph itself is not here — it is pinned behind the list while this
 * scrolls over it. What this item holds in its place is a spacer of exactly
 * the picture's height, which is what keeps the two in step: the list
 * reserves the room, the background fills it.
 */
@Composable
private fun ArtistHeader(
    page: DetailPage,
    palette: ArtworkPalette,
    artHeight: Dp,
    appleArt: AppleArtistArt?,
    signature: ArtistSignature?,
) {
    Box(Modifier.fillMaxWidth()) {
        Spacer(Modifier.fillMaxWidth().height(artHeight + HEADER_DROP - ARTIST_HEADER_LIFT))
        // An Apple Music style upload replaces Apple's own title logo.
        val framedSignature = signature?.framed == true
        val logoUrl = appleArt?.logoUrl?.takeIf { !framedSignature }
        // Secondary provider: drawn only when Apple has no title logo.
        val signatureUrl = signature?.imageUrl.takeIf { logoUrl == null }
        val imageUrl = logoUrl ?: signatureUrl
        // Signature vectors are dark ink on transparency — over a dark artist
        // photo they vanish, so they are tinted white like the web UI's
        // inverted plate. Scanned photos (jpeg/png) keep their own pixels:
        // tinting an opaque light scan would flatten it into a white blob.
        val tint = if (logoUrl == null && signature?.format == "svg") {
            ColorFilter.tint(Color.White)
        } else {
            null
        }
        // Whether the logo has actually been drawn. Until it has — a first fetch
        // of an Apple logo is a few hundred KB the CDN may still be resizing — the
        // name stands in for it, so the header is never left with nothing in it.
        // Saveable: saat kembali dari album, "Signed by" langsung ada di tempatnya.
        var logoShown by rememberSaveable(imageUrl) { mutableStateOf(false) }
        if (imageUrl != null) {
            val context = LocalPlatformContext.current
            var attempt by remember(imageUrl) { mutableIntStateOf(0) }
            var failed by remember(imageUrl) { mutableStateOf(false) }
            val isSignatureSvg = logoUrl == null && signature?.format == "svg"
            // Scanned paper (jpeg/png) goes through the ink transformation
            // (white paper to transparency, strokes to white); vectors are
            // tinted at draw time instead.
            val isSignatureScan = logoUrl == null && signature != null && !isSignatureSvg && !framedSignature
            val aspect = (if (logoUrl != null) appleArt?.logoAspect else signature?.aspect)
                ?.coerceIn(0.4f, 6f) ?: 1f
            // Remembered, and at the size the URL already names: nothing about the
            // load waits on layout to decide how big to decode, and a recomposition
            // can't hand Coil a new request that cancels the one in flight.
            // Vectors decode small (Charlie Puth's is 213px) and would upscale
            // ~3x into a blur, so SVGs render large; rasters keep ORIGINAL
            // since decoding past their pixels only spends memory.
            val request = remember(imageUrl, attempt) {
                ImageRequest.Builder(context).data(imageUrl).apply {
                    if (isSignatureSvg) {
                        size(SVG_DECODE_WIDTH, (SVG_DECODE_WIDTH / aspect).roundToInt())
                    } else {
                        size(coil3.size.Size.ORIGINAL)
                    }
                    if (isSignatureScan) transformations(SignatureInkTransformation)
                }.build()
            }
            // A dropped fetch gets two more tries before the name is left in place.
            LaunchedEffect(failed) {
                if (failed && attempt < LOGO_RETRIES) {
                    delay(LOGO_RETRY_DELAY_MS)
                    failed = false
                    attempt++
                }
            }
            // Apple's own title logo stands in for the name, laid over its photo.
            // Capped in height as well as width: a logo set on two or three
            // lines is nearly square, and by width alone it would swallow the
            // photograph it is meant to sit on. A signature is a panoramic ink
            // strip and reads best smaller than a title logo.
            val isSignature = logoUrl == null && signature != null
            val sizeFactor = if (isSignature && !framedSignature) SIGNATURE_SCALE else 1f
            val maxLogoHeight = artHeight * ARTIST_LOGO_MAX_HEIGHT * sizeFactor
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).enterReveal(500),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
            AsyncImage(
                model = request,
                imageLoader = LogoImageLoader.get(context),
                contentDescription = page.title,
                contentScale = ContentScale.Fit,
                colorFilter = tint,
                onState = { state ->
                    when (state) {
                        is AsyncImagePainter.State.Success -> logoShown = true
                        is AsyncImagePainter.State.Error -> {
                            val cause = (state as? AsyncImagePainter.State.Error)
                                ?.result?.throwable?.let { "${it.javaClass.simpleName}: ${it.message}" }
                            Log.d("ArtistHeader", "image load failed: $imageUrl attempt $attempt cause=$cause")
                            failed = true
                        }
                        else -> Unit
                    }
                },
                modifier = Modifier
                    .padding(top = 14.dp, bottom = if (framedSignature) 14.dp else if (isSignature) 6.dp else 20.dp)
                    .then(if (framedSignature) Modifier.padding(horizontal = HEADER_GUTTER) else Modifier)
                    // Sized from the incoming width in layout rather than through a
                    // BoxWithConstraints, which would subcompose the image.
                    .layout { measurable, constraints ->
                        val widest = if (framedSignature) {
                            constraints.maxWidth.toFloat()
                        } else {
                            constraints.maxWidth * ARTIST_LOGO_WIDTH * sizeFactor
                        }
                        val height = minOf(
                            widest / aspect,
                            if (framedSignature) ALBUM_GIF_MAX_HEIGHT_DP.dp.toPx() else maxLogoHeight.toPx(),
                        ).roundToInt()
                        val width = (height * aspect).roundToInt()
                        val placeable = measurable.measure(Constraints.fixed(width, height))
                        if (framedSignature) {
                            // Same placement as an album logo: the frame's lower edge (minus its
                            // bottom margin) sits on a fixed slot and the rest is drawn upward
                            // over the photo, so the buttons below never move.
                            val slot = ALBUM_LOGO_SLOT_DP.dp.toPx().roundToInt()
                            val bottomEdge = (height * (1f - ALBUM_GIF_TRIM_BOTTOM)).roundToInt()
                            layout(width, slot) { placeable.place(0, slot - bottomEdge) }
                        } else {
                            layout(width, height) { placeable.place(0, 0) }
                        }
                    },
            )
            if (isSignature && !framedSignature && logoShown) {
                SignedByCaption(
                    name = page.title,
                    palette = palette,
                    modifier = Modifier.padding(horizontal = HEADER_GUTTER).padding(bottom = 20.dp),
                )
            }
            }
        }
        if (!logoShown) Text(
            text = page.title,
            style = MaterialTheme.typography.displayLarge,
            color = palette.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .enterReveal(500)
                // Bottom is half the top inset — the stats pills (or, absent
                // those, the action row) sit closer under the name than the
                // name sits under the artwork.
                .padding(start = HEADER_GUTTER, end = HEADER_GUTTER, top = 14.dp, bottom = 7.dp),
        )
    }
}

/**
 * Top and bottom of the visible rows of a GIF's first frame, as fractions of its
 * height. Null when nothing can be read or there is nothing worth trimming.
 */
private fun gifVisibleRows(bitmap: androidx.compose.ui.graphics.ImageBitmap): Pair<Float, Float>? {
    val pixels = bitmap.toPixelMap()
    if (pixels.width <= 0 || pixels.height <= 0) return null
    val stepX = (pixels.width / 200).coerceAtLeast(1)
    var first = -1
    var last = -1
    for (y in 0 until pixels.height) {
        var seen = false
        var x = 0
        while (x < pixels.width) {
            if (pixels[x, y].alpha > 0.1f) {
                seen = true
                break
            }
            x += stepX
        }
        if (seen) {
            if (first < 0) first = y
            last = y
        }
    }
    if (first < 0) return null
    val pad = 0.03f
    val top = (first.toFloat() / pixels.height - pad).coerceAtLeast(0f)
    val bottom = ((last + 1).toFloat() / pixels.height + pad).coerceAtMost(1f)
    return if (bottom - top < 0.15f) null else top to bottom
}

/** Only a colour picked by hand (on the web) tints the page; nothing is read from the logo. */
private fun logoInkOf(logo: AlbumLogo): Color? =
    logo.accent?.let { Color(it) }

/**
 * An album's title logo in place of its name. Vectors are tinted with the
 * page's text colour (dark ink would vanish on a dark page); rasters keep
 * their own pixels. Two retries on a dropped fetch, then [onFailed] so the
 * caller puts the name back.
 */
@Composable
private fun AlbumTitleLogo(
    logo: AlbumLogo,
    title: String,
    tint: Color,
    onShown: () -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
    /** The logo's own colour, once read; never called for a tinted vector. */
    onColor: (Color?) -> Unit = {},
) {
    val context = LocalPlatformContext.current
    var shownImage by remember(logo.imageUrl) { mutableStateOf<coil3.Image?>(null) }
    var attempt by remember(logo.imageUrl) { mutableIntStateOf(0) }
    var failed by remember(logo.imageUrl) { mutableStateOf(false) }
    val isSvg = logo.format == "svg"
    val isGif = logo.format == "gif"
    val aspect = logo.aspect.coerceIn(0.4f, 6f)
    // Community uploads are a pre-framed 16:9 canvas, handled like a GIF.
    val framed = isGif || logo.framed
    // A GIF logo is a 16:9 frame with transparent padding; only its visible rows
    // should take up room on the page.
    var gifTrim by remember(logo.imageUrl) { mutableStateOf<Pair<Float, Float>?>(null) }
    val request = remember(logo.imageUrl, attempt) {
        ImageRequest.Builder(context).data(logo.imageUrl).apply {
            if (isSvg) {
                size(SVG_DECODE_WIDTH, (SVG_DECODE_WIDTH / aspect).roundToInt())
            } else if (isGif) {
                // A transformation or pixel access would flatten the GIF to
                // a single frame, so it is decoded as-is and left animated.
                size(coil3.size.Size.ORIGINAL)
            } else {
                size(coil3.size.Size.ORIGINAL)
                transformations(AlbumLogoPaperTransformation)
                forPixelAccess()
            }
        }.build()
    }
    LaunchedEffect(failed) {
        if (!failed) return@LaunchedEffect
        if (attempt < LOGO_RETRIES) {
            delay(LOGO_RETRY_DELAY_MS)
            failed = false
            attempt++
        } else {
            onFailed()
        }
    }
    LaunchedEffect(shownImage) {
        val image = shownImage ?: return@LaunchedEffect
        if (isGif) {
            gifTrim = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                gifVisibleRows(image.toImageBitmap())
            }
        }
        // A manual colour wins over reading one (SVG, PNG and GIF alike).
        if (logo.accent != null) {
            onColor(Color(logo.accent))
            return@LaunchedEffect
        }

    }
    AsyncImage(
        model = request,
        imageLoader = LogoImageLoader.get(context),
        contentDescription = title,
        contentScale = ContentScale.Fit,
        colorFilter = if (isSvg) ColorFilter.tint(tint) else null,
        onState = { state ->
            when (state) {
                is AsyncImagePainter.State.Success -> {
                    shownImage = state.result.image
                    onShown()
                }
                is AsyncImagePainter.State.Error -> failed = true
                else -> Unit
            }
        },
        modifier = modifier.then(if (framed) Modifier else Modifier.clipToBounds()).layout { measurable, constraints ->
            val widest = if (framed) constraints.maxWidth.toFloat() else constraints.maxWidth * ALBUM_LOGO_WIDTH
            val maxHeight = (if (framed) ALBUM_GIF_MAX_HEIGHT_DP else ALBUM_LOGO_MAX_HEIGHT_DP).dp.toPx()
            val height = minOf(widest / aspect, maxHeight).roundToInt()
            val width = (height * aspect).roundToInt()
            val placeable = measurable.measure(Constraints.fixed(width, height))
            // Fixed trim for GIFs: the height is known before the first frame is
            // decoded, so nothing below the logo moves while it loads or animates.
            if (framed) {
                // The header only reserves a fixed slot, so nothing below the logo
                // moves. The frame's lower edge (minus its bottom margin) sits on the
                // slot's bottom and the rest is drawn upward over the cover.
                val slot = ALBUM_LOGO_SLOT_DP.dp.toPx().roundToInt()
                val bottomEdge = (height * (1f - ALBUM_GIF_TRIM_BOTTOM)).roundToInt()
                layout(width, slot) { placeable.place(0, slot - bottomEdge) }
            } else {
                layout(width, height) { placeable.place(0, 0) }
            }
        },
    )
}

/**
 * Everything on an artist page that is colour rather than words: the photo,
 * with its foot dissolved into the solid [ArtworkPalette.wash] the page is
 * painted in. A release page has no such layer — its sleeve is framed.
 *
 * A layer of its own so the list can be scrolled over it rather than carry it.
 * It follows the scroll instead of being scrolled: the list owns the gesture
 * and reserves the room, and the picture is offset to follow whatever the list
 * did with item zero. Read in a placement block, so a scroll moves it without
 * recomposing anything.
 *
 * The join used to be hidden by a live blur laid across it, re-run on every
 * frame of every scroll. A blurred copy of the sleeve does the same job here
 * drawn once: nothing about it changes as the page moves, so it is rasterised
 * on the first frame and only composited after that.
 */
@Composable
private fun PageBackground(
    page: DetailPage,
    palette: ArtworkPalette,
    canvas: CanvasArtwork?,
    artHeight: Dp,
    listState: LazyListState,
    heroUrl: String? = null,
    /** How far the list is pulled past its top right now, in px; the photo zooms by it. */
    pull: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    // Not under a canvas: a still blurred over the foot of a moving clip would
    // freeze the bottom of the video into the wrong picture.
    // Blur bertahap (Android 13+, modul privat) berlaku untuk foto maupun klip.
    val progressive = !reduceDynamicBlur && remember { appleFlowAvailable() } &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val tail = if (progressive) HERO_BLUR_TAIL else 0.dp
    val softenFoot = !progressive && canvas == null && !reduceDynamicBlur &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val progressiveModifier = if (progressive) {
        Modifier
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                clip = true
                renderEffect = heroProgressiveBlurEffect(
                    size.width,
                    size.height,
                    size.height - tail.toPx(),
                    this,
                )
            }
            .drawBehind { drawRect(palette.wash) }
    } else {
        Modifier
    }
    val art = heroUrl ?: page.thumbnailUrl.artworkAt(HEADER_ART_PX)
    // Rockly Flow: foto naik lebih lambat dari list, lalu terpotong kaki hero (warna halaman).
    val flowParallax by AppSettings.appleMusicBlur.collectAsStateWithLifecycle()
    val parallaxReduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val parallaxArtPx = with(LocalDensity.current) { artHeight.toPx() }



    // The photo waits for the page colour instead of showing over a black page
    // that then turns purple a moment later. A read that never finishes gives
    // up after 1.2 s so the photo is never held back for good.
    var gaveUp by remember(art) { mutableStateOf(false) }
    LaunchedEffect(art) {
        delay(1_200)
        gaveUp = true
    }
    val reveal by animateFloatAsState(
        targetValue = if (palette.ready || gaveUp) 1f else 0f,
        animationSpec = tween(260),
        label = "artistHeroReveal",
    )

    Box(modifier.clipToBounds()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(artHeight)
                .graphicsLayer { alpha = reveal }
                .zoomBackgroundOnPull(pull)
                .offset { IntOffset(0, listState.headerTop(artHeight.toPx()).roundToInt()) }
                // After the offset, so the flight lands on where the photo really is.
                .coverFlightTarget(page.browseId, 0.dp, palette.wash)
                // Setelah target flight, supaya ukurannya tetap setinggi foto.
                .heroTail(tail)
                // Rockly Flow: foto/klip makin blur seiring halaman di-scroll.
                .rocklyScrollBlur { listState.headerScrolledPx() }
                // Tepi foto di posisi piksel pecahan menyisakan satu baris setengah
                // transparan. Strip warna halaman menutup jahitannya.
                .drawWithContent {
                    drawContent()
                    val seam = 2.dp.toPx()
                    drawRect(
                        color = palette.wash,
                        topLeft = Offset(0f, size.height - seam),
                        size = androidx.compose.ui.geometry.Size(size.width, seam * 2f),
                    )
                },
        ) {
          // Foto + klip digeser turun di dalam bingkai (selalu dipotong di kaki bingkai),
          // jadi di layar ia naik hanya ~50% kecepatan scroll, lalu tertutup halaman.
          Box(Modifier.matchParentSize().then(progressiveModifier)) {
          Box(Modifier.matchParentSize().padding(bottom = tail).clipToBounds()) {
           Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    if (flowParallax && !parallaxReduceMotion) {
                        translationY = minOf(
                            listState.headerScrolledPx() * HERO_PARALLAX_RATE,
                            parallaxArtPx * HERO_PARALLAX_MAX,
                        )
                    }
                },
           ) {
            SwapArt(
                url = art,
                modifier = Modifier
                    .matchParentSize()
                    .background(palette.elevated),
            )

            // Above the still art but below the scrim, so the scrim that
            // settles the header into the page still sits over it. Always
            // running: unlike the player's sleeve there is no transport here
            // to follow, and the page is only up while it's being read.
            canvas?.let { clip ->
                val frameGrab = remember(clip) { CanvasFrameGrab() }
                RegisterCoverFlightGrab(page.browseId, frameGrab)
                // The clip eases in once it is actually drawing, instead of
                // popping over the still the moment it is composed.
                var clipShown by remember(clip) { mutableStateOf(false) }
                val clipAlpha by animateFloatAsState(
                    targetValue = if (clipShown) 1f else 0f,
                    animationSpec = tween(400),
                    label = "artistClipFade",
                )
                // A portrait clip is centre-cropped by the player, which cuts the
                // top of the head off in this wider frame. Give it its natural
                // height, pinned to the top, and let the frame clip the foot
                // (already dissolved into the page) instead.
                var clipAspect by remember(clip) { mutableFloatStateOf(0f) }
                CanvasArtworkPlayer(
                    canvas = clip,
                    isPlaying = true,
                    onAspectRatioChanged = { clipAspect = it },
                    modifier = Modifier
                        .matchParentSize()
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val w = constraints.maxWidth
                            val h = constraints.maxHeight
                            val natural = if (clipAspect > 0f) (w / clipAspect).roundToInt() else h
                            val placeable = measurable.measure(
                                Constraints.fixed(w, natural.coerceAtLeast(h)),
                            )
                            layout(w, h) { placeable.placeRelative(0, 0) }
                        }
                        .graphicsLayer { alpha = clipAlpha },
                    onRenderedChanged = {
                        clipShown = it
                        if (it) coverFlightClipRendered(page.browseId)
                    },
                    frameGrab = frameGrab,
                )
            }

            // The same sleeve, blurred and faded in over the lower half, so the
            // picture loses its detail before it loses its colour — a merge
            // rather than a fade to a flat tint. The same request as the sharp
            // copy, so it is a memory-cache hit and lands on the same frame.
            if (softenFoot) {
                SwapArt(
                    url = art,
                    modifier = Modifier
                        .matchParentSize()
                        // Offscreen so the mask cuts the blurred result rather
                        // than each draw beneath it.
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(SOFT_FOOT_MASK, blendMode = BlendMode.DstIn)
                        }
                        // Rectangle keeps the edges clamped to the picture's own
                        // colour rather than fading to transparent at the foot.
                        .blur(SOFT_FOOT_BLUR, BlurredEdgeTreatment.Rectangle),
                )
            }

           }
          }
          }

            // Ends on the page colour at full strength, so there is no edge
            // left where the artwork stops. Eased rather than run straight: a
            // gradient that changes slope at a stop shows a line at that stop,
            // however close the colours either side of it are.
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        easedFade(
                            from = if (progressive) artHeight * 0.65f / (artHeight + tail) else 0.28f,
                            to = 0.99f,
                            color = palette.wash,
                        ),
                    ),
            )
        }
    }
}

/**
 * Where the top of the artwork currently is.
 *
 * The list is the one being scrolled; the background only has to agree with it.
 * While the header is item zero and on screen, how far it has been scrolled off
 * the top is exactly the offset the picture behind it needs. Once it isn't,
 * there is nothing to agree with, and the picture parks two artwork-heights up
 * — far enough that no part of it comes back down.
 */
private fun LazyListState.headerTop(artHeightPx: Float): Float =
    if (firstVisibleItemIndex == 0) -firstVisibleItemScrollOffset.toFloat() else -artHeightPx * 2f

/** Seberapa jauh header (item nol) sudah ter-scroll ke atas, px; sangat besar bila sudah lewat. */
private fun LazyListState.headerScrolledPx(): Float =
    if (firstVisibleItemIndex == 0) firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE / 4f

/**
 * Rockly Flow: cover/canvas hero artis dan album makin blur seiring scroll. Rumus radiusnya
 * ada di modul privat; tanpa modul, setting Rockly Flow mati, atau Reduce dynamic blur aktif,
 * hero tetap tajam. Dibaca di fase layer, jadi scroll tidak merekomposisi apa pun.
 */
@Composable
private fun Modifier.rocklyScrollBlur(scrolled: () -> Float): Modifier {
    val flowSetting by AppSettings.appleMusicBlur.collectAsStateWithLifecycle()
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val flowModule = remember { appleFlowAvailable() }
    if (!flowSetting || reduceBlur || !flowModule) return this
    return this.graphicsLayer {
        val radius = heroScrollBlurPx(scrolled(), size.height, this)
        renderEffect = if (radius > 0.5f) {
            androidx.compose.ui.graphics.BlurEffect(
                radius,
                radius,
                androidx.compose.ui.graphics.TileMode.Clamp,
            )
        } else {
            null
        }
    }
}

/**
 * Rockly Flow: seni hero naik ~50% kecepatan scroll (digeser turun di dalam bingkai yang
 * dipotong di kaki hero, jadi tertutup warna halaman) plus blur seiring scroll.
 */
@Composable
private fun Modifier.rocklyHeroScroll(scrolled: () -> Float): Modifier {
    val flowSetting by AppSettings.appleMusicBlur.collectAsStateWithLifecycle()
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val moved = if (flowSetting && !reduceMotion) {
        this.graphicsLayer {
            translationY = minOf(
                scrolled().coerceAtLeast(0f) * HERO_PARALLAX_RATE,
                size.height * HERO_PARALLAX_MAX,
            )
        }
    } else {
        this
    }
    return moved.rocklyScrollBlur(scrolled)
}

/** Blur bertahap tersedia: Android 13+, modul privat ada, Reduce dynamic blur mati. */
@Composable
private fun rememberHeroProgressive(): Boolean {
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val module = remember { appleFlowAvailable() }
    return !reduceBlur && module && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}

/** Blur bertahap untuk seni hero tanpa ekor (album, playlist, folder, mix, Liked). */
private fun Modifier.heroProgressive(enabled: Boolean, base: Color): Modifier =
    if (!enabled) {
        this
    } else {
        graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            clip = true
            renderEffect = heroProgressiveBlurEffect(size.width, size.height, size.height, this)
        }.drawBehind { drawRect(base) }
    }

/** Panjang ekor blur di bawah foto hero artis. */
private val HERO_BLUR_TAIL = 120.dp

/** Menggambar [tail] lebih tinggi tanpa mengubah ukuran yang dilaporkan ke layout. */
private fun Modifier.heroTail(tail: Dp): Modifier =
    if (tail <= 0.dp) {
        this
    } else {
        layout { measurable, constraints ->
            val height = constraints.maxHeight + tail.roundToPx()
            val placeable = measurable.measure(
                constraints.copy(minHeight = height, maxHeight = height),
            )
            layout(placeable.width, constraints.maxHeight) { placeable.place(0, 0) }
        }
    }

/** Where the blurred copy starts to show and where it has fully taken over. */
private val SOFT_FOOT_MASK = easedFade(from = 0.38f, to = 0.92f, color = Color.Black)

/** Smootherstep fade: the slope is zero at both ends, so neither end draws a line. */
private fun easedFade(from: Float, to: Float, color: Color): Brush {
    val steps = 24
    val stops = Array(steps + 1) { i ->
        val t = i / steps.toFloat()
        val eased = t * t * t * (t * (t * 6f - 15f) + 10f)
        (from + (to - from) * t) to color.copy(alpha = eased)
    }
    return Brush.verticalGradient(*stops)
}

/**
 * Wide enough that no shapes survive where the blurred copy is at full
 * strength — a blur that leaves them reads as a blurred photograph, and a
 * blurred photograph next to a flat colour is still two surfaces.
 */
private val SOFT_FOOT_BLUR = 48.dp

/**
 * A photo that changes its picture without a cut. The new one is composed on
 * top, invisible, through the same AsyncImage the old one uses; it fades in
 * only once its pixels have actually arrived, then becomes the base. Loading
 * it any other way misses the image cache and fades in an empty frame.
 */
@Composable
private fun SwapArt(url: String?, modifier: Modifier = Modifier) {
    var base by remember { mutableStateOf(url) }
    var loaded by remember(url) { mutableStateOf(false) }
    val fade = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(url, loaded) {
        if (url != base && loaded) {
            fade.animateTo(1f, tween(320))
            base = url
            fade.snapTo(0f)
        }
    }
    Box(modifier) {
        AsyncImage(
            model = base,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (url != base) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = { if (it is AsyncImagePainter.State.Success) loaded = true },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = fade.value },
            )
        }
    }
}

/**
 * Info • Play • Star — the artist page's action row, as Apple Music lays
 * it out: a large Play circle with a small glass circle either side.
 *
 * The star is the page's existing subscribe toggle. Where the page offers none
 * (a guest) it stays, greyed out and untappable, so Play keeps the middle.
 */
@Composable
private fun ActionRow(
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    bottomSpace: Dp = 22.dp,
    /** The artist header's subscribe state, or null where it isn't offered. */
    subscription: SubscriptionState? = null,
    onToggleSubscription: (() -> Unit)? = null,
    /** Apple's fill for the Play circle; null leaves it white. */
    playColor: Color? = null,
) {
    Row(
        modifier = Modifier
            .enterReveal(540)
            .fillMaxWidth()
            .padding(horizontal = HEADER_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(ARTIST_ACTION_GAP, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(
            icon = ArtistInfoIcon,
            contentDescription = stringResource(R.string.about_artist),
            onClick = onInfo,
            size = ARTIST_SIDE_BUTTON,
            iconScale = ARTIST_SIDE_ICON_SCALE,
            tint = playColor,
        )

        PlayCircle(
            onClick = onPlay,
            size = ARTIST_PLAY_BUTTON,
            iconScale = ARTIST_PLAY_ICON_SCALE,
            containerColor = playColor ?: Color.White,
        )

        if (subscription != null) {
            CircleIconButton(
                icon = if (subscription.subscribed) ArtistStarFilledIcon else ArtistStarIcon,
                contentDescription = stringResource(
                    if (subscription.subscribed) R.string.unsubscribe else R.string.subscribe,
                ),
                onClick = { onToggleSubscription?.invoke() },
                haptic = if (subscription.subscribed) Haptic.ToggleOff else Haptic.ToggleOn,
                active = subscription.subscribed,
                size = ARTIST_SIDE_BUTTON,
                iconScale = ARTIST_SIDE_ICON_SCALE,
                tint = playColor,
            )
        } else {
            CircleIconButton(
                icon = ArtistStarIcon,
                contentDescription = stringResource(R.string.subscribe),
                onClick = {},
                size = ARTIST_SIDE_BUTTON,
                enabled = false,
                iconScale = ARTIST_SIDE_ICON_SCALE,
                tint = playColor,
            )
        }
    }
    Spacer(Modifier.height(bottomSpace))
}

/** Huruf "i" polos berkait, seperti tombol info di halaman artis Apple Music. */
private val ArtistInfoIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ArtistInfo",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = androidx.compose.ui.graphics.vector.addPathNodes(
            "M12,3.6a1.5,1.5 0 1,1 0,3a1.5,1.5 0 1,1 0,-3Z " +
                "M9,9.4H12.9V18.8H15.6V20.5H8.6V18.8H11.1V11.1H9Z",
        ),
        fill = androidx.compose.ui.graphics.SolidColor(Color.Black),
    ).build()
}

/** Ukuran glyph tombol samping artis, dibuat kecil dan ringan ala Apple Music. */
private const val ARTIST_SIDE_ICON_SCALE = 0.48f

private val ArtistStarIcon: ImageVector by lazy { artistStar(filled = false) }

private val ArtistStarFilledIcon: ImageVector by lazy { artistStar(filled = true) }

/** Bintang bergaris tipis; [filled] untuk artis yang sudah di-subscribe. */
private fun artistStar(filled: Boolean): ImageVector =
    ImageVector.Builder(
        name = "ArtistStar",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = androidx.compose.ui.graphics.vector.addPathNodes(
            "M12,3.3L14.35,9.26L20.75,9.66L15.8,13.74L17.41,19.94" +
                "L12,16.5L6.59,19.94L8.2,13.74L3.25,9.66L9.65,9.26Z",
        ),
        fill = if (filled) androidx.compose.ui.graphics.SolidColor(Color.Black) else null,
        stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
        strokeLineWidth = 1.4f,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
    ).build()

/** Isi popup artis yang diminta halaman, dipotret saat tombol i ditekan. */
private data class ArtistInfoRequest(
    val page: DetailPage,
    val palette: ArtworkPalette,
    val photoUrl: String?,
    val signature: ArtistSignature?,
)

private var artistInfoRequest by mutableStateOf<ArtistInfoRequest?>(null)

/** Dipasang di luar sumber haze, sejajar dengan alert lain di aplikasi. */
@Composable
internal fun ArtistInfoOverlay(hazeState: dev.chrisbanes.haze.HazeState) {
    val request = artistInfoRequest ?: return
    com.music.zenith.ui.theme.ArtistPageTheme(isArtist = true) {
        androidx.compose.runtime.key(request.page.browseId) {
            ArtistInfoPopup(
                hazeState = hazeState,
                page = request.page,
                palette = request.palette,
                photoUrl = request.photoUrl,
                signature = request.signature,
                onDismiss = { artistInfoRequest = null },
            )
        }
    }
}

/** Kartu kaca jelly ala macOS: foto, genre, statistik, bio ringkas, dan signature artis. */
@Composable
private fun ArtistInfoPopup(
    hazeState: dev.chrisbanes.haze.HazeState,
    page: DetailPage,
    palette: ArtworkPalette,
    photoUrl: String?,
    signature: ArtistSignature?,
    onDismiss: () -> Unit,
) {
    val motion = rememberMacOSPopupState(onClosed = onDismiss)
    // Genre dicari di belakang layar; revision naik saat jawabannya datang.
    LaunchedEffect(page.title) { ArtistFacts.noticed(page.title) }
    val factsRevision by ArtistFacts.revision.collectAsStateWithLifecycle()
    val genres = remember(page.title, factsRevision) { ArtistFacts.genresFor(page.title).take(3) }
    com.music.zenith.ui.components.AlertScaffold(
        hazeState = hazeState,
        onDismiss = onDismiss,
        motion = motion,
        width = 320.dp,
    ) {
        val onSurface = MaterialTheme.colorScheme.onSurface
        val description = page.description?.takeIf { it.isNotBlank() }
        var expanded by remember { mutableStateOf(false) }
        var clipped by remember { mutableStateOf(false) }
        val scroll = rememberScrollState()

        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                // Tepi bawah memudar selama masih ada isi di bawahnya.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (scroll.canScrollForward) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(Color.Black, Color.Transparent),
                                startY = size.height - 40.dp.toPx(),
                                endY = size.height,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
                // Tanpa overscroll: isi dan latarnya tidak ikut tertarik ke bawah.
                .verticalScroll(scroll, overscrollEffect = null)
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (photoUrl != null) {
                // Latar warna dari foto: diambil kecil lalu diblur, memudar ke kaca.
                // Tingginya dilaporkan nol supaya isi lain digambar di atasnya.
                AsyncImage(
                    model = photoUrl.artworkAt(48),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, 0) { placeable.place(0, -20.dp.roundToPx()) }
                        }
                        .height(250.dp)
                        .graphicsLayer {
                            alpha = 0.55f
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(listOf(Color.Black, Color.Transparent)),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                        .blur(32.dp),
                )
                AsyncImage(
                    model = photoUrl.artworkAt(HEADER_ART_PX),
                    contentDescription = page.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .popupRise(0, fromScale = 0.8f)
                        .size(112.dp)
                        .clip(CircleShape)
                        .background(onSurface.copy(alpha = 0.08f)),
                )
                Spacer(Modifier.height(6.dp))
            }
            Text(
                text = page.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                color = onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.popupRise(1).padding(horizontal = 16.dp),
            )
            if (genres.isNotEmpty()) {
                Text(
                    text = genres.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = onSurface.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.popupRise(2).padding(start = 16.dp, end = 16.dp, top = 4.dp),
                )
            }
            val listeners = page.monthlyListenerCount
            val subscribers = page.subscriberCountText
            if (listeners != null || subscribers != null) {
                // Baris daftar ala Apple Music: label di kiri, angka di kanan.
                Column(Modifier.popupRise(3).fillMaxWidth().padding(start = 16.dp, top = 16.dp)) {
                    AlertRule()
                    listeners?.let {
                        ArtistStatLine(stringResource(R.string.artist_stat_listeners), it.substringBefore(' '))
                        AlertRule()
                    }
                    subscribers?.let {
                        ArtistStatLine(stringResource(R.string.artist_stat_subscribers), it.substringBefore(' '))
                        AlertRule()
                    }
                }
            }
            if (description != null) {
                Text(
                    text = stringResource(R.string.about_artist),
                    style = MaterialTheme.typography.titleMedium,
                    color = onSurface,
                    modifier = Modifier.popupRise(4).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
                )
                Text(
                    text = linkedText(description, onSurface),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = onSurface.copy(alpha = 0.78f),
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result -> if (!expanded) clipped = result.hasVisualOverflow },
                    modifier = Modifier
                        .popupRise(5)
                        .fillMaxWidth()
                        .animateContentSize()
                        .padding(horizontal = 16.dp),
                )
                if (clipped || expanded) {
                    Text(
                        text = stringResource(if (expanded) R.string.less else R.string.more),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = onSurface,
                        modifier = Modifier
                            .popupRise(5)
                            .fillMaxWidth()
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            signature?.let {
                AboutSignature(
                    signature = it,
                    name = page.title,
                    palette = palette.copy(onBackground = onSurface),
                    horizontalPadding = 16.dp,
                )
            }
        }
        AlertRule()
        AlertAction(label = stringResource(R.string.done), emphasised = true, onClick = motion::requestClose)
    }
}

/** Muncul berurutan: memudar masuk sambil naik, [index] menentukan gilirannya. */
@Composable
private fun Modifier.popupRise(index: Int, fromScale: Float = 1f): Modifier {
    val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val progress = remember { androidx.compose.animation.core.Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        delay(120L + index * 70L)
        progress.animateTo(1f, tween(360))
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 16.dp.toPx()
        val scale = fromScale + (1f - fromScale) * progress.value
        scaleX = scale
        scaleY = scale
    }
}

private val STAT_NUMBER = Regex("""^(\d+(?:\.(\d+))?)(\D*)$""")

/** "139M" menghitung naik dari 0; format yang tidak dikenali ditampilkan apa adanya. */
@Composable
private fun countUp(value: String): String {
    val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val match = remember(value) { STAT_NUMBER.find(value) } ?: return value
    val progress = remember(value) { androidx.compose.animation.core.Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(value) {
        delay(300L)
        progress.animateTo(1f, tween(900))
    }
    if (progress.value >= 1f) return value
    val (number, decimals, suffix) = match.destructured
    return "%.${decimals.length}f".format(java.util.Locale.US, number.toFloat() * progress.value) + suffix
}

/** Satu baris statistik: label di kiri, angka tebal di kanan. */
@Composable
private fun ArtistStatLine(label: String, value: String) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 11.dp, bottom = 11.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
            color = onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = countUp(value),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
            color = onSurface,
            maxLines = 1,
        )
    }
}

/** "Zenith Music for <nama>"; nama buatan pengguna didahulukan, seperti di seluruh aplikasi. */
@Composable
private fun mixCredit(): String {
    val override by AppSettings.profileOverride.collectAsStateWithLifecycle()
    val session = remember { com.music.zenith.ZenithApplication.authStore.activeSession }
    val custom = override.name.takeIf { override.owner == AppSettings.profileOwnerOf(session?.email) }
    val name = custom?.ifBlank { null } ?: session?.name.orEmpty()
    return if (name.isBlank()) "Zenith Music" else "Zenith Music for $name"
}

/** Play dan Shuffle kaca sama lebar, selaras dengan tombol aksi halaman lain. */
@Composable
private fun MixActions(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(17.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MixButton(ZenithIcons.Play, stringResource(R.string.play), tint, onPlay, Modifier.weight(1f))
        MixButton(ZenithIcons.Shuffle, stringResource(R.string.shuffle), tint, onShuffle, Modifier.weight(1f))
    }
}

/**
 * "Updated Today / Yesterday / Tuesday". Waktunya dicatat saat aplikasi pertama kali
 * melihat isi mix berubah (50 lagu pertama, urutan diabaikan).
 */
@Composable
private fun mixUpdatedLabel(browseId: String, songs: List<Song>): String {
    val context = LocalContext.current
    val updatedAt = remember(browseId, songs) {
        val prefs = context.getSharedPreferences("mix_updates", Context.MODE_PRIVATE)
        val signature = songs.take(50).map { it.videoId }.sorted().hashCode()
        if (prefs.contains("$browseId:time") && prefs.getInt("$browseId:sig", 0) == signature) {
            prefs.getLong("$browseId:time", 0L)
        } else {
            System.currentTimeMillis().also {
                prefs.edit().putInt("$browseId:sig", signature).putLong("$browseId:time", it).apply()
            }
        }
    }
    val age = System.currentTimeMillis() - updatedAt
    val day = 24L * 60 * 60 * 1000
    val label = when {
        android.text.format.DateUtils.isToday(updatedAt) -> "Today"
        android.text.format.DateUtils.isToday(updatedAt + day) -> "Yesterday"
        age < 6 * day -> java.text.SimpleDateFormat("EEEE", Locale.US).format(java.util.Date(updatedAt))
        else -> java.text.SimpleDateFormat("MMM d", Locale.US).format(java.util.Date(updatedAt))
    }
    return "Updated $label"
}

@Composable
private fun MixButton(
    icon: ImageVector,
    label: String,
    /** Aksen sampul untuk isi tombol; ikon dan teks hitam/putih mengikuti tema. */
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val content = MaterialTheme.colorScheme.onSurface
    val fill = tint.copy(alpha = MIX_BUTTON_FILL_ALPHA)
    Row(
        modifier = modifier
            .glassJelly(GLASS_JELLY_PRESS_WIDE)
            .height(48.dp)
            .clip(CircleShape)
            .background(fill, CircleShape)
            .liquidGlassRim(CircleShape)
            .border(1.dp, Color.White.copy(alpha = TOP_RELEASE_EDGE_ALPHA), CircleShape)
            .clickable {
                haptics.play(Haptic.Resume)
                onClick()
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
            color = content,
            maxLines = 1,
        )
    }
}

/** Deskripsi rata kiri dua baris; "MORE" membuka teks lengkap di lembar bawah. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MixDescription(title: String, text: String, modifier: Modifier = Modifier) {
    var truncated by remember(text) { mutableStateOf(false) }
    var expanded by remember(text) { mutableStateOf(false) }
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 23.sp)
    Row(
        modifier = modifier.clickable(enabled = truncated) { expanded = true },
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = text,
            style = style,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (it.hasVisualOverflow) truncated = true },
            modifier = Modifier.weight(1f),
        )
        if (truncated) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = "MORE",
                style = style.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    if (expanded) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    text = text,
                    style = style,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * A labelled pill in the release page's action row. [filled] is Play: white
 * with black content, so the primary action survives every palette, filling
 * whatever width the row leaves it. Otherwise it wears the light veil and glass
 * rim of the circles beside it — Shuffle, on a page with no Add to sit opposite.
 */
@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    filled: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    /** The fill of a [filled] pill. */
    fillColor: Color = Color.White,
) {
    // Resume rather than a flat tap: both start a queue, and the rising pair
    // says so.
    val haptics = rememberHaptics()
    // Black on a light fill, white on a deep one.
    val content = when {
        !filled -> MaterialTheme.colorScheme.onSurface
        fillColor.luminance() > 0.3f -> Color.Black
        else -> Color.White
    }
    // Label mengecil bertahap bila tidak muat (font sistem besar, pil sempit).
    var fontScale by remember(label) { mutableFloatStateOf(1f) }
    Row(
        modifier = modifier
            .glassJelly(GLASS_JELLY_PRESS_WIDE)
            .height(size)
            .clip(CircleShape)
            .then(
                if (filled) {
                    Modifier.background(fillColor)
                } else {
                    Modifier
                        .background(Color.White.copy(alpha = LIGHT_FILL_ALPHA), CircleShape)
                        .liquidGlassRim(CircleShape)
                        .border(1.dp, Color.White.copy(alpha = TOP_RELEASE_EDGE_ALPHA), CircleShape)
                },
            )
            .clickable {
                haptics.play(Haptic.Resume)
                onClick()
            }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.let { it.copy(fontSize = it.fontSize * fontScale) },
            color = content,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { if (it.hasVisualOverflow && fontScale > 0.6f) fontScale -= 0.07f },
        )
    }
}

/**
 * The artist page's Play: a filled circle with the triangle punched out of it,
 * so the page shows through, as Apple's does.
 */
@Composable
private fun PlayCircle(
    onClick: () -> Unit,
    size: Dp,
    iconScale: Float,
    containerColor: Color,
) {
    val haptics = rememberHaptics()
    val description = stringResource(R.string.play)
    Box(
        modifier = Modifier
            .glassJelly()
            .size(size)
            .clip(CircleShape)
            .clickable {
                haptics.play(Haptic.Resume)
                onClick()
            }
            // Offscreen so the clear below cuts the circle drawn under it,
            // not whatever the page has behind.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawCircle(containerColor)
                val box = this.size.minDimension * iconScale
                val unit = box / 24f
                val origin = Offset((this.size.width - box) / 2f, (this.size.height - box) / 2f)
                val triangle = androidx.compose.ui.graphics.Path().apply {
                    moveTo(origin.x + 6.8f * unit, origin.y + 4.8f * unit)
                    lineTo(origin.x + 19.2f * unit, origin.y + 12f * unit)
                    lineTo(origin.x + 6.8f * unit, origin.y + 19.2f * unit)
                    close()
                }
                drawPath(triangle, Color.Black, blendMode = BlendMode.Clear)
                // The same round-joined pen the icon is drawn with.
                drawPath(
                    triangle,
                    Color.Black,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2f * unit,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round,
                    ),
                    blendMode = BlendMode.Clear,
                )
            }
            .semantics { contentDescription = description },
    )
}

/**
 * Small circular icon-only button — Shuffle and its partner either side of
 * Play, on both the release and the artist page. A light veil with a hairline
 * edge, Apple's look for these, rather than the dark glass.
 */
@Composable
private fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    haptic: Haptic = Haptic.Tap,
    size: Dp = 50.dp,
    /**
     * False greys the button out and stops it taking taps, for an action the
     * page offers but this user can't take — a guest's Add or Subscribe.
     * Dimmed rather than dropped, so the row keeps its shape.
     */
    enabled: Boolean = true,
    /** Glyph size as a fraction of the button; the star needs more than shuffle. */
    iconScale: Float = 0.52f,
    /** Warna ikon; null atau terlalu gelap memakai warna bawaan. */
    tint: Color? = null,
    /** Aktif (mis. star terpasang): kaca bertint warna utama. */
    active: Boolean = false,
) {
    val haptics = rememberHaptics()
    val glassOn = LocalLiquidGlassEnabled.current && isGlassSupported()
    val primary = MaterialTheme.colorScheme.primary
    // Mode terang: veil gelap tipis seperti Apple Music. Mode gelap: tint putih.
    // Tombol aktif tidak diberi warna: hanya ikonnya yang jadi putih penuh.
    val lightTheme = MaterialTheme.colorScheme.onSurface.luminance() < 0.5f
    val fill = when {
        lightTheme -> Color.Black.copy(alpha = 0.10f)
        glassOn -> Color.White.copy(alpha = 0.10f)
        else -> Color.White.copy(alpha = LIGHT_FILL_ALPHA)
    }
    Box(
        modifier = Modifier
            .then(if (enabled) Modifier.glassJelly() else Modifier)
            .size(size)
            .alpha(if (enabled) 1f else DISABLED_ACTION_ALPHA)
            .clip(CircleShape)
            .background(fill, CircleShape)
            // The glass rim the floating bars wear, with Liquid Glass on. Rim
            // only: over the page's flat tint a blurred fill would look the same.
            .liquidGlassRim(CircleShape)
            .border(1.dp, Color.White.copy(alpha = TOP_RELEASE_EDGE_ALPHA), CircleShape)
            .then(
                if (glassOn) {
                    Modifier
                } else {
                    Modifier
                },
            )
            .clickable(enabled = enabled) {
                haptics.play(haptic)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) {
                Color.White
            } else {
                tint?.takeIf { it.luminance() >= 0.03f } ?: MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.size(size * iconScale),
        )
    }
}

/** "1.2M subscribers" and "3.4M monthly listeners", off the artist header. */
@Composable
private fun ArtistStatsRow(
    subscriberCountText: String?,
    monthlyListenerCount: String?,
    palette: ArtworkPalette,
) {
    // Stacked and left-aligned with the text under it, since this now sits in
    // the About section rather than across the header.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ARTIST_CONTENT_GUTTER, end = ARTIST_CONTENT_GUTTER, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        // YouTube's own count text already reads "1.2M subscribers" in full,
        // so only the number is kept and the label re-said in the app's own
        // words — the one way to fit both stats on one line on a narrow
        // screen without either wrapping into two.
        subscriberCountText?.let {
            StatChip(
                icon = Icons.Rounded.Person,
                text = stringResource(R.string.subscribers, it.substringBefore(' ')),
                palette = palette,
            )
        }
        monthlyListenerCount?.let {
            StatChip(
                icon = Icons.Rounded.GraphicEq,
                text = stringResource(R.string.monthly_listeners, it.substringBefore(' ')),
                palette = palette,
            )
        }
    }
}

@Composable
private fun StatChip(icon: ImageVector, text: String, palette: ArtworkPalette) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            // Tinted by the page's own text colour, so the artwork wash shows through.
            .background(
                Brush.verticalGradient(
                    listOf(
                        palette.onBackground.copy(alpha = 0.18f),
                        palette.onBackground.copy(alpha = 0.08f),
                    ),
                ),
            )
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        palette.onBackground.copy(alpha = 0.40f),
                        palette.onBackground.copy(alpha = 0.10f),
                    ),
                ),
                shape = CircleShape,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.onBackground,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = palette.onBackground,
        )
    }
}

/**
 * YouTube's own editorial note for a release or an artist, collapsed to a
 * few lines with a tap to read the rest — the same "About" block Apple
 * Music and YouTube Music itself show under the header.
 *
 * Whether there's anything to expand is only knowable once the text has
 * been laid out at the collapsed line count, so the "More" toggle is held
 * back until that measurement says the clipped text actually lost
 * something — otherwise a two-line bio would show a toggle with nothing
 * behind it to reveal.
 */
/** "Signed by **Name**" — the artist's name in bold, whatever order the language puts it in. */
@Composable
private fun SignedByCaption(
    name: String,
    palette: ArtworkPalette,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
) {
    val signed = stringResource(R.string.signed_by, name)
    val nameAt = signed.indexOf(name)
    Text(
        text = buildAnnotatedString {
            append(signed)
            if (nameAt >= 0) {
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), nameAt, nameAt + name.length)
            }
        },
        style = MaterialTheme.typography.bodyMedium,
        color = palette.onBackground.copy(alpha = 0.8f),
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * The handwritten signature with its signed-by line, closing the About section of an artist whose
 * header already carries Apple's title logo.
 */
@Composable
private fun AboutSignature(
    signature: ArtistSignature,
    name: String,
    palette: ArtworkPalette,
    horizontalPadding: Dp,
) {
    val context = LocalPlatformContext.current
    val isSvg = signature.format == "svg"
    val aspect = signature.aspect.coerceIn(0.4f, 6f)
    val request = remember(signature.imageUrl) {
        ImageRequest.Builder(context).data(signature.imageUrl).apply {
            if (isSvg) {
                size(SVG_DECODE_WIDTH, (SVG_DECODE_WIDTH / aspect).roundToInt())
            } else {
                size(coil3.size.Size.ORIGINAL)
                transformations(SignatureInkTransformation)
            }
        }.build()
    }
    var loaded by remember(signature.imageUrl) { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
        horizontalAlignment = Alignment.Start,
    ) {
        AsyncImage(
            model = request,
            imageLoader = LogoImageLoader.get(context),
            contentDescription = name,
            contentScale = ContentScale.Fit,
            colorFilter = if (isSvg) ColorFilter.tint(Color.White) else null,
            onState = { if (it is AsyncImagePainter.State.Success) loaded = true },
            modifier = Modifier
                .padding(top = 20.dp, bottom = 6.dp)
                .height(ABOUT_LOGO_HEIGHT)
                .aspectRatio(aspect),
        )
        if (loaded) SignedByCaption(name = name, palette = palette, textAlign = TextAlign.Start)
    }
}

/**
 * Kaki halaman album: "March 3, 1988 · 5 songs · 18 min", lalu baris ℗ bila
 * Apple punya. Sebelum Apple menjawab, [year] dari subtitle yang dipakai.
 */
@Composable
private fun AlbumInfoFooter(
    releaseDate: String?,
    year: String?,
    copyright: String?,
    songs: List<Song>,
    palette: ArtworkPalette,
) {
    // Baris pertama tanggal rilis (atau tahun), baris kedua jumlah lagu dan durasi.
    val dateLine = releaseDate ?: year
    val countLine = listOfNotNull(
        pluralStringResource(R.plurals.song_count_plural, songs.size, songs.size),
        songs.playtime(),
    ).joinToString(" · ")
    Column(
        modifier = Modifier.padding(
            start = ABOUT_GUTTER,
            end = ABOUT_GUTTER,
            top = 16.dp,
            bottom = 12.dp,
        ),
    ) {
        if (dateLine != null) {
            Text(
                text = dateLine,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onBackgroundVariant,
            )
        }
        Text(
            text = countLine,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onBackgroundVariant,
        )
        if (copyright != null) {
            Text(
                text = copyright,
                style = MaterialTheme.typography.bodySmall,
                color = palette.onBackgroundVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private val ABOUT_URL = Regex("""https?://[^\s<>"]+""")

/** Turns every URL in [text] into a link that opens in the browser. */
private fun linkedText(text: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val styles = TextLinkStyles(SpanStyle(color = color, textDecoration = TextDecoration.Underline))
    ABOUT_URL.findAll(text).forEach { match ->
        var url = match.value.trimEnd('.', ',', ';', ':', '!', '?', '\'')
        // A closing bracket belongs to the URL only if the URL opened it.
        while (url.endsWith(")") && url.count { it == ')' } > url.count { it == '(' }) {
            url = url.dropLast(1).trimEnd('.', ',')
        }
        val start = match.range.first
        addLink(LinkAnnotation.Url(url, styles), start, start + url.length)
    }
}

@Composable
private fun AboutSection(
    title: String,
    text: String?,
    palette: ArtworkPalette,
    horizontalPadding: Dp = ABOUT_GUTTER,
    /** Ala Apple Music: tanpa judul, dengan MORE di ujung baris kedua. */
    compact: Boolean = false,
    /** Drawn under the text. */
    stats: (@Composable () -> Unit)? = null,
    /** Drawn last, under the stats. */
    footer: (@Composable () -> Unit)? = null,
) {
    var expanded by remember(text) { mutableStateOf(false) }
    var clipped by remember(text) { mutableStateOf(false) }
    val linked = remember(text, palette.onBackground) {
        linkedText(text.orEmpty(), palette.onBackground)
    }
    Column {
        if (!compact) Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.onBackground,
            modifier = Modifier.padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 2.dp,
                bottom = 6.dp,
            ),
        )
        if (text != null && compact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
                    .padding(horizontal = horizontalPadding, vertical = 4.dp)
                    .let { m -> if (clipped || expanded) m.clickable { expanded = !expanded } else m },
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = linked,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.onBackgroundVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result -> if (!expanded) clipped = result.hasVisualOverflow },
                    modifier = Modifier.weight(1f),
                )
                if (clipped && !expanded) {
                    Text(
                        text = stringResource(R.string.more).uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.onBackground,
                    )
                }
            }
        }
        if (text != null && !compact) Text(
            text = linked,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = palette.onBackgroundVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result -> if (!expanded) clipped = result.hasVisualOverflow },
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .padding(horizontal = horizontalPadding)
                .let { m -> if (clipped || expanded) m.clickable { expanded = !expanded } else m },
        )
        if (!compact && (clipped || expanded)) {
            Text(
                text = stringResource(if (expanded) R.string.less else R.string.more),
                style = MaterialTheme.typography.labelLarge,
                color = palette.accent,
                modifier = Modifier
                    .padding(horizontal = horizontalPadding, vertical = 4.dp)
                    .clickable { expanded = !expanded },
            )
        }
        if (stats != null) {
            Spacer(Modifier.height(if (text != null) 12.dp else 4.dp))
            stats()
        }
        footer?.invoke()
    }
}

@Composable
private fun AlbumGroupHeader(
    title: String,
    palette: ArtworkPalette,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        color = palette.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 18.dp, bottom = 6.dp),
    )
}

@Composable
private fun SectionHeading(
    title: String,
    palette: ArtworkPalette,
    onShowAll: (() -> Unit)? = null,
    horizontalPadding: Dp = PAGE_GUTTER,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 10.dp,
                bottom = 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.then(
                if (onShowAll != null) Modifier.clickable(onClick = onShowAll) else Modifier,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = palette.onBackground,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onShowAll != null) {
                Icon(
                    imageVector = ZenithIcons.ChevronRightBold,
                    contentDescription = stringResource(R.string.show_all),
                    tint = palette.onBackground.copy(alpha = 0.55f),
                    modifier = Modifier
                        .padding(start = 4.dp, top = 4.dp)
                        .size(26.dp),
                )
            }
        }
    }
}

/** Compact row used inside the artist song grid; no swipe, to keep the
 *  horizontal pager's gestures unambiguous. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactSongRow(
    song: Song,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    downloadedTint: Color? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.trackArtSize(48.dp, song.isVideo)) {
            AsyncImage(
                model = song.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(7.dp))
                    .thumbnailBorder(RoundedCornerShape(7.dp))
                    .background(palette.elevated),
            )
            if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            ExplicitSongTitle(
                song = song,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) palette.accent else palette.onBackground,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onBackgroundVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (downloadedTint != null) {
            DownloadedBadge(song.videoId, downloadedTint)
        }
        RowMoreButton(onClick = onLongPress, tint = palette.onBackgroundVariant)
    }
}

/**
 * A row under "Suggested" — a track YouTube offers to round the playlist
 * out but that was never added. [onAdd] is the point of the row, so it gets
 * the trailing spot a track already on the playlist spends on "more"; the
 * long-press sheet is still one gesture away for anything else.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestedSongRow(
    song: Song,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onAdd: () -> Unit,
    downloadedTint: Color? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .longPressMenuClickable(
                onClick = onClick,
                onLongClick = onLongPress,
                liftPadding = PaddingValues(horizontal = PAGE_GUTTER),
            )
            .padding(horizontal = PAGE_GUTTER, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.trackArtSize(52.dp, song.isVideo)) {
            AsyncImage(
                model = song.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .thumbnailBorder(RoundedCornerShape(8.dp))
                    .background(palette.elevated),
            )
            if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            ExplicitSongTitle(
                song = song,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) palette.accent else palette.onBackground,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onBackgroundVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (downloadedTint != null) {
            DownloadedBadge(song.videoId, downloadedTint)
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(palette.accent.copy(alpha = 0.16f))
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = stringResource(R.string.add_to_playlist),
                tint = palette.accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * The newest release on an artist's shelves — an album, or a single or EP that
 * came out after it. Playlists, videos and related artists share these shelves
 * and are skipped: only an `MPRE…` browse id is a release.
 *
 * Newest by the year in the card's subtitle, which is all a shelf item says
 * about when. Ties and releases with no year keep YouTube's own order, which
 * lists albums first.
 */
private fun List<HomeShelf>.topRelease(): ShelfItem? =
    asSequence()
        .flatMap { it.items.asSequence() }
        .filter { it.browseId?.startsWith("MPRE") == true }
        .withIndex()
        .maxWithOrNull(
            compareBy<IndexedValue<ShelfItem>> { it.value.releaseYear() ?: 0 }
                .thenByDescending { it.index },
        )?.value

private val RELEASE_YEAR = Regex("""\b(19|20)\d{2}\b""")

private fun ShelfItem.releaseYear(): Int? =
    RELEASE_YEAR.find(subtitle)?.value?.toIntOrNull()

/** "Recent Single" and "Recent EP" where the card says so, otherwise "Recent Album". */
@androidx.annotation.StringRes
private fun ShelfItem.recentLabel(): Int {
    val kind = subtitle.lowercase()
    return when {
        kind.contains("single") -> R.string.recent_single
        Regex("""\bep\b""").containsMatchIn(kind) -> R.string.recent_ep
        else -> R.string.recent_album
    }
}

/**
 * The artist page's top-release card: sleeve, what it is and when, and its
 * title, in a squircle panel the width of the page.
 *
 * Proportioned off Apple Music's: a 24pt continuous corner, a 96pt sleeve 12pt
 * in from the edge, the text 12pt after it, and a 32pt add button 19pt in
 * from the end. The panel and its button are a light veil with a light
 * hairline, as Apple's containers read slightly white against the page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopReleaseCard(
    item: ShelfItem,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    /** Whether the album is in the library; null while that is still being read. */
    saved: Boolean?,
    /** Null hides the button. */
    onToggleSaved: (() -> Unit)?,
) {
    val shape = remember { RoundedCornerShape(TOP_RELEASE_CORNER).continuous() }
    // Concentric with the panel: its corner less the inset the sleeve sits at.
    val coverShape = remember { RoundedCornerShape(TOP_RELEASE_CORNER - TOP_RELEASE_INSET).continuous() }
    val haptics = rememberHaptics()
    val hasButton = onToggleSaved != null && saved != null
    // Mode terang: kerudung putih tak terlihat di atas halaman terang, jadi dipakai kerudung gelap tipis.
    val veil = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = LIGHT_FILL_ALPHA)
    }
    val coverToken = remember { Any() }
    val openWithCover = rememberCoverFlightTap(item.browseId, coverToken, onClick)
    Row(
        modifier = Modifier
            .enterReveal(600)
            .fillMaxWidth()
            .padding(horizontal = ARTIST_CONTENT_GUTTER)
            .padding(bottom = 22.dp)
            // A light veil rather than the dark glass: Apple's containers read
            // slightly white against the page, and a dark panel reads as a hole.
            .clip(shape)
            .background(veil, shape)
            .clip(shape)
            .longPressMenuClickable(onClick = openWithCover, onLongClick = onLongPress)
            .padding(
                start = TOP_RELEASE_INSET,
                top = TOP_RELEASE_INSET,
                bottom = TOP_RELEASE_INSET,
                end = if (hasButton) 19.dp else TOP_RELEASE_INSET,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
            contentDescription = null,
            modifier = Modifier
                .coverFlightSource(
                    coverToken,
                    item.thumbnailUrl.artworkAt(CARD_ART_PX),
                    TOP_RELEASE_CORNER - TOP_RELEASE_INSET,
                )
                .size(96.dp)
                .clip(coverShape)
                .border(1.dp, Color.White.copy(alpha = TOP_RELEASE_COVER_EDGE_ALPHA), coverShape)
                .background(palette.elevated),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // The lines either side of the title in the player's secondary
            // treatment, the artist line's: the page's own colour, partly
            // transparent.
            val secondary = palette.onBackground.copy(alpha = TOP_RELEASE_SECONDARY_ALPHA)
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Faded out at the end of its last line, as the player's title is,
            // and set a little tighter than the scale for when it takes two.
            FadingText(
                text = item.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    lineHeight = TOP_RELEASE_TITLE_LINE_HEIGHT,
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                ),
                color = palette.onBackground,
                maxLines = 2,
            )
            Text(
                text = stringResource(item.recentLabel()),
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
                maxLines = 1,
            )
        }
        if (onToggleSaved != null && saved != null) {
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(veil, CircleShape)
                    .clickable {
                        haptics.play(if (saved) Haptic.ToggleOff else Haptic.ToggleOn)
                        onToggleSaved()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = stringResource(
                        if (saved) R.string.remove_from_library else R.string.add_to_library,
                    ),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

/** The top-release panel's continuous corner, and the inset its sleeve sits at. */
private val TOP_RELEASE_CORNER = 24.dp
private val TOP_RELEASE_INSET = 12.dp

/** The panel's secondary lines, at the player's artist line's strength. */
private const val TOP_RELEASE_SECONDARY_ALPHA = 0.55f

/** The panel's title on two lines: a little under titleLarge's natural 24sp. */
private val TOP_RELEASE_TITLE_LINE_HEIGHT = 22.sp

/** The white veil under Apple-style containers and their buttons. */
private const val LIGHT_FILL_ALPHA = 0.07f

/** Isi tombol Play/Shuffle mix: cukup pekat untuk terbaca di atas hero terang maupun gelap. */
private const val MIX_BUTTON_FILL_ALPHA = 0.22f
/** A side button this user can't use — a guest's Add or Subscribe. */
private const val DISABLED_ACTION_ALPHA = 0.38f

/** Brighter than the default 0.15 hairlines, as on Apple Music's own card. */
private const val TOP_RELEASE_EDGE_ALPHA = 0.10f
private const val TOP_RELEASE_COVER_EDGE_ALPHA = 0.215f

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SectionCard(
    item: ShelfItem,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(SHELF_CARD_WIDTH),
    onLongPress: (() -> Unit)? = null,
) {
    // An artist's Videos shelf: widescreen, as on the web player.
    if (item.isVideo) {
        VideoShelfCard(
            item = item,
            onClick = onClick,
            onLongPress = onLongPress,
            modifier = modifier,
            titleColor = palette.onBackground,
            subtitleColor = palette.onBackgroundVariant,
            placeholderColor = palette.elevated,
        )
        return
    }
    // Sama seperti kartu di Home: ketuk memulai penerbangan cover ke halaman
    // album/single, lalu membuka halamannya.
    val coverToken = remember { Any() }
    val openWithCover = rememberCoverFlightTap(item.browseId, coverToken, onClick)
    Column(
        modifier = modifier
            .longPressMenuClickable(onClick = openWithCover, onLongClick = onLongPress),
    ) {
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
            contentDescription = null,
            modifier = Modifier
                .coverFlightSource(coverToken, item.thumbnailUrl.artworkAt(CARD_ART_PX), 10.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .thumbnailBorder(RoundedCornerShape(10.dp))
                .background(palette.elevated),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onBackgroundVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ArtistShelfGridPage(
    shelf: HomeShelf,
    palette: ArtworkPalette,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    BoxWithConstraints(modifier.fillMaxSize().background(palette.background)) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        LazyVerticalGrid(
            columns = GridCells.Fixed(grid.columns),
            state = gridState,
            contentPadding = PaddingValues(
                top = topBarContentPadding(),
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = PAGE_GUTTER),
        ) {
            items(shelf.items, key = { it.browseId ?: it.videoId ?: it.title }) { item ->
                SectionCard(
                    item = item,
                    palette = palette,
                    onClick = { onItemClick(item) },
                    onLongPress = onItemLongPress?.let { { it(item) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Splits the one subtitle a browse row hands over — "Album • Travis Scott •
 * 2023", or sometimes just "Travis Scott" — into the credit line and the
 * metadata line the header shows separately.
 *
 * Everything is optional, because every caller supplies a different amount of
 * it: the player knows an album's artist but not its year, search knows both,
 * and a home card frequently knows neither.
 */
@Composable
private fun DetailPage.headerLines(trackCount: Int, playtime: String? = null): Pair<String, String> {
    val parts = subtitle.split("•", "·").map { it.trim() }.filter { it.isNotEmpty() }
    val year = parts.lastOrNull { it.length == 4 && it.all(Char::isDigit) }
    val kind = parts.firstOrNull { it.lowercase(Locale.ROOT) in KIND_WORDS }
    val credit = parts.filter { it != year && it != kind }.joinToString(", ")
    // Title case, "Playlist · 2022 · 10 Tracks · 38 min" — except the
    // playtime, whose "min" and "1h 25m" are units, not words.
    // An artist grouped out of a device folder is a plain track list, not an
    // artist page, but it is still billed as the artist it is.
    // A device directory plays like a playlist, but it is billed as a folder.
    val localKind = when {
        LocalGroups.isArtist(browseId) -> stringResource(R.string.artist)
        LocalGroups.isDirectory(browseId) -> stringResource(R.string.folder)
        else -> null
    }
    val meta = listOfNotNull(
        (kind ?: localKind ?: type.localizedLabel())?.capitalizeWords(),
        year,
        trackCount.takeIf { it > 0 }?.let {
            pluralStringResource(R.plurals.track_count_plural, it, it).capitalizeWords()
        },
        playtime,
    ).joinToString(" · ")
    return credit to meta
}

/** Baris info header album ala Apple Music: genre (atau jenis rilisan) • tahun. */
@Composable
private fun DetailPage.albumMeta(genre: String?): String {
    val parts = subtitle.split("•", "·").map { it.trim() }.filter { it.isNotEmpty() }
    val year = parts.lastOrNull { it.length == 4 && it.all(Char::isDigit) }
    val kind = parts.firstOrNull { it.lowercase(Locale.ROOT) in KIND_WORDS }
    return listOfNotNull(
        genre ?: (kind ?: type.localizedLabel())?.capitalizeWords(),
        year,
    ).joinToString(" • ")
}

/**
 * Header Most Played: mosaic yang sama dengan kartu Home, full-bleed selebar
 * layar sampai di bawah bar (tanpa bingkai dan sudut membulat). Kakinya larut
 * ke warna halaman dan judul naik menimpanya, seperti [LikedMusicHero].
 */
@Composable
private fun MostPlayedHero(
    page: DetailPage,
    palette: ArtworkPalette,
    height: Dp,
    modifier: Modifier = Modifier,
    scrolled: () -> Float = { 0f },
) {
    // Mosaic direkam sekali; salinan blur di kaki memakai rekaman yang sama.
    val shared = rememberGraphicsLayer()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val progressive = rememberHeroProgressive()
    val blurFoot = !progressive && !reduceDynamicBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val footLayer = rememberGraphicsLayer()
    val foot = remember { FootSnapshot() }
    var onScreen by remember { mutableStateOf(true) }
    Box(
        modifier
            .onGloballyPositioned { c ->
                val v = c.isAttached && !c.boundsInWindow().isEmpty
                if (v != onScreen) onScreen = v
            }
            // Paling luar: tinggi yang dilaporkan lebih pendek, sehingga
            // judul di bawahnya tergambar di atas kaki hero.
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val overlap = LIKED_HERO_OVERLAP.roundToPx().coerceAtMost(placeable.height)
                layout(placeable.width, placeable.height - overlap) { placeable.place(0, 0) }
            }
            .fillMaxWidth()
            .height(height)
            // Dipotong di sisi dan bawah, tapi tidak di atas: tarikan ke bawah
            // (dibatasi LIKED_MAX_PULL) menggeser hero turun dan bagian atasnya
            // tetap terisi seni, jadi tidak ada ruang kosong.
            .drawWithContent {
                val extra = LIKED_OVERSCROLL.toPx()
                clipRect(left = 0f, top = -extra, right = size.width, bottom = size.height) {
                    this@drawWithContent.drawContent()
                }
                // Tarikan menggeser hero ke posisi piksel pecahan; tepi bawah yang
                // dipotong tepat di batas itu menyisakan satu baris setengah
                // transparan (garis glitch). Strip warna halaman menutup jahitannya.
                val seam = 2.dp.toPx()
                drawRect(
                    color = palette.background,
                    topLeft = Offset(0f, size.height - seam),
                    size = androidx.compose.ui.geometry.Size(size.width, seam * 2f),
                )
            }
            .coverFlightTarget(page.browseId, 0.dp, palette.background),
    ) {
        // Perpanjangan di atas tepi hero untuk tarikan ke bawah: warna awal
        // gradien mosaic, jadi tidak pernah ada ruang kosong.
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val extra = LIKED_OVERSCROLL.toPx()
                    drawRect(
                        color = RECAP_SURFACE,
                        topLeft = Offset(0f, -extra),
                        size = androidx.compose.ui.geometry.Size(size.width, extra + 1f),
                    )
                },
        )
        // Mosaic digambar dalam kotak persegi seperti di kartu (sisi terpanjang
        // hero), di tengah, lalu dipotong di tepi hero. Susunan tile-nya sama
        // persis dengan cover yang terbang, hanya lebih besar.
        Box(
            Modifier.matchParentSize().heroProgressive(progressive, palette.background).rocklyHeroScroll(scrolled).layout { measurable, constraints ->
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                val side = maxOf(w, h)
                val placeable = measurable.measure(Constraints.fixed(side, side))
                layout(w, h) { placeable.place((w - side) / 2, (h - side) / 2) }
            },
        ) {
            MostPlayedArt(
                covers = page.covers,
                motion = !HeroMotion.frozen && onScreen,
                modifier = Modifier.fillMaxSize().drawWithContent {
                    shared.record(
                        size = IntSize(
                            size.width.roundToInt().coerceAtLeast(1),
                            size.height.roundToInt().coerceAtLeast(1),
                        ),
                    ) { this@drawWithContent.drawContent() }
                    drawLayer(shared)
                    if (blurFoot) {
                        val stamp = SystemClock.uptimeMillis()
                        if (stamp - foot.at >= FOOT_REFRESH_MS) {
                            foot.at = stamp
                            footLayer.record(
                                size = IntSize(
                                    size.width.roundToInt().coerceAtLeast(1),
                                    size.height.roundToInt().coerceAtLeast(1),
                                ),
                            ) { drawLayer(shared) }
                        }
                    }
                },
            )
        }
        // Salinan mosaic yang di-blur, dimunculkan di kaki lewat mask, seperti
        // blur cover #1 di kartu: kaki hero masuk dulu ke warna cover sebenarnya,
        // baru larut ke warna halaman.
        if (blurFoot) {
            Box(
                Modifier
                    .matchParentSize()
                    .rocklyHeroScroll(scrolled)
                    // Offscreen agar mask memotong hasil blur, bukan tiap gambar di bawahnya.
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.50f to Color.Transparent,
                                0.66f to Color.Black.copy(alpha = 0.40f),
                                0.82f to Color.Black.copy(alpha = 0.85f),
                                1.00f to Color.Black,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    .blur(LIKED_FOOT_BLUR, BlurredEdgeTreatment.Rectangle),
            ) {
                Box(
                    Modifier.matchParentSize().layout { measurable, constraints ->
                        val w = constraints.maxWidth
                        val h = constraints.maxHeight
                        val side = maxOf(w, h)
                        val placeable = measurable.measure(Constraints.fixed(side, side))
                        layout(w, h) { placeable.place((w - side) / 2, (h - side) / 2) }
                    },
                ) {
                    Box(Modifier.fillMaxSize().drawBehind { drawLayer(footLayer) })
                }
            }
        }
        // Berakhir di warna halaman penuh, jadi tidak ada tepi tempat seni berhenti.
        val clear = palette.background.copy(alpha = 0f)
        Box(
            Modifier
                .matchParentSize()
                .background(
                    if (progressive) easedFade(from = 0.62f, to = 0.99f, color = palette.background) else Brush.verticalGradient(
                        // Banyak titik di sepanjang kurva halus (ease), dekat dengan
                        // wash cover terbang (CoverFlight) supaya pendaratan tetap mulus.
                        0.00f to clear,
                        0.45f to clear,
                        0.55f to palette.background.copy(alpha = 0.08f),
                        0.65f to palette.background.copy(alpha = 0.30f),
                        0.73f to palette.background.copy(alpha = 0.52f),
                        0.82f to palette.background.copy(alpha = 0.72f),
                        0.88f to palette.background.copy(alpha = 0.84f),
                        0.94f to palette.background.copy(alpha = 0.95f),
                        1.00f to palette.background,
                    ),
                ),
        )
        // Sedikit gelap di atas supaya ikon bar kaca tetap terbaca.
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.28f)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.22f),
                        1f to Color.Transparent,
                    ),
                ),
        )
    }
}

/** Downloads, Local Music dan Cached songs: folder perangkat yang memakai cover lagu pertama. */
private fun DetailPage.isFolderCover(): Boolean =
    browseId == "local:downloads" || browseId == "local:all" || browseId == CACHE_FOLDER_BROWSE_ID

/**
 * Header halaman folder perangkat: cover lagu pertama full-bleed sampai di bawah
 * bar, kakinya larut ke warna halaman. Judul menimpa kaki hero, seperti [LikedMusicHero].
 */
@Composable
private fun FolderCoverHero(
    page: DetailPage,
    palette: ArtworkPalette,
    songs: List<Song>,
    height: Dp,
    modifier: Modifier = Modifier,
    scrolled: () -> Float = { 0f },
) {
    val coverUrl = page.thumbnailUrl ?: songs.firstOrNull { it.thumbnailUrl != null }?.thumbnailUrl
    var artFailed by remember(coverUrl) { mutableStateOf(false) }
    val progressive = rememberHeroProgressive()

    Box(
        modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val overlap = LIKED_HERO_OVERLAP.roundToPx().coerceAtMost(placeable.height)
                layout(placeable.width, placeable.height - overlap) { placeable.place(0, 0) }
            }
            .fillMaxWidth()
            .height(height)
            .drawWithContent {
                val extra = LIKED_OVERSCROLL.toPx()
                clipRect(left = 0f, top = -extra, right = size.width, bottom = size.height) {
                    this@drawWithContent.drawContent()
                }
                val seam = 2.dp.toPx()
                drawRect(
                    color = palette.background,
                    topLeft = Offset(0f, size.height - seam),
                    size = androidx.compose.ui.geometry.Size(size.width, seam * 2f),
                )
            }
            .coverFlightTarget(page.browseId, 0.dp, palette.background),
    ) {
        // Seni lebih tinggi daripada hero: kelebihannya menjulur ke atas.
        Box(
            Modifier.heroProgressive(progressive, palette.background).rocklyHeroScroll(scrolled).layout { measurable, constraints ->
                val extra = LIKED_OVERSCROLL.roundToPx()
                val placeable = measurable.measure(
                    Constraints.fixed(constraints.maxWidth, constraints.maxHeight + extra),
                )
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, -extra) }
            },
        ) {
            Box(Modifier.matchParentSize().background(palette.elevated))
            if (coverUrl == null || artFailed) {
                CoverPlaceholder(
                    icon = page.placeholderIcon(),
                    base = palette.elevated,
                    tint = palette.onBackgroundVariant,
                    modifier = Modifier.matchParentSize(),
                )
            }
            AsyncImage(
                model = coverUrl.artworkAt(CARD_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            AsyncImage(
                model = coverUrl.artworkAt(HEADER_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = { artFailed = it is AsyncImagePainter.State.Error },
                modifier = Modifier.matchParentSize(),
            )
        }

        // Berakhir di warna halaman penuh, jadi tidak ada tepi tempat seni berhenti.
        val page0 = palette.background.copy(alpha = 0f)
        Box(
            Modifier
                .matchParentSize()
                .background(
                    if (progressive) easedFade(from = 0.62f, to = 0.99f, color = palette.background) else Brush.verticalGradient(
                        0.00f to page0,
                        0.50f to page0,
                        0.62f to palette.background.copy(alpha = 0.25f),
                        0.74f to palette.background.copy(alpha = 0.60f),
                        0.86f to palette.background.copy(alpha = 0.88f),
                        0.94f to palette.background.copy(alpha = 0.97f),
                        1.00f to palette.background,
                    ),
                ),
        )

        // Sedikit gelap di atas supaya ikon bar kaca tetap terbaca.
        Box(
            Modifier
                .fillMaxWidth()
                .height(height * 0.28f)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.22f),
                        1f to Color.Transparent,
                    ),
                ),
        )
    }
}

/** Album dan playlist: cover full-bleed sampai di bawah bar, seperti halaman folder perangkat. */
private fun DetailPage.isAlbumHero(): Boolean =
    (type == BrowseType.ALBUM || type == BrowseType.PLAYLIST) && mix == null && covers.isEmpty() &&
        !isFolderCover() && !isLikedMusic()

/** Halaman yang logo, canvas, dan warnanya bisa diatur sendiri. */
private fun DetailPage.canCustomize(): Boolean =
    isAlbumHero() && (
        !browseId.startsWith("local:") ||
            (type == BrowseType.PLAYLIST &&
                (browseId.startsWith("local:playlist:") || browseId.startsWith(OfflinePlaylists.PREFIX)))
        )

/** Hero album sedikit lebih tinggi dari hero folder, supaya cover persegi tidak banyak terpotong. */
private const val ALBUM_HERO_HEIGHT_SCALE = 1.13f

/** Parallax hero Rockly Flow: kecepatan naik relatif scroll, batas geser (x tinggi hero), dan awal/rentang fade. */
private const val HERO_PARALLAX_RATE = 0.5f
private const val HERO_PARALLAX_MAX = 0.5f

/**
 * Header album: cover full-bleed sampai di bawah bar, kakinya larut ke warna
 * halaman. Kerangkanya sama dengan [FolderCoverHero] (kotak target terbang yang
 * sama, sudut 0, wash warna halaman), jadi cover terbang dari kartu mendarat di
 * kotak ini dan pulang dari sini lagi. Klip cover animasi, kalau ada, berjalan
 * di kotak yang persis sama dengan target terbang, bukan di seni yang menjulur
 * ke atas, supaya frame yang ditahan selama terbang tidak bergeser.
 */
@Composable
private fun AlbumHero(
    page: DetailPage,
    palette: ArtworkPalette,
    canvas: CanvasArtwork?,
    height: Dp,
    modifier: Modifier = Modifier,
    /** Seberapa jauh header sudah ter-scroll ke atas, px; cover/klip blur karenanya (Rockly Flow). */
    scrolled: () -> Float = { 0f },
    /** Penempatan klip unggahan pengguna (tab Canvas): zoom, serta geser X dan Y dalam dp. */
    canvasScale: Float = 1f,
    canvasX: Float = 0f,
    canvasY: Float = 0f,
) {
    val coverUrl = page.thumbnailUrl
    var artFailed by remember(coverUrl) { mutableStateOf(false) }

    // Parallax seperti halaman artis: seni naik ~50% kecepatan scroll, lalu terpotong
    // kaki hero. Mengikuti setting Rockly Flow, mati bila Reduce animation aktif.
    val flowParallax by AppSettings.appleMusicBlur.collectAsStateWithLifecycle()
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val heroHeightPx = with(LocalDensity.current) { height.toPx() }
    val progressive = rememberHeroProgressive()
    val parallaxY: () -> Float = {
        if (flowParallax && !reduceMotion) {
            minOf(scrolled().coerceAtLeast(0f) * HERO_PARALLAX_RATE, heroHeightPx * HERO_PARALLAX_MAX)
        } else {
            0f
        }
    }
    Box(
        modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val overlap = LIKED_HERO_OVERLAP.roundToPx().coerceAtMost(placeable.height)
                layout(placeable.width, placeable.height - overlap) { placeable.place(0, 0) }
            }
            .fillMaxWidth()
            .height(height)
            .drawWithContent {
                val extra = LIKED_OVERSCROLL.toPx()
                clipRect(left = 0f, top = -extra, right = size.width, bottom = size.height) {
                    this@drawWithContent.drawContent()
                }
                // Jahitan di kaki hero: tepi di piksel pecahan menyisakan satu baris setengah transparan.
                val seam = 2.dp.toPx()
                drawRect(
                    color = palette.background,
                    topLeft = Offset(0f, size.height - seam),
                    size = androidx.compose.ui.geometry.Size(size.width, seam * 2f),
                )
            }
            .coverFlightTarget(page.browseId, 0.dp, palette.background),
    ) {
        // Gambar diam, lapisan parallax, dan klip di-blur bertahap bersama.
        Box(Modifier.matchParentSize().heroProgressive(progressive, palette.background)) {
        // Seni lebih tinggi daripada hero: kelebihannya menjulur ke atas.
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val extra = LIKED_OVERSCROLL.roundToPx()
                    val placeable = measurable.measure(
                        Constraints.fixed(constraints.maxWidth, constraints.maxHeight + extra),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, -extra) }
                }
                // Parallax seperti halaman artis, lalu blur seiring halaman di-scroll.
                .graphicsLayer { translationY = parallaxY() }
                .rocklyScrollBlur(scrolled),
        ) {
            Box(Modifier.matchParentSize().background(palette.elevated))
            if (coverUrl == null || artFailed) {
                CoverPlaceholder(
                    icon = page.placeholderIcon(),
                    base = palette.elevated,
                    tint = palette.onBackgroundVariant,
                    modifier = Modifier.matchParentSize(),
                )
            }
            AsyncImage(
                model = coverUrl.artworkAt(CARD_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            AsyncImage(
                model = coverUrl.artworkAt(HEADER_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = { artFailed = it is AsyncImagePainter.State.Error },
                modifier = Modifier.matchParentSize(),
            )
        }

        androidx.compose.runtime.SideEffect {
            coverUrl.artworkAt(HEADER_ART_PX)?.let { ParallaxStore.art[page.browseId] = it }
        }
        val parallax = ParallaxStore.get(LocalContext.current, page.browseId)
            .let { if (it.on) it else it.copy(layers = emptyList()) }
            .takeIf { it.layers.isNotEmpty() || it.particle.preset != 0 }
        Box(Modifier.matchParentSize().reportHeroAspect())
        parallax?.let { ParallaxLayers(it, Modifier.matchParentSize().graphicsLayer { translationY = parallaxY() }) }

        // Cover animasi di atas gambar diam dan di bawah gradien kaki, di kotak
        // yang sama dengan target terbang. Selalu berjalan: halaman ini hanya
        // hidup selagi dibaca.
        canvas?.takeUnless { parallax != null }?.let { clip ->
            val frameGrab = remember(clip) { CanvasFrameGrab() }
            RegisterCoverFlightGrab(page.browseId, frameGrab)
            var clipShown by remember(clip) { mutableStateOf(false) }
            val clipAlpha by animateFloatAsState(
                targetValue = if (clipShown) 1f else 0f,
                animationSpec = tween(400),
                label = "albumHeroClipFade",
            )
            CanvasArtworkPlayer(
                canvas = clip,
                isPlaying = true,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = clipAlpha
                        scaleX = canvasScale
                        scaleY = canvasScale
                        translationX = canvasX.dp.toPx()
                        translationY = parallaxY() + canvasY.dp.toPx()
                    }
                    // Klip ikut blur seiring halaman di-scroll.
                    .rocklyScrollBlur(scrolled),
                onRenderedChanged = {
                    clipShown = it
                    if (it) coverFlightClipRendered(page.browseId)
                },
                frameGrab = frameGrab,
            )
        }

        }

        // Berakhir di warna halaman penuh, jadi tidak ada tepi tempat seni berhenti.
        // Mulai agak lebih bawah daripada hero folder: sampul album lebih banyak
        // yang perlu terbaca.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    easedFade(
                        from = if (progressive) 0.62f else 0.45f,
                        to = 0.99f,
                        color = palette.background,
                    ),
                ),
        )

        // Sedikit gelap di atas supaya ikon bar kaca tetap terbaca.
        Box(
            Modifier
                .fillMaxWidth()
                .height(height * 0.28f)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.22f),
                        1f to Color.Transparent,
                    ),
                ),
        )
    }
}

/** Made for You Mix: cairan warna mix full-bleed sampai di bawah bar, seperti [AlbumHero]. */
private fun DetailPage.isMixHero(): Boolean = mix != null && covers.isEmpty()

/**
 * Header Made for You Mix: kerangka dan target terbang yang sama dengan
 * [AlbumHero] (sudut 0, wash warna halaman), jadi cover kartu mendarat di kotak
 * ini dan pulang dari sini lagi. Teks sampul muncul setelah cover mendarat dan
 * ditata di area yang terlihat, di bawah bar dan di atas judul halaman.
 */
@Composable
private fun MixHero(
    page: DetailPage,
    palette: ArtworkPalette,
    height: Dp,
    modifier: Modifier = Modifier,
    scrolled: () -> Float = { 0f },
) {
    val mixTitle = page.mix ?: return
    val progressive = rememberHeroProgressive()
    Box(
        modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val overlap = LIKED_HERO_OVERLAP.roundToPx().coerceAtMost(placeable.height)
                layout(placeable.width, placeable.height - overlap) { placeable.place(0, 0) }
            }
            .fillMaxWidth()
            .height(height)
            .drawWithContent {
                val extra = LIKED_OVERSCROLL.toPx()
                clipRect(left = 0f, top = -extra, right = size.width, bottom = size.height) {
                    this@drawWithContent.drawContent()
                }
                val seam = 2.dp.toPx()
                drawRect(
                    color = palette.background,
                    topLeft = Offset(0f, size.height - seam),
                    size = androidx.compose.ui.geometry.Size(size.width, seam * 2f),
                )
            }
            .coverFlightTarget(page.browseId, 0.dp, palette.background),
    ) {
        // Cairan lebih tinggi daripada hero: kelebihannya menjulur ke atas.
        Box(
            Modifier.heroProgressive(progressive, palette.background).rocklyHeroScroll(scrolled).layout { measurable, constraints ->
                val extra = LIKED_OVERSCROLL.roundToPx()
                val placeable = measurable.measure(
                    Constraints.fixed(constraints.maxWidth, constraints.maxHeight + extra),
                )
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, -extra) }
            },
        ) {
            MixFluidArt(title = mixTitle, modifier = Modifier.matchParentSize())
        }

        val page0 = palette.background.copy(alpha = 0f)
        Box(
            Modifier
                .matchParentSize()
                .background(
                    if (progressive) easedFade(from = 0.62f, to = 0.99f, color = palette.background) else Brush.verticalGradient(
                        0.00f to page0,
                        0.58f to page0,
                        0.68f to palette.background.copy(alpha = 0.25f),
                        0.78f to palette.background.copy(alpha = 0.60f),
                        0.88f to palette.background.copy(alpha = 0.88f),
                        0.95f to palette.background.copy(alpha = 0.97f),
                        1.00f to palette.background,
                    ),
                ),
        )

        // Sedikit gelap di atas supaya ikon bar kaca tetap terbaca.
        Box(
            Modifier
                .fillMaxWidth()
                .height(height * 0.28f)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.22f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        // Judul mix tidak digambar di atas cover; ia ada di blok judul di bawahnya, seperti Apple Music.
    }
}

/** Liked Music di YouTube Music (VLLM) atau Liked milik perangkat. */
private fun DetailPage.isLikedMusic(): Boolean =
    browseId == YtMusicRepository.LIKED_MUSIC || OfflinePlaylists.isLikedPage(browseId)

/** Seberapa jauh blok judul naik menimpa kaki hero. */
private val LIKED_HERO_OVERLAP = 88.dp
private const val LIKED_MAX_COVERS = 9

/** Cover pilihan disimpan selama ini, lalu diundi ulang dari lagu yang ada. */
private const val LIKED_COVER_TTL_MS = 24L * 60 * 60 * 1000

/** Naikkan angka ini untuk membuang pilihan cover lama yang tersimpan di perangkat. */
private const val LIKED_COVER_CACHE_VERSION = 3

/** Salinan ter-blur di kaki hero direkam ulang tiap sekian ms, bukan tiap frame. */
private const val FOOT_REFRESH_MS = 300L

private class FootSnapshot {
    var at = 0L
}
private val LIKED_FOOT_BLUR = 36.dp

private val LIKED_COLORS = listOf(Color(0xFF7B5CF0), Color(0xFFB45FDB), Color(0xFFFF5FA8))
/**
 * Most Played: warna latar bawaan (royal-amethyst), dipakai selama warna dari
 * cover belum terbaca. Setelah itu latar mengikuti [rememberMostPlayedTint].
 */
private val MOST_PLAYED_COLORS = listOf(Color(0xFF1B2FB0), Color(0xFF6A33CC), Color(0xFF1A6FD8))

/**
 * Seberapa jauh seni hero menjulur ke atas, melewati tepi atasnya. Nol: tarikan
 * ke bawah kini memperbesar hero (lihat [zoomOnPull]) sehingga tidak ada lubang
 * yang perlu ditutup. Seni yang lebih tinggi dari kotak hero justru di-crop
 * lebih besar daripada cover terbang yang mendarat di kotak itu, dan terlihat
 * sebagai loncatan zoom saat masuk halaman.
 */
private val LIKED_OVERSCROLL = 0.dp

/**
 * Batas tarikan ke bawah halaman dengan hero full-bleed. Tarikan itu tidak
 * menyeret seni hero turun, melainkan memperbesarnya: lihat [zoomOnPull].
 */
private val LIKED_MAX_PULL = 140.dp

/**
 * Seperti [zoomOnPull], tetapi untuk seni yang digambar di belakang daftar
 * (foto artis): lapisan ini tidak ikut bergeser saat daftar ditarik, jadi tidak
 * perlu digeser balik. Cukup diskalakan dari tepi atasnya sejauh tarikan, sehingga
 * kakinya tetap bertemu dengan konten daftar yang turun.
 */
private fun Modifier.zoomBackgroundOnPull(pull: () -> Float): Modifier = graphicsLayer {
    val p = pull()
    if (p > 0f && size.height > 0f) {
        val scale = 1f + p / size.height
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Menarik daftar melewati puncaknya memperbesar seni hero seperti Apple Music,
 * bukan menyeretnya turun. Daftar tetap bergeser sejauh tarikan, jadi hero
 * digeser balik ke puncak layar dan diskalakan dari tepi atasnya sehingga
 * kakinya tetap menempel pada konten di bawahnya.
 */
private fun Modifier.zoomOnPull(pull: () -> Float): Modifier = graphicsLayer {
    val p = pull()
    if (p > 0f && size.height > 0f) {
        val scale = 1f + p / size.height
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
        scaleX = scale
        scaleY = scale
        translationY = -p
    }
}

/**
 * Header Liked Music: full-bleed sampai di bawah bar, isinya mosaik abstrak
 * dari beberapa cover lagu di playlist, di atas latar cairan yang mengalir
 * pelan (berhenti saat player terbuka). Bagian bawahnya larut ke warna halaman.
 * Judul dan meta di bawahnya naik menimpa kaki hero, lihat [LIKED_HERO_OVERLAP].
 */
@Composable
private fun LikedMusicHero(
    page: DetailPage,
    palette: ArtworkPalette,
    songs: List<Song>,
    height: Dp,
    modifier: Modifier = Modifier,
    scrolled: () -> Float = { 0f },
) {
    // Beberapa cover saja, diundi sekali lalu dipakai ulang selama 24 jam.
    val covers = rememberLikedCovers(page.browseId, songs)
    val progressive = rememberHeroProgressive()

    Box(
        modifier
            // Paling luar: tinggi yang dilaporkan lebih pendek, sehingga
            // judul di bawahnya tergambar di atas kaki hero.
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val overlap = LIKED_HERO_OVERLAP.roundToPx().coerceAtMost(placeable.height)
                layout(placeable.width, placeable.height - overlap) { placeable.place(0, 0) }
            }
            .fillMaxWidth()
            .height(height)
            // Dipotong di sisi dan bawah, tapi tidak di atas: tarikan ke bawah
            // menggeser hero turun, dan bagian atasnya harus tetap terisi seni.
            .drawWithContent {
                val extra = LIKED_OVERSCROLL.toPx()
                clipRect(left = 0f, top = -extra, right = size.width, bottom = size.height) {
                    this@drawWithContent.drawContent()
                }
                // Jahitan piksel pecahan di tepi bawah saat ditarik: lihat MostPlayedHero.
                val seam = 2.dp.toPx()
                drawRect(
                    color = palette.background,
                    topLeft = Offset(0f, size.height - seam),
                    size = androidx.compose.ui.geometry.Size(size.width, seam * 2f),
                )
            }
            .coverFlightTarget(page.browseId, 0.dp, palette.background),
    ) {
        // Seni sengaja lebih tinggi daripada hero: kelebihannya menjulur ke atas.
        Box(
            Modifier.heroProgressive(progressive, palette.background).rocklyHeroScroll(scrolled).layout { measurable, constraints ->
                val extra = LIKED_OVERSCROLL.roundToPx()
                val placeable = measurable.measure(
                    Constraints.fixed(constraints.maxWidth, constraints.maxHeight + extra),
                )
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, -extra) }
            },
        ) {
            LikedArt(
                covers = covers,
                topInset = LIKED_OVERSCROLL,
                modifier = Modifier.matchParentSize(),
            )
        }

        // Berakhir di warna halaman penuh, jadi tidak ada tepi tempat seni berhenti.
        val page0 = palette.background.copy(alpha = 0f)
        Box(
            Modifier
                .matchParentSize()
                .background(
                    if (progressive) easedFade(from = 0.62f, to = 0.99f, color = palette.background) else Brush.verticalGradient(
                        0.00f to page0,
                        0.50f to page0,
                        0.62f to palette.background.copy(alpha = 0.25f),
                        0.74f to palette.background.copy(alpha = 0.60f),
                        0.86f to palette.background.copy(alpha = 0.88f),
                        0.94f to palette.background.copy(alpha = 0.97f),
                        1.00f to palette.background,
                    ),
                ),
        )

        // Sedikit gelap di atas supaya ikon bar kaca tetap terbaca.
        Box(
            Modifier
                .fillMaxWidth()
                .height(height * 0.28f)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.22f),
                        1f to Color.Transparent,
                    ),
                ),
        )
    }
}

/**
 * Isi hero: latar cairan [LikedFluidBackground] yang warnanya mengikuti cover, dan
 * [AnimatedAlbumCollage] (cover utama + cover dekoratif mengambang dalam satu Canvas),
 * dengan satu fade-in saat halaman dibuka.
 */
@Composable
private fun LikedArt(
    covers: List<String>,
    // Bagian seni yang menjulur di atas tepi hero; icon digeser turun setengahnya
    // supaya tetap di tengah area yang terlihat.
    topInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    // Mosaic yang sudah tampil di kartu lalu terbang tidak mengulang fade-in.
    val settled = LocalSettledMosaic.current
    var shown by remember { mutableStateOf(settled) }
    LaunchedEffect(Unit) { shown = true }
    val enter by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "likedArtEnter",
    )

    BoxWithConstraints(modifier) {
        val width = maxWidth

        // Latar cairan mengikuti warna dominan cover (cache + crossfade warna).
        LikedFluidBackground(covers = covers, modifier = Modifier.matchParentSize())

        if (covers.isEmpty()) {
            // Belum ada cover (daftar belum datang, atau lagu tanpa gambar).
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(width * 0.34f)
                    .graphicsLayer { translationY = topInset.toPx() / 2f },
            )
            return@BoxWithConstraints
        }

        // Satu Canvas, satu clock: cover utama + cover dekoratif mengambang.
        AnimatedAlbumCollage(
            covers = covers,
            topInset = topInset,
            enter = { enter },
            modifier = Modifier.matchParentSize(),
        )
    }
}

/**
 * Latar Liked: shader fluid yang sama, tapi warnanya dari warna dominan cover
 * (di-cache di [MostPlayedTints]) dan beralih halus lewat animateColorAsState.
 * Recomposition akibat transisi warna terisolasi di composable ini.
 */
@Composable
private fun LikedFluidBackground(covers: List<String>, modifier: Modifier = Modifier) {
    val tint = rememberMostPlayedTint(covers, LIKED_COLORS)
    val fade = tween<Color>(900)
    val top by androidx.compose.animation.animateColorAsState(tint[0], fade, label = "likedTop")
    val mid by androidx.compose.animation.animateColorAsState(tint[1], fade, label = "likedMid")
    val bottom by androidx.compose.animation.animateColorAsState(tint[2], fade, label = "likedBottom")
    // Gradasi statis dari warna cover: tanpa shader, tanpa clock, tanpa redraw per frame.
    Box(
        modifier = modifier.drawBehind {
            drawRect(Brush.verticalGradient(listOf(top, mid, bottom)))
        },
    )
}

/**
 * Diisi MainActivity: true selagi player ditarik atau terbuka di atas halaman.
 * Hero Most Played berhenti beranimasi selama itu, supaya mosaic, mesh, dan blur
 * kaki tidak digambar ulang tiap frame berebut GPU dengan canvas player.
 */
object HeroMotion {
    var frozen by mutableStateOf(false)
}

/**
 * Cover Most Played: komposisi berlapis, satu cover utama besar dengan dua cover
 * pendukung yang lebih kecil dan sedikit miring di belakangnya, di atas permukaan
 * gelap #171719 dengan satu cahaya merah tipis. Cover asli tidak diberi filter.
 * Tanpa jam global dan tanpa animasi terus-menerus; pergantian cover memakai crossfade.
 * Hanya tiga gambar dan satu latar yang digambar sekali.
 *
 * Satu composable ini dipakai kartu Home, cover terbang, sleeve, dan hero
 * full-bleed, jadi semuanya ikut ringan dan animasi terbang (coverFlightSource /
 * coverFlightTarget) tidak tersentuh. Isi diposisikan relatif terhadap sisi
 * persegi terkecil dan dipusatkan, jadi aman saat hero memotong sisi kiri-kanan.
 * [motion] dipertahankan demi kompatibilitas pemanggil.
 */
@Composable
fun MostPlayedArt(covers: List<String>, motion: Boolean, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier.drawBehind {
            drawRect(RECAP_SURFACE)
            // Satu cahaya merah tipis dari kiri atas; gradien radial statis.
            val radius = size.width * 0.75f
            val center = Offset(size.width * 0.22f, size.height * 0.18f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(RECAP_ACCENT.copy(alpha = 0.20f), RECAP_ACCENT.copy(alpha = 0f)),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        },
    ) {
        if (covers.isEmpty()) return@BoxWithConstraints
        val side = minOf(maxWidth, maxHeight)
        val originX = (maxWidth - side) / 2
        val originY = (maxHeight - side) / 2

        // Dari belakang ke depan; cover utama (0) digambar terakhir.
        for (slot in MOST_PLAYED_LAYERS) {
            val url = covers.getOrNull(slot.cover) ?: continue
            val tile = side * slot.size
            val shape = RoundedCornerShape(maxOf(12.dp, minOf(16.dp, tile * 0.10f)))
            Box(
                Modifier
                    .offset(originX + side * slot.x, originY + side * slot.y)
                    .size(tile)
                    .graphicsLayer { rotationZ = slot.rotation }
                    .shadow(side * (if (slot.cover == 0) 0.045f else 0.02f), shape)
                    .clip(shape)
                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), shape),
            ) {
                androidx.compose.animation.Crossfade(
                    targetState = url,
                    animationSpec = tween(600),
                    label = "mostPlayedCover",
                ) { shown ->
                    AsyncImage(
                        model = shown.artworkAt(CARD_ART_PX),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (slot.dim > 0f) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = slot.dim)))
                }
            }
        }
    }
}

/** Warna latar per kombinasi tiga cover teratas, supaya kartu, cover terbang, sleeve, dan hero langsung sama. */
private val MostPlayedTints = java.util.concurrent.ConcurrentHashMap<String, List<Color>>()

/**
 * Tiga warna latar (atas, tengah, bawah) dari warna dominan tiap cover teratas,
 * digelapkan agar teks putih tetap terbaca. Memakai warna bawaan sampai terbaca.
 */
@Composable
private fun rememberMostPlayedTint(
    covers: List<String>,
    fallback: List<Color> = MOST_PLAYED_COLORS,
): List<Color> {
    val context = LocalPlatformContext.current
    val key = covers.take(3).joinToString("|")
    var tint by remember(key) { mutableStateOf(MostPlayedTints[key] ?: fallback) }
    LaunchedEffect(key) {
        if (key.isEmpty() || MostPlayedTints.containsKey(key)) return@LaunchedEffect
        val picked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            covers.take(3).mapNotNull { url ->
                val request = ImageRequest.Builder(context)
                    .data(url.artworkAt(CARD_ART_PX))
                    .size(96)
                    .forPixelAccess()
                    .build()
                val result = coil3.SingletonImageLoader.get(context).execute(request)
                val bitmap = (result as? coil3.request.SuccessResult)?.image?.toImageBitmap()
                    ?: return@mapNotNull null
                tintRgbOf(bitmap)
            }
        }
        if (picked.isEmpty()) return@LaunchedEffect
        val colors = spreadTint(picked).map { Color(it) }
        MostPlayedTints[key] = colors
        tint = colors
    }
    return tint
}

/** Warna paling "berwarna" dan dominan di cover, digelapkan dan dijenuhkan. */
private fun tintRgbOf(bitmap: androidx.compose.ui.graphics.ImageBitmap): Int? {
    val swatches = paletteSwatches(bitmap, 16, false).ifEmpty { paletteSwatches(bitmap, 16, true) }
    val hsl = FloatArray(3)
    val best = swatches.maxByOrNull { s ->
        ColorUtils.colorToHSL(s.rgb, hsl)
        s.population * (0.25f + hsl[1])
    } ?: return null
    ColorUtils.colorToHSL(best.rgb, hsl)
    hsl[1] = hsl[1].coerceIn(0.45f, 0.90f)
    hsl[2] = hsl[2].coerceIn(0.24f, 0.40f)
    return ColorUtils.HSLToColor(hsl)
}

/** Selalu tiga warna; yang terlalu mirip dengan sebelumnya digeser hue-nya. */
private fun spreadTint(picked: List<Int>): List<Int> {
    val out = mutableListOf<Int>()
    val hsl = FloatArray(3)
    for (i in 0 until 3) {
        var rgb = picked[i % picked.size]
        if (out.any { rgbClose(it, rgb) }) {
            ColorUtils.colorToHSL(rgb, hsl)
            hsl[0] = (hsl[0] + 35f * i) % 360f
            rgb = ColorUtils.HSLToColor(hsl)
        }
        out += rgb
    }
    return out
}

private fun rgbClose(a: Int, b: Int): Boolean {
    val x = FloatArray(3)
    val y = FloatArray(3)
    ColorUtils.colorToHSL(a, x)
    ColorUtils.colorToHSL(b, y)
    val gap = kotlin.math.abs(x[0] - y[0]).let { kotlin.math.min(it, 360f - it) }
    return gap < 20f && kotlin.math.abs(x[2] - y[2]) < 0.12f
}

/** Permukaan kartu Most Played dan aksennya (Z Music). */
private val RECAP_SURFACE = Color(0xFF171719)
private val RECAP_ACCENT = Color(0xFFFA243C)

/** Satu cover dalam komposisi berlapis; nilai pecahan dari sisi persegi seni. */
private class MostPlayedSlot(
    val cover: Int,
    val x: Float,
    val y: Float,
    val size: Float,
    val rotation: Float,
    val dim: Float,
)

// Urutan gambar: belakang ke depan. Cover utama (0) di depan, tegak, dan terbesar;
// dua cover pendukung sedikit miring dan saling menumpuk di belakangnya.
// Seluruh komposisi berakhir di y 0.73, di atas blok teks kartu.
private val MOST_PLAYED_LAYERS = listOf(
    MostPlayedSlot(cover = 2, x = 0.600f, y = 0.460f, size = 0.270f, rotation = -5f, dim = 0.18f),
    MostPlayedSlot(cover = 1, x = 0.550f, y = 0.130f, size = 0.310f, rotation = 6f, dim = 0.06f),
    MostPlayedSlot(cover = 0, x = 0.080f, y = 0.180f, size = 0.540f, rotation = 0f, dim = 0f),
)

/**
 * Cover untuk hero Liked Music: paling banyak [LIKED_MAX_COVERS], diundi dari
 * lagu di playlist lalu disimpan [LIKED_COVER_TTL_MS]. Selama masih segar, membuka
 * halaman tidak mengundi ulang dan tidak memuat gambar lain. Kalau daftar lagu
 * belum datang, pilihan lama (jika ada) dipakai dan jam undian tidak dimulai.
 */
@Composable
private fun rememberLikedCovers(pageId: String, songs: List<Song>): List<String> {
    val context = LocalContext.current.applicationContext
    val hasSongs = songs.isNotEmpty()
    return remember(pageId, hasSongs) {
        val prefs = context.getSharedPreferences("liked_hero", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val saved = prefs.getString("covers_v${LIKED_COVER_CACHE_VERSION}_$pageId", null)
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val age = now - prefs.getLong("at_v${LIKED_COVER_CACHE_VERSION}_$pageId", 0L)
        val pool = songs.mapNotNull { it.thumbnailUrl }.distinct()
        // Pilihan lama dipakai ulang hanya kalau masih segar dan jumlahnya sudah cukup.
        val fresh = saved.isNotEmpty() && age in 0L until LIKED_COVER_TTL_MS &&
            saved.size >= minOf(LIKED_MAX_COVERS, pool.size)
        if (fresh) return@remember saved
        if (pool.isEmpty()) return@remember saved
        val picked = pool.shuffled().take(LIKED_MAX_COVERS)
        prefs.edit()
            .putString("covers_v${LIKED_COVER_CACHE_VERSION}_$pageId", picked.joinToString("\n"))
            .putLong("at_v${LIKED_COVER_CACHE_VERSION}_$pageId", now)
            .apply()
        picked
    }
}

/** The glyph on a release page's placeholder sleeve: what kind of thing has no cover. */
private fun DetailPage.placeholderIcon(): ImageVector = deviceFolderIcon(browseId) ?: when {
    LocalGroups.isArtist(browseId) -> Icons.Rounded.Person
    OfflinePlaylists.isLikedPage(browseId) -> Icons.Rounded.Favorite
    LocalGroups.isDirectory(browseId) -> Icons.Rounded.Folder
    type == BrowseType.ALBUM -> Icons.Rounded.Album
    type == BrowseType.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic
    else -> ZenithIcons.MusicNote
}

/** "10 tracks" → "10 Tracks", "playlist" → "Playlist". */
private fun String.capitalizeWords(): String =
    split(' ').joinToString(" ") { word ->
        word.replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }

/** Subtitle words that name what a page *is* rather than who made it. */
private val KIND_WORDS = setOf(
    "album", "single", "ep", "playlist", "artist", "podcast", "episode", "song", "video",
)

@Composable
private fun BrowseType.localizedLabel(): String? = when (this) {
        BrowseType.ALBUM -> stringResource(R.string.album)
        BrowseType.PLAYLIST -> stringResource(R.string.playlist)
        BrowseType.ARTIST -> stringResource(R.string.artist)
        BrowseType.OTHER -> null
    }

/**
 * How long the page plays for — "41 min", "1h 25m" — summed over the rows
 * on it, or null when none of them carry a duration. A playlist still filling
 * in counts up with it, so the figure is never ahead of the list it sits over.
 */
@Composable
private fun List<Song>.playtime(): String? {
    val minutes = sumOf { it.durationMillis() } / 60_000
    return when {
        minutes <= 0 -> null
        minutes < 60 -> stringResource(R.string.minutes_short, minutes.toInt())
        else -> stringResource(R.string.hours_minutes_short, (minutes / 60).toInt(), (minutes % 60).toInt())
    }
}
