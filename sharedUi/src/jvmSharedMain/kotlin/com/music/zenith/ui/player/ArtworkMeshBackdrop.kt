package com.music.zenith.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import coil3.compose.LocalPlatformContext
import com.music.zenith.ui.graphics.argbPixels
import com.music.zenith.ui.graphics.forPixelAccess
import com.music.zenith.ui.graphics.imageBitmapOf
import com.music.zenith.ui.graphics.toImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.music.zenith.ui.graphics.ColorUtils
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.crossfade
import com.music.zenith.data.model.CARD_ART_PX
import com.music.zenith.data.model.PLAYER_ART_MEMORY_CACHE_KEY_EXTRA
import com.music.zenith.data.model.artworkAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The artwork's own colours, upside down and reduced to a mesh, for the player
 * to stand on.
 *
 * [MeshGradientBackground] answers a different question: it asks the quantiser
 * what colours a sleeve is *about* and paints four blobs of them. That is why a
 * cover that is nine-tenths black with a red stripe came out as a red screen —
 * the quantiser reports red because red is the interesting answer, and nothing
 * downstream knows how little of the picture it was. It also has no idea *where*
 * in the frame that red was.
 *
 * This is the other approach: no quantiser at all. The sleeve is averaged into a
 * [MESH_GRID] square of means; the row against the seam is kept in place, and
 * everything below it is flipped and then rotated sideways — see
 * [rotatedBelowSeam]. What the backdrop holds is the cover's own colours,
 * roughly in the cover's own proportions (nine-tenths black stays nine-tenths
 * black) and with each cell's neighbours exactly what they were in the source,
 * but not lined up in the cover's own *position*: a flip on its own reads as a
 * reflection on any cover with real structure to it — a face, a horizon, a
 * logo — however coarse the grid, because the layout still lines up column for
 * column with what's on screen above it. The rotation is what actually breaks
 * that column-for-column match; the coarseness just keeps any one cell from
 * being recognisable on its own.
 *
 * Held as a tiny bitmap rather than a list of colours because that is exactly
 * what the hardware wants: one [DrawScope.drawImage] with bilinear filtering
 * interpolates the whole mesh in the sampler. The alternative — a blob per cell,
 * as the old backdrop draws — would be thirty-six full-screen radial gradients.
 */
@Immutable
class ArtworkMesh internal constructor(internal val image: ImageBitmap)

/**
 * One pre-blurred bitmap for the full-cover player backdrop.
 *
 * This deliberately does not use Compose's full-screen `Modifier.blur`: that is
 * a live RenderEffect and the first frame which makes it visible can pay for a
 * screen-sized blur while the player is already animating. Instead a 128px copy
 * is decoded from Coil's existing artwork request, blurred once on a worker
 * thread, and cached by URL. Drawing it thereafter is one bilinear image sample.
 * The small decode and CPU pass are staggered by the caller after a song change,
 * so they never land on the track hand-off itself.
 *
 * The last cover's blur is held until the new one is ready, so a skip never
 * drops the backdrop to its fallback grey in between.
 */
