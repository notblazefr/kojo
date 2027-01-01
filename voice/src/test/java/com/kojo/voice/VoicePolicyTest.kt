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
        assertEquals("", settings.androidLanguageTag)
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
    @Test fun mediumPiperSpeakerArchivesHaveIndependentModelPaths() {
        assertEquals(
            listOf("lessac", "amy", "hfc_female", "ryan"),
            PiperSpeaker.entries.map { it.slug },
        )
        PiperSpeaker.entries.forEach { speaker ->
            assertTrue(speaker.url.endsWith("/${speaker.archiveName}"))
            assertTrue(speaker.modelFile.endsWith("-medium.onnx"))
            assertTrue(speaker.directoryName.startsWith("vits-piper-en_US-"))
        }
    }

    @Test fun mediumPiperSpeakerArchiveSizesArePinned() {
        assertEquals(67_230_653L, PiperSpeaker.LESSAC.archiveBytes)
        assertEquals(67_223_746L, PiperSpeaker.AMY.archiveBytes)
        assertEquals(67_228_166L, PiperSpeaker.HFC_FEMALE.archiveBytes)
        assertEquals(67_213_100L, PiperSpeaker.RYAN.archiveBytes)
    }

    @Test fun androidTtsLanguageTagIsCarriedBySpeechRequest() {
        val request = SpeechRequest(
            text = "Namaste",
            speechRate = 1.1f,
            pitch = 0.95f,
            androidLanguageTag = "hi-IN",
        )
        assertEquals("hi-IN", request.androidLanguageTag)
        assertEquals(1.1f, request.speechRate)
        assertEquals(0.95f, request.pitch)
    }

}
