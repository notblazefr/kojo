package com.kojo.assistant.service

enum class OrbPhase { COLLAPSED, EXPANDING, MOVING_TO_DOCK, DOCKED_ACTIVE, MOVING_BACK, SHRINKING }

/** Sizes, in dp, for the orb docked beside the island. */
object OrbDock {
    const val ISLAND_WIDTH = 250
    const val MARGIN = 4
    private const val MIN_SIZE = 72
    private const val MAX_SIZE = 104

    fun orbSize(screenWidth: Int) = (screenWidth - ISLAND_WIDTH - 3 * MARGIN).coerceIn(MIN_SIZE, MAX_SIZE)

    /** The island narrows only on screens too small for both. */
    fun islandWidth(screenWidth: Int) = minOf(ISLAND_WIDTH, screenWidth - orbSize(screenWidth) - 3 * MARGIN)

    /** Offset from screen centre that keeps the island to the right of the orb. */
    fun islandShift(screenWidth: Int): Int {
        val centredLeft = (screenWidth - islandWidth(screenWidth)) / 2
        return (orbSize(screenWidth) + 2 * MARGIN - centredLeft).coerceAtLeast(0)
    }
}
