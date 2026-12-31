package com.kojo.assistant.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticleOrbTest {
    @Test fun floatingButtonDefaultsToMinimalVioletAndParsesStoredChoice() {
        assertEquals(FloatingButtonType.MINIMAL_VIOLET, FloatingButtonType.fromId(null))
        assertEquals(FloatingButtonType.PARTICLE_ORB, FloatingButtonType.fromId("particle_orb"))
        assertEquals(FloatingButtonType.MINIMAL_VIOLET, FloatingButtonType.fromId("unknown"))
    }

    @Test fun layoutIsDeterministic() {
        assertEquals(ParticleField().particles.map { it.angle }, ParticleField().particles.map { it.angle })
    }

    @Test fun particlesStartAtCentreAndAllSettle() {
        val field = ParticleField()
        field.particles.forEach {
            assertEquals(0f, field.travel(it, 0f), 0f)
            assertEquals(1f, field.travel(it, 1f), 0.001f)
            assertTrue(it.orbit < 1f)
        }
    }

    @Test fun statusStringsMapToStates() {
        fun check(expected: OverlayStatus, text: String) = assertEquals(expected, OverlayStatus.from(text))
        check(OverlayStatus.PLACEHOLDER, "Type a command or use offline voice input.")
        check(OverlayStatus.PROCESSING, "Starting Android microphone…")
        check(OverlayStatus.LISTENING, "Command completed. Listening for a follow-up…")
        check(OverlayStatus.FINISHED, "Listening stopped.")
        check(OverlayStatus.FINISHED, "Permission denied. That feature can't run without it.")
    }

    @Test fun dockedOrbFitsBesideCentredIsland() {
        for (screen in listOf(320, 360, 393, 412, 600, 900)) {
            val margin = (screen - OrbDock.islandWidth(screen)) / 2
            assertTrue(OrbDock.orbSize(screen) + OrbDock.MARGIN <= margin)
        }
    }

    @Test fun sessionReportsAreRouted() {
        fun check(expected: SessionAction, current: Boolean, active: Boolean, status: OverlayStatus) =
            assertEquals(expected, SessionAction.from(current, active, status))
        check(SessionAction.FINISH, true, true, OverlayStatus.FINISHED)
        check(SessionAction.UPDATE, true, true, OverlayStatus.LISTENING)
        check(SessionAction.IGNORE, false, true, OverlayStatus.FINISHED)
        check(SessionAction.IGNORE, false, true, OverlayStatus.LISTENING)
        check(SessionAction.IGNORE, true, false, OverlayStatus.FINISHED)
        check(SessionAction.STOP_HOST, true, false, OverlayStatus.LISTENING)
    }
}