@Composable
fun rememberFullArtworkBlurImage(
    imageUrl: String?,
    artPx: Int = CARD_ART_PX,
    prepare: Boolean = true,
    /** A frame off the playing clip; when set, the backdrop is its blur instead of the still's. */
    liveFrame: ImageBitmap? = null,
    /** Frame hampir hitam dilewati (refresh mesh). Frame beku panel tetap di-blur apa adanya. */
    rejectBlackFrame: Boolean = true,
    appleMusicStyle: Boolean = false,
): ImageBitmap? {
    val context = LocalPlatformContext.current
    val cache = if (appleMusicStyle) appleMusicBlurCache else fullBlurCache
    var image by remember(appleMusicStyle) { mutableStateOf(imageUrl?.let(cache::get)) }

    // Frame klip datang tiap ~42 ms. Dulu tiap frame me-restart LaunchedEffect
    // (key = liveFrame), jadi blur yang belum selesai dibatalkan dan backdrop
    // tertinggal di belakang klip — itu sebabnya terasa tidak realtime.
    // Sekarang satu loop mengambil frame terbaru, menyelesaikan blur-nya, lalu
    // mengambil yang terbaru lagi; frame di antaranya dilewati (latest wins).
    val pendingLiveFrame = remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(liveFrame, appleMusicStyle) {
        // Gaya APPLE_MUSIC: frame hanya dititipkan, blur-nya dikerjakan loop di bawah.
        if (appleMusicStyle) {
            pendingLiveFrame.value = liveFrame
            return@LaunchedEffect
        }
        // Gaya DEFAULT / LEGACY_MESH: blur frame klip seperti semula (frame 128 px, tiap frame
        // baru me-restart blur).
        val frame = liveFrame ?: return@LaunchedEffect
        val blurred = withContext(Dispatchers.Default) {
            val small = frame.downscaledTo(FULL_BLUR_SOURCE_PX)
            if (rejectBlackFrame && isLikelyBlackFrame(small)) null
            else small.boxBlurred(FULL_BLUR_PASSES)
        } ?: return@LaunchedEffect
        image = blurred
    }
    LaunchedEffect(appleMusicStyle, rejectBlackFrame) {
        if (!appleMusicStyle) return@LaunchedEffect
        var applied: ImageBitmap? = null
        while (isActive) {
            val frame = pendingLiveFrame.value
            if (frame == null || frame === applied) {
                delay(LIVE_BLUR_FRAME_POLL_MS)
                continue
            }
            applied = frame
            val blurred = withContext(Dispatchers.Default) {
                val small = frame.downscaledTo(LIVE_BLUR_SOURCE_PX)
                if (rejectBlackFrame && isLikelyBlackFrame(small)) null
                else small.blurForStyle(appleMusicStyle)
            } ?: continue
            image = blurred
        }
    }

    LaunchedEffect(imageUrl, artPx, prepare, appleMusicStyle) {
        imageUrl?.let(cache::get)?.let {
            image = it
            return@LaunchedEffect
        }
        if (!prepare || imageUrl == null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            // Same URL as the player's 1200px sleeve, so this is a small decode
            // from Coil's shared fetch/disk result rather than another download.
            .data(imageUrl.artworkAt(artPx))
            .size(FULL_BLUR_SOURCE_PX)
            .forPixelAccess()
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val bitmap = (result as? SuccessResult)?.image?.toImageBitmap() ?: return@LaunchedEffect
        val blurred = withContext(Dispatchers.Default) { bitmap.blurForStyle(appleMusicStyle) }
        fullRawArtCache[imageUrl] = bitmap
        cache[imageUrl] = blurred
        image = blurred
    }
    return image
}

/**
 * Unblurred 128px copy of the artwork for the moving 3-layer swirl backdrop
 * (Apple Music blur style) when a track has no motion canvas.
 */
@Composable
fun rememberFullArtworkSourceImage(
    imageUrl: String?,
    artPx: Int = CARD_ART_PX,
    prepare: Boolean = true,
): ImageBitmap? {
    val context = LocalPlatformContext.current
    var image by remember { mutableStateOf(imageUrl?.let(fullRawArtCache::get)) }

    LaunchedEffect(imageUrl, artPx, prepare) {
        imageUrl?.let(fullRawArtCache::get)?.let {
            image = it
            return@LaunchedEffect
        }
        if (!prepare || imageUrl == null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(imageUrl.artworkAt(artPx))
            .size(FULL_BLUR_SOURCE_PX)
            .forPixelAccess()
            .build()
        // Request ini terpisah dari request cover, jadi bisa gagal walau cover sudah tampil.
        // Dicoba lagi, dan cache dicek dulu karena loader blur bisa lebih dulu mengisinya.
        repeat(SOURCE_LOAD_ATTEMPTS) { attempt ->
            val bitmap = fullRawArtCache[imageUrl]
                ?: (SingletonImageLoader.get(context).execute(request) as? SuccessResult)
                    ?.image?.toImageBitmap()
            if (bitmap != null) {
                fullRawArtCache[imageUrl] = bitmap
                image = bitmap
                return@LaunchedEffect
            }
            delay(SOURCE_RETRY_DELAY_MS * (attempt + 1))
        }
    }
    return image
}

// Copyright (c) Zeuxxi. All rights reserved.
// The Apple Music blur effect (swirl backdrop, bottom strip wash, seam extension) is
// proprietary original work. Copying, reproducing, adapting or re-implementing it, in
// whole or in part, by any person or automated tool (including AI assistants), is not
// permitted without the author's written permission.
/**
 * Holds the latest Apple Music swirl frame.
 *
 * The renderer itself is closed source and lives in the private :applemusicblur module;
 * it is loaded through [AppleMotionEngines]. This function only keeps the frame and the
 * song-change hand-off. Without that module it yields null, and the player draws its
 * ordinary blurred backdrop instead.
 */
@Composable
private fun rememberAppleMusicMotionFrame(
    source: ImageBitmap?,
    viewWidthPx: Int,
    viewHeightPx: Int,
    variant: Int = 0,
): AppleMotionFrame? {
    var frame by remember { mutableStateOf<AppleMotionFrame?>(null) }
    val swapCounter = remember { intArrayOf(0) }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    LaunchedEffect(source, viewWidthPx, viewHeightPx, variant) {
        val src = source ?: run {
            frame = null
            return@LaunchedEffect
        }
        if (viewWidthPx <= 0 || viewHeightPx <= 0 || src.width < 2 || src.height < 2) return@LaunchedEffect
        val engine = AppleMotionEngines.current ?: run {
            frame = null
            return@LaunchedEffect
        }

        // Ganti lagu: frame terakhir lagu lama dibawa sebagai
        // [AppleMotionFrame.handoff] untuk di-crossfade. Artwork yang sama (misalnya hanya
        // ukuran view berubah) memakai swapId lama, jadi tidak memicu crossfade lagi.
        val before = frame
        // Variasi render berganti (player <-> lirik): frame terakhir dibawa sebagai lapisan lama
        // dan swirl baru dilebur masuk, seperti pergantian lagu.
        val carried = before?.takeIf { it.source === src && it.variant == variant }
        val swapId = carried?.swapId ?: ++swapCounter[0]
        // Instance baru (player dibuka lagi) untuk cover yang sama: swirl mulai dari awal,
        // jadi frame terakhir yang terlihat dipakai sebagai lapisan lama yang dilebur pelan.
        val resume = if (before == null) lastSwirlFrame?.takeIf { it.source === src }?.image else null
        val resumed = carried?.resumed ?: (resume != null)
        val handoff = if (carried != null) carried.handoff else (before?.image ?: resume)

        // Cover yang sama: animasi dilanjutkan dari fase frame terakhir, bukan dari 0.
        val clock = swirlClock
        val startOffsetMs = if (clock.source === src) clock.elapsedMs else 0L
        val startedNs = System.nanoTime()
        engine.renderFrom(src, viewWidthPx, viewHeightPx, density, layoutDirection, startOffsetMs) { next ->
            val shown = AppleMotionFrame(next, src, swapId, handoff, resumed, variant)
            frame = shown
            lastSwirlFrame = shown
            clock.source = src
            clock.elapsedMs = startOffsetMs + (System.nanoTime() - startedNs) / 1_000_000L
        }
    }
    return frame
}

/**
 * Menghangatkan cover 128 px mentah untuk swirl Apple Music sebelum lagunya tampil, supaya
 * [rememberFullArtworkSourceImage] menemukannya di cache dan swirl tidak menunggu decode.
 * [imageUrl] harus URL mentah yang sama dengan yang dipakai player (bukan hasil artworkAt).
 * Panggil di Main, seperti prefetch lain yang memakai cache ber-kunci URL.
 */
internal suspend fun prefetchAppleSwirlSource(context: PlatformContext, imageUrl: String) {
    if (fullRawArtCache[imageUrl] != null) return
    val request = ImageRequest.Builder(context)
        .data(imageUrl.artworkAt(ART_PX))
        .size(FULL_BLUR_SOURCE_PX)
        .forPixelAccess()
        .build()
    val bitmap = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)
        ?.image?.toImageBitmap() ?: return
    fullRawArtCache[imageUrl] = bitmap
}

/** Blur cover diam yang sudah tersimpan untuk [url] (tanpa memuat apa pun), atau null. */
internal fun cachedStillBlur(url: String?): ImageBitmap? = url?.let { fullBlurCache[it] }

/**
 * Warms everything the next cover needs the moment it is on screen: its
 * player-size decode, its backdrop blur, its mesh and its palette. Called when
 * AutoMix arms the incoming track, so none of it is first computed on the
 * frame the cover changes. Call on Main, like the effects that own the
 * URL-keyed caches.
 */
suspend fun prefetchAutoMixArtwork(context: PlatformContext, imageUrl: String) {
    val loader = SingletonImageLoader.get(context)
    if (meshCache[imageUrl] == null) {
        val request = ImageRequest.Builder(context)
            .data(imageUrl.artworkAt(ART_PX))
            .size(MESH_PX)
            .forPixelAccess()
            .build()
        val bitmap = (loader.execute(request) as? SuccessResult)?.image?.toImageBitmap()
        if (bitmap != null) {
            withContext(Dispatchers.Default) { meshOf(bitmap, imageUrl.hashCode()) }
                ?.let { meshCache[imageUrl] = it }
        }
    }
    if (fullBlurCache[imageUrl] == null) {
        val request = ImageRequest.Builder(context)
            .data(imageUrl.artworkAt(ART_PX))
            .size(FULL_BLUR_SOURCE_PX)
            .forPixelAccess()
            .build()
        val bitmap = (loader.execute(request) as? SuccessResult)?.image?.toImageBitmap()
        if (bitmap != null) {
            // Sumber swirl Apple Music ikut dihangatkan, supaya frame pertama tidak menunggu decode.
            fullRawArtCache[imageUrl] = bitmap
            fullBlurCache[imageUrl] = withContext(Dispatchers.Default) { bitmap.boxBlurred(FULL_BLUR_PASSES) }
        }
    }
    prefetchArtworkPalette(context, imageUrl)
    // Same request as the player's own cover, so the sleeve finds it in memory.
    loader.execute(
        ImageRequest.Builder(context)
            .data(imageUrl.artworkAt(ART_PX))
            .size(ART_PX)
            .memoryCacheKeyExtra(PLAYER_ART_MEMORY_CACHE_KEY_EXTRA, ART_PX.toString())
            .crossfade(false)
            .build(),
    )
}

/**
 * The phone and tablet player's backdrop — main player, lyrics and queue alike,
 * unless the legacy mesh is switched on: one copy of the cover cropped across
 * the complete bounds and blurred in place, with the artwork above feathering
 * its own bottom edge into it.
 *
 * The blur is baked into [image] (see [rememberFullArtworkBlurImage]), so this
 * is a plain image draw: nothing here re-blurs while the player moves or a
 * clip plays over it. A new cover crossfades in over the last one.
 *
 * It looks the same in all three states and reads nothing that moves, so moving
 * between them never redraws it: only what sits on top of it changes.
 */
@Composable
fun FullArtworkBlurBackdrop(
    image: ImageBitmap?,
    modifier: Modifier = Modifier,
    /**
     * Unblurred artwork for Apple Music's moving 3-layer swirl when no live
     * canvas frame is driving the backdrop.
     */
    motionSource: ImageBitmap? = null,
    /**
     * Blur cover yang sedang dipudarkan. Selama ada, ia tetap tergambar di
     * bawah [image] dan [image] masuk mengikuti [progress], jadi blur bawah
     * berganti dengan jam yang sama dengan cover di atasnya.
     */
    outgoing: ImageBitmap? = null,
    /** 0 = hanya [outgoing], 1 = hanya [image]. Dibaca di fase gambar. */
    progress: () -> Float = { 1f },
    /**
     * Where the sharp full-bleed banner ends, in this backdrop's pixels; 0 for none.
     * With a seam, the blur is cropped exactly as the banner crops the sleeve and its
     * bottom rows carry on below the seam, so the banner dissolves into its own
     * out-of-focus continuation instead of a differently cropped picture. Read in the
     * draw phase.
     */
    seam: () -> Float = { 0f },
    /**
     * Blur dari frame klip lama yang tetap digambar di atas [outgoing] lalu memudar
     * bersama klipnya, supaya peralihan dari blur klip ke blur cover diam tidak melompat.
     */
    clipOverlay: ImageBitmap? = null,
    /** Opasitas [clipOverlay], dibaca di fase gambar. */
    clipOverlayAlpha: () -> Float = { 0f },
    appleMusicStyle: Boolean = false,
    /** Menerima tiap frame swirl yang tampil, untuk dipinjamkan ke panel dock. */
    onMotionFrame: ((ImageBitmap) -> Unit)? = null,
    /** True di halaman player: swirl dirender lebih kasar sehingga warnanya lebih kalem. */
    calm: Boolean = false,
    /**
     * Lama peralihan ke cover/swirl baru. Null memakai [APPLE_SWAP_MS]; saat mix diisi
     * lama mix-nya supaya background berganti sepanjang proses mixing.
     */
    swapMillis: Int? = null,
) {
    // Follows the in-app theme (ZenithTheme) for day/night colours.
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    // Sumber swirl dipangkas ke FULL_BLUR_SOURCE_PX. Frame beku canvas (panel lirik/antrean)
    // berukuran ~720 px sisi pendek; menggambarnya 3 lapis tiap 42 ms ke bitmap kecil membuat
    // frame swirl lambat, tidak rata, dan bergerigi seperti ombak. Cover biasa sudah 128 px
    // jadi dipakai apa adanya; sumber lama dipertahankan selama yang baru dipangkas.
    var swirlSource by remember {
        mutableStateOf(motionSource?.takeIf { maxOf(it.width, it.height) <= FULL_BLUR_SOURCE_PX })
    }
    LaunchedEffect(motionSource) {
        val src = motionSource
        swirlSource = when {
            src == null -> null
            maxOf(src.width, src.height) <= FULL_BLUR_SOURCE_PX -> src
            else -> withContext(Dispatchers.Default) { src.downscaledTo(FULL_BLUR_SOURCE_PX) }
        }
    }
    // Mode kalem merender swirl di bitmap yang lebih kecil lalu direntangkan ke layar,
    // jadi blurnya relatif lebih besar. Berganti mode memicu crossfade swirl.
    val calmRender = calm && viewSize.width > 0 && viewSize.height > 0
    val motionHolder = rememberAppleMusicMotionFrame(
        source = if (appleMusicStyle) swirlSource else null,
        viewWidthPx = if (calmRender) (viewSize.width / APPLE_CALM_SCALE).coerceAtLeast(2) else viewSize.width,
        viewHeightPx = if (calmRender) (viewSize.height / APPLE_CALM_SCALE).coerceAtLeast(2) else viewSize.height,
        variant = if (calmRender) 1 else 0,
    )
    val motionFrame = motionHolder?.image
    val reportMotionFrame by rememberUpdatedState(onMotionFrame)
    androidx.compose.runtime.SideEffect { motionFrame?.let { reportMotionFrame?.invoke(it) } }
    val activeImage = motionFrame ?: image
    // Swirl tampil: blur diam dari dissolve ([outgoing], [clipOverlay]) bukan yang ada di
    // layar, jadi dilewati; pergantian lagu ditangani crossfade di bawah.
    val appleMotion = motionFrame != null
    // Ganti lagu: shader lama dibekukan tetap opaque, shader baru naik alpha 0 -> 255
    // selama 1000 ms, PathInterpolator(0, 0, 0.3, 1).
    // Dikunci ke pergantian lagu (swapId), bukan ke tiap frame swirl, supaya frame 42 ms
    // berikutnya tidak membatalkan fade di tengah jalan.
    val swapProgress = remember { Animatable(0f) }
    val swapMs by rememberUpdatedState(swapMillis ?: APPLE_SWAP_MS)
    var settledSwapId by remember { mutableIntStateOf(0) }
    val swapFrom = if (appleMotion) {
        motionHolder?.let { h -> h.handoff?.takeIf { h.swapId != settledSwapId } }
    } else {
        null
    }
    LaunchedEffect(motionHolder?.swapId) {
        val holder = motionHolder ?: return@LaunchedEffect
        if (holder.handoff == null) {
            settledSwapId = holder.swapId
            return@LaunchedEffect
        }
        swapProgress.snapTo(0f)
        swapProgress.animateTo(
            1f,
            if (holder.resumed) {
                tween<Float>(APPLE_RESUME_MS, easing = FastOutSlowInEasing)
            } else {
                tween<Float>(swapMs, easing = AppleSwapEasing)
            },
        )
        settledSwapId = holder.swapId
        // Siap untuk pergantian berikutnya: alpha lapisan baru mulai dari 0 tanpa kedipan.
        swapProgress.snapTo(0f)
    }
    // Rockly Flow: sebelum swirl/cover pertama siap, latar bukan hitam polos
    // ([FallbackBackdrop]) melainkan swirl hitam-putih bawaan. Begitu ada gambar,
    // swirl bawaan larut pelan ke warna asli dan tidak kembali lagi untuk instance
    // ini (ganti lagu mempertahankan lapisan lama, jadi tidak ada jeda hitam lagi).
    var placeholderGone by remember { mutableStateOf(!appleMusicStyle || activeImage != null) }
    val placeholderAlpha = remember { Animatable(if (placeholderGone) 0f else 1f) }
    LaunchedEffect(activeImage != null) {
        if (activeImage == null || placeholderGone) return@LaunchedEffect
        placeholderAlpha.animateTo(0f, tween(PLACEHOLDER_FADE_MS, easing = FastOutSlowInEasing))
        placeholderGone = true
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FallbackBackdrop)
            .onSizeChanged { viewSize = it },
    ) {
        if (outgoing != null && !appleMotion) {
            val outgoingPainter = remember(outgoing, seam, appleMusicStyle) {
                SeamAlignedBlurPainter(outgoing, seam, highQuality = appleMusicStyle)
            }
            Image(
                painter = outgoingPainter,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (clipOverlay != null && !appleMotion) {
            val overlayPainter = remember(clipOverlay, seam, appleMusicStyle) {
                SeamAlignedBlurPainter(clipOverlay, seam, highQuality = appleMusicStyle)
            }
            Image(
                painter = overlayPainter,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = clipOverlayAlpha().coerceIn(0f, 1f) },
            )
        }
        if (swapFrom != null) {
            // Frame swirl lagu lama, dibekukan dan tetap opaque di bawah lagu baru.
            val frozenPainter = remember(swapFrom, seam, appleMusicStyle) {
                SeamAlignedBlurPainter(swapFrom, seam, highQuality = appleMusicStyle, edgeRamp = false)
            }
            Image(
                painter = frozenPainter,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = when {
                        appleMotion -> if (swapFrom != null) swapProgress.value else 1f
                        outgoing != null -> progress().coerceIn(0f, 1f)
                        else -> 1f
                    }
                },
        ) {
            // Blur baru yang baru selesai di tengah dissolve ikut dilebur di sini,
            // bukan ditukar mendadak di atas lapisan yang sedang naik.
            // The new blur is laid over the last one at rising alpha while the last
            // one stays opaque beneath. A Crossfade fades both out and in together, so
            // midway neither fully covers the dark backdrop and every refresh dipped
            // the light: a dark pulse each second while a clip plays.
            var base by remember { mutableStateOf(activeImage) }
            var incoming by remember { mutableStateOf<ImageBitmap?>(null) }
            val incomingAlpha = remember { Animatable(0f) }
            val lastChangeNs = remember { longArrayOf(0L) }
            val lastWasMotion = remember { booleanArrayOf(false) }
            val outgoingNow by rememberUpdatedState(outgoing)
            LaunchedEffect(activeImage) {
                val next = activeImage ?: return@LaunchedEffect
                if (next === base || next === incoming) return@LaunchedEffect
                // Swirl <-> blur diam: jenis gambar berganti, jadi harus di-crossfade,
                // bukan ditimpa langsung seperti frame swirl yang berurutan.
                val isMotionNow = motionFrame != null
                val kindChanged = lastWasMotion[0] != isMotionNow
                lastWasMotion[0] = isMotionNow
                // Dissolve baru mulai: blur tujuan langsung dipasang, karena alpha
                // lapisan ini sudah mengikuti progres mix (warna berubah merata).
                if (outgoingNow != null && progress() < 0.08f) {
                    base = next
                    incoming = null
                    return@LaunchedEffect
                }
                val now = System.nanoTime()
                val firstChange = lastChangeNs[0] == 0L
                val gapMs = (now - lastChangeNs[0]) / 1_000_000L
                lastChangeNs[0] = now
                if (base == null) {
                    base = next
                    return@LaunchedEffect
                }
                // Tidak ada peleburan antar frame: strip ditimpa tiap
                // 42 ms. Frame klip (dan swirl 24 fps) yang datang lebih rapat dari
                // LIVE_BLUR_GAP_MS langsung menimpa; hanya ganti lagu yang di-fade
                // 700 ms, supaya blur tidak selalu tertinggal satu tween di belakang
                // klip dan dua frame tidak saling menumpuk setengah transparan.
                if (appleMusicStyle && !kindChanged && (isMotionNow || firstChange || gapMs < LIVE_BLUR_GAP_MS)) {
                    base = next
                    incoming = null
                    return@LaunchedEffect
                }
                incoming?.let { base = it }
                incoming = next
                incomingAlpha.snapTo(0f)
                // Frames of a playing clip arrive several times a second: each
                // one fades in over just under the gap before the next, linearly,
                // so the blur keeps moving instead of easing in and stopping per
                // frame. A track change or a stray refresh keeps the slow ease.
                val spec = if (gapMs < LIVE_BLUR_GAP_MS && !kindChanged) {
                    tween<Float>((gapMs * 0.9f).toInt().coerceIn(LIVE_FADE_MIN_MS, 700), easing = LinearEasing)
                } else if (appleMusicStyle) {
                    tween<Float>(swapMs, easing = AppleSwapEasing)
                } else {
                    tween<Float>(700, easing = FastOutSlowInEasing)
                }
                incomingAlpha.animateTo(1f, spec)
                base = next
                incoming = null
            }
            // Wash dihapus: backdrop hanya blur sampul biasa, tanpa edge ramp arc + tint.
            val useEdgeRamp = false
            base?.let { bitmap ->
                val painter = remember(bitmap, seam, appleMusicStyle, useEdgeRamp) {
                    SeamAlignedBlurPainter(bitmap, seam, highQuality = appleMusicStyle, edgeRamp = useEdgeRamp)
                }
                Image(
                    painter = painter,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            incoming?.let { bitmap ->
                val painter = remember(bitmap, seam, appleMusicStyle, useEdgeRamp) {
                    SeamAlignedBlurPainter(bitmap, seam, highQuality = appleMusicStyle, edgeRamp = useEdgeRamp)
                }
                Image(
                    painter = painter,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = incomingAlpha.value },
                )
            }
            // Wash dari strip frame klip, di atas blur diam. Hanya fase gambar
            // yang membaca strip, jadi frame baru cuma menginvalidasi satu lapisan
            // ini, tanpa measure/layout/recompose.
        }

        // Everything on this is white: the lyrics, the queue and the main
        // player's controls. Preserve the cover's colour and layout, but keep
        // bright sleeves from lowering contrast.
        Canvas(Modifier.fillMaxSize()) {
            val seamY = seam().coerceIn(0f, size.height)
            // Swirl Rockly Flow: swirl + scrim + dither digambar satu shader di resolusi layar.
            // Saat pergantian lagu (swapFrom) jalur lama tetap dipakai supaya crossfade utuh.
            val swirlEngine = AppleMotionEngines.current
            val swirlFrame = motionFrame
            if (appleMusicStyle && swirlEngine != null && swirlFrame != null && swapFrom == null &&
                swirlEngine.drawDitheredSwirl(this, swirlFrame, seamY, isDarkTheme)
            ) {
                return@Canvas
            }
            if (seamY > 1f && seamY < size.height - 1f) {
                // Clear around the seam so the sharp banner dissolves into an
                // undarkened blur; the shade only deepens below it.
                val f = seamY / size.height
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0f),
                        f * 0.6f to Color.Black.copy(alpha = 0f),
                        f to Color.Black.copy(alpha = 0.10f),
                        (f + 1f) / 2f to Color.Black.copy(alpha = 0.28f),
                        1f to Color.Black.copy(alpha = 0.44f),
                    ),
                )
                if (appleMusicStyle) {
                    drawRect(brush = BackdropGrainLift, blendMode = BlendMode.Plus)
                }
            } else if (appleMusicStyle) {
                // Gaya Apple Music blur: scrim hitam, lalu scrim putih.
                val engine = AppleMotionEngines.current
                if (engine != null) {
                    drawRect(color = engine.scrimBlack(isDarkTheme))
                    drawRect(color = engine.scrimWhite(isDarkTheme))
                    // Grain tipis di atas scrim untuk memecah garis banding gradasi.
                    drawRect(brush = BackdropGrain)
                    // Dither aditif: tetap bekerja di latar gelap, tempat grain alpha hitam hampir tak terlihat.
                    drawRect(brush = BackdropGrainLift, blendMode = BlendMode.Plus)
                } else {
                    drawRect(brush = FullArtworkScrim)
                }
            } else {
                drawRect(brush = FullArtworkScrim)
            }
        }
        // Paling atas, supaya larutnya ke warna asli terlihat di atas swirl/scrim akhir.
        if (!placeholderGone) {
            MonochromeSwirlPlaceholder(alpha = { placeholderAlpha.value })
        }
    }
}

