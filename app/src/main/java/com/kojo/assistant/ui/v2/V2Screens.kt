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