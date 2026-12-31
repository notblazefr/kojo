package com.kojo.assistant.ui.theme

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import com.kojo.assistant.ui.v2.KojoOrb
import com.kojo.assistant.ui.v2.OrbStyle
import com.kojo.assistant.ui.v2.rememberOrbStyle
import com.kojo.assistant.ui.v2.saveOrbStyle
import com.kojo.assistant.service.FloatingButtonType
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kojo.assistant.ui.v2.Orb
import kotlin.math.*

val LocalKojoSpec = staticCompositionLocalOf { KojoThemes.byId(null) }
val LocalKojoAmbient = staticCompositionLocalOf { true }
val LocalKojoEffects = staticCompositionLocalOf { true }

@Composable
private fun rememberPrefs(): Pair<SharedPreferences, Int> {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE) }
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> version++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return prefs to version
}

private fun family(name: String) =
    FontFamily(Typeface(android.graphics.Typeface.create(name, android.graphics.Typeface.NORMAL)))

private fun typography(font: FontFamily): Typography = Typography().run {
    copy(
        bodyLarge = bodyLarge.copy(fontFamily = font), bodyMedium = bodyMedium.copy(fontFamily = font),
        titleLarge = titleLarge.copy(fontFamily = font), titleMedium = titleMedium.copy(fontFamily = font),
        labelLarge = labelLarge.copy(fontFamily = font),
    )
}

@Composable
fun KojoThemedRoot(content: @Composable () -> Unit) {
    val (prefs, version) = rememberPrefs()
    val spec = remember(version) { KojoThemes.byId(prefs.getString(KojoThemes.KEY_THEME, null)) }
    val animations = remember(version) { prefs.getBoolean(KojoAppearance.KEY_ANIMATIONS, true) }
    val motion = remember(version) {
        prefs.getString(KojoAppearance.KEY_MOTION, KojoAppearance.DEFAULT_MOTION) ?: KojoAppearance.DEFAULT_MOTION
    }
    val fade = tween<Color>(if (animations) 450 else 0)
    val background by animateColorAsState(Color(spec.background), fade, label = "bg")
    val surface by animateColorAsState(Color(spec.surface), fade, label = "surface")
    val accent by animateColorAsState(Color(spec.accent), fade, label = "accent")
    val colors = darkColorScheme(
        primary = accent, onPrimary = Color(spec.onAccent), secondary = Color(spec.accent2),
        background = background, onBackground = Color(spec.ink), surface = surface,
        onSurface = Color(spec.ink), surfaceVariant = surface, onSurfaceVariant = Color(spec.sub),
        surfaceContainer = surface, surfaceContainerHigh = surface, surfaceContainerHighest = surface,
        primaryContainer = surface, onPrimaryContainer = Color(spec.ink),
        secondaryContainer = surface, onSecondaryContainer = Color(spec.ink), outline = Color(spec.sub),
    )
    CompositionLocalProvider(
        LocalKojoSpec provides spec,
        LocalKojoAnimationsEnabled provides animations,
        LocalKojoMotionSpeed provides KojoAppearance.motionSpeed(motion),
        LocalKojoAmbient provides remember(version) { prefs.getBoolean(KojoThemes.KEY_AMBIENT, true) },
        LocalKojoEffects provides remember(version) { prefs.getBoolean(KojoThemes.KEY_EFFECTS, true) },
    ) {
        val font = remember(spec.font) { family(spec.font) }
        MaterialTheme(colorScheme = colors, typography = typography(font)) {
            ProvideTextStyle(MaterialTheme.typography.bodyLarge, content)
        }
    }
}