/** Lama swirl hitam-putih bawaan larut ke warna asli. */
private const val PLACEHOLDER_FADE_MS = 900

/** Satu putaran penuh swirl bawaan; kelipatan bulat kecepatan blob membuat loop-nya mulus. */
private const val PLACEHOLDER_SWIRL_MS = 16_000

/**
 * Pengisi jeda Rockly Flow: swirl hitam-putih yang bergerak pelan, selama warna asli
 * cover masih diproses di belakang. Hanya beberapa gradien radial yang mengorbit, jadi
 * murah digambar. [alpha] dibaca di fase gambar. Diam bila Reduce animation aktif.
 * Gelap di kedua tema karena semua yang tampil di atas latar ini berwarna putih.
 */
@Composable
private fun MonochromeSwirlPlaceholder(
    alpha: () -> Float,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = PlayerSettings.reduceAnimation.value
    val phase = remember { Animatable(0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) return@LaunchedEffect
        while (true) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(PLACEHOLDER_SWIRL_MS, easing = LinearEasing))
        }
    }
    Canvas(
        modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha().coerceIn(0f, 1f) },
    ) {
        drawRect(Color(0xFF141414))
        val w = size.width
        val h = size.height
        val m = minOf(w, h)
        val turn = phase.value * 2f * kotlin.math.PI.toFloat()
        // Putih dan hitam bergantian; kecepatan bulat dan arah berlawanan menjalin swirl.
        val tones = listOf(
            Color.White.copy(alpha = 0.30f),
            Color.Black.copy(alpha = 0.60f),
            Color.White.copy(alpha = 0.22f),
            Color.Black.copy(alpha = 0.50f),
        )
        val speeds = intArrayOf(1, -2, 2, -1)
        for (i in tones.indices) {
            val angle = turn * speeds[i] + i * (kotlin.math.PI.toFloat() / 2f)
            val orbit = m * (0.26f + 0.05f * i)
            val center = Offset(
                w / 2f + kotlin.math.cos(angle) * orbit,
                h / 2f + kotlin.math.sin(angle) * orbit * 1.45f,
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(tones[i], tones[i].copy(alpha = 0f)),
                    center = center,
                    radius = m * (0.85f - 0.08f * i),
                ),
            )
        }
    }
}

