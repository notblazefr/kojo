package com.kojo.assistant.ui.settings

import com.kojo.assistant.ui.v2.KOJO_V2
import com.kojo.assistant.ui.v2.V2Settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenPermissions: () -> Unit, kojoEnabled: Boolean, onToggleKojo: (Boolean) -> Unit) {
    if (KOJO_V2) { V2Settings(onBack, onOpenPermissions, kojoEnabled, onToggleKojo); return }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Settings will be added as their related features are implemented.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
