package com.kojo.assistant.ui.v2

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import com.kojo.assistant.R
import com.kojo.assistant.ui.theme.LocalKojoAnimationsEnabled
import com.kojo.assistant.ui.theme.LocalKojoMotionSpeed
import kotlin.math.*

private const val CELLS = 32
private const val TAU = 6.2831855f

private class ReferenceMotion {
    var time = 0f
    var flow = 0f
    var loud = 0f
    var pitch = 0f
    var wave = 0f
    var waveSpeed = 1f
    var phase = 0f
}

/** amplitude: RMS of KOJO's OUTPUT audio, 0..1. pitchHz: its F0, 0 if unknown. */
@Composable
fun ReferenceOrb(
    size: Dp,
    state: OrbState,
    modifier: Modifier = Modifier,
    amplitude: Float = 0f,
    pitchHz: Float = 0f,
    speaking: Boolean = false, // true only while real output audio is being measured
) {
    val image = ImageBitmap.imageResource(R.drawable.kojo_orb)
    val bitmap = remember(image) { image.asAndroidBitmap() }
    val motion = remember { ReferenceMotion() }
    val verts = remember { FloatArray((CELLS + 1) * (CELLS + 1) * 2) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val path = remember { Path() }
    var frame by remember { mutableLongStateOf(0L) }
    val currentState by rememberUpdatedState(state)
    val animationsEnabled = LocalKojoAnimationsEnabled.current
    val motionSpeed = LocalKojoMotionSpeed.current
    val currentAmplitude by rememberUpdatedState(amplitude)
    val currentPitch by rememberUpdatedState(pitchHz)
    val isSpeaking by rememberUpdatedState(speaking)
    val animate = remember(animationsEnabled) { animationsEnabled && ValueAnimator.areAnimatorsEnabled() }

    LaunchedEffect(animate) {
        var last = 0L
        while (animate) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                val rms = currentAmplitude.takeIf { isSpeaking && it.isFinite() } ?: 0f
                val loud = if (rms > 0.003f) ((20f * log10(rms) + 50f) / 40f).coerceIn(0f, 1f) else 0f
                val pitch = if (isSpeaking && currentPitch in 70f..450f) (currentPitch - 70f) / 380f else 0f
                motion.loud += (loud - motion.loud) * (1f - exp(-dt * if (loud > motion.loud) 18f else 7f))
                motion.pitch += (pitch - motion.pitch) * (1f - exp(-dt * 6f))
                val listening = currentState == OrbState.LISTENING
                val processing = currentState == OrbState.PROCESSING
                val ease = 1f - exp(-dt * 5f)
                motion.wave += ((if (listening || processing) 1f else 0f) - motion.wave) * ease
                motion.waveSpeed += ((when {
                    processing -> 2.2f
                    listening -> 1.6f
                    else -> 1f
                }) - motion.waveSpeed) * ease
                motion.time += dt
                val flowSpeed = when {
                    processing -> 2.4f
                    listening -> 2f
                    else -> 1.6f
                }
                motion.flow += dt * (flowSpeed * motionSpeed + motion.pitch * 2.5f)
                motion.phase += dt * motion.waveSpeed
                frame = now
            }
        }
    }

    Canvas(modifier.size(size)) {
        frame // redraw without recomposing
        val radius = this.size.minDimension / 2f * 0.86f
        scale(1f + 0.22f * motion.loud, pivot = center) {
            warp(verts, radius, motion, if (animate) 0.022f else 0f)
            drawContext.canvas.nativeCanvas.drawBitmapMesh(bitmap, CELLS, CELLS, verts, 0, null, 0, paint)
            if (motion.wave > 0.01f) waves(path, radius, motion)
        }
    }
}

/** Moves only the inside of the image. The rim stays put, so the silhouette is exact. */
private fun DrawScope.warp(verts: FloatArray, radius: Float, m: ReferenceMotion, strength: Float) {
    var i = 0
    for (row in 0..CELLS) {
        val v = row * 2f / CELLS - 1f
        for (col in 0..CELLS) {
            val u = col * 2f / CELLS - 1f
            val inside = max(0f, 0.83f - u * u - v * v)
            val a = radius * strength * inside * min(1f, inside * 2f)
            val dx = sin(3f * v + m.flow) + 0.5f * sin(5f * u - 1.3f * m.flow) + m.pitch * sin(11f * v + 3f * m.flow)
            val dy = cos(3f * u - 0.9f * m.flow) + 0.5f * cos(5f * v + 1.1f * m.flow) + m.pitch * cos(11f * u - 3f * m.flow)
            verts[i++] = center.x + u * radius + dx * a
            verts[i++] = center.y + v * radius + dy * a
        }
    }
}

private fun DrawScope.waves(path: Path, radius: Float, m: ReferenceMotion) {
    val violet = Color(0xFF8B5CF6)
    val light = Color(0xFFC4B5FD)
    repeat(3) { w ->
        path.reset()
        val turn = m.phase * (1.1f + 0.35f * w)
        for (s in 0..120) {
            val a = s / 120f * TAU
            // Whole-number frequencies keep the loop seamless.
            val swell = 0.022f * sin((5 + w) * a - turn * 2.2f) + 0.012f * sin((9 + w) * a + turn * 1.4f)
            val r = radius * 0.914f * (1.035f + 0.022f * w + swell) // sphere is 91.4% of the image
            val x = center.x + cos(a) * r
            val y = center.y + sin(a) * r
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        val alpha = m.wave * (0.75f - 0.18f * w)
        drawPath(path, violet, alpha = alpha * 0.3f, style = Stroke(radius * 0.045f, join = StrokeJoin.Round))
        drawPath(path, light, alpha = alpha, style = Stroke(radius * 0.009f, join = StrokeJoin.Round))
    }
}
