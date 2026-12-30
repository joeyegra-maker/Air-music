@file:OptIn(UnstableApi::class)

package com.music.zenith.ui.replay

import android.content.Context
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.music.zenith.data.Http
import com.music.zenith.data.innertube.StreamResolver
import com.music.zenith.data.model.Song
import com.music.zenith.playback.ChunkedDataSource
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Disk store for the Replay's backsound clips.
 *
 * Tracks are fetched at a low bitrate as soon as the Replay page asks for them
 * and are kept between visits, so a later story plays straight from disk without
 * resolving anything. The least recently played go once the store is full.
 */
object ReplayClipCache {

    private const val DIR_NAME = "replay_audio"

    private const val MAX_STORE_BYTES = 60L * 1024 * 1024

    /** A track bigger than this is streamed rather than stored. */
    private const val MAX_CLIP_BYTES = 24L * 1024 * 1024

    /** Upper bound per range; [ChunkedDataSource] narrows it further per client. */
    private const val CHUNK_BYTES = 1L * 1024 * 1024

    private const val MAX_KBPS = 64

    /** Stands in for the stream URL of a stored track; it is never requested. */
    private const val STORED_URI = "https://replay.invalid/"

    /**
     * How long a clip is waited for while it is being stored. Past this it
     * streams while the copy carries on, so the music starts instead of the
     * Replay sitting silent behind a download.
     */
    const val STORE_GRACE_MS = 4_000L

    /** Storing runs here, apart from the caller, so it carries on if the page is left. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One track being stored. */
    private class Copy {
        val url = CompletableDeferred<String?>()
        val progress = MutableStateFlow(0f)
        lateinit var done: Deferred<Boolean>
    }

    /** Copies in progress, by videoId. */
    private val storing = ConcurrentHashMap<String, Copy>()

    private val lock = Any()
    private var cache: SimpleCache? = null

    private fun open(context: Context): SimpleCache = synchronized(lock) {
        cache ?: run {
            val app = context.applicationContext
            SimpleCache(
                File(app.noBackupFilesDir, DIR_NAME),
                LeastRecentlyUsedCacheEvictor(MAX_STORE_BYTES),
                StandaloneDatabaseProvider(app),
            ).also { cache = it }
        }
    }

    /**
     * The same fetch the app's own player makes: bounded ranges, because
     * googlevideo paces an open-ended read down to playback speed, and the
     * headers of whichever client minted the URL, because a stream is refused
     * without them.
     */
    private fun upstream(context: Context): DataSource.Factory =
        ResolvingDataSource.Factory(
            ChunkedDataSource.Factory(
                DefaultDataSource.Factory(context, OkHttpDataSource.Factory(Http.client)),
                CHUNK_BYTES,
            ),
        ) { spec ->
            if (spec.uri.scheme == "http" || spec.uri.scheme == "https") {
                spec.buildUpon()
                    .setHttpRequestHeaders(StreamResolver.mediaHeadersFor(spec.uri.toString()))
                    .build()
            } else {
                spec
            }
        }

    /**
     * Reads what was stored. Never writes: a track that could not be stored just
     * streams, and local files pass straight through.
     */
    fun playbackFactory(context: Context): DataSource.Factory =
        CacheDataSource.Factory()
            .setCache(open(context))
            .setUpstreamDataSourceFactory(upstream(context))
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /**
     * Stores every one of [songs] that is not on disk yet, one at a time.
     * [onProgress] gets 0..1 while there is something to fetch, then null.
     */
    suspend fun downloadAll(context: Context, songs: List<Song>, onProgress: (Float?) -> Unit) {
        val app = context.applicationContext
        val missing = withContext(Dispatchers.IO) {
            val store = open(app)
            songs.filter {
                it.localUri.isNullOrBlank() && it.videoId.isNotBlank() && !isStored(store, it.videoId)
            }
        }
        if (missing.isEmpty()) return onProgress(null)
        try {
            onProgress(0f)
            // A period flicked past is not worth a download.
            delay(500L)
            missing.forEachIndexed { index, song ->
                val copy = copyOf(app, song.videoId)
                coroutineScope {
                    val watch = launch {
                        copy.progress.collect { onProgress((index + it) / missing.size) }
                    }
                    // Never keeps the story locked behind a stalled download.
                    withTimeoutOrNull(60_000L) { copy.done.await() }
                    watch.cancel()
                }
            }
        } finally {
            onProgress(null)
        }
    }

    /**
     * Gets [song] ready to play. Returns the URI to hand to the player, or null
     * when the track cannot be played at all. A stored track answers at once,
     * with no network.
     */
    suspend fun prepare(
        context: Context,
        song: Song,
        storeGraceMs: Long = STORE_GRACE_MS,
    ): String? = withContext(Dispatchers.IO) {
        song.localUri?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        val videoId = song.videoId.takeIf { it.isNotBlank() } ?: return@withContext null
        val app = context.applicationContext
        if (isStored(open(app), videoId)) return@withContext STORED_URI + videoId
        val copy = copyOf(app, videoId)
        val url = copy.url.await() ?: return@withContext null
        withTimeoutOrNull(storeGraceMs) { copy.done.join() }
        url
    }

    /** The copy of [videoId] under way, starting one if there is none. */
    private fun copyOf(app: Context, videoId: String): Copy = synchronized(storing) {
        storing[videoId] ?: Copy().also { copy ->
            storing[videoId] = copy
            copy.done = scope.async {
                try {
                    val store = open(app)
                    // Stored since the caller last looked: use it, fetch nothing.
                    if (isStored(store, videoId)) {
                        copy.progress.value = 1f
                        copy.url.complete(STORED_URI + videoId)
                        return@async true
                    }
                    val url = StreamResolver.resolveForDownload(videoId, MAX_KBPS).url
                    // A leftover part may be another rendition: never splice them.
                    runCatching { store.removeResource(videoId) }
                    copy.url.complete(url)
                    val ok = download(app, store, videoId, url, copy.progress) { isActive }
                    if (!ok) runCatching { store.removeResource(videoId) }
                    ok
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("Zenith", "Replay backsound: could not store $videoId: ${e.message}")
                    false
                } finally {
                    copy.url.complete(null)
                    synchronized(storing) { storing.remove(videoId) }
                }
            }
        }
    }

    private fun isStored(store: SimpleCache, key: String): Boolean = runCatching {
        val length = ContentMetadata.getContentLength(store.getContentMetadata(key))
        length > 0L && store.isCached(key, 0L, length)
    }.getOrDefault(false)

    private fun download(
        context: Context,
        store: SimpleCache,
        key: String,
        url: String,
        progress: MutableStateFlow<Float>,
        active: () -> Boolean,
    ): Boolean {
        val source = CacheDataSource.Factory()
            .setCache(store)
            .setUpstreamDataSourceFactory(upstream(context))
            .createDataSource()
        val spec = DataSpec.Builder().setUri(url).setKey(key).build()
        var aborted = false
        lateinit var writer: CacheWriter
        writer = CacheWriter(
            source,
            spec,
            null,
            CacheWriter.ProgressListener { requestLength, bytesCached, _ ->
                if (requestLength > 0L) {
                    progress.value = (bytesCached.toFloat() / requestLength).coerceIn(0f, 1f)
                }
                if (bytesCached > MAX_CLIP_BYTES || !active()) {
                    aborted = true
                    writer.cancel()
                }
            },
        )
        val finished = try {
            writer.cache()
            true
        } catch (e: Exception) {
            false
        }
        return finished && !aborted
    }
}
