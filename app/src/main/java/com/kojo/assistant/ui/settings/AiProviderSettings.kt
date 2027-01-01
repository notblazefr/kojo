package com.kojo.assistant.ui.settings

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kojo.assistant.ai.AiProviderConfig
import com.kojo.assistant.ai.AiProviderConfigStore
import com.kojo.assistant.ai.AiProviderConnectionTester

@Composable
fun AiProviderSettings() {
    val context = LocalContext.current
    val store = remember(context) { AiProviderConfigStore(context) }
    var connections by remember { mutableStateOf(store.list()) }
    var activeId by remember { mutableStateOf(store.active()?.id) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var displayName by remember { mutableStateOf("") }
    var providerPreset by remember { mutableStateOf("Custom OpenAI-compatible") }
    var baseUrl by remember { mutableStateOf("") }
    var endpointPath by remember { mutableStateOf(AiProviderConfigStore.DEFAULT_ENDPOINT) }
    var modelId by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }

    fun refresh() {
        connections = store.list()
        activeId = store.active()?.id
    }
    fun clearEditor() {
        editingId = null
        displayName = ""
        providerPreset = "Custom OpenAI-compatible"
        baseUrl = ""
        endpointPath = AiProviderConfigStore.DEFAULT_ENDPOINT
        modelId = ""
        apiKey = ""
        status = ""
    }
    fun edit(config: AiProviderConfig) {
        editingId = config.id
        displayName = config.displayName
        providerPreset = config.providerPreset
        baseUrl = config.baseUrl
        endpointPath = config.endpointPath
        modelId = config.modelId
        apiKey = config.apiKey
        status = if (config.credentialAvailable) "" else
            "This API key cannot be decrypted on this install. Enter a replacement key before saving."
    }
    fun currentConfig() = AiProviderConfig(
        id = editingId.orEmpty(),
        displayName = displayName,
        providerPreset = providerPreset,
        baseUrl = baseUrl,
        endpointPath = endpointPath,
        modelId = modelId,
        apiKey = apiKey,
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            "KOJO does not provide AI models, API keys, credits, or subscriptions. Add your own provider connection; provider billing and quotas apply.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "This first adapter supports OpenAI-compatible chat-completions endpoints. Provider presets are labels only; enter the exact URL, endpoint path, model ID, and key from your provider. KOJO will not silently switch models or providers.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "API keys are encrypted on this device and excluded from Android cloud backup and device transfer. A compromised or rooted device can still expose credentials.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (editingId == null) {
            Button(onClick = { clearEditor(); editingId = "" }, modifier = Modifier.fillMaxWidth()) {
                Text("Add API connection")
            }
            if (connections.isEmpty()) {
                Text("No API connections saved.")
            }
            connections.forEach { config ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(config.displayName, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (activeId == config.id) Text("Active", color = MaterialTheme.colorScheme.primary)
                        }
                        Text("${config.providerPreset} · ${config.modelId}", style = MaterialTheme.typography.bodySmall)
                        Text(config.baseUrl, style = MaterialTheme.typography.bodySmall)
                        if (!config.credentialAvailable) {
                            Text("API key needs to be entered again.", color = MaterialTheme.colorScheme.error)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (activeId != config.id) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching { store.activate(config.id) }
                                            .onSuccess { refresh(); status = "Active connection updated." }
                                            .onFailure { status = it.message ?: "Could not activate connection." }
                                    },
                                ) { Text("Activate") }
                            }
                            TextButton(onClick = { edit(config) }) { Text("Edit") }
                            TextButton(onClick = {
                                store.delete(config.id)
                                refresh()
                                status = "Connection deleted."
                            }) { Text("Delete") }
                        }
                    }
                }
            }
        } else {
            Text(if (editingId.isNullOrEmpty()) "Add connection" else "Edit connection",
                style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(displayName, { displayName = it }, label = { Text("Connection name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(providerPreset, { providerPreset = it }, label = { Text("Provider / preset name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Text("Examples: OpenRouter, NVIDIA NIM, Groq, Mistral, or Custom. The preset does not supply an API key or URL.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text("HTTPS API base URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(endpointPath, { endpointPath = it }, label = { Text("Endpoint path") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(modelId, { modelId = it }, label = { Text("Exact model ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(
                apiKey, { apiKey = it }, label = { Text("API key") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
            )
            Text("API keys are encrypted with Android Keystore-backed AES-GCM storage. Keys are not included in logs. Connection tests send a short request and may consume provider quota.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val config = currentConfig()
                        val validation = AiProviderConfigStore.validate(config)
                        if (validation != null) {
                            status = validation
                        } else {
                            runCatching { store.save(config) }
                                .onSuccess { refresh(); clearEditor(); status = "Connection saved. Activate it when ready." }
                                .onFailure { status = "Could not save connection. Check the API key and try again." }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Save") }
                OutlinedButton(onClick = clearEditor, modifier = Modifier.weight(1f)) { Text("Cancel") }
            }
            OutlinedButton(
                onClick = {
                    val config = currentConfig()
                    val validation = AiProviderConfigStore.validate(config)
                    if (validation != null) {
                        status = validation
                    } else {
                        testing = true
                        status = "Testing connection…"
                        Thread {
                            val result = AiProviderConnectionTester.test(config)
                            Handler(Looper.getMainLooper()).post {
                                testing = false
                                status = result
                            }
                        }.start()
                    }
                },
                enabled = !testing,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (testing) "Testing…" else "Test connection") }
        }
        if (status.isNotBlank()) {
            Text(
                status,
                color = if (status.contains("failed", true) || status.contains("invalid", true) ||
                    status.contains("could not", true) || status.contains("needs to be entered", true)
                ) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
