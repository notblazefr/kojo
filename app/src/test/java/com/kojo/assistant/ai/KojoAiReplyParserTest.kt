package com.kojo.assistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KojoAiReplyParserTest {
    @Test fun parsesChatReply() {
        assertEquals(KojoAiReply.Chat("Hello."), KojoAiReplyParser.parse("""{"type":"CHAT","text":"Hello."}"""))
    }

    @Test fun parsesClarification() {
        assertEquals(
            KojoAiReply.Clarification("Which field?"),
            KojoAiReplyParser.parse("""{"type":"CLARIFICATION","question":"Which field?"}""")
        )
    }

    @Test fun parsesOnlyAllowlistedActions() {
        val reply = KojoAiReplyParser.parse(
            """{"type":"ACTION","steps":[{"action":"scroll_down"},{"action":"type_text","text":"hello"}]}"""
        )
        assertEquals(
            KojoAiReply.Actions(listOf(KojoAiAction.ScrollDown, KojoAiAction.TypeText("hello"))),
            reply
        )
    }

    @Test fun rejectsUnknownActionsAndLongSequences() {
        assertNull(KojoAiReplyParser.parse("""{"type":"ACTION","steps":[{"action":"launch_app"}]}"""))
        assertNull(KojoAiReplyParser.parse(
            """{"type":"ACTION","steps":[{"action":"back"},{"action":"home"},{"action":"scroll_up"},{"action":"scroll_down"}]}"""
        ))
    }

    @Test fun rejectsEmptyOrOversizedTypedText() {
        assertNull(KojoAiReplyParser.parse("""{"type":"ACTION","steps":[{"action":"type_text","text":""}]}"""))
        assertNull(KojoAiReplyParser.parse(
            """{"type":"ACTION","steps":[{"action":"type_text","text":"xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"}]}"""
        ))
    }
}
