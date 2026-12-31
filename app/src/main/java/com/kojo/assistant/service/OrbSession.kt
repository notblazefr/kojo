package com.kojo.assistant.service

/** What to do with a status report from a recognizer host. */
enum class SessionAction {
    IGNORE, STOP_HOST, UPDATE, FINISH;

    companion object {
        fun from(current: Boolean, active: Boolean, status: OverlayStatus): SessionAction {
            val running = status.isActive || status == OverlayStatus.AWAITING_PERMISSION
            return when {
                status == OverlayStatus.PLACEHOLDER -> IGNORE
                // A host that is still listening after every session ended must be stopped.
                running && !active -> STOP_HOST
                !current || !active -> IGNORE
                running -> UPDATE
                else -> FINISH
            }
        }
    }
}
