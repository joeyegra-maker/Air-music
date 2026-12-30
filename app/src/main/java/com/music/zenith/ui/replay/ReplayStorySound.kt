package com.music.zenith.ui.replay

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.music.zenith.data.model.Song
import com.music.zenith.data.model.durationMillis
import com.music.zenith.data.stats.ReplaySummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The Replay's soundtrack, one song per card.
 *
 * Each card has a song of its own (the Songs card plays the number one song,
 * the Artists card a song of the top artist, and so on) and the clip starts at
 * that song's best part ([ReplayBestParts]) instead of at a fixed share of its
 * length. A card that shares its song with the one before simply carries on.
 * When the card changes to another song, the clip fades out and the next one
 * fades in. If a song cannot be played, another of the top songs takes its
 * place rather than leaving the card in silence.
 *
 * It has a player of its own, so the app's queue is untouched. Whatever the
 * main player was doing is paused while the Replay is up and resumed after the
 * last fade-out. Holding the story, or the share sheet covering it, ducks the
 * sound to nothing and brings it back when it lets go.
 */
@Composable
fun ReplayStorySound(
    summary: ReplaySummary,
    /** The card on screen: it decides which song is heard. */
    page: ReplayStoryPage,
    /** True while the story is held or something covers it: fade to silence. */
    silenced: Boolean,
    /** The app's own player, paused for as long as the Replay plays its clips. */
    mainPlayer: Player?,
) {
    val pool = remember(summary) { replaySoundPool(summary) }
    if (pool.isNotEmpty()) StorySoundPlayer(summary, pool, page, silenced, mainPlayer)
}

/**
 * The soundtrack: the number one song, up to two songs by the top artist, one
 * from the top album, then the other top songs. The artist and album songs are
 * searched in the whole chart, since they need not be among the top three.
 */
private fun replaySoundPool(summary: ReplaySummary): List<Song> {
    val playable = summary.songs.map { it.song }
        .filter { !it.localUri.isNullOrBlank() || it.videoId.isNotBlank() }
        .distinctBy { it.clipKey() }
    val artist = summary.artists.firstOrNull()?.title
    val album = summary.albums.firstOrNull()?.title
    val byArtist = playable.filter { artist != null && it.artist.contains(artist, ignoreCase = true) }
        .take(2)
    val fromAlbum = playable.firstOrNull { album != null && it.albumName.equals(album, ignoreCase = true) }
    return (playable.take(1) + byArtist + listOfNotNull(fromAlbum) + playable.take(MAX_TRACKS))
        .distinctBy { it.clipKey() }
}

/**
 * Stores every song of the soundtrack while the Replay page is on screen and
 * looks up their best parts, so the story does not open on silence.
 */
internal suspend fun downloadReplaySound(
    context: Context,
    summary: ReplaySummary,
    onProgress: (Float?) -> Unit,
) {
    val songs = replaySoundPool(summary)
    if (songs.isEmpty()) return onProgress(null)
    coroutineScope {
        launch { ReplayClipCache.downloadAll(context, songs, onProgress) }
        songs.forEach { launch { ReplayBestParts.startFor(context, it) } }
    }
}

