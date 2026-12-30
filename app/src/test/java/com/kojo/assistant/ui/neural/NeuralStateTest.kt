package com.kojo.assistant.ui.neural

import org.junit.Assert.assertEquals
import org.junit.Test

class NeuralStateTest {
    @Test
    fun mapsAppStatuses() {
        val from = NeuralCoreState.Companion::from
        assertEquals(NeuralCoreState.THINKING, from("Processing Android speech…"))
        assertEquals(NeuralCoreState.LISTENING, from("Listening offline. Say one command."))
        assertEquals(NeuralCoreState.SUCCESS, from("Command completed. Listening for a follow-up…"))
        assertEquals(NeuralCoreState.ERROR, from("I couldn't understand that. Try again."))
        assertEquals(NeuralCoreState.IDLE, from("Listening stopped."))
    }
}
