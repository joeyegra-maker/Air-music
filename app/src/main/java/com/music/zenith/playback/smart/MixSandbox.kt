package com.music.zenith.playback.smart

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.music.zenith.playback.loopmix.LoopRegion
import kotlin.concurrent.thread

/**
 * Pratinjau transisi yang berdiri sendiri untuk editor mix: dua potongan audio (lagu keluar dan
 * lagu masuk) dicampur di sini mengikuti kurva fader, lalu diputar lewat AudioTrack sendiri.
 * Main player tidak disentuh sama sekali.
 */
object MixSandbox {

    const val SAMPLE_RATE = 44_100
    private const val TAG = "ZenithMixSandbox"
    private const val BLOCK_FRAMES = 2_048

    class Job(
        val out: LoopRegion,
        val inn: LoopRegion,
        /** Detik di lagu keluar tempat pratinjau mulai. */
        val outFrom: Double,
        /** Detik di lagu keluar tempat blend mulai. */
        val blendStart: Double,
        val blendLength: Double,
        /** Detik di lagu masuk yang diputar saat blend mulai. */
        val inFrom: Double,
        /** Detik lagu masuk yang masih diputar setelah blend selesai. */
        val tail: Double,
        val fadeOut: FloatArray,
        val fadeIn: FloatArray,
    ) {
        /** Lane buatan pendengar, 64 sampel 0..1 sepanjang blend; null = tidak ada. */
        var eqOut: FloatArray? = null
        var eqIn: FloatArray? = null
        var filterOut: FloatArray? = null
        var filterIn: FloatArray? = null
        var effect: FloatArray? = null
    }

    @Volatile private var generation = 0
    @Volatile private var track: AudioTrack? = null

    /** Memutar [job]; [onFinished] dipanggil (dari thread lain) bila selesai sendiri atau gagal, tidak bila di-stop. */
    @Synchronized
    fun start(job: Job, onProgress: (Float) -> Unit = {}, onFinished: () -> Unit) {
        stop()
        val mine = generation
        thread(name = "MixSandbox", isDaemon = true) {
            runCatching { play(job, mine, onProgress) }.onFailure { Log.w(TAG, "sandbox preview failed", it) }
            if (mine == generation) onFinished()
        }
    }

    @Synchronized
    fun stop() {
        generation++
        track?.let { runCatching { it.pause(); it.flush() } }
    }

    private fun play(job: Job, mine: Int, onProgress: (Float) -> Unit) {
        val rate = SAMPLE_RATE
        val minBytes = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        val audio = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(rate)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minBytes, BLOCK_FRAMES * 2 * 4 * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = audio
        try {
            audio.play()
            val lead = job.blendStart - job.outFrom
            val total = ((lead + job.blendLength + job.tail) * rate).toLong()
            val totalSeconds = total.toDouble() / rate
            val fxOut = DeckFx()
            val fxIn = DeckFx()
            val echoFrames = (rate * 0.375).toInt()
            val echoL = FloatArray(echoFrames)
            val echoR = FloatArray(echoFrames)
            var echoPos = 0
            var send = 0f
            val block = FloatArray(BLOCK_FRAMES * 2)
            var done = 0L
            // Garis putar menunggu di posisi awal (tepi kiri) sebelum blok pertama terputar.
            onProgress((-lead / job.blendLength).toFloat())
            while (done < total) {
                if (mine != generation) return
                val frames = minOf(BLOCK_FRAMES.toLong(), total - done).toInt()
                for (i in 0 until frames) {
                    val t = (done + i).toDouble() / rate
                    val rel = t - lead
                    val p = (rel / job.blendLength).coerceIn(0.0, 1.0).toFloat()
                    val gOut = when {
                        rel < 0.0 -> 1f
                        rel >= job.blendLength -> 0f
                        else -> level(job.fadeOut, p)
                    }
                    val gIn = when {
                        rel < 0.0 -> 0f
                        rel >= job.blendLength -> 1f
                        else -> level(job.fadeIn, p)
                    }
                    if ((done + i) % CONTROL_FRAMES == 0L) {
                        val inBlend = rel >= 0.0 && rel <= job.blendLength
                        val eqO = if (inBlend) job.eqOut?.let { level(it, p) } ?: 1f else 1f
                        val eqI = if (inBlend) job.eqIn?.let { level(it, p) } ?: 1f else 1f
                        val filO = if (inBlend) job.filterOut?.let { level(it, p) } ?: 1f else 1f
                        val filI = if (inBlend) job.filterIn?.let { level(it, p) } ?: 1f else 1f
                        fxOut.update(lowpassHz(filO), 20.0 + 180.0 * (1.0 - eqO), rate)
                        fxIn.update(lowpassHz(filI), 20.0 + 180.0 * (1.0 - eqI), rate)
                        if (rel < 0.0) {
                            send = 0f
                        } else if (inBlend) {
                            send = job.effect?.let { level(it, p) } ?: 0f
                        }
                    }
                    var outL = 0f
                    var outR = 0f
                    var inL = 0f
                    var inR = 0f
                    if (gOut > 0f) {
                        val idx = ((job.outFrom + t - job.out.start) * rate).toInt()
                        if (idx >= 0 && idx < job.out.left.size) {
                            outL = job.out.left[idx]
                            outR = job.out.right[idx]
                        }
                    }
                    if (gIn > 0f) {
                        val idx = ((job.inFrom + rel - job.inn.start) * rate).toInt()
                        if (idx >= 0 && idx < job.inn.left.size) {
                            inL = job.inn.left[idx]
                            inR = job.inn.right[idx]
                        }
                    }
                    val fOutL = fxOut.highL.process(fxOut.lowL.process(outL)) * gOut
                    val fOutR = fxOut.highR.process(fxOut.lowR.process(outR)) * gOut
                    val fInL = fxIn.highL.process(fxIn.lowL.process(inL)) * gIn
                    val fInR = fxIn.highR.process(fxIn.lowR.process(inR)) * gIn
                    val echoDelayedL = echoL[echoPos]
                    val echoDelayedR = echoR[echoPos]
                    echoL[echoPos] = fOutL + echoDelayedL * 0.45f
                    echoR[echoPos] = fOutR + echoDelayedR * 0.45f
                    echoPos = (echoPos + 1) % echoFrames
                    val l = fOutL + fInL + echoDelayedL * send
                    val r = fOutR + fInR + echoDelayedR * send
                    val edge = minOf(1.0, t / 0.015, (totalSeconds - t) / 0.03).coerceAtLeast(0.0).toFloat()
                    block[i * 2] = (l * edge).coerceIn(-1f, 1f)
                    block[i * 2 + 1] = (r * edge).coerceIn(-1f, 1f)
                }
                val written = audio.write(block, 0, frames * 2, AudioTrack.WRITE_BLOCKING)
                if (written < 0) return
                done += frames
                val played = audio.playbackHeadPosition.toDouble() / rate
                // Tidak dijepit ke 0..1: negatif = sebelum blend, >1 = sesudah blend.
                onProgress(((played - lead) / job.blendLength).coerceIn(-4.0, 4.0).toFloat())
            }
            // Biarkan sisa buffer habis terputar sebelum track dilepas.
            val drainMs = audio.bufferSizeInFrames * 1000L / rate + 50L
            var waited = 0L
            while (waited < drainMs && mine == generation) {
                Thread.sleep(25)
                waited += 25
            }
        } finally {
            if (track === audio) track = null
            runCatching { audio.release() }
        }
    }

