package com.kojo.assistant.ui.v2

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.kojo.assistant.ui.commands.CommandScreen
import com.kojo.assistant.ui.theme.LocalKojoAnimationsEnabled
import com.kojo.assistant.ui.theme.LocalKojoMotionSpeed
import com.kojo.assistant.ui.theme.ThemedPanel
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kojo.assistant.ui.activity.CommandHistory
import com.kojo.assistant.ui.theme.KojoAppearance
import java.text.DateFormat
import java.util.Date
import java.util.Calendar

@Composable
fun V2Home(
    overlayPermissionGranted: Boolean,
    onOpenPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSpeechTest: () -> Unit,
    onOpenCommands: () -> Unit,
    kojoEnabled: Boolean,
    onToggleKojo: (Boolean) -> Unit,
    historyRefreshToken: Int,
) = CommandScreen(onBack = {}) { assistant ->
    var activity by rememberSaveable { mutableStateOf(false) }
    var voice by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var voicePermissionMessage by remember { mutableStateOf("") }
    val context = LocalContext.current
    var history by remember { mutableStateOf(CommandHistory.read(context)) }
    LaunchedEffect(historyRefreshToken, assistant.status, activity) { history = CommandHistory.read(context) }

    val microphoneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voicePermissionMessage = ""
            voice = true
            assistant.startVoice()
        } else {
            voice = false
            voicePermissionMessage = "Microphone access is needed for voice commands. You can enable it in Settings → Permissions."
        }
    }

    val status = assistant.status
    val processing = !assistant.listening &&
        listOf("Processing", "Starting", "Loading").any { status.startsWith(it) }
    LaunchedEffect(status) { if (!processing) submitting = false }
    fun leaveVoice() {
        assistant.endVoice()
        voice = false
    }
    BackHandler(voice || activity) { if (voice) leaveVoice() else activity = false }

    fun send() {
        val text = message.trim()
        if (text.isEmpty() || processing || submitting) return
        submitting = true
        message = ""
        assistant.send(text)
    }

    val millis = if (LocalKojoAnimationsEnabled.current) (320 / LocalKojoMotionSpeed.current).toInt() else 0
    val width = LocalConfiguration.current.screenWidthDp
    val orbSize by animateDpAsState(
        minOf(if (voice) 340 else 240, width - 48).dp, tween(millis), label = "orbSize",
    )
    val enter = fadeIn(tween(millis)) + expandVertically(tween(millis))
    val exit = fadeOut(tween(millis)) + shrinkVertically(tween(millis))
    val orbState = when {
        assistant.listening -> OrbState.LISTENING
        processing -> OrbState.PROCESSING
        else -> OrbState.IDLE
    }

    Page(bottom = {
        AnimatedVisibility(!voice, enter = enter, exit = exit) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Ghost(if (!activity) "● Home" else "Home") { activity = false }
                Ghost(if (activity) "● History" else "History") { activity = true }
                Ghost("Settings", onClick = onOpenSettings)
            }
        }
    }) {
        if (activity) {
            Label("History", 26, MaterialTheme.colorScheme.onBackground, true)
            if (history.isEmpty()) Label("No commands yet.")
            history.forEach { entry ->
                RowCard(
                    entry.command,
                    "${entry.outcome} • ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(entry.timestamp))}",
                )
            }
        } else {
            if (voice) {
                Box(Modifier.fillMaxWidth()) {
                    IconButton(onClick = { leaveVoice() }) {
                        Text("←", fontSize = 28.sp, modifier = Modifier.semantics { contentDescription = "Back" })
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
            Box(
                Modifier.fillMaxWidth().weight(1f, fill = true),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Orb(orbSize, orbState)
                    if (voice) {
                        Label(
                            when {
                                assistant.listening -> "Listening..."
                                processing -> "Processing..."
                                else -> status
                            },
                            18, MaterialTheme.colorScheme.onBackground, true,
                        )
                        if (assistant.transcript.isNotBlank()) Label(assistant.transcript, 16)
                        if (!assistant.listening && !processing) Ghost("Speak again") { assistant.startVoice() }
                    } else {
                        ThemedPanel {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BasicTextField(
                                    value = message,
                                    onValueChange = { message = it },
                                    modifier = Modifier.weight(1f).semantics { contentDescription = "Message" },
                                    textStyle = LocalTextStyle.current.copy(color = LocalContentColor.current, fontSize = 16.sp),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(onSend = { send() }),
                                    decorationBox = { field ->
                                        if (message.isEmpty()) Text("Message KOJO...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        field()
                                    },
                                )
                                KojoMicButton(
                                    enabled = !processing,
                                    onClick = {
                                        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                            voicePermissionMessage = ""
                                            voice = true
                                            assistant.startVoice()
                                        } else {
                                            microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
                                KojoSendButton(
                                    enabled = message.isNotBlank() && !processing && !submitting,
                                    onClick = { send() },
                                )
                            }
                        }
                        if (voicePermissionMessage.isNotBlank()) {
                            Text(voicePermissionMessage, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                            Ghost("Open app permission settings") { openAppSettings(context) }
                        }
                        if (processing) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun KojoMicButton(enabled: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.size(44.dp),
        shape = androidx.compose.foundation.shape.CircleShape,
        color = accent.copy(alpha = if (enabled) 0.13f else 0.06f),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = if (enabled) 0.24f else 0.10f)),
    ) {
        IconButton(onClick = onClick, enabled = enabled) {
            androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 1.8.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                val cx = size.width / 2f
                drawRoundRect(
                    color = accent.copy(alpha = if (enabled) 1f else 0.38f),
                    topLeft = androidx.compose.ui.geometry.Offset(cx - 3.2.dp.toPx(), 1.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(6.4.dp.toPx(), 11.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.2.dp.toPx()),
                )
                val cradle = androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - 7.dp.toPx(), 9.dp.toPx())
                    lineTo(cx - 7.dp.toPx(), 11.dp.toPx())
                    quadraticTo(cx, 20.dp.toPx(), cx + 7.dp.toPx(), 11.dp.toPx())
                    lineTo(cx + 7.dp.toPx(), 9.dp.toPx())
                }
                drawPath(cradle, accent.copy(alpha = if (enabled) 1f else 0.38f), style = stroke)
                drawLine(accent, androidx.compose.ui.geometry.Offset(cx, 17.dp.toPx()),
                    androidx.compose.ui.geometry.Offset(cx, 19.dp.toPx()), 1.8.dp.toPx())
                drawLine(accent, androidx.compose.ui.geometry.Offset(cx - 4.dp.toPx(), 19.dp.toPx()),
                    androidx.compose.ui.geometry.Offset(cx + 4.dp.toPx(), 19.dp.toPx()), 1.8.dp.toPx())
            }
        }
    }
}

@Composable
private fun KojoSendButton(enabled: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.size(44.dp),
        shape = androidx.compose.foundation.shape.CircleShape,
        color = if (enabled) accent else accent.copy(alpha = 0.16f),
    ) {
        IconButton(onClick = onClick, enabled = enabled) {
            androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
                val arrow = androidx.compose.ui.graphics.Path().apply {
                    moveTo(size.width / 2f, 3.dp.toPx())
                    lineTo(size.width / 2f, 16.dp.toPx())
                    moveTo(4.dp.toPx(), 9.dp.toPx())
                    lineTo(size.width / 2f, 3.dp.toPx())
                    lineTo(size.width - 4.dp.toPx(), 9.dp.toPx())
                }
                drawPath(
                    arrow,
                    if (enabled) androidx.compose.ui.graphics.Color.White
                    else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.48f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round,
                    ),
                )
            }
        }
    }
}

@Composable
private fun LegacyV2Home(
    overlayPermissionGranted: Boolean,
    onOpenPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSpeechTest: () -> Unit,
    onOpenCommands: () -> Unit,
    kojoEnabled: Boolean,
    onToggleKojo: (Boolean) -> Unit,
    historyRefreshToken: Int,
) {
    var activity by rememberSaveable { mutableStateOf(false) }
    BackHandler(activity) { activity = false }
    val context = LocalContext.current
    var history by remember { mutableStateOf(CommandHistory.read(context)) }
    LaunchedEffect(historyRefreshToken) { history = CommandHistory.read(context) }
    val mic = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    Page(bottom = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            Ghost(if (!activity) "● Home" else "Home") { activity = false }
            Ghost(if (activity) "● Activity" else "Activity") { activity = true }
            Ghost("Settings", onClick = onOpenSettings)
        }
    }) {
        if (activity) {
            Label("Activity", 30, androidx.compose.ui.graphics.Color.White, true)
            Label("Your recent commands, saved on this device.")
            if (history.isEmpty()) {
                Orb(160.dp)
                Label("No commands yet.")
                Label("Commands you run with KOJO will appear here.")
            } else {
                history.forEach { entry ->
                    RowCard(
                        entry.command,
                        "${entry.outcome} • ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(entry.timestamp))}",
                    )
                }
            }
        } else {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            Label(when { hour < 12 -> "Good morning."; hour < 17 -> "Good afternoon."; else -> "Good evening." })
            Label("I'm KOJO.", 32, androidx.compose.ui.graphics.Color.White, true)
            Orb(280.dp, modifier = Modifier.clickable(onClickLabel = "Open voice commands", role = Role.Button, onClick = onOpenCommands))
            Label(if (mic) "Your assistant is ready." else "Microphone access is needed.", 17, androidx.compose.ui.graphics.Color.White, true)
            Label("Tap the orb to speak to KOJO.", 13)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Open Apps", "Make a Call", "Set an Alarm").forEach { name ->
                    OutlinedButton(onOpenCommands, Modifier.weight(1f).heightIn(min = 64.dp)) { Label(name, 12, MaterialTheme.colorScheme.onSurface) }
                }
            }
            RowCard("Floating assistant", if (kojoEnabled) "Active" else "Disabled") {
                Switch(kojoEnabled, onToggleKojo, colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary))
            }
            RowCard("Permissions", if (overlayPermissionGranted) "Overlay allowed" else "Overlay not allowed") {
                Ghost("Manage", onClick = onOpenPermissions)
            }
            Ghost("Speech engine test", onClick = onOpenSpeechTest)
        }
    }
}

