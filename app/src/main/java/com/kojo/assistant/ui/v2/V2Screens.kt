package com.kojo.assistant.ui.v2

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
fun V2Settings(onBack: () -> Unit) = com.kojo.assistant.ui.theme.KojoThemeSettings(onBack)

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
