/*
 * AutoMix v2: DJ-style transition planner.
 *
 * Ports the useful ideas of VertexSelection/automix-engine (LGPL-2.1) into
 * Zenith's Kotlin planner. The Python engine is an offline renderer: it finds
 * a beat grid, maps a fixed number of beats between the two songs, tempo-
 * matches the incoming one so the beats stay in sync, and chooses cue points
 * on musical phrase boundaries while keeping vocals out of each other's way.
 *
 * On Android none of that Python runs. Zenith already analyzes tempo, beats
 * and vocal activity per track (TrackAnalysis); this planner consumes that
 * evidence and emits a TransitionPlan that CrossfadeController renders.
 */

package com.music.zenith.playback.smart

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Beats in the default AutoMix v2 overlap: 8 bars of 4/4, like automix-engine's 32 pulses. */
const val AUTOMIX_V2_OVERLAP_BARS = 8

/** Shorter fallback overlap when a vocal clash or the song's end needs room. */
const val AUTOMIX_V2_SHORT_OVERLAP_BARS = 4

/** The outgoing song keeps at least this fraction of itself before any mix starts. */
const val AUTOMIX_V2_MIN_EXIT_FRACTION = 0.55

/** Audio left untouched after the mix ends on the outgoing track. */
const val AUTOMIX_V2_MIN_TAIL_SECONDS = 4.0

/** Decks must have this much music either side of the planned overlap. */
const val AUTOMIX_V2_CLEARANCE_SECONDS = 5.0

/**
 * The tempo relationship between two beat grids, already octave-folded and
 * clamped to the natural stretch window.
 */
data class AutomixTempoAlignment(
    /** Outgoing tempo, the one the overlap is built on. */
    val outgoingBpm: Double,
    /** Incoming tempo folded into the outgoing octave, before stretching. */
    val incomingBpm: Double,
    /** Speed factor for the incoming track during the overlap (1.0 = unchanged). */
    val incomingPlaybackRate: Double,
    /** The outgoing audible deck is never retempoed. */
    val outgoingPlaybackRate: Double = 1.0,
    /** Incoming tempo after stretching; equals [outgoingBpm] on a valid mix. */
    val matchedIncomingBpm: Double,
    /** True when the incoming track is being sped up, false when slowed or unchanged. */
    val incomingSpeedsUp: Boolean,
) {
    /** How much faster a source second of incoming audio is consumed per wall-clock second. */
    val mediaRatio: Double get() = incomingPlaybackRate / outgoingPlaybackRate
}

/**
 * Aligns the incoming grid to the outgoing grid inside the stretch window.
 *
 * Tempo is folded by octaves first (a 63 BPM track counts against 126 BPM),
 * then the incoming track is stretched toward the outgoing tempo. If the
 * needed rate falls outside [MIN_INCOMING_RATE]..[MAX_INCOMING_RATE] the pair
 * is not beat-matched and this returns null, so the caller can fall back to a
 * filter transition or a plain equal-power crossfade.
 */
fun alignAutomixV2Tempo(
    outgoing: AutomixBeatGrid,
    incoming: AutomixBeatGrid,
    minRate: Double = MIN_INCOMING_RATE,
    maxRate: Double = MAX_INCOMING_RATE,
): AutomixTempoAlignment? {
    if (!outgoing.bpm.isFinite() || !incoming.bpm.isFinite()) return null
    if (outgoing.bpm < MIN_BPM || outgoing.bpm > MAX_BPM) return null
    if (incoming.bpm < MIN_BPM || incoming.bpm > MAX_BPM) return null
    val aligned = alignTempoOctave(outgoing.bpm, incoming.bpm)
    if (!aligned.isFinite() || aligned <= 0.0) return null
    val rawRate = outgoing.bpm / aligned
    if (!rawRate.isFinite() || rawRate <= 0.0) return null
    if (rawRate < minRate - 1e-9 || rawRate > maxRate + 1e-9) return null
    val rate = (rawRate * 10000.0).roundToInt() / 10000.0
    return AutomixTempoAlignment(
        outgoingBpm = outgoing.bpm,
        incomingBpm = aligned,
        incomingPlaybackRate = rate,
        outgoingPlaybackRate = 1.0,
        matchedIncomingBpm = aligned * rate,
        incomingSpeedsUp = rate > 1.0,
    )
}