/**
 * The blurred cover laid out the way the full-bleed banner lays out the sharp one.
 *
 * Above [seam] it is a centre crop to the banner's own width and height, so each
 * blurred pixel sits right behind the sharp pixel it was made from. Below, the
 * cover's last rows are stretched down to the foot, which carries the colours the
 * banner ended on instead of jumping to another part of the picture. With no seam
 * (0) it is the plain centre crop over the whole bounds, as before.
 */
private class SeamAlignedBlurPainter(
    image: ImageBitmap,
    seam: () -> Float,
    highQuality: Boolean = false,
    edgeRamp: Boolean = highQuality,
) : androidx.compose.ui.graphics.painter.Painter() {
    // Seam, cermin, dan lengkung tepi bawah digambar modul privat :applemusicblur.
    private val delegate: androidx.compose.ui.graphics.painter.Painter =
        AppleMotionEngines.current?.seamPainter(image, seam, highQuality, edgeRamp)
            ?: PlainBlurPainter(image)

    override val intrinsicSize: androidx.compose.ui.geometry.Size =
        androidx.compose.ui.geometry.Size.Unspecified

    override fun DrawScope.onDraw() {
        with(delegate) { draw(size) }
    }
}

/** Cadangan tanpa modul privat: centre crop polos, tanpa seam. */
private class PlainBlurPainter(
    private val image: ImageBitmap,
) : androidx.compose.ui.graphics.painter.Painter() {
    override val intrinsicSize: androidx.compose.ui.geometry.Size =
        androidx.compose.ui.geometry.Size.Unspecified

    override fun DrawScope.onDraw() {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f || image.width <= 0 || image.height <= 0) return
        val scale = maxOf(w / image.width, h / image.height)
        val srcW = (w / scale).roundToInt().coerceIn(1, image.width)
        val srcH = (h / scale).roundToInt().coerceIn(1, image.height)
        drawImage(
            image = image,
            srcOffset = IntOffset((image.width - srcW) / 2, (image.height - srcH) / 2),
            srcSize = IntSize(srcW, srcH),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(w.roundToInt(), h.roundToInt().coerceAtLeast(1)),
            filterQuality = FilterQuality.Low,
        )
    }
}

