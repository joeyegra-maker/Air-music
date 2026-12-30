package com.music.zenith.playback

/**
 * JNI bridge to the Rust equaliser core (native/zenith_dsp).
 *
 * [available] is false when the library was not packaged for this ABI or when
 * running on a plain JVM (unit tests); callers then keep using their Kotlin loop.
 */
object NativeEqualizer {

    val available: Boolean = runCatching { System.loadLibrary("zenith_dsp") }.isSuccess

    @JvmStatic external fun nativeCreate(): Long

    @JvmStatic external fun nativeDestroy(handle: Long)

    @JvmStatic external fun nativeConfigure(
        handle: Long,
        sampleRate: Int,
        channelCount: Int,
        kinds: IntArray,
        freqs: FloatArray,
        gains: FloatArray,
        qs: FloatArray,
        preampDb: Float,
        balance: Float,
    )

    @JvmStatic external fun nativeFlush(
        handle: Long,
        gains: FloatArray,
        qs: FloatArray,
        preampDb: Float,
        balance: Float,
    )

    /** Processes [frames] interleaved frames of [samples] in place; true if the block was shaped. */
    @JvmStatic external fun nativeProcess(
        handle: Long,
        samples: FloatArray,
        frames: Int,
        gains: FloatArray,
        qs: FloatArray,
        preampDb: Float,
        balance: Float,
    ): Boolean
}