/**
 * Plans one AutoMix v2 transition from the stored analyses, or null when the
 * evidence cannot support a beat-matched phrase mix (so the caller keeps the
 * existing filter ride / plain crossfade fallback).
 *
 * The method follows automix-engine:
 *  - both tracks need a trusted beat grid;
 *  - tempo is matched by gently stretching the incoming track;
 *  - the outgoing exit lands on a phrase boundary near the end of the song,
 *    never starting before [AUTOMIX_V2_MIN_EXIT_FRACTION] of the track;
 *  - the overlap is whole 4/4 bars (8 bars by default, shrinking when the
 *    song is short or there is no room);
 *  - the incoming track enters on its own downbeat/phrase line so beats stay
 *    aligned for the whole overlap.
 */
fun planAutomixV2(
    analysis: TrackAnalysis,
    nextAnalysis: TrackAnalysis,
    length: Double,
    nextLength: Double,
): TransitionPlan? {
    if (!length.isFinite() || length <= 0.0) return null
    if (!nextLength.isFinite() || nextLength <= 0.0) return null
    if (analysis.bpm < MIN_BPM || analysis.bpm > MAX_BPM) return null
    if (nextAnalysis.bpm < MIN_BPM || nextAnalysis.bpm > MAX_BPM) return null
    if (analysis.beatConfidence.orZero() < MIN_BEATMATCH_CONFIDENCE) return null
    if (nextAnalysis.beatConfidence.orZero() < MIN_BEATMATCH_CONFIDENCE) return null

    val outgoing = automixBeatGrid(analysis, preferHead = false) ?: return null
    val incoming = automixBeatGrid(nextAnalysis, preferHead = true) ?: return null
    if (!outgoing.trusted || !incoming.trusted) return null
    val tempo = alignAutomixV2Tempo(outgoing, incoming) ?: return null

    val contentEnd = analysis.contentEndTime
        .takeIf { it.isFinite() && it > 0.0 && it <= length } ?: length
    val usableEnd = min(length, contentEnd)
    val audibleStart = audibleStartOf(nextAnalysis)
    val minStart = max(AUTOMIX_V2_CLEARANCE_SECONDS, AUTOMIX_V2_MIN_EXIT_FRACTION * length)
    val latestExit = usableEnd - AUTOMIX_V2_MIN_TAIL_SECONDS
    val latestIncoming = latestIncomingCue(nextLength)

    val incomingCue = chooseV2IncomingCue(incoming, audibleStart, latestIncoming)
    if (incomingCue == null || incomingCue < 0.0) return null

    var bars = AUTOMIX_V2_OVERLAP_BARS
    var exit: Double? = null
    var overlapBeats = 0
    var overlapSeconds = 0.0
    while (bars >= 1) {
        val candidateOverlap = bars * AUTOMIX_BEATS_PER_BAR * outgoing.beatSeconds
        val candidateExit = chooseV2Exit(outgoing, minStart, latestExit, candidateOverlap)
        if (candidateExit != null) {
            val incomingResume = incomingCue + candidateOverlap * tempo.incomingPlaybackRate
            if (incomingResume + AUTOMIX_V2_CLEARANCE_SECONDS <= nextLength) {
                exit = candidateExit
                overlapBeats = bars * AUTOMIX_BEATS_PER_BAR
                overlapSeconds = candidateOverlap
                break
            }
        }
        bars = when (bars) {
            AUTOMIX_V2_OVERLAP_BARS -> AUTOMIX_V2_SHORT_OVERLAP_BARS
            4 -> 2
            2 -> 1
            else -> 0
        }
    }
    val plannedExit = exit ?: return null
    val transitionStart = plannedExit - overlapSeconds
    if (transitionStart < minStart - 1e-6) return null
    if (transitionStart < AUTOMIX_V2_CLEARANCE_SECONDS) return null
    if (plannedExit > length + 1e-6) return null

    val incomingHandoff = min(
        nextLength - AUTOMIX_V2_CLEARANCE_SECONDS,
        incomingCue + overlapSeconds * tempo.incomingPlaybackRate,
    )
    return TransitionPlan(
        markerVisible = true,
        transitionStart = transitionStart,
        transitionEnd = plannedExit,
        fadeSeconds = overlapSeconds,
        handoffStartSeconds = 0.0,
        handoffDuration = overlapSeconds,
        incomingCueTime = incomingCue,
        incomingHandoffTime = max(incomingCue, incomingHandoff),
        incomingPlaybackRate = tempo.incomingPlaybackRate,
        outgoingPlaybackRate = 1.0,
        pickupSeconds = audibleStart,
        transitionBeats = overlapBeats,
        bassSwap = false,
        handoffFraction = HANDOFF_FRACTION,
        bedPosition = BED_POSITION,
        bassSwapFraction = 0.7,
        filterSweep = 0.0,
        filterVariant = FilterTransitionVariant.SWEEP,
        vocalOverlap = 0.0,
        outgoingBpm = tempo.outgoingBpm,
        incomingBpm = tempo.incomingBpm,
        beatSeconds = outgoing.beatSeconds,
        phaseLock = false,
        echoSeconds = 0.0,
        transitionStyle = TransitionStyle.DJ_BLEND,
        reason = "automix-v2",
    )
}

