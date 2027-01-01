package com.kojo.voice

import android.content.Context
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.github.csukuangfj.piper.phonemize.piperPhonemizeInitialize
import com.github.csukuangfj.piper.phonemize.piperPhonemizeText
import java.io.File
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream

enum class PiperVoiceQuality(
    val label: String,
    val archiveName: String,
    val downloadBytes: Long,
    val modelFile: String,
) {
    LOW("Low", "vits-piper-en_US-lessac-low.tar.bz2", 67_097_098L, "en_US-lessac-low.onnx"),
    MEDIUM("Medium", "vits-piper-en_US-lessac-medium.tar.bz2", 67_230_653L, "en_US-lessac-medium.onnx"),
    HIGH("High", "vits-piper-en_US-lessac-high.tar.bz2", 115_545_841L, "en_US-lessac-high.onnx");

    val id: String get() = name.lowercase()
    val directoryName: String get() = "vits-piper-en_US-lessac-$id"
    val url: String get() = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$archiveName"
}

data class PiperDownloadProgress(val quality: PiperVoiceQuality, val downloaded: Long, val total: Long) {
    val percent: Int get() = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
}


/** File-level transactional replacement, kept pure so rollback can be unit-tested. */
internal object PiperModelFiles {
    @Synchronized
    fun install(
        staged: File,
        destination: File,
        validate: () -> Boolean,
        activate: () -> Unit = {},
    ) {
        val parent = destination.parentFile ?: error("Model destination has no parent directory.")
        check(parent.mkdirs() || parent.isDirectory) { "Couldn't create model directory." }
        val backup = File(parent, destination.name + ".backup")
        if (backup.exists()) {
            val destinationIsValid = destination.exists() && runCatching(validate).getOrDefault(false)
            if (!destinationIsValid) {
                destination.deleteRecursively()
                check(backup.renameTo(destination)) { "Couldn't restore the previous voice." }
            } else {
                backup.deleteRecursively()
            }
        }
        if (destination.exists()) {
            check(destination.renameTo(backup)) { "Couldn't back up the current voice." }
        }
        try {
            val moved = staged.renameTo(destination) || runCatching {
                staged.copyRecursively(destination, overwrite = true)
                destination.isDirectory
            }.getOrDefault(false)
            check(moved) { "Couldn't install the voice files." }
            check(validate()) { "Installed voice failed final validation." }
            activate()
            backup.deleteRecursively()
        } catch (error: Throwable) {
            destination.deleteRecursively()
            if (backup.exists()) check(backup.renameTo(destination)) {
                "Installation failed and the previous voice could not be restored."
            }
            throw error
        }
    }
}

class PiperVoiceModelManager(context: Context) {
    private val appContext = context.applicationContext
    private val root = File(appContext.filesDir, "piper-voices")
    private val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun installed(quality: PiperVoiceQuality): Boolean {
        val dir = modelDirectory(quality)
        return File(dir, quality.modelFile).isFile &&
            File(dir, "tokens.txt").isFile &&
            File(dir, "espeak-ng-data").isDirectory
    }

    fun installedQualities(): Set<PiperVoiceQuality> =
        PiperVoiceQuality.entries.filter(::installed).toSet()

    fun selectedQuality(): PiperVoiceQuality? =
        preferences.getString(KEY_SELECTED, null)?.let { id ->
            PiperVoiceQuality.entries.firstOrNull { it.id == id && installed(it) }
        }

    fun activate(quality: PiperVoiceQuality): Boolean {
        if (!installed(quality)) return false
        preferences.edit().putString(KEY_SELECTED, quality.id).apply()
        return true
    }

    fun delete(quality: PiperVoiceQuality) {
        modelDirectory(quality).deleteRecursively()
        if (preferences.getString(KEY_SELECTED, null) == quality.id) {
            preferences.edit().remove(KEY_SELECTED).apply()
        }
    }

    fun modelDirectory(quality: PiperVoiceQuality): File = File(root, quality.directoryName)

    fun createTts(quality: PiperVoiceQuality, numThreads: Int = 1): OfflineTts {
        check(installed(quality)) { "Piper ${quality.label.lowercase()} voice is not installed." }
        return createTtsFrom(modelDirectory(quality), quality, numThreads)
    }

