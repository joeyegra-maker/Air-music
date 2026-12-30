package com.music.zenith.ui.replay

import android.content.Context
import android.util.Log
import com.music.zenith.data.innertube.Innertube
import com.music.zenith.data.lyrics.EmbeddedLyrics
import com.music.zenith.data.lyrics.LyricLine
import com.music.zenith.data.lyrics.LyricsRepository
import com.music.zenith.data.model.Song
import com.music.zenith.data.model.durationMillis
import com.music.zenith.data.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

/** YouTube's "Most replayed" curve: how much each [segmentMs] stretch is replayed, 0..1. */
data class ReplayHeat(val segmentMs: Long, val intensity: List<Float>) {
    val durationMs: Long get() = segmentMs * intensity.size
}

/** Where a song's best part starts, and what said so. */
data class ReplayClipStart(val startMs: Long, val source: Source) {
    enum class Source { HEATMAP, LYRICS, FALLBACK }
}

/**
 * Where a song's best part starts, worked out from what other people do with it
 * (the "Most replayed" curve) and from its synced lyrics (the first chorus),
 * never from decoding audio. Pure, so it can be tested.
 */
object ReplayBestPart {
    const val SKIP_HEAD_MS = 5_000L
    const val SKIP_TAIL_MS = 30_000L
    const val MIN_SONG_MS = 60_000L
    private const val MIN_MARKERS = 10
    private const val MIN_RISE = 0.08f
    private const val MIN_LIFT = 0.03f
    private const val SMOOTH_HALF_MS = 4_500.0
    private const val TREND_HALF_MS = 45_000.0
    private const val TREND_FLOOR = 0.05f
    private const val FALLBACK_SHARE = 0.30
    private const val FALLBACK_MIN_MS = 20_000L
    private const val FALLBACK_UNKNOWN_MS = 45_000L

    /** The heat markers in a youtube.com `next` answer, or null when the video has none. */
    fun parseHeatmap(answer: JsonObject): ReplayHeat? {
        val entity = findAll(answer, "macroMarkersListEntity")
            .filterIsInstance<JsonObject>()
            .firstOrNull { it.obj("markersList")?.str("markerType") == "MARKER_TYPE_HEATMAP" }
            ?: return null
        val markers = (entity.obj("markersList")?.get("markers") as? JsonArray)
            ?.mapNotNull { element ->
                val marker = element as? JsonObject ?: return@mapNotNull null
                val start = marker.str("startMillis")?.toLongOrNull() ?: return@mapNotNull null
                val length = marker.str("durationMillis")?.toLongOrNull() ?: return@mapNotNull null
                val heat = marker.str("intensityScoreNormalized")?.toFloatOrNull() ?: return@mapNotNull null
                Triple(start, length, heat.coerceIn(0f, 1f))
            }
            ?.sortedBy { it.first }
            ?: return null
        if (markers.size < MIN_MARKERS) return null
        val segment = markers.map { it.second }.sorted()[markers.size / 2]
        if (segment <= 0) return null
        return ReplayHeat(segment, markers.map { it.third })
    }