    private const val CONTROL_FRAMES = 256L

    /** Cutoff low-pass untuk level filter 0..1: 300 Hz (tertutup) sampai 20 kHz (terbuka), eksponensial. */
    private fun lowpassHz(level: Float): Double = 300.0 * Math.pow(20_000.0 / 300.0, level.toDouble())

    /** Dua seksi biquad berurutan (24 dB/oktaf) untuk satu kanal. */
    private class Pass {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private val s1 = DoubleArray(2)
        private val s2 = DoubleArray(2)
        var active = false
            private set

        fun set(hz: Double, rate: Int, high: Boolean) {
            val w = 2.0 * Math.PI * hz.coerceIn(10.0, rate * 0.45) / rate
            val cosW = Math.cos(w)
            val alpha = Math.sin(w) / (2.0 * 0.7071)
            val a0 = 1.0 + alpha
            if (high) {
                b0 = (1.0 + cosW) / 2.0 / a0
                b1 = -(1.0 + cosW) / a0
            } else {
                b0 = (1.0 - cosW) / 2.0 / a0
                b1 = (1.0 - cosW) / a0
            }
            b2 = b0
            a1 = -2.0 * cosW / a0
            a2 = (1.0 - alpha) / a0
            active = true
        }

        fun off() {
            active = false
        }

        fun process(x: Float): Float {
            if (!active) return x
            var y = x.toDouble()
            for (k in 0..1) {
                val out = b0 * y + s1[k]
                s1[k] = b1 * y - a1 * out + s2[k]
                s2[k] = b2 * y - a2 * out
                y = out
            }
            return y.toFloat()
        }
    }

    /** Low-pass dan high-pass satu deck, kiri dan kanan. */
    private class DeckFx {
        val lowL = Pass()
        val lowR = Pass()
        val highL = Pass()
        val highR = Pass()

        fun update(lowHz: Double, highHz: Double, rate: Int) {
            if (lowHz >= 19_000.0) {
                lowL.off()
                lowR.off()
            } else {
                lowL.set(lowHz, rate, false)
                lowR.set(lowHz, rate, false)
            }
            if (highHz <= 25.0) {
                highL.off()
                highR.off()
            } else {
                highL.set(highHz, rate, true)
                highR.set(highHz, rate, true)
            }
        }
    }

    /** [curve] dibaca di [at] 0..1, linear antar sampel. */
    private fun level(curve: FloatArray, at: Float): Float {
        if (curve.isEmpty()) return 1f
        val position = at * (curve.size - 1)
        val index = position.toInt().coerceIn(0, curve.size - 1)
        val next = (index + 1).coerceAtMost(curve.size - 1)
        return curve[index] + (curve[next] - curve[index]) * (position - index)
    }
}