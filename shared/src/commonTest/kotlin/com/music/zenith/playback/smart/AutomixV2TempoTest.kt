package com.music.zenith.playback.smart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutomixV2TempoTest {

    private fun grid(bpm: Double) = AutomixBeatGrid(
        trackId = "g$bpm",
        bpm = bpm,
        beatSeconds = 60.0 / bpm,
        beats = emptyList(),
        downbeats = emptyList(),
        phraseBoundaries = emptyList(),
        barsPerPhrase = AUTOMIX_BARS_PER_PHRASE,
        confidence = 0.9,
        duration = 200.0,
        source = "test",
    )

    @Test
    fun slowerIncomingTrackIsGentlySpedUpToTheOutgoingTempo() {
        val alignment = assertNotNull(alignAutomixV2Tempo(grid(120.0), grid(111.0)))
        assertEquals(120.0, alignment.outgoingBpm)
        assertEquals(111.0, alignment.incomingBpm, 1e-6)
        assertEquals(120.0 / 111.0, alignment.incomingPlaybackRate, 1e-3)
        assertEquals(1.0, alignment.outgoingPlaybackRate)
        assertTrue(alignment.incomingSpeedsUp)
        assertEquals(120.0, alignment.matchedIncomingBpm, 1e-2)
        assertTrue(alignment.incomingPlaybackRate in MIN_INCOMING_RATE..MAX_INCOMING_RATE)
    }

    @Test
    fun fasterIncomingTrackIsGentlySlowedDown() {
        val alignment = assertNotNull(alignAutomixV2Tempo(grid(120.0), grid(130.0)))
        assertEquals(120.0 / 130.0, alignment.incomingPlaybackRate, 1e-3)
        assertEquals(1.0, alignment.outgoingPlaybackRate, "the audible outgoing deck never changes speed")
        assertFalse(alignment.incomingSpeedsUp)
    }

    @Test
    fun octaveApartTempiCountAsTheSameTempo() {
        val alignment = assertNotNull(alignAutomixV2Tempo(grid(124.0), grid(62.0)))
        assertEquals(124.0, alignment.incomingBpm, 1e-6)
        assertEquals(1.0, alignment.incomingPlaybackRate, 1e-3)
        assertNotNull(alignAutomixV2Tempo(grid(62.0), grid(124.0)))
    }

    @Test
    fun tempiPastTheStretchWindowAreRefused() {
        assertNull(alignAutomixV2Tempo(grid(120.0), grid(135.0)), "12.5% short needs an 11.1% slow-down")
        assertNull(alignAutomixV2Tempo(grid(120.0), grid(105.0)), "12.5% slow needs a 14.3% speed-up")
    }

    @Test
    fun stretchIsNeverOutsideTheNaturalWindow() {
        for (incomingBpm in 90..160) {
            val alignment = alignAutomixV2Tempo(grid(120.0), grid(incomingBpm.toDouble())) ?: continue
            assertTrue(
                alignment.incomingPlaybackRate in MIN_INCOMING_RATE - 1e-9..MAX_INCOMING_RATE + 1e-9,
                "$incomingBpm BPM gave rate ${alignment.incomingPlaybackRate}",
            )
        }
    }

    @Test
    fun invalidTempoProducesNoAlignment() {
        assertNull(alignAutomixV2Tempo(grid(0.0), grid(120.0)))
        assertNull(alignAutomixV2Tempo(grid(120.0), grid(20.0)))
    }
}