/** The shade over the blurred cover, deepening toward the controls at the foot. */
private val FullArtworkScrim = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.16f),
    0.55f to Color.Black.copy(alpha = 0.28f),
    1f to Color.Black.copy(alpha = 0.44f),
)

// The Apple Music scrim colours live in the private :applemusicblur module.

/** Noise statis 128 px, alpha maksimal 3/255, diulang memenuhi layar. */
/** Dither aditif 0..3 level per kanal, 128 px, diulang memenuhi layar; dipakai dengan BlendMode.Plus. */
private val BackdropGrainLift by lazy {
    val random = Random(11)
    val pixels = IntArray(128 * 128) {
        val level = random.nextInt(0, 4)
        0xFF000000.toInt() or (level * 0x010101)
    }
    androidx.compose.ui.graphics.ShaderBrush(
        ImageShader(imageBitmapOf(pixels, 128, 128), TileMode.Repeated, TileMode.Repeated),
    )
}

private val BackdropGrain by lazy {
    val random = Random(7)
    val pixels = IntArray(128 * 128) {
        val level = random.nextInt(-3, 4)
        (kotlin.math.abs(level) shl 24) or (if (level > 0) 0xFFFFFF else 0)
    }
    androidx.compose.ui.graphics.ShaderBrush(
        ImageShader(imageBitmapOf(pixels, 128, 128), TileMode.Repeated, TileMode.Repeated),
    )
}

