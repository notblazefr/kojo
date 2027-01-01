package com.kojo.voice

import android.content.Context
import java.util.ArrayDeque
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

enum class VoicePlaybackState { IDLE, PROCESSING, SPEAKING, PAUSED, ERROR }
enum class VoiceProvider { PIPER, ANDROID_TTS }
enum class VoiceMode { PIPER, ANDROID_TTS }

object HybridProviderPolicy {
    fun choose(mode: VoiceMode, piperAvailable: Boolean): VoiceProvider =
        if (mode == VoiceMode.PIPER && piperAvailable) VoiceProvider.PIPER
        else VoiceProvider.ANDROID_TTS
}

data class VoiceSettings(
    val enabled: Boolean = true,
    val autoSpeak: Boolean = true,
    val voiceMode: VoiceMode = VoiceMode.PIPER,
    val speechRate: Float = 1f,
    val pitch: Float = 1f,
    val androidLanguageTag: String = "",
)

data class SpeechRequest(
    val text: String,
    val speechRate: Float = 1f,
    val pitch: Float = 1f,
    val androidLanguageTag: String = "",
)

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

/**
 * Serial playback controller. Pause stops the current utterance and resumes from
 * the beginning of its current sentence; Android TTS does not expose a portable
 * sample-accurate pause/resume API.
 */
class KojoVoiceEngine(context: Context, piperEngineBackend: PiperEngineBackend? = null) : AutoCloseable {
    private val piper = PiperTtsProvider(context, piperEngineBackend)
    private val androidTts = AndroidTtsProvider(context)
    private val queue = SpeechRequestQueue()
    private var current: SpeechRequest? = null
    private var paused = false
    private var stopped = false
    private var piperFailedForCurrentQueue = false
    private var generation = 0
    private var settings = VoiceSettings()
    private var stateCallback: (VoicePlaybackState) -> Unit = {}
    private var providerCallback: (VoiceProvider) -> Unit = {}
    @Volatile var lastError: String? = null
        private set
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
        lastError = null
        val chunks = SpeechText.chunks(text)
        if (chunks.isEmpty()) return
        this.settings = settings
        stateCallback = onState
        providerCallback = onProvider
        if (replaceQueue) {
            generation++
            piperFailedForCurrentQueue = false
            piper.stop()
            androidTts.stop()
            queue.clear()
            current = null
            paused = false
        }
        stopped = false
        chunks.forEach {
            queue.enqueue(SpeechRequest(it, settings.speechRate, settings.pitch, settings.androidLanguageTag))
        }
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
        androidTts.stop()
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
        androidTts.stop()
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
        val selectedProvider = if (piperFailedForCurrentQueue) {
            VoiceProvider.ANDROID_TTS
        } else {
            HybridProviderPolicy.choose(settings.voiceMode, piper.isAvailable())
        }
        when (selectedProvider) {
            VoiceProvider.PIPER -> usePiper(next, token)
            VoiceProvider.ANDROID_TTS -> {
                if (settings.voiceMode == VoiceMode.PIPER) {
                    piperFailedForCurrentQueue = true
                    lastError = "Piper is unavailable; using Android TTS for the rest of this response."
                }
                useAndroidTts(next, token)
            }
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
            onError = { error ->
                if (token == generation) {
                    activeProvider = null
                    piperFailedForCurrentQueue = true
                    lastError = "Piper failed: ${error.message ?: "speech synthesis error"}. Trying Android TTS for the rest of this response."
                    useAndroidTts(request, token)
                }
            },
        )
    }

    private fun useAndroidTts(request: SpeechRequest, token: Int) {
        if (token != generation) return
        if (!androidTts.isAvailable()) {
            val error = IllegalStateException(
                androidTtsErrorMessage() ?: "Android TTS is not available on this device."
            )
            lastError = error.message
            stateCallback(VoicePlaybackState.ERROR)
            finishCurrent(VoicePlaybackState.ERROR, token)
            return
        }
        androidTts.speak(
            request,
            onStarted = {
                if (token == generation) {
                    activeProvider = VoiceProvider.ANDROID_TTS
                    providerCallback(VoiceProvider.ANDROID_TTS)
                    stateCallback(VoicePlaybackState.SPEAKING)
                }
            },
            onFinished = { finishCurrent(VoicePlaybackState.IDLE, token) },
            onError = { error ->
                if (token == generation) {
                    activeProvider = null
                    lastError = listOfNotNull(lastError, "Android TTS failed: ${error.message}").joinToString(" ")
                    stateCallback(VoicePlaybackState.ERROR)
                    finishCurrent(VoicePlaybackState.ERROR, token)
                }
            },
        )
    }

    private fun androidTtsErrorMessage(): String? = androidTts.errorMessage

    @Synchronized
    private fun finishCurrent(result: VoicePlaybackState, token: Int) {
        if (token != generation) return
        current = null
        if (queue.isEmpty()) piperFailedForCurrentQueue = false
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
        androidTts.close()
    }
}

