package com.kojo.assistant.service

import android.os.SystemClock
import android.util.Log
import android.view.WindowManager

object OverlayTouch {
    /** The hidden recognizer window must never take touches or focus from the app underneath. */
    const val HOST_WINDOW_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
}

/** Filter logcat by KojoPerf to see the time from tap to each step. */
object TapTrace {
    private var start = 0L
    fun begin() { start = SystemClock.uptimeMillis(); Log.d("KojoPerf", "tap") }
    fun mark(step: String) { if (start != 0L) Log.d("KojoPerf", "$step +${SystemClock.uptimeMillis() - start}ms") }
}