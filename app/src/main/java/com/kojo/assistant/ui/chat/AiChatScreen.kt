package com.kojo.assistant.ui.chat

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kojo.assistant.ai.AiAssistantPreferences
import com.kojo.assistant.ai.AiConversationClient
import com.kojo.assistant.ai.AiConversationResult
import com.kojo.assistant.ai.AiProviderConfigStore
import com.kojo.assistant.ai.AiProviderMessage
import com.kojo.assistant.ai.KojoAiReply
import com.kojo.assistant.ai.KojoAiReplyParser
import com.kojo.assistant.ui.navigation.KojoBottomBar
import com.kojo.assistant.ui.navigation.KojoTab

@Composable
fun AiChatScreen(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { AiProviderConfigStore(context) }
    val messages = remember { mutableStateListOf<AiProviderMessage>() }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("Chat is separate from orb voice control. It won't activate your microphone or operate the phone.") }

    fun send() {
        val text = input.trim()
        if (text.isBlank() || busy) return
        if (!AiAssistantPreferences.isEnabled(context)) {
            notice = "Enable AI in Settings first."
            return
        }
        val config = store.active()
        if (config == null || !config.credentialAvailable || config.apiKey.isBlank()) {
            notice = "Add and activate your API connection in Settings → AI Providers."
            return
        }
        input = ""
        messages.add(AiProviderMessage("user", text))
        busy = true
        notice = "Thinking…"
        val history = messages.dropLast(1).toList()
        Thread {
            val result = AiConversationClient.reply(config, history, text)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                busy = false
                when (result) {
                    is AiConversationResult.Success -> {
                        when (val reply = KojoAiReplyParser.parse(result.text)) {
                            is KojoAiReply.Chat -> {
                                messages.add(AiProviderMessage("assistant", reply.text))
                                notice = " "
                            }
                            is KojoAiReply.Clarification -> {
                                messages.add(AiProviderMessage("assistant", reply.question))
                                notice = " "
                            }
                            is KojoAiReply.Actions -> {
                                messages.add(AiProviderMessage("assistant", "That request needs phone control. Use the KOJO orb to run phone actions."))
                                notice = "Phone actions are only available through the orb."
                            }
                            null -> notice = "The AI returned an unsupported reply. Try again."
                        }
                    }
                    is AiConversationResult.Failure -> notice = result.message
                }
            }
        }.start()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("AI Chat", style = MaterialTheme.typography.headlineMedium)
            Text("Text conversations only. Phone control stays with the orb.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(messages) { message ->
                    Surface(
                        color = if (message.role == "user") MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(if (message.role == "user") "You" else "KOJO", style = MaterialTheme.typography.labelSmall)
                            Text(message.content, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
            if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Message KOJO…") },
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                )
                Button(onClick = { send() }, enabled = !busy && input.isNotBlank()) { Text("Send") }
            }
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Text("AI provider settings")
            }
            KojoBottomBar(KojoTab.CHAT)
        }
    }
}
