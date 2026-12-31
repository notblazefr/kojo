package com.kojo.voice

import android.content.Context
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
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

class PiperVoiceModelManager(context: Context) {
    private val appContext = context.applicationContext
    private val root = File(appContext.filesDir, "piper-voices")
    private val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val cancelled = AtomicBoolean(false)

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

    fun download(
        quality: PiperVoiceQuality,
        onProgress: (PiperDownloadProgress) -> Unit,
        onComplete: (Result<Unit>) -> Unit,
    ) {
        cancelled.set(false)
        executor.execute {
            val archive = File(root, "${quality.id}.tar.bz2.part")
            val staging = File(root, "${quality.id}.staging")
            try {
                root.mkdirs()
                archive.delete()
                staging.deleteRecursively()
                val connection = java.net.URL(quality.url).openConnection() as java.net.HttpURLConnection
                connection.connectTimeout = 20_000
                connection.readTimeout = 30_000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", "KOJO-Android")
                connection.connect()
                check(connection.responseCode in 200..299) { "Voice download failed (HTTP ${connection.responseCode})." }
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: quality.downloadBytes
                connection.inputStream.use { input ->
                    archive.outputStream().buffered().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var downloaded = 0L
                        var lastPercent = -1
                        while (true) {
                            check(!cancelled.get()) { "Download cancelled." }
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            val progress = PiperDownloadProgress(quality, downloaded, total)
                            if (progress.percent != lastPercent) {
                                lastPercent = progress.percent
                                onProgress(progress)
                            }
                        }
                    }
                }
                connection.disconnect()
                check(archive.length() > 1_000_000L) { "Downloaded voice archive is incomplete." }
                staging.mkdirs()
                extractSafely(archive, staging)
                val modelDir = locateModelDirectory(staging, quality)
                check(modelDir != null) { "Voice archive is missing required Piper model files." }
                val destination = modelDirectory(quality)
                destination.deleteRecursively()
                modelDir.copyRecursively(destination, overwrite = true)
                check(installed(quality)) { "Voice installation validation failed." }
                preferences.edit().putString(KEY_SELECTED, quality.id).apply()
                archive.delete()
                staging.deleteRecursively()
                onProgress(PiperDownloadProgress(quality, total, total))
                onComplete(Result.success(Unit))
            } catch (error: Throwable) {
                archive.delete()
                staging.deleteRecursively()
                onComplete(Result.failure(error))
            }
        }
    }

    fun cancelDownload() { cancelled.set(true) }

    fun modelDirectory(quality: PiperVoiceQuality): File = File(root, quality.directoryName)

    fun createTts(quality: PiperVoiceQuality, numThreads: Int = 1): OfflineTts {
        check(installed(quality)) { "Piper ${quality.label.lowercase()} voice is not installed." }
        val dir = modelDirectory(quality)
        val vits = OfflineTtsVitsModelConfig.builder()
            .setModel(File(dir, quality.modelFile).absolutePath)
            .setTokens(File(dir, "tokens.txt").absolutePath)
            .setDataDir(File(dir, "espeak-ng-data").absolutePath)
            .build()
        val modelConfig = OfflineTtsModelConfig.builder()
            .setVits(vits)
            .setNumThreads(numThreads.coerceIn(1, 2))
            .setDebug(false)
            .build()
        val config = OfflineTtsConfig.builder()
            .setModel(modelConfig)
            .setMaxNumSentences(1)
            .build()
        return OfflineTts(config)
    }

    private fun locateModelDirectory(root: File, quality: PiperVoiceQuality): File? {
        if (File(root, quality.directoryName).isDirectory) return File(root, quality.directoryName)
        return root.walkTopDown().firstOrNull { file ->
            file.isDirectory &&
                File(file, quality.modelFile).isFile &&
                File(file, "tokens.txt").isFile &&
                File(file, "espeak-ng-data").isDirectory
        }
    }

    private fun extractSafely(archive: File, destination: File) {
        val canonicalRoot = destination.canonicalFile
        BZip2CompressorInputStream(archive.inputStream().buffered()).use { bz ->
            TarArchiveInputStream(bz).use { tar ->
                while (true) {
                    check(!cancelled.get()) { "Download cancelled." }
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

    companion object {
        private const val PREFS = "kojo_piper_voice"
        private const val KEY_SELECTED = "selected_quality"
    }
}
