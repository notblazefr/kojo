package com.kojo.assistant.ui

import com.kojo.assistant.service.IslandAnimation
import com.kojo.assistant.ui.home.AssistantStatus
import com.kojo.assistant.ui.theme.KojoThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiRestorationTest {
    @Test
    fun availableThemesIncludeSignatureAndRestoredChoices() {
        assertEquals(
            listOf("signature", "holographic", "quantum", "obsidian", "tactical"),
            KojoThemes.all.map { it.id },
        )
    }

    @Test
    fun unknownAndRemovedThemesFallBackToSignature() {
        listOf(null, "cyberpunk", "plasma").forEach {
            assertEquals("signature", KojoThemes.byId(it).id)
        }
    }

    @Test
    fun islandAnimationDefaultsToElectric() {
        assertEquals(IslandAnimation.ELECTRIC, IslandAnimation.from(null))
        assertEquals(IslandAnimation.NONE, IslandAnimation.from("NONE"))
    }

    @Test
    fun duplicateAndEmptySendsAreBlocked() {
        assertTrue(AssistantStatus.canSubmit("open camera", false))
        assertFalse(AssistantStatus.canSubmit("open camera", true))
        assertFalse(AssistantStatus.canSubmit("  ", false))
        assertTrue(AssistantStatus.isProcessing("Processing command…"))
    }
}
