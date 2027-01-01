package com.kojo.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.GenerationConfig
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
    @Volatile private var loadedQuality: PiperVoiceQuality? = null
    @Volatile private var loadedRevision: Long = -1L
    @Volatile private var tts: OfflineTts? = null

    override fun isAvailable(): Boolean = manager.selectedQuality() != null

    override fun speak(
        request: SpeechRequest,
        onStarted: () -> Unit,
        onFinished: () -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        val quality = manager.selectedQuality()
        if (quality == null) {
            onError(IllegalStateException("No Piper voice is installed."))
            return
        }
        cancelled = AtomicBoolean(false)
        val token = cancelled
        executor.execute {
            try {
                val engine = synchronized(this) {
                    val revision = manager.revision()
                    if (tts == null || loadedQuality != quality || loadedRevision != revision) {
                        tts?.release()
                        tts = manager.createTts(quality, numThreads = 1)
                        loadedQuality = quality
                        loadedRevision = revision
                    }
                    tts ?: error("Piper engine failed to initialize.")
                }
                val phonemes = PiperTextPhonemizer.phonemize(engine, request.text)
                val audio = engine.generateWithConfig(
                    "",
                    GenerationConfig(phonemeCodepoints = phonemes).apply {
                        sid = 0
                        speed = request.speechRate.coerceIn(0.7f, 1.3f)
                        silenceScale = 0.2f
                    },
                )
                check(audio.samples.isNotEmpty()) { "Piper returned empty audio." }
                if (token.get()) return@execute
                val pcm = ShortArray(audio.samples.size) { index ->
                    (audio.samples[index].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                }
                val minBuffer = AudioTrack.getMinBufferSize(
                    audio.sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                check(minBuffer > 0) { "Piper audio format is not supported on this device." }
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
                            .setSampleRate(audio.sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    // STREAM avoids the small static-buffer limit on longer responses.
                    .setBufferSizeInBytes(maxOf(minBuffer, 64 * 1024))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                activeTrack = output
                onStarted()
                output.play()
                var offset = 0
                while (offset < pcm.size && !token.get()) {
                    val count = minOf(4096, pcm.size - offset)
                    val written = output.write(pcm, offset, count, AudioTrack.WRITE_BLOCKING)
                    check(written > 0) { "Piper audio playback stopped while writing." }
                    offset += written
                }
                while (!token.get() && output.playbackHeadPosition < pcm.size) {
                    Thread.sleep(12L)
                }
                if (token.get()) {
                    runCatching { output.pause() }
                    runCatching { output.flush() }
                }
                runCatching { output.stop() }
                output.release()
                activeTrack = null
                if (!token.get()) onFinished()
            } catch (error: Throwable) {
                activeTrack?.let { runCatching { it.release() } }
                activeTrack = null
                if (!token.get()) onError(error)
            }
        }
    }

    override fun stop() {
        cancelled.set(true)
        activeTrack?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
        activeTrack = null
    }

    override fun close() {
        stop()
        executor.shutdownNow()
        synchronized(this) {
            tts?.release()
            tts = null
            loadedQuality = null
            loadedRevision = -1L
        }
    }
}
