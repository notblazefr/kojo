package com.kojo.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.kojo.assistant.ui.commands.CommandScreen
import com.kojo.assistant.ui.theme.KojoTheme

class CommandActivity : ComponentActivity() {\n    companion object {\n        const val EXTRA_START_VOICE = "start_voice"\n    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KojoTheme {
                CommandScreen(\n                    onBack = ::finish,\n                    autoStartVoice = intent.getBooleanExtra(EXTRA_START_VOICE, false),\n                )
            }
        }
    }
}
