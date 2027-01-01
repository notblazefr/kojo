package com.kojo.assistant.ui.settings

import com.kojo.assistant.service.FloatingButtonType
import com.kojo.assistant.ai.AiAssistantPreferences
import com.kojo.voice.KojoVoiceEngine
import com.kojo.voice.VoicePreferences
import com.kojo.voice.VoiceSettings
import com.kojo.voice.VoiceMode
import com.kojo.voice.PiperVoiceModelManager
import com.kojo.voice.PiperVoiceQuality
import com.kojo.voice.PiperSpeaker
import com.kojo.voice.PiperSpeakerInstaller
import com.kojo.voice.PiperInstaller
import com.kojo.voice.InstallStage
import com.kojo.voice.PiperImportStatus
import com.kojo.voice.ModelImportState
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kojo.assistant.SpeechEngineTestActivity
import com.kojo.assistant.island.anim.IslandAnimation
import com.kojo.assistant.service.KojoIslandView
import com.kojo.assistant.ui.navigation.KojoBottomBar
import com.kojo.assistant.ui.navigation.KojoTab
import com.kojo.assistant.ui.theme.*
import com.kojo.assistant.ui.v2.*

private enum class Section(val title: String, val parent: String?) {
    HUB("Settings", null), CUSTOM("Customisation", "HUB"), THEMES("Themes", "CUSTOM"),
    ORB("Orb", "CUSTOM"), BUTTON("Floating button type", "CUSTOM"), ISLAND("Island animation", "CUSTOM"), ASSISTANT("Assistant", "HUB"),
    AI_PROVIDERS("AI Providers", "HUB"), ACCESSIBILITY("Accessibility control", "HUB"), GENERAL("General", "HUB"), VOICE("Voice", "ASSISTANT"), ABOUT("About KOJO", "HUB")
}

