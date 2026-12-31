package com.kojo.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePolicyTest {
    @Test fun selectedVoiceDefaultsAreNeutralNaturalAndHybrid() {
        val settings = VoiceSettings()
        assertTrue(settings.enabled)
        assertTrue(settings.autoSpeak)
        assertTrue(settings.offlineFallback)
        assertEquals(1f, settings.speechRate)
        assertEquals(1f, settings.pitch)
    }

    @Test fun cloudBackendIsNotReportedAvailableWithoutConfiguration() {
        assertEquals(false, CloudTtsProvider(null).isAvailable())
    }
}
