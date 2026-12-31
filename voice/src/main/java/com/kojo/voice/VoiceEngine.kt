package com.kojo.voice

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.ArrayDeque
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

enum class VoicePlaybackState { IDLE, PROCESSING, SPEAKING, PAUSED, ERROR }
enum class VoiceProvider { PIPER, ANDROID }
enum class VoiceMode { DEVICE, PIPER }

object HybridProviderPolicy {
    fun choose(mode: VoiceMode, piperAvailable: Boolean): VoiceProvider =
        if (mode == VoiceMode.PIPER && piperAvailable) VoiceProvider.PIPER else VoiceProvider.ANDROID
}

data class VoiceSettings(
    val enabled: Boolean = true,
    val autoSpeak: Boolean = true,
    val voiceMode: VoiceMode = VoiceMode.DEVICE,
    val speechRate: Float = 1f,
    val pitch: Float = 1f,
)

data class SpeechRequest(val text: String, val speechRate: Float = 1f, val pitch: Float = 1f)

internal class SpeechRequestQueue {
    private val requests = ArrayDeque<SpeechRequest>()
    fun enqueue(request: SpeechRequest) { requests.addLast(request) }
    fun poll(): SpeechRequest? = requests.pollFirst()
    fun requeueCurrent(request: SpeechRequest) { requests.addFirst(request) }
    fun clear() = requests.clear()
    fun isEmpty(): Boolean = requests.isEmpty()
}

interface SpeechOutputProvider {
    val provider: VoiceProvider
    fun isAvailable(): Boolean
    fun speak(request: SpeechRequest, onStarted: () -> Unit, onFinished: () -> Unit, onError: (Throwable) -> Unit)
    fun stop()
    fun close()
}

/**
 * Secure backend adapter contract. Audio is signed 16-bit little-endian mono PCM.
 * Authentication and network requests belong in the backend, never in the APK.
 */
interface CloudSpeechBackend {
    fun isConfigured(): Boolean
    fun synthesize(request: SpeechRequest, callback: (Result<CloudAudio>) -> Unit)
}

data class CloudAudio(val pcm16: ByteArray, val sampleRateHz: Int)

class AndroidTtsProvider(context: Context) : SpeechOutputProvider {
    override val provider = VoiceProvider.ANDROID
    @Volatile private var engine: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var initFailed = false
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null
    @Volatile private var activePending: Pending? = null
    private data class Pending(
        val request: SpeechRequest,
        val started: () -> Unit,
        val finished: () -> Unit,
        val error: (Throwable) -> Unit,
    )
    @Volatile private var pending: Pending? = null

    init {
        engine = TextToSpeech(context.applicationContext) { result ->
            val tts = engine ?: return@TextToSpeech
            if (result == TextToSpeech.SUCCESS) {
                val preferred = tts.setLanguage(Locale("en", "IN"))
                val language = if (
                    preferred == TextToSpeech.LANG_MISSING_DATA ||
                    preferred == TextToSpeech.LANG_NOT_SUPPORTED
                ) tts.setLanguage(Locale.US) else preferred
                ready = language != TextToSpeech.LANG_MISSING_DATA &&
                    language != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ready) initFailed = true
            } else {
                initFailed = true
            }
            val waiting = pending
            pending = null
            if (waiting != null) {
                if (ready) speakReady(waiting) else waiting.error(
                    IllegalStateException("Android English (India) voice data is unavailable or failed to initialise.")
                )
            }
        }
    }

    override fun isAvailable(): Boolean = engine != null && !initFailed

    override fun speak(
        request: SpeechRequest,
        onStarted: () -> Unit,
        onFinished: () -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        val waiting = Pending(request, onStarted, onFinished, onError)
        if (ready) speakReady(waiting)
        else if (engine != null && !initFailed) pending = waiting
        else onError(IllegalStateException("Android TextToSpeech is unavailable. Check installed voice data."))
    }

    private fun speakReady(waiting: Pending) {
        val tts = engine
        if (tts == null || !ready) {
            waiting.error(IllegalStateException("Android TextToSpeech is not ready."))
            return
        }
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS ||
                    change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    val interrupted = activePending
                    activePending = null
                    engine?.stop()
                    abandonAudioFocus()
                    interrupted?.error(IllegalStateException("Speech was interrupted by another audio session."))
                }
            }
            .setAcceptsDelayedFocusGain(false)
            .build()
        focusRequest = request
        if (audioManager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            waiting.error(IllegalStateException("Audio focus is currently unavailable."))
            return
        }
        activePending = waiting
        tts.setSpeechRate(waiting.request.speechRate.coerceIn(0.7f, 1.3f))
        tts.setPitch(waiting.request.pitch.coerceIn(0.8f, 1.2f))
        val id = UUID.randomUUID().toString()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { waiting.started() }
            override fun onDone(utteranceId: String?) {
                activePending = null
                abandonAudioFocus()
                waiting.finished()
            }
            @Deprecated("Deprecated by Android")
            override fun onError(utteranceId: String?) {
                activePending = null
                abandonAudioFocus()
                waiting.error(IllegalStateException("Android speech synthesis failed."))
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                activePending = null
                abandonAudioFocus()
                waiting.error(IllegalStateException("Android speech synthesis failed (error $errorCode)."))
            }
        })
        if (tts.speak(waiting.request.text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.ERROR) {
            activePending = null
            abandonAudioFocus()
            waiting.error(IllegalStateException("Android rejected the speech request."))
        }
    }

    private fun abandonAudioFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    override fun stop() {
        pending = null
        activePending = null
        engine?.stop()
        abandonAudioFocus()
    }

    override fun close() {
        ready = false
        pending = null
        engine?.stop()
        engine?.shutdown()
        engine = null
        abandonAudioFocus()
    }
}

