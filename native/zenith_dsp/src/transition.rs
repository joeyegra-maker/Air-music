//! Float32 port of `TransitionFilterProcessor.filter`: a 24 dB/octave
//! Butterworth low-pass and high-pass (two trapezoidal state-variable sections
//! each) whose cutoffs glide towards their targets. Same maths as the Kotlin
//! loop so the two paths stay interchangeable. The echo stays in Kotlin.

use jni::objects::{JClass, JFloatArray};
use jni::sys::{jfloat, jint, jlong};
use jni::JNIEnv;
use std::f64::consts::PI;
use std::panic::{catch_unwind, AssertUnwindSafe};

const STAGES: usize = 2;
const BUTTERWORTH_Q: [f32; STAGES] = [0.54120, 1.30656];

const OPEN_HZ: f32 = 20_000.0;
const OFF_HZ: f32 = 20.0;
const MIN_HZ: f32 = 10.0;
const GLIDE_FRAMES: usize = 64;
const GLIDE_RATE: f32 = 0.05;
const SETTLED_HZ: f32 = 1.0;
const MAX_CUTOFF_FRACTION: f32 = 0.45;

/// Kotlin must run its own loop for this block.
const STATUS_FALLBACK: jint = 0;
/// Both filters are parked: the block was left untouched.
const STATUS_PARKED: jint = 1;
/// The block was filtered in place.
const STATUS_SHAPED: jint = 2;

struct TransitionFilter {
    sample_rate: i32,
    channels: usize,
    current_low: f32,
    current_high: f32,
    low_state: Vec<f32>,
    high_state: Vec<f32>,
    low_a1: [f32; STAGES],
    low_a2: [f32; STAGES],
    low_a3: [f32; STAGES],
    high_a1: [f32; STAGES],
    high_a2: [f32; STAGES],
    high_a3: [f32; STAGES],
    high_k: [f32; STAGES],
    dirty: bool,
    scratch: Vec<f32>,
}

fn glide(current: f32, target: f32) -> f32 {
    let from = current.max(MIN_HZ).ln();
    let to = target.max(MIN_HZ).ln();
    (from + (to - from) * GLIDE_RATE).exp()
}

impl TransitionFilter {
    fn new() -> Self {
        TransitionFilter {
            sample_rate: 0,
            channels: 0,
            current_low: OPEN_HZ,
            current_high: OFF_HZ,
            low_state: Vec::new(),
            high_state: Vec::new(),
            low_a1: [0.0; STAGES],
            low_a2: [0.0; STAGES],
            low_a3: [0.0; STAGES],
            high_a1: [0.0; STAGES],
            high_a2: [0.0; STAGES],
            high_a3: [0.0; STAGES],
            high_k: [0.0; STAGES],
            dirty: false,
            scratch: Vec::new(),
        }
    }

    fn configure(&mut self, sample_rate: i32, channels: usize, low_hz: f32, high_hz: f32) {
        self.sample_rate = sample_rate;
        self.channels = channels;
        let required = channels * STAGES * 2;
        if self.low_state.len() != required {
            self.low_state = vec![0.0; required];
            self.high_state = vec![0.0; required];
        }
        self.current_low = low_hz;
        self.current_high = high_hz;
    }

    fn flush(&mut self, low_hz: f32, high_hz: f32) {
        self.low_state.fill(0.0);
        self.high_state.fill(0.0);
        self.current_low = low_hz;
        self.current_high = high_hz;
    }

    fn is_parked(&self, target_low: f32, target_high: f32) -> bool {
        target_low >= OPEN_HZ
            && target_high <= OFF_HZ
            && self.current_low >= OPEN_HZ - SETTLED_HZ
            && self.current_high <= OFF_HZ + SETTLED_HZ
    }

    /// Forgets the integrators once the filter parks, so stale state is never
    /// the first thing the next transition outputs (heard as a click).
    fn settle_if_parked(&mut self, target_low: f32, target_high: f32) -> bool {
        if !self.is_parked(target_low, target_high) {
            return false;
        }
        if self.dirty {
            self.low_state.fill(0.0);
            self.high_state.fill(0.0);
            self.dirty = false;
        }
        true
    }

    /// Filters `frames` interleaved frames of `samples` in place. The caller
    /// has already ruled out the parked case.
    fn process(&mut self, samples: &mut [f32], frames: usize, target_low: f32, target_high: f32) {
        let channels = self.channels;
        if channels == 0 || samples.len() < frames * channels {
            return;
        }
        self.dirty = true;

        let mut offset = 0;
        let mut remaining = frames;
        while remaining > 0 {
            let sub_block = remaining.min(GLIDE_FRAMES);
            self.current_low = glide(self.current_low, target_low);
            self.current_high = glide(self.current_high, target_high);
            let low_on = self.current_low < OPEN_HZ - SETTLED_HZ;
            let high_on = self.current_high > OFF_HZ + SETTLED_HZ;
            if low_on {
                self.update_low();
            }
            if high_on {
                self.update_high();
            }

            let block = &mut samples[offset * channels..(offset + sub_block) * channels];
            for frame in block.chunks_exact_mut(channels) {
                for (channel, sample) in frame.iter_mut().enumerate() {
                    let mut value = *sample;
                    if low_on {
                        value = self.low_pass(channel, value);
                    }
                    if high_on {
                        value = self.high_pass(channel, value);
                    }
                    *sample = value;
                }
            }
            offset += sub_block;
            remaining -= sub_block;
        }
    }