@Composable
fun V2Command(
    listening: Boolean, transcript: String, status: String, typed: String, modelReady: Boolean,
    onTyped: (String) -> Unit, onRun: () -> Unit, onAndroidMic: () -> Unit,
    onOfflineMic: () -> Unit, onStop: () -> Unit, onBack: () -> Unit,
) = Page {
    Ghost("‹ Back", onClick = onBack)
    val processing = !listening && listOf("Processing", "Loading", "Starting").any { status.startsWith(it) }
    val done = !listening && status.startsWith("Command completed")
    when {
        listening -> {
            Label("KOJO IS LISTENING", 13, MaterialTheme.colorScheme.primary, true)
            Orb(330.dp, OrbState.LISTENING)
            Label("Tell me what you need.", 24, androidx.compose.ui.graphics.Color.White, true)
            if (transcript.isNotBlank()) Label("“$transcript”", 20, MaterialTheme.colorScheme.onSurface)
            Label("● Microphone on", 13, MaterialTheme.colorScheme.primary)
            Primary("■ Stop", onClick = onStop)
        }
        processing -> {
            Label("PROCESSING", 13, MaterialTheme.colorScheme.primary, true)
            Orb(330.dp, OrbState.PROCESSING)
            Label(status, 18)
        }
        else -> {
            Orb(if (done) 200.dp else 240.dp, if (done) OrbState.RESPONDING else OrbState.IDLE)
            Label(if (done) "✓ Command completed." else status, if (done) 24 else 15, if (done) androidx.compose.ui.graphics.Color.White else Soft, done)
            if (transcript.isNotBlank()) RowCard("You said", transcript)
            OutlinedTextField(typed, onTyped, Modifier.fillMaxWidth(), label = { Label("Command") }, singleLine = true)
            Primary("Run command", typed.isNotBlank(), onRun)
            Primary(if (done) "Speak again" else "Speak", onClick = onAndroidMic)
            Ghost(if (modelReady) "Use Vosk offline" else "Set up Vosk offline", onClick = onOfflineMic)
        }
    }
}