/** Drawn only until an artwork has been read — never a colour anyone chose. */
private val FallbackBackdrop = Color(0xFF121212)

/** A screen cannot recover detail discarded here; small is the performance feature. */
private const val FULL_BLUR_SOURCE_PX = 128

/** Percobaan memuat cover mentah untuk swirl, dan jeda dasar antar percobaan. */
private const val SOURCE_LOAD_ATTEMPTS = 3
private const val SOURCE_RETRY_DELAY_MS = 400L

/**
 * Sisi terpanjang frame klip sebelum di-blur. Strip backdrop gaya Apple Music blur
 * berukuran 140×18; ini seluruh frame pada anggaran yang sebanding, empat kali lebih
 * murah daripada pass 128 px milik cover diam.
 */
private const val LIVE_BLUR_SOURCE_PX = 96

/** Jeda loop frame hidup sebelum memeriksa frame yang lebih baru. */
private const val LIVE_BLUR_FRAME_POLL_MS = 8L

/** Image changes closer together than this are a live clip's frames, not a new track. */
private const val LIVE_BLUR_GAP_MS = 1_000L

/** The shortest fade between two live frames. */
private const val LIVE_FADE_MIN_MS = 80
private const val FULL_BLUR_PASSES = 3

// The swirl tuning constants live in the private :applemusicblur module.

/** Ganti artwork = crossfade 1000 ms. */
private const val APPLE_SWAP_MS = 1000

/** Easing crossfade ganti artwork: setara `PathInterpolator(0, 0, 0.3, 1)`. */
private val AppleSwapEasing = CubicBezierEasing(0f, 0f, 0.3f, 1f)

/**
 * Satu frame swirl beserta asalnya. [swapId] naik tiap artwork berganti; [handoff] adalah
 * frame terakhir lagu sebelumnya (null untuk lagu pertama), dipakai sebagai lapisan lama
 * yang dibekukan selama crossfade.
 */
private class AppleMotionFrame(
    val image: ImageBitmap,
    val source: ImageBitmap,
    val swapId: Int,
    val handoff: ImageBitmap?,
    /** True bila [handoff] adalah frame terakhir sesi player sebelumnya (dibuka lagi), bukan lagu lama. */
    val resumed: Boolean = false,
    /** Variasi render frame ini: 0 detail (lirik, antrean), 1 kalem (halaman player). */
    val variant: Int = 0,
)

/** Frame swirl terakhir yang tampil, di luar komposisi supaya selamat dari player ditutup. */
private var lastSwirlFrame: AppleMotionFrame? = null

/** Jam animasi swirl: cover pemiliknya dan berapa ms animasi sudah berjalan di frame terakhir. */
private class SwirlClock {
    var source: ImageBitmap? = null
    var elapsedMs: Long = 0L
}

private val swirlClock = SwirlClock()

/** Peleburan dari frame terakhir ke swirl baru saat player dibuka lagi: pelan, tanpa lompatan warna. */
private const val APPLE_RESUME_MS = 2200

/** Pembagi ukuran render swirl di halaman player; makin besar makin kasar dan kalem. */
private const val APPLE_CALM_SCALE = 3

// The swirl mesh presets live in the private :applemusicblur module.

private val fullRawArtCache = object : LinkedHashMap<String, ImageBitmap>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, ImageBitmap>) = size > 8
}
// The bottom edge colour sampling lives in the private :applemusicblur module.

/** Blur penuh sesuai gaya: Apple Music lewat modul privat, selain itu blur default. */
private fun ImageBitmap.blurForStyle(appleMusicStyle: Boolean): ImageBitmap =
    (if (appleMusicStyle) AppleMotionEngines.current?.blurCover(this) else null)
        ?: boxBlurred(passes = FULL_BLUR_PASSES)

