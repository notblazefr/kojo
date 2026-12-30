package com.kojo.assistant.ui.commands

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.kojo.core.command.OfflineCommandCatalog

@Composable
fun OfflineCommandsScreen(onBack: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var copiedPhrase by remember { mutableStateOf<String?>(null) }

    val categories = OfflineCommandCatalog.categories
    val categoryNames = listOf("All") + categories.map { it.title }
    val filteredCategories = categories
        .filter { selectedCategory == "All" || it.title == selectedCategory }
        .mapNotNull { category ->
            val commands = category.commands.mapNotNull { command ->
                val matches = query.isBlank() ||
                    category.title.contains(query, ignoreCase = true) ||
                    command.title.contains(query, ignoreCase = true) ||
                    command.description.contains(query, ignoreCase = true) ||
                    command.variants.any { it.contains(query, ignoreCase = true) }
                if (matches) command else null
            }
            if (commands.isNotEmpty()) category.copy(commands = commands) else null
        }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text("Offline commands", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Browse phrases KOJO can understand without an AI connection. Tap any example to copy it.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; copiedPhrase = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search commands") },
                singleLine = true,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                categoryNames.forEach { name ->
                    FilterChip(
                        selected = selectedCategory == name,
                        onClick = { selectedCategory = name },
                        label = { Text(name) },
                    )
                }
            }
            if (filteredCategories.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No matching commands. Try a different search.",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            filteredCategories.forEach { category ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(category.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            category.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        category.commands.forEach { command ->
                            Spacer(Modifier.width(1.dp))
                            Text(command.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                command.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            command.variants.forEach { phrase ->
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(phrase))
                                        copiedPhrase = phrase
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(phrase)
                                }
                            }
                            command.note?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }
                }
            }
            copiedPhrase?.let {
                Text(
                    "Copied: $it",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Text(
                "These examples use KOJO's current offline command parser. Some commands need permissions or an installed app/contact.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
