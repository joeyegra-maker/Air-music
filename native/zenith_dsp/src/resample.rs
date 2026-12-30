//! Polyphase windowed-sinc resampler for `DacFormatConverter`.
//!
//! Kotlin builds the filter table once and hands it over; this side keeps the
//! per-channel history and runs the dot products, the only hot loop of the
//! conversion. Reading, dither and writing samples stay in Kotlin. There is
//! no Kotlin fallback: a zero handle or a negative return is a failure.

use jni::objects::{JClass, JDoubleArray};
use jni::sys::{jboolean, jdouble, jint, jlong, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};

struct Resampler {
    channels: usize,
    taps: usize,
    half_taps: usize,
    up: usize,
    down: usize,
    headroom: f64,
    /// `up` rows of `taps` coefficients.
    table: Vec<f64>,
    /// Frames per channel in `history`.
    cap: usize,
    /// Planar input: channel `c` lives at `c * cap`.
    history: Vec<f64>,
    filled: usize,
    start: usize,
    phase: usize,
    pushed: u64,
    pulled: u64,
    scratch_in: Vec<f64>,
    scratch_out: Vec<f64>,
}

/// Four independent sums so the compiler can vectorise the reduction.
fn dot(a: &[f64], b: &[f64]) -> f64 {
    let chunks_a = a.chunks_exact(4);
    let chunks_b = b.chunks_exact(4);
    let tail_a = chunks_a.remainder();
    let tail_b = chunks_b.remainder();
    let mut acc = [0.0f64; 4];
    for (x, y) in chunks_a.zip(chunks_b) {
        acc[0] += x[0] * y[0];
        acc[1] += x[1] * y[1];
        acc[2] += x[2] * y[2];
        acc[3] += x[3] * y[3];
    }
    let mut tail = 0.0;
    for (x, y) in tail_a.iter().zip(tail_b) {
        tail += x * y;
    }
    (acc[0] + acc[1]) + (acc[2] + acc[3]) + tail
}

impl Resampler {
    fn new(
        table: Vec<f64>,
        taps: jint,
        up: jint,
        down: jint,
        half_taps: jint,
        channels: jint,
        headroom: f64,
    ) -> Option<Self> {
        if taps < 2 || up < 1 || down < 1 || channels < 1 || half_taps < 1 {
            return None;
        }
        let (taps, up, down) = (taps as usize, up as usize, down as usize);
        let (half_taps, channels) = (half_taps as usize, channels as usize);
        if half_taps * 2 != taps || table.len() != up.checked_mul(taps)? {
            return None;
        }
        let cap = taps * 2;
        let mut resampler = Resampler {
            channels,
            taps,
            half_taps,
            up,
            down,
            headroom,
            table,
            cap,
            history: vec![0.0; cap * channels],
            filled: 0,
            start: 0,
            phase: 0,
            pushed: 0,
            pulled: 0,
            scratch_in: Vec::new(),
            scratch_out: Vec::new(),
        };
        resampler.reset();
        Some(resampler)
    }

    fn reset(&mut self) {
        // The first output is centred on the first input, with silence before it.
        self.history.fill(0.0);
        self.filled = self.half_taps - 1;
        self.start = 0;
        self.phase = 0;
        self.pushed = 0;
        self.pulled = 0;
    }

    fn ready(&self) -> bool {
        self.start + self.taps <= self.filled
    }

    /// Whether every output frame the input so far accounts for has been pulled.
    fn drained(&self) -> bool {
        self.pulled >= (self.pushed * self.up as u64 + self.down as u64 - 1) / self.down as u64
    }

    fn make_room(&mut self) {
        if self.filled + 1 <= self.cap {
            return;
        }
        for channel in 0..self.channels {
            let base = channel * self.cap;
            self.history
                .copy_within(base + self.start..base + self.filled, base);
        }
        self.filled -= self.start;
        self.start = 0;
    }

    fn push_frame(&mut self, frame: &[f64]) {
        self.make_room();
        for channel in 0..self.channels {
            self.history[channel * self.cap + self.filled] = frame[channel];
        }
        self.filled += 1;
        self.pushed += 1;
    }

