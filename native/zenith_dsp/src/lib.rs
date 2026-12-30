//! Zenith DSP core. Exposes the equalizer's Float32 path to Kotlin over JNI.
//!
//! Kotlin keeps a fallback implementation: if this library is missing or a
//! call fails, `EqualizerProcessor` runs its own loop.

mod align;
mod equalizer;
mod pcm;
mod resample;
mod transition;

use equalizer::{Equalizer, SLOTS};
use jni::objects::{JClass, JFloatArray, JIntArray};
use jni::sys::{jboolean, jfloat, jint, jlong, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};

fn read_floats(env: &mut JNIEnv, array: &JFloatArray) -> Option<[f32; SLOTS]> {
    let len = env.get_array_length(array).ok()? as usize;
    if len != SLOTS {
        return None;
    }
    let mut buf = [0f32; SLOTS];
    env.get_float_array_region(array, 0, &mut buf).ok()?;
    Some(buf)
}

fn read_ints(env: &mut JNIEnv, array: &JIntArray) -> Option<[i32; SLOTS]> {
    let len = env.get_array_length(array).ok()? as usize;
    if len != SLOTS {
        return None;
    }
    let mut buf = [0i32; SLOTS];
    env.get_int_array_region(array, 0, &mut buf).ok()?;
    Some(buf)
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_NativeEqualizer_nativeCreate(
    _env: JNIEnv,
    _class: JClass,
) -> jlong {
    Box::into_raw(Box::new(Equalizer::new())) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_NativeEqualizer_nativeDestroy(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        // SAFETY: the handle came from nativeCreate and Kotlin zeroes it after this call.
        unsafe { drop(Box::from_raw(handle as *mut Equalizer)) };
    }
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_NativeEqualizer_nativeConfigure(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    sample_rate: jint,
    channel_count: jint,
    kinds: JIntArray,
    freqs: JFloatArray,
    gains: JFloatArray,
    qs: JFloatArray,
    preamp_db: jfloat,
    balance: jfloat,
) {
    if handle == 0 || channel_count < 1 {
        return;
    }
    let Some(k) = read_ints(&mut env, &kinds) else { return };
    let Some(f) = read_floats(&mut env, &freqs) else { return };
    let Some(g) = read_floats(&mut env, &gains) else { return };
    let Some(q) = read_floats(&mut env, &qs) else { return };
    // SAFETY: Kotlin serialises every call on one handle behind a lock.
    let eq = unsafe { &mut *(handle as *mut Equalizer) };
    let _ = catch_unwind(AssertUnwindSafe(|| {
        eq.configure(sample_rate, channel_count as usize, &k, &f, &g, &q, preamp_db, balance);
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_NativeEqualizer_nativeFlush(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    gains: JFloatArray,
    qs: JFloatArray,
    preamp_db: jfloat,
    balance: jfloat,
) {
    if handle == 0 {
        return;
    }
    let Some(g) = read_floats(&mut env, &gains) else { return };
    let Some(q) = read_floats(&mut env, &qs) else { return };
    // SAFETY: see nativeConfigure.
    let eq = unsafe { &mut *(handle as *mut Equalizer) };
    let _ = catch_unwind(AssertUnwindSafe(|| eq.flush(&g, &q, preamp_db, balance)));
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_NativeEqualizer_nativeProcess(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    samples: JFloatArray,
    frames: jint,
    gains: JFloatArray,
    qs: JFloatArray,
    preamp_db: jfloat,
    balance: jfloat,
) -> jboolean {
    if handle == 0 || frames <= 0 {
        return JNI_FALSE;
    }
    let Some(g) = read_floats(&mut env, &gains) else { return JNI_FALSE };
    let Some(q) = read_floats(&mut env, &qs) else { return JNI_FALSE };
    // SAFETY: see nativeConfigure.
    let eq = unsafe { &mut *(handle as *mut Equalizer) };
    let total = frames as usize * eq.channels();
    if total == 0 {
        return JNI_FALSE;
    }

    let mut scratch = std::mem::take(&mut eq.scratch);
    if scratch.len() < total {
        scratch.resize(total, 0.0);
    }
    if env
        .get_float_array_region(&samples, 0, &mut scratch[..total])
        .is_err()
    {
        eq.scratch = scratch;
        return JNI_FALSE;
    }

    let shaping = catch_unwind(AssertUnwindSafe(|| {
        eq.process(&mut scratch[..total], frames as usize, &g, &q, preamp_db, balance)
    }))
    .unwrap_or(false);

    if shaping {
        let _ = env.set_float_array_region(&samples, 0, &scratch[..total]);
    }
    eq.scratch = scratch;
    if shaping {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}