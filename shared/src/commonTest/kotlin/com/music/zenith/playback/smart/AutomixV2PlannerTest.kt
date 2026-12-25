package com.music.zenith.playback.smart

import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutomixV2PlannerTest {

    /** A synthetic, fully analysed track on a steady 4/4 grid. */
    private fun track(
        id: String,
        bpm: Double,
        duration: Double = 200.0,
        confidence: Double = 0.9,
        audibleStart: Double = 0.5,
        phraseEveryBars: Int = 8,
        contentEnd: Double = duration - 2.0,
    ): TrackAnalysis {
        val beat = 60.0 / bpm
        val downbeats = generateSequence(audibleStart) { it + 4 * beat }
            .takeWhile { it < duration - 1.0 }
            .toList()
        val phrases = downbeats.filterIndexed { index, _ -> index % phraseEveryBars == 0 }
        val energy = (0 until (duration * 2).toInt()).map { EnergySample(it / 2.0, 1.0) }
        return TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = id,
            duration = duration,
            bpm = bpm,
            beatInterval = beat,
            beatConfidence = confidence,
            downbeats = downbeats,
            phraseBoundaries = phrases,
            firstBeat = audibleStart,
            audibleStartTime = audibleStart,
            contentEndTime = contentEnd,
            energyCurve = energy,
            vocalProbability = 0.1,
        )
    }

    @BeforeTest
    fun clearCaches() = AutomixBeatGridCache.clear()

    @Test
    fun mixExitsOnAPhraseBoundaryAndRunsWholeBars() {
        val out = track("out", 120.0)
        val next = track("next", 120.0)
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))

        assertEquals(TransitionStyle.DJ_BLEND, plan.transitionStyle)
        assertTrue(
            out.phraseBoundaries.any { abs(it - plan.transitionEnd) < 1e-6 },
            "exit ${plan.transitionEnd} should be a phrase boundary",
        )
        assertTrue(
            out.downbeats.any { abs(it - plan.transitionStart) < 1e-6 },
            "entry ${plan.transitionStart} should be a downbeat",
        )
        val bars = plan.fadeSeconds / (4 * plan.beatSeconds)
        assertEquals(bars.toInt().toDouble(), bars, 1e-6, "whole bars only, got $bars")
        assertEquals(32, plan.transitionBeats, "8 bars = 32 beats")
        assertEquals(32 * 0.5, plan.fadeSeconds, 1e-6)
        assertEquals(plan.transitionStart + plan.fadeSeconds, plan.transitionEnd, 1e-6)
        assertEquals("automix-v2", plan.reason)
        assertEquals(0.0, plan.echoSeconds)
        assertTrue(!plan.phaseLock)
        assertTrue(plan.bassSwap, "a beat-matched blend hands the low end over")
        assertEquals(0.0, plan.filterSweep, "a matched blend stays open, no filter ride")
        assertEquals(HANDOFF_FRACTION, plan.handoffFraction)
        assertTrue(plan.bassSwapFraction in 0.0..1.0)
        assertEquals(0.0, plan.handoffStartSeconds, 1e-6)
        assertEquals(plan.fadeSeconds, plan.handoffDuration, 1e-6)
    }

    @Test
    fun mixNeverStartsBeforeTheLastPartOfTheSong() {
        val out = track("out", 120.0, duration = 120.0, contentEnd = 118.0)
        val next = track("next", 120.0, duration = 120.0, contentEnd = 118.0)
        val plan = assertNotNull(planAutomixV2(out, next, 120.0, 120.0))
        assertTrue(
            plan.transitionStart >= AUTOMIX_V2_MIN_EXIT_FRACTION * 120.0 - 1e-6,
            "started at ${plan.transitionStart}s, before the 55% guard",
        )
        assertTrue(plan.transitionEnd >= plan.transitionStart + plan.fadeSeconds - 1e-6)
    }

    @Test
    fun tempoIsMatchedWithoutMovingTheOutgoingDeck() {
        val out = track("out", 120.0)
        val next = track("next", 112.0)
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertEquals(120.0 / 112.0, plan.incomingPlaybackRate, 1e-3)
        assertEquals(1.0, plan.outgoingPlaybackRate)
        assertEquals(120.0, plan.outgoingBpm, 1e-6)
        assertEquals(112.0, plan.incomingBpm, 1e-6)
        assertTrue(plan.incomingPlaybackRate in MIN_INCOMING_RATE..MAX_INCOMING_RATE)
    }

    @Test
    fun incomingTrackEntersOnItsOwnDownbeat() {
        val out = track("out", 120.0)
        val next = track("next", 120.0, audibleStart = 1.25)
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertTrue(
            next.downbeats.any { abs(it - plan.incomingCueTime) < 1e-6 },
            "incoming cue ${plan.incomingCueTime} should be a downbeat",
        )
        assertTrue(plan.incomingCueTime <= latestIncomingCue(200.0) + 1e-6)
        assertTrue(plan.incomingHandoffTime > plan.incomingCueTime)
    }

    @Test
    fun unmixableOrUncertainPairsAreLeftToTheFallback() {
        // Tempo past the stretch window.
        assertNull(planAutomixV2(track("out", 120.0), track("next", 94.0), 200.0, 200.0))
        // Grids not confident enough to beat-match.
        assertNull(
            planAutomixV2(
                track("out", 120.0, confidence = 0.3),
                track("next", 120.0, confidence = 0.9),
                200.0,
                200.0,
            ),
        )
        // No usable tempo at all.
        assertNull(planAutomixV2(TrackAnalysis(trackId = "empty"), track("next", 120.0), 200.0, 200.0))
    }

    @Test
    fun advancedPlannerRoutesAMatchedPairThroughAutomixV2() {
        val out = track("out", 120.0)
        val next = track("next", 112.0)
        val plan = planTransition(
            analysis = out,
            nextAnalysis = next,
            currentTrack = TransitionTrackInfo("out", 200_000),
            nextTrack = TransitionTrackInfo("next", 200_000),
            currentTime = 10.0,
            duration = 200.0,
            mode = CrossfadeMode.SMART,
            advanced = true,
        )
        assertEquals("before-automix-v2", plan.reason)
        assertEquals(TransitionStyle.DJ_BLEND, plan.transitionStyle)
        assertEquals(120.0 / 112.0, plan.incomingPlaybackRate, 1e-3)
        assertEquals(1.0, plan.outgoingPlaybackRate)
        assertTrue(plan.transitionStart > 10.0)
        // Before the window it has not started; at the start it has.
        val started = planTransition(
            analysis = out,
            nextAnalysis = next,
            currentTrack = TransitionTrackInfo("out", 200_000),
            nextTrack = TransitionTrackInfo("next", 200_000),
            currentTime = plan.transitionStart,
            duration = 200.0,
            mode = CrossfadeMode.SMART,
            advanced = true,
        )
        assertTrue(started.shouldStart)
        assertEquals("automix-v2", started.reason)
    }

    private fun TrackAnalysis.withVocalMask(activeFrom: Double, activeUntil: Double, level: Double = 0.85) =
        copy(
            energyCurve = energyCurve,
            vocalActivityMask = energyCurve.map {
                if (it.time >= activeFrom && it.time <= activeUntil) level else 0.0
            },
        )

    @Test
    fun exitWaitsForAVocalGapWhenTheOutgoingLyricIsStillRunning() {
        val base = track("out", 120.0)
        // Sung through the last phrase line, quiet on the phrase before it.
        val out = base.withVocalMask(activeFrom = 180.0, activeUntil = 200.0)
        val next = track("next", 120.0).withVocalMask(activeFrom = 0.0, activeUntil = 200.0, level = 0.85)
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertTrue(
            plan.transitionEnd < 180.0,
            "exit ${plan.transitionEnd} should move off the sung final phrase",
        )
        assertTrue(out.phraseBoundaries.any { abs(it - plan.transitionEnd) < 1e-6 })
        assertTrue(plan.vocalOverlap <= VOCAL_CLASH_TOLERANCE + 1e-6, "overlap ${plan.vocalOverlap} should be quiet")
    }

    @Test
    fun vocalClashShortensTheOverlapToFourBars() {
        val out = track("out", 120.0).withVocalMask(0.0, 200.0)
        val next = track("next", 120.0).withVocalMask(0.0, 200.0)
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertEquals(16, plan.transitionBeats, "a vocal-on-vocal clash drops to 4 bars")
        assertEquals(8.0, plan.fadeSeconds, 1e-6)
        assertTrue(plan.vocalOverlap > 0.5, "the renderer needs the clash strength: ${plan.vocalOverlap}")
    }

    @Test
    fun twoSungTracksWithoutAMaskUseTheConservativeOverlapValue() {
        val out = track("out", 120.0).copy(vocalProbability = 0.9)
        val next = track("next", 120.0).copy(vocalProbability = 0.9)
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertTrue(plan.vocalOverlap >= 0.5, "missing mask must not read as instrumental")
        assertTrue(plan.transitionBeats <= 16, "shorter overlap when both tracks sing")
    }

    @Test
    fun instrumentalOutroKeepsTheFullEightBarOverlap() {
        val out = track("out", 120.0).withVocalMask(0.0, 60.0, level = 0.9)
        val next = track("next", 120.0).withVocalMask(0.0, 200.0, level = 0.9)
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertEquals(32, plan.transitionBeats)
        assertEquals(0.0, plan.vocalOverlap, 1e-9)
    }

    @Test
    fun bassSwapLandsOnTheBeatWhereTheLowEndChangesHands() {
        // Both tracks sing, so the overlap drops to four bars (8s = 16 beats at
        // 120 BPM). The outgoing low end stops 10 beats in; the incoming low
        // end starts on the matching beat. The handover should land there.
        val baseOut = track("out", 120.0).withVocalMask(0.0, 200.0)
        val baseNext = track("next", 120.0).withVocalMask(0.0, 200.0)
        val coarse = planAutomixV2(baseOut, baseNext, 200.0, 200.0)
        // With identical vocal masks the exit is the latest phrase line, 192.5s.
        val transitionStart = 192.5 - 8.0
        val lowOut = (0 until 2000).map { i ->
            val t = i / 10.0
            EnergySample(t, if (t >= transitionStart + 10 * 0.5) 0.0 else 1.0)
        }
        val lowNext = (0 until 2000).map { i ->
            val t = i / 10.0
            EnergySample(t, if (t >= 0.5 + 10 * 0.5) 1.0 else 0.0)
        }
        val out = baseOut.copy(lowEnergyCurve = lowOut)
        val next = baseNext.copy(lowEnergyCurve = lowNext)
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertEquals(16, plan.transitionBeats)
        assertEquals(10.0 / 16.0, plan.bassSwapFraction, 0.06, "bass swap should land near beat 10")
        assertTrue(plan.bassSwap, "low-band coverage enables the beat-aligned bass swap")
        assertNotNull(coarse)
    }

    @Test
    fun missingOrUnsupportedAnalysisFallsBackToAPlainCrossfade() {
        val plan = planTransition(
            analysis = TrackAnalysis(),
            nextAnalysis = TrackAnalysis(),
            currentTrack = TransitionTrackInfo("a", 200_000),
            nextTrack = TransitionTrackInfo("b", 200_000),
            currentTime = 10.0,
            duration = 200.0,
            fadeSeconds = 6.0,
            mode = CrossfadeMode.SMART,
            advanced = true,
        )
        assertEquals(TransitionStyle.EQUAL_POWER, plan.transitionStyle)
        assertTrue(plan.reason.contains("plain-crossfade"), "reason was ${plan.reason}")
        assertEquals(0.0, plan.incomingPlaybackRate - 1.0, 1e-9, "fallback must not stretch")
        assertTrue(plan.fadeSeconds > 0.0)

        // A pair whose tempo cannot be stretched falls back too.
        val fallback = planTransition(
            analysis = track("out", 120.0),
            nextAnalysis = track("next", 94.0),
            currentTrack = TransitionTrackInfo("out", 200_000),
            nextTrack = TransitionTrackInfo("next", 200_000),
            currentTime = 10.0,
            duration = 200.0,
            mode = CrossfadeMode.SMART,
            advanced = true,
        )
        assertTrue(fallback.reason != "before-automix-v2")
        assertEquals(1.0, fallback.incomingPlaybackRate, 1e-9)
    }

    @Test
    fun classicPlansAreNotTouchedByAutomixV2() {
        val out = track("out", 120.0)
        val next = track("next", 112.0)
        val classic = planTransition(
            analysis = out,
            nextAnalysis = next,
            currentTrack = TransitionTrackInfo("out", 200_000),
            nextTrack = TransitionTrackInfo("next", 200_000),
            currentTime = 10.0,
            duration = 200.0,
            mode = CrossfadeMode.SMART,
            advanced = false,
        )
        assertTrue(classic.reason != "before-automix-v2")
    }
}
