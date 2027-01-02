package com.kojo.engine.runtime

import android.content.Context
import com.github.csukuangfj.piper.phonemize.piperPhonemizeInitialize
import com.github.csukuangfj.piper.phonemize.piperPhonemizeText
import com.kojo.engineprototype.KojoEngineApi
import com.kojo.engineprototype.KojoEngineAudio
import com.kojo.engineprototype.KojoEnginePlugin
import com.kojo.engineprototype.KojoEngineSession
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Concrete optional runtime implementation. It compiles against the host API
 * but deliberately does not package host API classes into its own AAR/DEX.
 */
class SherpaPiperEnginePlugin : KojoEnginePlugin {
    override val engineId: String = "sherpa-onnx-piper"
    override val engineVersion: String = "2.0.4-piper-phonemize-1.6.1"
    override val hostApiVersion: Int = KojoEngineApi.VERSION

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var phonemizerDataPath: String? = null

    private val sessions = ConcurrentHashMap.newKeySet<RuntimeSession>()

    // Compatibility path for callers using the host APK's bundled eSpeak assets.
    override fun initialize(context: Context) {
        val applicationContext = context.applicationContext
        synchronized(this) {
            if (appContext == null) {
                val status = piperPhonemizeInitialize(applicationContext)
                check(status >= 0) { "Piper phonemizer could not initialize bundled eSpeak resources." }
                appContext = applicationContext
            }
        }
    }

    // The verified engine package carries its own eSpeak data outside the host APK.
    override fun initialize(context: Context, runtimeDirectory: File) {
        val applicationContext = context.applicationContext
        val dataDirectory = File(runtimeDirectory, "assets/espeak-ng-data").canonicalFile
        check(dataDirectory.isDirectory && dataDirectory.listFiles()?.isNotEmpty() == true) {
            "Engine package eSpeak NG resources are missing."
        }
        synchronized(this) {
            if (phonemizerDataPath != dataDirectory.absolutePath) {
                val status = piperPhonemizeInitialize(dataDirectory.absolutePath)
                check(status >= 0) { "Piper phonemizer could not initialize packaged eSpeak resources." }
                phonemizerDataPath = dataDirectory.absolutePath
            }
            appContext = applicationContext
        }
    }

    override fun healthCheck(): Boolean = appContext != null

    override fun open(
        modelDirectory: File,
        modelFile: String,
        numThreads: Int,
    ): KojoEngineSession {
        check(healthCheck()) { "Sherpa/Piper runtime has not been initialized." }
        require(numThreads > 0) { "Thread count must be positive." }

        val root = modelDirectory.canonicalFile
        require(root.isDirectory) { "Piper model directory does not exist." }
        val model = File(root, modelFile).canonicalFile
        val tokens = File(root, "tokens.txt").canonicalFile
        require(model.toPath().startsWith(root.toPath()) && model.isFile) {
            "Piper model file is missing or outside its model directory."
        }
        require(tokens.toPath().startsWith(root.toPath()) && tokens.isFile) {
            "Piper tokens file is missing or outside its model directory."
        }

        val tts = OfflineTts(
            config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = model.absolutePath,
                        tokens = tokens.absolutePath,
                    ),
                    numThreads = numThreads.coerceIn(1, 2),
                    debug = false,
                    provider = "cpu",
                ),
                maxNumSentences = 1,
            )
        )
        val session = RuntimeSession(tts) { closed -> sessions.remove(closed) }
        sessions += session
        return session
    }

    override fun close() {
        sessions.toList().forEach { runCatching { it.close() } }
        appContext = null
    }

    private class RuntimeSession(
        private val tts: OfflineTts,
        private val onClose: (RuntimeSession) -> Unit,
    ) : KojoEngineSession {
        private val closed = AtomicBoolean(false)

        override fun synthesize(text: String, speed: Float): KojoEngineAudio {
            check(!closed.get()) { "Piper engine session is closed." }
            require(text.isNotBlank()) { "Text to synthesize is empty." }
            val language = tts.lang().takeIf { it.isNotBlank() } ?: "en-us"
            val phonemized = piperPhonemizeText(text, language)
                ?: error("Piper could not phonemize text for language $language.")
            val phonemes = try {
                Array(phonemized.numSentences) { index -> phonemized.getPhonemes(index) }
                    .filter { it.isNotEmpty() }
                    .toTypedArray()
                    .also { check(it.isNotEmpty()) { "Piper returned no phonemes." } }
            } finally {
                phonemized.close()
            }
            val audio = tts.generateWithConfig(
                "",
                GenerationConfig(phonemeCodepoints = phonemes).apply {
                    sid = 0
                    this.speed = speed.coerceIn(0.7f, 1.3f)
                    silenceScale = 0.2f
                },
            )
            check(audio.samples.isNotEmpty()) { "Piper returned empty audio." }
            check(audio.sampleRate > 0) { "Piper returned an invalid sample rate." }
            return KojoEngineAudio(audio.samples, audio.sampleRate)
        }

        override fun close() {
            if (closed.compareAndSet(false, true)) {
                try {
                    tts.release()
                } finally {
                    onClose(this)
                }
            }
        }
    }
}
