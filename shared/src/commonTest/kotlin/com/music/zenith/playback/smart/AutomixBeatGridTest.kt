package com.music.zenith.playback.smart

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AutomixBeatGridTest {

    private fun analysis(
        id: String = "t1",
        bpm: Double = 120.0,
        confidence: Double = 0.9,
        downbeats: List<Double> = emptyList(),
        phrases: List<Double> = emptyList(),
        duration: Double = 200.0,
        firstBeat: Double = 0.5,
    ) = TrackAnalysis(
        status = TrackAnalysis.STATUS_READY,
        trackId = id,
        duration = duration,
        bpm = bpm,
        beatInterval = 60.0 / bpm,
        beatConfidence = confidence,
        downbeats = downbeats,
        phraseBoundaries = phrases,
        firstBeat = firstBeat,
    )

    @BeforeTest
    fun clearCache() = AutomixBeatGridCache.clear()

    @Test
    fun gridCarriesTempoBeatsBarsAndPhrases() {
        val grid = assertNotNull(automixBeatGrid(analysis(bpm = 120.0)))
        assertEquals(120.0, grid.bpm)
        assertEquals(0.5, grid.beatSeconds, 1e-9)
        assertTrue(grid.trusted)
        // Beats start at the anchor and stay a beat apart.
        assertEquals(0.5, grid.beats.first(), 1e-6)
        assertEquals(0.5, grid.beats[1] - grid.beats[0], 1e-6)
        // No measured downbeats: bars are every fourth beat from the anchor.
        assertEquals(0.5, grid.downbeats.first(), 1e-6)
        assertEquals(2.5, grid.downbeats[1], 1e-6)
        // Phrases are every 8 bars (32 beats = 16 s at 120 BPM).
        assertEquals(0.5, grid.phraseBoundaries.first(), 1e-6)
        assertEquals(16.5, grid.phraseBoundaries[1], 1e-6)
    }

    @Test
    fun measuredDownbeatsAndPhrasesAreKept() {
        val downbeats = listOf(0.5, 2.5, 4.5, 6.5)
        val phrases = listOf(0.5, 8.5)
        val grid = assertNotNull(
            automixBeatGrid(analysis(downbeats = downbeats, phrases = phrases, duration = 12.0)),
        )
        assertEquals(downbeats, grid.downbeats)
        assertTrue(grid.phraseBoundaries.containsAll(phrases))
    }

    @Test
    fun gridIsCachedForAnUnchangedAnalysis() {
        val source = analysis(id = "cached")
        val first = automixBeatGrid(source)
        val second = automixBeatGrid(source)
        assertNotNull(first)
        assertSame(first, second)
        assertEquals(1, AutomixBeatGridCache.misses)
        assertEquals(1, AutomixBeatGridCache.hits)
        assertEquals(1, AutomixBeatGridCache.size())
    }

    @Test
    fun changedTempoMissesTheCache() {
        val first = automixBeatGrid(analysis(id = "changing", bpm = 120.0))
        val second = automixBeatGrid(analysis(id = "changing", bpm = 124.0))
        assertNotNull(first)
        assertNotNull(second)
        assertEquals(124.0, second.bpm)
        assertEquals(2, AutomixBeatGridCache.size())
    }

    @Test
    fun missingOrUnusableTempoProducesNoGrid() {
        assertNull(automixBeatGrid(TrackAnalysis(trackId = "none")))
        assertNull(automixBeatGrid(analysis(id = "slow", bpm = 10.0)))
        assertNull(automixBeatGrid(analysis(id = "fast", bpm = 999.0)))
    }

    @Test
    fun lowConfidenceGridIsBuiltButNotTrusted() {
        val grid = assertNotNull(automixBeatGrid(analysis(id = "guess", confidence = 0.05)))
        assertTrue(!grid.trusted)
        assertEquals(0.05, grid.confidence)
    }
}
