/*
 * AutoMix v2: beat grid layer.
 *
 * Zenith's existing analysis (TrackAnalyzer) measures tempo, confidence,
 * downbeats and phrase boundaries. This file turns that stored evidence into
 * the single object the AutoMix v2 planner works from: a 4/4 beat grid with
 * beat positions, bar lines and phrase boundaries, cached per track so the
 * planner does not rebuild or re-derive it on every playback tick.
 *
 * The ideas mirror VertexSelection/automix-engine's beat alignment
 * (cue_analysis.py): find the beat grid, snap cues to it, and count the mix
 * in whole bars. No audio is touched here; PCM analysis happens earlier.
 */

package com.music.zenith.playback.smart

import kotlin.math.abs
import kotlin.math.floor

/**
 * A track's beat grid in its own timeline seconds.
 *
 * [beats] has one entry per quarter note, [downbeats] one per 4/4 bar and
 * [phraseBoundaries] the musical phrase starts (multiples of [barsPerPhrase]
 * bars, plus any phrase starts the analyzer reported). [confidence] is carried
 * from the source analysis so callers can refuse a grid that is only a guess.
 */
data class AutomixBeatGrid(
    val trackId: String,
    val bpm: Double,
    val beatSeconds: Double,
    val beats: List<Double>,
    val downbeats: List<Double>,
    val phraseBoundaries: List<Double>,
    val barsPerPhrase: Int,
    val confidence: Double,
    val duration: Double,
    val source: String,
) {
    /** Every bar start, i.e. every downbeat inside the track. */
    val barLines: List<Double> get() = downbeats

    /** Whether the grid is trustworthy enough to place a mix edge on. */
    val trusted: Boolean get() = confidence >= MIN_DJ_CONFIDENCE && bpm in MIN_BPM..MAX_BPM

    /** The phrase boundary nearest to [time], optionally limited to before [time]. */
    fun phraseNear(time: Double, tolerance: Double, atOrBefore: Boolean = false): Double? {
        val candidates = phraseBoundaries.filter {
            it.isFinite() && it >= 0.0 &&
                abs(it - time) <= tolerance &&
                (!atOrBefore || it <= time)
        }
        return candidates.minByOrNull { abs(it - time) }
    }

    /** The downbeat nearest to [time] within [tolerance], optionally at or before it. */
    fun downbeatNear(time: Double, tolerance: Double, atOrBefore: Boolean = false): Double? {
        val candidates = downbeats.filter {
            it.isFinite() && it >= 0.0 &&
                abs(it - time) <= tolerance &&
                (!atOrBefore || it <= time)
        }
        return candidates.minByOrNull { abs(it - time) }
    }
}

/** Number of beats in a 4/4 bar. */
const val AUTOMIX_BEATS_PER_BAR = 4

/** Default phrase length the grid editor counts in bars (8 bars = 32 beats). */
const val AUTOMIX_BARS_PER_PHRASE = 8

/**
 * Small in-memory cache of built grids, keyed by the track's analysis
 * signature. One grid object per analysed track is reused for as long as the
 * stored analysis values stay the same; a changed analysis misses the cache.
 */
object AutomixBeatGridCache {
    private const val MAX_ENTRIES = 32
    private val entries = LinkedHashMap<String, AutomixBeatGrid>()

    var hits: Int = 0
        private set
    var misses: Int = 0
        private set

    fun get(key: String): AutomixBeatGrid? {
        val hit = entries[key]
        if (hit != null) {
            hits += 1
            // Move to the most-recently-used end.
            entries.remove(key)
            entries[key] = hit
        } else {
            misses += 1
        }
        return hit
    }

    fun put(key: String, grid: AutomixBeatGrid) {
        entries.remove(key)
        entries[key] = grid
        while (entries.size > MAX_ENTRIES) {
            val oldest = entries.keys.firstOrNull() ?: break
            entries.remove(oldest)
        }
    }

    fun size(): Int = entries.size

    fun clear() {
        entries.clear()
        hits = 0
        misses = 0
    }
}

/**
 * Builds (or returns the cached) beat grid for [analysis].
 *
 * @param preferHead true when the grid is used for the *incoming* track of a
 *   transition, where the opening (head) grid is the part that will be mixed.
 *   False for the outgoing track, where the ending grid matters.
 */
