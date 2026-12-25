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

import kotlin.math.roundToInt

/** Beats in the default AutoMix v2 overlap: 8 bars of 4/4, like automix-engine's 32 pulses. */
const val AUTOMIX_V2_OVERLAP_BARS = 8

/** Shorter fallback overlap when a vocal clash or the song's end needs room. */
const val AUTOMIX_V2_SHORT_OVERLAP_BARS = 4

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
