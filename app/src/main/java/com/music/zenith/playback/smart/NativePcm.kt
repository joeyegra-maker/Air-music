package com.music.zenith.playback.smart

import java.nio.ByteBuffer

/**
 * JNI bridge to the Rust PCM reducer (native/zenith_dsp).
 *
 * There is no Kotlin fallback: if the library is not packaged for this ABI,
 * loading fails here and the decode paths in [AudioDecoder] cannot run.
 *
 * Buffers passed in must be direct (MediaCodec output buffers are). An
 * accumulator handle belongs to one decode on one thread and must be released
 * with [nativeDestroy].
 */
object NativePcm {

    init {
        System.loadLibrary("zenith_dsp")
    }

    @JvmStatic external fun nativeCreate(stereo: Boolean): Long

    @JvmStatic external fun nativeDestroy(handle: Long)

    /** Reduces one 16-bit PCM buffer and appends it; false on failure. */
    @JvmStatic external fun nativeAppend(
        handle: Long,
        buffer: ByteBuffer,
        offset: Int,
        size: Int,
        channels: Int,
    ): Boolean

    /** Copies out plane 0 (mono or left) or 1 (right) once, then frees it on the Rust side. */
    @JvmStatic external fun nativeTake(handle: Long, plane: Int): FloatArray?

    /** Stateless mono downmix of one buffer, for callers that stream chunks. */
    @JvmStatic external fun nativeMonoChunk(
        buffer: ByteBuffer,
        offset: Int,
        size: Int,
        channels: Int,
    ): FloatArray?
}