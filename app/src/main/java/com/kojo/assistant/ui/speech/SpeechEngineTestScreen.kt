package com.kojo.assistant.ui.speech

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.material3.LinearProgressIndicator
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
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.SpeechService
import java.io.File

@Composable
fun SpeechEngineTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    VoskModelDownloadManager.refresh(context)

    var status by remember { mutableStateOf("Choose an engine to begin.") }
    var modelStatus by remember { mutableStateOf(VoskModelDownloadManager.status) }
    var transcript by remember { mutableStateOf("") }
    var nativeRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var voskModel by remember { mutableStateOf<Model?>(null) }
    var voskService by remember { mutableStateOf<SpeechService?>(null) }
    var downloading by remember { mutableStateOf(VoskModelDownloadManager.isDownloading) }
    var modelReady by remember { mutableStateOf(VoskModelDownloadManager.isInstalled) }
    var downloadProgress by remember { mutableStateOf(VoskModelDownloadManager.progressPercent) }
    var downloadedBytes by remember { mutableStateOf(VoskModelDownloadManager.downloadedBytes) }
    var totalBytes by remember { mutableStateOf(VoskModelDownloadManager.totalBytes) }
    var listening by remember { mutableStateOf(false) }

    val onDeviceRecognitionAvailable = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }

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
            val recognizer = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && onDeviceRecognitionAvailable
            ) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
            nativeRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    status = if (onDeviceRecognitionAvailable) {
                        "Android on-device recognizer is listening. This test should work without internet."
                    } else {
                        "Android system recognizer is listening. On-device recognition is not available from this phone's speech service."
                    }
                    listening = true
                }
                override fun onBeginningOfSpeech() { }
                override fun onRmsChanged(rmsdB: Float) { }
                override fun onBufferReceived(buffer: ByteArray?) { }
                override fun onEndOfSpeech() { status = "Processing Android speech…" }
                override fun onError(error: Int) {
                    listening = false
                    status = when (error) {
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                            "Language unavailable (error 13): this speech service cannot provide en-IN right now. Its offline language pack may be missing. Use Vosk for offline testing."
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
                            "Language not supported (error 12): this speech service does not support en-IN."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Network error: the Android system recognizer could not complete the request. Check your connection or use Vosk offline."
                        else -> "Android recognizer error: $error"
                    }
                }
                override fun onResults(results: android.os.Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    transcript = text ?: "No transcript returned."
                    status = if (onDeviceRecognitionAvailable) {
                        "Android on-device recognition finished."
                    } else {
                        "Android system recognition finished (offline support unavailable)."
                    }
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
            status = if (onDeviceRecognitionAvailable) {
                "Starting Android on-device SpeechRecognizer…"
            } else {
                "Starting Android SpeechRecognizer… On-device recognition is not reported as available."
            }
        } catch (error: Exception) {
            status = "Couldn't start Android recognition: ${error.message ?: "unknown error"}"
            listening = false
        }
    }

    fun downloadModel() {
        VoskModelDownloadManager.start(context)
        downloading = VoskModelDownloadManager.isDownloading
        modelReady = VoskModelDownloadManager.isInstalled
        modelStatus = VoskModelDownloadManager.status
        downloadProgress = VoskModelDownloadManager.progressPercent
        downloadedBytes = VoskModelDownloadManager.downloadedBytes
        totalBytes = VoskModelDownloadManager.totalBytes
    }

    fun startVosk() {
        if (!requestMicrophoneIfNeeded()) return
        val modelDirectory = VoskModelDownloadManager.modelDirectory(context)
        if (!File(modelDirectory, "am/final.mdl").isFile) {
            VoskModelDownloadManager.refresh(context)
            modelReady = false
            modelStatus = VoskModelDownloadManager.status
            status = "Vosk model is not ready yet."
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
        val refreshDownloadState = object : Runnable {
            override fun run() {
                VoskModelDownloadManager.refresh(context)
                downloading = VoskModelDownloadManager.isDownloading
                modelReady = VoskModelDownloadManager.isInstalled
                modelStatus = VoskModelDownloadManager.status
                downloadProgress = VoskModelDownloadManager.progressPercent
                downloadedBytes = VoskModelDownloadManager.downloadedBytes
                totalBytes = VoskModelDownloadManager.totalBytes
                mainHandler.postDelayed(this, 500)
            }
        }
        mainHandler.post(refreshDownloadState)
        onDispose {
            mainHandler.removeCallbacks(refreshDownloadState)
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
                    Text(
                        if (onDeviceRecognitionAvailable) {
                            "On-device recognition is available. KOJO will explicitly use it for this test."
                        } else {
                            "On-device recognition is not available from the speech service on this phone. The normal system recognizer may need internet."
                        }
                    )
                    Button(onClick = { startAndroidRecognizer() }, enabled = !downloading) { Text("Start Android test") }
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2. Vosk — Indian English (offline)", style = MaterialTheme.typography.titleMedium)
                    Text(modelStatus)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { downloadModel() },
                            enabled = !modelReady && !downloading,
                        ) { Text(if (downloading) "Downloading…" else if (modelStatus.contains("interrupted") || modelStatus.contains("failed")) "Retry download" else "Download model") }
                        Button(onClick = { startVosk() }, enabled = modelReady && !downloading) { Text("Start Vosk") }
                    }
                    if (downloading) {
                        LinearProgressIndicator(
                            progress = { downloadProgress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val downloadedMb = downloadedBytes / (1024f * 1024f)
                        val totalMb = if (totalBytes > 0L) totalBytes / (1024f * 1024f) else 0f
                        Text(
                            if (totalBytes > 0L) {
                                "Downloaded $downloadedMb MB of $totalMb MB — $downloadProgress%"
                            } else {
                                "Downloaded $downloadedMb MB — calculating total size…"
                            }
                        )
                        Text("Download continues if you leave this screen, as long as KOJO remains running.")
                    }
                    if (modelReady) {
                        Text("Verified model files found in KOJO storage. You can reopen this screen later; the model stays installed.")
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
