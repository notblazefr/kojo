package com.kojo.assistant.service

import android.content.Context
import com.kojo.assistant.ui.theme.KojoAppearance

enum class IslandAnimation(val title: String, val detail: String) {
    ELECTRIC("Electric Border", "Effects change with assistant state"),
    PULSE("Energy Pulse", "The outline breathes"),
    FLOW("Plasma Flow", "A colour gradient circles the edge"),
    GLOW("Minimal Glow", "A steady soft outline"),
    NONE("Static", "No animation");

    companion object {
        const val KEY = "island_animation"
        fun from(value: String?) = entries.firstOrNull { it.name == value } ?: ELECTRIC
        fun current(context: Context) = from(
            context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE).getString(KEY, null),
        )
    }
}
