package com.kojo.assistant.ui.settings

import android.content.Context
import android.net.Uri
import com.kojo.voice.PiperVoiceModelManager
import com.kojo.voice.PiperVoiceQuality
import com.kojo.voice.PiperSpeaker
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

/** Portable backup of all models KOJO currently downloads, using the Storage Access Framework. */
internal object KojoModelBackupManager {
    private const val PIPER_ROOT = "piper-voices"
    private const val SPEECH_ROOT = "speech-models"
    private const val MANIFEST = "kojo-model-backup.txt"
    private const val MAX_ENTRIES = 20_000

    fun exportAll(context: Context, destination: Uri): Int {
        val roots = listOf(
            PIPER_ROOT to File(context.filesDir, PIPER_ROOT),
            SPEECH_ROOT to File(context.filesDir, SPEECH_ROOT),
        ).filter { (_, dir) -> dir.isDirectory && dir.walkTopDown().any { it.isFile } }
        require(roots.isNotEmpty()) { "There are no downloaded models to export." }
        val output = context.contentResolver.openOutputStream(destination, "wt")
            ?: error("Couldn't open the selected export destination.")
        var exportedFiles = 0
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write("KOJO model backup v1\n".toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            roots.forEach { (archiveRoot, directory) ->
                val base = directory.canonicalFile
                base.walkTopDown().forEach { file ->
                    if (file.isFile) {
                        val relative = file.relativeTo(base).invariantSeparatorsPath
                        zip.putNextEntry(ZipEntry("$archiveRoot/$relative"))
                        file.inputStream().buffered().use { it.copyTo(zip) }
                        zip.closeEntry()
                        exportedFiles++
                    }
                }
            }
        }
        return exportedFiles
    }