    /**
     * Where the most replayed stretch begins. A curve mostly falls from start
     * to end, so its maximum is nearly always the first seconds; the best part
     * is the biggest bump above the trend around it, walked back to where the
     * heat starts to climb (the start of the chorus, not its hottest second).
     */
    fun peakMs(heat: ReplayHeat, durationMs: Long = 0): Long? {
        val duration = durationMs.takeIf { it > 0 } ?: heat.durationMs
        val n = heat.intensity.size
        if (duration < MIN_SONG_MS || n < MIN_MARKERS) return null
        val seg = heat.segmentMs

        val half = (SMOOTH_HALF_MS / seg).roundToInt().coerceAtLeast(1)
        val smooth = FloatArray(n) { i ->
            var sum = 0f
            var count = 0
            for (j in (i - half).coerceAtLeast(0)..(i + half).coerceAtMost(n - 1)) {
                sum += heat.intensity[j]
                count++
            }
            sum / count
        }
        val wide = (TREND_HALF_MS / seg).roundToInt().coerceAtLeast(3)
        val trend = FloatArray(n) { i ->
            val from = (i - wide).coerceAtLeast(1)
            val to = (i + wide).coerceAtMost(n - 1)
            val window = (from..to).map { smooth[it] }.sorted()
            window[window.size / 2]
        }

        fun rise(i: Int) = smooth[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f

        val head = maxOf(SKIP_HEAD_MS, 2 * seg)
        val candidates = (0 until n).filter { i -> i * seg >= head && i * seg <= duration - SKIP_TAIL_MS }
        if (candidates.isEmpty()) return null
        val peak = candidates.maxBy { rise(it) }
        if (rise(peak) < MIN_RISE || smooth[peak] - trend[peak] < MIN_LIFT) return null

        val floor = rise(peak) * 0.5f
        var start = peak
        while (start - 1 in candidates && rise(start - 1) >= floor) start--
        var jump = start
        for (i in start..peak) {
            if (heat.intensity[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f >= floor) {
                jump = i
                break
            }
        }
        return jump * seg
    }

    /**
     * The first time the chorus comes round, from time-synced [lines]: the
     * earliest line of the most repeated lyric, walked back over the lines of
     * its block that come before it. Null when nothing repeats.
     */
    fun chorusMs(lines: List<LyricLine>, durationMs: Long): Long? {
        if (durationMs in 1 until MIN_SONG_MS) return null
        val timed = lines.filter { it.timeMs > 0 && !it.isGap && it.text.isNotBlank() }
        if (timed.size < 4) return null
        val keys = timed.map { normalize(it.text) }
        val counts = keys.filter { it.length >= 4 }.groupingBy { it }.eachCount()
        val most = counts.values.maxOrNull() ?: return null
        if (most < 2) return null
        val limit = if (durationMs > 0) durationMs - SKIP_TAIL_MS else Long.MAX_VALUE
        val first = keys.indices.firstOrNull { i ->
            counts[keys[i]] == most && timed[i].timeMs >= SKIP_HEAD_MS && timed[i].timeMs <= limit
        } ?: return null
        var start = first
        while (start - 1 >= 0) {
            val count = counts[keys[start - 1]] ?: 0
            if (count < 2 || count < most - 1) break
            if (timed[start - 1].timeMs < SKIP_HEAD_MS || first - start >= 4) break
            start--
        }
        return timed[start].timeMs
    }

    /** Pulls [targetMs] back to a lyric line starting near it, else a second before it. */
    fun snap(targetMs: Long, lineStarts: List<Long>): Long {
        lineStarts
            .filter { it in (targetMs - 4_000)..(targetMs + 1_500) }
            .minByOrNull { abs(it - targetMs) + if (it > targetMs) 1_500 else 0 }
            ?.let { return (it - 250).coerceAtLeast(0) }
        return (targetMs - 1_000).coerceAtLeast(0)
    }

    /** Somewhere past the intro for a song nothing else could place. */
    fun fallbackMs(durationMs: Long): Long = when {
        durationMs <= 0 -> FALLBACK_UNKNOWN_MS
        durationMs < MIN_SONG_MS -> 0L
        else -> maxOf(FALLBACK_MIN_MS, (durationMs * FALLBACK_SHARE).toLong())
            .coerceAtMost(durationMs - SKIP_TAIL_MS)
    }

    /** Best part from the heat curve, else the synced chorus, else [fallbackMs]. */
    fun pick(heat: ReplayHeat?, lines: List<LyricLine>, durationMs: Long): ReplayClipStart {
        val lineStarts = lines.filter { it.timeMs > 0 && !it.isGap }.map { it.timeMs }
        heat?.let { peakMs(it, durationMs) }?.let {
            return ReplayClipStart(snap(it, lineStarts), ReplayClipStart.Source.HEATMAP)
        }
        chorusMs(lines, durationMs)?.let {
            return ReplayClipStart(snap(it, lineStarts), ReplayClipStart.Source.LYRICS)
        }
        return ReplayClipStart(fallbackMs(durationMs), ReplayClipStart.Source.FALLBACK)
    }

    private fun normalize(text: String) = text.lowercase().filter { it.isLetterOrDigit() }

    private fun findAll(element: JsonElement, key: String): List<JsonElement> = buildList {
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> e.forEach { (k, v) -> if (k == key) add(v) else walk(v) }
                is JsonArray -> e.forEach(::walk)
                else -> Unit
            }
        }
        walk(element)
    }

    private fun JsonObject.obj(key: String): JsonObject? = get(key) as? JsonObject

    private fun JsonObject.str(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull
}

/**
 * Best parts for the Replay's clips: heat curves fetched and kept on disk
 * (a month; a week for "no curve"), starts worked out from them plus the
 * song's synced lyrics. A failed request is kept nowhere, and [startFor]
 * always returns, at worst with the fallback.
 */
object ReplayBestParts {

    private val lock = Mutex()
    private var file: File? = null
    private val stored = ConcurrentHashMap<String, StoredHeat>()
    private val starts = ConcurrentHashMap<String, ReplayClipStart>()

    /** What is already known about [videoId], without asking anything. */
    fun known(videoId: String): ReplayClipStart? = starts[videoId]

