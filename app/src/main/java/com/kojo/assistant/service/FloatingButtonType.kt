package com.kojo.assistant.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import com.kojo.assistant.ui.theme.KojoAppearance

enum class FloatingButtonType(val id: String, val title: String, val description: String) {
    MINIMAL_VIOLET(
        "minimal_violet",
        "Minimal Violet",
        "A soft, translucent violet core. Stays in place when activated.",
    ),
    PARTICLE_ORB(
        "particle_orb",
        "Particle Orb",
        "The expanding holographic particle formation with docking and return animation.",
    );

    companion object {
        const val KEY = KojoAppearance.KEY_FLOATING_BUTTON_TYPE
        val DEFAULT = MINIMAL_VIOLET

        fun fromId(id: String?): FloatingButtonType = entries.firstOrNull { it.id == id } ?: DEFAULT

        fun current(context: Context): FloatingButtonType = fromId(
            context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE)
                .getString(KEY, DEFAULT.id),
        )
    }
}

interface FloatingButtonMotion {
    fun setState(value: OverlayStatus)
    fun setOrigin(x: Float, y: Float)
    fun expand(onSettled: () -> Unit)
    fun collapse(onDone: () -> Unit)
    fun reset()
}

/** Stationary, borderless violet core used by the default floating-button style. */
class MinimalVioletButtonView(context: Context) : View(context), FloatingButtonMotion {
    private var state = OverlayStatus.FINISHED
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0x668B5CF6, 0x338B5CF6, 0x008B5CF6),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    private val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0xFFDDD6FE.toInt(), 0xCC8B5CF6.toInt(), 0x998B5CF6.toInt(), 0x008B5CF6),
            floatArrayOf(0f, 0.42f, 0.76f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    override fun setState(value: OverlayStatus) {
        state = value
        invalidate()
    }

    override fun setOrigin(x: Float, y: Float) = Unit
    override fun expand(onSettled: () -> Unit) = onSettled()
    override fun collapse(onDone: () -> Unit) = onDone()
    override fun reset() {
        state = OverlayStatus.FINISHED
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) * 0.43f
        val active = state.isActive
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(radius, radius)
        halo.alpha = if (active) 190 else 145
        canvas.drawCircle(0f, 0f, 1f, halo)
        core.alpha = if (active) 205 else 175
        canvas.drawCircle(0f, 0f, 0.62f, core)
        canvas.restore()
    }
}