private fun openAppSettings(context: android.content.Context) = context.startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
)

@Composable
fun V2Permissions(overlayGranted: Boolean, onBack: () -> Unit, onRequestOverlay: () -> Unit) = Page {
    val context = LocalContext.current
    Ghost("‹ Back", onClick = onBack)
    Label("Permissions", 30, androidx.compose.ui.graphics.Color.White, true)
    Label("Give KOJO access to the features it needs.")
    Runtime(Manifest.permission.RECORD_AUDIO, "Microphone", "Required for voice commands.")
    Permission("Display over other apps", "Required for the floating assistant.", overlayGranted, onRequestOverlay)
    Runtime(Manifest.permission.READ_CONTACTS, "Contacts", "To call a saved contact by name.")
    Runtime(Manifest.permission.CALL_PHONE, "Phone calls", "To place a call you ask for.")
    Ghost("Open app settings") { openAppSettings(context) }
}

@Composable
private fun Runtime(permission: String, title: String, why: String) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    Permission(title, why, granted) { launcher.launch(permission) }
}

@Composable
private fun Permission(title: String, why: String, granted: Boolean, onEnable: () -> Unit) =
    RowCard(title, "$why\n${if (granted) "✓ Granted" else "○ Not granted"}") {
        Ghost(if (granted) "On" else "Enable", !granted, onEnable)
    }

