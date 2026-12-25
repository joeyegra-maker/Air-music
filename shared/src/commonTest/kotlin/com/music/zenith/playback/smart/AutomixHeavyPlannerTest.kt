package com.music.zenith.playback.smart

import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Planner tests with sample heavy-analysis data: real UVR MDX-Net output is
 * cached as HeavyTrackAnalysis curves, then merged into TrackAnalysis through
 * [withHeavyAnalysis], the same path the phone uses.
 */
class AutomixHeavyPlannerTest {

    private fun track(
        id: String,
        bpm: Double,
        duration: Double = 200.0,
        confidence: Double = 0.9,
        audibleStart: Double = 0.5,
    ): TrackAnalysis {
        val beat = 60.0 / bpm
        val downbeats = generateSequence(audibleStart) { it + 4 * beat }
            .takeWhile { it < duration - 1.0 }
            .toList()
        val phrases = downbeats.filterIndexed { index, _ -> index % 8 == 0 }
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
            contentEndTime = duration - 2.0,
            energyCurve = energy,
            vocalProbability = 0.1,
        )
    }

    /** Sample heavy output: 4 Hz curves over [duration], all values 0..1. */
    private fun heavy(
        id: String,
        duration: Double = 200.0,
        vocal: (Double) -> Double,
        bass: (Double) -> Double = { 0.5 },
        drum: (Double) -> Double = { 0.5 },
        model: String = "UVR-MDX-NET-Voc_FT",
    ): HeavyTrackAnalysis {
        val frameRate = 4.0
        val frames = (duration * frameRate).toInt()
        val times = (0 until frames).map { it / frameRate }
        val vocalValues = times.map { vocal(it).coerceIn(0.0, 1.0) }
        val bassValues = times.map { bass(it).coerceIn(0.0, 1.0) }
        val drumValues = times.map { drum(it).coerceIn(0.0, 1.0) }
        return HeavyTrackAnalysis(
            version = HEAVY_AUTOMIX_VERSION,
            trackId = id,
            duration = duration,
            frameRate = frameRate,
            vocalActivity = vocalValues,
            drumEnergy = drumValues,
            bassEnergy = bassValues,
            sections = summariseHeavySections(vocalValues, drumValues, bassValues, frameRate),
            model = model,
            accelerator = "cpu",
        )
    }

    @BeforeTest
    fun clearCaches() = AutomixBeatGridCache.clear()

    @Test
    fun heavyVocalMapMovesTheExitIntoAVocalGap() {
        val baseOut = track("out", 120.0)
        val baseNext = track("next", 120.0)
        // Outgoing vocal runs through the final phrase; quiet earlier.
        val out = baseOut.withHeavyAnalysis(
            heavy("out", vocal = { t -> if (t >= 180.0) 0.9 else 0.05 }),
        )
        val next = baseNext.withHeavyAnalysis(
            heavy("next", vocal = { _ -> 0.05 }),
        )
        assertTrue(out.vocalAnalysisPath.startsWith("heavy-ai:"), "path was ${out.vocalAnalysisPath}")
        assertNotNull(out.vocalActivityMask.firstOrNull())
        assertEquals(out.energyCurve.size, out.vocalActivityMask.size)

        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertTrue(
            plan.transitionEnd < 180.0,
            "heavy map should keep the exit before the sung final phrase, got ${plan.transitionEnd}",
        )
        assertTrue(
            baseOut.phraseBoundaries.any { abs(it - plan.transitionEnd) < 1e-6 },
            "exit must stay on a phrase boundary",
        )
        assertTrue(plan.vocalOverlap <= VOCAL_CLASH_TOLERANCE + 1e-6)
        assertEquals(0.0, plan.outgoingVocalDuck, 1e-6, "quiet overlap needs no vocal duck")
        assertTrue(plan.vocalAnalysisPath.startsWith("heavy-ai:"), "plan path ${plan.vocalAnalysisPath}")
    }

    @Test
    fun heavyVocalClashShortensTheBlendAndDucksTheOutgoingVocal() {
        val out = track("out", 120.0).withHeavyAnalysis(heavy("out", vocal = { _ -> 0.9 }))
        val next = track("next", 120.0).withHeavyAnalysis(heavy("next", vocal = { _ -> 0.9 }))
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertEquals(16, plan.transitionBeats, "heavy vocal-on-vocal clash drops to 4 bars")
        assertTrue(plan.vocalOverlap > 0.5, "clash strength ${plan.vocalOverlap}")
        assertTrue(plan.outgoingVocalDuck > 0.5, "outgoing vocal duck ${plan.outgoingVocalDuck}")
        assertTrue(plan.vocalAnalysisPath.startsWith("heavy-ai:"))
    }

    @Test
    fun heavyBassEnvelopeDrivesTheBeatAlignedBassSwap() {
        // Both tracks sing, so the overlap is 4 bars (8 s = 16 beats at 120 BPM).
        // With identical vocal maps the exit stays at the latest phrase, 192.5 s,
        // and the transition starts at 184.5 s. Outgoing bass stops 5 s in; the
        // incoming bass starts 5 s after its cue at 0.5 s. The swap lands near
        // beat 8 of 16.
        val out = track("out", 120.0).withHeavyAnalysis(
            heavy(
                id = "out",
                vocal = { _ -> 0.9 },
                bass = { t -> if (t < 184.5 + 5.0) 1.0 else 0.0 },
            ),
        )
        val next = track("next", 120.0).withHeavyAnalysis(
            heavy(
                id = "next",
                vocal = { _ -> 0.9 },
                bass = { t -> if (t >= 0.5 + 5.0) 1.0 else 0.0 },
            ),
        )
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertEquals(16, plan.transitionBeats)
        assertTrue(plan.bassSwap, "heavy bass coverage enables the bass swap")
        assertEquals(10.0 / 16.0, plan.bassSwapFraction, 0.08, "swap fraction ${plan.bassSwapFraction}")
        // The drum envelope is present and feeds the section summaries.
        assertTrue(out.lowEnergyCurve.isNotEmpty())
        assertTrue(out.withHeavyAnalysis(heavy("out", vocal = { _ -> 0.9 })).lowEnergyCurve.isNotEmpty())
    }

    @Test
    fun invalidOrMissingHeavyDataFallsBackToTheExistingPaths() {
        val plain = track("light", 120.0).copy(
            vocalActivityMask = track("light", 120.0).energyCurve.map { 0.05 },
        )
        val painted = plain.withHeavyAnalysis(heavy("other", vocal = { _ -> 0.9 }))
        assertSame(plain, painted, "heavy data for another track must not be applied")
        assertEquals("light-ai", plain.vocalPathLabel())

        val empty = TrackAnalysis(trackId = "empty")
        assertEquals("heuristic", empty.vocalPathLabel())

        val out = track("out", 120.0).copy(
            vocalActivityMask = track("out", 120.0).energyCurve.map { 0.05 },
        )
        val next = track("next", 120.0).copy(
            vocalActivityMask = track("next", 120.0).energyCurve.map { 0.05 },
        )
        val plan = assertNotNull(planAutomixV2(out, next, 200.0, 200.0))
        assertEquals("light-ai", plan.vocalAnalysisPath)
        assertEquals(0.0, plan.outgoingVocalDuck, 1e-6)
    }

    @Test
    fun heavySectionSummaryCoversTheWholeTrack() {
        val sample = heavy("sections", vocal = { t -> if (t < 100.0) 0.8 else 0.1 })
        assertTrue(sample.isUsableFor("sections"))
        assertTrue(sample.sections.size >= 24, "8 s sections over 200 s: ${sample.sections.size}")
        val first = sample.sections.first()
        val last = sample.sections.last()
        assertTrue(first.vocal > 0.7)
        assertTrue(last.vocal < 0.2)
        assertEquals(0.0, first.startSeconds, 1e-9)
        assertTrue(abs(last.endSeconds - 200.0) < 0.5)
    }
}
