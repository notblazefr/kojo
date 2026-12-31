# KOJO Voice Engine

## Product defaults

- Voice identity: Lessac (when a Piper model is installed), otherwise Android default.
- Speaking personality: natural.
- Engine policy: hybrid.
- Automatic response speech: enabled by default.
- Offline fallback: enabled by default.
- Initial speed and pitch: 1.0x.

## Architecture

The `:voice` Android library owns speech output separately from microphone recognition. It provides a queued playback controller, text preparation/chunking, Android TextToSpeech, an in-process Piper TTS provider powered by sherpa-onnx, and a cloud-provider adapter contract.

The hybrid policy prefers a configured `CloudSpeechBackend`. When cloud speech is unavailable or fails, an installed Piper voice is preferred; Android TextToSpeech remains the final offline fallback. A cloud failure disables further cloud attempts for the current engine instance to avoid repeatedly retrying a failing provider.

## Piper voice downloads

Voice settings can download the English (US) Lessac Piper model directly into KOJO's private app storage. Low, Medium, and High are separate model-quality packages. The selected model is activated automatically after download and validation. Users can switch between installed qualities or delete models from the same screen.

Downloads are sourced from the sherpa-onnx `tts-models` GitHub release. Model archives include the ONNX model, token file, and eSpeak NG data required by sherpa-onnx. Archives are extracted with path traversal checks; the model is only marked active after required files are validated. Models are not bundled in the APK, so they do not inflate the initial app download. The sherpa-onnx Android runtime is bundled with the app.

Piper synthesis runs locally on CPU. High-quality models use more storage and may take longer to generate speech on low-end phones. The app uses one inference thread by default.

## Cloud integration status

No secure KOJO cloud speech backend or provider credentials were present in the inspected repository. The Android app therefore does not claim cloud speech is active. The adapter contract is implemented, but a backend implementation and secure server-side credential/configuration are still required before cloud synthesis can be enabled.

Do not put provider keys, bearer tokens, or other secrets in Android resources, source code, BuildConfig, or the APK.

## Playback behaviour

Playback is serialized and text is cleaned of Markdown/code before being split into sentence-sized chunks. Stop cancels queued and active speech. Pause stops the current chunk and resume restarts that chunk from its beginning; this is not sample-accurate pause/resume.

Android TextToSpeech does not expose a reliable per-frame audio amplitude stream. The Dynamic Island can accurately reflect processing/speaking/paused/idle lifecycle states, but must not claim its ambient animation is an audio visualizer. A real waveform requires an output path that exposes PCM samples or a separately validated playback-capture mechanism.

## Validation

Unit tests cover speech text preparation/chunking, default hybrid settings, and provider selection. Device validation is still required for model download, actual Piper synthesis performance, pronunciation, audio focus, Bluetooth/headset routing, interruptions, background lifecycle, and offline operation.