private fun DrawScope.texture(spec: KojoSpec, t: Float) {
    val a = Color(spec.accent)
    val b = Color(spec.accent2)
    val w = size.width
    val h = size.height
    fun glow(color: Color, x: Float, y: Float, r: Float) =
        drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), Offset(x, y), r), r, Offset(x, y))
    val s = sin(t * 6.2831855f)
    when (spec.texture) {
        Texture.SCANLINES -> {
            glow(b.copy(alpha = 0.16f), w, h * 0.8f, w)
            var y = (t * 40f) % 5.dp.toPx()
            while (y < h) { drawLine(a.copy(alpha = 0.06f), Offset(0f, y), Offset(w, y), 1f); y += 5.dp.toPx() }
        }
        Texture.IRIDESCENT -> {
            glow(a.copy(alpha = 0.2f), w * (0.1f + 0.1f * s), h * 0.1f, w)
            glow(b.copy(alpha = 0.18f), w * (0.9f - 0.1f * s), h * 0.65f, w)
        }
        Texture.STARS -> {
            glow(Color(0x552563EB), w / 2f, h * 0.35f, w * 0.9f)
            repeat(70) { i ->
                val x = ((i * 0.618f) % 1f) * w
                val y = ((i * 0.381f + t * 0.03f * (i % 3)) % 1f) * h
                val twinkle = 0.3f + 0.3f * sin(t * 6.2831855f * 3 + i)
                drawCircle(Color.White.copy(alpha = twinkle), (1 + i % 3) * 0.5.dp.toPx(), Offset(x, y))
            }
        }
        Texture.PLAIN -> Unit
        Texture.SIGNATURE -> {
            glow(a.copy(alpha = 0.34f), w * (0.12f + 0.08f * s), h * 0.18f, w * 0.92f)
            glow(b.copy(alpha = 0.28f), w * (0.88f - 0.08f * s), h * 0.72f, w * 0.88f)
            glow(Color(0xFF9B4DFF).copy(alpha = 0.18f), w * 0.48f, h * 0.52f, w * 0.72f)
        }
        Texture.PLASMA -> {
            glow(b.copy(alpha = 0.3f), 0f, h * (0.3f + 0.05f * s), w * 0.9f)
            glow(a.copy(alpha = 0.24f), w, h * (0.65f - 0.05f * s), w * 0.8f)
            glow(Color(0x4022D3EE), w / 2f, h, w * 0.8f)
        }
        Texture.GRID -> {
            val step = 26.dp.toPx()
            val line = Color(spec.sub).copy(alpha = 0.08f)
            var x = 0f
            while (x < w) { drawLine(line, Offset(x, 0f), Offset(x, h), 1f); x += step }
            var y = 0f
            while (y < h) { drawLine(line, Offset(0f, y), Offset(w, y), 1f); y += step }
        }
    }
}

@Composable
fun ThemedPage(bottom: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val spec = LocalKojoSpec.current
    val effects = LocalKojoEffects.current
    val animations = LocalKojoAnimationsEnabled.current
    val moving = animations && LocalKojoAmbient.current && effects
    val speed = LocalKojoMotionSpeed.current
    val drift = if (moving) {
        rememberInfiniteTransition(label = "ambient").animateFloat(
            0f, 1f, infiniteRepeatable(tween((14000 / speed).toInt(), easing = LinearEasing)), label = "drift",
        )
    } else null
    val entrance = remember { Animatable(if (animations) 0f else 1f) }
    LaunchedEffect(Unit) { entrance.animateTo(1f, tween((280 / speed).toInt())) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(
            Modifier
                .drawBehind { if (effects) texture(spec, drift?.value ?: 0f) }
                .safeDrawingPadding().padding(horizontal = if (spec.id == "quantum") 32.dp else 24.dp, vertical = 16.dp),
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .graphicsAlpha { entrance.value },
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
            bottom()
        }
    }
}

private fun Modifier.graphicsAlpha(alpha: () -> Float) = graphicsLayer { this.alpha = alpha() }

private fun shapeFor(panel: Panel): Shape = when (panel) {
    Panel.CUT -> CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp)
    Panel.HOLO -> RoundedCornerShape(28.dp)
    Panel.CAPSULE -> RoundedCornerShape(50)
    Panel.HAIRLINE -> RectangleShape
    Panel.LIQUID -> RoundedCornerShape(34.dp, 12.dp, 34.dp, 12.dp)
    Panel.INSTRUMENT -> RoundedCornerShape(3.dp)
}

