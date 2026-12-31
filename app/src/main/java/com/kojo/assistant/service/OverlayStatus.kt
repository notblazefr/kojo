package com.kojo.assistant.service

/** Classifies the status strings CommandScreen already sends to the overlay. */
enum class OverlayStatus {
    LISTENING, PROCESSING, SPEAKING, AWAITING_PERMISSION, PLACEHOLDER, FINISHED;

    val isActive get() = this == LISTENING || this == PROCESSING || this == SPEAKING

    companion object {
        fun from(message: String): OverlayStatus {
            fun has(word: String) = message.contains(word, ignoreCase = true)
            return when {
                // CommandScreen's initial text; it is not the end of a session.
                message.startsWith("Type a command") -> PLACEHOLDER
                message.startsWith("Allow microphone") -> AWAITING_PERMISSION
                has("listening stopped") -> FINISHED
                has("listening") -> LISTENING
                has("processing") || has("starting") || has("loading") -> PROCESSING
                has("speaking") -> SPEAKING
                else -> FINISHED
            }
        }
    }
}
