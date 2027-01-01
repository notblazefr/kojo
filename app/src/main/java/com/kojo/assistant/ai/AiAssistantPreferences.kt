package com.kojo.assistant.ai

import android.content.Context
import com.kojo.assistant.ui.theme.KojoAppearance

object AiAssistantPreferences {
    private const val KEY_AI_ENABLED = "ai_assistant_enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AI_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AI_ENABLED, enabled)
            .apply()
    }
}
