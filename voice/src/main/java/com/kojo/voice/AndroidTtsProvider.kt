package com.kojo.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android's on-device/system TTS provider. Initialization is asynchronous; requests
 * arriving before initialization completes are retained and started when ready.
 */
class AndroidTtsProvider(context: Context) : SpeechOutputProvider {
    override val provider = VoiceProvider.ANDROID_TTS
    private val appContext = context.applicationContext
    private val closed = AtomicBoolean(false)
    private val pending = ArrayDeque<PendingSpeech>()
    private val callbacks = ConcurrentHashMap<String, PendingSpeech>()
    @Volatile private var engine: TextToSpeech? = null
    @Volatile private var initialized = false
    @Volatile private var initializationError: Throwable? = null
    val errorMessage: String? get() = initializationError?.message

    private data class PendingSpeech(
        val request: SpeechRequest,
        val onStarted: () -> Unit,
        val onFinished: () -> Unit,
        val onError: (Throwable) -> Unit,
        val id: String = UUID.randomUUID().toString(),
    )

    init {
        try {
            engine = TextToSpeech(appContext) { status ->
                synchronized(this) {
                    if (closed.get()) return@synchronized
                    if (status == TextToSpeech.SUCCESS) {
                        initialized = true
                        engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                utteranceId?.let(callbacks::get)?.onStarted?.invoke()
                            }

                            override fun onDone(utteranceId: String?) {
                                utteranceId?.let(callbacks::remove)?.onFinished?.invoke()
                            }

                            @Deprecated("Deprecated in Android API")
                            override fun onError(utteranceId: String?) {
                                utteranceId?.let(callbacks::remove)?.onError
                                    ?.invoke(IllegalStateException("Android TTS failed to synthesize speech."))
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                utteranceId?.let(callbacks::remove)?.onError
                                    ?.invoke(IllegalStateException("Android TTS failed (code $errorCode)."))
                            }
                        })
                        while (pending.isNotEmpty()) speakReady(pending.removeFirst())
                    } else {
                        initializationError = IllegalStateException("Android TTS initialization failed (status $status).")
                        while (pending.isNotEmpty()) pending.removeFirst().onError(initializationError!!)
                    }
                }
            }
        } catch (error: Throwable) {
            initializationError = error
        }
    }

    override fun isAvailable(): Boolean = !closed.get() && (initialized || initializationError == null)

    override fun speak(
        request: SpeechRequest,
        onStarted: () -> Unit,
        onFinished: () -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        val item = PendingSpeech(request, onStarted, onFinished, onError)
        synchronized(this) {
            if (closed.get()) {
                onError(IllegalStateException("Android TTS provider is closed."))
            } else if (initializationError != null) {
                onError(initializationError!!)
            } else if (!initialized) {
                pending.addLast(item)
            } else {
                speakReady(item)
            }
        }
    }

    private fun speakReady(item: PendingSpeech) {
        val tts = engine
        if (tts == null || closed.get()) {
            item.onError(IllegalStateException("Android TTS is unavailable."))
            return
        }
        try {
            val locale = item.request.androidLanguageTag
                .takeIf { it.isNotBlank() }
                ?.let { Locale.forLanguageTag(it) }
                ?: Locale.getDefault()
            val localeResult = tts.setLanguage(locale)
            if (localeResult == TextToSpeech.LANG_MISSING_DATA ||
                localeResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                item.onError(IllegalStateException("Android TTS does not have voice data for ${locale.displayName}."))
                return
            }
            tts.setSpeechRate(item.request.speechRate.coerceIn(0.7f, 1.3f))
            tts.setPitch(item.request.pitch.coerceIn(0.8f, 1.2f))
            callbacks[item.id] = item
            val result = tts.speak(item.request.text, TextToSpeech.QUEUE_FLUSH, null, item.id)
            if (result == TextToSpeech.ERROR) {
                callbacks.remove(item.id)
                item.onError(IllegalStateException("Android TTS rejected the speech request."))
            }
        } catch (error: Throwable) {
            callbacks.remove(item.id)
            item.onError(error)
        }
    }

    override fun stop() {
        synchronized(this) {
            pending.clear()
            callbacks.clear()
            runCatching { engine?.stop() }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        synchronized(this) {
            pending.clear()
            callbacks.clear()
            runCatching { engine?.stop() }
            runCatching { engine?.shutdown() }
            engine = null
            initialized = false
        }
    }
}
