package com.kojo.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

enum class VoicePlaybackState { IDLE, PROCESSING, SPEAKING, PAUSED, ERROR }
enum class VoiceProvider { CLOUD, ANDROID }

data class VoiceSettings(
    val enabled: Boolean = true,
    val autoSpeak: Boolean = true,
    val offlineFallback: Boolean = true,
    val speechRate: Float = 1f,
    val pitch: Float = 1f,
)

data class SpeechRequest(
    val text: String,
    val speechRate: Float = 1f,
    val pitch: Float = 1f,
)

interface SpeechOutputProvider {
    val provider: VoiceProvider
    fun isAvailable(): Boolean
    fun speak(request: SpeechRequest, onStarted: () -> Unit, onFinished: () -> Unit, onError: (Throwable) -> Unit)
    fun stop()
    fun close()
}

/**
 * Contract for a secure backend adapter. Audio must be signed 16-bit little-endian,
 * mono PCM at the sample rate returned with the payload. Credentials and HTTP calls
 * belong in the backend implementation, never in this Android library.
 */
interface CloudSpeechBackend {
    fun isConfigured(): Boolean
    fun synthesize(request: SpeechRequest, callback: (Result<CloudAudio>) -> Unit)
}

data class CloudAudio(val pcm16: ByteArray, val sampleRateHz: Int)

class CloudTtsProvider(private val backend: CloudSpeechBackend?) : SpeechOutputProvider {
    override val provider = VoiceProvider.CLOUD
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    @Volatile private var track: AudioTrack? = null

    override fun isAvailable(): Boolean = backend?.isConfigured() == true

    override fun speak(
        request: SpeechRequest,
        onStarted: () -> Unit,
        onFinished: () -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        val service = backend
        if (service == null || !service.isConfigured()) {
            onError(IllegalStateException("Cloud speech backend is not configured."))
            return
        }
        service.synthesize(request) { result ->
            result.fold(
                onSuccess = { audio ->
                    executor.execute {
                        try {
                            require(audio.sampleRateHz in 8_000..96_000) { "Unsupported cloud audio sample rate." }
                            val minBuffer = AudioTrack.getMinBufferSize(
                                audio.sampleRateHz, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                            )
                            require(minBuffer > 0 && audio.pcm16.isNotEmpty()) { "Cloud speech returned empty or invalid audio." }
                            val output = AudioTrack.Builder()
                                .setAudioAttributes(
                                    AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                        .build()
                                )
                                .setAudioFormat(
                                    AudioFormat.Builder()
                                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                        .setSampleRate(audio.sampleRateHz)
                                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                        .build()
                                )
                                .setBufferSizeInBytes(maxOf(minBuffer, audio.pcm16.size))
                                .setTransferMode(AudioTrack.MODE_STATIC)
                                .build()
                            track = output
                            output.write(audio.pcm16, 0, audio.pcm16.size)
                            output.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                                override fun onMarkerReached(track: AudioTrack) {
                                    track.stop()
                                    track.release()
                                    this@CloudTtsProvider.track = null
                                    onFinished()
                                }
                                override fun onPeriodicNotification(track: AudioTrack) = Unit
                            })
                            output.notificationMarkerPosition = audio.pcm16.size / 2
                            onStarted()
                            output.play()
                        } catch (error: Throwable) {
                            track?.runCatching { release() }
                            track = null
                            onError(error)
                        }
                    }
                },
                onFailure = onError,
            )
        }
    }

    override fun stop() {
        track?.runCatching { stop(); release() }
        track = null
    }

    override fun close() {
        stop()
        executor.shutdownNow()
    }
}

class AndroidTtsProvider(context: Context) : SpeechOutputProvider {
    override val provider = VoiceProvider.ANDROID
    @Volatile private var engine: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var initError: Throwable? = null