/**
 * Serial playback controller. Pause stops the current utterance and resumes from
 * the beginning of its current sentence; Android TTS does not expose a portable
 * sample-accurate pause/resume API.
 */
class KojoVoiceEngine(context: Context) : AutoCloseable {
    private val piper = PiperTtsProvider(context)
    private val android = AndroidTtsProvider(context)
    private val queue = SpeechRequestQueue()
    private var current: SpeechRequest? = null
    private var paused = false
    private var stopped = false
    private var generation = 0
    private var settings = VoiceSettings()
    private var stateCallback: (VoicePlaybackState) -> Unit = {}
    private var providerCallback: (VoiceProvider) -> Unit = {}
    @Volatile var activeProvider: VoiceProvider? = null
        private set

    @Synchronized
    fun speak(
        text: String,
        settings: VoiceSettings = VoiceSettings(),
        onState: (VoicePlaybackState) -> Unit = {},
        onProvider: (VoiceProvider) -> Unit = {},
        replaceQueue: Boolean = true,
    ) {
        if (!settings.enabled) return
        val chunks = SpeechText.chunks(text)
        if (chunks.isEmpty()) return
        this.settings = settings
        stateCallback = onState
        providerCallback = onProvider
        if (replaceQueue) {
            generation++
            piper.stop()
            android.stop()
            queue.clear()
            current = null
            paused = false
        }
        stopped = false
        chunks.forEach { queue.enqueue(SpeechRequest(it, settings.speechRate, settings.pitch)) }
        stateCallback(VoicePlaybackState.PROCESSING)
        startNext()
    }

    @Synchronized fun pause() {
        if (current == null || paused) return
        paused = true
        current?.let(queue::requeueCurrent)
        current = null
        generation++
        piper.stop()
        android.stop()
        stateCallback(VoicePlaybackState.PAUSED)
    }

    @Synchronized fun resume() {
        if (!paused) return
        paused = false
        startNext()
    }

    @Synchronized fun stop() {
        stopped = true
        paused = false
        generation++
        queue.clear()
        current = null
        piper.stop()
        android.stop()
        stateCallback(VoicePlaybackState.IDLE)
    }

    private fun startNext() {
        if (paused || stopped || current != null) return
        val next = queue.poll()
        if (next == null) {
            stateCallback(VoicePlaybackState.IDLE)
            return
        }
        current = next
        val token = generation
        when (HybridProviderPolicy.choose(settings.voiceMode, piper.isAvailable())) {
            VoiceProvider.PIPER -> usePiper(next, token)
            VoiceProvider.ANDROID -> useAndroid(next, token)
        }
    }

    private fun usePiper(request: SpeechRequest, token: Int) {
        if (token != generation) return
        piper.speak(
            request,
            onStarted = {
                if (token == generation) {
                    activeProvider = VoiceProvider.PIPER
                    providerCallback(VoiceProvider.PIPER)
                    stateCallback(VoicePlaybackState.SPEAKING)
                }
            },
            onFinished = { finishCurrent(VoicePlaybackState.IDLE, token) },
            onError = {
                if (token == generation) {
                    // A failed installed model falls back automatically for this utterance.
                    activeProvider = VoiceProvider.ANDROID
                    providerCallback(VoiceProvider.ANDROID)
                    useAndroid(request, token)
                }
            },
        )
    }

    private fun useAndroid(request: SpeechRequest, token: Int) {
        if (token != generation) return
        android.speak(
            request,
            onStarted = {
                if (token == generation) {
                    activeProvider = VoiceProvider.ANDROID
                    providerCallback(VoiceProvider.ANDROID)
                    stateCallback(VoicePlaybackState.SPEAKING)
                }
            },
            onFinished = { finishCurrent(VoicePlaybackState.IDLE, token) },
            onError = { finishCurrent(VoicePlaybackState.ERROR, token) },
        )
    }

    @Synchronized
    private fun finishCurrent(result: VoicePlaybackState, token: Int) {
        if (token != generation) return
        current = null
        if (result == VoicePlaybackState.ERROR && queue.isEmpty()) {
            stateCallback(result)
            return
        }
        // A failed chunk must not expose a false "finished" boundary while
        // later chunks from the same response are still queued.
        startNext()
    }

    override fun close() {
        stop()
        piper.close()
        android.close()
    }
}

