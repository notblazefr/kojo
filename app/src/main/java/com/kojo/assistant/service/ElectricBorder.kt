package com.kojo.assistant.service

import android.animation.ValueAnimator
import android.graphics.*
import android.view.Choreographer
import android.view.View
import kotlin.math.*

enum class BorderEffect(val speed: Float) {
    IDLE(0.22f), LISTENING(0.3f), THINKING(0.5f), EXECUTING(0.85f),
    SPEAKING(0.3f), SUCCESS(0.22f), ERROR(0.22f);

    companion object {
        private val errors = listOf("couldn't", "could not", "fail", "unavailable", "denied", "didn't", "don't recog")

        fun from(label: String, state: String): BorderEffect = when {
            state == "listening" -> LISTENING
            state == "processing" -> THINKING
            state == "speaking" -> SPEAKING
            label == "Done" -> SUCCESS
            errors.any { label.contains(it, ignoreCase = true) } -> ERROR
            else -> IDLE
        }
    }
}

data class BorderStyle(
    val enabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val widthDp: Float = 1.75f,
    val glow: Float = 1f,
    val trail: Float = 0.26f,      // fraction of the perimeter
    val speed: Float = 1f,         // multiplier
    val direction: Float = 1f,     // -1 reverses
    val fadeSeconds: Float = 0.3f,
    val cyan: Int = 0xFF22D3EE.toInt(),
    val violet: Int = 0xFFA855F7.toInt(),
    val blue: Int = 0xFF3B82F6.toInt(),
    val red: Int = 0xFFF87171.toInt(),
    val corner: Float = 0.5f,
    val kind: IslandAnimation = IslandAnimation.ELECTRIC,
)