    init {
        engine = TextToSpeech(context.applicationContext) { result ->
            val tts = engine ?: return@TextToSpeech
            if (result == TextToSpeech.SUCCESS) {
                val language = tts.setLanguage(Locale("en", "IN"))
                ready = language != TextToSpeech.LANG_MISSING_DATA &&
                    language != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ready) initError = IllegalStateException("An English (India) TTS voice is not installed.")
            } else {
                initError = IllegalStateException("Android TextToSpeech initialisation failed.")
            }
        }
    }

    override fun isAvailable(): Boolean = ready

    override fun speak(
        request: SpeechRequest,
        onStarted: () -> Unit,
        onFinished: () -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        val tts = engine
        if (!ready || tts == null) {
            onError(initError ?: IllegalStateException("Android TextToSpeech is not ready."))
            return
        }
        tts.setSpeechRate(request.speechRate.coerceIn(0.7f, 1.3f))
        tts.setPitch(request.pitch.coerceIn(0.8f, 1.2f))
        val id = UUID.randomUUID().toString()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { onStarted() }
            override fun onDone(utteranceId: String?) { onFinished() }
            @Deprecated("Deprecated by Android")
            override fun onError(utteranceId: String?) { onError(IllegalStateException("Android speech synthesis failed.")) }
            override fun onError(utteranceId: String?, errorCode: Int) {
                onError(IllegalStateException("Android speech synthesis failed (error $errorCode)."))
            }
        })
        val result = tts.speak(request.text, TextToSpeech.QUEUE_FLUSH, null, id)
        if (result == TextToSpeech.ERROR) onError(IllegalStateException("Android rejected the speech request."))
    }

    override fun stop() { engine?.stop() }

    override fun close() {
        ready = false
        engine?.stop()
        engine?.shutdown()
        engine = null
    }
}

/**
 * Hybrid selector: use a configured cloud backend first, then Android TTS.
 * A cloud failure disables further cloud attempts for this engine session.
 */
class KojoVoiceEngine(
    context: Context,
    cloudBackend: CloudSpeechBackend? = null,
) : AutoCloseable {
    private val cloud = CloudTtsProvider(cloudBackend)
    private val android = AndroidTtsProvider(context)
    @Volatile private var cloudFailedForSession = false
    @Volatile var activeProvider: VoiceProvider? = null
        private set

    fun speak(
        text: String,
        settings: VoiceSettings = VoiceSettings(),
        onState: (VoicePlaybackState) -> Unit = {},
        onProvider: (VoiceProvider) -> Unit = {},
    ) {
        if (!settings.enabled) return
        val cleaned = SpeechText.prepare(text)
        if (cleaned.isBlank()) return
        val request = SpeechRequest(cleaned, settings.speechRate, settings.pitch)
        onState(VoicePlaybackState.PROCESSING)

        fun localFallback(cloudError: Throwable? = null) {
            if (!settings.offlineFallback) {
                onState(VoicePlaybackState.ERROR)
                return
            }
            if (!android.isAvailable()) {
                onState(VoicePlaybackState.ERROR)
                return
            }
            activeProvider = VoiceProvider.ANDROID
            onProvider(VoiceProvider.ANDROID)
            android.speak(
                request,
                onStarted = { onState(VoicePlaybackState.SPEAKING) },
                onFinished = { onState(VoicePlaybackState.IDLE) },
                onError = { onState(VoicePlaybackState.ERROR) },
            )
        }

        if (!cloudFailedForSession && cloud.isAvailable()) {
            cloud.speak(
                request,
                onStarted = {
                    activeProvider = VoiceProvider.CLOUD
                    onProvider(VoiceProvider.CLOUD)
                    onState(VoicePlaybackState.SPEAKING)
                },
                onFinished = { onState(VoicePlaybackState.IDLE) },
                onError = {
                    cloudFailedForSession = true
                    localFallback(it)
                },
            )
        } else {
            localFallback()
        }
    }

    fun stop() {
        cloud.stop()
        android.stop()
        onStopped?.invoke()
    }

    @Volatile var onStopped: (() -> Unit)? = null

    override fun close() {
        cloud.close()
        android.close()
    }
}

object SpeechText {
    fun prepare(input: String): String {
        if (input.isBlank()) return ""
        return input
            .replace(Regex("(?s)\`\`\`.*?\`\`\`"), " ")
            .replace(Regex("(?m)^\\s{0,3}#{1,6}\\s*"), "")
            .replace(Regex("!?\\[([^]]*)]\\([^)]*\\)"), "$1")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("[*_~]{1,3}"), "")
            .replace(Regex("(?m)^\\s*[-+]\\s+"), "")
            .replace(Regex("[\\p{So}\\p{Sk}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun chunks(text: String, maxChars: Int = 320): List<String> {
        val clean = prepare(text)
        if (clean.isBlank()) return emptyList()
        val sentences = clean.split(Regex("(?<=[.!?])\\s+"))
        val result = mutableListOf<String>()
        var current = StringBuilder()
        for (sentence in sentences) {
            if (current.isNotEmpty() && current.length + sentence.length + 1 > maxChars) {
                result += current.toString()
                current = StringBuilder()
            }
            if (sentence.length > maxChars) {
                sentence.chunked(maxChars).forEach { part ->
                    if (current.isNotEmpty()) {
                        result += current.toString()
                        current = StringBuilder()
                    }
                    result += part
                }
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            }
        }
        if (current.isNotEmpty()) result += current.toString()
        return result
    }
}
