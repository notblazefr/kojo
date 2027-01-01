package com.kojo.assistant.ui.v2

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.kojo.assistant.ui.theme.KojoAppearance

/** Single supported KOJO orb. Legacy Neural Core preference safely falls back to REFERENCE. */
enum class OrbStyle(val title: String, val description: String) {
    REFERENCE("KOJO Orb", "Glass sphere with flowing light ribbons");

    companion object {
        const val KEY = "orb_style"
        fun from(value: String?) = REFERENCE
    }
}

fun saveOrbStyle(context: Context, style: OrbStyle) {
    context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE)
        .edit().putString(OrbStyle.KEY, OrbStyle.REFERENCE.name).apply()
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
    ReferenceOrb(size, state, modifier)
}