    fn push_silence(&mut self) {
        self.make_room();
        for channel in 0..self.channels {
            self.history[channel * self.cap + self.filled] = 0.0;
        }
        self.filled += 1;
    }

    /// Writes one output frame (`channels` values) into `out`.
    fn pull(&mut self, out: &mut [f64]) {
        let row = &self.table[self.phase * self.taps..(self.phase + 1) * self.taps];
        for channel in 0..self.channels {
            let base = channel * self.cap + self.start;
            out[channel] = dot(row, &self.history[base..base + self.taps]) * self.headroom;
        }
        self.phase += self.down;
        self.start += self.phase / self.up;
        self.phase %= self.up;
        self.pulled += 1;
    }

    /// Pulls while an output frame is ready, then takes one more input
    /// frame. Returns (input frames consumed, output frames produced).
    fn process(
        &mut self,
        input: &[f64],
        in_frames: usize,
        out: &mut [f64],
        max_out: usize,
    ) -> (usize, usize) {
        let channels = self.channels;
        let mut consumed = 0;
        let mut produced = 0;
        loop {
            while self.ready() {
                if produced == max_out {
                    return (consumed, produced);
                }
                self.pull(&mut out[produced * channels..(produced + 1) * channels]);
                produced += 1;
            }
            if consumed == in_frames {
                return (consumed, produced);
            }
            self.push_frame(&input[consumed * channels..(consumed + 1) * channels]);
            consumed += 1;
        }
    }

    /// After the last input: feeds silence until the frames still inside the
    /// filter have come out, at most `max_out` of them per call.
    fn drain(&mut self, out: &mut [f64], max_out: usize) -> usize {
        let channels = self.channels;
        let mut produced = 0;
        while !self.drained() {
            while !self.ready() {
                self.push_silence();
            }
            if produced == max_out {
                break;
            }
            self.pull(&mut out[produced * channels..(produced + 1) * channels]);
            produced += 1;
        }
        produced
    }
}