@Composable
private fun StorySoundPlayer(
    summary: ReplaySummary,
    pool: List<Song>,
    page: ReplayStoryPage,
    silenced: Boolean,
    mainPlayer: Player?,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val silencedNow by rememberUpdatedState(silenced)
    val main by rememberUpdatedState(mainPlayer)
    // True while the app is not visible: nothing may be heard then.
    val background = remember { mutableStateOf(false) }
    // Two gains multiplied together: [level] is each clip's own fade in and
    // out, [duck] is the hold/share silence over the top of it.
    val level = remember { Animatable(0f) }
    val duck = remember { Animatable(1f) }
    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(ReplayClipCache.playbackFactory(context)))
            // Focus is not taken: the main player is paused by hand below.
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false,
            )
            .build()
            .apply {
                volume = 0f
                playWhenReady = false
            }
    }

    // Songs made ready ahead of their card, and their best parts looked up.
    val prepared = remember { HashMap<String, Deferred<String?>>() }
    val starts = remember { HashMap<String, Deferred<ReplayClipStart>>() }
    // The song being heard now, so a card with the same song carries on.
    val active = remember { arrayOfNulls<String>(1) }

    fun prepare(song: Song, graceMs: Long = ReplayClipCache.STORE_GRACE_MS): Deferred<String?> =
        prepared.getOrPut(song.clipKey()) {
            scope.async(Dispatchers.IO) { ReplayClipCache.prepare(context, song, graceMs) }
        }

    fun startOf(song: Song): Deferred<ReplayClipStart> =
        starts.getOrPut(song.clipKey()) {
            scope.async { ReplayBestParts.startFor(context, song) }
        }

    // Paused straight from the lifecycle: nothing recomposes while stopped.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                background.value = true
                player.pause()
            } else if (event == Lifecycle.Event.ON_START && background.value) {
                background.value = false
                if (!silencedNow && player.mediaItemCount > 0) player.play()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(player) {
        val resumeMain = main?.isPlaying == true
        if (resumeMain) main?.pause()
        onDispose {
            val last = player.volume
            val resume = if (resumeMain && !background.value) main else null
            // Outlives the composition on purpose: leaving the Replay must
            // fade the sound out rather than cut it.
            CoroutineScope(Dispatchers.Main.immediate).launch {
                for (step in FADE_STEPS downTo 1) {
                    val fraction = (step - 1f) / FADE_STEPS
                    player.volume = last * fraction * fraction
                    delay((DISPOSE_FADE_MS / FADE_STEPS).toLong())
                }
                player.release()
                resume?.play()
            }
        }
    }

    LaunchedEffect(player) {
        // Squared: loudness is not linear in amplitude.
        snapshotFlow { level.value * duck.value }
            .collect { player.volume = (it * it * MAX_VOLUME).coerceIn(0f, 1f) }
    }

    LaunchedEffect(silenced) {
        if (silenced) {
            // A tap is a press too and must not dip the music: only a hold does.
            delay(HOLD_GRACE_MS)
            duck.animateTo(0f, tween(DUCK_MS, easing = LinearEasing))
            player.pause()
        } else {
            if (player.mediaItemCount > 0 && !background.value) player.play()
            duck.animateTo(1f, tween(DUCK_MS, easing = LinearEasing))
        }
    }

    // Every song's best part is looked up at once, and the rest of the songs
    // are stored on disk shortly after the first one has had its head start.
    LaunchedEffect(pool) {
        pool.forEach { startOf(it) }
        delay(WARM_DELAY_MS)
        pool.forEach { prepare(it) }
    }

    val candidates = remember(summary, pool, page) { candidatesFor(summary, pool, page) }
    val wanted = candidates.first().clipKey()

    LaunchedEffect(wanted) {
        if (active[0] == wanted && player.playWhenReady) {
            // Back on the same song before its fade-out finished: bring it up again.
            level.animateTo(1f, tween(SWAP_FADE_MS, easing = LinearEasing))
            return@LaunchedEffect
        }
        // Whatever is heard now belongs to the previous card. Forgotten before
        // the fade, so a quick swipe back cannot mistake it for still current.
        active[0] = null
        if (level.value > 0.01f) level.animateTo(0f, tween(SWAP_FADE_MS, easing = LinearEasing))
        var rounds = 0
        var first = true
        while (isActive) {
            for (song in candidates) {
                val key = song.clipKey()
                val grace = if (first) FIRST_CLIP_GRACE_MS else ReplayClipCache.STORE_GRACE_MS
                val source = withTimeoutOrNull(PREPARE_TIMEOUT_MS) { prepare(song, grace).await() }
                if (source == null) {
                    Log.w("Zenith", "Replay sound: $key could not be prepared")
                    prepared.remove(key)
                    continue
                }
                // The best part is waited for only briefly: it is usually known
                // already, and a cached curve answers at once.
                val begin = withTimeoutOrNull(if (first) FIRST_START_WAIT_MS else START_WAIT_MS) {
                    startOf(song).await()
                } ?: ReplayBestParts.known(song.videoId)
                    ?: ReplayClipStart(
                        ReplayBestPart.fallbackMs(song.durationMillis()),
                        ReplayClipStart.Source.FALLBACK,
                    )
                first = false
                active[0] = key
                if (playClip(player, level, { silencedNow || background.value }, song, source, begin.startMs)) {
                    return@LaunchedEffect
                }
                active[0] = null
            }
            // Nothing playable this round: try again a few times rather than
            // staying silent for the rest of the Replay.
            if (++rounds >= MAX_RETRY_ROUNDS) return@LaunchedEffect
            delay(RETRY_PAUSE_MS)
        }
    }
}

/**
 * The songs to try for [page], the one it wants first. The Songs card plays the
 * number one song; the Artists and Albums cards play a song of the top artist
 * or album when it is among the top songs; the rest spread over the others.
 */
private fun candidatesFor(summary: ReplaySummary, pool: List<Song>, page: ReplayStoryPage): List<Song> {
    val pick: Song? = when (page) {
        ReplayStoryPage.ARTISTS -> summary.artists.firstOrNull()?.title?.let { name ->
            pool.firstOrNull { it.artist.contains(name, ignoreCase = true) }
        }
        ReplayStoryPage.ALBUMS -> summary.albums.firstOrNull()?.title?.let { name ->
            pool.firstOrNull { it.albumName.equals(name, ignoreCase = true) }
        } ?: pool.getOrNull(1)
        ReplayStoryPage.GENRES -> pool.getOrNull(1)
        ReplayStoryPage.HABITS -> pool.getOrNull(2) ?: pool.getOrNull(1)
        else -> null
    }
    val first = pick ?: pool.first()
    // On the artist card, the artist's other song is tried before anyone else's.
    val topArtist = summary.artists.firstOrNull()?.title
    val sameArtist = if (page == ReplayStoryPage.ARTISTS && topArtist != null) {
        pool.filter { it.artist.contains(topArtist, ignoreCase = true) }
    } else {
        emptyList()
    }
    return (listOf(first) + sameArtist + pool).distinctBy { it.clipKey() }
}

