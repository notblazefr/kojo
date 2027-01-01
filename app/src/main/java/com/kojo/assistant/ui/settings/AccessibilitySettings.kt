package com.kojo.assistant.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kojo.assistant.accessibility.KojoAccessibilityService

private fun isKojoAccessibilityEnabled(context: Context): Boolean {
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false
    val expected = ComponentName(context, KojoAccessibilityService::class.java)
    return enabledServices.split(':').any {
        ComponentName.unflattenFromString(it) == expected
    }
}

@Composable
fun AccessibilitySettings() {
    val context = LocalContext.current
    var enabled by remember {
        mutableStateOf(isKojoAccessibilityEnabled(context))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Optional phone control",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            "Connect your own API in Settings → AI Providers first. KOJO never supplies AI credits or an API key.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            if (enabled) "Accessibility is enabled. You can turn it off any time in Android Settings."
            else "Accessibility is currently off. KOJO's normal voice commands and API chat do not require it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Android Accessibility access can read on-screen interface content and perform gestures. Only enable it if you want KOJO's optional phone-control features. In this setup stage, KOJO does not inspect, store, or upload screen content and does not perform UI actions.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (enabled) "Manage in Android Settings" else "Enable optional Accessibility")
        }
        TextButton(onClick = { enabled = isKojoAccessibilityEnabled(context) }) {
            Text("Refresh permission status")
        }
        Text(
            "After enabling the service, return to KOJO. You can disable it from the same Android Settings page whenever you want.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
