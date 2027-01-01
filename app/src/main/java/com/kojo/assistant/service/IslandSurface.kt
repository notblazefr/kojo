package com.kojo.assistant.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.widget.FrameLayout
import android.view.View
import com.kojo.assistant.island.anim.IslandAnimation
import com.kojo.assistant.island.anim.IslandEffectRenderer
import com.kojo.assistant.island.anim.IslandPalette
import com.kojo.assistant.ui.theme.KojoAppearance
import com.kojo.assistant.ui.theme.KojoThemes
import kotlin.math.max

/** One continuous surface for the collapsed Island and its expanded task panel. */
class IslandSurface(context: Context) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private val theme = KojoThemes.current(context)
    private val prefs = context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE)
    private val islandAnimation = IslandAnimation.fromStored(prefs.getString(IslandAnimation.KEY, null))
    private val animationsOn = prefs.getBoolean(KojoAppearance.KEY_ANIMATIONS, true)
    private val palette = IslandPalette(theme.accent.toInt(), theme.accent2.toInt())
    private val renderer = IslandEffectRenderer()
    private val surfacePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clipPath = Path()
    private val surfaceRect = RectF()
    private val collapsedHeight = dp(80)

    var expandedHeight: Int = collapsedHeight
        private set
    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    private var active = false
    private val moving get() = active && animationsOn &&
        islandAnimation != IslandAnimation.STATIC && ValueAnimator.areAnimatorsEnabled()

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setExpandedHeight(height: Int) {
        expandedHeight = height.coerceAtLeast(collapsedHeight + dp(7))
        invalidate()
    }

    fun setActive(value: Boolean) {
        active = value
        invalidate()
    }

    private fun updateSurfaceRect(): Float {
        val p = progress
        val sideInset = lerp(dp(10).toFloat(), 0f, p)
        val bottom = lerp(collapsedHeight.toFloat(), expandedHeight.toFloat(), p) - dp(7)
        surfaceRect.set(sideInset, dp(7).toFloat(), width - sideInset, bottom)
        val compactRadius = max(dp(4).toFloat(), (collapsedHeight - dp(14)) * theme.islandCorner)
        return lerp(compactRadius, dp(20).toFloat(), p)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = updateSurfaceRect()
        surfacePaint.style = Paint.Style.FILL
        surfacePaint.color = theme.surface.toInt()
        canvas.drawRoundRect(surfaceRect, radius, radius, surfacePaint)
        renderer.draw(
            canvas,
            surfaceRect,
            if (moving) SystemClock.uptimeMillis() else 0L,
            density,
            palette,
            if (moving) islandAnimation else IslandAnimation.STATIC,
            radius,
        )
        if (moving) postInvalidateOnAnimation()
    }

    override fun dispatchDraw(canvas: Canvas) {
        val radius = updateSurfaceRect()
        clipPath.rewind()
        clipPath.addRoundRect(surfaceRect, radius, radius, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(clipPath)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (moving) postInvalidateOnAnimation()
    }

    private fun dp(value: Int): Int = (value * density).toInt()
    private fun lerp(start: Float, end: Float, amount: Float): Float = start + (end - start) * amount
}
