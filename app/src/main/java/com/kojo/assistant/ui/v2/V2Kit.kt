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
    KojoOrb(rememberOrbStyle(), size, state, modifier)
    return
    PlasmaCoreOrb(
        size = size,
        modifier = modifier,
        mode = if (state == OrbState.LISTENING) OrbMode.LISTENING else OrbMode.IDLE,
    )
    return
    val loop = rememberInfiniteTransition(label = "orb")
    val breathe by loop.animateFloat(
        0.97f, 1.035f,
        infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    )
    val wave by loop.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(4200, easing = LinearEasing)),
        label = "wave",
    )
    val spin by loop.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(if (state == OrbState.PROCESSING) 4200 else 12000, easing = LinearEasing)),
        label = "spin",
    )

    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val listening = state == OrbState.LISTENING
        val responding = state == OrbState.RESPONDING
        val pulse = (kotlin.math.sin(wave * (2f * Math.PI).toFloat()) + 1f) / 2f
        val orbitAlpha = if (listening) 0.72f + pulse * 0.25f else 0.48f

        // Soft violet atmosphere behind the orbital structure.
        drawCircle(
            Brush.radialGradient(
                listOf(Neon.copy(alpha = if (listening) 0.34f else 0.23f), Color.Transparent),
                center = center,
                radius = r * 1.02f,
            ),
            radius = r * 1.02f,
        )

        // Three fine orbital rings, each on a slightly different plane.
        rotate(-17f + if (state == OrbState.PROCESSING) spin * 0.12f else 0f, pivot = center) {
            drawOval(
                Lavender.copy(alpha = orbitAlpha * 0.36f),
                topLeft = Offset(r * 0.12f, r * 0.16f),
                size = Size(r * 1.76f, r * 1.68f),
                style = Stroke(1.15.dp.toPx()),
            )
        }
        rotate(18f + if (state == OrbState.PROCESSING) -spin * 0.10f else 0f, pivot = center) {
            drawOval(
                Neon.copy(alpha = orbitAlpha * 0.78f),
                topLeft = Offset(r * 0.22f, r * 0.22f),
                size = Size(r * 1.56f, r * 1.56f),
                style = Stroke(1.8.dp.toPx()),
            )
        }
        rotate(-5f, pivot = center) {
            drawOval(
                Violet.copy(alpha = orbitAlpha * 0.52f),
                topLeft = Offset(r * 0.04f, r * 0.30f),
                size = Size(r * 1.92f, r * 1.40f),
                style = Stroke(1.1.dp.toPx()),
            )
        }

        // Large luminous violet planetary core.
        val core = r * 0.57f * breathe
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFFE9D5FF),
                0.16f to Color(0xFFB98BFF),
                0.43f to Color(0xFF8B42F4),
                0.72f to Color(0xFF5420B5),
                1f to Color(0xFF210A55),
                center = center - Offset(core * 0.30f, core * 0.34f),
                radius = core * 1.55f,
            ),
            radius = core,
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.62f), Color(0xFFB78BFF).copy(alpha = 0.12f), Color.Transparent),
                center = center - Offset(core * 0.28f, core * 0.38f),
                radius = core * 0.48f,
            ),
            radius = core * 0.48f,
            center = center - Offset(core * 0.28f, core * 0.38f),
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.92f), Color(0xFFD8B4FE).copy(alpha = 0.28f), Color.Transparent),
                center = center + Offset(core * 0.12f, core * 0.12f),
                radius = core * 0.23f,
            ),
            radius = core * 0.23f,
            center = center + Offset(core * 0.12f, core * 0.12f),
        )

        // A thin luminous arc crossing the planet surface.
        rotate(-24f + if (responding) 12f else 0f, pivot = center) {
            drawArc(
                Color(0xFFDCC7FF).copy(alpha = 0.48f),
                startAngle = 192f,
                sweepAngle = 142f,
                useCenter = false,
                topLeft = center - Offset(core * 0.90f, core * 0.48f),
                size = Size(core * 1.80f, core * 0.96f),
                style = Stroke(1.1.dp.toPx()),
            )
        }

        // Small satellites and orbit particles.
        rotate(if (state == OrbState.PROCESSING) spin else wave * 10f, pivot = center) {
            val satelliteX = center.x + r * 0.82f
            val satelliteY = center.y - r * 0.57f
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFE9D5FF), Color(0xFF9D4EDD), Color(0xFF4C1D95)),
                    center = Offset(satelliteX - r * 0.035f, satelliteY - r * 0.04f),
                    radius = r * 0.17f,
                ),
                radius = r * 0.16f,
                center = Offset(satelliteX, satelliteY),
            )
            val moon = Offset(center.x + r * 0.91f, center.y + r * 0.06f)
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFF777783), Color(0xFF383842), Color(0xFF171720)),
                    center = moon - Offset(r * 0.04f, r * 0.05f),
                    radius = r * 0.14f,
                ),
                radius = r * 0.13f,
                center = moon,
            )
            listOf(
                Offset(-0.76f, 0.03f),
                Offset(0.46f, -0.73f),
                Offset(0.55f, 0.73f),
                Offset(-0.53f, 0.75f),
            ).forEachIndexed { index, point ->
                val alpha = if (listening) 0.55f + pulse * 0.4f else 0.72f
                drawCircle(
                    Pale.copy(alpha = alpha),
                    radius = (if (index == 1) 2.3f else 1.8f).dp.toPx(),
                    center = center + Offset(point.x * r, point.y * r),
                )
            }
        }
    }
}

@Composable
fun Page(bottom: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    com.kojo.assistant.ui.theme.ThemedPage(bottom, content); return
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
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
    text, color = if (color == Soft) MaterialTheme.colorScheme.onSurfaceVariant else color, fontSize = size.sp, textAlign = TextAlign.Center,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
)

@Composable
fun RowCard(title: String, detail: String, end: @Composable () -> Unit = {}) {
    com.kojo.assistant.ui.theme.ThemedRow(title, detail, end); return
    Surface(
        Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            end()
        }
    }
}

@Composable
fun Primary(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    com.kojo.assistant.ui.theme.ThemedButton(text, enabled, onClick); return
    Button(
    onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled,
    shape = RoundedCornerShape(16.dp),
    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
fun Ghost(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    TextButton(onClick, enabled = enabled) { Text(text, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) }
