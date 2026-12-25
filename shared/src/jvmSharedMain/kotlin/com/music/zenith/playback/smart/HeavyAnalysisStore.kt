package com.music.zenith.playback.smart

import kotlinx.serialization.json.Json
import java.io.File

/**
 * Disk cache for heavy AutoMix analyses, one JSON file per track.
 *
 * The directory name includes [HEAVY_AUTOMIX_VERSION], and every entry also
 * stores the version and track id, so changing the analysis math starts a
 * clean cache instead of mixing old and new maps. Entries are tiny (a few
 * dozen kB of rounded curves), written to a temporary file and renamed so a
 * interrupted write cannot leave a half entry behind.
 */
class HeavyAnalysisStore(
    private val directoryOf: () -> File,
) {
    private val directory by lazy {
        File(directoryOf(), "heavy_automix_v$HEAVY_AUTOMIX_VERSION")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(trackId: String): HeavyTrackAnalysis? {
        if (trackId.isBlank()) return null
        val file = fileFor(trackId)
        if (!file.exists()) return null
        val decoded = runCatching {
            json.decodeFromString(HeavyTrackAnalysis.serializer(), file.readText())
        }.onFailure { AnalysisLog.warn("Discarding unreadable heavy analysis for $trackId", it) }
            .getOrNull() ?: return null
        return decoded.takeIf { it.isUsableFor(trackId) }
    }

    fun save(analysis: HeavyTrackAnalysis) {
        if (!analysis.isUsableFor(analysis.trackId)) return
        runCatching {
            directory.mkdirs()
            val target = fileFor(analysis.trackId)
            val temp = File(directory, "${target.name}.${System.nanoTime()}.part")
            temp.writeText(json.encodeToString(HeavyTrackAnalysis.serializer(), analysis))
            if (!temp.renameTo(target)) {
                temp.delete()
                error("rename failed")
            }
        }.onFailure { AnalysisLog.warn("Could not save heavy analysis for ${analysis.trackId}", it) }
    }

    private fun fileFor(trackId: String): File {
        val safe = trackId.replace(Regex("[^A-Za-z0-9._-]"), "_").take(64)
        val hash = Integer.toHexString(trackId.hashCode())
        return File(directory, "${safe}_$hash.json")
    }
}