/** Identifies a song's clip: the local file, or else the videoId. */
private fun Song.clipKey(): String = localUri?.takeIf { it.isNotBlank() } ?: videoId

/**
 * One clip: loaded at its best part, faded in, and held until it is cancelled
 * (the card moved on to another song) or the song nears its end. False when
 * it could not be played or lost its stream.
 */
private suspend fun playClip(
    player: ExoPlayer,
    level: Animatable<Float, *>,
    silenced: () -> Boolean,
    song: Song,
    source: String,
    bestStartMs: Long,
): Boolean {
    val ready = CompletableDeferred<Boolean>()
    val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) ready.complete(true)
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w("Zenith", "Replay sound: ${error.errorCodeName}: ${error.message}")
            ready.complete(false)
        }
    }
    player.addListener(listener)
    try {
        level.snapTo(0f)
        player.playWhenReady = false
        // The best part's first word lands a moment after the card appears,
        // when its content is revealed, rather than before anyone can see it.
        val seek = (bestStartMs + SNAP_LEAD_MS - REVEAL_LEAD_MS).coerceAtLeast(0L)
        player.setMediaItem(
            MediaItem.Builder()
                .setUri(source)
                // The key the clip was stored under, so it plays from disk.
                .apply { if (song.localUri.isNullOrBlank()) setCustomCacheKey(song.videoId) }
                .build(),
            seek,
        )
        player.prepare()
        if (withTimeoutOrNull(READY_TIMEOUT_MS) { ready.await() } != true) return false

        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        // A start past what the audio really holds is pulled back inside it.
        if (duration > 0L && seek > duration - MIN_TAIL_MS) {
            player.seekTo((duration - MIN_TAIL_MS).coerceAtLeast(0L))
        }
        player.playWhenReady = !silenced()
        // The fade starts when the sound does, not when it was asked for.
        if (!silenced()) awaitState(START_TIMEOUT_MS) { player.isPlaying || silenced() }
        level.animateTo(1f, tween(FADE_IN_MS, easing = LinearEasing))

        var lastPosition = player.currentPosition
        var stalledMs = 0L
        while (true) {
            delay(POLL_MS)
            val state = player.playbackState
            if (state == Player.STATE_IDLE) return false
            val position = player.currentPosition
            if (state == Player.STATE_ENDED || (duration > 0L && position >= duration - FADE_OUT_MS)) {
                level.animateTo(0f, tween(FADE_OUT_MS, easing = LinearEasing))
                return true
            }
            // A clip that stops moving with nothing holding it has lost its stream.
            if (silenced() || position != lastPosition) {
                lastPosition = position
                stalledMs = 0L
            } else if (stalledMs + POLL_MS >= STALL_MS) {
                Log.w("Zenith", "Replay sound: ${song.clipKey()} stalled")
                return false
            } else {
                stalledMs += POLL_MS
            }
        }
    } finally {
        player.removeListener(listener)
    }
}

/** Polls [condition] until it holds or [timeoutMs] passes. */
private suspend fun awaitState(timeoutMs: Long, condition: () -> Boolean): Boolean =
    withTimeoutOrNull(timeoutMs) {
        while (!condition()) delay(START_POLL_MS)
        true
    } == true

/** How many of the top songs take turns. */
private const val MAX_TRACKS = 3

private const val FADE_IN_MS = 700
private const val FADE_OUT_MS = 900
private const val SWAP_FADE_MS = 450
private const val DUCK_MS = 400
private const val DISPOSE_FADE_MS = 1_200
private const val FADE_STEPS = 28

/** A best part starts a quarter-second before its line is sung (see [ReplayBestPart.snap]). */
private const val SNAP_LEAD_MS = 250L

/** How long after a card appears its first sung word should land. */
private const val REVEAL_LEAD_MS = 600L

/** A clip never starts closer than this to the end of what the audio holds. */
private const val MIN_TAIL_MS = 20_000L

/** The first clip waits this long for its disk copy before it streams instead. */
private const val FIRST_CLIP_GRACE_MS = 600L

/** How long a card waits for its song's best part before using what is known. */
private const val FIRST_START_WAIT_MS = 1_200L


private const val START_WAIT_MS = 6_000L

/** The other songs are stored this long after the first one began. */
private const val WARM_DELAY_MS = 2_500L

/** Quiet enough to sit under the story's text rather than over it. */
private const val MAX_VOLUME = 0.85f

private const val POLL_MS = 200L
private const val START_POLL_MS = 50L
private const val START_TIMEOUT_MS = 8_000L
private const val STALL_MS = 8_000L
private const val HOLD_GRACE_MS = 250L
private const val PREPARE_TIMEOUT_MS = 30_000L
private const val READY_TIMEOUT_MS = 12_000L
private const val MAX_RETRY_ROUNDS = 3
private const val RETRY_PAUSE_MS = 4_000L