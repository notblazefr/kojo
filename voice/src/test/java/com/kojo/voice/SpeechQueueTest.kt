package com.kojo.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechQueueTest {
    @Test fun preservesChunkOrder() {
        val queue = SpeechRequestQueue()
        queue.enqueue(SpeechRequest("First."))
        queue.enqueue(SpeechRequest("Second."))
        assertEquals("First.", queue.poll()?.text)
        assertEquals("Second.", queue.poll()?.text)
        assertNull(queue.poll())
    }

    @Test fun pauseCanRequeueCurrentChunkAtFront() {
        val queue = SpeechRequestQueue()
        queue.enqueue(SpeechRequest("Next."))
        queue.requeueCurrent(SpeechRequest("Current."))
        assertEquals("Current.", queue.poll()?.text)
        assertEquals("Next.", queue.poll()?.text)
    }

    @Test fun stopClearsPendingChunks() {
        val queue = SpeechRequestQueue()
        queue.enqueue(SpeechRequest("One."))
        queue.enqueue(SpeechRequest("Two."))
        queue.clear()
        assertTrue(queue.isEmpty())
        assertNull(queue.poll())
    }
}