fn read_doubles(env: &mut JNIEnv, array: &JDoubleArray) -> Option<Vec<f64>> {
    let len = env.get_array_length(array).ok()? as usize;
    let mut buf = vec![0.0f64; len];
    env.get_double_array_region(array, 0, &mut buf).ok()?;
    Some(buf)
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_audio_bitperfect_NativeResampler_nativeCreate(
    mut env: JNIEnv,
    _class: JClass,
    table: JDoubleArray,
    taps: jint,
    up: jint,
    down: jint,
    half_taps: jint,
    channels: jint,
    headroom: jdouble,
) -> jlong {
    let Some(table) = read_doubles(&mut env, &table) else { return 0 };
    let made = catch_unwind(AssertUnwindSafe(|| {
        Resampler::new(table, taps, up, down, half_taps, channels, headroom)
    }))
    .ok()
    .flatten();
    match made {
        Some(resampler) => Box::into_raw(Box::new(resampler)) as jlong,
        None => 0,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_audio_bitperfect_NativeResampler_nativeDestroy(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        // SAFETY: the handle came from nativeCreate and Kotlin zeroes it after this call.
        unsafe { drop(Box::from_raw(handle as *mut Resampler)) };
    }
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_audio_bitperfect_NativeResampler_nativeReset(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle == 0 {
        return;
    }
    // SAFETY: one converter owns the handle, on a single thread.
    let resampler = unsafe { &mut *(handle as *mut Resampler) };
    let _ = catch_unwind(AssertUnwindSafe(|| resampler.reset()));
}

/// Returns `(consumed << 32) | produced`, or -1 on failure.
#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_audio_bitperfect_NativeResampler_nativeProcess(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    input: JDoubleArray,
    in_frames: jint,
    out: JDoubleArray,
    max_out: jint,
) -> jlong {
    if handle == 0 || in_frames < 0 || max_out < 0 {
        return -1;
    }
    // SAFETY: see nativeReset.
    let resampler = unsafe { &mut *(handle as *mut Resampler) };
    let (in_frames, max_out) = (in_frames as usize, max_out as usize);
    let channels = resampler.channels;
    let mut input_buf = std::mem::take(&mut resampler.scratch_in);
    let mut output_buf = std::mem::take(&mut resampler.scratch_out);
    if input_buf.len() < in_frames * channels {
        input_buf.resize(in_frames * channels, 0.0);
    }
    if output_buf.len() < max_out * channels {
        output_buf.resize(max_out * channels, 0.0);
    }

    let mut result: jlong = -1;
    if env
        .get_double_array_region(&input, 0, &mut input_buf[..in_frames * channels])
        .is_ok()
    {
        let run = catch_unwind(AssertUnwindSafe(|| {
            resampler.process(&input_buf, in_frames, &mut output_buf, max_out)
        }));
        if let Ok((consumed, produced)) = run {
            if env
                .set_double_array_region(&out, 0, &output_buf[..produced * channels])
                .is_ok()
            {
                result = ((consumed as jlong) << 32) | produced as jlong;
            }
        }
    }
    resampler.scratch_in = input_buf;
    resampler.scratch_out = output_buf;
    result
}

/// Returns the frames written to `out`, or -1 on failure.
#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_audio_bitperfect_NativeResampler_nativeDrain(
    env: JNIEnv,
    _class: JClass,
    handle: jlong,
    out: JDoubleArray,
    max_out: jint,
) -> jint {
    if handle == 0 || max_out < 0 {
        return -1;
    }
    // SAFETY: see nativeReset.
    let resampler = unsafe { &mut *(handle as *mut Resampler) };
    let max_out = max_out as usize;
    let channels = resampler.channels;
    let mut output_buf = std::mem::take(&mut resampler.scratch_out);
    if output_buf.len() < max_out * channels {
        output_buf.resize(max_out * channels, 0.0);
    }

    let mut result: jint = -1;
    let run = catch_unwind(AssertUnwindSafe(|| resampler.drain(&mut output_buf, max_out)));
    if let Ok(produced) = run {
        if env
            .set_double_array_region(&out, 0, &output_buf[..produced * channels])
            .is_ok()
        {
            result = produced as jint;
        }
    }
    resampler.scratch_out = output_buf;
    result
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_audio_bitperfect_NativeResampler_nativeDrained(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) -> jboolean {
    if handle == 0 {
        return JNI_TRUE;
    }
    // SAFETY: see nativeReset.
    let resampler = unsafe { &*(handle as *const Resampler) };
    if resampler.drained() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// One tap of weight 1 at index 1: each output is the input frame that
    /// came in `half_taps - 1` frames earlier than the filter's far edge.
    fn pick_second() -> Resampler {
        Resampler::new(vec![0.0, 1.0, 0.0, 0.0], 4, 1, 1, 2, 1, 1.0).unwrap()
    }

    #[test]
    fn passes_frames_through_and_drains_the_tail() {
        let mut r = pick_second();
        let input = [1.0, 2.0, 3.0, 4.0, 5.0];
        let mut out = [0.0; 8];
        assert_eq!(r.process(&input, 5, &mut out, 8), (5, 3));
        assert_eq!(&out[..3], &[1.0, 2.0, 3.0]);
        assert!(!r.drained());
        assert_eq!(r.drain(&mut out, 8), 2);
        assert_eq!(&out[..2], &[4.0, 5.0]);
        assert!(r.drained());
    }

    #[test]
    fn stops_when_the_output_is_full() {
        let mut r = pick_second();
        let input = [1.0, 2.0, 3.0, 4.0, 5.0];
        let mut out = [0.0; 8];
        assert_eq!(r.process(&input, 5, &mut out, 2), (5, 2));
        assert_eq!(&out[..2], &[1.0, 2.0]);
    }

    #[test]
    fn reset_forgets_everything() {
        let mut r = pick_second();
        let mut out = [0.0; 8];
        r.process(&[1.0, 2.0, 3.0], 3, &mut out, 8);
        r.reset();
        assert!(r.drained());
        assert_eq!(r.drain(&mut out, 8), 0);
    }
}