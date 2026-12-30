package com.kojo.assistant.ui.v2

import android.content.Context
import android.content.SharedPreferences
import android.widget.ImageView
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kojo.assistant.ui.neural.NeuralCoreDrawable
import com.kojo.assistant.ui.neural.NeuralCoreState
import com.kojo.assistant.ui.theme.KojoAppearance
import com.kojo.assistant.ui.theme.LocalKojoAnimationsEnabled
import com.kojo.assistant.ui.theme.LocalKojoMotionSpeed

enum class OrbStyle(val title: String, val description: String) {
    REFERENCE("Reference Orb", "Glass sphere with flowing light ribbons"),
    NEURAL_CORE("Neural Core Orb", "Living core with linked particles");

    companion object {
        const val KEY = "orb_style"
        fun from(value: String?) = entries.firstOrNull { it.name == value } ?: REFERENCE
    }
}

fun saveOrbStyle(context: Context, style: OrbStyle) {
    context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE)
        .edit().putString(OrbStyle.KEY, style.name).apply()
}

@Composable
fun rememberOrbStyle(): OrbStyle {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE) }
    var style by remember { mutableStateOf(OrbStyle.from(prefs.getString(OrbStyle.KEY, null))) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == OrbStyle.KEY) style = OrbStyle.from(p.getString(key, null))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return style
}

@Composable
fun KojoOrb(
    style: OrbStyle,
    size: Dp,
    state: OrbState = OrbState.IDLE,
    modifier: Modifier = Modifier,
) {
    when (style) {
        OrbStyle.REFERENCE -> ReferenceOrb(size, state, modifier)
        OrbStyle.NEURAL_CORE -> NeuralOrb(size, state, modifier)
    }
}

@Composable
private fun NeuralOrb(size: Dp, state: OrbState, modifier: Modifier) {
    val core = remember { NeuralCoreDrawable() }
    val animate = LocalKojoAnimationsEnabled.current
    val speed = LocalKojoMotionSpeed.current
    DisposableEffect(core, animate) {
        if (animate) core.start() else core.showStill()
        onDispose { core.stop() }
    }
    AndroidView(
        factory = { ImageView(it).apply { setImageDrawable(core) } },
        modifier = modifier.size(size),
        update = {
            core.speedScale = speed
            core.state = when (state) {
                OrbState.IDLE -> NeuralCoreState.IDLE
                OrbState.LISTENING -> NeuralCoreState.LISTENING
                OrbState.PROCESSING -> NeuralCoreState.THINKING
                OrbState.RESPONDING -> NeuralCoreState.GENERATING
            }
        },
    )
}
