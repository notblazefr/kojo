package com.kojo.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** In-process, offline Piper synthesis. Model files remain in KOJO's private storage. */
class PiperTtsProvider(context: Context) : SpeechOutputProvider {
    override val provider = VoiceProvider.PIPER
    private val manager = PiperVoiceModelManager(context)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var cancelled = AtomicBoolean(false)
    @Volatile private var loadedModelKey: String? = null
    @Volatile private var loadedRevision: Long = -1L
    // The executor is the sole owner of OfflineTts creation, use and release.
    private var tts: OfflineTts? = null
    private val closed = AtomicBoolean(false)

    override fun isAvailable(): Boolean = !closed.get() && (manager.selectedSpeaker() != null || manager.selectedQuality() != null)

    override fun speak(
        request: SpeechRequest,
        onStarted: () -> Unit,
        onFinished: () -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        if (closed.get()) {
            onError(IllegalStateException("Piper provider is closed."))
            return
        }
        val speaker = manager.selectedSpeaker()
        val legacyQuality = if (speaker == null) manager.selectedQuality() else null
        if (speaker == null && legacyQuality == null) {
            onError(IllegalStateException("No Piper voice is installed."))
            return
        }
        val modelKey = speaker?.slug ?: "lessac-${legacyQuality!!.id}"
        cancelled = AtomicBoolean(false)
        val token = cancelled
        try {
            executor.execute {
                var output: AudioTrack? = null
                try {
                    if (token.get() || closed.get()) return@execute
                    val engine = synchronized(this) {
                        val revision = manager.revision()
                        if (tts == null || loadedModelKey != modelKey || loadedRevision != revision) {
                            tts?.release()
                            tts = null
                            loadedModelKey = null
                            loadedRevision = -1L
                            if (token.get() || closed.get()) return@synchronized null
                            tts = if (speaker != null) manager.createTts(speaker, numThreads = 1)
                                else manager.createTts(legacyQuality!!, numThreads = 1)
                            loadedModelKey = modelKey
                            loadedRevision = revision
                        }
                        tts
                    } ?: return@execute
                    if (token.get() || closed.get()) return@execute

                    val phonemes = PiperTextPhonemizer.phonemize(engine, request.text)
                    if (token.get() || closed.get()) return@execute
                    val audio = engine.generateWithConfig(
                        "",
                        GenerationConfig(phonemeCodepoints = phonemes).apply {
                            sid = 0
                            speed = request.speechRate.coerceIn(0.7f, 1.3f)
                            silenceScale = 0.2f
                        },
                    )
                    check(audio.samples.isNotEmpty()) { "Piper returned empty audio." }
                    if (token.get() || closed.get()) return@execute
                    val pcm = ShortArray(audio.samples.size) { index ->
                        (audio.samples[index].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                    }
                    val minBuffer = AudioTrack.getMinBufferSize(
                        audio.sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    )
                    check(minBuffer > 0) { "Piper audio format is not supported on this device." }
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(audio.sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(maxOf(minBuffer, 64 * 1024))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()
                    output = track
                    activeTrack = track
                    if (token.get() || closed.get()) return@execute
                    onStarted()
                    track.play()
                    var offset = 0
                    while (offset < pcm.size && !token.get() && !closed.get()) {
                        val count = minOf(4096, pcm.size - offset)
                        val written = track.write(pcm, offset, count, AudioTrack.WRITE_BLOCKING)
                        if (token.get() || closed.get()) break
                        check(written > 0) { "Piper audio playback stopped while writing." }
                        offset += written
                    }
                    while (!token.get() && !closed.get() && track.playbackHeadPosition < pcm.size) {
                        Thread.sleep(12L)
                    }
                    if (!token.get() && !closed.get()) onFinished()
                } catch (error: Throwable) {
                    if (!token.get() && !closed.get()) onError(error)
                } finally {
                    // Only the playback worker releases its AudioTrack. stop() merely
                    // signals cancellation and pauses/flushes to unblock a pending write.
                    output?.let { track ->
                        runCatching { track.pause() }
                        runCatching { track.flush() }
                        runCatching { track.stop() }
                        runCatching { track.release() }
                        if (activeTrack === track) activeTrack = null
                    }
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            onError(IllegalStateException("Piper provider is shutting down.", error))
        }
    }

    override fun stop() {
        cancelled.set(true)
        activeTrack?.let { track ->
            // Do not release here: write() may still be executing on the worker.
            runCatching { track.pause() }
            runCatching { track.flush() }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        stop()
        // Queue native engine release behind any in-flight synthesis. close() stays
        // non-blocking for callers on the Android main thread.
        try {
            executor.execute {
                synchronized(this) {
                    runCatching { tts?.release() }
                    tts = null
                    loadedModelKey = null
                    loadedRevision = -1L
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // A previously closed executor has already relinquished its resources.
        } finally {
            executor.shutdown()
        }
    }
}
