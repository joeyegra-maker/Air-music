/*
 * Copyright (C) 2026 Zenith Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */
package com.music.zenith.playback.audio.bitperfect

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Fits a track to a DAC that cannot take it as it is: a 96 kHz/24-bit file on
 * a DAC that stops at 48 kHz/16-bit. This is the one place on the exclusive
 * path where samples change, so a stream through here is never reported as
 * bit-perfect.
 *
 * The alternative is not an untouched track but Android's mixer, which does
 * the same conversion at a quality nobody chose, along with everything else
 * it does. Rates are converted by a windowed-sinc filter, and whatever is
 * rounded to the DAC's depth gets TPDF dither. Silence stays digital silence,
 * so a DAC that mutes on it still does.
 */
internal class DacFormatConverter(
    private val encoding: Int,
    private val channels: Int,
    inputRate: Int,
    outputRate: Int,
    validBits: Int,
    private val containerBits: Int,
) {
    private val inFrameBytes = BitPerfectPcm.bytesPerSample(encoding) * channels
    private val outFrameBytes = containerBits / 8 * channels
    private val resampling = inputRate != outputRate
    private val frame = DoubleArray(channels)

    /** The Rust filter's handle; 0 when the rate is kept and nothing needs filtering. */
    private var nativeHandle: Long = if (resampling) openFilter(inputRate, outputRate, channels) else 0L
    private val nativeIn = DoubleArray(if (resampling) NATIVE_BATCH_FRAMES * channels else 0)
    private val nativeOut = DoubleArray(if (resampling) NATIVE_BATCH_FRAMES * channels else 0)

    /** A fixed seed: dither needs no secrecy, and a repeated track then renders identically. */
    private val random = Random(0)
    private val scale = (1L shl (validBits - 1)).toDouble()
    private val leftShift = 32 - validBits

    /** Converts until [input] has no whole frame left or [output] has no room for one. */
    fun process(input: ByteBuffer, output: ByteBuffer) {
        input.order(BitPerfectPcm.byteOrder(encoding))
        output.order(ByteOrder.LITTLE_ENDIAN)
        if (!resampling) {
            while (input.remaining() >= inFrameBytes && output.remaining() >= outFrameBytes) {
                readFrame(input)
                writeFrame(output)
            }
            return
        }
        processNative(input, output)
    }

    /**
     * After the last input: writes the frames still inside the filter, which
     * otherwise would cut off the end of the track. Returns true once none are left.
     */
    fun drain(output: ByteBuffer): Boolean {
        if (!resampling) return true
        output.order(ByteOrder.LITTLE_ENDIAN)
        return drainNative(output)
    }

    fun reset() {
        if (nativeHandle != 0L) NativeResampler.nativeReset(nativeHandle)
    }

    /** Releases the Rust filter; the converter must not be used afterwards. */
    fun close() {
        val handle = nativeHandle
        nativeHandle = 0L
        if (handle != 0L) NativeResampler.nativeDestroy(handle)
    }

    /**
     * [process] for a rate change, through the Rust filter a batch at a time:
     * pull while an output frame is ready, then take one more input frame.
     */
    private fun processNative(input: ByteBuffer, output: ByteBuffer) {
        val handle = nativeHandle
        while (true) {
            val room = output.remaining() / outFrameBytes
            val frames = minOf(input.remaining() / inFrameBytes, NATIVE_BATCH_FRAMES)
            val start = input.position()
            for (i in 0 until frames * channels) nativeIn[i] = BitPerfectPcm.readNormalized(input, encoding)
            val packed = NativeResampler.nativeProcess(
                handle, nativeIn, frames, nativeOut, minOf(room, NATIVE_BATCH_FRAMES),
            )
            check(packed >= 0) { "The Rust resampler failed" }
            val consumed = (packed ushr 32).toInt()
            val produced = (packed and 0xFFFFFFFFL).toInt()
            input.position(start + consumed * inFrameBytes)
            for (i in 0 until produced) writeFrame(output, nativeOut, i * channels)
            if (consumed == 0 && produced == 0) return
        }
    }

    /** [drain] through the Rust filter. */
    private fun drainNative(output: ByteBuffer): Boolean {
        val handle = nativeHandle
        while (true) {
            val room = minOf(output.remaining() / outFrameBytes, NATIVE_BATCH_FRAMES)
            val produced = NativeResampler.nativeDrain(handle, nativeOut, room)
            check(produced >= 0) { "The Rust resampler failed" }
            for (i in 0 until produced) writeFrame(output, nativeOut, i * channels)
            if (NativeResampler.nativeDrained(handle)) return true
            if (produced == 0) return false
        }
    }

    private fun readFrame(input: ByteBuffer) {
        for (channel in 0 until channels) frame[channel] = BitPerfectPcm.readNormalized(input, encoding)
    }

    private fun writeFrame(output: ByteBuffer, source: DoubleArray = frame, offset: Int = 0) {
        for (channel in 0 until channels) {
            val sample = source[offset + channel]
            val scaled = if (sample == 0.0) 0.0 else sample * scale + random.nextDouble() - random.nextDouble()
            val rounded = floor(scaled + 0.5).coerceIn(-scale, scale - 1)
            BitPerfectPcm.putSample(output, (rounded.toLong() shl leftShift).toInt(), containerBits)
        }
    }

    /**
     * A polyphase windowed-sinc filter over the exact rational ratio, so the
     * output cannot drift against the track however long it runs. The filter
     * is centred on each output sample: output frame k is the input at time
     * k / outputRate, with no delay for the sink's clock to account for.
     */
    private fun openFilter(inputRate: Int, outputRate: Int, channels: Int): Long {
        check(NativeResampler.available) { "Converting a rate needs the Rust DSP library" }
        val divisor = gcd(inputRate, outputRate)
        val up = outputRate / divisor
        val down = inputRate / divisor
        // Input frames either side of an output frame. A lower output rate needs a proportionally longer filter.
        val halfTaps = ceil(ZERO_CROSSINGS * maxOf(1.0, down.toDouble() / up)).toInt()
        val handle = NativeResampler.nativeCreate(
            buildTable(up, down, halfTaps), halfTaps * 2, up, down, halfTaps, channels, HEADROOM,
        )
        check(handle != 0L) { "The Rust resampler refused the filter" }
        return handle
    }

    private fun buildTable(up: Int, down: Int, halfTaps: Int): DoubleArray {
        val taps = halfTaps * 2
        val result = DoubleArray(up * taps)
        // In cycles per input sample, below whichever Nyquist is lower.
        val cutoff = 0.5 * CUTOFF * min(1.0, up.toDouble() / down)
        val windowDivisor = besselI0(KAISER_BETA)
        for (row in 0 until up) {
            val offset = row.toDouble() / up
            var sum = 0.0
            for (tap in 0 until taps) {
                val distance = offset - (tap - (halfTaps - 1))
                val position = distance / halfTaps
                val window = besselI0(KAISER_BETA * sqrt(maxOf(0.0, 1 - position * position))) / windowDivisor
                val value = sinc(2 * cutoff * distance) * window
                result[row * taps + tap] = value
                sum += value
            }
            // Each phase passes DC at exactly unity.
            for (tap in 0 until taps) result[row * taps + tap] /= sum
        }
        return result
    }

    private fun sinc(x: Double): Double = if (x == 0.0) 1.0 else sin(PI * x) / (PI * x)

    private fun besselI0(x: Double): Double {
        var sum = 1.0
        var term = 1.0
        var k = 1
        while (term > sum * 1e-12) {
            term *= (x / (2 * k)) * (x / (2 * k))
            sum += term
            k++
        }
        return sum
    }

    companion object {
        private const val ZERO_CROSSINGS = 64

        /** Puts the filter's transition band just under the lower Nyquist. */
        private const val CUTOFF = 0.96

        /** About 100 dB of stopband. */
        private const val KAISER_BETA = 10.06

        /** -1 dB: a loud master peaks above full scale between its samples, and a filter reveals those peaks. */
        private const val HEADROOM = 0.891

        private const val MAX_FILTER_PHASES = 4096

        /** Frames per call into Rust: enough to amortise the JNI hop, small enough to re-read cheaply. */
        private const val NATIVE_BATCH_FRAMES = 512

        /** Whether the ratio is simple enough to tabulate; 44.1 to 48 kHz needs 160 phases. */
        fun canResample(inputRate: Int, outputRate: Int): Boolean =
            inputRate > 0 && outputRate > 0 && outputRate / gcd(inputRate, outputRate) <= MAX_FILTER_PHASES

        private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    }
}