@Composable
fun ThemedPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val spec = LocalKojoSpec.current
    val a = Color(spec.accent)
    val b = Color(spec.accent2)
    val surface = Color(spec.surface)
    val shape = shapeFor(spec.panel)
    var m = modifier.fillMaxWidth().clip(shape)
    m = when (spec.panel) {
        Panel.CUT -> m.background(surface).drawBehind { drawRect(b, size = Size(3.dp.toPx(), size.height)) }
        Panel.HOLO -> m.background(surface).border(1.dp, Brush.linearGradient(listOf(a, b, Color(0xFFFDE68A), a)), shape)
        Panel.CAPSULE -> m.background(Brush.horizontalGradient(listOf(surface, b.copy(alpha = 0.14f))))
        Panel.HAIRLINE -> m.drawBehind {
            drawLine(Color(0xFF2A2A2A), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        }
        Panel.LIQUID -> m.background(Brush.linearGradient(listOf(surface, a.copy(alpha = 0.18f))))
        Panel.INSTRUMENT -> m.background(surface).border(1.dp, Color(0xFF4A5238), shape)
            .drawBehind { drawRect(b, size = Size(size.width, 4.dp.toPx())) }
    }
    CompositionLocalProvider(LocalContentColor provides Color(spec.ink)) {
        Box(m.padding(horizontal = when {
            spec.panel == Panel.HAIRLINE -> 2.dp
            spec.id == "quantum" -> 22.dp
            else -> 18.dp
        }, vertical = 14.dp)) { content() }
    }
}

@Composable
fun ThemedRow(title: String, detail: String, end: @Composable () -> Unit = {}) = ThemedPanel {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 16.sp)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        end()
    }
}

@Composable
fun ThemedButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val spec = LocalKojoSpec.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && LocalKojoAnimationsEnabled.current) 0.97f else 1f, label = "press",
    )
    Button(
        onClick, Modifier.fillMaxWidth().heightIn(min = 50.dp).scale(scale), enabled,
        shape = shapeFor(spec.panel), interactionSource = source,
        border = if (spec.panel == Panel.INSTRUMENT) BorderStroke(1.dp, Color(spec.accent2)) else null,
        colors = ButtonDefaults.buttonColors(Color(spec.accent), Color(spec.onAccent)),
    ) { Text(text, fontSize = 15.sp) }
}

