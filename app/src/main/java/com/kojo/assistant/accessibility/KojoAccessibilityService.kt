package com.kojo.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Optional user-enabled bridge for future, explicitly approved UI actions.
 *
 * This first step intentionally does not inspect screen text, record events,
 * upload screen content, or perform gestures. Those capabilities will only be
 * added alongside a user-confirmed action contract and per-action safeguards.
 */
class KojoAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No passive screen monitoring in this foundation build.
    }

    override fun onInterrupt() {
        // Nothing is running to interrupt.
    }
}
