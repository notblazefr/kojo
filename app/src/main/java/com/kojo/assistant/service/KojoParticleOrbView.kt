package com.kojo.assistant.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import com.kojo.assistant.R
import kotlin.math.cos
import kotlin.math.sin

/** The original KOJO orb with a radial particle formation that deploys around it. */
class KojoParticleOrbView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val field = ParticleField()
    private val orb: Bitmap = BitmapFactory.decodeResource(
        resources, R.drawable.kojo_orb, BitmapFactory.Options().apply { inSampleSize = 4 },
    )
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x66FFB347, 0x22FF8C1A, 0x00FF8C1A), floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    private val orbBounds = RectF()

    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var state = OverlayStatus.FINISHED
    private var phase = 0f
    private var lastFrame = 0L

    /** Where the orb sits relative to the view centre when the window is screen-clamped. */
    private var originX = 0f
    private var originY = 0f

    fun setState(value: OverlayStatus) {
        state = value
        invalidate()
    }

    fun setOrigin(x: Float, y: Float) {
        originX = x
        originY = y
        invalidate()
    }

    fun expand(onSettled: () -> Unit) = animateTo(1f, EXPAND_MS, onSettled)

    fun collapse(onDone: () -> Unit) = animateTo(0f, COLLAPSE_MS, onDone)

    /** Drops any running animation without firing its end action. */
    fun reset() {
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
            interpolator = AccelerateDecelerateInterpolator()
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
        val radius = EXPANDED_DP * density / 2f - 8f * density

        val breathe = sin(seconds * 2.1f)
        val energy = if (state == OverlayStatus.PROCESSING) 1f else 0.75f
        val glowRadius = collapsed + (radius - collapsed) * progress + breathe * density
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(glowRadius, glowRadius)
        glow.alpha = (255 * energy).toInt()
        canvas.drawCircle(0f, 0f, 1f, glow)
        canvas.restore()

        if (progress > 0f) drawParticles(canvas, cx, cy, collapsed, radius)

        // The centre orb keeps its size apart from a very slight idle breath.
        val core = collapsed - 3f * density + breathe * 0.4f * density
        disc.color = 0xFF08080D.toInt()
        canvas.drawCircle(cx, cy, core, disc)
        val inset = core - 2f * density
        orbBounds.set(cx - inset, cy - inset, cx + inset, cy + inset)
        canvas.drawBitmap(orb, null, orbBounds, orbPaint)

        if (!isAttachedToWindow) return
        if (progress > 0f) postInvalidateOnAnimation() else postInvalidateDelayed(IDLE_FRAME_MS)
    }

    private fun drawParticles(canvas: Canvas, cx: Float, cy: Float, inner: Float, radius: Float) {
        for ((i, p) in field.particles.withIndex()) {
            val travel = field.travel(p, progress)
            if (travel <= 0f) continue
            // Listening sends a soft wave outwards, one layer after another.
            val pulse = if (state == OverlayStatus.LISTENING) {
                sin(phase * 3.2f - p.layer * 1.1f) * 0.035f * progress
            } else 0f
            val distance = inner * 0.3f + (radius * (p.orbit + pulse) - inner * 0.3f) * travel
            val angle = p.angle + phase * p.drift + (1f - travel) * 0.7f
            val dx = cos(angle)
            val dy = sin(angle)
            val x = cx + dx * distance
            val y = cy + dy * distance
            val twinkle = 0.82f + 0.18f * sin(phase * 1.7f + i)
            val alpha = (travel * twinkle * (150 + p.layer * 40)).toInt().coerceIn(0, 255)

            // Radial trail while travelling, shortening to a short arc hint once settled.
            val trail = ((1f - travel) * 18f + 2f) * density
            dot.color = COLORS[p.layer]
            dot.alpha = alpha / 3
            dot.strokeWidth = p.size * density
            val settled = travel * travel
            val tx = x - (dx * (1f - settled) - dy * settled * Math.signum(p.drift)) * trail * 1.6f
            val ty = y - (dy * (1f - settled) + dx * settled * Math.signum(p.drift)) * trail * 1.6f
            canvas.drawLine(tx, ty, x, y, dot)
            dot.alpha = alpha
            canvas.drawCircle(x, y, p.size * density, dot)
        }
    }

    companion object {
        const val COLLAPSED_DP = 58
        const val EXPANDED_DP = 200
        private const val EXPAND_MS = 620L
        private const val COLLAPSE_MS = 420L
        private const val IDLE_FRAME_MS = 50L
        private val COLORS = intArrayOf(0xFFFF8A1F.toInt(), 0xFFFFB020.toInt(), 0xFFFFE08A.toInt())
    }
}
