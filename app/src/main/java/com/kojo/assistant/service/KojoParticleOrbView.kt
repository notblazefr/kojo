package com.kojo.assistant.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.sin

/** A holographic energy core with a radial particle formation. No backing or border. */
class KojoParticleOrbView(context: Context) : View(context), FloatingButtonMotion {
    private val density = resources.displayMetrics.density
    private val field = ParticleField()
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    // Unit-sized gradients, scaled on the canvas so nothing is allocated per frame.
    private val glow = radial(intArrayOf(0x66FFB347, 0x22FF8C1A, 0x00FF8C1A), floatArrayOf(0f, 0.6f, 1f))
    private val core = radial(
        intArrayOf(0xFFFFFBE8.toInt(), 0xFFFFD468.toInt(), 0xE6FF8A1F.toInt(), 0x00FF6A00),
        floatArrayOf(0f, 0.28f, 0.62f, 1f),
    )
    // One point and one trail buffer per layer and brightness group.
    private val buckets = 4 * ParticleField.SIZES
    private val points = Array(buckets) { FloatArray(field.particles.size * 2) }
    private val trails = Array(buckets) { FloatArray(field.particles.size * 4) }
    private val used = IntArray(buckets)
    private val layerCos = FloatArray(4)
    private val layerSin = FloatArray(4)
    private val layerPulse = FloatArray(4)