@Composable
fun KojoThemeSettings(onBack: () -> Unit, onOpenPermissions: () -> Unit, kojoEnabled: Boolean, onToggleKojo: (Boolean) -> Unit) = ThemedPage(bottom = {}) {
    val context = LocalContext.current
    val (prefs, version) = rememberPrefs()
    val current = LocalKojoSpec.current
    var previewId by remember { mutableStateOf(current.id) }
    val preview = KojoThemes.byId(previewId)
    val motion = remember(version) {
        prefs.getString(KojoAppearance.KEY_MOTION, KojoAppearance.DEFAULT_MOTION) ?: KojoAppearance.DEFAULT_MOTION
    }
    val orbStyle = rememberOrbStyle()
    val floatingButtonType = remember(version) { FloatingButtonType.current(context) }
    var choosingOrb by rememberSaveable { mutableStateOf(false) }
    var choosingFloatingButton by rememberSaveable { mutableStateOf(false) }
    BackHandler(choosingOrb || choosingFloatingButton) {
        if (choosingFloatingButton) choosingFloatingButton = false else choosingOrb = false
    }

    if (choosingOrb) {
        TextButton({ choosingOrb = false }) { Text("‹ Back") }
        Text("Orb", fontSize = 30.sp)
        OrbStyle.entries.forEach { style ->
            val selected = style == orbStyle
            ThemedPanel(
                Modifier
                    .border(if (selected) 2.dp else 0.dp,
                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        RoundedCornerShape(16.dp))
                    .selectable(selected, role = Role.RadioButton) { saveOrbStyle(context, style) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KojoOrb(style, 96.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(style.title, fontSize = 17.sp)
                        Text(style.description, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (selected) "● Selected" else "○ Select", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    } else if (choosingFloatingButton) {
        TextButton({ choosingFloatingButton = false }) { Text("‹ Back") }
        Text("Floating Button Type", fontSize = 30.sp)
        Text("Choose the floating assistant's appearance and activation animation.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FloatingButtonType.entries.forEach { type ->
            val selected = type == floatingButtonType
            val accent = if (type == FloatingButtonType.PARTICLE_ORB) Color(0xFFFFA52A) else Color(0xFF8B5CF6)
            ThemedPanel(
                Modifier
                    .border(if (selected) 2.dp else 0.dp,
                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        RoundedCornerShape(18.dp))
                    .clickable {
                        prefs.edit().putString(FloatingButtonType.KEY, type.id).apply()
                    },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(54.dp).background(
                            Brush.radialGradient(listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.32f), Color.Transparent)),
                            androidx.compose.foundation.shape.CircleShape,
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(19.dp).background(accent.copy(alpha = 0.72f), androidx.compose.foundation.shape.CircleShape))
                    }
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(type.title, fontSize = 17.sp)
                        Text(type.description, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (selected) "● Selected" else "○ Select", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    } else {
    TextButton(onBack) { Text("‹ Back") }
    Text("Settings", fontSize = 30.sp)
    Text("CUSTOMISATION", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    ThemedPanel(Modifier.clickable { choosingOrb = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Orb", fontSize = 16.sp)
                Text(orbStyle.title, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", fontSize = 22.sp)
        }
    }
    ThemedPanel(Modifier.clickable { choosingFloatingButton = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Floating Button Type", fontSize = 16.sp)
                Text(floatingButtonType.title, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", fontSize = 22.sp)
        }
    }
    CompositionLocalProvider(LocalKojoSpec provides preview, LocalContentColor provides Color(preview.ink)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(preview.background))
                .drawBehind { texture(preview, 0.2f) }.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Orb(130.dp)
            ThemedRow(preview.name, preview.note)
            ThemedButton(if (preview.id == current.id) "Applied" else "Apply ${preview.name}", preview.id != current.id) {
                prefs.edit().putString(KojoThemes.KEY_THEME, preview.id).apply()
            }
        }
    }

    KojoThemes.all.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { item ->
                Box(
                    Modifier.weight(1f).height(72.dp).clip(shapeFor(item.panel.takeIf { it != Panel.CAPSULE } ?: Panel.HOLO))
                        .background(Brush.verticalGradient(listOf(Color(item.background), Color(item.surface), Color(item.accent2))))
                        .border(if (item.id == previewId) 2.dp else 1.dp,
                            if (item.id == previewId) Color(item.accent) else Color.Gray, shapeFor(Panel.INSTRUMENT))
                        .clickable { previewId = item.id },
                    contentAlignment = Alignment.BottomCenter,
                ) { Text(item.name.substringAfterLast(' '), color = Color(item.ink), fontSize = 12.sp) }
            }
        }
    }

    Text("Animation intensity")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("subtle" to "Calm", "normal" to "Balanced", "energetic" to "Lively").forEach { (key, label) ->
            FilterChip(motion == key, { prefs.edit().putString(KojoAppearance.KEY_MOTION, key).apply() }, { Text(label) })
        }
    }
    @Composable
    fun toggle(title: String, detail: String, key: String) = ThemedRow(title, detail) {
        val on = remember(version) { prefs.getBoolean(key, true) }
        Switch(on, { prefs.edit().putBoolean(key, it).apply() })
    }
    toggle("Animations", "Orb and interface motion", KojoAppearance.KEY_ANIMATIONS)
    toggle("Ambient motion", "Background movement", KojoThemes.KEY_AMBIENT)
    toggle("Visual effects", "Textures and glow", KojoThemes.KEY_EFFECTS)
    Text("ASSISTANT", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    ThemedRow("Floating assistant", if (kojoEnabled) "Enabled" else "Disabled") {
        Switch(kojoEnabled, onToggleKojo)
    }
    Text("APPLICATION", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    ThemedRow("Permissions", "Microphone, contacts, calls and floating assistant") {
        TextButton(onOpenPermissions) { Text("Manage") }
    }
    ThemedRow("About KOJO", "Version " +
        (context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "Unknown"))
    }
}
