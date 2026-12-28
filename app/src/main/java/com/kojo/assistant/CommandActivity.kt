package com.kojo.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.kojo.assistant.ui.commands.CommandScreen
import com.kojo.assistant.ui.theme.KojoTheme

class CommandActivity : ComponentActivity() {
    companion object {
        const val EXTRA_START_VOICE = "start_voice"
        const val EXTRA_TOGGLE_LISTENING = "toggle_listening"
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_TOGGLE_LISTENING, false)) {
            sendBroadcast(
                Intent(com.kojo.assistant.service.KojoOverlayService.ACTION_TOGGLE_LISTENING)
                    .setPackage(packageName)
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KojoTheme {
                CommandScreen(
                    onBack = ::finish,
                    autoStartVoice = intent.getBooleanExtra(EXTRA_START_VOICE, false),
                )
            }
        }
    }
}
