package com.kojo.assistant.service

import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable

/** Floating button: violet orb inside a dark ring. */
fun kojoOrbDrawable(ring: Int): Drawable {
    val outer = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF08080D.toInt()) }
    val edge = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ring) }
    val core = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        gradientType = GradientDrawable.RADIAL_GRADIENT
        colors = intArrayOf(0xFFDDD6FE.toInt(), 0xFFA855F7.toInt(), 0xFF2A0F6B.toInt())
        setGradientCenter(0.38f, 0.32f)
        gradientRadius = 70f
    }
    return LayerDrawable(arrayOf(outer, edge, core)).apply {
        setLayerInset(1, 6, 6, 6, 6)
        setLayerInset(2, 10, 10, 10, 10)
    }
}
