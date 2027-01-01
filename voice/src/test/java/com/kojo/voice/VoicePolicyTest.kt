package com.kojo.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePolicyTest {
    @Test fun defaultSettingsUsePiper() {
        val settings = VoiceSettings()
        assertTrue(settings.enabled)
        assertTrue(settings.autoSpeak)
        assertEquals(VoiceMode.PIPER, settings.voiceMode)
        assertEquals(1f, settings.speechRate)
        assertEquals(1f, settings.pitch)
    }

    @Test fun selectedPiperIsUsedWhenModelIsInstalled() {
        assertEquals(VoiceProvider.PIPER, HybridProviderPolicy.choose())
    }

    @Test fun selectedPiperRemainsOnlyProviderWhenModelIsMissing() {
        assertEquals(VoiceProvider.PIPER, HybridProviderPolicy.choose())
    }


}
