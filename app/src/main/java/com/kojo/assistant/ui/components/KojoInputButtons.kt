package com.kojo.assistant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

enum class MicState { READY, LISTENING, DISABLED;
    companion object {
        fun of(listening: Boolean, processing: Boolean) = when {
            listening -> LISTENING
            processing -> DISABLED
            else -> READY
        }
    }
}

@Composable
fun KojoMicButton(state: MicState, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val listening = state == MicState.LISTENING
    val tint = when (state) {
        MicState.LISTENING -> MaterialTheme.colorScheme.onPrimary
        MicState.READY -> accent
        MicState.DISABLED -> accent.copy(alpha = 0.38f)
    }
    Surface(
        modifier = Modifier.size(46.dp),
        shape = CircleShape,
        color = if (listening) accent else accent.copy(alpha = 0.14f),
        border = BorderStroke(if (listening) 3.dp else 1.dp, accent.copy(alpha = 0.3f)),
    ) {
        IconButton(
            onClick, enabled = state != MicState.DISABLED,
            modifier = Modifier.semantics { contentDescription = if (listening) "Listening" else "Speak" },
        ) {
            Canvas(Modifier.size(20.dp)) {
                val u = size.width / 20f
                val line = Stroke(1.8f * u, cap = StrokeCap.Round)
                drawRoundRect(tint, Offset(7f * u, 1f * u), Size(6f * u, 11f * u), CornerRadius(3f * u))
                drawArc(tint, 0f, 180f, false, Offset(4f * u, 4f * u), Size(12f * u, 11f * u), style = line)
                drawLine(tint, Offset(10f * u, 15f * u), Offset(10f * u, 19f * u), 1.8f * u, StrokeCap.Round)
                drawLine(tint, Offset(7f * u, 19f * u), Offset(13f * u, 19f * u), 1.8f * u, StrokeCap.Round)
            }
        }
    }
}

@Composable
fun KojoSendButton(enabled: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val tint = if (enabled) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.4f)
    Surface(
        modifier = Modifier.size(46.dp),
        shape = CircleShape,
        color = if (enabled) accent else accent.copy(alpha = 0.16f),
    ) {
        IconButton(onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = "Send" }) {
            Canvas(Modifier.size(20.dp)) {
                val u = size.width / 20f
                val arrow = Path().apply {
                    moveTo(10f * u, 17f * u); lineTo(10f * u, 3f * u)
                    moveTo(4f * u, 9f * u); lineTo(10f * u, 3f * u); lineTo(16f * u, 9f * u)
                }
                drawPath(arrow, tint, style = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}