fun automixBeatGrid(analysis: TrackAnalysis, preferHead: Boolean = false): AutomixBeatGrid? {
    val bpm = analysis.bpm
    if (!bpm.isFinite() || bpm < MIN_BPM || bpm > MAX_BPM) return null
    val beatSeconds = analysis.beatInterval.takeIf { it.isFinite() && it > 0.0 }
        ?: (60.0 / bpm)
    if (!beatSeconds.isFinite() || beatSeconds <= 0.0) return null

    val side = (if (preferHead) analysis.headBeats else analysis.tailBeats)
        ?.takeIf { it.beats.size >= 4 && it.bpm in MIN_BPM..MAX_BPM }
    val key = gridSignature(analysis, preferHead, side != null)
    AutomixBeatGridCache.get(key)?.let { return it }

    val duration = when {
        analysis.duration.isFinite() && analysis.duration > 0.0 -> analysis.duration
        analysis.contentEndTime.isFinite() && analysis.contentEndTime > 0.0 -> analysis.contentEndTime
        else -> 0.0
    }

    // Prefer beats the analyzer measured on the relevant side; otherwise
    // synthesize a steady grid from the measured tempo and anchor.
    val suppliedBeats = when {
        side != null -> side.beats
        else -> analysis.downbeats
    }
    val suppliedDownbeats = when {
        side != null -> side.downbeats
        else -> analysis.downbeats
    }
    val anchor = firstFinitePositive(analysis.firstBeat)
        ?: suppliedDownbeats.firstOrNull { it.isFinite() && it >= 0.0 }
        ?: suppliedBeats.firstOrNull { it.isFinite() && it >= 0.0 }
        ?: analysis.audibleStartTime?.takeIf { it.isFinite() && it >= 0.0 }
        ?: 0.0
    val beats = buildBeats(anchor, beatSeconds, duration)
    val downbeats = if (suppliedDownbeats.isNotEmpty()) {
        suppliedDownbeats.filter { it.isFinite() && it >= 0.0 && (duration <= 0.0 || it <= duration + beatSeconds) }
            .distinct()
            .sorted()
    } else {
        // Anchor every bar on the grid's own beat positions.
        demotePhraseGrid(beats, beatSeconds, anchor)
    }
    val barLines = downbeats
    val derivedPhrases = phraseLinesFrom(barLines)
    val suppliedPhrases = analysis.phraseBoundaries
        .filter { it.isFinite() && it >= 0.0 && (duration <= 0.0 || it <= duration + beatSeconds) }
    val phrases = (suppliedPhrases + derivedPhrases).distinct().sorted()

    val grid = AutomixBeatGrid(
        trackId = analysis.trackId,
        bpm = bpm,
        beatSeconds = beatSeconds,
        beats = beats,
        downbeats = downbeats,
        phraseBoundaries = phrases,
        barsPerPhrase = AUTOMIX_BARS_PER_PHRASE,
        confidence = analysis.beatConfidence.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.0,
        duration = duration,
        source = if (side != null) "model-grid" else "tempo-grid",
    )
    AutomixBeatGridCache.put(key, grid)
    return grid
}

/** Cache key: every stored fact the grid depends on. */
private fun gridSignature(analysis: TrackAnalysis, preferHead: Boolean, hasSide: Boolean): String {
    val side = if (preferHead) analysis.headBeats else analysis.tailBeats
    return buildString {
        append(analysis.trackId)
        append('|').append(if (preferHead) "head" else "tail")
        append('|').append(analysis.bpm)
        append('|').append(analysis.beatInterval)
        append('|').append(analysis.beatConfidence)
        append('|').append(analysis.duration)
        append('|').append(analysis.contentEndTime)
        append('|').append(analysis.firstBeat)
        append('|').append(analysis.downbeats.size)
        append('|').append(analysis.downbeats.firstOrNull() ?: "")
        append('|').append(analysis.downbeats.lastOrNull() ?: "")
        append('|').append(analysis.phraseBoundaries.size)
        append('|').append(hasSide).append(':').append(side?.beats?.size ?: 0)
        append(':').append(side?.bpm ?: 0.0)
    }
}

private fun firstFinitePositive(value: Double): Double? =
    if (value.isFinite() && value > 0.0) value else null

/** A steady beat lattice from [anchor], covering [0, duration] when duration is known. */
private fun buildBeats(anchor: Double, beatSeconds: Double, duration: Double): List<Double> {
    if (beatSeconds <= 0.0) return emptyList()
    val end = if (duration > 0.0) duration + beatSeconds * 0.05 else anchor + beatSeconds * 512
    val beats = ArrayList<Double>()
    // The anchor is the first beat the analysis knows of, so the lattice runs
    // forward from it rather than inventing beats before the song starts.
    var k = 0
    while (anchor + k * beatSeconds <= end) {
        beats.add(roundMillis(anchor + k * beatSeconds))
        k += 1
    }
    return beats.distinct().sorted()
}

/** Every fourth grid beat, phased from the anchor when no downbeats were measured. */
private fun demotePhraseGrid(beats: List<Double>, beatSeconds: Double, anchor: Double): List<Double> {
    if (beats.isEmpty()) return emptyList()
    val anchorIndex = beats.indexOfFirst { abs(it - anchor) < beatSeconds * 0.25 }
        .takeIf { it >= 0 } ?: 0
    return beats.filterIndexed { index, _ ->
        val relative = index - anchorIndex
        ((relative % AUTOMIX_BEATS_PER_BAR) + AUTOMIX_BEATS_PER_BAR) % AUTOMIX_BEATS_PER_BAR == 0
    }
}

/** Phrase starts at every [AUTOMIX_BARS_PER_PHRASE] bar lines. */
private fun phraseLinesFrom(barLines: List<Double>): List<Double> {
    if (barLines.isEmpty()) return emptyList()
    return barLines.filterIndexed { index, _ -> index % AUTOMIX_BARS_PER_PHRASE == 0 }
}

private fun roundMillis(value: Double): Double = floor(value * 1000.0 + 0.5) / 1000.0
