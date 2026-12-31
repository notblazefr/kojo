# KOJO Voice Engine

## Product defaults

- Voice mode: Android device voice by default.
- Downloaded Piper voice: optional, selectable in Voice settings.
- Automatic response speech: enabled by default.
- Initial speed and pitch: 1.0x.

## Architecture

The `:voice` Android library owns speech output separately from microphone recognition. It provides a queued playback controller, text preparation/chunking, Android TextToSpeech, and an in-process Piper TTS provider powered by sherpa-onnx. There is no cloud TTS provider or cloud configuration.

Users explicitly choose either the Android device voice or a downloaded Piper voice. If Piper is selected but its model is missing, fails to initialize, returns invalid audio, or playback fails, KOJO automatically falls back to Android TextToSpeech for that utterance and reports Android as the active provider.

## Piper voice downloads

Voice settings can download the English (US) Lessac Piper model directly into KOJO's private app storage. Low, Medium, and High are separate model-quality packages of the same voice identity. The selected model is activated automatically after download and KOJO switches the voice mode to Piper. Users can switch between installed qualities or delete models from the same screen.

Downloads are sourced from the sherpa-onnx `tts-models` GitHub release. Model archives include the ONNX model, token file, and eSpeak NG data required by sherpa-onnx. Archives are extracted with path traversal checks; the model is only marked active after required files are validated. Models are not bundled in the APK, so they do not inflate the initial app download. The sherpa-onnx Android runtime is bundled with the app.

Piper synthesis runs locally on CPU. High-quality models use more storage and may take longer to generate speech on low-end phones. The app uses one inference thread by default. Audio is streamed through Android AudioTrack rather than using its limited static-buffer mode, avoiding failures on longer responses.

## Voice identity

The current downloadable model set contains one voice identity: Lessac (American English). Low, Medium, and High change model size/quality, not the speaker identity. A genuinely selectable identity requires downloading additional Piper speaker models; the UI must not imply the quality selector changes the voice.

## Playback behaviour

Playback is serialized and text is cleaned of Markdown/code before being split into sentence-sized chunks. Stop cancels queued and active speech. Pause stops the current chunk and resume restarts that chunk from its beginning; this is not sample-accurate pause/resume.

Android TextToSpeech does not expose a reliable per-frame audio amplitude stream. The Dynamic Island can accurately reflect processing/speaking/paused/idle lifecycle states, but must not claim its ambient animation is an audio visualizer. A real waveform requires an output path that exposes PCM samples or a separately validated playback-capture mechanism.

## Validation

Unit tests cover speech text preparation/chunking and explicit provider selection. Device validation is still required for model download, actual Piper synthesis performance, pronunciation, audio focus, Bluetooth/headset routing, interruptions, background lifecycle, and offline operation.
