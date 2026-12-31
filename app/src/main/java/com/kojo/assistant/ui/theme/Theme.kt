package com.kojo.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

object KojoAppearance {
    const val PREFS = "kojo_appearance"
    const val KEY_ACCENT = "accent_theme"
    const val KEY_ANIMATIONS = "animations_enabled"
    const val KEY_MOTION = "motion_intensity"
    const val KEY_FLOATING_BUTTON_TYPE = "floating_button_type"
    const val DEFAULT_ACCENT = "violet"
    const val DEFAULT_MOTION = "normal"

    fun accent(key: String): Color = when (key) {
        "cyan" -> Color(0xFF35D8E8)
        "rose" -> Color(0xFFFF5FA2)
        "gold" -> Color(0xFFFFC857)
        else -> Color(0xFFB7A6FF)
    }

    fun accentName(key: String): String = when (key) {
        "cyan" -> "Cyber Cyan"
        "rose" -> "Neon Rose"
        "gold" -> "Solar Gold"
        else -> "Cyber Violet"
    }

    fun motionSpeed(key: String): Float = when (key) {
        "subtle" -> 0.7f
        "energetic" -> 1.35f
        else -> 1f
    }
}

val LocalKojoAnimationsEnabled = staticCompositionLocalOf { true }
val LocalKojoMotionSpeed = staticCompositionLocalOf { 1f }

@Composable
fun KojoTheme(content: @Composable () -> Unit) {
    KojoThemedRoot(content)
    return
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences(KojoAppearance.PREFS, android.content.Context.MODE_PRIVATE)
    }
    var accentKey by remember(preferences) {
        mutableStateOf(preferences.getString(KojoAppearance.KEY_ACCENT, KojoAppearance.DEFAULT_ACCENT) ?: KojoAppearance.DEFAULT_ACCENT)
    }
    var animationsEnabled by remember(preferences) {
        mutableStateOf(preferences.getBoolean(KojoAppearance.KEY_ANIMATIONS, true))
    }
    var motionKey by remember(preferences) {
        mutableStateOf(preferences.getString(KojoAppearance.KEY_MOTION, KojoAppearance.DEFAULT_MOTION) ?: KojoAppearance.DEFAULT_MOTION)
    }

    DisposableEffect(preferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            when (key) {
                KojoAppearance.KEY_ACCENT -> accentKey = prefs.getString(key, KojoAppearance.DEFAULT_ACCENT) ?: KojoAppearance.DEFAULT_ACCENT
                KojoAppearance.KEY_ANIMATIONS -> animationsEnabled = prefs.getBoolean(key, true)
                KojoAppearance.KEY_MOTION -> motionKey = prefs.getString(key, KojoAppearance.DEFAULT_MOTION) ?: KojoAppearance.DEFAULT_MOTION
            }
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val accent = KojoAppearance.accent(accentKey)
    val colors = darkColorScheme(
        primary = accent,
        onPrimary = Color(0xFF120F1C),
        secondary = accent.copy(alpha = 0.82f),
        background = Color(0xFF0B0B10),
        surface = Color(0xFF15151D),
        surfaceVariant = Color(0xFF242430),
        onBackground = Color(0xFFF2F0FA),
        onSurface = Color(0xFFF2F0FA),
        onSurfaceVariant = Color(0xFFB9B6C8),
    )

    CompositionLocalProvider(
        LocalKojoAnimationsEnabled provides animationsEnabled,
        LocalKojoMotionSpeed provides KojoAppearance.motionSpeed(motionKey),
    ) {
        MaterialTheme(
            colorScheme = colors,
            content = content,
        )
    }
}
