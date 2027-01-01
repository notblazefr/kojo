package com.kojo.assistant.island.anim

import android.graphics.*
import kotlin.math.PI
import kotlin.math.sin

/**
 * Draws one effect around/inside [pill]. Use one instance per view or preview.
 * Leave at least 10dp of unclipped space around the pill. No per-frame allocations.
 * Draw this above the pill background and below the text and waveform.
 */
class IslandEffectRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Path()
    private val work = Path()
    private val measure = PathMeasure()
    private val box = RectF()
    private val last = RectF()
    private var lastRadius = Float.NaN

    fun draw(c: Canvas, pill: RectF, timeMs: Long, dp: Float, p: IslandPalette, a: IslandAnimation, radius: Float = pill.height() / 2) {
        if (pill != last || radius != lastRadius) {
            last.set(pill)
            lastRadius = radius
            outline.rewind()
            outline.addRoundRect(pill, radius, radius, Path.Direction.CW)
            measure.setPath(outline, false)
        }
        when (a) {
            IslandAnimation.ORBIT_BEAM -> beam(c, timeMs, dp, p)
            IslandAnimation.PLASMA_FLOW -> plasma(c, pill, timeMs, dp, p)
            IslandAnimation.SCANNER -> scanner(c, pill, timeMs, dp, p)
            IslandAnimation.SONAR -> sonar(c, pill, timeMs, dp, p, radius)
            IslandAnimation.DISCHARGE -> discharge(c, pill, timeMs, dp, p)
            IslandAnimation.STATIC -> {
                stroke(p.primary, 140, 1.5f * dp)
                c.drawPath(outline, paint)
            }
        }
    }

    private fun stroke(color: Int, alpha: Int, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = width
        paint.color = color
        paint.alpha = alpha
    }

    private fun fill(color: Int, alpha: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.alpha = alpha
    }

    private fun phase(t: Long, period: Long) = (t % period) / period.toFloat()

    private fun beam(c: Canvas, t: Long, dp: Float, p: IslandPalette) {
        val len = measure.length
        val head = phase(t, 2200) * len
        val step = len * 0.018f
        for (i in 17 downTo 0) {
            var start = head - i * step
            if (start < 0) start += len
            work.rewind()
            measure.getSegment(start, minOf(start + step, len), work, true)
            if (start + step > len) measure.getSegment(0f, start + step - len, work, true)
            val k = 1f - i / 18f
            stroke(if (i < 3) p.secondary else p.primary, (255 * k).toInt(), (1f + 3f * k) * dp)
            c.drawPath(work, paint)
        }
    }

    private fun plasma(c: Canvas, r: RectF, t: Long, dp: Float, p: IslandPalette) {
        val save = c.save()
        c.clipPath(outline)
        for (layer in 0..1) {
            val shift = phase(t, if (layer == 0) 2600L else 1700L) * 2 * PI.toFloat()
            val dir = if (layer == 0) -1 else 1
            work.rewind()
            work.moveTo(r.left, r.bottom)
            for (i in 0..32) {
                val x = r.left + r.width() * i / 32
                val y = r.bottom - r.height() * (0.24f + 0.12f * sin(i * 0.42f + dir * shift))
                work.lineTo(x, y)
            }
            work.lineTo(r.right, r.bottom)
            work.close()
            fill(if (layer == 0) p.primary else p.secondary, 85)
            c.drawPath(work, paint)
        }
        c.restoreToCount(save)
    }

    private fun scanner(c: Canvas, r: RectF, t: Long, dp: Float, p: IslandPalette) {
        val u = phase(t, 2400)
        val goingRight = u < 0.5f
        val x = r.left + r.width() * (if (goingRight) u * 2 else 2 - u * 2)
        val save = c.save()
        c.clipPath(outline)
        for (i in 0..9) {
            val tx = x + (if (goingRight) -i else i) * 4 * dp
            fill(p.primary, if (i == 0) 230 else 90 - i * 9)
            c.drawRect(tx - dp, r.top, tx + dp, r.bottom, paint)
        }
        c.restoreToCount(save)
    }

    private fun sonar(c: Canvas, r: RectF, t: Long, dp: Float, p: IslandPalette, radius: Float) {
        for (i in 0..2) {
            val u = (phase(t, 2100) + i / 3f) % 1f
            val grow = u * 9 * dp
            box.set(r.left - grow, r.top - grow, r.right + grow, r.bottom + grow)
            stroke(if (i == 1) p.secondary else p.primary, (200 * (1 - u)).toInt(), 1.5f * dp)
            c.drawRoundRect(box, radius + grow, radius + grow, paint)
        }
    }

    private fun hash(n: Int): Float {
        val x = (n * 1103515245 + 12345) ushr 8
        return (x and 1023) / 1023f
    }

    private fun discharge(c: Canvas, r: RectF, t: Long, dp: Float, p: IslandPalette) {
        stroke(p.primary, 60, dp)
        c.drawPath(outline, paint)
        val tick = (t / 90).toInt()
        val len = measure.length
        val pos = FloatArrayHolder.pos
        val tan = FloatArrayHolder.tan
        for (arc in 0..2) {
            val seed = tick * 31 + arc * 977
            if (hash(seed) < 0.35f) continue
            val start = hash(seed + 1) * len
            work.rewind()
            for (i in 0..6) {
                measure.getPosTan((start + i * 6 * dp) % len, pos, tan)
                val jitter = if (i == 0 || i == 6) 0f else (hash(seed + 2 + i) - 0.5f) * 10 * dp
                val x = pos[0] - tan[1] * jitter
                val y = pos[1] + tan[0] * jitter
                if (i == 0) work.moveTo(x, y) else work.lineTo(x, y)
            }
            stroke(if (arc == 0) p.secondary else p.primary, 230, 1.5f * dp)
            c.drawPath(work, paint)
        }
    }

    // Renderers are used on the UI thread only.
    private object FloatArrayHolder {
        val pos = FloatArray(2)
        val tan = FloatArray(2)
    }
}
