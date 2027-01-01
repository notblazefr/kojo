package com.kojo.voice

import android.content.SharedPreferences

object VoicePreferences {
    const val KEY_ENABLED = "voice_output_enabled"
    const val KEY_AUTO_SPEAK = "voice_auto_speak"
    const val KEY_MODE = "voice_mode"
    const val KEY_RATE = "voice_speech_rate"
    const val KEY_PITCH = "voice_pitch"
    const val KEY_ANDROID_LANGUAGE = "voice_android_language"

    fun read(preferences: SharedPreferences): VoiceSettings = VoiceSettings(
        enabled = preferences.getBoolean(KEY_ENABLED, true),
        autoSpeak = preferences.getBoolean(KEY_AUTO_SPEAK, true),
        voiceMode = runCatching { VoiceMode.valueOf(preferences.getString(KEY_MODE, VoiceMode.PIPER.name) ?: VoiceMode.PIPER.name) }.getOrDefault(VoiceMode.PIPER),
        speechRate = preferences.getFloat(KEY_RATE, 1f).coerceIn(0.7f, 1.3f),
        pitch = preferences.getFloat(KEY_PITCH, 1f).coerceIn(0.8f, 1.2f),
        androidLanguageTag = preferences.getString(KEY_ANDROID_LANGUAGE, "") ?: "",
    )
}