    fun importAll(context: Context, source: Uri): Int {
        val stagingRoot = File(context.cacheDir, "kojo-model-import-${System.nanoTime()}")
        val piperStage = File(stagingRoot, PIPER_ROOT)
        val speechStage = File(stagingRoot, SPEECH_ROOT)
        var importedFiles = 0
        var hasManifest = false
        try {
            stagingRoot.mkdirs()
            val input = context.contentResolver.openInputStream(source)
                ?: error("Couldn't open the selected model file.")
            BufferedInputStream(input).use { buffered ->
                buffered.mark(4)
                val signature = ByteArray(4)
                val read = buffered.read(signature)
                buffered.reset()
                val isZip = read >= 2 && signature[0] == 'P'.code.toByte() && signature[1] == 'K'.code.toByte()
                if (isZip) {
                    ZipInputStream(buffered).use { zip ->
                        var entryCount = 0
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            entryCount++
                            require(entryCount <= MAX_ENTRIES) { "Backup contains too many files." }
                            val rawName = entry.name.replace('\\', '/')
                            if (rawName == MANIFEST) {
                                hasManifest = true
                                zip.closeEntry()
                                continue
                            }
                            // Accept KOJO backup paths, raw Piper model-folder ZIPs, and
                            // older KOJO exports that embedded the device's private path.
                            val name = normalizeLegacyBackupEntry(rawName)
                            requireSafeArchiveName(name, "Backup contains an unsafe file path.")
                            val parts = name.split('/').filter { it.isNotBlank() && it != "." }
                            val rootName = parts.firstOrNull().orEmpty()
                            val isKojoRoot = rootName == PIPER_ROOT || rootName == SPEECH_ROOT
                            val isRawPiper = rootName.startsWith("vits-piper-en_US-")
                            val isStandalonePiperFile = parts.any {
                                it.endsWith(".onnx", ignoreCase = true) || it.endsWith(".onnx.json", ignoreCase = true)
                            } && !isKojoRoot && !isRawPiper
                            require(isKojoRoot || isRawPiper || isStandalonePiperFile) {
                                "This ZIP is not a KOJO backup or supported Piper model ZIP. Entry: '${name.take(180)}'"
                            }
                            val relative = if (isKojoRoot) parts.drop(1).joinToString("/") else parts.joinToString("/")
                            if (relative.isNotBlank() && !entry.isDirectory) {
                                val root = if (rootName == SPEECH_ROOT) speechStage else piperStage
                                val target = safeChild(root, relative, "Backup contains an unsafe file path.")
                                target.parentFile?.mkdirs()
                                target.outputStream().buffered().use { zip.copyTo(it) }
                                importedFiles++
                            }
                            zip.closeEntry()
                        }
                    }
                } else {
                    val isBzip2 = read >= 3 && signature[0] == 'B'.code.toByte() && signature[1] == 'Z'.code.toByte() && signature[2] == 'h'.code.toByte()
                    val tarStream = if (isBzip2) BZip2CompressorInputStream(buffered, true) else buffered
                    TarArchiveInputStream(tarStream).use { tar ->
                        var entryCount = 0
                        while (true) {
                            val entry = tar.nextTarEntry ?: break
                            entryCount++
                            require(entryCount <= MAX_ENTRIES) { "Model archive contains too many files." }
                            val name = entry.name.replace('\\', '/')
                            requireSafeArchiveName(name, "Archive contains an unsafe file path.")
                            if (!entry.isDirectory) {
                                val parts = name.split('/').filter { it.isNotBlank() }
                                val piperIndex = parts.indexOfFirst { it.startsWith("vits-piper-en_US-") }
                                require(piperIndex >= 0 && parts.size > piperIndex + 1) {
                                    "Unsupported TAR archive. Select a Piper .tar.bz2 model archive."
                                }
                                val root = piperStage
                                val relative = parts.drop(piperIndex).joinToString("/")
                                val target = safeChild(root, relative, "Archive contains an unsafe file path.")
                                target.parentFile?.mkdirs()
                                target.outputStream().buffered().use { tar.copyTo(it) }
                                importedFiles++
                            }
                        }
                    }
                }
            }
            require(hasManifest || importedFiles > 0) { "This file is not a supported KOJO ZIP or Piper TAR archive." }
            require(importedFiles > 0) { "The backup doesn't contain any model files." }
            val qualityDirectories = PiperVoiceQuality.entries.mapNotNull { quality ->
                File(piperStage, quality.directoryName).takeIf { it.isDirectory }?.let { quality to it }
            }
            val speakerDirectories = PiperSpeaker.entries.mapNotNull { speaker ->
                if (speaker == PiperSpeaker.LESSAC && qualityDirectories.any { it.first == PiperVoiceQuality.MEDIUM }) {
                    null // Legacy Medium Lessac and the new speaker entry share the same model folder.
                } else {
                    File(piperStage, speaker.directoryName).takeIf { it.isDirectory }?.let { speaker to it }
                }
            }
            val hasPiperFiles = piperStage.exists() && piperStage.walkTopDown().any { file ->
                file.isFile && (file.name.endsWith(".onnx", true) || file.name == "tokens.txt")
            }
            val speechValid = File(speechStage, "vosk-model-small-en-in-0.4/am/final.mdl").isFile
            require(qualityDirectories.isNotEmpty() || speakerDirectories.isNotEmpty() || speechValid || hasPiperFiles) {
                if (hasPiperFiles) {
                    "Piper import is incomplete. Each supported Piper voice folder must contain its matching .onnx file, tokens.txt and espeak-ng-data/."
                } else {
                    "No supported Piper or Vosk model was found in this backup."
                }
            }

            // Restore Vosk independently before reporting any Piper import errors.
            if (speechValid) {
                replaceDirectory(speechStage, File(context.filesDir, SPEECH_ROOT))
                context.getSharedPreferences("speech_engine_evaluation", Context.MODE_PRIVATE)
                    .edit().putString("vosk_model_download_state", "installed")
                    .remove("vosk_model_download_error").apply()
            }

            if (hasPiperFiles && qualityDirectories.isEmpty() && speakerDirectories.isEmpty()) {
                error("This standalone Piper .onnx pair is not supported. Import a complete voice folder containing the matching .onnx file, tokens.txt and espeak-ng-data/.")
            }

            if (qualityDirectories.isNotEmpty() || speakerDirectories.isNotEmpty()) {
                val manager = PiperVoiceModelManager(context)
                val errors = mutableListOf<String>()
                var installed = 0
                qualityDirectories.forEach { (quality, directory) ->
                    runCatching { manager.installVerified(directory, quality) }
                        .onSuccess { installed++ }
                        .onFailure { errors += "${quality.label}: ${it.message ?: "invalid model"}" }
                }
                speakerDirectories.forEach { (speaker, directory) ->
                    runCatching { manager.installVerified(directory, speaker) }
                        .onSuccess { installed++ }
                        .onFailure { errors += "${speaker.label}: ${it.message ?: "invalid model"}" }
                }
                check(errors.isEmpty()) {
                    "Installed $installed Piper voice(s). Rejected: ${errors.joinToString("; ")}"
                }
            }
            return importedFiles
        } finally {
            stagingRoot.deleteRecursively()
        }
    }


    /**
     * Older KOJO exports could contain absolute-device paths prefixed by traversal
     * segments after piper-voices/. Recover only the known KOJO app-private layout:
     * piper-voices/../../.../user/0/com.kojo.assistant/files/piper-voices/<model>.
     * The device path is discarded; only the model-relative suffix is ever extracted.
     */
    private fun normalizeLegacyBackupEntry(rawName: String): String {
        val normalized = rawName.replace('\\', '/')
        if (!normalized.startsWith("$PIPER_ROOT/") || !normalized.contains("/../")) return normalized
        val marker = "/user/0/com.kojo.assistant/files/$PIPER_ROOT/"
        val markerIndex = normalized.lastIndexOf(marker)
        require(markerIndex >= 0) {
            "Backup contains an unsafe file path. Entry: '${normalized.take(180)}'"
        }
        val suffix = normalized.substring(markerIndex + marker.length)
        require(suffix.isNotBlank() && suffix.split('/').none { it == ".." || it.isBlank() || it == "." }) {
            "Backup contains an unsafe file path. Entry: '${normalized.take(180)}'"
        }
        return "$PIPER_ROOT/$suffix"
    }

    /** Normalize harmless redundant path segments while rejecting traversal and absolute paths. */
    private fun requireSafeArchiveName(name: String, errorMessage: String) {
        val reason = "$errorMessage Entry: '${name.take(180)}'"
        require(name.isNotBlank() && !name.startsWith("/")) { reason }
        require(!name.contains(0.toChar()) && !name.split('/').any { it == ".." }) { reason }
        require(!Regex("^[A-Za-z]:").containsMatchIn(name)) { reason }
    }

    private fun safeChild(root: File, relativePath: String, errorMessage: String): File {
        val reason = "$errorMessage Entry: '${relativePath.take(180)}'"
        val parts = relativePath.split('/').filter { it.isNotBlank() && it != "." }
        require(parts.isNotEmpty() && parts.none { it == ".." || it.contains(0.toChar()) }) { reason }
        val canonicalRoot = root.canonicalFile
        val target = File(canonicalRoot, parts.joinToString("/")).canonicalFile
        require(target.path.startsWith(canonicalRoot.path + File.separator)) { reason }
        return target
    }

    private fun replaceDirectory(staged: File, destination: File) {
        val backup = File(destination.parentFile, destination.name + ".import-backup")
        if (backup.exists()) {
            if (!destination.exists()) {
                check(backup.renameTo(destination)) { "Couldn't restore previous ${destination.name} files." }
            } else {
                backup.deleteRecursively()
            }
        }
        if (destination.exists() && !destination.renameTo(backup)) {
            error("Couldn't safely back up existing ${destination.name} files.")
        }
        val installed = staged.renameTo(destination) || runCatching {
            staged.copyRecursively(destination, overwrite = true)
            destination.isDirectory
        }.getOrDefault(false)
        if (!installed) {
            destination.deleteRecursively()
            if (backup.exists()) backup.renameTo(destination)
            error("Couldn't install imported ${destination.name} files.")
        }
        backup.deleteRecursively()
    }
}
