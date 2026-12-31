package com.kojo.assistant.ui

import android.view.WindowManager
import com.kojo.assistant.service.FloatingButtonType
import com.kojo.assistant.service.OverlayTouch
import com.kojo.assistant.ui.components.MicState
import com.kojo.assistant.ui.theme.KojoThemes
import com.kojo.assistant.ui.theme.Panel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class QaFixTest {
    @Test fun hostWindowPassesTouchesThrough() {
        listOf(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        ).forEach { assertNotEquals(0, OverlayTouch.HOST_WINDOW_FLAGS and it) }
    }

    @Test fun storedButtonTypeRoundTrips() {
        FloatingButtonType.entries.forEach { assertEquals(it, FloatingButtonType.fromId(it.id)) }
    }

    @Test fun micStateFollowsAssistant() {
        assertEquals(MicState.READY, MicState.of(listening = false, processing = false))
        assertEquals(MicState.LISTENING, MicState.of(listening = true, processing = false))
        assertEquals(MicState.DISABLED, MicState.of(listening = false, processing = true))
    }

    @Test fun signatureIsDefaultWithItsOwnPanel() {
        assertEquals("signature", KojoThemes.byId(null).id)
        assertEquals(Panel.SIGNATURE, KojoThemes.byId(null).panel)
    }
}