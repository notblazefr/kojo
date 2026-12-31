# KOJO Voice Engine

## Product defaults

- Voice identity: neutral.
- Speaking personality: natural.
- Engine policy: hybrid.
- Automatic response speech: enabled by default.
- Offline fallback: enabled by default.
- Initial speed and pitch: 1.0x.

## Architecture

The `:voice` Android library owns speech output separately from microphone recognition. It provides a queued playback controller, text preparation/chunking, Android TextToSpeech output, and a cloud-provider adapter contract.

The hybrid policy prefers a configured `CloudSpeechBackend`. If no backend is configured, or a cloud request fails, the controller falls back to Android TextToSpeech when offline fallback is enabled. A cloud failure disables further cloud attempts for the current engine instance to avoid repeatedly retrying a failing provider.

## Cloud integration status

No secure KOJO cloud speech backend or provider credentials were present in the inspected repository. The Android app therefore does not claim cloud speech is active. The adapter contract is implemented, but a backend implementation and secure server-side credential/configuration are still required before cloud synthesis can be enabled.

Do not put provider keys, bearer tokens, or other secrets in Android resources, source code, BuildConfig, or the APK.

## Playback behaviour

Playback is serialized and text is cleaned of Markdown/code before being split into sentence-sized chunks. Stop cancels queued and active speech. Pause stops the current chunk and resume restarts that chunk from its beginning; Android TextToSpeech does not provide portable sample-accurate pause/resume.

Android TextToSpeech does not expose a reliable per-frame audio amplitude stream. The Dynamic Island can accurately reflect processing/speaking/paused/idle lifecycle states, but must not claim its ambient animation is an audio visualizer. A real waveform requires an output path that exposes PCM samples or a separately validated playback-capture mechanism.

## Validation

Unit tests cover speech text preparation/chunking and default hybrid settings. Device validation is still required for installed voice availability, pronunciation, audio focus, Bluetooth/headset routing, interruptions, background lifecycle, and actual offline operation.