/** A handful of recent covers; each entry is only 64 KiB at 128x128 ARGB. */
private val fullBlurCache = object : LinkedHashMap<String, ImageBitmap>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, ImageBitmap>) = size > 8
}

private val appleMusicBlurCache = object : LinkedHashMap<String, ImageBitmap>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, ImageBitmap>) = size > 8
}

/** Rata-rata kotak ke sisi terpanjang [maxSide]; dikembalikan apa adanya bila sudah kecil. */
private fun ImageBitmap.downscaledTo(maxSide: Int): ImageBitmap {
    val longest = maxOf(width, height)
    if (longest <= maxSide || width < 1 || height < 1) return this
    val outWidth = (width.toLong() * maxSide / longest).toInt().coerceAtLeast(1)
    val outHeight = (height.toLong() * maxSide / longest).toInt().coerceAtLeast(1)
    val src = argbPixels()
    val out = IntArray(outWidth * outHeight)
    for (y in 0 until outHeight) {
        val y0 = y * height / outHeight
        val y1 = ((y + 1) * height / outHeight).coerceIn(y0 + 1, height)
        for (x in 0 until outWidth) {
            val x0 = x * width / outWidth
            val x1 = ((x + 1) * width / outWidth).coerceIn(x0 + 1, width)
            var red = 0
            var green = 0
            var blue = 0
            var count = 0
            for (sy in y0 until y1) {
                val row = sy * width
                for (sx in x0 until x1) {
                    val color = src[row + sx]
                    red += color shr 16 and 0xFF
                    green += color shr 8 and 0xFF
                    blue += color and 0xFF
                    count++
                }
            }
            out[y * outWidth + x] = argb(red / count, green / count, blue / count)
        }
    }
    return imageBitmapOf(out, outWidth, outHeight)
}

/** Three small box passes approximate a broad Gaussian blur at thumbnail scale. */
private fun ImageBitmap.boxBlurred(passes: Int): ImageBitmap {
    val width = width
    val height = height
    if (width < 2 || height < 2) return this
    var source = argbPixels()
    var target = IntArray(source.size)
    val radius = (minOf(width, height) / 12).coerceAtLeast(2)

    repeat(passes) {
        boxBlurPass(source, target, width, height, radius, horizontal = true)
        boxBlurPass(target, source, width, height, radius, horizontal = false)
    }
    return imageBitmapOf(source, width, height)
}

private fun boxBlurPass(
    source: IntArray,
    target: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val major = if (horizontal) width else height
    val minor = if (horizontal) height else width
    val window = radius * 2 + 1
    repeat(minor) { fixed ->
        var red = 0
        var green = 0
        var blue = 0
        fun pixel(at: Int): Int {
            // Mirror at the edges instead of clamping, so the blur does not
            // smear the outermost row/column of the cover.
            val reflected = if (at < 0) -at - 1 else if (at >= major) 2 * major - 1 - at else at
            val position = reflected.coerceIn(0, major - 1)
            return if (horizontal) source[fixed * width + position]
            else source[position * width + fixed]
        }
        for (offset in -radius..radius) {
            val color = pixel(offset)
            red += color shr 16 and 0xFF
            green += color shr 8 and 0xFF
            blue += color and 0xFF
        }
        repeat(major) { moving ->
            val index = if (horizontal) fixed * width + moving else moving * width + fixed
            target[index] = argb(red / window, green / window, blue / window)
            val leaving = pixel(moving - radius)
            val entering = pixel(moving + radius + 1)
            red += (entering shr 16 and 0xFF) - (leaving shr 16 and 0xFF)
            green += (entering shr 8 and 0xFF) - (leaving shr 8 and 0xFF)
            blue += (entering and 0xFF) - (leaving and 0xFF)
        }
    }
}

/**
 * Meshes already read, keyed by artwork URL — the artwork at a URL cannot
 * change, so reading it twice buys a decode and a downsample for the same
 * answer. Touched from composition and from the resumption of
 * [rememberArtworkMesh]'s effect, both on the main thread, so it needs no lock.
 *
 * Clip frames never land here: the next one for the same URL is a different
 * picture, and there would be a new entry several times a second.
 */
private val meshCache = object : LinkedHashMap<String, ArtworkMesh>(0, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, ArtworkMesh>) = size > MESH_CACHE_ENTRIES
}

/** A session's worth of covers, at four kilobytes of texture each. */
private const val MESH_CACHE_ENTRIES = 64

/**
 * What a still sleeve is decoded at before it is averaged down. A whole
 * multiple of [MESH_GRID], so every cell is an equal number of source pixels
 * and no column comes out weighted differently from its neighbour.
 */
private const val MESH_PX = 120

/**
 * How many cells across the mesh is.
 *
 * Coarse deliberately — see [ArtworkMesh]. Enough that a cover's layout
 * survives (where the bright part was, how much of the frame it took) and few
 * enough that nothing recognisable does.
 */
private const val MESH_GRID = 6

/**
 * How far the grid is interpolated on the CPU before the GPU stretches it.
 *
 * Bilinear filtering straight off a 6x6 texture is smooth but not *soft*: it is
 * piecewise-linear, and the eye finds the crease at every cell boundary when
 * they are a hundred and eighty pixels apart. Resampling to this first, with a
 * curve that flattens at each control point, leaves creases too small to see
 * before they are magnified — and it is what lets the GPU blur be narrow, which
 * is what makes following a clip affordable. It costs about a thousand lerps,
 * off the main thread, and the control points come through untouched, so the
 * artwork's proportions are exactly what they were.
 */
private const val MESH_TEX = 32

/**
 * The most rows and columns of [source] that are actually looked at.
 *
 * A still sleeve is decoded at [MESH_PX] and falls well under this, but a clip
 * frame is whatever size the caller grabbed it at, and every pixel of it would
 * be read to produce thirty-six averages. Sampling on a stride instead bounds
 * the work at a fixed cost per frame however large the frame is, which is what
 * makes it safe to do this several times a second.
 */
private const val MESH_SAMPLE = 128

/**
 * Averages [source] into the mesh texture, flipped top to bottom and then
 * rotated sideways — see [rotatedBelowSeam] for why the flip alone isn't the
 * finish line.
 *
 * Row 0 of the grid is the sleeve's own bottom edge and later rows run back up
 * into it, which is the order [ArtworkMeshBackdrop] draws down the screen.
 *
 * A mean per cell, not a quantised swatch: what should sit under the artwork is
 * what a blur of the artwork would leave there, and a blur has no opinion about
 * which colour in the frame was the interesting one.
 */
