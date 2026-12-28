package com.kojo.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.kojo.assistant.ui.commands.CommandScreen
import com.kojo.assistant.ui.theme.KojoTheme

class CommandActivity : ComponentActivity() {
    companion object {
        const val EXTRA_START_VOICE = "start_voice"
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
