package com.kojo.assistant.ui.home

import com.kojo.assistant.ui.v2.KOJO_V2
import com.kojo.assistant.ui.v2.V2Home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(
    overlayPermissionGranted: Boolean,
    onOpenPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSpeechTest: () -> Unit,
    onOpenCommands: () -> Unit,
    onOpenOfflineCommands: () -> Unit,
    kojoEnabled: Boolean,
    onToggleKojo: (Boolean) -> Unit,
    historyRefreshToken: Int,
) {
    if (KOJO_V2) {
        V2Home(overlayPermissionGranted, onOpenPermissions, onOpenSettings,
            onOpenSpeechTest, onOpenCommands, onOpenOfflineCommands, kojoEnabled, onToggleKojo, historyRefreshToken)
        return
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text("KOJO", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Your assistant, getting ready.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("KOJO activation", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Keep the floating KOJO button ready over your apps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = kojoEnabled, onCheckedChange = onToggleKojo)
                    }
                    Text(
                        if (kojoEnabled) "KOJO Active" else "KOJO Disabled",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Floating button permission", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (overlayPermissionGranted) "Allowed" else "Not allowed",
                        color = if (overlayPermissionGranted) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(
                        onClick = onOpenPermissions,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Manage permissions")
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(onClick = onOpenCommands, modifier = Modifier.fillMaxWidth()) {
                Text("Try KOJO commands")
            }
            OutlinedButton(onClick = onOpenOfflineCommands, modifier = Modifier.fillMaxWidth()) {
                Text("Offline command guide")
            }
            OutlinedButton(onClick = onOpenSpeechTest, modifier = Modifier.fillMaxWidth()) {
                Text("Speech engine test")
            }
            Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Settings")
            }
            Spacer(Modifier.weight(1f))
            Text(
                "Foundation build • Features are being added in phases",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
