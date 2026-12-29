package com.kojo.assistant.ui.v2

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import kotlin.math.*
import kotlin.random.Random

enum class OrbMode { IDLE, LISTENING, AI_SPEAKING }

private val Plasma = Color(0xFF8B5CF6)
private val Deep = Color(0xFF4C1D95)
private val Light = Color(0xFFC4B5FD)
private val White = Color(0xFFF5F3FF)
private const val TAU = 6.2831855f

private class Motion {
    var time = 0f
    var flow = 0f
    var loud = 0f
    var pitch = 0f
    var listen = 0f
}

private class Particles(val count: Int) {
    private val random = Random(7)
    val angle = FloatArray(count) { random.nextFloat() * TAU }
    val radius = FloatArray(count) { 0.55f + random.nextFloat() * 0.75f }
    val speed = FloatArray(count) { (random.nextFloat() - 0.35f) * 0.5f }
    val seed = FloatArray(count) { random.nextFloat() * TAU }
    val buckets = Array(3) { FloatArray((count + 2) / 3 * 2) }
}

/**
 * amplitude: RMS of KOJO's OUTPUT audio, 0..1. pitchHz: its F0, or 0 if unvoiced or uncertain.
 * Both are ignored unless mode is AI_SPEAKING and audioAvailable is true.
 */
@Composable
fun PlasmaCoreOrb(
    size: Dp,
    modifier: Modifier = Modifier,
    mode: OrbMode = OrbMode.IDLE,
    amplitude: Float = 0f,
    pitchHz: Float = 0f,
    audioAvailable: Boolean = false,
    particleCount: Int = 240,
) {
    val motion = remember { Motion() }
    var frame by remember { mutableLongStateOf(0L) }
    val currentMode by rememberUpdatedState(mode)
    val currentAmplitude by rememberUpdatedState(amplitude)
    val currentPitch by rememberUpdatedState(pitchHz)
    val available by rememberUpdatedState(audioAvailable)
    val particles = remember(particleCount) { Particles(particleCount) }
    val animate = remember { ValueAnimator.areAnimatorsEnabled() }

    // Compose stops delivering frames while the activity is stopped.
    LaunchedEffect(animate) {
        var last = 0L
        while (animate) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                val speaking = currentMode == OrbMode.AI_SPEAKING && available
                val rms = currentAmplitude.takeIf { speaking && it.isFinite() } ?: 0f
                val loud = if (rms > 0.003f) ((20f * log10(rms) + 50f) / 40f).coerceIn(0f, 1f) else 0f
                val pitch = if (speaking && currentPitch in 70f..450f) (currentPitch - 70f) / 380f else 0f
                // Quick rise, slower fall.
                motion.loud += (loud - motion.loud) * (1f - exp(-dt * if (loud > motion.loud) 18f else 7f))
                motion.pitch += (pitch - motion.pitch) * (1f - exp(-dt * 6f))
                val listening = if (currentMode == OrbMode.LISTENING) 1f else 0f
                motion.listen += (listening - motion.listen) * (1f - exp(-dt * 5f))
                motion.time += dt
                motion.flow += dt * (1f + motion.pitch * 2.2f) // accumulated, so speed never jumps
                frame = now
            }
        }
    }

    Spacer(
        modifier.size(size).drawWithCache {
            val half = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val base = half * 0.62f
            val halo = Brush.radialGradient(listOf(Plasma.copy(alpha = 0.45f), Deep.copy(alpha = 0.2f), Color.Transparent), center, half)
            val body = Brush.radialGradient(
                0f to Light, 0.35f to Plasma, 0.75f to Deep, 1f to Color(0xFF1E0A47),
                center = center - Offset(base * 0.18f, base * 0.22f), radius = base * 1.25f,
            )
            val heart = Brush.radialGradient(
                0f to Light.copy(alpha = 0.82f),
                0.22f to Plasma.copy(alpha = 0.48f),
                0.72f to Color.Transparent,
                center = center - Offset(base * 0.12f, base * 0.14f),
                radius = base * 0.48f,
            )
            val path = Path()
            val dot = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                strokeCap = android.graphics.Paint.Cap.ROUND
            }
            onDrawBehind {
                frame // redraw each frame without recomposing
                val t = motion.time
                val flow = motion.flow
                val pitch = motion.pitch
                val breathe = 1f + 0.015f * sin(t * 1.6f) * (1f - motion.loud)
                drawCircle(halo, half, center)
                scale(breathe + 0.22f * motion.loud, pivot = center) {
                    fun edge(a: Float, layer: Int): Float = base * (1f +
                        0.018f * sin(3 * a + flow * 0.55f + layer * 2f) +
                        0.012f * sin(5 * a - flow * 0.8f + layer) +
                        (0.003f + 0.008f * pitch) * sin(9 * a + flow * 1.8f))

                    fun blob(layer: Int, grow: Float) {
                        path.reset()
                        for (i in 0..72) {
                            val a = i / 72f * TAU
                            val r = edge(a, layer) * grow
                            val x = center.x + cos(a) * r
                            val y = center.y + sin(a) * r
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.close()
                    }
                    blob(2, 1.09f); drawPath(path, Plasma, alpha = 0.14f)
                    blob(1, 1.04f); drawPath(path, Deep, alpha = 0.45f)
                    blob(0, 0.98f); drawPath(path, body)
                    wisps(center, base, flow, pitch, path)
                    val beat = 1f + 0.025f * sin(t * 1.7f)
                    scale(beat, pivot = center) {
                        drawCircle(heart, base * 0.43f, center, alpha = 0.72f)
                    }

                    if (motion.listen > 0.01f) {
                        repeat(4) { w ->
                            val head = t * (1.2f + w * 0.35f) + w * 1.7f
                            val sweep = 1.5f + 0.2f * w
                            var px = 0f
                            var py = 0f
                            for (s in 0..24) {
                                val f = s / 24f
                                val a = head - sweep * (1f - f)
                                val r = edge(a, 0) * (1.07f + 0.025f * w + 0.025f * sin(9 * a - t * 5f + w) * f)
                                val x = center.x + cos(a) * r
                                val y = center.y + sin(a) * r
                                if (s > 0) {
                                    val alpha = f * f * motion.listen
                                    drawLine(Plasma, Offset(px, py), Offset(x, y), base * 0.07f, StrokeCap.Round, alpha = alpha * 0.25f)
                                    drawLine(if (f > 0.85f) White else Light, Offset(px, py), Offset(x, y), base * 0.018f, StrokeCap.Round, alpha = alpha)
                                }
                                px = x
                                py = y
                            }
                        }
                    }
                }
                drawParticles(particles, dot, center, base * (1f + 0.22f * motion.loud), half, t, flow, pitch, motion.loud)
            }
        },
    )
}