class ElectricBorder(private val view: View, private val style: BorderStyle = BorderStyle()) :
    Choreographer.FrameCallback {

    private val density = view.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val outline = Path()
    private val piece = Path()
    private val measure = PathMeasure()
    private val rect = RectF()
    private val matrix = Matrix()
    private var aurora: SweepGradient? = null
    private var builtW = 0
    private var builtH = 0

    private var effect = BorderEffect.IDLE
    private var previous = BorderEffect.IDLE
    private var mix = 1f
    private var since = 0f
    private var time = 0f
    private var head = 0f
    private var second = 0f
    private var speed = BorderEffect.IDLE.speed
    private var flashStart = 0f
    private var running = false
    private var last = 0L

    private val still get() = style.reducedMotion || !ValueAnimator.areAnimatorsEnabled()

    fun show(next: BorderEffect) {
        if (next == effect) return
        previous = effect
        effect = next
        mix = if (still) 1f else 0f
        since = 0f
        flashStart = head
        view.invalidate()
    }

    fun start() {
        if (running || !style.enabled || still ||
            style.kind == IslandAnimation.GLOW || style.kind == IslandAnimation.NONE) return
        running = true
        last = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(nanos: Long) {
        if (!running) return
        val dt = if (last == 0L) 0.016f else ((nanos - last) / 1e9f).coerceAtMost(0.05f)
        last = nanos
        time += dt
        since += dt
        mix = min(1f, mix + dt / style.fadeSeconds)
        speed += (effect.speed - speed) * min(1f, dt * 4f)
        head = wrap(head + dt * speed * style.speed * style.direction)
        second = wrap(second - dt * speed * style.speed * style.direction * 0.73f)
        // One-off effects hand back to idle.
        if (effect == BorderEffect.SUCCESS && since > 1.1f) show(BorderEffect.IDLE)
        if (effect == BorderEffect.ERROR && since > 0.7f) show(BorderEffect.IDLE)
        view.invalidate()
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun draw(canvas: Canvas, inset: Float) {
        if (!style.enabled) return
        build(inset)
        when (style.kind) {
            IslandAnimation.NONE -> return
            IslandAnimation.GLOW -> { stroke(canvas, outline, style.cyan, 0.45f); return }
            IslandAnimation.PULSE -> {
                val level = if (still) 0.5f else 0.25f + 0.65f * (0.5f + 0.5f * sin(time * 2.6f * style.speed))
                stroke(canvas, outline, style.cyan, level)
                return
            }
            IslandAnimation.FLOW -> if (!still) { render(canvas, BorderEffect.LISTENING, 1f); return }
            IslandAnimation.ELECTRIC -> Unit
        }
        if (still) {
            stroke(canvas, outline, if (effect == BorderEffect.ERROR) style.red else style.cyan, 0.6f)
            return
        }
        if (mix < 1f) render(canvas, previous, 1f - mix)
        render(canvas, effect, mix)
    }

    private fun build(inset: Float) {
        if (builtW == view.width && builtH == view.height) return
        builtW = view.width
        builtH = view.height
        rect.set(inset, inset, view.width - inset, view.height - inset)
        outline.reset()
        val r = rect.height() * style.corner
        outline.addRoundRect(rect, r, r, Path.Direction.CW)
        measure.setPath(outline, true)
        aurora = SweepGradient(
            rect.centerX(), rect.centerY(),
            intArrayOf(style.cyan, style.blue, style.violet, style.cyan), null,
        )
    }

    private fun render(canvas: Canvas, what: BorderEffect, a: Float) {
        when (what) {
            BorderEffect.IDLE -> comet(canvas, head, style.cyan, a * 0.75f, 1f)
            BorderEffect.SPEAKING -> comet(canvas, head, style.cyan, a * (0.7f + 0.3f * sin(time * 6f)), 1f)
            BorderEffect.LISTENING -> {
                matrix.setRotate(head * 360f, rect.centerX(), rect.centerY())
                aurora?.setLocalMatrix(matrix)
                paint.shader = aurora
                stroke(canvas, outline, Color.WHITE, a * (0.75f + 0.2f * sin(time * 3f)))
                paint.shader = null
            }
            BorderEffect.THINKING -> {
                comet(canvas, head, style.cyan, a * (0.85f + 0.15f * sin(time * 5f)), 1f)
                comet(canvas, second, style.violet, a * (0.85f + 0.15f * cos(time * 4f)), -1f)
            }
            BorderEffect.EXECUTING -> {
                comet(canvas, head, style.blue, a, 1f)
                comet(canvas, head, style.cyan, a, 1f, 0.5f)
                paint.color = Color.WHITE
                for (i in 0..2) {
                    val at = wrap(head - 0.03f * i)
                    segment(at, at + 0.006f)
                    paint.strokeWidth = (1f + 2f * abs(sin(time * 23f + i))) * density
                    paint.alpha = (200 * a).toInt()
                    canvas.drawPath(piece, paint)
                }
            }
            BorderEffect.SUCCESS -> {
                val lap = (since / 0.7f).coerceAtMost(1f)
                val fade = 1f - ((since - 0.7f) / 0.4f).coerceIn(0f, 1f)
                stroke(canvas, outline, style.cyan, a * 0.3f * lap * fade)
                comet(canvas, wrap(flashStart + lap), Color.WHITE, a * fade, 1f, 1.6f)
            }
            BorderEffect.ERROR ->
                stroke(canvas, outline, style.red, a * sin((since / 0.7f).coerceIn(0f, 1f) * PI.toFloat()))
        }
    }

    /** A bright head with a fading tail behind it. */
    private fun comet(canvas: Canvas, at: Float, color: Int, a: Float, way: Float, length: Float = 1f) {
        val steps = 14
        val step = style.trail * length / steps
        val dir = way * style.direction
        for (i in steps - 1 downTo 0) {
            val near = at - dir * step * i
            val far = near - dir * step
            val start = wrap(min(near, far))
            segment(start, start + step)
            val f = 1f - i / steps.toFloat()
            stroke(canvas, piece, if (i == 0) Color.WHITE else color, a * f * f)
        }
    }

    private fun segment(from: Float, to: Float) {
        val len = measure.length
        piece.reset()
        measure.getSegment(from * len, min(to, 1f) * len, piece, true)
        if (to > 1f) measure.getSegment(0f, (to - 1f) * len, piece, true)
    }

    private fun stroke(canvas: Canvas, path: Path, color: Int, a: Float) {
        val alpha = a.coerceIn(0f, 1f)
        paint.color = color
        // Two faint wide strokes give a glow without blur filters.
        paint.strokeWidth = 4f * density
        paint.alpha = (35 * alpha * style.glow).toInt().coerceAtMost(255)
        canvas.drawPath(path, paint)
        paint.strokeWidth = 3f * density
        paint.alpha = (70 * alpha * style.glow).toInt().coerceAtMost(255)
        canvas.drawPath(path, paint)
        paint.strokeWidth = style.widthDp * density
        paint.alpha = (255 * alpha).toInt()
        canvas.drawPath(path, paint)
    }

    private fun wrap(v: Float) = ((v % 1f) + 1f) % 1f
}