    fn usable_cutoff(&self, hz: f32) -> f32 {
        hz.max(MIN_HZ).min(self.sample_rate as f32 * MAX_CUTOFF_FRACTION)
    }

    fn update_low(&mut self) {
        if self.sample_rate <= 0 {
            return;
        }
        let cutoff = self.usable_cutoff(self.current_low) as f64;
        let g = (PI * cutoff / self.sample_rate as f64).tan() as f32;
        for stage in 0..STAGES {
            let k = 1.0 / BUTTERWORTH_Q[stage];
            let a1 = 1.0 / (1.0 + g * (g + k));
            self.low_a1[stage] = a1;
            self.low_a2[stage] = g * a1;
            self.low_a3[stage] = g * (g * a1);
        }
    }

    fn update_high(&mut self) {
        if self.sample_rate <= 0 {
            return;
        }
        let cutoff = self.usable_cutoff(self.current_high) as f64;
        let g = (PI * cutoff / self.sample_rate as f64).tan() as f32;
        for stage in 0..STAGES {
            let k = 1.0 / BUTTERWORTH_Q[stage];
            let a1 = 1.0 / (1.0 + g * (g + k));
            self.high_a1[stage] = a1;
            self.high_a2[stage] = g * a1;
            self.high_a3[stage] = g * (g * a1);
            self.high_k[stage] = k;
        }
    }

    fn low_pass(&mut self, channel: usize, input: f32) -> f32 {
        let mut value = input;
        for stage in 0..STAGES {
            let i = (channel * STAGES + stage) * 2;
            let ic1 = self.low_state[i];
            let ic2 = self.low_state[i + 1];
            let v3 = value - ic2;
            let v1 = self.low_a1[stage] * ic1 + self.low_a2[stage] * v3;
            let v2 = ic2 + self.low_a2[stage] * ic1 + self.low_a3[stage] * v3;
            self.low_state[i] = 2.0 * v1 - ic1;
            self.low_state[i + 1] = 2.0 * v2 - ic2;
            value = v2;
        }
        value
    }

