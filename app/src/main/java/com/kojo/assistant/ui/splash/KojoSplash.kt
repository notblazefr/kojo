package com.kojo.assistant.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kojo.assistant.R

private const val TOTAL_MS = 2300
private val Background = Color(0xFF0C0717)
private val Wordmark = Color(0xFFF2EEFF)
private val PopEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val SlideEasing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
private val RevealEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private fun phase(t: Float, start: Int, end: Int, easing: Easing) =
    easing.transform(((t - start) / (end - start)).coerceIn(0f, 1f))

private fun letter(data: String) = PathParser().parsePathString(data).toPath()
    .apply { fillType = PathFillType.EvenOdd }

@Composable
fun KojoSplash(onFinished: () -> Unit) {
    val time = remember { Animatable(0f) }
    val finished by rememberUpdatedState(onFinished)
    val k = painterResource(R.drawable.kojo_launcher_foreground)
    val o = remember {
        letter("M40 0a40 40 0 1 1 0 80a40 40 0 1 1 0-80ZM40 16a24 24 0 1 0 0 48a24 24 0 1 0 0-48Z")
    }
    val j = remember { letter("M36 0H52V54A26 26 0 0 1 0 54H16A10 10 0 0 0 36 54Z") }

    LaunchedEffect(Unit) {
        time.animateTo(TOTAL_MS.toFloat(), tween(TOTAL_MS, easing = LinearEasing))
        finished()
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - phase(time.value, 2000, TOTAL_MS, SlideEasing) }
            .background(Background)
            .pointerInput(Unit) {
                // Block taps from reaching Home while the splash is visible.
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
            .semantics { contentDescription = "KOJO" },
    ) {
        val t = time.value
        val pop = phase(t, 250, 650, PopEasing)
        val slide = phase(t, 650, 1100, SlideEasing)
        val reveal = phase(t, 800, 1400, RevealEasing)
        val layout = SplashLayout.fit(size.width, 64.dp.toPx())
        val kSize = layout.kSize
        val kLeft = layout.startLeft + (layout.finalLeft - layout.startLeft) * slide

        // In the 108-unit drawable, the K spans 43.2 units from (32.4, 32.88).
        val art = kSize * 108f / 43.2f
        val artLeft = kLeft - art * 32.4f / 108f
        val artTop = center.y - kSize / 2f - art * 32.88f / 108f

        scale(0.85f + 0.15f * pop, pivot = Offset(kLeft + kSize / 2f, center.y)) {
            translate(artLeft, artTop) {
                with(k) { draw(Size(art, art), alpha = pop) }
            }
        }

        if (reveal > 0f) {
            val unit = layout.unit
            val gap = 22f * (0.3f + 0.7f * reveal)
            val wordLeft = kLeft + kSize + layout.kGap - (1f - reveal) * kSize * 0.5f
            clipRect(left = kLeft + kSize) {
                listOf(o to 0f, j to 80f + gap, o to 132f + 2 * gap).forEach { (path, x) ->
                    translate(wordLeft + x * unit, center.y - layout.letterHeight / 2f) {
                        scale(unit, pivot = Offset.Zero) {
                            drawPath(path, Wordmark, alpha = reveal)
                        }
                    }
                }
            }
        }
    }
}
