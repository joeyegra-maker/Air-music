package com.music.zenith.playback.smart

/**
 * JNI bridge to the Rust alignment math (native/zenith_dsp).
 *
 * [available] is false when the library was not packaged for this ABI or when
 * running on a plain JVM (unit tests); alignment is then skipped.
 */
object NativeAligner {

    val available: Boolean = runCatching { System.loadLibrary("zenith_dsp") }.isSuccess

    @JvmStatic external fun nativeEnvelope(samples: FloatArray, hop: Int, win: Int): FloatArray?

    @JvmStatic external fun nativeCrossTerms(source: FloatArray, target: FloatArray): DoubleArray?
}