    private fun radial(colors: IntArray, stops: FloatArray) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, colors, stops, Shader.TileMode.CLAMP)
    }

    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var state = OverlayStatus.FINISHED
    private var phase = 0f
    private var lastFrame = 0L

    /** Where the orb sits relative to the view centre when the window is screen-clamped. */
    private var originX = 0f
    private var originY = 0f

    override fun setState(value: OverlayStatus) {
        state = value
        invalidate()
    }

    override fun setOrigin(x: Float, y: Float) {
        originX = x
        originY = y
        invalidate()
    }

    override fun expand(onSettled: () -> Unit) = animateTo(1f, EXPAND_MS, onSettled)

    override fun collapse(onDone: () -> Unit) = animateTo(0f, COLLAPSE_MS, onDone)

    /** Drops any running animation without firing its end action. */
    override fun reset() {
        animator?.removeAllListeners()
        animator?.cancel()
        animator = null
        progress = 0f
        originX = 0f
        originY = 0f
        state = OverlayStatus.FINISHED
        invalidate()
    }

    private fun animateTo(target: Float, fullDuration: Long, onEnd: () -> Unit) {
        animator?.removeAllListeners()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = (fullDuration * kotlin.math.abs(target - progress)).toLong()
            // Particles ease individually; easing here too would hide the inward travel.
            interpolator = LinearInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    progress = target
                    onEnd()
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.removeAllListeners()
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val elapsed = if (lastFrame == 0L) 0f else (now - lastFrame).coerceAtMost(100L) / 1000f
        lastFrame = now
        val speed = when (state) {
            OverlayStatus.PROCESSING -> 2.6f
            OverlayStatus.LISTENING -> 1.4f
            OverlayStatus.SPEAKING -> 1f
            else -> 0.55f
        }
        // Accumulated, so a state change alters speed without jumping positions.
        phase += elapsed * speed
        val seconds = now % 100_000L / 1000f

        val cx = width / 2f + originX * (1f - progress)
        val cy = height / 2f + originY * (1f - progress)
        val collapsed = COLLAPSED_DP * density / 2f
        // Follows the window size, so the formation scales smoothly while docking.
        val radius = (minOf(width, height) / 2f - 4f * density).coerceAtLeast(collapsed)

        val breathe = sin(seconds * 2.1f)
        val energy = if (state == OverlayStatus.PROCESSING) 1f else 0.75f
        val halo = collapsed + (radius - collapsed) * progress + breathe * density
        disc(canvas, glow, cx, cy, halo, energy)

        if (progress > 0f) drawParticles(canvas, cx, cy, collapsed, radius)
        drawCore(canvas, cx, cy, minOf(collapsed, radius * 0.42f + collapsed * 0.35f), breathe)

        if (!isAttachedToWindow) return
        if (progress > 0f) postInvalidateOnAnimation() else postInvalidateDelayed(IDLE_FRAME_MS)
    }

    private fun disc(canvas: Canvas, paint: Paint, x: Float, y: Float, r: Float, strength: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(r, r)
        paint.alpha = (255 * strength).toInt()
        canvas.drawCircle(0f, 0f, 1f, paint)
        canvas.restore()
    }

    private fun drawCore(canvas: Canvas, cx: Float, cy: Float, size: Float, breathe: Float) {
        disc(canvas, core, cx, cy, size * (0.82f + breathe * 0.03f), 1f)
        // Two tilted, counter-rotating rings give the core a holographic depth.
        for (k in 0..1) {
            canvas.save()
            canvas.rotate((if (k == 0) 1f else -1f) * phase * 40f + k * 70f, cx, cy)
            ring.color = COLORS[k + 1]
            ring.alpha = 170
            val rx = size * 0.72f
            val ry = size * 0.3f
            canvas.drawArc(cx - rx, cy - ry, cx + rx, cy + ry, 20f, 250f, false, ring)
            canvas.restore()
        }
    }

    private fun drawParticles(canvas: Canvas, cx: Float, cy: Float, inner: Float, radius: Float) {
        used.fill(0)
        val scale = radius / (EXPANDED_DP * density / 2f)
        for (layer in 0 until 4) {
            val rotation = phase * field.layerDrifts[layer]
            layerCos[layer] = cos(rotation)
            layerSin[layer] = sin(rotation)
            layerPulse[layer] = if (state == OverlayStatus.LISTENING) {
                sin(phase * 3.2f - layer * 1.1f) * 0.035f * progress
            } else 0f
        }
        for (p in field.particles) {
            val travel = field.travel(p, progress)
            if (travel <= 0.01f) continue
            val start = inner * 0.2f
            val distance = start + (radius * (p.orbit + layerPulse[p.layer]) - start) * travel
            val dx = p.directionX * layerCos[p.layer] - p.directionY * layerSin[p.layer]
            val dy = p.directionX * layerSin[p.layer] + p.directionY * layerCos[p.layer]
            val x = cx + dx * distance
            val y = cy + dy * distance
            // Longest mid-flight, so motion reads in both directions.
            val trail = (2f + 56f * travel * (1f - travel)) * density * scale
            val b = p.layer * ParticleField.SIZES + p.size.toInt()
            val n = used[b]++
            points[b][n * 2] = x
            points[b][n * 2 + 1] = y
            trails[b][n * 4] = x - dx * trail
            trails[b][n * 4 + 1] = y - dy * trail
            trails[b][n * 4 + 2] = x
            trails[b][n * 4 + 3] = y
        }
        // Fades only very close to the core, keeping inward particles bright.
        val presence = (progress * 5f).coerceAtMost(1f)
        for (b in 0 until buckets) {
            val n = used[b]
            if (n == 0) continue
            val tone = b % ParticleField.SIZES
            val width = (1.3f + tone * 0.9f) * density * scale.coerceAtLeast(0.65f)
            dot.color = COLORS[tone]
            dot.strokeWidth = width * 0.5f
            dot.alpha = ((60 + tone * 20) * presence).toInt()
            canvas.drawLines(trails[b], 0, n * 4, dot)
            dot.strokeWidth = width
            dot.alpha = ((140 + tone * 55) * presence).toInt()
            canvas.drawPoints(points[b], 0, n * 2, dot)
        }
    }

    companion object {
        const val COLLAPSED_DP = 58
        const val EXPANDED_DP = 200
        private const val EXPAND_MS = 650L
        private const val COLLAPSE_MS = 650L
        private const val IDLE_FRAME_MS = 50L
        private val COLORS = intArrayOf(0xFFFF8A1F.toInt(), 0xFFFFB020.toInt(), 0xFFFFE08A.toInt())
    }
}
