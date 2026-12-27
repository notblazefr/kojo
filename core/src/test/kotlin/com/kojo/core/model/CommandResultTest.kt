package com.kojo.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class CommandResultTest {
    @Test
    fun clarificationPreservesPrompt() {
        val result = CommandResult.NeedsClarification("Which contact did you mean?")

        assertEquals("Which contact did you mean?", result.prompt)
    }

    @Test
    fun failurePreservesMessage() {
        val result = CommandResult.Failure("Command failed")

        assertEquals("Command failed", result.message)
    }
}
