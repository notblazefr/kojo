package com.kojo.engineprototype

import android.content.Context
import java.io.File

/**
 * Stable host-owned contract implemented by an optional engine DEX package.
 * Implementations must keep Sherpa/phonemizer implementation types private.
 */
interface KojoEnginePlugin {
    val engineId: String
    val engineVersion: String
    val hostApiVersion: Int

    fun initialize(context: Context)

    /** Optional runtime-payload-aware initialization; older plugins keep the default behavior. */
    fun initialize(context: Context, runtimeDirectory: File) = initialize(context)

    fun healthCheck(): Boolean
    fun open(modelDirectory: File, modelFile: String, numThreads: Int): KojoEngineSession
    fun close()
}

interface KojoEngineSession {
    fun synthesize(text: String, speed: Float): KojoEngineAudio
    fun close()
}

data class KojoEngineAudio(val samples: FloatArray, val sampleRate: Int)

object KojoEngineApi {
    const val VERSION = 2
}
