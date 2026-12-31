package com.kojo.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePolicyTest {
    @Test fun defaultSettingsUseDeviceVoice() {
        val settings = VoiceSettings()
        assertTrue(settings.enabled)
        assertTrue(settings.autoSpeak)
        assertEquals(VoiceMode.DEVICE, settings.voiceMode)
        assertEquals(1f, settings.speechRate)
        assertEquals(1f, settings.pitch)
    }

    @Test fun selectedPiperIsUsedWhenModelIsInstalled() {
        assertEquals(VoiceProvider.PIPER, HybridProviderPolicy.choose(VoiceMode.PIPER, true))
    }

    @Test fun selectedPiperFallsBackToDeviceWhenModelIsMissing() {
        assertEquals(VoiceProvider.ANDROID, HybridProviderPolicy.choose(VoiceMode.PIPER, false))
    }

    @Test fun deviceVoiceModeAlwaysUsesAndroidTts() {
        assertEquals(VoiceProvider.ANDROID, HybridProviderPolicy.choose(VoiceMode.DEVICE, true))
    }
}
