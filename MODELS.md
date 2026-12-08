# Offline Model Files (`*.onnx`)

Because GitHub enforces a 100 MB per-file limit, `.onnx` model weights are excluded from Git (see `.gitignore`). Text vocab/token files (`tokens.txt`, `bpe.vocab`, `tiny-tokens.txt`) **are** included in the repository.

When setting up on a new machine, place the following ONNX files under `app/src/main/assets/`:

1. **Silero VAD** (`app/src/main/assets/silero_vad.onnx`, ~0.6 MB)
   - Source: https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx
2. **Thai Zipformer Transducer (GigaSpeech2 int8)** (`app/src/main/assets/pathumma/`)
   - `encoder.int8.onnx` (~147.5 MB)
   - `decoder.int8.onnx` (~1.2 MB)
   - `joiner.int8.onnx` (~1.0 MB)
   - Source: `sherpa-onnx-zipformer-thai-2024-06-20` (`k2-fsa/sherpa-onnx` releases)
3. **Multilingual Whisper Tiny (int8 fallback for non-Thai)** (`app/src/main/assets/whisper/`)
   - `tiny-encoder.int8.onnx` (~27.8 MB)
   - `tiny-decoder.int8.onnx` (~124.6 MB)
   - Source: `sherpa-onnx-whisper-tiny` (`k2-fsa/sherpa-onnx` releases)

## Signing Keystore
`app/release-keystore.jks` is excluded from Git for security. Keep a personal backup if you want future Release APKs to upgrade in-place over existing installs.
