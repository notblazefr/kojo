package com.kojo.assistant.service

enum class OrbPhase { COLLAPSED, EXPANDING, MOVING_TO_DOCK, DOCKED_ACTIVE, MOVING_BACK, SHRINKING }

/** Sizes, in dp, for the centred island and the orb docked in its left margin. */
object OrbDock {
    const val MARGIN = 4
    private const val MIN_ISLAND = 170
    private const val MAX_ISLAND = 220
    private const val MIN_ORB = 56
    private const val MAX_ORB = 96

    fun islandWidth(screenWidth: Int) = (screenWidth * 60 / 100).coerceIn(MIN_ISLAND, MAX_ISLAND)

    fun orbSize(screenWidth: Int) =
        ((screenWidth - islandWidth(screenWidth)) / 2 - 2 * MARGIN).coerceIn(MIN_ORB, MAX_ORB)
}