    internal fun createTtsFrom(dir: File, quality: PiperVoiceQuality, numThreads: Int = 1): OfflineTts {
        // Sherpa 2.x ignores VITS dataDir. Piper text must be phonemized separately.
        PiperTextPhonemizer.initialize(appContext)
        val vits = OfflineTtsVitsModelConfig(
            model = File(dir, quality.modelFile).absolutePath,
            tokens = File(dir, "tokens.txt").absolutePath,
        )
        val modelConfig = OfflineTtsModelConfig(
            vits = vits,
            numThreads = numThreads.coerceIn(1, 2),
            debug = false,
            provider = "cpu",
        )
        val config = OfflineTtsConfig(
            model = modelConfig,
            maxNumSentences = 1,
        )
        return OfflineTts(config = config)
    }

    internal fun locateModelDirectory(root: File, quality: PiperVoiceQuality): File? {
        if (File(root, quality.directoryName).isDirectory) return File(root, quality.directoryName)
        return root.walkTopDown().firstOrNull { file ->
            file.isDirectory &&
                File(file, quality.modelFile).isFile &&
                File(file, "tokens.txt").isFile &&
                File(file, "espeak-ng-data").isDirectory
        }
    }

    internal fun extractSafely(archive: File, destination: File, isCancelled: () -> Boolean = { false }) {
        val canonicalRoot = destination.canonicalFile
        BZip2CompressorInputStream(archive.inputStream().buffered()).use { bz ->
            TarArchiveInputStream(bz).use { tar ->
                while (true) {
                    check(!isCancelled()) { "Installation cancelled." }
                    val entry = tar.nextTarEntry ?: break
                    val output = File(destination, entry.name).canonicalFile
                    check(output.path.startsWith(canonicalRoot.path + File.separator)) {
                        "Unsafe path in voice archive."
                    }
                    if (entry.isDirectory) {
                        output.mkdirs()
                    } else if (entry.isFile) {
                        output.parentFile?.mkdirs()
                        output.outputStream().buffered().use { stream ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val count = tar.read(buffer)
                                if (count < 0) break
                                stream.write(buffer, 0, count)
                            }
                        }
                    }
                }
            }
        }
    }

    @Synchronized
    fun installVerified(staged: File, quality: PiperVoiceQuality, onStage: (InstallStage) -> Unit = {}) {
        onStage(InstallStage.VALIDATING)
        listOf(quality.modelFile, "tokens.txt").forEach { name ->
            val file = File(staged, name)
            check(file.isFile && file.length() > 0L) { "Missing or empty file: $name" }
        }
        check(File(staged, "espeak-ng-data").isDirectory) { "Missing folder: espeak-ng-data" }

        val engine = createTtsFrom(staged, quality, 1)
        try {
            val phonemes = PiperTextPhonemizer.phonemize(engine, "Ready.")
            val audio = engine.generateWithConfig(
                "",
                GenerationConfig(phonemeCodepoints = phonemes).apply { sid = 0; speed = 1f },
            )
            check(audio.samples.isNotEmpty()) { "Piper loaded the model but produced no audio." }
        } finally {
            engine.release()
        }

        onStage(InstallStage.INSTALLING)
        root.mkdirs()
        val destination = modelDirectory(quality)
        PiperModelFiles.install(
            staged = staged,
            destination = destination,
            validate = { installed(quality) },
            activate = {
                onStage(InstallStage.ACTIVATING)
                val nextRevision = revision() + 1L
                check(
                    preferences.edit()
                        .putString(KEY_SELECTED, quality.id)
                        .putLong(KEY_REVISION, nextRevision)
                        .commit()
                ) { "Couldn't activate the voice." }
            },
        )
    }

    fun revision(): Long = preferences.getLong(KEY_REVISION, 0L)

    companion object {
        private const val PREFS = "kojo_piper_voice"
        private const val KEY_SELECTED = "selected_quality"
        private const val KEY_REVISION = "install_revision"
    }
}


/** Piper's eSpeak frontend is separate from Sherpa ONNX in v2.x. */
internal object PiperTextPhonemizer {
    @Volatile private var initialized = false

    @Synchronized
    fun initialize(context: Context) {
        if (!initialized) {
            piperPhonemizeInitialize(context.applicationContext)
            initialized = true
        }
    }

    fun phonemize(tts: OfflineTts, text: String): Array<IntArray> {
        val language = tts.lang().takeIf { it.isNotBlank() } ?: "en-us"
        val result = piperPhonemizeText(text, language)
            ?: error("Piper couldn't phonemize the text for language $language.")
        return try {
            Array(result.numSentences) { index -> result.getPhonemes(index) }
                .filter { it.isNotEmpty() }
                .toTypedArray()
                .also { check(it.isNotEmpty()) { "Piper returned no phonemes." } }
        } finally {
            result.close()
        }
    }
}
