package com.kojo.voice

import android.content.Context
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.github.csukuangfj.piper.phonemize.piperPhonemizeInitialize
import com.github.csukuangfj.piper.phonemize.piperPhonemizeText
import java.io.File

/**
 * KOJO-owned boundary between voice playback/model management and a concrete
 * Piper runtime. No Sherpa or phonemizer types cross this interface.
 *
 * This first implementation delegates to the existing bundled runtime. A
 * separately loaded engine can implement the same boundary in a later phase.
 */
interface PiperEngineBackend {
    val engineId: String
    val engineVersion: String
    fun open(modelDirectory: File, modelFile: String, numThreads: Int = 1): PiperEngineSession
}

interface PiperEngineSession : AutoCloseable {
    fun synthesize(text: String, speed: Float = 1f): PiperEngineAudio
}

data class PiperEngineAudio(val samples: FloatArray, val sampleRate: Int)

/** Temporary compatibility adapter preserving the current bundled Sherpa runtime. */
internal class BundledSherpaPiperEngineBackend(context: Context) : PiperEngineBackend {
    private val appContext = context.applicationContext
    override val engineId: String = "sherpa-onnx-piper"
    override val engineVersion: String = "2.0.4"

    override fun open(modelDirectory: File, modelFile: String, numThreads: Int): PiperEngineSession {
        PiperTextPhonemizer.initialize(appContext)
        val model = OfflineTts(
            config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = File(modelDirectory, modelFile).absolutePath,
                        tokens = File(modelDirectory, "tokens.txt").absolutePath,
                    ),
                    numThreads = numThreads.coerceIn(1, 2),
                    debug = false,
                    provider = "cpu",
                ),
                maxNumSentences = 1,
            )
        )
        return object : PiperEngineSession {
            override fun synthesize(text: String, speed: Float): PiperEngineAudio {
                val phonemes = PiperTextPhonemizer.phonemize(model, text)
                val audio = model.generateWithConfig(
                    "",
                    GenerationConfig(phonemeCodepoints = phonemes).apply {
                        sid = 0
                        this.speed = speed.coerceIn(0.7f, 1.3f)
                        silenceScale = 0.2f
                    },
                )
                check(audio.samples.isNotEmpty()) { "Piper returned empty audio." }
                return PiperEngineAudio(audio.samples, audio.sampleRate)
            }

            override fun close() {
                model.release()
            }
        }
    }
}

/** Piper's eSpeak frontend is separate from Sherpa ONNX in v2.x. */
internal object PiperTextPhonemizer {
    @Volatile private var initialized = false

    @Synchronized
    fun initialize(context: Context) {
        if (!initialized) {
            piperPhonemizeInitialize(context.applicationContext)
            initialized = true
        }
    }

    fun phonemize(tts: OfflineTts, text: String): Array<IntArray> {
        val language = tts.lang().takeIf { it.isNotBlank() } ?: "en-us"
        val result = piperPhonemizeText(text, language)
            ?: error("Piper couldn't phonemize the text for language $language.")
        return try {
            Array(result.numSentences) { index -> result.getPhonemes(index) }
                .filter { it.isNotEmpty() }
                .toTypedArray()
                .also { check(it.isNotEmpty()) { "Piper returned no phonemes." } }
        } finally {
            result.close()
        }
    }
}

/**
 * Process-wide backend selection. The bundled adapter remains the safe default
 * during migration; a verified optional engine loader can register its backend
 * before KOJO creates its voice engine or starts model installation.
 */
object PiperEngineBackendRegistry {
    @Volatile private var installedBackend: PiperEngineBackend? = null

    fun current(context: Context): PiperEngineBackend =
        installedBackend ?: BundledSherpaPiperEngineBackend(context.applicationContext)

    @Synchronized
    fun install(backend: PiperEngineBackend) {
        installedBackend = backend
    }

    @Synchronized
    fun resetToBundled() {
        installedBackend = null
    }
}
