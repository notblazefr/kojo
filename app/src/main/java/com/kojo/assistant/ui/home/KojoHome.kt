package com.kojo.assistant.ui.home

import com.kojo.assistant.ui.components.KojoMicButton
import com.kojo.assistant.ui.components.KojoSendButton
import com.kojo.assistant.ui.components.MicState
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kojo.assistant.ui.activity.CommandHistory
import com.kojo.assistant.ui.commands.CommandScreen
import com.kojo.assistant.ui.navigation.KojoBottomBar
import com.kojo.assistant.ui.navigation.KojoTab
import com.kojo.assistant.ui.navigation.LocalKojoNav
import com.kojo.assistant.ui.theme.LocalKojoAnimationsEnabled
import com.kojo.assistant.ui.theme.LocalKojoMotionSpeed
import com.kojo.assistant.ui.theme.ThemedPage
import com.kojo.assistant.ui.theme.ThemedPanel
import com.kojo.assistant.ui.v2.Orb
import com.kojo.assistant.ui.v2.OrbState
import java.util.Calendar
import com.kojo.voice.VoicePlaybackState

@Composable
fun KojoHome(
    overlayPermissionGranted: Boolean,
    onOpenPermissions: () -> Unit,
    kojoEnabled: Boolean,
    onToggleKojo: (Boolean) -> Unit,
    historyRefreshToken: Int,
) = CommandScreen(onBack = {}) { assistant ->
    var voice by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val navigate = LocalKojoNav.current
    var recent by remember { mutableStateOf(CommandHistory.read(context).take(2)) }
    LaunchedEffect(historyRefreshToken, assistant.status) { recent = CommandHistory.read(context).take(2) }

    val status = assistant.status
    val processing = !assistant.listening && AssistantStatus.isProcessing(status)
    val micAllowed = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun leaveVoice() {
        assistant.endVoice()
        voice = false
    }
    BackHandler(voice) { leaveVoice() }

    fun send() {
        if (!AssistantStatus.canSubmit(message, processing)) return
        val text = message.trim()
        message = ""
        assistant.send(text)
    }

    val millis = if (LocalKojoAnimationsEnabled.current) (320 / LocalKojoMotionSpeed.current).toInt() else 0
    val width = LocalConfiguration.current.screenWidthDp
    val height = LocalConfiguration.current.screenHeightDp
    val restingOrb = minOf(260, width - 48, maxOf(160, height * 34 / 100))
    val orbSize by animateDpAsState(
        (if (voice) minOf(340, width - 48) else restingOrb).dp, tween(millis), label = "orb",
    )
    val enter = fadeIn(tween(millis)) + expandVertically(tween(millis))
    val exit = fadeOut(tween(millis)) + shrinkVertically(tween(millis))
    val ink = MaterialTheme.colorScheme.onBackground
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary

    ThemedPage(bottom = {
        AnimatedVisibility(!voice, enter = enter, exit = exit) { KojoBottomBar(KojoTab.HOME) }
    }) {
        if (voice) {
            Box(Modifier.fillMaxWidth()) {
                IconButton({ leaveVoice() }) {
                    Text("←", fontSize = 28.sp, modifier = Modifier.semantics { contentDescription = "Back" })
                }
            }
            Spacer(Modifier.height(32.dp))
        }
        AnimatedVisibility(!voice, enter = enter, exit = exit) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("KOJO", Modifier.weight(1f), fontSize = 18.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                    AssistChip(onOpenPermissions, { Text(if (micAllowed) "● Mic ready" else "○ Mic off") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(kojoEnabled, { onToggleKojo(!kojoEnabled) }, { Text("Floating") })
                }
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                Text(when { hour < 12 -> "Good morning."; hour < 17 -> "Good afternoon."; else -> "Good evening." },
                    color = soft, fontSize = 14.sp)
                Text("How can I help?", color = ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                if (!overlayPermissionGranted && kojoEnabled) Text("Overlay permission is off.", color = accent)
            }
        }

        Orb(
            orbSize,
            when {
                assistant.listening -> OrbState.LISTENING
                processing -> OrbState.PROCESSING
                else -> OrbState.IDLE
            },
        )

        if (voice) {
            Text(
                when {
                    assistant.listening -> "Listening..."
                    processing -> "Processing..."
                    else -> status
                },
                color = ink, fontSize = 18.sp, textAlign = TextAlign.Center,
            )
            if (assistant.transcript.isNotBlank()) Text(assistant.transcript, color = soft, textAlign = TextAlign.Center)
            if (!assistant.listening && !processing) TextButton({ assistant.startVoice() }) { Text("Speak again") }
        }

        AnimatedVisibility(!voice, enter = enter, exit = exit) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ThemedPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            value = message,
                            onValueChange = { message = it },
                            modifier = Modifier.weight(1f).semantics { contentDescription = "Message" },
                            textStyle = LocalTextStyle.current.copy(color = LocalContentColor.current, fontSize = 16.sp),
                            cursorBrush = SolidColor(accent),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send() }),
                            decorationBox = { field ->
                                if (message.isEmpty()) Text("Ask KOJO anything...", color = soft)
                                field()
                            },
                        )
                        KojoMicButton(MicState.of(assistant.listening, processing)) {
                            voice = true
                            assistant.startVoice()
                        }
                        Spacer(Modifier.width(8.dp))
                        KojoSendButton(AssistantStatus.canSubmit(message, processing)) { send() }
                    }
                }
                if (processing) LinearProgressIndicator(Modifier.fillMaxWidth())
                else if (!AssistantStatus.isIdle(status)) Text(status, color = ink, fontSize = 14.sp)

                if (assistant.hasSpokenResponse) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                when (assistant.speechState) {
                                    VoicePlaybackState.SPEAKING -> assistant.pauseResumeSpeech()
                                    VoicePlaybackState.PAUSED -> assistant.pauseResumeSpeech()
                                    else -> assistant.replayResponse()
                                }
                            },
                        ) {
                            Text(
                                when (assistant.speechState) {
                                    VoicePlaybackState.SPEAKING -> "Pause voice"
                                    VoicePlaybackState.PAUSED -> "Resume voice"
                                    else -> "Replay response"
                                },
                            )
                        }
                        if (assistant.speechState == VoicePlaybackState.SPEAKING ||
                            assistant.speechState == VoicePlaybackState.PAUSED
                        ) {
                            TextButton(assistant.stopSpeech) { Text("Stop") }
                        }
                        TextButton(assistant.toggleAutoSpeak) {
                            Text(if (assistant.autoSpeakEnabled) "Auto on" else "Auto off")
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Open app" to "Open ", "Call" to "Call ", "Alarm" to "Set an alarm for ").forEach { (name, start) ->
                        SuggestionChip({ message = start }, { Text(name, maxLines = 1) }, Modifier.weight(1f))
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent", Modifier.weight(1f), color = soft, fontSize = 13.sp)
                    TextButton({ navigate(KojoTab.HISTORY) }) { Text("See all") }
                }
                if (recent.isEmpty()) Text("Your commands will appear here.", color = soft, fontSize = 13.sp)
                recent.forEach { entry ->
                    ThemedPanel {
                        Column {
                            Text(entry.command, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                            Text("${entry.outcome}", maxLines = 1, color = soft, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}