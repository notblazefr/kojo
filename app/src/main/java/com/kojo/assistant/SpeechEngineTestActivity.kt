package com.kojo.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.kojo.assistant.ui.speech.SpeechEngineTestScreen
import com.kojo.assistant.ui.theme.KojoTheme

class SpeechEngineTestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KojoTheme {
                SpeechEngineTestScreen(onBack = ::finish)
            }
        }
    }
}
