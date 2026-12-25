/*
 * JNI bridge for the UVR MDX-Net STFT front end. Model inference itself runs
 * through ONNX Runtime on the Kotlin side, as with the open-unmix tracker.
 */

#include <jni.h>

#include <vector>

#include "analyzer/mdx_spectrogram.h"

extern "C" {

JNIEXPORT jint JNICALL
Java_com_music_zenith_playback_smart_MdxStft_nativeSpectrogram(
    JNIEnv* env,
    jclass /* clazz */,
    jfloatArray mono,
    jfloatArray out) {
  if (mono == nullptr || out == nullptr) return 0;
  const jsize length = env->GetArrayLength(mono);
  const jsize out_length = env->GetArrayLength(out);
  constexpr jsize expected = static_cast<jsize>(
      2 * zenith::smart::kMdxDimF * zenith::smart::kMdxDimT);
  if (out_length < expected || length <= 0) return 0;

  std::vector<float> samples(static_cast<size_t>(length));
  env->GetFloatArrayRegion(mono, 0, length, samples.data());

  const zenith::smart::MdxSpectrogram spectrogram =
      zenith::smart::ComputeMdxSpectrogram(samples.data(), samples.size());
  if (spectrogram.values.empty()) return 0;

  env->SetFloatArrayRegion(
      out, 0, static_cast<jsize>(spectrogram.values.size()), spectrogram.values.data());
  return static_cast<jint>(spectrogram.frames);
}

JNIEXPORT jint JNICALL
Java_com_music_zenith_playback_smart_MdxStft_nativeDimF(
    JNIEnv* /* env */, jclass /* clazz */) {
  return static_cast<jint>(zenith::smart::kMdxDimF);
}

JNIEXPORT jint JNICALL
Java_com_music_zenith_playback_smart_MdxStft_nativeDimT(
    JNIEnv* /* env */, jclass /* clazz */) {
  return static_cast<jint>(zenith::smart::kMdxDimT);
}

}  // extern "C"
