# Speech engine evaluation

This branch adds a temporary on-device comparison screen. It is not the production KOJO voice pipeline and does not execute commands.

## Engines

- **Android SpeechRecognizer**: the test checks whether Android reports an on-device recognition service. On Android 12+ it explicitly uses `createOnDeviceSpeechRecognizer` when available; otherwise it falls back to the phone's normal recognition service, which may require internet. The test uses the `en-IN` locale. An available on-device service does not guarantee that the requested language pack is installed, so verify by switching Wi-Fi/mobile data off and testing.
- **Vosk**: runs locally after downloading the Vosk small Indian English model. The official model catalogue lists `vosk-model-small-en-in-0.4` at 36 MB and identifies it as a lightweight mobile model. It requires additional space while the archive is extracted. Model files are stored in KOJO's private app storage.

Model source: https://alphacephei.com/vosk/models

## Test protocol

Use the same phrases with both engines, speaking naturally in English / Indian English:

1. "Open YouTube"
2. "Set an alarm for seven thirty AM"
3. "Turn the flashlight on"
4. "Increase media volume"
5. "Call [a contact name]" (do not place a real call during this comparison; only assess the transcript)
6. A longer natural sentence of your choice

Before comparing, confirm the Vosk card says the model is installed and verified. Reopen the test screen once to confirm it remains installed. If the download is interrupted, use Retry download. Then test Vosk with Wi-Fi and mobile data disabled.

For each phrase, record:
- Exactness of the transcript.
- Time from finishing speech to final transcript.
- Whether partial words appear while speaking.
- Whether it works with Wi-Fi disabled (test Vosk after its model is installed; Android service result is provider-dependent).
- Any crashes, microphone interruptions, or unusual battery/heat behaviour.

Do not use emergency numbers or trigger real commands during this test. The screen only transcribes speech.

## Privacy and permissions

The microphone permission is requested when starting either engine. KOJO does not save recordings or transcripts to a server. Android's default recognition provider may process audio remotely; Vosk performs recognition locally after model installation. The model is downloaded from the official Vosk host over HTTPS.

## Selection criteria

Choose based on real-device accuracy for the user's Indian English, latency, reliability, offline behaviour, resource use, and maintainability. Do not select an engine based only on benchmark claims.