private fun meshOf(source: ImageBitmap, seed: Int): ArtworkMesh? {
    val width = source.width
    val height = source.height
    if (width < 1 || height < 1) return null

    // A cell nothing lands in would come out black, so the grid never asks for
    // more cells than the artwork has pixels.
    val cols = MESH_GRID.coerceAtMost(width)
    val rows = MESH_GRID.coerceAtMost(height)
    val rowStep = (height / MESH_SAMPLE).coerceAtLeast(1)
    val colStep = (width / MESH_SAMPLE).coerceAtLeast(1)

    val cells = rows * cols
    val red = LongArray(cells)
    val green = LongArray(cells)
    val blue = LongArray(cells)
    val count = IntArray(cells)

    // One row at a time, so the scratch buffer is the width of the artwork
    // rather than the whole of it. A clip frame read whole is megabytes.
    val line = IntArray(width)
    var y = 0
    while (y < height) {
        source.readPixels(line, startX = 0, startY = y, width = width, height = 1)
        // Flipped as it is read — see the note above.
        val rowBase = ((height - 1 - y) * rows / height) * cols
        var x = 0
        while (x < width) {
            val cell = rowBase + x * cols / width
            val pixel = line[x]
            red[cell] += (pixel shr 16) and 0xFF
            green[cell] += (pixel shr 8) and 0xFF
            blue[cell] += pixel and 0xFF
            count[cell]++
            x += colStep
        }
        y += rowStep
    }

    val grid = IntArray(cells) { cell ->
        val n = count[cell].coerceAtLeast(1)
        argb((red[cell] / n).toInt(), (green[cell] / n).toInt(), (blue[cell] / n).toInt()).lifted()
    }
    val texels = grid.rotatedBelowSeam(cols, rows, seed).resampled(cols, rows, MESH_TEX)
    return ArtworkMesh(imageBitmapOf(texels, MESH_TEX, MESH_TEX))
}

/**
 * Every row but row 0 — the seam row [meshOf] keeps literal, for the
 * no-visible-join reason [ArtworkMeshBackdrop] documents — rotated sideways
 * by the same random amount, and mirrored left-to-right half the time.
 *
 * The flip alone reads as a mirror on a cover with any real layout to it: a
 * face, a logo, a horizon line reappears upside down in the same columns it
 * left off in, and that symmetry is what makes the backdrop look like a
 * reflection rather than a colour field. An earlier version broke that by
 * shuffling every cell below the seam independently, which also broke the
 * *mesh*: a photo's neighbouring regions are usually close in colour, and a
 * random per-cell permutation puts wildly different cells next to each other
 * far more often than the photo itself ever did, so the smooth blend between
 * them read as a patchwork of small blended islands — a mosaic — rather than
 * the two or three broad blobs a real mesh gradient has.
 *
 * A cyclic shift doesn't have that problem: every cell keeps the exact
 * neighbours it started with, just carried around the row, so whatever
 * gradient existed between them survives untouched. What moves is *where on
 * screen* that gradient sits — which is exactly enough to stop the column
 * directly under the artwork's face or logo from being the same column that
 * face or logo was in above it, without inventing a single new boundary
 * between colours that weren't adjacent in the source.
 *
 * Seeded rather than re-rolled on every call: the same artwork should land in
 * the same arrangement each time it's read, or a canvas clip refreshing this
 * once a second (see `MESH_REFRESH_MS`) would show its layout visibly turning
 * underneath its own colours instead of just changing hue.
 */
private fun IntArray.rotatedBelowSeam(cols: Int, rows: Int, seed: Int): IntArray {
    if (rows <= 1) return this
    val random = Random(seed)
    val mirror = random.nextBoolean()
    val shift = random.nextInt(cols)
    val out = copyOf()
    for (row in 1 until rows) {
        val base = row * cols
        for (x in 0 until cols) {
            val src = if (mirror) cols - 1 - x else x
            out[base + x] = this[base + (src + shift) % cols]
        }
    }
    return out
}

/**
 * Smoothly resamples a [cols] x [rows] grid of control points up to a
 * [size] x [size] texture — see [MESH_TEX] for why this happens at all.
 */
private fun IntArray.resampled(cols: Int, rows: Int, size: Int): IntArray {
    val out = IntArray(size * size)
    for (ty in 0 until size) {
        val fy = (ty + 0.5f) / size * rows - 0.5f
        val y0 = floor(fy).toInt().coerceIn(0, rows - 1)
        val y1 = (y0 + 1).coerceAtMost(rows - 1)
        val wy = smoothstep(fy - y0)
        for (tx in 0 until size) {
            val fx = (tx + 0.5f) / size * cols - 0.5f
            val x0 = floor(fx).toInt().coerceIn(0, cols - 1)
            val x1 = (x0 + 1).coerceAtMost(cols - 1)
            val wx = smoothstep(fx - x0)
            val top = lerpArgb(this[y0 * cols + x0], this[y0 * cols + x1], wx)
            val bottom = lerpArgb(this[y1 * cols + x0], this[y1 * cols + x1], wx)
            out[ty * size + tx] = lerpArgb(top, bottom, wy)
        }
    }
    return out
}

/** Flat at both ends, so no cell boundary shows up as a crease once magnified. */
private fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private fun lerpArgb(from: Int, to: Int, t: Float): Int {
    if (t <= 0f) return from
    if (t >= 1f) return to
    fun channel(shift: Int): Int {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return (a + ((b - a) * t)).roundToInt().coerceIn(0, 255)
    }
    return argb(channel(16), channel(8), channel(0))
}

private fun argb(red: Int, green: Int, blue: Int): Int =
    (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

/**
 * The one liberty taken with the artwork's colours.
 *
 * Saturation is nudged because averaging a block of pixels greys it — the mean
 * of a red stripe and the black around it is a dull maroon, and this puts back
 * roughly what the averaging took, not more. Lightness is only floored, off
 * pure black, which is not so much a colour choice as somewhere for the blur to
 * find an edge. Neither touches the *proportions*, which is the whole point of
 * this backdrop: a sleeve that is mostly black stays mostly black.
 */
private fun Int.lifted(): Int {
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(this, it) }
    hsl[1] = (hsl[1] * MESH_VIBRANCE).coerceAtMost(1f)
    hsl[2] = hsl[2].coerceAtLeast(MESH_FLOOR)
    return ColorUtils.HSLToColor(hsl)
}

private const val MESH_VIBRANCE = 1.12f
private const val MESH_FLOOR = 0.045f
