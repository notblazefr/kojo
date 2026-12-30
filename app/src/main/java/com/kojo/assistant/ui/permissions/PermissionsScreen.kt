package com.kojo.assistant.ui.permissions

import com.kojo.assistant.ui.v2.KOJO_V2
import com.kojo.assistant.ui.v2.V2Permissions

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun PermissionsScreen(
    overlayPermissionGranted: Boolean,
    onBack: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
) {
    if (KOJO_V2) { V2Permissions(overlayPermissionGranted, onBack, onRequestOverlayPermission); return }
    val context = LocalContext.current
    var microphoneGranted by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var contactsGranted by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    var callsGranted by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED)
    }

    val microphoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        microphoneGranted = it
    }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        contactsGranted = it
    }
    val callsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        callsGranted = it
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text("Permissions", style = MaterialTheme.typography.headlineMedium)
            Text(
                "KOJO asks for each permission only when you choose to enable it or use the feature.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            PermissionCard(
                title = "Microphone",
                status = if (microphoneGranted) "Allowed" else "Off",
                description = "Needed for push-to-talk voice commands and speech recognition.",
                enabled = !microphoneGranted,
                buttonText = if (microphoneGranted) "Enabled" else "Enable",
                onEnable = { microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            )
            PermissionCard(
                title = "Contacts",
                status = if (contactsGranted) "Allowed" else "Off",
                description = "Needed only when you ask KOJO to call someone by a saved contact name. Calling a typed phone number doesn't need this permission.",
                enabled = !contactsGranted,
                buttonText = if (contactsGranted) "Enabled" else "Enable",
                onEnable = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
            )
            PermissionCard(
                title = "Direct phone calls",
                status = if (callsGranted) "Allowed" else "Off",
                description = "Needed for KOJO to place an ordinary call directly after you give a clear destination. Emergency calls are not supported.",
                enabled = !callsGranted,
                buttonText = if (callsGranted) "Enabled" else "Enable",
                onEnable = { callsLauncher.launch(Manifest.permission.CALL_PHONE) },
            )
            PermissionCard(
                title = "Display over other apps",
                status = if (overlayPermissionGranted) "Allowed" else "Off",
                description = "Allows KOJO's floating button to remain visible over other apps while KOJO is enabled.",
                enabled = !overlayPermissionGranted,
                buttonText = if (overlayPermissionGranted) "Enabled" else "Enable",
                onEnable = onRequestOverlayPermission,
            )
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    status: String,
    description: String,
    enabled: Boolean,
    buttonText: String,
    onEnable: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(status, color = MaterialTheme.colorScheme.secondary)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onEnable, modifier = Modifier.fillMaxWidth(), enabled = enabled) {
                Text(buttonText)
            }
        }
    }
}
