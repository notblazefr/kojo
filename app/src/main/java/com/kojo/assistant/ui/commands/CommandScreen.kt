package com.kojo.assistant.ui.commands

import androidx.compose.runtime.rememberUpdatedState
import com.kojo.assistant.ui.v2.KOJO_V2
import com.kojo.assistant.ui.v2.V2Command

import android.Manifest
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.kojo.assistant.ai.AiAssistantPreferences
import com.kojo.assistant.ai.AiConversationClient
import com.kojo.assistant.ai.AiConversationResult
import com.kojo.assistant.ai.AiProviderConfigStore
import com.kojo.assistant.ai.AiProviderMessage
import com.kojo.assistant.ai.KojoAiReply
import com.kojo.assistant.ai.KojoAiReplyParser
import com.kojo.assistant.ai.KojoAiAction
import com.kojo.assistant.accessibility.KojoAccessibilityService
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kojo.assistant.SpeechEngineTestActivity
import com.kojo.assistant.ui.activity.CommandHistory
import com.kojo.assistant.service.KojoOverlayService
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
import com.kojo.voice.KojoVoiceEngine
import com.kojo.voice.VoicePlaybackState
import com.kojo.voice.VoicePreferences

class HomeAssistant(
    val listening: Boolean,
    val transcript: String,
    val status: String,
    val send: (String) -> Unit,
    val startVoice: () -> Unit,
    val endVoice: () -> Unit,
    val speechState: VoicePlaybackState,
    val hasSpokenResponse: Boolean,
    val replayResponse: () -> Unit,
    val pauseResumeSpeech: () -> Unit,
    val stopSpeech: () -> Unit,
    val autoSpeakEnabled: Boolean,
    val toggleAutoSpeak: () -> Unit,
)

