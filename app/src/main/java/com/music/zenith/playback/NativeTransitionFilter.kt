package com.music.zenith.playback

/**
 * JNI bridge to the Rust transition filter (native/zenith_dsp).
 *
 * [available] is false when the library was not packaged for this ABI or when
 * running on a plain JVM (unit tests); [TransitionFilterProcessor] then keeps
 * using its Kotlin loop.
 */
object NativeTransitionFilter {

    val available: Boolean = runCatching { System.loadLibrary("zenith_dsp") }.isSuccess

    /** Kotlin must filter this block itself. */
    const val STATUS_FALLBACK = 0

    /** Both filters are parked; the block was left untouched. */
    const val STATUS_PARKED = 1

    /** The block was filtered in place. */
    const val STATUS_SHAPED = 2

    @JvmStatic external fun nativeCreate(): Long

    @JvmStatic external fun nativeDestroy(handle: Long)

    @JvmStatic external fun nativeConfigure(
        handle: Long,
        sampleRate: Int,
        channelCount: Int,
        lowPassHz: Float,
        highPassHz: Float,
    )

    @JvmStatic external fun nativeFlush(
        handle: Long,
        lowPassHz: Float,
        highPassHz: Float,
    )

    /** Filters [frames] interleaved frames of [samples] in place; returns a STATUS_* value. */
    @JvmStatic external fun nativeProcess(
        handle: Long,
        samples: FloatArray,
        frames: Int,
        lowPassHz: Float,
        highPassHz: Float,
    ): Int
}