    fn high_pass(&mut self, channel: usize, input: f32) -> f32 {
        let mut value = input;
        for stage in 0..STAGES {
            let i = (channel * STAGES + stage) * 2;
            let ic1 = self.high_state[i];
            let ic2 = self.high_state[i + 1];
            let v3 = value - ic2;
            let v1 = self.high_a1[stage] * ic1 + self.high_a2[stage] * v3;
            let v2 = ic2 + self.high_a2[stage] * ic1 + self.high_a3[stage] * v3;
            self.high_state[i] = 2.0 * v1 - ic1;
            self.high_state[i + 1] = 2.0 * v2 - ic2;
            value -= self.high_k[stage] * v1 + v2;
        }
        value
    }
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_NativeTransitionFilter_nativeCreate(
    _env: JNIEnv,
    _class: JClass,
) -> jlong {
    Box::into_raw(Box::new(TransitionFilter::new())) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_NativeTransitionFilter_nativeDestroy(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        // SAFETY: the handle came from nativeCreate and Kotlin zeroes it after this call.
        unsafe { drop(Box::from_raw(handle as *mut TransitionFilter)) };
    }
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_NativeTransitionFilter_nativeConfigure(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
    sample_rate: jint,
    channel_count: jint,
    low_hz: jfloat,
    high_hz: jfloat,
) {
    if handle == 0 || channel_count < 1 {
        return;
    }
    // SAFETY: Kotlin serialises every call on one handle behind a lock.
    let filter = unsafe { &mut *(handle as *mut TransitionFilter) };
    let _ = catch_unwind(AssertUnwindSafe(|| {
        filter.configure(sample_rate, channel_count as usize, low_hz, high_hz);
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_NativeTransitionFilter_nativeFlush(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
    low_hz: jfloat,
    high_hz: jfloat,
) {
    if handle == 0 {
        return;
    }
    // SAFETY: see nativeConfigure.
    let filter = unsafe { &mut *(handle as *mut TransitionFilter) };
    let _ = catch_unwind(AssertUnwindSafe(|| filter.flush(low_hz, high_hz)));
}

/// Returns one of the STATUS_* values; anything but STATUS_FALLBACK means the
/// block is fully handled and Kotlin must not filter it again.
#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_NativeTransitionFilter_nativeProcess(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    samples: JFloatArray,
    frames: jint,
    low_hz: jfloat,
    high_hz: jfloat,
) -> jint {
    if handle == 0 || frames <= 0 {
        return STATUS_FALLBACK;
    }
    // SAFETY: see nativeConfigure.
    let filter = unsafe { &mut *(handle as *mut TransitionFilter) };
    if filter.channels < 1 || filter.sample_rate <= 0 {
        return STATUS_FALLBACK;
    }
    if filter.settle_if_parked(low_hz, high_hz) {
        return STATUS_PARKED;
    }

    let total = frames as usize * filter.channels;
    let mut scratch = std::mem::take(&mut filter.scratch);
    if scratch.len() < total {
        scratch.resize(total, 0.0);
    }
    if env
        .get_float_array_region(&samples, 0, &mut scratch[..total])
        .is_err()
    {
        let _ = env.exception_clear();
        filter.scratch = scratch;
        return STATUS_FALLBACK;
    }

    let shaped = catch_unwind(AssertUnwindSafe(|| {
        filter.process(&mut scratch[..total], frames as usize, low_hz, high_hz)
    }))
    .is_ok();

    if shaped {
        let _ = env.set_float_array_region(&samples, 0, &scratch[..total]);
    }
    filter.scratch = scratch;
    if shaped {
        STATUS_SHAPED
    } else {
        STATUS_FALLBACK
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tone(hz: f32, rate: i32, frames: usize, channels: usize) -> Vec<f32> {
        (0..frames)
            .flat_map(|n| {
                let v = (2.0 * std::f32::consts::PI * hz * n as f32 / rate as f32).sin() * 0.5;
                std::iter::repeat(v).take(channels)
            })
            .collect()
    }

    fn rms(x: &[f32]) -> f32 {
        (x.iter().map(|s| s * s).sum::<f32>() / x.len() as f32).sqrt()
    }

    #[test]
    fn open_filters_count_as_parked() {
        let mut f = TransitionFilter::new();
        f.configure(48_000, 2, OPEN_HZ, OFF_HZ);
        assert!(f.is_parked(OPEN_HZ, OFF_HZ));
        assert!(!f.is_parked(500.0, OFF_HZ));
        assert!(!f.is_parked(OPEN_HZ, 200.0));
    }

    #[test]
    fn low_pass_keeps_bass_and_cuts_treble() {
        let rate = 48_000;
        let mut bass = tone(100.0, rate, 8_000, 2);
        let mut treble = tone(8_000.0, rate, 8_000, 2);
        let before = rms(&bass[4_000..]);
        for samples in [&mut bass, &mut treble] {
            let mut f = TransitionFilter::new();
            f.configure(rate, 2, 500.0, OFF_HZ);
            f.process(samples, 8_000, 500.0, OFF_HZ);
        }
        assert!(rms(&bass[4_000..]) > before * 0.9);
        assert!(rms(&treble[4_000..]) < 0.01);
    }

    #[test]
    fn high_pass_keeps_treble_and_cuts_bass() {
        let rate = 48_000;
        let mut bass = tone(50.0, rate, 8_000, 2);
        let mut treble = tone(8_000.0, rate, 8_000, 2);
        let before = rms(&treble[4_000..]);
        for samples in [&mut bass, &mut treble] {
            let mut f = TransitionFilter::new();
            f.configure(rate, 2, OPEN_HZ, 1_000.0);
            f.process(samples, 8_000, OPEN_HZ, 1_000.0);
        }
        assert!(rms(&treble[4_000..]) > before * 0.9);
        assert!(rms(&bass[4_000..]) < 0.01);
    }

    #[test]
    fn cutoff_glides_to_its_target() {
        let mut f = TransitionFilter::new();
        f.configure(48_000, 1, OPEN_HZ, OFF_HZ);
        let mut samples = vec![0.0f32; 48_000];
        f.process(&mut samples, 48_000, 500.0, OFF_HZ);
        assert!((f.current_low - 500.0).abs() < 5.0);
    }

    #[test]
    fn parking_clears_stale_state() {
        let mut f = TransitionFilter::new();
        f.configure(48_000, 1, 500.0, OFF_HZ);
        let mut samples = tone(100.0, 48_000, 2_000, 1);
        f.process(&mut samples, 2_000, 500.0, OFF_HZ);
        assert!(f.low_state.iter().any(|v| *v != 0.0));
        f.flush(OPEN_HZ, OFF_HZ);
        f.dirty = true;
        f.low_state[0] = 1.0;
        assert!(f.settle_if_parked(OPEN_HZ, OFF_HZ));
        assert!(f.low_state.iter().all(|v| *v == 0.0));
    }
}