@Composable
fun CommandScreen(
    onBack: () -> Unit,
    autoStartVoice: Boolean = false,
    overlaySession: Boolean = false,
    headless: Boolean = false,
    sessionId: Long = 0L,
    // When set, this screen's logic drives the given UI (used by Home) instead of its own.
    home: (@Composable (HomeAssistant) -> Unit)? = null,
) {
    val context = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    val executor = remember(context) { AndroidCommandExecutor(context) }
    val aiProviderStore = remember(context) { AiProviderConfigStore(context) }
    val aiConversation = remember { mutableStateListOf<AiProviderMessage>() }
    var aiRequestInFlight by remember { mutableStateOf(false) }
    val pendingAiCommands = remember { java.util.ArrayDeque<String>() }
    val voicePreferences = remember(context) {
        context.getSharedPreferences(com.kojo.assistant.ui.theme.KojoAppearance.PREFS, android.content.Context.MODE_PRIVATE)
    }
    val voiceEngine = remember(context) { KojoVoiceEngine(context) }
    var speechState by remember { mutableStateOf(VoicePlaybackState.IDLE) }
    var lastSpokenResponse by remember { mutableStateOf("") }
    var autoSpeakEnabled by remember {
        mutableStateOf(voicePreferences.getBoolean(VoicePreferences.KEY_AUTO_SPEAK, true))
    }
    DisposableEffect(voiceEngine) { onDispose { voiceEngine.close() } }

    var typedCommand by remember { mutableStateOf("") }
    var transcript by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Type a command or use offline voice input.") }
    var displayedStatus by remember { mutableStateOf("Type a command or use offline voice input.") }
    var homeSubmissionPending by remember { mutableStateOf(false) }
    var afterSpeechCompletion by remember { mutableStateOf<(() -> Unit)?>(null) }
    var listening by remember { mutableStateOf(false) }
    var continuousListening by remember { mutableStateOf(false) }
    var pendingCommand by remember { mutableStateOf<KojoCommand?>(null) }
    var pendingListen by remember { mutableStateOf(false) }
    var pendingCloseAfterPermission by remember { mutableStateOf(false) }
    var voskService by remember { mutableStateOf<SpeechService?>(null) }
    var androidRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var pendingEngine by remember { mutableStateOf("vosk") }
    var voskModel by remember { mutableStateOf<Model?>(null) }
    var modelReady by remember { mutableStateOf(false) }
    var requestPermission: ((String) -> Unit)? = null
    val followUpStop = remember { arrayOfNulls<Runnable>(1) }
    val launchAckTimeout = remember { arrayOfNulls<Runnable>(1) }

    fun scheduleFollowUp(restart: () -> Unit) {
        followUpStop[0]?.let(handler::removeCallbacks)
        val next = Runnable {
            followUpStop[0] = null
            if (continuousListening) restart()
        }
        followUpStop[0] = next
        handler.postDelayed(next, 450L)
    }

    fun refreshModelState() {
        VoskModelDownloadManager.refresh(context)
        modelReady = VoskModelDownloadManager.isInstalled &&
            File(VoskModelDownloadManager.modelDirectory(context), "am/final.mdl").isFile
    }

    LaunchedEffect(Unit) { refreshModelState() }

    // Keep complete responses serialized. Island/status updates are held while a
    // response is being read, then the next response starts after a short breath.
    val pendingSpeechResponses = remember { java.util.ArrayDeque<String>() }
    var speechSequenceActive by remember { mutableStateOf(false) }
    var activeSpeechText by remember { mutableStateOf("") }
    val speechAdvance = remember { arrayOfNulls<Runnable>(1) }
    DisposableEffect(voiceEngine) {
        onDispose {
            speechAdvance[0]?.let(handler::removeCallbacks)
            pendingSpeechResponses.clear()
            voiceEngine.close()
        }
    }

    fun startNextResponse() {
        if (speechSequenceActive) return
        val nextText = pendingSpeechResponses.pollFirst() ?: return
        val settings = VoicePreferences.read(voicePreferences)
        if (!settings.enabled) {
            startNextResponse()
            return
        }
        speechSequenceActive = true
        activeSpeechText = nextText
        if (overlaySession) {
            context.startService(Intent(context, KojoOverlayService::class.java).apply {
                action = KojoOverlayService.ACTION_STATUS
                putExtra(KojoOverlayService.EXTRA_STATUS, "Processing speech…")
                putExtra(KojoOverlayService.EXTRA_SESSION_ID, sessionId)
                putExtra(KojoOverlayService.EXTRA_BRIEF, nextText.take(150))
            })
        }
        voiceEngine.speak(
            text = nextText,
            settings = settings,
            onState = { next ->
                handler.post {
                    speechState = next
                    if (next == VoicePlaybackState.ERROR) {
                        val detail = voiceEngine.lastError ?: "Piper speech synthesis failed."
                        status = "Piper voice error: $detail"
                        displayedStatus = status
                    }
                    if (next == VoicePlaybackState.IDLE || next == VoicePlaybackState.ERROR) {
                        if (pendingSpeechResponses.isNotEmpty()) {
                            // Keep the current Island content locked during the pause.
                            val advance = Runnable {
                                speechAdvance[0] = null
                                speechSequenceActive = false
                                startNextResponse()
                            }
                            speechAdvance[0] = advance
                            handler.postDelayed(advance, 500L)
                        } else {
                            speechSequenceActive = false
                            activeSpeechText = ""
                            val completed = afterSpeechCompletion
                            afterSpeechCompletion = null
                            completed?.invoke()
                        }
                    }
                    if (overlaySession && next != VoicePlaybackState.IDLE) {
                        val overlayText = when (next) {
                            VoicePlaybackState.SPEAKING -> "Speaking…"
                            VoicePlaybackState.PAUSED -> "Speech paused"
                            VoicePlaybackState.PROCESSING -> "Processing speech…"
                            VoicePlaybackState.ERROR -> "Voice output unavailable."
                            VoicePlaybackState.IDLE -> return@post
                        }
                        context.startService(Intent(context, KojoOverlayService::class.java).apply {
                            action = KojoOverlayService.ACTION_STATUS
                            putExtra(KojoOverlayService.EXTRA_STATUS, overlayText)
                            putExtra(KojoOverlayService.EXTRA_SESSION_ID, sessionId)
                            putExtra(
                                KojoOverlayService.EXTRA_BRIEF,
                                if (next == VoicePlaybackState.ERROR) (voiceEngine.lastError ?: "Piper speech synthesis failed.").take(150)
                                else activeSpeechText.take(150),
                            )
                        })
                    }
                }
            },
            replaceQueue = true,
        )
    }

    fun playResponse(text: String, onComplete: (() -> Unit)? = null) {
        val settings = VoicePreferences.read(voicePreferences)
        if (!settings.enabled || text.isBlank()) {
            onComplete?.invoke()
            return
        }
        if (onComplete != null) afterSpeechCompletion = onComplete
        lastSpokenResponse = text
        pendingSpeechResponses.addLast(text)
        startNextResponse()
    }

    fun replayResponse() {
        if (lastSpokenResponse.isNotBlank()) playResponse(lastSpokenResponse)
    }

    fun stopSpeech() {
        speechAdvance[0]?.let(handler::removeCallbacks)
        speechAdvance[0] = null
        launchAckTimeout[0]?.let(handler::removeCallbacks)
        launchAckTimeout[0] = null
        pendingSpeechResponses.clear()
        afterSpeechCompletion = null
        speechSequenceActive = false
        activeSpeechText = ""
        voiceEngine.stop()
        speechState = VoicePlaybackState.IDLE
    }

    fun pauseResumeSpeech() {
        if (speechState == VoicePlaybackState.PAUSED) voiceEngine.resume()
        else if (speechState == VoicePlaybackState.SPEAKING) voiceEngine.pause()
    }

    fun executeCommand(
        command: KojoCommand,
        closeOnSuccess: Boolean,
        openingApp: KojoCommand.OpenApp?,
    ) {
        when (val result = executor.execute(command)) {
            CommandResult.Success -> {
                CommandHistory.record(context, transcript.ifBlank { command.toString() }, "Completed")
                // Keep the specific launch acknowledgement; a generic completion message
                // would immediately interrupt it and produce unrelated duplicate speech.
                if (openingApp == null) status = "Command completed."
                if (closeOnSuccess) onBack()
            }
            is CommandResult.NeedsClarification -> {
                CommandHistory.record(context, transcript.ifBlank { command.toString() }, "Needs clarification")
                status = result.prompt
            }
            is CommandResult.Unsupported -> {
                CommandHistory.record(context, transcript.ifBlank { command.toString() }, "Unsupported")
                status = result.reason
            }
            is CommandResult.Failure -> {
                CommandHistory.record(context, transcript.ifBlank { command.toString() }, "Failed: ${result.message}")
                status = result.message
            }
            is CommandResult.PermissionRequired -> {
                pendingCommand = command
                pendingCloseAfterPermission = closeOnSuccess
                status = result.explanation
                requestPermission?.invoke(result.permission)
            }
        }
    }


    fun execute(command: KojoCommand, closeOnSuccess: Boolean = false) {
        val openingApp = command as? KojoCommand.OpenApp
        if (openingApp != null) {
            val acknowledgement = "Opening ${openingApp.appName}"
            status = acknowledgement
            displayedStatus = acknowledgement
            val voiceSettings = VoicePreferences.read(voicePreferences)
            if (voiceSettings.enabled && voiceSettings.autoSpeak) {
                stopSpeech()
                val launchAfterAck = {
                    launchAckTimeout[0]?.let(handler::removeCallbacks)
                    launchAckTimeout[0] = null
                    afterSpeechCompletion = null
                    executeCommand(command, closeOnSuccess, openingApp)
                }
                playResponse(acknowledgement, launchAfterAck)
                // Never leave an app launch stuck if a device's TTS service hangs
                // during initialization or never reports completion.
                launchAckTimeout[0] = Runnable {
                    launchAckTimeout[0] = null
                    if (afterSpeechCompletion != null) {
                        stopSpeech()
                        executeCommand(command, closeOnSuccess, openingApp)
                    }
                }.also { handler.postDelayed(it, 2_500L) }
                return
            }
        }
        executeCommand(command, closeOnSuccess, openingApp)
    }

    LaunchedEffect(status) {
        val response = status.substringBefore(" Listening for a follow-up").trim()
        val transient = response.isBlank() || listOf(
            "Type a command", "Listening", "Android microphone", "Processing", "Starting", "Loading",
            "Speaking", "Speech paused", "Ready for your next", "Allow microphone",
            "Download the Vosk", "I didn't hear a command", "Didn't catch", "Next command queued", "Opening",
        ).any { response.startsWith(it, ignoreCase = true) }
        val settings = VoicePreferences.read(voicePreferences)
        autoSpeakEnabled = settings.autoSpeak
        if (continuousListening && !transient &&
            !status.contains(" Listening for a follow-up")
        ) {
            status = "$response Listening for a follow-up…"
        }
        if (response.startsWith("Processing", ignoreCase = true)) {
            lastSpokenResponse = ""
            if (!speechSequenceActive) displayedStatus = status
        } else if (!transient && response != lastSpokenResponse) {
            lastSpokenResponse = response
            if (settings.enabled && settings.autoSpeak) playResponse(response)
            else if (!speechSequenceActive) displayedStatus = status
        } else if (!speechSequenceActive) {
            displayedStatus = status
        }
    }

    LaunchedEffect(speechSequenceActive) {
        if (!speechSequenceActive) displayedStatus = status
    }

    fun askAi(text: String) {
        if (!AiAssistantPreferences.isEnabled(context)) {
            status = "I don't recognize that command yet. Enable AI in Settings to chat with your API."
            return
        }
        val config = aiProviderStore.active()
        if (config == null || !config.credentialAvailable || config.apiKey.isBlank()) {
            status = "Add and activate an API connection in Settings → AI Providers."
            return
        }
        if (aiRequestInFlight) {
            if (pendingAiCommands.size < 5) {
                pendingAiCommands.addLast(text)
                status = "Next command queued…"
            } else {
                status = "KOJO's command queue is full. Please wait for the current task."
            }
            return
        }
        aiRequestInFlight = true
        status = "Processing AI request…"
        displayedStatus = status
        val history = aiConversation.toList()
        Thread {
            val result = AiConversationClient.reply(config, history, text)
            handler.post {
                aiRequestInFlight = false
                when (result) {
                    is AiConversationResult.Success -> {
                        when (val reply = KojoAiReplyParser.parse(result.text)) {
                            is KojoAiReply.Chat -> {
                                aiConversation.add(AiProviderMessage("user", text.take(700)))
                                aiConversation.add(AiProviderMessage("assistant", reply.text.take(700)))
                                while (aiConversation.size > 8) aiConversation.removeAt(0)
                                CommandHistory.record(context, "AI conversation", "Answered")
                                status = reply.text
                            }
                            is KojoAiReply.Clarification -> status = reply.question
                            is KojoAiReply.Actions -> {
                                if (!KojoAccessibilityService.isEnabledInProcess()) {
                                    status = "Enable KOJO phone control in Android Accessibility settings, then try again."
                                } else {
                                    val outcomes = mutableListOf<Boolean>()
                                    for (action in reply.steps) {
                                        val outcome = when (action) {
                                            KojoAiAction.Back -> KojoAccessibilityService.performKojoAction("back")
                                            KojoAiAction.Home -> KojoAccessibilityService.performKojoAction("home")
                                            KojoAiAction.ScrollUp -> KojoAccessibilityService.performKojoAction("scroll_up")
                                            KojoAiAction.ScrollDown -> KojoAccessibilityService.performKojoAction("scroll_down")
                                            is KojoAiAction.TypeText -> KojoAccessibilityService.performKojoAction("type_text", action.text)
                                        }
                                        outcomes.add(outcome)
                                        if (!outcome) break
                                    }
                                    status = if (outcomes.size == reply.steps.size && outcomes.all { it }) "Android accepted the requested action sequence." else
                                        "KOJO couldn't complete every action. Make sure the right text field is focused and Accessibility is enabled."
                                    CommandHistory.record(context, "AI phone action", if (outcomes.size == reply.steps.size && outcomes.all { it }) "Accepted by Android" else "Partially accepted")
                                }
                            }
                            null -> status = "The AI returned an unsupported action format. Try rephrasing your request."
                        }
                    }
                    is AiConversationResult.Failure -> status = result.message
                }
                if (pendingAiCommands.isNotEmpty()) {
                    val nextCommand = pendingAiCommands.removeFirst()
                    handler.post { askAi(nextCommand) }
                }
            }
        }.start()
    }

    fun handleText(text: String, closeOnSuccess: Boolean = false) {
        transcript = text
        when (val parsed = CommandParser.parse(text)) {
            is CommandParseResult.Parsed -> execute(parsed.command, closeOnSuccess)
            is CommandParseResult.Unclear -> {
                CommandHistory.record(context, text, "Not understood locally")
                if (AiAssistantPreferences.isEnabled(context)) askAi(text) else status = parsed.message
            }
            CommandParseResult.Unsupported -> askAi(text)
        }
    }

    fun stopVoice(clearSession: Boolean = true) {
        if (clearSession) continuousListening = false
        followUpStop[0]?.let(handler::removeCallbacks)
        followUpStop[0] = null
        voskService?.stop()
        voskService?.shutdown()
        voskService = null
        androidRecognizer?.cancel()
        androidRecognizer?.destroy()
        androidRecognizer = null
        listening = false
    }

    fun startAndroidVoice(preserveTranscript: Boolean = false) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            continuousListening = false
            status = "Android speech recognition isn't available on this device."
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingListen = true
            pendingEngine = "android"
            requestPermission?.invoke(Manifest.permission.RECORD_AUDIO)
            status = "Allow microphone access to use Android voice recognition."
            return
        }
        if (!preserveTranscript) continuousListening = true
        stopVoice(clearSession = false)
        if (!preserveTranscript) transcript = ""
        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            androidRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    listening = true
                    status = "Listening..."
                }
                override fun onBeginningOfSpeech() {
                    followUpStop[0]?.let(handler::removeCallbacks)
                    followUpStop[0] = null
                }
                override fun onRmsChanged(rmsdB: Float) { }
                override fun onBufferReceived(buffer: ByteArray?) { }
                override fun onEndOfSpeech() { status = "Processing Android speech…" }
                override fun onError(error: Int) {
                    listening = false
                    androidRecognizer?.destroy()
                    androidRecognizer = null
                    if (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        status = "Didn't catch that. Listening again…"
                        if (continuousListening) scheduleFollowUp { startAndroidVoice(preserveTranscript = true) }
                    } else {
                        continuousListening = false
                        status = when (error) {
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Android speech service needs a working internet connection. Try Vosk for offline commands."
                            else -> "Android speech recognition failed (error $error). You can try Vosk offline."
                        }
                    }
                }
                override fun onResults(results: android.os.Bundle?) {
                    val value = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    listening = false
                    if (value.isNotBlank()) {
                        handleText(value)
                    } else {
                        status = "I couldn't understand that. Try again."
                    }
                    val receivedCommand = value.isNotBlank()
                    androidRecognizer?.destroy()
                    androidRecognizer = null
                    if (continuousListening) {
                        if (receivedCommand) status = "$status Listening for a follow-up…"
                        else status = "Didn't catch that. Listening again…"
                        scheduleFollowUp { startAndroidVoice(preserveTranscript = true) }
                    }
                }
                override fun onPartialResults(partialResults: android.os.Bundle?) {
                    val value = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!value.isNullOrBlank()) transcript = value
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
            status = "Starting Android microphone…"
        } catch (error: Exception) {
            listening = false
            status = "Couldn't start Android speech: ${error.message ?: "unknown error"}"
            androidRecognizer?.destroy()
            androidRecognizer = null
        }
    }

    fun toggleVoice() {
        val sessionActive = listening ||
            status.contains("starting", ignoreCase = true) ||
            status.contains("processing", ignoreCase = true) ||
            status.contains("loading", ignoreCase = true) ||
            status.contains("follow-up", ignoreCase = true)
        if (sessionActive || continuousListening) {
            stopVoice()
            status = "Listening stopped."
        } else {
            continuousListening = true
            startAndroidVoice()
        }
    }

    fun startVoice(preserveTranscript: Boolean = false) {
        refreshModelState()
        if (!modelReady) {
            status = "Download the Vosk Indian English model first."
            context.startActivity(Intent(context, SpeechEngineTestActivity::class.java))
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingListen = true
            pendingEngine = "vosk"
            requestPermission?.invoke(Manifest.permission.RECORD_AUDIO)
            status = "Allow microphone access to use offline voice commands."
            return
        }
        if (!preserveTranscript) continuousListening = true
        stopVoice(clearSession = false)
        if (!preserveTranscript) transcript = ""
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
                        if (value.isNotBlank()) handler.post {
                            followUpStop[0]?.let(handler::removeCallbacks)
                            followUpStop[0] = null
                            transcript = value
                        }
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
                            val receivedCommand = value.isNotBlank()
                            voskService = null
                            service.shutdown()
                            if (continuousListening) {
                                status = if (receivedCommand) "$status Listening for a follow-up…" else "Didn't catch that. Listening again…"
                                scheduleFollowUp { startVoice(preserveTranscript = true) }
                            }
                        }
                    }
                    override fun onError(exception: Exception?) {
                        handler.post {
                            listening = false
                            voskService = null
                            service.shutdown()
                            if (continuousListening) {
                                status = "Voice recognition interrupted. Restarting…"
                                scheduleFollowUp { startVoice(preserveTranscript = true) }
                            } else {
                                status = "Voice recognition failed: ${exception?.message ?: "unknown error"}"
                            }
                        }
                    }
                    override fun onTimeout() {
                        handler.post {
                            listening = false
                            voskService = null
                            service.shutdown()
                            if (continuousListening) {
                                status = "Didn't hear that. Listening again…"
                                scheduleFollowUp { startVoice(preserveTranscript = true) }
                            } else {
                                status = "I didn't hear a command. Tap Listen and try again."
                            }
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
            command?.let { CommandHistory.record(context, transcript.ifBlank { it.toString() }, "Permission denied") }
            status = "Permission denied. That feature can't run without it."
        } else if (command != null) {
            execute(command, closeOnSuccess)
        } else if (shouldListen) {
            if (pendingEngine == "android") startAndroidVoice() else startVoice()
        }
    }

    requestPermission = { permission -> permissionLauncher.launch(permission) }

    LaunchedEffect(autoStartVoice) {
        if (autoStartVoice) {
            continuousListening = true
            startAndroidVoice()
        }
    }

    // snapshotFlow keeps reporting while this host is stopped and recomposition is paused.
    LaunchedEffect(overlaySession) {
        if (!overlaySession) return@LaunchedEffect
        snapshotFlow { displayedStatus to speechSequenceActive }.collect { (current, speechActive) ->
            // Do not let live command/listening status overwrite text being spoken.
            if (speechActive) return@collect
            val active = context.getSharedPreferences(KojoOverlayService.PREFS, android.content.Context.MODE_PRIVATE)
                .getBoolean(KojoOverlayService.KEY_ENABLED, false)
            if (active) {
                context.startService(Intent(context, KojoOverlayService::class.java).apply {
                    action = KojoOverlayService.ACTION_STATUS
                    putExtra(KojoOverlayService.EXTRA_STATUS, current)
                    putExtra(KojoOverlayService.EXTRA_SESSION_ID, sessionId)
                    putExtra(
                        KojoOverlayService.EXTRA_BRIEF,
                        transcript.ifBlank { current }.lineSequence().take(2).joinToString(" ").take(150)
                    )
                })
            }
        }
    }

    DisposableEffect(overlaySession) {
        val endTaskReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: Intent?) {
                when (intent?.action) {
                    KojoOverlayService.ACTION_END_TASK -> {
                        // Ignore termination broadcasts belonging to another overlay session.
                        val endedSessionId = intent.getLongExtra(
                            KojoOverlayService.EXTRA_SESSION_ID,
                            Long.MIN_VALUE
                        )
                        if (!overlaySession || endedSessionId != sessionId) return
                        // Also drops a queued follow-up that would reopen the microphone.
                        handler.removeCallbacksAndMessages(null)
                        pendingListen = false
                        followUpStop[0] = null
                        stopVoice()
                        stopSpeech()
                        status = "Task cancelled."
                        onBack()
                    }
                    // Keep floating-button activation available even while Home is visible.
                    KojoOverlayService.ACTION_TOGGLE_LISTENING -> toggleVoice()
                    KojoOverlayService.ACTION_TOGGLE_SPEECH_PAUSE -> pauseResumeSpeech()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            endTaskReceiver,
            IntentFilter().apply {
                addAction(KojoOverlayService.ACTION_END_TASK)
                addAction(KojoOverlayService.ACTION_TOGGLE_LISTENING)
                addAction(KojoOverlayService.ACTION_TOGGLE_SPEECH_PAUSE)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            context.unregisterReceiver(endTaskReceiver)
            followUpStop[0]?.let(handler::removeCallbacks)
            if (home != null) handler.removeCallbacksAndMessages(null)
            if (overlaySession) {
                context.startService(Intent(context, KojoOverlayService::class.java).apply {
                    action = KojoOverlayService.ACTION_HIDE_STATUS
                    putExtra(KojoOverlayService.EXTRA_SESSION_ID, sessionId)
                })
            }
            voskService?.stop()
            voskService?.shutdown()
            androidRecognizer?.cancel()
            androidRecognizer?.destroy()
            voskModel?.close()
        }
    }

    if (headless) return

    if (home != null) {
        // Also cancels a queued follow-up, which would otherwise reopen the microphone.
        fun endSession() {
            val active = listening || status.contains("follow-up") ||
                status.startsWith("Starting") || status.startsWith("Loading") || status.startsWith("Processing")
            if (!active) return
            handler.removeCallbacksAndMessages(null)
            followUpStop[0] = null
            pendingListen = false
            stopVoice()
            status = if (status.startsWith("Command completed")) "Command completed." else "Listening stopped."
        }
        val lifecycle = (context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
        val latestEndSession by rememberUpdatedState(::endSession)
        DisposableEffect(lifecycle) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) latestEndSession()
            }
            lifecycle?.addObserver(observer)
            onDispose { lifecycle?.removeObserver(observer) }
        }
        home(
            HomeAssistant(
                listening = listening,
                transcript = transcript,
                status = displayedStatus,
                send = { text ->
                    if (!homeSubmissionPending && text.isNotBlank()) {
                        homeSubmissionPending = true
                        // A fresh typed command takes priority over any queued or active reply.
                        stopSpeech()
                        endSession()
                        transcript = text
                        status = "Processing command…"
                        displayedStatus = status
                        handler.postDelayed({
                            try {
                                handleText(text)
                            } finally {
                                homeSubmissionPending = false
                            }
                        }, 220L)
                    }
                },
                startVoice = { startAndroidVoice() },
                endVoice = { endSession() },
                speechState = speechState,
                hasSpokenResponse = lastSpokenResponse.isNotBlank(),
                replayResponse = { replayResponse() },
                pauseResumeSpeech = { pauseResumeSpeech() },
                stopSpeech = { stopSpeech() },
                autoSpeakEnabled = autoSpeakEnabled,
                toggleAutoSpeak = {
                    autoSpeakEnabled = !autoSpeakEnabled
                    voicePreferences.edit().putBoolean(VoicePreferences.KEY_AUTO_SPEAK, autoSpeakEnabled).apply()
                },
            )
        )
        return
    }

    if (KOJO_V2) {
        V2Command(
            listening, transcript, displayedStatus, typedCommand, modelReady,
            onTyped = { typedCommand = it },
            onRun = {
                val command = typedCommand.trim()
                if (command.isNotEmpty()) {
                    transcript = command
                    status = "Processing command…"
                    handler.postDelayed({ handleText(command, closeOnSuccess = false) }, 220L)
                }
            },
            onAndroidMic = { startAndroidVoice() },
            onOfflineMic = { startVoice() },
            onStop = { stopVoice() },
            onBack = { stopVoice(); onBack() },
        )
        return
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedButton(onClick = { stopVoice(); onBack() }) { Text("Back") }
            Text("KOJO commands", style = MaterialTheme.typography.headlineMedium)
            Text("Use your phone's normal Android speech service, or install Vosk for offline voice commands. Typed commands work without either.", color = MaterialTheme.colorScheme.onSurfaceVariant)

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Voice command", style = MaterialTheme.typography.titleMedium)
                    Text("Android microphone (normal)", style = MaterialTheme.typography.labelLarge)
                    Button(onClick = { if (listening) stopVoice() else startAndroidVoice() }) {
                        Text(if (listening) "Stop listening" else "Use Android mic")
                    }
                    Text("Vosk offline (optional)", style = MaterialTheme.typography.labelLarge)
                    Text(if (modelReady) "Offline model ready" else "Offline model not installed")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { if (listening) stopVoice() else startVoice() }) {
                            Text(if (listening) "Stop listening" else "Use Vosk offline")
                        }
                        if (!modelReady) {
                            OutlinedButton(onClick = {
                                context.startActivity(Intent(context, SpeechEngineTestActivity::class.java))
                            }) { Text("Download Vosk") }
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
            Text(displayedStatus, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text("Try: Open YouTube • Call [contact] • Increase media volume • Turn on flashlight • Set an alarm for 7 AM",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}