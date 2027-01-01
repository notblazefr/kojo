package com.kojo.assistant.island.anim

import org.junit.Assert.assertEquals
import org.junit.Test

class IslandAnimationTest {
    @Test fun everyStoredIdRoundTrips() {
        IslandAnimation.values().forEach { assertEquals(it, IslandAnimation.fromStored(it.id)) }
    }

    @Test fun legacyNamesMapToNearestNewEffect() {
        assertEquals(IslandAnimation.DISCHARGE, IslandAnimation.fromStored("ELECTRIC"))
        assertEquals(IslandAnimation.SONAR, IslandAnimation.fromStored("PULSE"))
        assertEquals(IslandAnimation.PLASMA_FLOW, IslandAnimation.fromStored("FLOW"))
        assertEquals(IslandAnimation.ORBIT_BEAM, IslandAnimation.fromStored("GLOW"))
        assertEquals(IslandAnimation.STATIC, IslandAnimation.fromStored("NONE"))
    }

    @Test fun invalidAndMissingValuesUseDefault() {
        assertEquals(IslandAnimation.DEFAULT, IslandAnimation.fromStored(null))
        assertEquals(IslandAnimation.DEFAULT, IslandAnimation.fromStored("unknown"))
    }
}