private fun DrawScope.wisps(center: Offset, base: Float, flow: Float, pitch: Float, path: Path) {
    // Three deliberate, smooth energy ribbons. Keep the core readable; avoid tangled scribbles.
    repeat(3) { i ->
        val phase = flow * (0.22f + i * 0.035f) + i * 2.1f
        path.reset()
        for (s in 0..72) {
            val f = s / 72f
            val a = f * TAU + phase
            val radius = base * (0.24f + i * 0.105f + 0.045f * sin(f * TAU + phase * 0.7f))
            val x = center.x + cos(a) * radius * (1.0f + i * 0.08f)
            val y = center.y + sin(a) * radius * (0.78f + 0.06f * i)
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val alpha = 0.22f + i * 0.045f
        drawPath(
            path,
            Plasma,
            alpha = alpha,
            style = Stroke(width = base * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            blendMode = BlendMode.Plus,
        )
        drawPath(
            path,
            if (i == 1) Light else Plasma.copy(alpha = 0.8f),
            alpha = 0.58f - i * 0.08f,
            style = Stroke(width = base * 0.009f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            blendMode = BlendMode.Plus,
        )
    }
}

private fun DrawScope.drawParticles(
    p: Particles, paint: android.graphics.Paint, center: Offset, base: Float, limit: Float,
    t: Float, flow: Float, pitch: Float, loud: Float,
) {
    val used = IntArrayHolder.used
    used.fill(0)
    for (i in 0 until p.count) {
        val drift = if (i % 17 == 0) ((t * 0.12f + p.seed[i]) % 1f) * 0.45f else 0f // some escape outward
        val a = p.angle[i] + flow * p.speed[i]
        val jitter = (0.025f + 0.04f * pitch) * sin(t * (2f + pitch * 8f) + p.seed[i])
        val r = (base * (p.radius[i] + drift + jitter)).coerceAtMost(limit * 0.98f)
        val b = i % 3
        p.buckets[b][used[b]++] = center.x + cos(a) * r
        p.buckets[b][used[b]++] = center.y + sin(a) * r
    }
    for (b in 0..2) {
        paint.color = (if (b == 2) White else Light).toArgb()
        paint.alpha = (70 + b * 55 + 30 * sin(t * 1.7f + b * 2f) + 40 * loud).toInt().coerceIn(0, 255)
        paint.strokeWidth = base * (0.012f + b * 0.006f)
        drawContext.canvas.nativeCanvas.drawPoints(p.buckets[b], 0, used[b], paint)
    }
}

private object IntArrayHolder { val used = IntArray(3) }
