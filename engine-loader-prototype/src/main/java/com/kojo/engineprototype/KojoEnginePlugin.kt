package com.kojo.engineprototype

/** Stable host-owned API visible to optional DEX engine packages. */
interface KojoEnginePlugin {
    val engineId: String
    val engineVersion: String
    val hostApiVersion: Int
    fun healthCheck(): Boolean
    fun close()
}

object KojoEngineApi {
    const val VERSION = 1
}