    suspend fun startFor(context: Context, song: Song): ReplayClipStart {
        starts[song.videoId]?.let { return it }
        ensureLoaded(context)
        // The curve comes first: it covers the whole video, so its length
        // stands in when the listening files kept none, and a lyrics lookup
        // can't match without a length.
        val heat = heatmapFor(song)
        val durationMs = song.durationMillis().takeIf { it > 0 } ?: heat?.durationMs ?: 0L
        val lines = syncedLines(context, song, durationMs).orEmpty()
        val result = ReplayBestPart.pick(heat, lines, durationMs)
        if (result.source != ReplayClipStart.Source.FALLBACK) starts[song.videoId] = result
        return result
    }

    private suspend fun heatmapFor(song: Song): ReplayHeat? {
        val id = song.videoId
        if (!song.localUri.isNullOrBlank() || !isYouTubeId(id)) return null
        val now = System.currentTimeMillis()
        stored[id]?.let { kept ->
            val heat = kept.heatmap()
            val fresh = now - kept.fetchedAt < if (heat != null) MONTH_MS else WEEK_MS
            if (fresh) return heat
        }
        val answer = withTimeoutOrNull(HEATMAP_TIMEOUT_MS) {
            try {
                Innertube.webNext(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "no heatmap answer for $id: ${e.message}")
                null
            }
        } ?: return stored[id]?.heatmap()
        val heat = ReplayBestPart.parseHeatmap(answer)
        stored[id] = StoredHeat(heat?.segmentMs ?: 0L, heat?.intensity.orEmpty(), now)
        save()
        return heat
    }

    private fun isSynced(lines: List<LyricLine>): Boolean = lines.any { it.timeMs > 0 }

    private suspend fun syncedLines(context: Context, song: Song, durationMs: Long): List<LyricLine>? {
        if (!AppSettings.syncedLyrics.value) return null
        return withTimeoutOrNull(LYRICS_TIMEOUT_MS) {
            try {
                song.localUri?.takeIf { it.isNotBlank() }
                    ?.let { EmbeddedLyrics.forUri(context, it) }
                    ?.takeIf { isSynced(it) }
                    ?: if (durationMs > 0) {
                        LyricsRepository.lyrics(
                            videoId = song.videoId,
                            title = song.title,
                            artist = song.artist,
                            durationMs = durationMs,
                            album = song.albumName,
                            sources = AppSettings.lyricsSources.value,
                            order = AppSettings.lyricsSourceOrder.value,
                        )?.lines?.takeIf { isSynced(it) }
                    } else {
                        null
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "no lyrics for ${song.videoId}: ${e.message}")
                null
            }
        }
    }

    fun isYouTubeId(id: String): Boolean = YOUTUBE_ID.matches(id)

    private val YOUTUBE_ID = Regex("[A-Za-z0-9_-]{11}")

    private class StoredHeat(val segmentMs: Long, val intensity: List<Float>, val fetchedAt: Long) {
        fun heatmap(): ReplayHeat? =
            if (segmentMs > 0 && intensity.isNotEmpty()) ReplayHeat(segmentMs, intensity) else null
    }

    private suspend fun ensureLoaded(context: Context) {
        lock.withLock {
            if (file != null) return@withLock
            val target = File(context.applicationContext.filesDir, FILE_NAME)
            file = target
            withContext(Dispatchers.IO) {
                if (!target.exists()) return@withContext
                runCatching {
                    target.readLines().forEach { line ->
                        val parts = line.split('|')
                        if (parts.size < 4) return@forEach
                        stored[parts[0]] = StoredHeat(
                            segmentMs = parts[1].toLongOrNull() ?: 0L,
                            intensity = parts[3].split(',').mapNotNull { it.toFloatOrNull() },
                            fetchedAt = parts[2].toLongOrNull() ?: 0L,
                        )
                    }
                }.onFailure {
                    Log.w(TAG, "Discarding unreadable heatmap cache", it)
                    target.delete()
                }
            }
        }
    }

    private suspend fun save() {
        lock.withLock {
            val target = file ?: return@withLock
            withContext(Dispatchers.IO) {
                runCatching {
                    val kept = stored.entries.sortedByDescending { it.value.fetchedAt }.take(MAX_KEPT)
                    target.writeText(
                        kept.joinToString("\n") { entry ->
                            val heat = entry.value
                            "${entry.key}|${heat.segmentMs}|${heat.fetchedAt}|${heat.intensity.joinToString(",")}"
                        },
                    )
                }.onFailure { Log.w(TAG, "Could not write heatmap cache", it) }
            }
        }
    }

    private const val TAG = "Zenith"
    private const val FILE_NAME = "replay_heatmaps.txt"
    private const val MAX_KEPT = 500
    private const val HEATMAP_TIMEOUT_MS = 8_000L
    private const val LYRICS_TIMEOUT_MS = 6_000L
    private const val MONTH_MS = 30L * 24 * 3600 * 1000
    private const val WEEK_MS = 7L * 24 * 3600 * 1000
}