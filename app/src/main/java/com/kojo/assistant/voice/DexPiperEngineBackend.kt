package com.kojo.assistant.voice

import com.kojo.engineprototype.KojoEnginePlugin
import com.kojo.voice.PiperEngineAudio
import com.kojo.voice.PiperEngineBackend
import com.kojo.voice.PiperEngineSession
import java.io.File

/**
 * Bridges the loader's stable plugin API to KOJO's existing Piper voice API.
 * The plugin remains responsible for its native runtime and synthesis session.
 */
class DexPiperEngineBackend(
    private val plugin: KojoEnginePlugin,
) : PiperEngineBackend {
    override val engineId: String get() = plugin.engineId
    override val engineVersion: String get() = plugin.engineVersion

    override fun open(modelDirectory: File, modelFile: String, numThreads: Int): PiperEngineSession {
        val session = plugin.open(modelDirectory, modelFile, numThreads)
        return object : PiperEngineSession {
            override fun synthesize(text: String, speed: Float): PiperEngineAudio {
                val audio = session.synthesize(text, speed)
                check(audio.sampleRate > 0) { "Modular Piper engine returned an invalid sample rate." }
                check(audio.samples.isNotEmpty()) { "Modular Piper engine returned empty audio." }
                return PiperEngineAudio(audio.samples, audio.sampleRate)
            }

            override fun close() = session.close()
        }
    }
}
