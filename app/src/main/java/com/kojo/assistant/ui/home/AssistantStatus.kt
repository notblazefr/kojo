package com.kojo.assistant.ui.home

/** Pure helpers over the status strings CommandScreen already produces. */
object AssistantStatus {
    fun isProcessing(status: String) = listOf("Processing", "Starting", "Loading").any { status.startsWith(it) }
    fun isIdle(status: String) = status.startsWith("Type a command")
    fun canSubmit(message: String, processing: Boolean) = message.isNotBlank() && !processing
}
