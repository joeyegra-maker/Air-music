/*
 * Heavy on-device vocal separation with UVR-MDX-NET-Voc_FT (Ultimate Vocal
 * Remover, MIT licence -- see AUTOMIX_AI_MODELS.md).
 *
 * One chunk is 5.9 s of 44.1 kHz audio. The native front end computes the
 * exact STFT the model was trained on; ONNX Runtime runs the network on the
 * phone. The model predicts the vocal stem spectrogram and the instrumental is
 * the mixture minus that stem, which is where the drum and bass envelopes come
 * from. No iSTFT is needed because AutoMix only reads energy curves.
 *
 * Acceleration: tries NNAPI (with ONNX Runtime's CPU fallback for unsupported
 * nodes) first, then plain multi-threaded CPU. A Pixel 6 has no Qualcomm DSP,
 * so NNAPI/CPU are the only paths there. Results are validated on every chunk;
 * an invalid NNAPI result permanently falls back to a CPU session for this
 * process. If the model file is absent or inference fails, the caller keeps the
 * light open-unmix mask or the DSP heuristic.
 */

package com.music.zenith.playback.smart

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.sqrt

class HeavyVocalSeparator(
    /** Resolved lazily; empty or missing path means "no heavy model". */
    private val modelPath: () -> String,
    private val inferenceThreads: () -> Int,
    /** Whether NNAPI may be attempted. Ignored on non-Android hosts. */
    private val preferNnapi: () -> Boolean = { true },
) {
    data class ChunkCurves(
        val vocal: FloatArray,
        val drum: FloatArray,
        val bass: FloatArray,
    )

    private class SessionHolder(
        val session: OrtSession,
        val accelerator: String,
        val threads: Int,
        val nnapi: Boolean,
    )

    @Volatile private var holder: SessionHolder? = null
    @Volatile private var nnapiDisabled = false
    private val lock = Any()

    /** Where the last successful (or failed) inference ran, for logs/UI. */
    @Volatile var accelerator: String = "cpu"
        private set

    @Volatile var lastError: String? = null
        private set

    private val directBuffer: ByteBuffer by lazy {
        ByteBuffer
            .allocateDirect(4 * MdxStft.DIM_F * MdxStft.DIM_T * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
    }

    private fun createSession(threads: Int, nnapi: Boolean): SessionHolder? {
        val path = runCatching { File(modelPath()) }.getOrNull()
        if (path == null || !path.exists() || path.length() <= 0L) {
            lastError = "heavy model not downloaded"
            return null
        }
        var options: OrtSession.SessionOptions? = null
        return runCatching {
            options = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threads)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                // Same reason as the other trackers: avoid retaining a large
                // native arena for the whole life of a backgrounded player.
                setCPUArenaAllocator(false)
                setMemoryPatternOptimization(false)
                if (nnapi) {
                    // ORT's Android artifact exposes addNnapi(); invoked
                    // reflectively so the shared desktop build compiles
                    // against the same source tree.
                    val method = javaClass.methods.firstOrNull { it.name == "addNnapi" }
                        ?: throw IllegalStateException("NNAPI API not present in this ONNX Runtime")
                    method.invoke(this)
                }
            }
            OrtEnvironment.getEnvironment().createSession(path.absolutePath, options!!).let { session ->
                SessionHolder(session, if (nnapi) "nnapi+cpu" else "cpu", threads, nnapi)
            }
        }.onFailure {
            lastError = "session create failed: ${it.javaClass.simpleName}: ${it.message}"
            runCatching { options?.close() }
        }.getOrNull()
    }

    private fun session(): SessionHolder? {
        val threads = inferenceThreads().coerceAtLeast(1)
        holder?.takeIf { it.threads == threads && !(nnapiDisabled && it.nnapi) }?.let { return it }
        synchronized(lock) {
            holder?.takeIf { it.threads == threads && !(nnapiDisabled && it.nnapi) }?.let { return it }
            runCatching { holder?.session?.close() }
            holder = null
            val prefer = preferNnapi() && !nnapiDisabled
            var created = if (prefer) createSession(threads, nnapi = true) else null
            if (created == null) {
                nnapiDisabled = true
                created = createSession(threads, nnapi = false)
            }
            holder = created
            created?.let { accelerator = it.accelerator }
            return created
        }
    }

    /** Drops the NNAPI session after a bad result and builds a CPU one. */
    private fun fallbackToCpu() {
        synchronized(lock) {
            if (!nnapiDisabled) {
                AnalysisLog.warn("Heavy vocal model: NNAPI output invalid, switching to CPU", null)
                nnapiDisabled = true
            }
            runCatching { holder?.session?.close() }
            holder = null
        }
    }

    /**
     * Analyzes one chunk of mono 44.1 kHz audio (at most [MdxStft.CHUNK_SAMPLES]
     * samples). Returns 256-frame curves or null when the heavy path cannot run.
     */
    fun analyzeChunk(mono: FloatArray): ChunkCurves? {
        if (!MdxStft.available) {
            lastError = "MDX STFT native library unavailable"
            return null
        }
        val started = System.currentTimeMillis()
        val spectrum = FloatArray(MdxStft.SPECTROGRAM_FLOATS)
        val frames = MdxStft.spectrogram(mono, spectrum)
        if (frames != MdxStft.DIM_T) {
            lastError = "MDX STFT returned $frames frames"
            return null
        }
        var active = session()
        if (active == null) return null
        var result = runInference(active, spectrum)
        if (result == null && active.nnapi) {
            fallbackToCpu()
            active = session()
            if (active != null) {
                lastError = null
                result = runInference(active, spectrum)
            }
        }
        if (result != null) {
            accelerator = active?.accelerator ?: accelerator
            AnalysisLog.warn(
                "heavy vocal chunk ${frames} frames in ${System.currentTimeMillis() - started}ms " +
                    "on ${active?.accelerator}",
            )
        }
        return result
    }

    @Suppress("UNCHECKED_CAST")
    private fun runInference(active: SessionHolder, spectrum: FloatArray): ChunkCurves? {
        return runCatching {
            val plane = MdxStft.DIM_F * MdxStft.DIM_T
            val view = directBuffer.asFloatBuffer()
            // [L_re, L_im, R_re, R_im]: the mono downmix is duplicated so both
            // stereo planes carry the same input.
            view.put(spectrum, 0, plane)
            view.put(spectrum, 0, plane)
            view.put(spectrum, plane, plane)
            view.put(spectrum, plane, plane)

            val environment = OrtEnvironment.getEnvironment()
            val shape = longArrayOf(
                1,
                4,
                MdxStft.DIM_F.toLong(),
                MdxStft.DIM_T.toLong(),
            )
            OnnxTensor.createTensor(environment, directBuffer.asFloatBuffer(), shape).use { tensor ->
                active.session.run(mapOf(active.session.inputNames.first() to tensor)).use { outputs ->
                    val output = outputs.get(0) as? OnnxTensor ?: return null
                    reduce(spectrum, output.floatBuffer)
                }
            }
        }.onFailure {
            lastError = "heavy inference failed: ${it.javaClass.simpleName}: ${it.message}"
            AnalysisLog.warn("Heavy vocal inference failed", it)
        }.getOrNull()
    }

    /**
     * Reduces the vocal-stem spectrogram to per-frame curves.
     *
     * Vocal activity is the magnitude ratio of the separated vocal stem to the
     * mix in the 200-4000 Hz voice band. Drum and bass envelopes come from the
     * instrumental residual (mix - compensate * vocal) in the 2-8 kHz and
     * 30-180 Hz bands, mapped to 0..1 like RMS level. Every band uses the left
     * channel's planes, which equal the right for the duplicated mono input.
     */
    private fun reduce(mix: FloatArray, vocalOutput: java.nio.FloatBuffer): ChunkCurves? {
        val dimF = MdxStft.DIM_F
        val dimT = MdxStft.DIM_T
        val plane = dimF * dimT
        // Unnormalized STFT power scales as amplitude^2 * (n_fft/2)^2; divide
        // it back out so the energy levels land in the dBFS-like range used by
        // the existing RMS level curves.
        val scale = 4.0 / (MDX_FFT * MDX_FFT)

        val vocalLow = binAt(200.0)
        val vocalHigh = binAt(4000.0)
        val bassLow = binAt(30.0)
        val bassHigh = binAt(180.0)
        val drumLow = binAt(2000.0)
        val drumHigh = binAt(8000.0)

        val vocal = FloatArray(dimT)
        val bass = FloatArray(dimT)
        val drum = FloatArray(dimT)

        for (frame in 0 until dimT) {
            var mixPow = 0.0
            var vocPow = 0.0
            for (bin in vocalLow..vocalHigh) {
                val base = bin * dimT + frame
                val mr = mix[base].toDouble()
                val mi = mix[plane + base].toDouble()
                val vr = vocalOutput.get(base).toDouble()
                val vi = vocalOutput.get(plane + base).toDouble()
                mixPow += mr * mr + mi * mi
                vocPow += vr * vr + vi * vi
            }
            val ratio = if (mixPow > 1e-12) sqrt(vocPow / mixPow) else 0.0
            vocal[frame] = ratio.coerceIn(0.0, 1.0).toFloat()

            var bassPow = 0.0
            for (bin in bassLow..bassHigh) {
                val base = bin * dimT + frame
                val mr = mix[base].toDouble()
                val mi = mix[plane + base].toDouble()
                val vr = vocalOutput.get(base).toDouble() * COMPENSATE
                val vi = vocalOutput.get(plane + base).toDouble() * COMPENSATE
                val ir = mr - vr
                val ii = mi - vi
                bassPow += ir * ir + ii * ii
            }
            var drumPow = 0.0
            for (bin in drumLow..drumHigh) {
                val base = bin * dimT + frame
                val mr = mix[base].toDouble()
                val mi = mix[plane + base].toDouble()
                val vr = vocalOutput.get(base).toDouble() * COMPENSATE
                val vi = vocalOutput.get(plane + base).toDouble() * COMPENSATE
                val ir = mr - vr
                val ii = mi - vi
                drumPow += ir * ir + ii * ii
            }
            bass[frame] = levelFromPower(bassPow * scale).toFloat()
            drum[frame] = levelFromPower(drumPow * scale).toFloat()
        }
        val smoothedVocal = smooth(vocal)
        val smoothedDrum = smooth(drum)
        val smoothedBass = smooth(bass)
        if (smoothedVocal.any { !it.isFinite() } ||
            smoothedDrum.any { !it.isFinite() } ||
            smoothedBass.any { !it.isFinite() }
        ) {
            lastError = "heavy model produced non-finite output"
            return null
        }
        return ChunkCurves(smoothedVocal, smoothedDrum, smoothedBass)
    }

    fun release() {
        synchronized(lock) {
            runCatching { holder?.session?.close() }
            holder = null
        }
    }

    companion object {
        /**
         * UVR-MDX-NET-Voc_FT, trained by the Ultimate Vocal Remover developers
         * (Anjok07 and aufr33). Code and weights MIT; mirrored from the
         * official UVR model repository release. It is not bundled in git or
         * the APK: the app downloads it once on first Automix use and verifies
         * this SHA-256.
         */
        const val MODEL_ASSET = "UVR-MDX-NET-Voc_FT.onnx"
        const val MODEL_URL =
            "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR-MDX-NET-Voc_FT.onnx"
        const val MODEL_SHA256 =
            "534b2070fcc7df514b13ef660dc8cbb328679c2374d04354a5c42bb14ecce111"
        const val MODEL_SIZE_BYTES = 66_762_490L
        const val MODEL_LABEL = "UVR-MDX-NET-Voc_FT"

        private const val MDX_FFT = 7680.0
        private const val COMPENSATE = 1.021

        private fun binAt(hz: Double): Int {
            val raw = hz * MDX_FFT / MdxStft.SAMPLE_RATE
            return (if (hz == 30.0 || hz == 200.0 || hz == 2000.0) ceil(raw) else floor(raw))
                .toInt()
                .coerceIn(0, MdxStft.DIM_F - 1)
        }

        private fun levelFromPower(power: Double): Double {
            if (!power.isFinite() || power <= 0.0) return 0.0
            val db = 10.0 * log10(power + 1e-12)
            return ((db + 60.0) / 60.0).coerceIn(0.0, 1.0)
        }

        private fun smooth(values: FloatArray): FloatArray {
            if (values.size < 3) return values
            val out = FloatArray(values.size)
            out[0] = values[0]
            out[values.size - 1] = values[values.size - 1]
            for (i in 1 until values.size - 1) {
                out[i] = (values[i - 1] + values[i] + values[i + 1]) / 3f
            }
            return out
        }
    }
}
