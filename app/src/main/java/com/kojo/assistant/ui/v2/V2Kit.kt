package com.kojo.assistant.ui.v2

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

const val KOJO_V2 = true

val Black = Color(0xFF08080D)
val CardBg = Color(0xFF171722)
val Violet = Color(0xFF8B5CF6)
val Neon = Color(0xFFA855F7)
val Lavender = Color(0xFFC4B5FD)
val Pale = Color(0xFFDDD6FE)
val Indigo = Color(0xFF6366F1)
val Soft = Color(0xFFA1A1B5)

enum class OrbState { IDLE, LISTENING, PROCESSING, RESPONDING }

@Composable
fun Orb(size: Dp, state: OrbState = OrbState.IDLE, modifier: Modifier = Modifier) {
    val loop = rememberInfiniteTransition(label = "orb")
    val breathe by loop.animateFloat(
        0.96f, 1.04f,
        infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    )
    val wave by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "wave")
    val spin by loop.animateFloat(0f, 360f, infiniteRepeatable(tween(3000, easing = LinearEasing)), label = "spin")

    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val lit = state == OrbState.LISTENING
        drawCircle(Brush.radialGradient(listOf(Violet.copy(alpha = if (lit) 0.6f else 0.35f), Color.Transparent), radius = r), r)
        if (lit) repeat(3) { i ->
            val p = (wave + i / 3f) % 1f
            drawCircle(Neon.copy(alpha = 1f - p), r * (0.66f + 0.34f * p), style = Stroke(1.5.dp.toPx()))
        }
        val core = r * 0.64f * breathe
        drawCircle(
            Brush.radialGradient(
                0f to Pale, 0.28f to Neon, 0.6f to Color(0xFF5B21B6), 1f to Color(0xFF1B0B45),
                center = center - Offset(core * 0.3f, core * 0.4f), radius = core * 1.6f,
            ),
            core,
        )
        rotate(if (state == OrbState.PROCESSING) spin else 40f) {
            val inner = core * 0.72f
            drawCircle(
                Brush.sweepGradient(listOf(Color.Transparent, Pale.copy(alpha = 0.5f), Color.Transparent, Indigo.copy(alpha = 0.7f), Color.Transparent)),
                inner,
            )
            drawArc(Lavender.copy(alpha = 0.6f), 10f, 120f, false,
                topLeft = center - Offset(r * 0.78f, r * 0.34f),
                size = Size(r * 1.56f, r * 0.68f), style = Stroke(1.dp.toPx()))
        }
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), radius = core * 0.3f), core * 0.3f)
        drawCircle(Lavender.copy(alpha = 0.35f), r * 0.8f, style = Stroke(1.dp.toPx()))
        rotate(if (state == OrbState.PROCESSING) spin else wave * 20f) {
            listOf(-0.8f to 0.1f, 0.1f to -0.84f, 0.72f to 0.45f, -0.35f to 0.77f).forEach { (x, y) ->
                drawCircle(Pale, 2.dp.toPx(), center + Offset(x * r, y * r))
            }
        }
    }
}

@Composable
fun Page(bottom: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize(), color = Black, contentColor = Color.White) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
            bottom()
        }
    }
}

@Composable
fun Label(text: String, size: Int = 14, color: Color = Soft, bold: Boolean = false) = Text(
    text, color = color, fontSize = size.sp, textAlign = TextAlign.Center,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
)

@Composable
fun RowCard(title: String, detail: String, end: @Composable () -> Unit = {}) {
    Surface(
        Modifier.fillMaxWidth(), color = CardBg, contentColor = Color.White,
        shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Lavender.copy(alpha = 0.14f)),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(Violet, RoundedCornerShape(4.dp)))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(detail, color = Soft, fontSize = 13.sp)
            }
            end()
        }
    }
}

@Composable
fun Primary(text: String, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled,
    shape = RoundedCornerShape(16.dp),
    colors = ButtonDefaults.buttonColors(containerColor = Violet, contentColor = Black),
) { Text(text, fontWeight = FontWeight.Bold) }

@Composable
fun Ghost(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    TextButton(onClick, enabled = enabled) { Text(text, color = if (enabled) Pale else Soft) }
