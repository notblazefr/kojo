package com.kojo.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kojo.assistant.ui.commands.CommandScreen
import com.kojo.assistant.ui.theme.KojoTheme

class CommandActivity : ComponentActivity() {
    private var overlaySession by mutableStateOf(false)

    companion object {
        const val EXTRA_START_VOICE = "start_voice"
        const val EXTRA_TOGGLE_LISTENING = "toggle_listening"
        const val EXTRA_OVERLAY_SESSION = "overlay_session"
        const val EXTRA_SESSION_ID = "session_id"
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        overlaySession = intent.getBooleanExtra(EXTRA_OVERLAY_SESSION, false)
        if (intent.getBooleanExtra(EXTRA_TOGGLE_LISTENING, false)) {
            sendBroadcast(
                Intent(com.kojo.assistant.service.KojoOverlayService.ACTION_TOGGLE_LISTENING)
                    .setPackage(packageName)
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launchedFromOverlay = intent.getBooleanExtra(EXTRA_START_VOICE, false)
        overlaySession = intent.getBooleanExtra(EXTRA_OVERLAY_SESSION, false)
        if (launchedFromOverlay) {
            // Invisible recognizer host: 1px, no touches, no focus, fully transparent to Android.
            window.addFlags(com.kojo.assistant.service.OverlayTouch.HOST_WINDOW_FLAGS)
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setBackgroundDrawableResource(android.R.color.transparent)
            window.setGravity(android.view.Gravity.TOP or android.view.Gravity.START)
            window.setLayout(1, 1)
            window.attributes = window.attributes.apply { alpha = 0f }
            window.decorView.alpha = 0f
        }
        com.kojo.assistant.service.TapTrace.mark("host onCreate")
        setContent {
            KojoTheme {
                CommandScreen(
                    onBack = ::finish,
                    autoStartVoice = launchedFromOverlay,
                    overlaySession = overlaySession,
                    sessionId = intent.getLongExtra(EXTRA_SESSION_ID, 0L),
                    // Run the voice logic only; don't build an invisible screen on the main thread.
                    headless = launchedFromOverlay,
                )
            }
        }
    }
}