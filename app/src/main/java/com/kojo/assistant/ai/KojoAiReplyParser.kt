package com.kojo.assistant.ai

import org.json.JSONObject

sealed interface KojoAiReply {
    data class Chat(val text: String) : KojoAiReply
    data class Clarification(val question: String) : KojoAiReply
    data class Actions(val steps: List<KojoAiAction>) : KojoAiReply
}

sealed interface KojoAiAction {
    data object Back : KojoAiAction
    data object Home : KojoAiAction
    data object ScrollUp : KojoAiAction
    data object ScrollDown : KojoAiAction
    data class TypeText(val text: String) : KojoAiAction
}

/** Strict allowlist parser. No coordinates, arbitrary intents, shell, or code execution. */
object KojoAiReplyParser {
    fun parse(raw: String): KojoAiReply? {
        val jsonText = raw.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```").trim()
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        return when (root.optString("type").uppercase()) {
            "CHAT" -> root.optString("text").trim().takeIf { it.isNotBlank() }?.let(KojoAiReply::Chat)
            "CLARIFICATION" -> root.optString("question").trim().takeIf { it.isNotBlank() }?.let(KojoAiReply::Clarification)
            "ACTION" -> {
                val array = root.optJSONArray("steps") ?: return null
                if (array.length() !in 1..3) return null
                val steps = buildList {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: return null
                        when (item.optString("action").lowercase()) {
                            "back" -> add(KojoAiAction.Back)
                            "home" -> add(KojoAiAction.Home)
                            "scroll_up" -> add(KojoAiAction.ScrollUp)
                            "scroll_down" -> add(KojoAiAction.ScrollDown)
                            "type_text" -> {
                                val text = item.optString("text")
                                if (text.isBlank() || text.length > 300) return null
                                add(KojoAiAction.TypeText(text))
                            }
                            else -> return null
                        }
                    }
                }
                KojoAiReply.Actions(steps)
            }
            else -> null
        }
    }
}
