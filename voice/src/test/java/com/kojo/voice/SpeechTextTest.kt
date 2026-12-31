package com.kojo.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {
    @Test fun removesMarkdownAndCodeBlocks() {
        val source = """**Hello** world. ```kotlin
ignored()
``` Visit [KOJO](https://kojo.example)."""
        assertEquals("Hello world. Visit KOJO.", SpeechText.prepare(source))
    }

    @Test fun chunksLongResponsesWithoutDroppingText() {
        val source = (1..20).joinToString(" ") { "Sentence $it." }
        val chunks = SpeechText.chunks(source, maxChars = 48)
        assertTrue(chunks.size > 1)
        assertEquals(source, chunks.joinToString(" "))
        assertTrue(chunks.all { it.length <= 48 })
    }
}
