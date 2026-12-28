package com.kojo.assistant.ui.splash

import org.junit.Assert.assertEquals
import org.junit.Test

class SplashLayoutTest {
    @Test
    fun wordmarkHasEqualMargins() {
        listOf(320f, 1080f, 2400f).forEach { width ->
            val layout = SplashLayout.fit(width, 192f)
            val rightMargin = width - (layout.finalLeft + layout.totalWidth)
            assertEquals(layout.finalLeft, rightMargin, 0.01f)
        }
    }
}
