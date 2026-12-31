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

    @Test fun hybridPrefersConfiguredCloudProvider() {
        assertEquals(VoiceProvider.CLOUD, HybridProviderPolicy.choose(true, true, true))
    }

    @Test fun hybridFallsBackToAndroidWhenCloudIsUnavailable() {
        assertEquals(VoiceProvider.ANDROID, HybridProviderPolicy.choose(false, true, true))
    }

    @Test fun hybridDoesNotSelectOfflineWhenFallbackIsDisabled() {
        assertEquals(null, HybridProviderPolicy.choose(false, true, false))
    }

    @Test fun hybridReportsUnavailableWhenNoProviderCanRun() {
        assertEquals(null, HybridProviderPolicy.choose(false, false, true))
    }
}
