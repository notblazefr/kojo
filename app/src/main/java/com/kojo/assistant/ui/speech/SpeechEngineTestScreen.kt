package com.kojo.assistant.ui.speech

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import org.json.JSONObject

private const val MODEL_NAME = "vosk-model-small-en-in-0.4"
private const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"

@Composable
fun SpeechEngineTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as Activity
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var status by remember { mutableStateOf("Choose an engine to begin.") }
    var transcript by remember { mutableStateOf("") }
    var nativeRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var voskModel by remember { mutableStateOf<Model?>(null) }
    var voskService by remember { mutableStateOf<SpeechService?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var modelReady by remember { mutableStateOf(File(context.filesDir, "speech-models/$MODEL_NAME/am/final.mdl").exists()) }
    var listening by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        status = if (granted) "Microphone permission granted. Tap an engine's Start button." else
            "Microphone permission denied. Speech tests are unavailable."
    }

    fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun requestMicrophoneIfNeeded(): Boolean {
        if (hasMicrophonePermission()) return true
        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        status = "Allow microphone access to run a speech test."
        return false
    }

    fun stopAll() {
        nativeRecognizer?.cancel()
        nativeRecognizer?.destroy()
        nativeRecognizer = null
        voskService?.stop()
        voskService?.shutdown()
        voskService = null
        listening = false
    }

    fun startAndroidRecognizer() {
        if (!requestMicrophoneIfNeeded()) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            status = "No Android speech recognition service is available on this device."
            return
        }
        stopAll()
        transcript = ""
        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            nativeRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    status = "Android SpeechRecognizer is listening."
                    listening = true
                }
                override fun onBeginningOfSpeech() { }
                override fun onRmsChanged(rmsdB: Float) { }
                override fun onBufferReceived(buffer: ByteArray?) { }
                override fun onEndOfSpeech() { status = "Processing Android speech…" }
                override fun onError(error: Int) {
                    listening = false
                    status = "Android recognizer error: $error"
                }
                override fun onResults(results: android.os.Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    transcript = text ?: "No transcript returned."
                    status = "Android SpeechRecognizer finished."
                    listening = false
                }
                override fun onPartialResults(partialResults: android.os.Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!text.isNullOrBlank()) transcript = text
                }
                override fun onEvent(eventType: Int, params: android.os.Bundle?) { }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            recognizer.startListening(intent)
            status = "Starting Android SpeechRecognizer…"
        } catch (error: Exception) {
            status = "Couldn't start Android recognition: ${error.message ?: "unknown error"}"
            listening = false
        }
    }

    fun downloadModel() {
        if (downloading || modelReady) return
        downloading = true
        status = "Downloading the 36 MB Indian English model. Keep KOJO open…"
        Thread {
            val base = File(context.filesDir, "speech-models")
            val target = File(base, MODEL_NAME)
            val temporary = File(base, "$MODEL_NAME.tmp")
            try {
                base.mkdirs()
                temporary.deleteRecursively()
                temporary.mkdirs()
                val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20000
                    readTimeout = 60000
                    instanceFollowRedirects = true
                }
                connection.connect()
                if (connection.responseCode !in 200..299) error("Download failed (HTTP ${connection.responseCode})")
                ZipInputStream(BufferedInputStream(connection.inputStream)).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val entryName = entry.name.removePrefix("$MODEL_NAME/")
                        if (entryName.isNotBlank()) {
                            val output = File(temporary, entryName)
                            val canonicalRoot = temporary.canonicalPath + File.separator
                            if (!output.canonicalPath.startsWith(canonicalRoot)) error("Invalid model archive path")
                            if (entry.isDirectory) output.mkdirs() else {
                                output.parentFile?.mkdirs()
                                FileOutputStream(output).use { out -> zip.copyTo(out) }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
                connection.disconnect()
                if (!File(temporary, "am/final.mdl").isFile) error("Downloaded archive is missing model files")
                target.deleteRecursively()
                if (!temporary.renameTo(target)) error("Couldn't install the downloaded model")
                mainHandler.post {
                    modelReady = true
                    downloading = false
                    status = "Indian English model downloaded and verified."
                }
            } catch (error: Exception) {
                temporary.deleteRecursively()
                mainHandler.post {
                    downloading = false
                    status = "Model download failed: ${error.message ?: "unknown error"}. Check Wi-Fi and retry."
                }
            }
        }.start()
    }

    fun startVosk() {
        if (!requestMicrophoneIfNeeded()) return
        val modelDirectory = File(context.filesDir, "speech-models/$MODEL_NAME")
        if (!File(modelDirectory, "am/final.mdl").isFile) {
            modelReady = false
            status = "Download the Indian English model before starting Vosk."
            return
        }
        stopAll()
        transcript = ""
        Thread {
            try {
                val model = voskModel ?: Model(modelDirectory.absolutePath).also { loaded ->
                    mainHandler.post { voskModel = loaded }
                }
                val recognizer = Recognizer(model, 16000.0f)
                val service = SpeechService(recognizer, 16000.0f)
                mainHandler.post {
                    voskService = service
                    listening = true
                    status = "Vosk is listening offline."
                }
                service.startListening(object : org.vosk.android.RecognitionListener {
                    override fun onPartialResult(hypothesis: String?) {
                        val text = runCatching { JSONObject(hypothesis ?: "{}").optString("partial") }.getOrDefault("")
                        if (text.isNotBlank()) mainHandler.post { transcript = text }
                    }
                    override fun onResult(hypothesis: String?) {
                        val text = runCatching { JSONObject(hypothesis ?: "{}").optString("text") }.getOrDefault("")
                        if (text.isNotBlank()) mainHandler.post { transcript = text }
                    }
                    override fun onFinalResult(hypothesis: String?) {
                        val text = runCatching { JSONObject(hypothesis ?: "{}").optString("text") }.getOrDefault("")
                        mainHandler.post {
                            if (text.isNotBlank()) transcript = text
                            listening = false
                            status = "Vosk finished."
                        }
                    }
                    override fun onError(exception: Exception?) {
                        mainHandler.post {
                            listening = false
                            status = "Vosk error: ${exception?.message ?: "unknown error"}"
                        }
                    }
                    override fun onTimeout() {
                        mainHandler.post {
                            listening = false
                            status = "Vosk listening timed out."
                        }
                    }
                })
            } catch (error: Exception) {
                mainHandler.post {
                    listening = false
                    status = "Couldn't start Vosk: ${error.message ?: "unknown error"}"
                }
            }
        }.start()
    }

    DisposableEffect(Unit) {
        onDispose {
            nativeRecognizer?.cancel()
            nativeRecognizer?.destroy()
            voskService?.stop()
            voskService?.shutdown()
            voskModel?.close()
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedButton(onClick = { stopAll(); onBack() }) { Text("Back") }
            Text("Speech engine evaluation", style = MaterialTheme.typography.headlineMedium)
            Text("Use the same phrases with both engines. KOJO will not execute commands in this test.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. Android SpeechRecognizer", style = MaterialTheme.typography.titleMedium)
                    Text("Uses the speech service configured on your phone. It may send audio to a remote service; availability and offline behaviour depend on the device/provider.")
                    Button(onClick = { startAndroidRecognizer() }, enabled = !downloading) { Text("Start Android test") }
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2. Vosk — Indian English (offline)", style = MaterialTheme.typography.titleMedium)
                    Text(if (modelReady) "Model installed on this phone." else "Model download: about 36 MB. Extra storage is needed while extracting.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { downloadModel() }, enabled = !modelReady && !downloading) {
                            Text(if (downloading) "Downloading…" else "Download model")
                        }
                        Button(onClick = { startVosk() }, enabled = modelReady && !downloading) { Text("Start Vosk") }
                    }
                }
            }
            if (listening) {
                OutlinedButton(onClick = { stopAll(); status = "Recognition stopped." }) { Text("Stop listening") }
            }
            Text("Status", style = MaterialTheme.typography.titleSmall)
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Recognized text", style = MaterialTheme.typography.titleSmall)
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(transcript.ifBlank { "Your recognized words will appear here." }, modifier = Modifier.padding(16.dp))
            }
            Text("Test in a quiet room first, then normal background noise. Compare correctness, delay, and whether recognition works with Wi-Fi switched off.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
