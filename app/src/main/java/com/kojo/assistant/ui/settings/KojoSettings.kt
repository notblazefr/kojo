package com.kojo.assistant.ui.settings

import com.kojo.assistant.service.FloatingButtonType
import com.kojo.voice.KojoVoiceEngine
import com.kojo.voice.VoicePreferences
import com.kojo.voice.VoiceSettings
import com.kojo.voice.VoiceMode
import com.kojo.voice.PiperVoiceModelManager
import com.kojo.voice.PiperVoiceQuality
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
import com.kojo.assistant.service.IslandAnimation
import com.kojo.assistant.service.KojoIslandView
import com.kojo.assistant.ui.navigation.KojoBottomBar
import com.kojo.assistant.ui.navigation.KojoTab
import com.kojo.assistant.ui.theme.*
import com.kojo.assistant.ui.v2.*

private enum class Section(val title: String, val parent: String?) {
    HUB("Settings", null), CUSTOM("Customisation", "HUB"), THEMES("Themes", "CUSTOM"),
    ORB("Orb", "CUSTOM"), BUTTON("Floating button type", "CUSTOM"), ISLAND("Island animation", "CUSTOM"), ASSISTANT("Assistant", "HUB"),
    GENERAL("General", "HUB"), VOICE("Voice", "ASSISTANT"), ABOUT("About KOJO", "HUB")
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
                    Link("Permissions", "Microphone, overlay, contacts, phone", onOpenPermissions)
                    Link("General", "Notifications and app settings") { section = Section.GENERAL }
                    Link("About KOJO", "Version and credits") { section = Section.ABOUT }
                }
                Section.CUSTOM -> {
                    Link("Theme", LocalKojoSpec.current.name) { section = Section.THEMES }
                    Link("Orb", rememberOrbStyle().title) { section = Section.ORB }
                    val buttonType = remember(version) { FloatingButtonType.current(context) }
                    Link("Floating button type", buttonType.title) { section = Section.BUTTON }
                    val island = remember(version) { IslandAnimation.current(context) }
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
                    val current = remember(version) { IslandAnimation.current(context) }
                    Text("Applies the next time the island appears.", fontSize = 13.sp)
                    IslandAnimation.entries.forEach { kind ->
                        Choice(kind.title, kind.detail, kind == current,
                            { prefs.edit().putString(IslandAnimation.KEY, kind.name).apply() }) {}
                        key(kind, version) {
                            AndroidView(
                                factory = { KojoIslandView(it, kind).apply { setStatus("Listening…", true, "listening") } },
                                modifier = Modifier.size(250.dp, 48.dp).align(Alignment.CenterHorizontally),
                            )
                        }
                    }
                }
                Section.ASSISTANT -> {
                    ThemedRow("Floating assistant", if (kojoEnabled) "Active" else "Disabled") {
                        Switch(kojoEnabled, onToggleKojo)
                    }
                    Link("Voice engine", "Neutral voice · Natural speaking · Hybrid output") { section = Section.VOICE }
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
                                VoiceMode.valueOf(prefs.getString(VoicePreferences.KEY_MODE, VoiceMode.DEVICE.name) ?: VoiceMode.DEVICE.name)
                            }.getOrDefault(VoiceMode.DEVICE)
                        )
                    }
                    val piperModels = remember(context) { PiperVoiceModelManager(context) }
                    var modelRevision by remember { mutableIntStateOf(0) }
                    var backupBusy by remember { mutableStateOf(false) }
                    var backupStatus by remember { mutableStateOf("") }
                    var showExportPicker by remember { mutableStateOf(false) }
                    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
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
                            backupBusy = true
                            backupStatus = "Importing model backup…"
                            Thread {
                                val result = runCatching { KojoModelBackupManager.importAll(context, uri) }
                                mainHandler.post {
                                    backupBusy = false
                                    backupStatus = result.fold(
                                        { count ->
                                            modelRevision++
                                            piperModels.selectedQuality()?.let {
                                                prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.PIPER.name).apply()
                                                voiceMode = VoiceMode.PIPER
                                            }
                                            com.kojo.assistant.ui.speech.VoskModelDownloadManager.refresh(context)
                                            "Import complete: $count model files restored."
                                        },
                                        { "Import failed: ${it.message ?: "Unknown error"}" },
                                    )
                                }
                            }.start()
                        }
                    }
                    var downloadingQuality by remember { mutableStateOf<PiperVoiceQuality?>(null) }
                    var downloadPercent by remember { mutableIntStateOf(0) }
                    var downloadError by remember { mutableStateOf("") }
                    var speed by remember(version) {
                        mutableFloatStateOf(prefs.getFloat(VoicePreferences.KEY_RATE, 1f))
                    }
                    var pitch by remember(version) {
                        mutableFloatStateOf(prefs.getFloat(VoicePreferences.KEY_PITCH, 1f))
                    }
                    ThemedRow("Voice output", "Allow KOJO to speak responses") {
                        Switch(outputEnabled, { prefs.edit().putBoolean(VoicePreferences.KEY_ENABLED, it).apply() })
                    }
                    ThemedRow("Auto-speak responses", "Speak completed responses automatically") {
                        Switch(autoSpeak, { prefs.edit().putBoolean(VoicePreferences.KEY_AUTO_SPEAK, it).apply() })
                    }
                    Text("Voice engine", style = MaterialTheme.typography.titleMedium)
                    Choice("Device voice", "Use the voice installed on this Android device",
                        voiceMode == VoiceMode.DEVICE, {
                            voiceMode = VoiceMode.DEVICE
                            prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.DEVICE.name).apply()
                        }) {}
                    Choice("Downloaded Piper voice",
                        "Use KOJO's downloaded neural voice; device voice is used automatically if Piper fails",
                        voiceMode == VoiceMode.PIPER, {
                            voiceMode = VoiceMode.PIPER
                            prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.PIPER.name).apply()
                        }) {}
                    Text("Model backup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Export or restore downloaded Piper voices and the Vosk speech-recognition model in one ZIP file. This lets you move models between KOJO installs without downloading them again.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showExportPicker = true },
                            enabled = !backupBusy,
                            modifier = Modifier.weight(1f),
                        ) { Text("Export models") }
                        Button(
                            onClick = { importBackup.launch(arrayOf("application/zip", "application/x-tar", "application/x-bzip2", "application/x-bzip", "application/octet-stream")) },
                            enabled = !backupBusy,
                            modifier = Modifier.weight(1f),
                        ) { Text("Import models") }
                    }
                    if (showExportPicker) {
                        val installedPiper = piperModels.installedQualities()
                        val activePiper = piperModels.selectedQuality()
                        val voskInstalled = java.io.File(context.filesDir, "speech-models/vosk-model-small-en-in-0.4/am/final.mdl").isFile
                        AlertDialog(
                            onDismissRequest = { showExportPicker = false },
                            title = { Text("KOJO downloaded files") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("These are the model files currently stored by KOJO. Export creates one ZIP backup containing the installed models below.")
                                    if (installedPiper.isEmpty() && !voskInstalled) Text("No supported downloaded models found.")
                                    installedPiper.sortedBy { it.ordinal }.forEach { quality ->
                                        val active = quality == activePiper
                                        Text("Piper ${quality.label} · ${if (active) "Currently active" else "Downloaded"}")
                                    }
                                    if (voskInstalled) Text("Vosk English (India) · Downloaded")
                                }
                            },
                            confirmButton = {
                                TextButton(
                                    enabled = !backupBusy && (installedPiper.isNotEmpty() || voskInstalled),
                                    onClick = {
                                        showExportPicker = false
                                        exportBackup.launch("KOJO-models-backup.zip")
                                    },
                                ) { Text("Choose export location") }
                            },
                            dismissButton = { TextButton(onClick = { showExportPicker = false }) { Text("Cancel") } },
                        )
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
                        "Download a neural voice directly into KOJO. It works offline and is selected automatically after installation. Only one quality is needed.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PiperVoiceQuality.entries.forEach { quality ->
                        val installed = remember(modelRevision) { piperModels.installed(quality) }
                        val selected = remember(modelRevision) { piperModels.selectedQuality() == quality }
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
                            if (downloadingQuality == quality) {
                                LinearProgressIndicator(
                                    progress = { downloadPercent / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text("Downloading… $downloadPercent%", fontSize = 12.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        downloadingQuality = quality
                                        downloadPercent = 0
                                        downloadError = ""
                                        piperModels.download(
                                            quality,
                                            onProgress = { progress ->
                                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                                    downloadPercent = progress.percent
                                                }
                                            },
                                            onComplete = { result ->
                                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                                    downloadingQuality = null
                                                    result.onSuccess {
                                                        prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.PIPER.name).apply()
                                                        voiceMode = VoiceMode.PIPER
                                                        modelRevision++
                                                    }.onFailure { error ->
                                                        downloadError = error.message ?: "Voice download failed."
                                                    }
                                                }
                                            },
                                        )
                                    },
                                    enabled = downloadingQuality == null && !installed,
                                ) { Text(if (installed) "Downloaded" else if (downloadingQuality == quality) "Downloading" else "Download") }
                                if (installed && !selected) {
                                    OutlinedButton(
                                        onClick = {
                                            piperModels.activate(quality)
                                            prefs.edit().putString(VoicePreferences.KEY_MODE, VoiceMode.PIPER.name).apply()
                                            voiceMode = VoiceMode.PIPER
                                            modelRevision++
                                        },
                                        enabled = downloadingQuality == null,
                                    ) { Text("Apply") }
                                }
                                if (installed) {
                                    OutlinedButton(
                                        onClick = {
                                            piperModels.delete(quality)
                                            modelRevision++
                                        },
                                        enabled = downloadingQuality == null,
                                    ) { Text("Delete") }
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                    if (downloadError.isNotBlank()) {
                        Text(downloadError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                    Text(
                        piperModels.selectedQuality()?.let { "Active offline voice: Lessac · ${it.label}" }
                            ?: "No Piper voice installed. Download a model to use Piper.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ThemedRow("Active voice",
                        if (voiceMode == VoiceMode.PIPER && piperModels.selectedQuality() != null)
                            "Piper · Lessac · " + piperModels.selectedQuality()!!.label
                        else "Android device voice")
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
                        "Piper models run locally on your phone. If the selected model fails, KOJO automatically switches that response to the Android device voice.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            engine.speak(
                                "Hello. I'm KOJO. Your voice engine is ready.",
                                VoiceSettings(
                                    enabled = outputEnabled,
                                    autoSpeak = autoSpeak,
                                    voiceMode = voiceMode,
                                    speechRate = speed,
                                    pitch = pitch,
                                ),
                            )
                        },
                        enabled = outputEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Test voice") }
                }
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