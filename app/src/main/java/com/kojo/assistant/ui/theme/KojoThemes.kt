package com.kojo.assistant.ui.theme

import android.content.Context

enum class Texture { SCANLINES, IRIDESCENT, STARS, PLAIN, PLASMA, GRID, SIGNATURE }
enum class Panel { SIGNATURE, CUT, HOLO, CAPSULE, HAIRLINE, LIQUID, INSTRUMENT }

data class KojoSpec(
    val id: String, val name: String, val note: String,
    val background: Long, val surface: Long, val ink: Long, val sub: Long,
    val accent: Long, val accent2: Long, val onAccent: Long,
    val font: String, val texture: Texture, val panel: Panel,
    val islandCorner: Float,
)

object KojoThemes {
    const val KEY_THEME = "theme_id"
    const val KEY_AMBIENT = "ambient_motion"
    const val KEY_EFFECTS = "visual_effects"

    val all = listOf(
        KojoSpec("signature", "KOJO Signature", "Near-black with solid violet controls",
            0xFF050508, 0xFF111116, 0xFFF5F3FA, 0xFFA6A3B3, 0xFF8B5CF6, 0xFF6D3FD4, 0xFFFFFFFF,
            "sans-serif", Texture.SIGNATURE, Panel.SIGNATURE, 0.5f),
        KojoSpec("holographic", "Holographic", "Iridescent floating panels",
            0xFF0B0C1C, 0xE01C1D3A, 0xFFFFFFFF, 0xFFC8D3F5, 0xFFA5F3FC, 0xFFF0ABFC, 0xFF14152B,
            "sans-serif-light", Texture.IRIDESCENT, Panel.HOLO, 0.5f),
        KojoSpec("quantum", "Quantum", "Deep space and energy capsules",
            0xFF030512, 0xFF101B45, 0xFFEAF0FF, 0xFF93A8D8, 0xFF60A5FA, 0xFF8B5CF6, 0xFF030512,
            "sans-serif", Texture.STARS, Panel.CAPSULE, 0.5f),
        KojoSpec("obsidian", "Minimal Obsidian", "Monochrome hairlines",
            0xFF0A0A0A, 0xFF121212, 0xFFF2F1EE, 0xFF9A9893, 0xFFF2F1EE, 0xFF6B6A66, 0xFF0A0A0A,
            "serif", Texture.PLAIN, Panel.HAIRLINE, 0.25f),
        KojoSpec("tactical", "Tactical", "Instrument panels, amber and olive",
            0xFF10130E, 0xFF191D15, 0xFFE5E7D6, 0xFF9DA48A, 0xFFE0A526, 0xFF6B7A45, 0xFF10130E,
            "sans-serif-condensed", Texture.GRID, Panel.INSTRUMENT, 0.08f),
    )

    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: all.first { it.id == "signature" }

    fun current(context: Context) = byId(
        context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, null),
    )
}