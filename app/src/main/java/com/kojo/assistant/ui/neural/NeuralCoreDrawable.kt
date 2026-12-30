package com.kojo.assistant.ui.neural

import android.animation.ValueAnimator
import android.graphics.*
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.view.Choreographer
import kotlin.math.*

class NeuralCoreDrawable(private val count: Int = 16) : Drawable(), Animatable, Choreographer.FrameCallback {
    var level = 0f
    var speedScale = 1f // app motion intensity

    /** One complete frame with no motion, for when the app's animations are off. */
    fun showStill() { stop(); appear = 1f; since = 2f; invalidateSelf() }

    var state = NeuralCoreState.IDLE
        set(value) {
            if (field == value) return
            field = value
            since = 0f
            invalidateSelf()
        }

    private var running = false
    private var last = 0L
    private var time = 0f
    private var orbit = 0f
    private var since = 0f
    private var appear = 0f
    private var speed = 0.2f
    private var glow = 0.4f
    private var links = 0.2f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val check = Path().apply { moveTo(-0.3f, 0.02f); lineTo(-0.08f, 0.24f); lineTo(0.32f, -0.2f) }
    private val x = FloatArray(count)
    private val y = FloatArray(count)

    // Built once per state, in a unit circle, so draw() allocates no shaders.
    private val halos = NeuralCoreState.values().associateWith {
        RadialGradient(0f, 0f, 1f, it.primary, it.primary and 0x00FFFFFF, Shader.TileMode.CLAMP)
    }
    private val cores = NeuralCoreState.values().associateWith {
        RadialGradient(-0.3f, -0.35f, 1.4f, intArrayOf(Color.WHITE, it.primary, it.secondary and 0x66FFFFFF),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
    }

    override fun start() {
        if (running) return
        if (!ValueAnimator.areAnimatorsEnabled()) {
            appear = 1f; since = 2f; invalidateSelf(); return
        }
        running = true
        last = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun isRunning() = running

    fun reset() { stop(); appear = 0f; state = NeuralCoreState.IDLE }

    override fun doFrame(nanos: Long) {
        if (!running) return
        val dt = if (last == 0L) 0.016f else ((nanos - last) / 1e9f).coerceAtMost(0.05f)
        last = nanos
        val k = 1f - exp(-dt * 5f) // eases every change, so states never jump
        speed += (state.speed - speed) * k
        glow += (state.glow - glow) * k
        links += (state.links - links) * k
        time += dt * speedScale
        orbit += dt * speed * speedScale
        since += dt
        appear = min(1f, appear + dt * 2f)
        invalidateSelf()
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun draw(canvas: Canvas) {
        val r = min(bounds.width(), bounds.height()) / 2f
        if (r <= 0f) return
        val done = if (state == NeuralCoreState.SUCCESS) (since / 0.7f).coerceIn(0f, 1f) else 0f
        val burst = if (state == NeuralCoreState.ERROR) sin((since / 0.6f).coerceIn(0f, 1f) * PI.toFloat()) else 0f
        canvas.save()
        canvas.translate(bounds.exactCenterX(), bounds.exactCenterY())
        canvas.scale(r, r)

        val breathe = 1f + 0.07f * sin(time * 2.4f) + if (state == NeuralCoreState.LISTENING) level * 0.25f else 0f
        fill.shader = halos.getValue(state)
        fill.alpha = (glow * 150 * appear).toInt()
        canvas.drawCircle(0f, 0f, 1f, fill)

        for (i in 0 until count) {
            val dir = if (i % 3 == 0) -1f else 1f
            val a = i * 2.399f + orbit * dir * (0.45f + (i % 5) * 0.11f)
            val d = (0.5f + (i % 4) * 0.12f + 0.04f * sin(time + i)) * (1f - done) * appear * (1f + 0.18f * burst)
            x[i] = cos(a) * d
            y[i] = sin(a) * d * 0.82f
        }
        for (i in 0 until count) {
            val j = (i + 3) % count
            val life = max(0f, sin(time * (0.5f + speed * 0.4f) + i * 1.7f)) * links * appear
            if (life < 0.05f) continue
            line.color = if (i % 2 == 0) state.primary else state.secondary
            line.alpha = (life * 170).toInt()
            line.strokeWidth = 0.018f
            canvas.drawLine(x[i], y[i], x[j], y[j], line)
            if (i % 4 == 0) {
                val p = (orbit * 0.8f + i * 0.13f) % 1f
                fill.shader = null
                fill.color = Color.WHITE
                fill.alpha = (life * 230).toInt()
                canvas.drawCircle(x[i] + (x[j] - x[i]) * p, y[i] + (y[j] - y[i]) * p, 0.03f, fill)
            }
        }
        fill.shader = null
        for (i in 0 until count) {
            fill.color = if (i % 2 == 0) state.primary else state.secondary
            fill.alpha = ((140 + (i % 4) * 35) * appear * (1f - done)).toInt()
            canvas.drawCircle(x[i], y[i], 0.028f + (i % 3) * 0.012f, fill)
        }

        // Ripple while searching or generating, and one final pulse on success.
        val busy = state == NeuralCoreState.SEARCHING || state == NeuralCoreState.GENERATING
        if (busy || (done > 0f && done < 1f)) {
            val p = if (busy) (orbit * 0.5f) % 1f else done
            line.color = state.primary
            line.alpha = ((1f - p) * 150).toInt()
            line.strokeWidth = 0.025f
            canvas.drawCircle(0f, 0f, 0.3f + p * 0.65f, line)
        }

        fill.shader = cores.getValue(state)
        fill.alpha = (255 * appear).toInt()
        canvas.save()
        val size = (0.3f + 0.2f * done) * breathe * appear
        canvas.scale(size, size)
        canvas.drawCircle(0f, 0f, 1f, fill)
        canvas.restore()

        if (done > 0.6f) {
            line.color = 0xFF050508.toInt()
            line.alpha = ((done - 0.6f) / 0.4f * 255).toInt()
            line.strokeWidth = 0.1f
            canvas.drawPath(check, line)
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
