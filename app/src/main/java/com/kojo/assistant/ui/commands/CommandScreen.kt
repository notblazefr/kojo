package com.kojo.assistant.ui.commands

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kojo.assistant.SpeechEngineTestActivity
import com.kojo.core.command.CommandParseResult
import com.kojo.core.command.CommandParser
import com.kojo.core.command.KojoCommand
import com.kojo.core.model.CommandResult
import com.kojo.platform.commands.AndroidCommandExecutor
import com.kojo.assistant.ui.speech.VoskModelDownloadManager
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import java.io.File

@Composable
fun CommandScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    val executor = remember(context) { AndroidCommandExecutor(context) }

    var typedCommand by remember { mutableStateOf("") }
    var transcript by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Type a command or use offline voice input.") }
    var listening by remember { mutableStateOf(false) }
    var pendingCommand by remember { mutableStateOf<KojoCommand?>(null) }
    var pendingListen by remember { mutableStateOf(false) }
    var pendingCloseAfterPermission by remember { mutableStateOf(false) }
    var voskService by remember { mutableStateOf<SpeechService?>(null) }
    var voskModel by remember { mutableStateOf<Model?>(null) }
    var modelReady by remember { mutableStateOf(false) }
    var requestPermission: ((String) -> Unit)? = null

    fun refreshModelState() {
        VoskModelDownloadManager.refresh(context)
        modelReady = VoskModelDownloadManager.isInstalled &&
            File(VoskModelDownloadManager.modelDirectory(context), "am/final.mdl").isFile
    }

    LaunchedEffect(Unit) { refreshModelState() }

    fun execute(command: KojoCommand, closeOnSuccess: Boolean = false) {
        when (val result = executor.execute(command)) {
            CommandResult.Success -> {
                status = "Command completed."
                if (closeOnSuccess) onBack()
            }
            is CommandResult.NeedsClarification -> status = result.prompt
            is CommandResult.Unsupported -> status = result.reason
            is CommandResult.Failure -> status = result.message
            is CommandResult.PermissionRequired -> {
                pendingCommand = command
                pendingCloseAfterPermission = closeOnSuccess
                status = result.explanation
                requestPermission?.invoke(result.permission)
            }
        }
    }

    fun handleText(text: String, closeOnSuccess: Boolean = false) {
        transcript = text
        when (val parsed = CommandParser.parse(text)) {
            is CommandParseResult.Parsed -> execute(parsed.command, closeOnSuccess)
            is CommandParseResult.Unclear -> status = parsed.message
            CommandParseResult.Unsupported -> status = "I don't recognize that command yet."
        }
    }

    fun stopVoice() {
        voskService?.stop()
        voskService?.shutdown()
        voskService = null
        listening = false
    }

    fun startVoice() {
        refreshModelState()
        if (!modelReady) {
            status = "Download the Vosk Indian English model first."
            context.startActivity(Intent(context, SpeechEngineTestActivity::class.java))
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingListen = true
            requestPermission?.invoke(Manifest.permission.RECORD_AUDIO)
            status = "Allow microphone access to use offline voice commands."
            return
        }
        stopVoice()
        transcript = ""
        status = "Loading offline speech recognition…"
        Thread {
            try {
                val model = Model(VoskModelDownloadManager.modelDirectory(context).absolutePath)
                val recognizer = Recognizer(model, 16000.0f)
                val service = SpeechService(recognizer, 16000.0f)
                handler.post {
                    voskModel?.close()
                    voskModel = model
                    voskService = service
                    listening = true
                    status = "Listening offline. Say one command."
                }
                service.startListening(object : org.vosk.android.RecognitionListener {
                    override fun onPartialResult(hypothesis: String?) {
                        val value = runCatching { JSONObject(hypothesis ?: "{}").optString("partial") }.getOrDefault("")
                        if (value.isNotBlank()) handler.post { transcript = value }
                    }
                    override fun onResult(hypothesis: String?) {
                        val value = runCatching { JSONObject(hypothesis ?: "{}").optString("text") }.getOrDefault("")
                        if (value.isNotBlank()) handler.post { transcript = value }
                    }
                    override fun onFinalResult(hypothesis: String?) {
                        val value = runCatching { JSONObject(hypothesis ?: "{}").optString("text") }.getOrDefault("")
                        handler.post {
                            listening = false
                            if (value.isNotBlank()) handleText(value) else status = "I couldn't understand that. Try again."
                            voskService = null
                            service.shutdown()
                        }
                    }
                    override fun onError(exception: Exception?) {
                        handler.post {
                            listening = false
                            status = "Voice recognition failed: ${exception?.message ?: "unknown error"}"
                            voskService = null
                            service.shutdown()
                        }
                    }
                    override fun onTimeout() {
                        handler.post {
                            listening = false
                            status = "I didn't hear a command. Tap Listen and try again."
                            voskService = null
                            service.shutdown()
                        }
                    }
                })
            } catch (error: Exception) {
                handler.post {
                    listening = false
                    status = "Couldn't start offline voice: ${error.message ?: "unknown error"}"
                }
            }
        }.start()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val command = pendingCommand
        pendingCommand = null
        val shouldListen = pendingListen
        pendingListen = false
        val closeOnSuccess = pendingCloseAfterPermission
        pendingCloseAfterPermission = false
        if (!granted) {
            status = "Permission denied. That feature can't run without it."
        } else if (command != null) {
            execute(command, closeOnSuccess)
        } else if (shouldListen) {
            startVoice()
        }
    }

    requestPermission = { permission -> permissionLauncher.launch(permission) }

    DisposableEffect(Unit) {
        onDispose {
            voskService?.stop()
            voskService?.shutdown()
            voskModel?.close()
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedButton(onClick = { stopVoice(); onBack() }) { Text("Back") }
            Text("KOJO commands", style = MaterialTheme.typography.headlineMedium)
            Text("Voice commands work offline after the Vosk model is installed; typed commands don't need it.", color = MaterialTheme.colorScheme.onSurfaceVariant)

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Voice command", style = MaterialTheme.typography.titleMedium)
                    Text(if (modelReady) "Offline model ready" else "Offline model not installed")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { if (listening) stopVoice() else startVoice() }) {
                            Text(if (listening) "Stop listening" else "Listen")
                        }
                        if (!modelReady) {
                            OutlinedButton(onClick = {
                                context.startActivity(Intent(context, SpeechEngineTestActivity::class.java))
                            }) { Text("Set up voice") }
                        }
                    }
                    Text("Recognized speech", style = MaterialTheme.typography.labelLarge)
                    Text(transcript.ifBlank { "Your words will appear here." }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Type a command", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = typedCommand,
                        onValueChange = { typedCommand = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Example: Open YouTube") },
                        singleLine = true
                    )
                    Button(
                        onClick = { handleText(typedCommand.trim(), closeOnSuccess = true) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = typedCommand.isNotBlank()
                    ) { Text("Run command") }
                }
            }

            Text("Status", style = MaterialTheme.typography.titleSmall)
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text("Try: Open YouTube • Call [contact] • Increase media volume • Turn on flashlight • Set an alarm for 7 AM",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
