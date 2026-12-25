# AutoMix on-device AI models

Zenith runs three ONNX models on the phone for AutoMix. None of the weight
files is stored in git or bundled in the APK. The app downloads them once from
their public release URLs on first Automix use and keeps them in the app's
private storage.

## Heavy vocal separation: UVR-MDX-NET-Voc_FT

- **File:** `UVR-MDX-NET-Voc_FT.onnx`
- **Size:** 66,762,490 bytes (about 67 MB)
- **SHA-256:** `534b2070fcc7df514b13ef660dc8cbb328679c2374d04354a5c42bb14ecce111`
- **Download URL (stable official UVR release):**
  https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR-MDX-NET-Voc_FT.onnx
- **What it does:** predicts the vocal stem spectrogram for 5.9 s chunks of
  44.1 kHz audio. Zenith derives the vocal-activity map, the drum energy
  envelope and the bass energy envelope (mixture minus vocal stem) from it,
  caches them per track, and feeds them to the AutoMix v2 planner.
- **Licence:** MIT. The model was trained by the Ultimate Vocal Remover (UVR)
  developers Anjok07 and aufr33. UVR's README asks third-party apps to keep the
  MIT credit; the original MDX-Net architecture and training code come from
  kuielab / Woosung Choi, Minseok Kim et al. (MIT).
  - https://github.com/Anjok07/ultimatevocalremovergui
  - https://github.com/TRvlvr/model_repo/releases/tag/all_public_uvr_models
- **Runtime:** ONNX Runtime for Android (`onnxruntime-android`), arm64-v8a.
  The app first tries the NNAPI execution provider (with ONNX Runtime's CPU
  fallback for unsupported nodes), then falls back to a multi-threaded CPU
  session. A Pixel 6 (Tensor, no Qualcomm DSP) therefore uses NNAPI/CPU, never
  QNN. If the model is missing, fails to load, or returns an invalid result,
  Automix keeps the light open-unmix mask and then the DSP heuristic.

## Light vocal mask: open-unmix UMXHQ (int8)

- **File:** `vocals_umxhq_int8.onnx` (about 9 MB), from the open-unmix project
  (Inria/SigSep). Weights MIT; confirmed on the Zenodo deposit.
- Used on the head and tail windows as the fast first pass and fallback.

## Beat/downbeat grid: Beat This! (final0, q8)

- **File:** `beat_this_final0_q8.onnx` (about 23 MB), CPJKU. Code and weights
  MIT.

## Privacy and storage

All analysis runs on the device. Curves are cached as small JSON entries under
the app's private files directory, keyed by track id and analysis version
(`HEAVY_AUTOMIX_VERSION`). Only the model files and these curve caches are
stored; the heavy model download is verified against the SHA-256 above.