@Composable
fun V2Settings(onBack: () -> Unit, onOpenPermissions: () -> Unit, kojoEnabled: Boolean, onToggleKojo: (Boolean) -> Unit) = com.kojo.assistant.ui.theme.KojoThemeSettings(onBack, onOpenPermissions, kojoEnabled, onToggleKojo)

@Composable
private fun LegacyV2Settings(onBack: () -> Unit) = Page {
    val context = LocalContext.current
    val preferences = remember(context) {
        context.getSharedPreferences(KojoAppearance.PREFS, android.content.Context.MODE_PRIVATE)
    }
    var accent by remember(preferences) {
        mutableStateOf(preferences.getString(KojoAppearance.KEY_ACCENT, KojoAppearance.DEFAULT_ACCENT) ?: KojoAppearance.DEFAULT_ACCENT)
    }
    var animations by remember(preferences) {
        mutableStateOf(preferences.getBoolean(KojoAppearance.KEY_ANIMATIONS, true))
    }
    var motion by remember(preferences) {
        mutableStateOf(preferences.getString(KojoAppearance.KEY_MOTION, KojoAppearance.DEFAULT_MOTION) ?: KojoAppearance.DEFAULT_MOTION)
    }
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "Unknown" }

    Ghost("‹ Back", onClick = onBack)
    Label("Settings", 30, androidx.compose.ui.graphics.Color.White, true)
    Label("ASSISTANT", 12, MaterialTheme.colorScheme.primary, true)
    listOf("Voice preferences", "Language", "Assistant behaviour").forEach { RowCard(it, "Unavailable") }

    Label("APPEARANCE", 12, MaterialTheme.colorScheme.primary, true)
    Label("Accent colour", 14, MaterialTheme.colorScheme.onSurfaceVariant, true)
    listOf(
        "violet" to "Cyber Violet",
        "cyan" to "Cyber Cyan",
        "rose" to "Neon Rose",
        "gold" to "Solar Gold",
    ).forEach { (key, name) ->
        RowCard(name, if (accent == key) "Selected" else "Apply $name") {
            RadioButton(
                selected = accent == key,
                onClick = {
                    accent = key
                    preferences.edit().putString(KojoAppearance.KEY_ACCENT, key).apply()
                },
                colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary),
            )
        }
    }

    RowCard("Orb animation", if (animations) "Motion enabled" else "Static orb") {
        Switch(
            checked = animations,
            onCheckedChange = {
                animations = it
                preferences.edit().putBoolean(KojoAppearance.KEY_ANIMATIONS, it).apply()
            },
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
        )
    }

    Label("MOTION INTENSITY", 12, MaterialTheme.colorScheme.primary, true)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        listOf("subtle" to "Subtle", "normal" to "Normal", "energetic" to "Energetic").forEach { (key, name) ->
            OutlinedButton(
                onClick = {
                    motion = key
                    preferences.edit().putString(KojoAppearance.KEY_MOTION, key).apply()
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    name,
                    color = if (motion == key) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                )
            }
        }
    }

    Label("APPLICATION", 12, MaterialTheme.colorScheme.primary, true)
    RowCard("Permissions", "Android app settings") { Ghost("Open") { openAppSettings(context) } }
    RowCard("About KOJO", "Version $version")
}
