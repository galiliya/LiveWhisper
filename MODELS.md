# Offline Model Files (`*.onnx`) — LiveWhisper (Universal `main` Branch)

Because GitHub enforces a 100 MB per-file limit, `.onnx` model weights are excluded from Git (see `.gitignore`). Token files (`base-tokens.txt`) **are** included in the repository.

When setting up on a new machine, place the following ONNX files under `app/src/main/assets/`:

1. **Silero VAD** (`app/src/main/assets/silero_vad.onnx`, ~0.6 MB)
   - Source: https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx
2. **Multilingual Whisper Base (int8, 99 languages + Auto-detect)** (`app/src/main/assets/whisper/`)
   - `base-encoder.int8.onnx`
   - `base-decoder.int8.onnx`
   - `base-tokens.txt` (tracked in Git)
   - Source: https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-base.tar.bz2

> Looking for the Thai-specialized edition (`CB's Whispers` with Thai Zipformer + `bpe.vocab` hotwords)? Switch to the `thai` branch.
