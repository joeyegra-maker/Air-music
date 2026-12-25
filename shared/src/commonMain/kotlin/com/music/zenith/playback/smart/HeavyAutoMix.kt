/*
 * Heavy on-device AutoMix analysis: the per-track output of the UVR MDX-Net
 * vocal separation stage (UVR-MDX-NET-Voc_FT, MIT licence; see
 * AUTOMIX_AI_MODELS.md).
 *
 * The heavy stage runs ahead of time for queued tracks, in chunks, and caches
 * one compact analysis per track on disk. The planner consumes it through the
 * same TrackAnalysis fields the light path already uses: the vocal map replaces
 * the vocal activity mask and the separated bass envelope replaces the
 * low-energy curve, so every existing vocal-gap and bass-swap rule works on
 * real separation output instead of the DSP heuristic.
 */

package com.music.zenith.playback.smart

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Bump when the analysis math or stored fields change; cache keys include it. */
const val HEAVY_AUTOMIX_VERSION = 1

/** Energy summary for one time section of a track, all values 0..1. */
@Serializable
data class HeavySectionEnergy(
    val startSeconds: Double,
    val endSeconds: Double,
    val vocal: Double,
    val drum: Double,
    val bass: Double,
    val overall: Double,
)

/**
 * Cached heavy analysis for one track.
 *
 * Curves are sampled at [frameRate] frames per second (44.1 kHz / 1024 =
 * 43.07 Hz, one MDX-Net STFT hop per frame) and run from track time 0 to the
 * end of the track. [sections] summarise the same curves in fixed blocks for
 * quick structural checks.
 */
@Serializable
data class HeavyTrackAnalysis(
    val version: Int = HEAVY_AUTOMIX_VERSION,
    val trackId: String = "",
    val duration: Double = 0.0,
    val frameRate: Double = 0.0,
    /** Vocal-stem energy in the vocal band, relative to the mix, 0..1. */
    val vocalActivity: List<Double> = emptyList(),
    /** Instrumental (mixture minus vocal stem) energy in the drum band, 0..1. */
    val drumEnergy: List<Double> = emptyList(),
    /** Instrumental energy in the bass band, 0..1. */
    val bassEnergy: List<Double> = emptyList(),
    val sections: List<HeavySectionEnergy> = emptyList(),
    /** Model that produced this analysis, for logs and the planner path label. */
    val model: String = "",
    /** Where the model ran: "nnapi+cpu", "cpu", ... */
    val accelerator: String = "",
    val createdAtMillis: Long = 0L,
) {
    /** Whether this entry has usable curves for [trackId] on the current schema. */
    fun isUsableFor(id: String): Boolean =
        version == HEAVY_AUTOMIX_VERSION &&
            trackId == id &&
            frameRate.isFinite() && frameRate > 0.0 &&
            vocalActivity.isNotEmpty() &&
            vocalActivity.size == bassEnergy.size &&
            vocalActivity.size == drumEnergy.size
}

/** Linear interpolation into a heavy curve at [time] seconds, clamped to the ends. */
fun sampleHeavyCurve(values: List<Double>, frameRate: Double, time: Double): Double {
    if (values.isEmpty() || !frameRate.isFinite() || frameRate <= 0.0 || !time.isFinite()) return 0.0
    val position = (time * frameRate).coerceIn(0.0, (values.size - 1).toDouble())
    val lower = position.toInt()
    val upper = (lower + 1).coerceAtMost(values.size - 1)
    val fraction = position - lower
    val value = values[lower] * (1.0 - fraction) + values[upper] * fraction
    return if (value.isFinite()) value.coerceIn(0.0, 1.0) else 0.0
}

/** Vocal activity at [time] from the heavy map. */
fun HeavyTrackAnalysis.vocalAt(time: Double): Double =
    sampleHeavyCurve(vocalActivity, frameRate, time)

/** Separated bass energy at [time]. */
fun HeavyTrackAnalysis.bassAt(time: Double): Double =
    sampleHeavyCurve(bassEnergy, frameRate, time)

/** Separated drum energy at [time]. */
fun HeavyTrackAnalysis.drumAt(time: Double): Double =
    sampleHeavyCurve(drumEnergy, frameRate, time)

/**
 * Feeds a heavy analysis into a normal [TrackAnalysis] for the AutoMix v2
 * planner. The heavy vocal map wins over both the light open-unmix mask and the
 * heuristic mask; the separated bass envelope becomes the low-energy curve so
 * the bass swap lands where the bass actually changes hands. The path label
 * records that the heavy model ran, so logs and the UI can tell the paths apart.
 */
fun TrackAnalysis.withHeavyAnalysis(heavy: HeavyTrackAnalysis): TrackAnalysis {
    if (!heavy.isUsableFor(trackId)) return this
    val times = energyCurve.map { it.time }
    if (times.isEmpty()) {
        return copy(
            vocalActivityMask = heavy.vocalActivity,
            vocalAnalysisPath = "heavy-ai:${heavy.model.ifBlank { "mdx" }}",
        )
    }
    val mask = times.map { heavy.vocalAt(it) }
    val low = times.map { EnergySample(it, heavy.bassAt(it)) }
    return copy(
        vocalActivityMask = mask,
        lowEnergyCurve = low,
        vocalAnalysisPath = "heavy-ai:${heavy.model.ifBlank { "mdx" }}",
    )
}

/** Label for logs: what actually produced this analysis's vocal map. */
fun TrackAnalysis.vocalPathLabel(): String = when {
    vocalAnalysisPath.isNotBlank() -> vocalAnalysisPath
    vocalActivityMask.isEmpty() -> "heuristic"
    else -> "light-ai"
}

/** Builds fixed-length section summaries (8 s by default) from frame curves. */
fun summariseHeavySections(
    vocal: List<Double>,
    drum: List<Double>,
    bass: List<Double>,
    frameRate: Double,
    sectionSeconds: Double = 8.0,
): List<HeavySectionEnergy> {
    if (vocal.isEmpty() || frameRate <= 0.0 || sectionSeconds <= 0.0) return emptyList()
    val perSection = (sectionSeconds * frameRate).roundToInt().coerceAtLeast(1)
    val sections = ArrayList<HeavySectionEnergy>()
    var start = 0
    while (start < vocal.size) {
        val end = (start + perSection).coerceAtMost(vocal.size)
        var v = 0.0
        var d = 0.0
        var b = 0.0
        for (i in start until end) {
            v += vocal.getOrElse(i) { 0.0 }
            d += drum.getOrElse(i) { 0.0 }
            b += bass.getOrElse(i) { 0.0 }
        }
        val count = (end - start).coerceAtLeast(1)
        v /= count
        d /= count
        b /= count
        sections += HeavySectionEnergy(
            startSeconds = start / frameRate,
            endSeconds = end / frameRate,
            vocal = v,
            drum = d,
            bass = b,
            overall = (v + d + b) / 3.0,
        )
        start = end
    }
    return sections
}
