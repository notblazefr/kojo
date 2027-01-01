package com.kojo.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePolicyTest {
    @Test fun defaultSettingsPreferPiper() {
        val settings = VoiceSettings()
        assertTrue(settings.enabled)
        assertTrue(settings.autoSpeak)
        assertEquals(VoiceMode.PIPER, settings.voiceMode)
        assertEquals(1f, settings.speechRate)
        assertEquals(1f, settings.pitch)
    }

    @Test fun piperIsSelectedWhenPreferredAndInstalled() {
        assertEquals(VoiceProvider.PIPER, HybridProviderPolicy.choose(VoiceMode.PIPER, true))
    }

    @Test fun androidTtsIsSelectedWhenPiperIsMissing() {
        assertEquals(VoiceProvider.ANDROID_TTS, HybridProviderPolicy.choose(VoiceMode.PIPER, false))
    }

    @Test fun androidTtsCanBeSelectedExplicitly() {
        assertEquals(VoiceProvider.ANDROID_TTS, HybridProviderPolicy.choose(VoiceMode.ANDROID_TTS, true))
    }
}