/**
 * The latest musical line (phrase boundary first, then downbeat, then beat)
 * inside the exit window. Choosing the latest line near the end keeps the mix
 * at the end of the song instead of cutting it short with a fixed timer; when
 * no line fits, the caller falls back to the existing planner.
 */
private fun chooseV2Exit(
    outgoing: AutomixBeatGrid,
    minStart: Double,
    latestExit: Double,
    overlapSeconds: Double,
): Double? {
    val earliest = minStart + overlapSeconds
    if (!earliest.isFinite() || !latestExit.isFinite() || latestExit + 1e-6 < earliest) return null
    fun latestWithin(lines: List<Double>): Double? =
        lines.filter { it.isFinite() && it >= earliest - 1e-6 && it <= latestExit + 1e-6 }.maxOrNull()
    return latestWithin(outgoing.phraseBoundaries)
        ?: latestWithin(outgoing.downbeats)
        ?: latestWithin(outgoing.beats)
}

/**
 * Where the incoming track enters: its first phrase line near the audible
 * start, otherwise its first downbeat, and never deeper than a quarter of the
 * song ([latestIncomingCue]). A downbeat entry keeps the two beat grids in
 * phase once the incoming rate is matched.
 */
private fun chooseV2IncomingCue(
    incoming: AutomixBeatGrid,
    audibleStart: Double,
    latest: Double,
): Double? {
    if (!latest.isFinite() && latest != Double.POSITIVE_INFINITY) return null
    if (latest < 0.0) return null
    val halfBeat = incoming.beatSeconds * 0.5
    val from = audibleStart - halfBeat
    val phraseWindowEnd = min(latest, audibleStart + AUTOMIX_BARS_PER_PHRASE * AUTOMIX_BEATS_PER_BAR * incoming.beatSeconds)
    incoming.phraseBoundaries
        .firstOrNull { it.isFinite() && it >= from && it <= phraseWindowEnd }
        ?.let { return it }
    val downbeatWindowEnd = min(latest, audibleStart + 2 * AUTOMIX_BEATS_PER_BAR * incoming.beatSeconds)
    incoming.downbeats
        .firstOrNull { it.isFinite() && it >= from && it <= downbeatWindowEnd }
        ?.let { return it }
    incoming.beats
        .firstOrNull { it.isFinite() && it >= from && it <= min(latest, audibleStart + AUTOMIX_BEATS_PER_BAR * incoming.beatSeconds) }
        ?.let { return it }
    return audibleStart.coerceIn(0.0, latest)
}
