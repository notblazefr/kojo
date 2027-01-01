package com.kojo.assistant.island.anim

/** Behaviour identity only. Themes never appear here. */
enum class IslandAnimation(val id: String, val title: String, val subtitle: String) {
    ORBIT_BEAM("orbit_beam", "Orbit Beam", "A comet circles the edge"),
    PLASMA_FLOW("plasma_flow", "Plasma Flow", "Liquid waves stream through the island"),
    SCANNER("scanner", "Scanner", "A light bar sweeps side to side"),
    SONAR("sonar", "Sonar", "Rings expand outward and fade"),
    DISCHARGE("discharge", "Discharge", "Brief electric arcs crackle"),
    STATIC("static", "Static", "No animation");

    companion object {
        const val KEY = "island_animation"
        val DEFAULT = PLASMA_FLOW

        /** Accepts new ids and the old names (any case, spaces or underscores). */
        fun fromStored(value: String?): IslandAnimation {
            val key = value?.trim()?.lowercase()?.replace(' ', '_') ?: return DEFAULT
            return when (key) {
                "electric_border", "electric" -> DISCHARGE
                "none" -> STATIC
                "energy_pulse", "pulse" -> SONAR
                "minimal_glow", "glow" -> ORBIT_BEAM
                else -> values().firstOrNull { it.id == key } ?: DEFAULT
            }
        }
    }
}

/** The only thing a theme supplies. ARGB ints. */
data class IslandPalette(val primary: Int, val secondary: Int)
