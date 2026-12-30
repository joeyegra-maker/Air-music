package com.music.zenith.playback.audio.bitperfect

/**
 * JNI bridge to the Rust resampler core (native/zenith_dsp).
 *
 * There is no Kotlin fallback: without the library ([available] false) a rate
 * change cannot be converted. A handle belongs to one converter on one thread
 * and must be released with [nativeDestroy].
 */
object NativeResampler {

    val available: Boolean = runCatching { System.loadLibrary("zenith_dsp") }.isSuccess

    /** Hands over the filter table (`up` rows of `taps`); 0 when the Rust side refuses it. */
    @JvmStatic external fun nativeCreate(
        table: DoubleArray,
        taps: Int,
        up: Int,
        down: Int,
        halfTaps: Int,
        channels: Int,
        headroom: Double,
    ): Long

    @JvmStatic external fun nativeDestroy(handle: Long)

    @JvmStatic external fun nativeReset(handle: Long)

    /**
     * Pushes up to [inFrames] interleaved frames of [input] and pulls up to
     * [maxOut] frames into [output]. Returns `(consumed shl 32) or produced`,
     * or -1 on failure.
     */
    @JvmStatic external fun nativeProcess(
        handle: Long,
        input: DoubleArray,
        inFrames: Int,
        output: DoubleArray,
        maxOut: Int,
    ): Long

    /** Feeds silence and pulls up to [maxOut] of the frames still held back; -1 on failure. */
    @JvmStatic external fun nativeDrain(handle: Long, output: DoubleArray, maxOut: Int): Int

    @JvmStatic external fun nativeDrained(handle: Long): Boolean
}