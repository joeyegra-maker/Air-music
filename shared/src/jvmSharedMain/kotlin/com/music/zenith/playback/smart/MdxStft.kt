package com.music.zenith.playback.smart

/**
 * JNI front end for the UVR MDX-Net STFT (n_fft 7680, hop 1024, 3072 bins,
 * 256 frames per 261120-sample chunk). The native library returns real and
 * imaginary planes for one mono channel; [HeavyVocalSeparator] duplicates them
 * into the model's four-plane stereo tensor.
 */
object MdxStft {
    const val SAMPLE_RATE = 44_100
    const val DIM_F = 3072
    const val DIM_T = 256
    const val HOP = 1024
    const val CHUNK_SAMPLES = HOP * (DIM_T - 1)

    /** Number of floats produced by [spectrogram]: two planes (re, im). */
    const val SPECTROGRAM_FLOATS = 2 * DIM_F * DIM_T

    val available: Boolean get() = MelSpectrogram.available

    /**
     * Fills [out] (size >= [SPECTROGRAM_FLOATS]) with the [2, DIM_F, DIM_T]
     * layout and returns the frame count (256), or 0 when the native side
     * cannot process the chunk.
     */
    fun spectrogram(mono: FloatArray, out: FloatArray): Int =
        if (available) nativeSpectrogram(mono, out) else 0

    @JvmStatic private external fun nativeSpectrogram(mono: FloatArray, out: FloatArray): Int
}
