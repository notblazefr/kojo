package com.kojo.assistant.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * KOJO's compact neural status island. The equalizer is intentionally an ambient
 * animation; it is not presented as a microphone FFT visualizer.
 */
class KojoIslandView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * density
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(196, 142, 255)
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3.2f * density
    }
    private var label = "Listening…"
    private var active = true
    private var mode = "listening"
    private var phase = 0f
    private val border = ElectricBorder(this)
    private val animator = ValueAnimator.ofFloat(0f, (2f * PI).toFloat()).apply {
        duration = 1250L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        contentDescription = "KOJO status"
    }

    fun setStatus(status: String, isActive: Boolean, state: String) {
        border.show(BorderEffect.from(status, state))
        label = status
        active = isActive
        mode = state
        contentDescription = "KOJO $status"
        invalidate()
        if (isActive && !animator.isStarted) animator.start()
        if (!isActive && animator.isStarted) animator.cancel()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        border.start()
        if (active && !animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        border.stop()
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = (250f * density).toInt()
        val desiredHeight = (48f * density).toInt()
        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = h / 2f
        val pulse = (sin(phase.toDouble()).toFloat() + 1f) / 2f

        glow.color = Color.argb(if (active) (22 + pulse * 22).toInt() else 14, 168, 85, 247)
        canvas.drawRoundRect(1f * density, 1f * density, w - density, h - density, radius, radius, glow)

        pill.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(Color.rgb(8, 7, 15), Color.rgb(22, 13, 37), Color.rgb(10, 8, 19)),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(2f * density, 2f * density, w - 2f * density, h - 2f * density, radius, radius, pill)
        pill.shader = null

        outline.color = Color.argb(if (active) (105 + pulse * 55).toInt() else 90, 168, 85, 247)
        canvas.drawRoundRect(2f * density, 2f * density, w - 2f * density, h - 2f * density, radius, radius, outline)

        val centerY = h / 2f
        val orbX = 23f * density
        dot.shader = RadialGradient(
            orbX - 1f * density, centerY - 2f * density, 8f * density,
            intArrayOf(Color.WHITE, Color.rgb(192, 132, 255), Color.rgb(112, 44, 190)),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(orbX, centerY, (4.2f + if (active) pulse * 0.8f else 0f) * density, dot)
        dot.shader = null

        val textX = 39f * density
        val baseline = centerY - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(label, textX, baseline, textPaint)

        val barsX = w - 31f * density
        val barCount = 4
        for (i in 0 until barCount) {
            val wave = (sin((phase + i * 0.82f).toDouble()).toFloat() + 1f) / 2f
            val heightFactor = if (active) 0.25f + wave * 0.75f else 0.18f
            val barHeight = (5f + 13f * heightFactor) * density
            val x = barsX + i * 6f * density
            barPaint.alpha = if (active) (175 + wave * 80).toInt() else 110
            canvas.drawLine(x, centerY - barHeight / 2f, x, centerY + barHeight / 2f, barPaint)
        }
        border.draw(canvas, 2f * density)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) border.start() else border.stop()
    }
}
