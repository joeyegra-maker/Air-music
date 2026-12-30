//! Version alignment: energy envelope and FFT cross terms.
//!
//! A null result here makes `VersionAudioAligner` report no measured offset.

use jni::objects::{JClass, JFloatArray};
use jni::sys::{jdoubleArray, jfloatArray, jint};
use jni::JNIEnv;
use realfft::RealFftPlanner;
use std::panic::catch_unwind;

/// RMS energy over sliding windows. `hop` must be positive.
fn envelope(samples: &[f32], hop: usize, win: usize) -> Vec<f32> {
    let frames = samples.len().saturating_sub(win) / hop;
    (0..frames)
        .map(|i| {
            let start = i * hop;
            let window = &samples[start..samples.len().min(start + win)];
            let sum: f64 = window.iter().map(|&s| (s * s) as f64).sum();
            (sum / window.len() as f64).sqrt() as f32
        })
        .collect()
}

/// Sum of source[i] * target[i + lag], indexed as `result[lag + source.len() - 1]`.
fn cross_terms(source: &[f32], target: &[f32]) -> Option<Vec<f64>> {
    let n = source.len();
    let m = target.len();
    if n == 0 || m == 0 {
        return None;
    }
    let len = (n + m).next_power_of_two();

    let mut planner = RealFftPlanner::<f64>::new();
    let forward = planner.plan_fft_forward(len);
    let inverse = planner.plan_fft_inverse(len);

    let mut input = forward.make_input_vec();
    let mut src_spec = forward.make_output_vec();
    let mut tgt_spec = forward.make_output_vec();

    for (dst, &v) in input.iter_mut().zip(source) {
        *dst = v as f64;
    }
    forward.process(&mut input, &mut src_spec).ok()?;

    // The transform uses its input as scratch space, so clear it before reuse.
    input.fill(0.0);
    for (dst, &v) in input.iter_mut().zip(target) {
        *dst = v as f64;
    }
    forward.process(&mut input, &mut tgt_spec).ok()?;

    for (a, b) in src_spec.iter_mut().zip(&tgt_spec) {
        *a = a.conj() * *b;
    }
    // DC and Nyquist of a real signal have no imaginary part.
    src_spec[0].im = 0.0;
    if let Some(last) = src_spec.last_mut() {
        last.im = 0.0;
    }

    let mut output = inverse.make_output_vec();
    inverse.process(&mut src_spec, &mut output).ok()?;

    let scale = 1.0 / len as f64;
    Some(
        (0..n + m - 1)
            .map(|i| {
                // i = lag + n - 1; negative lags wrap to the end of the buffer.
                let bin = (i + len - (n - 1)) % len;
                output[bin] * scale
            })
            .collect(),
    )
}

fn read(env: &JNIEnv, array: &JFloatArray) -> Option<Vec<f32>> {
    let len = env.get_array_length(array).ok()? as usize;
    let mut buf = vec![0f32; len];
    env.get_float_array_region(array, 0, &mut buf).ok()?;
    Some(buf)
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_smart_NativeAligner_nativeEnvelope<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    samples: JFloatArray<'local>,
    hop: jint,
    win: jint,
) -> jfloatArray {
    let run = || -> Option<jfloatArray> {
        if hop <= 0 || win < hop {
            return None;
        }
        let input = read(&env, &samples)?;
        let result = catch_unwind(|| envelope(&input, hop as usize, win as usize)).ok()?;
        let out = env.new_float_array(result.len() as jint).ok()?;
        env.set_float_array_region(&out, 0, &result).ok()?;
        Some(out.into_raw())
    };
    run().unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_smart_NativeAligner_nativeCrossTerms<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    source: JFloatArray<'local>,
    target: JFloatArray<'local>,
) -> jdoubleArray {
    let run = || -> Option<jdoubleArray> {
        let src = read(&env, &source)?;
        let tgt = read(&env, &target)?;
        let result = catch_unwind(|| cross_terms(&src, &tgt)).ok()??;
        let out = env.new_double_array(result.len() as jint).ok()?;
        env.set_double_array_region(&out, 0, &result).ok()?;
        Some(out.into_raw())
    };
    run().unwrap_or(std::ptr::null_mut())
}