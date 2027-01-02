package com.kojo.assistant.service

/** Classifies the status strings CommandScreen already sends to the overlay. */
enum class OverlayStatus {
    LISTENING, PROCESSING, SPEAKING, PAUSED, AWAITING_PERMISSION, PLACEHOLDER, FINISHED;

    val isActive get() = this == LISTENING || this == PROCESSING || this == SPEAKING || this == PAUSED

    companion object {
        fun from(message: String): OverlayStatus {
            fun has(word: String) = message.contains(word, ignoreCase = true)
            return when {
                // CommandScreen's initial text; it is not the end of a session.
                message.startsWith("Type a command") -> PLACEHOLDER
                message.startsWith("Allow microphone") -> AWAITING_PERMISSION
                has("listening stopped") -> FINISHED
                has("listening") -> LISTENING
                has("processing") || has("starting") || has("loading") ||
                    has("queued") || has("restarting") || has("thinking") ||
                    has("recognizing") || has("opening") || has("working") -> PROCESSING
                has("speech paused") || has("paused") -> PAUSED
                has("speaking") -> SPEAKING
                else -> FINISHED
            }
        }
    }
}
