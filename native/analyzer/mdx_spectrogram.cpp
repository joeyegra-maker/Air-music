#include "mdx_spectrogram.h"

#include <algorithm>
#include <cmath>
#include <complex>
#include <vector>

namespace zenith::smart {
namespace {

constexpr double kPi = 3.14159265358979323846;
constexpr size_t kBluesteinSize = 16384;  // next power of two >= 2 * 7680 - 1

void Fft(std::vector<float>& re, std::vector<float>& im, bool inverse) {
  const size_t n = re.size();
  for (size_t i = 1, j = 0; i < n; ++i) {
    size_t bit = n >> 1;
    for (; j & bit; bit >>= 1) j ^= bit;
    j ^= bit;
    if (i < j) {
      std::swap(re[i], re[j]);
      std::swap(im[i], im[j]);
    }
  }
  for (size_t len = 2; len <= n; len <<= 1) {
    const double angle = (inverse ? 2.0 : -2.0) * kPi / static_cast<double>(len);
    const float wlen_r = static_cast<float>(std::cos(angle));
    const float wlen_i = static_cast<float>(std::sin(angle));
    const size_t half = len >> 1;
    for (size_t start = 0; start < n; start += len) {
      float wr = 1.0f;
      float wi = 0.0f;
      for (size_t off = 0; off < half; ++off) {
        const size_t a = start + off;
        const size_t b = a + half;
        const float tr = re[b] * wr - im[b] * wi;
        const float ti = re[b] * wi + im[b] * wr;
        const float ur = re[a];
        const float ui = im[a];
        re[a] = ur + tr;
        im[a] = ui + ti;
        re[b] = ur - tr;
        im[b] = ui - ti;
        const float nwr = wr * wlen_r - wi * wlen_i;
        wi = wr * wlen_i + wi * wlen_r;
        wr = nwr;
      }
    }
  }
  if (inverse) {
    const float scale = 1.0f / static_cast<float>(n);
    for (size_t i = 0; i < n; ++i) {
      re[i] *= scale;
      im[i] *= scale;
    }
  }
}

struct BluesteinPlan {
  std::vector<float> window;
  std::vector<float> chirp_re;
  std::vector<float> chirp_im;
  std::vector<float> kernel_fft_re;
  std::vector<float> kernel_fft_im;

  BluesteinPlan()
      : window(kMdxFft),
        chirp_re(kMdxFft),
        chirp_im(kMdxFft),
        kernel_fft_re(kBluesteinSize, 0.0f),
        kernel_fft_im(kBluesteinSize, 0.0f) {
    // Periodic Hann, matching torch.hann_window(n_fft, periodic=True).
    for (size_t i = 0; i < kMdxFft; ++i) {
      window[i] = static_cast<float>(
          0.5 - 0.5 * std::cos(2.0 * kPi * static_cast<double>(i) / static_cast<double>(kMdxFft)));
      const double angle = -kPi * static_cast<double>(i) * static_cast<double>(i) /
                           static_cast<double>(kMdxFft);
      chirp_re[i] = static_cast<float>(std::cos(angle));
      chirp_im[i] = static_cast<float>(std::sin(angle));
    }

    // Kernel b[k] = conj(w[k]) for k >= 0 and b[-k] wrapped around.
    kernel_fft_re[0] = chirp_re[0];
    kernel_fft_im[0] = -chirp_im[0];
    for (size_t k = 1; k < kMdxFft; ++k) {
      kernel_fft_re[k] = chirp_re[k];
      kernel_fft_im[k] = -chirp_im[k];
      kernel_fft_re[kBluesteinSize - k] = chirp_re[k];
      kernel_fft_im[kBluesteinSize - k] = -chirp_im[k];
    }
    Fft(kernel_fft_re, kernel_fft_im, false);
  }
};

const BluesteinPlan& Plan() {
  static const BluesteinPlan plan;
  return plan;
}

}  // namespace

MdxSpectrogram ComputeMdxSpectrogram(const float* mono, size_t length) {
  MdxSpectrogram result;
  if (mono == nullptr || length == 0) return result;
  if (length > kMdxChunkSamples) length = kMdxChunkSamples;

  const BluesteinPlan& plan = Plan();
  const size_t pad = kMdxFft / 2;

  // Reflect-padded mono input, matching torch.stft(center=True, pad_mode="reflect").
  std::vector<float> padded(kMdxChunkSamples + 2 * pad, 0.0f);
  for (size_t i = 0; i < kMdxChunkSamples; ++i) {
    float value = 0.0f;
    if (i < length) value = mono[i];
    padded[pad + i] = value;
  }
  // Left reflection: pad, pad-1, ..., 1 of the chunk.
  for (size_t i = 1; i <= pad; ++i) {
    padded[pad - i] = (i < length) ? mono[i] : 0.0f;
  }
  // Right reflection: length-2, length-3, ...; zero when the chunk was padded.
  for (size_t i = 1; i <= pad; ++i) {
    const size_t index = (length > i + 1) ? (length - 1 - i) : 0;
    padded[pad + kMdxChunkSamples - 1 + i] = (length > i + 1) ? mono[index] : 0.0f;
  }

  result.frames = kMdxDimT;
  result.values.assign(2 * kMdxDimF * kMdxDimT, 0.0f);

  std::vector<float> a_re(kBluesteinSize);
  std::vector<float> a_im(kBluesteinSize);
  for (size_t frame = 0; frame < kMdxDimT; ++frame) {
    const size_t start = frame * kMdxHop;
    std::fill(a_re.begin(), a_re.end(), 0.0f);
    std::fill(a_im.begin(), a_im.end(), 0.0f);
    for (size_t k = 0; k < kMdxFft; ++k) {
      const float sample = padded[start + k] * plan.window[k];
      a_re[k] = sample * plan.chirp_re[k];
      a_im[k] = sample * plan.chirp_im[k];
    }
    Fft(a_re, a_im, false);
    for (size_t i = 0; i < kBluesteinSize; ++i) {
      const float ar = a_re[i];
      const float ai = a_im[i];
      const float br = plan.kernel_fft_re[i];
      const float bi = plan.kernel_fft_im[i];
      a_re[i] = ar * br - ai * bi;
      a_im[i] = ar * bi + ai * br;
    }
    Fft(a_re, a_im, true);

    for (size_t bin = 0; bin < kMdxDimF; ++bin) {
      const float cr = a_re[bin];
      const float ci = a_im[bin];
      const float wr = plan.chirp_re[bin];
      const float wi = plan.chirp_im[bin];
      result.values[bin * kMdxDimT + frame] = wr * cr - wi * ci;
      result.values[(kMdxDimF + bin) * kMdxDimT + frame] = wr * ci + wi * cr;
    }
  }
  return result;
}

}  // namespace zenith::smart