@Composable
fun KojoSettings(onOpenPermissions: () -> Unit, kojoEnabled: Boolean, onToggleKojo: (Boolean) -> Unit) {
    var section by rememberSaveable { mutableStateOf(Section.HUB) }
    fun up() { section = section.parent?.let(Section::valueOf) ?: Section.HUB }
    BackHandler(section != Section.HUB) { up() }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(KojoAppearance.PREFS, Context.MODE_PRIVATE) }
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> version++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    ThemedPage(bottom = { if (section == Section.HUB) KojoBottomBar(KojoTab.SETTINGS) }) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (section != Section.HUB) TextButton({ up() }) { Text("‹ Back") }
            Text(section.title, fontSize = 30.sp)
            when (section) {
                Section.HUB -> {
                    Link("Customisation", "Themes, orb, island and motion") { section = Section.CUSTOM }
                    Link("Assistant", "Voice, speech engines, floating button") { section = Section.ASSISTANT }
                    Link("AI Providers", "Connect your own API key, endpoint, and model") { section = Section.AI_PROVIDERS }
                    Link("Accessibility control", "Optional phone-wide actions; permission managed by Android") { section = Section.ACCESSIBILITY }
                    Link("Permissions", "Microphone, overlay, contacts, phone", onOpenPermissions)
                    Link("General", "Notifications and app settings") { section = Section.GENERAL }
                    Link("About KOJO", "Version and credits") { section = Section.ABOUT }
                }
                Section.CUSTOM -> {
                    Link("Theme", LocalKojoSpec.current.name) { section = Section.THEMES }
                    Link("Orb", rememberOrbStyle().title) { section = Section.ORB }
                    val buttonType = remember(version) { FloatingButtonType.current(context) }
                    Link("Floating button type", buttonType.title) { section = Section.BUTTON }
                    val island = remember(version) { IslandAnimation.fromStored(prefs.getString(IslandAnimation.KEY, null)) }
                    Link("Island animation", island.title) { section = Section.ISLAND }
                    val motion = remember(version) {
                        prefs.getString(KojoAppearance.KEY_MOTION, null) ?: KojoAppearance.DEFAULT_MOTION
                    }
                    Text("Animation intensity")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("subtle" to "Calm", "normal" to "Balanced", "energetic" to "Lively").forEach { (key, label) ->
                            FilterChip(motion == key,
                                { prefs.edit().putString(KojoAppearance.KEY_MOTION, key).apply() }, { Text(label) })
                        }
                    }
                    listOf(
                        Triple("Animations", "Orb, island and interface motion", KojoAppearance.KEY_ANIMATIONS),
                        Triple("Ambient motion", "Background movement", KojoThemes.KEY_AMBIENT),
                        Triple("Visual effects", "Textures and glow", KojoThemes.KEY_EFFECTS),
                    ).forEach { (title, detail, key) ->
                        val on = remember(version) { prefs.getBoolean(key, true) }
                        ThemedRow(title, detail) { Switch(on, { prefs.edit().putBoolean(key, it).apply() }) }
                    }
                }
                Section.THEMES -> ThemePicker(prefs)
                Section.ORB -> {
                    val current = rememberOrbStyle()
                    OrbStyle.entries.forEach { style ->
                        Choice(style.title, style.description, style == current, { saveOrbStyle(context, style) }) {
                            KojoOrb(style, 96.dp)
                        }
                    }
                }
                Section.BUTTON -> {
                    val current = remember(version) { FloatingButtonType.current(context) }
                    FloatingButtonType.entries.forEach { type ->
                        Choice(type.title, type.description, type == current,
                            { prefs.edit().putString(FloatingButtonType.KEY, type.id).apply() }) {}
                    }
                }
                Section.ISLAND -> {
                    val current = remember(version) {
                        IslandAnimation.fromStored(prefs.getString(IslandAnimation.KEY, null))
                    }
                    Text("Compare the live 56dp Island with 80dp and 50dp. The live Island is now 56dp.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    key(current) {
                        listOf(56, 80, 50).forEach { height ->
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("${height} dp", style = MaterialTheme.typography.labelLarge)
                                AndroidView(
                                    factory = {
                                        KojoIslandView(it, current, height).apply {
                                            setStatus("Listening…", true, "listening")
                                        }
                                    },
                                    modifier = Modifier.width(265.dp).height(height.dp),
                                )
                            }
                        }
                    }
                    Text("Choose one Island animation. The same effect works across every KOJO theme.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    IslandAnimation.entries.forEach { kind ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Choice(kind.title, kind.subtitle, kind == current, {
                                prefs.edit().putString(IslandAnimation.KEY, kind.id).apply()
                            }) {}
                            AndroidView(
                                factory = {
                                    KojoIslandView(it, kind).apply {
                                        setStatus("Listening…", true, "listening")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(80.dp),
                            )
                        }
                    }
                }
                Section.ASSISTANT -> {
                    ThemedRow("Floating assistant", if (kojoEnabled) "Active" else "Disabled") {
                        Switch(kojoEnabled, onToggleKojo)
                    }
                    Link("Voice engine", "Piper neural voice · Offline speech") { section = Section.VOICE }
                    Link("Speech engine evaluation", "Compare Android and Vosk; runs no commands") {
                        context.startActivity(Intent(context, SpeechEngineTestActivity::class.java))
                    }
                    ThemedRow("Voice recognition", "Home uses Android speech recognition")
                    ThemedRow("Wake word", "Unavailable")
                    ThemedRow("Assistant behaviour", "Unavailable")
                }
                Section.VOICE -> {
                    val engine = remember(context) { KojoVoiceEngine(context) }
                    DisposableEffect(engine) { onDispose { engine.close() } }
                    val outputEnabled = remember(version) {
                        prefs.getBoolean(VoicePreferences.KEY_ENABLED, true)
                    }
                    val autoSpeak = remember(version) {
                        prefs.getBoolean(VoicePreferences.KEY_AUTO_SPEAK, true)
                    }
                    var voiceMode by remember(version) {
                        mutableStateOf(
                            runCatching {
                                VoiceMode.valueOf(prefs.getString(VoicePreferences.KEY_MODE, VoiceMode.PIPER.name) ?: VoiceMode.PIPER.name)
                            }.getOrDefault(VoiceMode.PIPER)
                        )
                    }
                    val piperModels = remember(context) { PiperVoiceModelManager(context) }
                    var modelRevision by remember { mutableIntStateOf(0) }
                    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
                    var speakerInstall by remember { mutableStateOf(PiperSpeakerInstaller.state) }
                    DisposableEffect(Unit) {
                        val stop = PiperSpeakerInstaller.observe { state ->
                            mainHandler.post {
                                speakerInstall = state
                                if (state.stage == InstallStage.COMPLETED) modelRevision++
                            }
                        }
                        onDispose { stop() }
                    }
                    var backupBusy by remember { mutableStateOf(PiperImportStatus.state.busy) }
                    var backupStatus by remember { mutableStateOf(PiperImportStatus.state.message) }
                    DisposableEffect(Unit) {
                        val stop = PiperImportStatus.observe { state ->
                            mainHandler.post {
                                backupBusy = state.busy
                                backupStatus = state.message
                            }
                        }
                        onDispose { stop() }
                    }
                    var install by remember { mutableStateOf(PiperInstaller.state) }
                    DisposableEffect(Unit) {
                        val stop = PiperInstaller.observe { state ->
                            mainHandler.post {
                                install = state
                                if (state.stage == InstallStage.COMPLETED) {
                                    modelRevision++
                                    android.widget.Toast.makeText(
                                        context,
                                        "${state.quality?.label ?: "Piper"} voice installed and activated.",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }
                        onDispose { stop() }
                    }
                    val installRunning = install.stage in setOf(
                        InstallStage.DOWNLOADING, InstallStage.DOWNLOADED, InstallStage.EXTRACTING,
                        InstallStage.VALIDATING, InstallStage.INSTALLING, InstallStage.ACTIVATING,
                    ) || speakerInstall.stage in setOf(
                        InstallStage.DOWNLOADING, InstallStage.DOWNLOADED, InstallStage.EXTRACTING,
                        InstallStage.VALIDATING, InstallStage.INSTALLING, InstallStage.ACTIVATING,
                    )
                    val exportBackup = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip"),
                    ) { uri ->
                        if (uri != null) {
                            backupBusy = true
                            backupStatus = "Exporting downloaded models…"
                            Thread {
                                val result = runCatching { KojoModelBackupManager.exportAll(context, uri) }
                                mainHandler.post {
                                    backupBusy = false
                                    backupStatus = result.fold(
                                        { "Export complete: $it model files saved." },
                                        { "Export failed: ${it.message ?: "Unknown error"}" },
                                    )
                                }
                            }.start()
                        }
                    }
                    val importBackup = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                    ) { uri ->
                        if (uri != null) {
                            PiperImportStatus.update(ModelImportState(true, "Importing model backup…"))
                            Thread {
                                val result = runCatching { KojoModelBackupManager.importAll(context, uri) }
                                mainHandler.post {
                                    modelRevision++
                                    piperModels.selectedQuality()?.let {
                                        prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.PIPER.name).apply()
                                        voiceMode = VoiceMode.PIPER
                                    }
                                    val message = result.fold(
                                        { count ->
                                            com.kojo.assistant.ui.speech.VoskModelDownloadManager.refresh(context)
                                            "Import complete: $count model files restored."
                                        },
                                        { "Import failed: ${it.message ?: "Unknown error"}" },
                                    )
                                    PiperImportStatus.update(
                                        ModelImportState(false, message, message.contains("failed", ignoreCase = true)),
                                    )
                                    if (!message.contains("failed", ignoreCase = true)) {
                                        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }.start()
                        }
                    }
                    var voiceError by remember { mutableStateOf("") }
                    var speed by remember(version) {
                        mutableFloatStateOf(prefs.getFloat(VoicePreferences.KEY_RATE, 1f))
                    }
                    var pitch by remember(version) {
                        mutableFloatStateOf(prefs.getFloat(VoicePreferences.KEY_PITCH, 1f))
                    }
                    var androidLanguage by remember(version) {
                        mutableStateOf(prefs.getString(VoicePreferences.KEY_ANDROID_LANGUAGE, "") ?: "")
                    }
                    ThemedRow("Voice output", "Allow KOJO to speak responses") {
                        Switch(outputEnabled, { prefs.edit().putBoolean(VoicePreferences.KEY_ENABLED, it).apply() })
                    }
                    ThemedRow("Auto-speak responses", "Speak completed responses automatically") {
                        Switch(autoSpeak, { prefs.edit().putBoolean(VoicePreferences.KEY_AUTO_SPEAK, it).apply() })
                    }
                    Text("Voice engine", style = MaterialTheme.typography.titleMedium)
                    Choice("Piper neural voice",
                        "Offline neural speech. If Piper is missing or fails, KOJO reports the reason and falls back to Android TTS for that request.",
                        voiceMode == VoiceMode.PIPER, {
                            voiceMode = VoiceMode.PIPER
                            prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.PIPER.name).apply()
                        }) {}
                    Choice("Android TTS",
                        "Use the speech engine and installed voice languages provided by Android.",
                        voiceMode == VoiceMode.ANDROID_TTS, {
                            voiceMode = VoiceMode.ANDROID_TTS
                            prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.ANDROID_TTS.name).apply()
                        }) {}
                    Text("Android TTS", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Choose the language KOJO requests from Android TTS. The actual voice is supplied by your installed Android speech engine.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("Android TTS language", style = MaterialTheme.typography.bodyMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(
                            listOf("" to "Device", "en-US" to "English US"),
                            listOf("en-GB" to "English UK", "hi-IN" to "Hindi"),
                        ).forEach { options ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                options.forEach { (tag, label) ->
                                    FilterChip(
                                        selected = androidLanguage == tag,
                                        onClick = {
                                            androidLanguage = tag
                                            prefs.edit().putString(VoicePreferences.KEY_ANDROID_LANGUAGE, tag).apply()
                                        },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                            }.onFailure {
                                voiceError = "Couldn't open Android text-to-speech settings: ${it.message}"
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Android voice settings") }
                    Text("Model backup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Export or restore downloaded Piper voices and the Vosk speech-recognition model in one ZIP file. This lets you move models between KOJO installs without downloading them again.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { exportBackup.launch("KOJO-models-backup.zip") },
                            enabled = !backupBusy,
                            modifier = Modifier.weight(1f),
                        ) { Text("Export models") }
                        Button(
                            onClick = { importBackup.launch(arrayOf("application/zip", "application/x-tar", "application/x-bzip2", "application/x-bzip", "application/octet-stream")) },
                            enabled = !backupBusy,
                            modifier = Modifier.weight(1f),
                        ) { Text("Import models") }
                    }
                    if (backupBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    if (backupStatus.isNotBlank()) Text(
                        backupStatus,
                        fontSize = 13.sp,
                        color = if (backupStatus.contains("failed", ignoreCase = true))
                            MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider()
                    Text("Piper voice models", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Download a neural voice directly into KOJO. You can keep multiple speakers installed and switch between them; Low, Medium and High Lessac models remain available above.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PiperVoiceQuality.entries.forEach { quality ->
                        val installed = remember(modelRevision) { piperModels.installed(quality) }
                        val selected = remember(modelRevision) {
                            val speaker = piperModels.selectedSpeaker()
                            if (speaker != null) speaker == PiperSpeaker.LESSAC && quality == PiperVoiceQuality.MEDIUM
                            else piperModels.selectedQuality() == quality
                        }
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${quality.label} quality", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        when (quality) {
                                            PiperVoiceQuality.LOW -> "About 64 MB · Best for lower-end phones"
                                            PiperVoiceQuality.MEDIUM -> "About 65 MB · Balanced quality and performance"
                                            PiperVoiceQuality.HIGH -> "About 111 MB · Larger model, may be slower"
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (selected) Text("✓ Active", color = MaterialTheme.colorScheme.primary)
                                else if (installed) Text("Downloaded", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (install.quality == quality) {
                                when (install.stage) {
                                    InstallStage.DOWNLOADING -> {
                                        LinearProgressIndicator(
                                            progress = { install.percent / 100f },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Text("Downloading… ${install.percent}%", fontSize = 12.sp)
                                    }
                                    InstallStage.DOWNLOADED, InstallStage.EXTRACTING, InstallStage.VALIDATING,
                                    InstallStage.INSTALLING, InstallStage.ACTIVATING -> {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Text(install.message.ifBlank { install.stage.name }, fontSize = 12.sp)
                                    }
                                    InstallStage.FAILED -> Text(
                                        install.message, color = MaterialTheme.colorScheme.error, fontSize = 12.sp,
                                    )
                                    InstallStage.CANCELLED -> Text(
                                        "Download cancelled. Partial data is kept for retry.", fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    InstallStage.COMPLETED -> Text(
                                        "Installed and activated.", fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    InstallStage.IDLE -> Unit
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        voiceError = ""
                                        PiperInstaller.start(context, quality)
                                    },
                                    enabled = !installRunning && !installed,
                                ) {
                                    Text(
                                        when {
                                            installed -> "Downloaded"
                                            install.quality == quality && install.stage == InstallStage.FAILED -> "Retry"
                                            install.quality == quality && install.stage == InstallStage.DOWNLOADING -> "Downloading"
                                            else -> "Download"
                                        }
                                    )
                                }
                                if (install.quality == quality && install.stage == InstallStage.DOWNLOADING) {
                                    TextButton(onClick = { PiperInstaller.cancel() }) { Text("Cancel") }
                                }
                                if (installed && !selected) {
                                    OutlinedButton(
                                        onClick = {
                                            piperModels.activate(quality)
                                            prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.PIPER.name).apply()
                                            voiceMode = VoiceMode.PIPER
                                            modelRevision++
                                        },
                                        enabled = !installRunning,
                                    ) { Text("Apply") }
                                }
                                if (installed) {
                                    OutlinedButton(
                                        onClick = {
                                            piperModels.delete(quality)
                                            modelRevision++
                                        },
                                        enabled = !installRunning,
                                        modifier = Modifier.widthIn(min = 88.dp),
                                    ) { Text("Delete", maxLines = 1, softWrap = false) }
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                    Text("Piper speaker · Medium quality", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Choose the actual speaker voice. Each model is downloaded separately (about 64 MB) and can be kept, activated or deleted independently.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PiperSpeaker.entries.forEach { speaker ->
                        val installedSpeaker = remember(modelRevision) { piperModels.installed(speaker) }
                        val selectedSpeaker = remember(modelRevision) { piperModels.selectedSpeaker() == speaker }
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(speaker.label, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        when (speaker) {
                                            PiperSpeaker.LESSAC -> "American English · existing Lessac voice"
                                            PiperSpeaker.AMY -> "American English · female voice"
                                            PiperSpeaker.HFC_FEMALE -> "American English · female voice"
                                            PiperSpeaker.RYAN -> "American English · male voice"
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (selectedSpeaker) Text("✓ Active", color = MaterialTheme.colorScheme.primary)
                                else if (installedSpeaker) Text("Downloaded", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (speakerInstall.speaker == speaker) {
                                when (speakerInstall.stage) {
                                    InstallStage.DOWNLOADING -> {
                                        LinearProgressIndicator(
                                            progress = { speakerInstall.percent / 100f },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Text("Downloading… ${speakerInstall.percent}%", fontSize = 12.sp)
                                    }
                                    InstallStage.DOWNLOADED, InstallStage.EXTRACTING, InstallStage.VALIDATING,
                                    InstallStage.INSTALLING, InstallStage.ACTIVATING -> {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Text(speakerInstall.message, fontSize = 12.sp)
                                    }
                                    InstallStage.FAILED -> Text(
                                        speakerInstall.message, color = MaterialTheme.colorScheme.error, fontSize = 12.sp,
                                    )
                                    InstallStage.CANCELLED -> Text(speakerInstall.message, fontSize = 12.sp)
                                    InstallStage.COMPLETED -> Text(
                                        "Installed and activated.", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
                                    )
                                    InstallStage.IDLE -> Unit
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        voiceError = ""
                                        PiperSpeakerInstaller.start(context, speaker)
                                    },
                                    enabled = !installRunning && !installedSpeaker,
                                ) {
                                    Text(
                                        when {
                                            installedSpeaker -> "Downloaded"
                                            speakerInstall.speaker == speaker && speakerInstall.stage == InstallStage.FAILED -> "Retry"
                                            speakerInstall.speaker == speaker && speakerInstall.stage == InstallStage.DOWNLOADING -> "Downloading"
                                            else -> "Download"
                                        }
                                    )
                                }
                                if (speakerInstall.speaker == speaker && speakerInstall.stage == InstallStage.DOWNLOADING) {
                                    TextButton(onClick = { PiperSpeakerInstaller.cancel() }) { Text("Cancel") }
                                }
                                if (installedSpeaker) {
                                    OutlinedButton(
                                        onClick = {
                                            piperModels.activate(speaker)
                                            prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.PIPER.name).apply()
                                            voiceMode = VoiceMode.PIPER
                                            modelRevision++
                                            engine.speak(
                                                "Hello. I'm KOJO. This is the ${speaker.label} voice.",
                                                VoiceSettings(
                                                    enabled = outputEnabled,
                                                    autoSpeak = autoSpeak,
                                                    voiceMode = VoiceMode.PIPER,
                                                    speechRate = speed,
                                                    pitch = pitch,
                                                ),
                                                onState = { state ->
                                                    if (state == com.kojo.voice.VoicePlaybackState.ERROR) {
                                                        mainHandler.post {
                                                            voiceError = engine.lastError ?: "Piper voice test failed."
                                                        }
                                                    }
                                                },
                                            )
                                        },
                                        enabled = outputEnabled && !installRunning,
                                    ) { Text("Use & test") }
                                }
                                if (installedSpeaker && !selectedSpeaker) {
                                    OutlinedButton(
                                        onClick = {
                                            piperModels.activate(speaker)
                                            prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.PIPER.name).apply()
                                            voiceMode = VoiceMode.PIPER
                                            modelRevision++
                                        },
                                        enabled = !installRunning,
                                    ) { Text("Apply") }
                                }
                                if (installedSpeaker) {
                                    OutlinedButton(
                                        onClick = {
                                            piperModels.delete(speaker)
                                            modelRevision++
                                        },
                                        enabled = !installRunning && !selectedSpeaker,
                                        modifier = Modifier.widthIn(min = 88.dp),
                                    ) { Text("Delete", maxLines = 1, softWrap = false) }
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                    Text(
                        piperModels.selectedSpeaker()?.let { "Active Piper speaker: ${it.label} · Medium" }
                            ?: piperModels.selectedQuality()?.let { "Active legacy Lessac · ${it.label}" }
                            ?: "No Piper voice installed. Download a model to use Piper.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ThemedRow(
                        "Selected engine",
                        if (voiceMode == VoiceMode.ANDROID_TTS) "Android TTS"
                        else piperModels.selectedSpeaker()?.let { "Piper · ${it.label} · Medium" }
                            ?: piperModels.selectedQuality()?.let { "Piper · Lessac · ${it.label}" }
                            ?: "Piper unavailable; Android TTS fallback",
                    )
                    Text("Speech speed · ${"%.1f".format(speed)}×")
                    Slider(
                        value = speed,
                        onValueChange = { speed = it },
                        onValueChangeFinished = { prefs.edit().putFloat(VoicePreferences.KEY_RATE, speed).apply() },
                        valueRange = 0.7f..1.3f,
                    )
                    Text("Pitch · ${"%.1f".format(pitch)}×")
                    Slider(
                        value = pitch,
                        onValueChange = { pitch = it },
                        onValueChangeFinished = { prefs.edit().putFloat(VoicePreferences.KEY_PITCH, pitch).apply() },
                        valueRange = 0.8f..1.2f,
                    )
                    Text(
                        "Piper runs locally on your phone. If its model is missing or synthesis fails, KOJO reports the Piper error and tries Android TTS for that request. Your saved engine preference remains unchanged, so Piper is retried on the next request.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (voiceError.isNotBlank()) {
                        Text(voiceError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                    Button(
                        onClick = {
                            voiceError = ""
                            engine.speak(
                                "Hello. I'm KOJO. Your voice engine is ready.",
                                VoiceSettings(
                                    enabled = outputEnabled,
                                    autoSpeak = autoSpeak,
                                    voiceMode = voiceMode,
                                    speechRate = speed,
                                    pitch = pitch,
                                    androidLanguageTag = androidLanguage,
                                ),
                                onState = { state ->
                                    if (state == com.kojo.voice.VoicePlaybackState.ERROR) {
                                        mainHandler.post {
                                            voiceError = engine.lastError ?: "Piper speech synthesis failed."
                                        }
                                    }
                                },
                            )
                        },
                        enabled = outputEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Test voice") }
                }
                Section.AI_PROVIDERS -> {
                    val aiEnabled = remember(version) { AiAssistantPreferences.isEnabled(context) }
                    ThemedRow(
                        "AI assistant",
                        if (aiEnabled) "Enabled · Uses your active API connection"
                        else "Disabled · Offline commands still work",
                    ) {
                        Switch(
                            checked = aiEnabled,
                            onCheckedChange = { AiAssistantPreferences.setEnabled(context, it) },
                        )
                    }
                    Text(
                        "When enabled, unknown messages and voice transcripts are sent to your selected provider. KOJO handles recognised offline commands locally first. Your provider's billing and data policies apply.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AiProviderSettings()
                }
                Section.ACCESSIBILITY -> AccessibilitySettings()
                Section.GENERAL -> {
                    Link("Notifications", "Open Android notification settings") {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    }
                    ThemedRow("Language", "Unavailable")
                    ThemedRow("Default behaviour", "Unavailable")
                    ThemedRow("Start at boot", "Unavailable")
                }
                Section.ABOUT -> {
                    val info = remember { context.packageManager.getPackageInfo(context.packageName, 0) }
                    ThemedRow("Version", info.versionName ?: "Unknown")
                    ThemedRow("Build", info.longVersionCode.toString())
                    ThemedRow("Project", "github.com/notblazefr/kojo")
                    ThemedRow("Speech technology", "Android SpeechRecognizer and Vosk")
                }
            }
        }
    }
}

@Composable
private fun Link(title: String, detail: String, onClick: () -> Unit) {
    Box(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        ThemedRow(title, detail) { Text("›", fontSize = 22.sp) }
    }
}

@Composable
private fun Choice(title: String, detail: String, selected: Boolean, onSelect: () -> Unit, preview: @Composable () -> Unit) {
    ThemedPanel(Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            preview()
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, fontSize = 16.sp)
                Text(detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(if (selected) "✓" else "○", fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ColumnScope.ThemePicker(prefs: SharedPreferences) {
    val current = LocalKojoSpec.current
    var previewId by rememberSaveable { mutableStateOf(current.id) }
    val preview = KojoThemes.byId(previewId)
    CompositionLocalProvider(LocalKojoSpec provides preview, LocalContentColor provides Color(preview.ink)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(preview.background))
                .border(1.dp, Color(preview.accent).copy(alpha = 0.5f), RoundedCornerShape(24.dp)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Orb(150.dp)
            Text(preview.name, fontSize = 22.sp)
            Text(preview.note, fontSize = 13.sp, color = Color(preview.sub))
            Button(
                { prefs.edit().putString(KojoThemes.KEY_THEME, preview.id).apply() },
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                enabled = preview.id != current.id,
                colors = ButtonDefaults.buttonColors(Color(preview.accent), Color(preview.onAccent)),
            ) { Text(if (preview.id == current.id) "✓ Applied" else "Apply ${preview.name}") }
        }
    }
    KojoThemes.all.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { item ->
                val selected = item.id == previewId
                Column(
                    Modifier.weight(1f).height(88.dp).clip(RoundedCornerShape(16.dp))
                        .background(Color(item.surface))
                        .border(if (selected) 3.dp else 1.dp, Color(item.accent).copy(alpha = if (selected) 1f else 0.4f),
                            RoundedCornerShape(16.dp))
                        .selectable(selected, role = Role.RadioButton) { previewId = item.id }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(if (item.id == current.id) "● ● ✓" else "● ●", color = Color(item.accent))
                    Text(item.name, color = Color(item.ink), fontSize = 13.sp, maxLines = 1)
                }
            }
        }
    }
}