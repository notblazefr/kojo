package com.kojo.assistant.ui.neural

import android.widget.ImageView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun NeuralCore(state: NeuralCoreState, modifier: Modifier = Modifier, level: Float = 0f) {
    val core = remember { NeuralCoreDrawable() }
    DisposableEffect(core) { core.start(); onDispose { core.stop() } }
    AndroidView(
        factory = { ImageView(it).apply { setImageDrawable(core); contentDescription = "KOJO" } },
        modifier = modifier,
        update = { core.state = state; core.level = level },
    )
}
