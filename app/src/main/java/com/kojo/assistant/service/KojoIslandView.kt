package com.kojo.assistant.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.view.animation.LinearInterpolator
import com.kojo.assistant.island.anim.IslandAnimation
import com.kojo.assistant.island.anim.IslandEffectRenderer
import com.kojo.assistant.island.anim.IslandPalette

/**
 * Theme-independent island animation host. Exactly one selected effect is rendered;
 * the theme contributes only its accent palette and island shape.
 */
class KojoIslandView(
    context: Context,
    private val previewKind: IslandAnimation? = null,
    private val heightDp: Int = 56,
    private val drawChrome: Boolean = true,
) : View(context) {
    private val prefs = context.getSharedPreferences(
        com.kojo.assistant.ui.theme.KojoAppearance.PREFS, Context.MODE_PRIVATE,
    )
    private val kind = previewKind ?: IslandAnimation.fromStored(
        prefs.getString(IslandAnimation.KEY, null),
    )
    private val animationsOn = prefs.getBoolean(
        com.kojo.assistant.ui.theme.KojoAppearance.KEY_ANIMATIONS, true,
    )
    private val motionSpeed = com.kojo.assistant.ui.theme.KojoAppearance.motionSpeed(
        prefs.getString(com.kojo.assistant.ui.theme.KojoAppearance.KEY_MOTION, null)
            ?: com.kojo.assistant.ui.theme.KojoAppearance.DEFAULT_MOTION,
    )
    private val moving get() = drawChrome && animationsOn && kind != IslandAnimation.STATIC &&
        ValueAnimator.areAnimatorsEnabled()
    private val density = resources.displayMetrics.density
    private val theme = com.kojo.assistant.ui.theme.KojoThemes.current(context)
    private val palette = IslandPalette(theme.accent.toInt(), theme.accent2.toInt())
    private val renderer = IslandEffectRenderer()
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 13f * density
        typeface = android.graphics.Typeface.create(theme.font, android.graphics.Typeface.BOLD)
        color = theme.ink.toInt()
    }
    private val pill = RectF()
    private var label = "Listening…"
    private var visibleCharacters = label.length
    private var textAnimator: ValueAnimator? = null
    private var active = true
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = (2400f / motionSpeed).toLong().coerceAtLeast(500L)
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { invalidate() }
    }

    init {
        contentDescription = "KOJO status"
    }

    fun setStatus(status: String, isActive: Boolean, state: String) {
        if (label != status) {
            label = status
            textAnimator?.cancel()
            visibleCharacters = 0
            textAnimator = ValueAnimator.ofInt(0, status.length).apply {
                duration = (status.length * 13L).coerceIn(120L, 420L)
                interpolator = LinearInterpolator()
                addUpdateListener {
                    visibleCharacters = it.animatedValue as Int
                    invalidate()
                }
                start()
            }
        }
        active = isActive
        contentDescription = "KOJO $status"
        invalidate()
        if (isActive && moving && isAttachedToWindow && !animator.isStarted) animator.start()
        if ((!isActive || !moving) && animator.isStarted) animator.cancel()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (active && moving && !animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        textAnimator?.cancel()
        textAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = (250f * density).toInt()
        val desiredHeight = (heightDp.coerceAtLeast(40) * density).toInt()
        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = density
        val w = width.toFloat()
        val h = height.toFloat()
        pill.set(7f * d, 7f * d, w - 7f * d, h - 7f * d)
        val corner = (pill.height() * theme.islandCorner).coerceAtLeast(4f * d)

        if (drawChrome) {
            pillPaint.color = theme.surface.toInt()
            pillPaint.style = Paint.Style.FILL
            canvas.drawRoundRect(pill, corner, corner, pillPaint)

            // One renderer branch only: no legacy ElectricBorder or secondary equalizer motion.
            renderer.draw(
                canvas, pill, if (moving) SystemClock.uptimeMillis() else 0L,
                d, palette, if (moving) kind else IslandAnimation.STATIC,
            )
        }

        dotPaint.color = theme.accent.toInt()
        canvas.drawCircle(pill.left + 12f * d, pill.centerY(), 3.5f * d, dotPaint)
        textPaint.color = theme.ink.toInt()
        val fitted = android.text.TextUtils.ellipsize(
            label.take(visibleCharacters), android.text.TextPaint(textPaint), pill.width() - 62f * d,
            android.text.TextUtils.TruncateAt.END,
        ).toString()
        canvas.drawText(
            fitted, pill.left + 31f * d,
            pill.centerY() - (textPaint.ascent() + textPaint.descent()) / 2f,
            textPaint,
        )
    }
}
