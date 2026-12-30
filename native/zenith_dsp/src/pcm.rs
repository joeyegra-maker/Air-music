//! PCM reduction for `AudioDecoder`: 16-bit little-endian interleaved codec
//! output to mono or planar stereo float in [-1, 1].
//!
//! Samples are read straight from the codec's direct buffer and appended to a
//! Rust-side accumulator, so the decode loop allocates no per-chunk arrays and
//! nothing has to be concatenated afterwards. There is no Kotlin fallback: a
//! false / null return makes Kotlin treat the decode as failed.

use jni::objects::{JByteBuffer, JClass};
use jni::sys::{jboolean, jfloatArray, jint, jlong, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};

const SCALE: f32 = 32768.0;

/// Growing PCM store. `first` is mono, or left when `stereo`; `second` is right.
struct Accumulator {
    stereo: bool,
    first: Vec<f32>,
    second: Vec<f32>,
}

impl Accumulator {
    fn append(&mut self, bytes: &[u8], channels: usize) {
        if self.stereo {
            append_stereo(bytes, channels, &mut self.first, &mut self.second);
        } else {
            append_mono(bytes, channels, &mut self.first);
        }
    }
}

/// Averages every channel of each frame. A trailing partial frame is dropped.
fn append_mono(bytes: &[u8], channels: usize, out: &mut Vec<f32>) {
    let stride = channels * 2;
    out.reserve(bytes.len() / stride);
    let divisor = channels as f32;
    for frame in bytes.chunks_exact(stride) {
        let sum: i32 = frame
            .chunks_exact(2)
            .map(|b| i16::from_le_bytes([b[0], b[1]]) as i32)
            .sum();
        out.push((sum as f32 / divisor) / SCALE);
    }
}

/// Keeps the first two channels; a mono source feeds both sides.
fn append_stereo(bytes: &[u8], channels: usize, left: &mut Vec<f32>, right: &mut Vec<f32>) {
    let stride = channels * 2;
    let frames = bytes.len() / stride;
    left.reserve(frames);
    right.reserve(frames);
    for frame in bytes.chunks_exact(stride) {
        let l = i16::from_le_bytes([frame[0], frame[1]]);
        let r = if channels > 1 {
            i16::from_le_bytes([frame[2], frame[3]])
        } else {
            l
        };
        left.push(l as f32 / SCALE);
        right.push(r as f32 / SCALE);
    }
}

/// Views `size` bytes at `offset` of a direct ByteBuffer.
///
/// The slice is only used inside the JNI call that received the buffer, while
/// Kotlin keeps it alive.
fn direct_bytes<'a>(
    env: &JNIEnv,
    buffer: &JByteBuffer,
    offset: jint,
    size: jint,
) -> Option<&'a [u8]> {
    if offset < 0 || size < 0 {
        return None;
    }
    let (offset, size) = (offset as usize, size as usize);
    let capacity = env.get_direct_buffer_capacity(buffer).ok()?;
    if offset.checked_add(size)? > capacity {
        return None;
    }
    let ptr = env.get_direct_buffer_address(buffer).ok()?;
    if ptr.is_null() {
        return None;
    }
    // SAFETY: bounds were checked against the buffer capacity above.
    Some(unsafe { std::slice::from_raw_parts(ptr.add(offset), size) })
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_smart_NativePcm_nativeCreate(
    _env: JNIEnv,
    _class: JClass,
    stereo: jboolean,
) -> jlong {
    Box::into_raw(Box::new(Accumulator {
        stereo: stereo != JNI_FALSE,
        first: Vec::new(),
        second: Vec::new(),
    })) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_smart_NativePcm_nativeDestroy(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        // SAFETY: the handle came from nativeCreate and Kotlin drops it once.
        unsafe { drop(Box::from_raw(handle as *mut Accumulator)) };
    }
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_smart_NativePcm_nativeAppend(
    env: JNIEnv,
    _class: JClass,
    handle: jlong,
    buffer: JByteBuffer,
    offset: jint,
    size: jint,
    channels: jint,
) -> jboolean {
    if handle == 0 {
        return JNI_FALSE;
    }
    let Some(bytes) = direct_bytes(&env, &buffer, offset, size) else {
        return JNI_FALSE;
    };
    let channels = channels.max(1) as usize;
    // SAFETY: one decode owns the handle, on a single thread.
    let acc = unsafe { &mut *(handle as *mut Accumulator) };
    let done = catch_unwind(AssertUnwindSafe(|| acc.append(bytes, channels))).is_ok();
    if done {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_smart_NativePcm_nativeTake<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    handle: jlong,
    plane: jint,
) -> jfloatArray {
    let run = || -> Option<jfloatArray> {
        if handle == 0 {
            return None;
        }
        // SAFETY: see nativeAppend.
        let acc = unsafe { &mut *(handle as *mut Accumulator) };
        let samples = match plane {
            0 => std::mem::take(&mut acc.first),
            1 if acc.stereo => std::mem::take(&mut acc.second),
            _ => return None,
        };
        let array = env.new_float_array(samples.len() as jint).ok()?;
        env.set_float_array_region(&array, 0, &samples).ok()?;
        Some(array.into_raw())
    };
    run().unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_music_zenith_playback_smart_NativePcm_nativeMonoChunk<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    buffer: JByteBuffer<'local>,
    offset: jint,
    size: jint,
    channels: jint,
) -> jfloatArray {
    let run = || -> Option<jfloatArray> {
        let bytes = direct_bytes(&env, &buffer, offset, size)?;
        let channels = channels.max(1) as usize;
        let mut out: Vec<f32> = Vec::new();
        catch_unwind(AssertUnwindSafe(|| append_mono(bytes, channels, &mut out))).ok()?;
        let array = env.new_float_array(out.len() as jint).ok()?;
        env.set_float_array_region(&array, 0, &out).ok()?;
        Some(array.into_raw())
    };
    run().unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn bytes(samples: &[i16]) -> Vec<u8> {
        samples.iter().flat_map(|s| s.to_le_bytes()).collect()
    }

    #[test]
    fn mono_averages_channels() {
        let data = bytes(&[16384, -16384, 32767, 32767]);
        let mut out = Vec::new();
        append_mono(&data, 2, &mut out);
        assert_eq!(out.len(), 2);
        assert_eq!(out[0], 0.0);
        assert!((out[1] - 32767.0 / 32768.0).abs() < 1e-6);
    }

    #[test]
    fn mono_drops_partial_frame() {
        let data = bytes(&[100, 200, 300]);
        let mut out = Vec::new();
        append_mono(&data, 2, &mut out);
        assert_eq!(out.len(), 1);
    }

    #[test]
    fn stereo_widens_mono_source() {
        let data = bytes(&[8192, -8192]);
        let (mut l, mut r) = (Vec::new(), Vec::new());
        append_stereo(&data, 1, &mut l, &mut r);
        assert_eq!(l, vec![0.25, -0.25]);
        assert_eq!(l, r);
    }

    #[test]
    fn stereo_keeps_first_two_channels() {
        let data = bytes(&[16384, -16384, 1, 2, 3, 4]);
        let (mut l, mut r) = (Vec::new(), Vec::new());
        append_stereo(&data, 6, &mut l, &mut r);
        assert_eq!(l, vec![0.5]);
        assert_eq!(r, vec![-0.5]);
    }
}