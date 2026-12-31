package com.kojo.assistant.service

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Fixed, seeded particle layout, so the formation is identical on every expansion. */
class ParticleField(count: Int = 360, seed: Int = 41) {
    class Particle(
        val angle: Float,
        /** Final distance from the centre, 0..1 of the formation radius. */
        val orbit: Float,
        val size: Float,
        val directionX: Float,
        val directionY: Float,
        val delay: Float,
        /** Radians per second; the sign differs between layers to give depth. */
        val drift: Float,
        val layer: Int,
    )

    val layerDrifts = FloatArray(ORBITS.size) { layer ->
        (if (layer % 2 == 1) -1f else 1f) * (0.12f + layer * 0.045f)
    }
    val particles: List<Particle> = Random(seed).let { random ->
        List(count) { i ->
            val layer = i % ORBITS.size
            val angle = (i * 2 * PI / count).toFloat() + random.nextFloat() * 0.09f
            Particle(
                angle = angle,
                orbit = ORBITS[layer] + (random.nextFloat() - 0.5f) * 0.09f,
                /** Brightness group, so particles can be drawn in batches. */
                size = random.nextInt(SIZES).toFloat(),
                directionX = cos(angle),
                directionY = sin(angle),
                delay = random.nextFloat() * MAX_DELAY,
                drift = layerDrifts[layer],
                layer = layer,
            )
        }
    }

    /** Eased 0..1 travel of one particle for an overall expansion progress of 0..1. */
    fun travel(particle: Particle, progress: Float): Float {
        val local = ((progress - particle.delay) / (1f - MAX_DELAY)).coerceIn(0f, 1f)
        // Symmetric easing: collapsing is as visible as expanding.
        return local * local * (3f - 2f * local)
    }

    companion object {
        const val SIZES = 3
        private const val MAX_DELAY = 0.22f
        private val ORBITS = floatArrayOf(0.46f, 0.61f, 0.76f, 0.9f)
    }
}
