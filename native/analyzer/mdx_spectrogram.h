/*
 * Complex STFT front end for UVR MDX-Net vocal separation models.
 *
 * The model contract is fixed by UVR's reference separate.py:
 *   - 44.1 kHz stereo, STFT with n_fft 7680, hop 1024, periodic Hann window
 *   - center=True reflect padding, normalized=False
 *   - keep the lowest 3072 frequency bins of both channels, real then imag:
 *     planes [L_re, L_im, R_re, R_im] in [4, 3072, 256] layout
 *   - each chunk is 261120 samples = hop * (256 - 1), giving exactly 256 frames
 *
 * Zenith only needs analysis curves (vocal activity, drum and bass energy),
 * not separated audio, so this computes the forward transform only. The mono
 * downmix is duplicated into both stereo planes, which is valid input for the
 * network and halves the STFT cost on the phone.
 *
 * The 7680-point DFT is not a power of two, so this uses Bluestein's algorithm
 * over a 16384-point radix-2 FFT. Implemented here so the model gets exactly
 * the distribution it was trained on.
 */

#pragma once

#include <cstddef>
#include <vector>

namespace zenith::smart {

inline constexpr double kMdxSampleRate = 44100.0;
inline constexpr size_t kMdxFft = 7680;
inline constexpr size_t kMdxHop = 1024;
inline constexpr size_t kMdxDimF = 3072;
inline constexpr size_t kMdxDimT = 256;
inline constexpr size_t kMdxChunkSamples = kMdxHop * (kMdxDimT - 1);

struct MdxSpectrogram {
  // Layout [plane][bin][frame], plane 0 = real, plane 1 = imaginary,
  // flattened as (plane * kMdxDimF + bin) * kMdxDimT + frame. The caller
  // duplicates these two planes into the model's four-plane stereo tensor.
  std::vector<float> values;
  size_t frames = 0;
};

/**
 * Computes the MDX-Net input spectrogram for one mono chunk.
 *
 * The input should be [kMdxChunkSamples] samples at 44.1 kHz; shorter input is
 * zero-padded, longer input is ignored past the chunk. Returns an empty result
 * if the source cannot form a frame (never expected in practice).
 */
MdxSpectrogram ComputeMdxSpectrogram(const float* mono, size_t length);

}  // namespace zenith::smart
