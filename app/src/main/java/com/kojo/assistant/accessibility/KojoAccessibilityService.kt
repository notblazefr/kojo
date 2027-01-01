package com.kojo.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.WindowManager

/**
 * Optional, user-enabled action bridge.
 * Does not inspect or export screen text, screenshots, view labels, or UI hierarchy.
 */
class KojoAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Deliberately no passive event inspection or screen monitoring.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (activeService === this) activeService = null
        super.onDestroy()
    }

    private fun runAction(action: String, text: String?): Boolean {
        return when (action) {
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "type_text" -> {
                if (text.isNullOrBlank() || text.length > 300) return false
                // Only target the focused input. Never enumerate or read screen nodes.
                val focused = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    ?: return false
                val result = focused.isEditable && focused.performAction(
                    AccessibilityNodeInfo.ACTION_SET_TEXT,
                    Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                    }
                )
                focused.recycle()
                result
            }
            "scroll_up" -> swipe(verticalUp = true)
            "scroll_down" -> swipe(verticalUp = false)
            else -> false
        }
    }

    private fun swipe(verticalUp: Boolean): Boolean {
        val manager = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        manager.defaultDisplay.getRealMetrics(metrics)
        val x = metrics.widthPixels * 0.5f
        val startY = if (verticalUp) metrics.heightPixels * 0.75f else metrics.heightPixels * 0.30f
        val endY = if (verticalUp) metrics.heightPixels * 0.30f else metrics.heightPixels * 0.75f
        val path = Path().apply { moveTo(x, startY); lineTo(x, endY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 350))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        @Volatile private var activeService: KojoAccessibilityService? = null

        fun isEnabledInProcess(): Boolean = activeService != null

        fun performKojoAction(action: String, text: String? = null): Boolean =
            activeService?.runAction(action, text) ?: false
    }
}
