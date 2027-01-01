package com.kojo.voice

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

enum class InstallStage {
    IDLE, DOWNLOADING, DOWNLOADED, EXTRACTING, VALIDATING, INSTALLING, ACTIVATING,
    COMPLETED, FAILED, CANCELLED
}

data class InstallState(
    val stage: InstallStage = InstallStage.IDLE,
    val quality: PiperVoiceQuality? = null,
    val percent: Int = 0,
    val message: String = "",
)

internal object PiperDownloadPolicy {
    fun shouldReuseArchive(archive: File): Boolean = archive.isFile && archive.length() > 1_000_000L
    fun shouldPromoteCompletePartial(partial: File, expectedBytes: Long): Boolean =
        partial.isFile && expectedBytes > 0L && partial.length() == expectedBytes
    fun appendPartial(existingBytes: Long, responseCode: Int): Boolean =
        existingBytes > 0L && responseCode == HttpURLConnection.HTTP_PARTIAL
    fun startingOffset(existingBytes: Long, responseCode: Int): Long =
        if (responseCode == HttpURLConnection.HTTP_OK) 0L else existingBytes
}

internal class PiperInstallGate {
    @Volatile private var busy = false

    @Synchronized
    fun tryStart(): Boolean {
        if (busy) return false
        busy = true
        return true
    }

    @Synchronized
    fun finish() {
        busy = false
    }

    @Synchronized
    fun isBusy(): Boolean = busy
}

object PiperInstaller {
    private val executor = Executors.newSingleThreadExecutor()
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<(InstallState) -> Unit>()
    private val gate = PiperInstallGate()

    @Volatile var state: InstallState = InstallState()
        private set
    @Volatile var cancelRequested: Boolean = false
        private set

    fun observe(listener: (InstallState) -> Unit): () -> Unit {
        listeners.add(listener)
        listener(state)
        return { listeners.remove(listener) }
    }

    private fun emit(next: InstallState) {
        state = next
        listeners.forEach { listener -> runCatching { listener(next) } }
    }

    fun isRunning(): Boolean = gate.isBusy() && state.stage !in setOf(
        InstallStage.COMPLETED, InstallStage.FAILED, InstallStage.CANCELLED,
    )

    @Synchronized
    fun start(context: Context, quality: PiperVoiceQuality) {
        if (!gate.tryStart()) return
        cancelRequested = false
        emit(InstallState(InstallStage.DOWNLOADING, quality, 0, "Starting Piper installation…"))
        val app = context.applicationContext
        executor.execute {
            try {
                run(app, quality)
                emit(InstallState(InstallStage.COMPLETED, quality, 100, "Voice installed and activated."))
            } catch (error: Throwable) {
                val cancelled = cancelRequested
                emit(
                    if (cancelled) InstallState(InstallStage.CANCELLED, quality, message = "Installation cancelled.")
                    else InstallState(InstallStage.FAILED, quality, message = error.message ?: error.javaClass.simpleName),
                )
            } finally {
                gate.finish()
            }
        }
    }

    @Synchronized
    fun cancel() {
        if (state.stage == InstallStage.DOWNLOADING) cancelRequested = true
    }

    private fun run(context: Context, quality: PiperVoiceQuality) {
        val manager = PiperVoiceModelManager(context)
        val root = File(context.filesDir, "piper-voices").apply { mkdirs() }
        val part = File(root, "${quality.id}.tar.bz2.part")
        val archive = File(root, "${quality.id}.tar.bz2")
        val staging = File(root, "${quality.id}.staging")

        if (!PiperDownloadPolicy.shouldReuseArchive(archive)) {
            if (PiperDownloadPolicy.shouldPromoteCompletePartial(part, quality.downloadBytes)) {
                check(part.renameTo(archive) || run {
                    part.copyTo(archive, overwrite = true)
                    part.delete()
                    archive.isFile
                }) { "Couldn't recover the completed download." }
                emit(InstallState(InstallStage.DOWNLOADED, quality, 100, "Recovered completed download."))
            } else {
                download(quality, part, archive)
            }
        } else {
            emit(InstallState(InstallStage.DOWNLOADED, quality, 100, "Reusing downloaded archive."))
        }

        staging.deleteRecursively()
        check(staging.mkdirs() || staging.isDirectory) { "Couldn't create model staging directory." }
        try {
            emit(InstallState(InstallStage.EXTRACTING, quality, message = "Extracting Piper model…"))
            try {
                manager.extractSafely(archive, staging) { cancelRequested }
            } catch (error: java.io.IOException) {
                // Keep the archive if storage is low; otherwise allow a clean retry of a corrupt archive.
                if (root.usableSpace > 300_000_000L) archive.delete()
                throw error
            }
            check(!cancelRequested) { "Installation cancelled." }
            val model = manager.locateModelDirectory(staging, quality) ?: run {
                archive.delete()
                error("Archive is missing required files: ${quality.modelFile}, tokens.txt and espeak-ng-data/.")
            }
            manager.installVerified(model, quality) { stage ->
                emit(
                    InstallState(
                        stage,
                        quality,
                        message = stage.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() } + "…",
                    )
                )
            }
            archive.delete()
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun download(quality: PiperVoiceQuality, part: File, archive: File) {
        var existing = if (part.isFile) part.length() else 0L
        val connection = URL(quality.url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "KOJO-Android")
        if (existing > 0L) connection.setRequestProperty("Range", "bytes=$existing-")
        try {
            val code = connection.responseCode
            if (code == 416) {
                part.delete()
                error("Saved partial download was rejected by the server. Tap Download to retry.")
            }
            check(code == HttpURLConnection.HTTP_OK || code == HttpURLConnection.HTTP_PARTIAL) {
                "Voice download failed (HTTP $code)."
            }
            existing = PiperDownloadPolicy.startingOffset(existing, code)
            val append = PiperDownloadPolicy.appendPartial(existing, code)
            val contentRangeTotal = connection.getHeaderField("Content-Range")
                ?.substringAfterLast('/')?.toLongOrNull()
            val responseLength = connection.contentLengthLong
            val total = contentRangeTotal
                ?: if (code == HttpURLConnection.HTTP_OK && responseLength > 0L) responseLength
                else quality.downloadBytes.takeIf { it > 0L }
                    ?: if (responseLength > 0L) existing + responseLength else -1L
            var downloaded = existing
            var lastPercent = -1
            connection.inputStream.use { input ->
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        check(!cancelRequested) { "Download cancelled." }
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        val percent = if (total > 0L) (downloaded * 100L / total).toInt().coerceIn(0, 100) else 0
                        if (percent != lastPercent) {
                            lastPercent = percent
                            emit(InstallState(InstallStage.DOWNLOADING, quality, percent, "Downloading…"))
                        }
                    }
                    output.fd.sync()
                }
            }
            check(part.length() > 1_000_000L) { "Downloaded voice archive is incomplete." }
            if (total > 0L) check(part.length() == total) {
                "Download is incomplete. The saved partial file will be reused when you retry."
            }
            check(part.renameTo(archive) || run {
                part.copyTo(archive, overwrite = true)
                part.delete()
                archive.isFile
            }) { "Couldn't save the downloaded archive." }
            emit(InstallState(InstallStage.DOWNLOADED, quality, 100, "Download complete."))
        } finally {
            connection.disconnect()
        }
    }
}

data class ModelImportState(
    val busy: Boolean = false,
    val message: String = "",
    val failed: Boolean = false,
)

object PiperImportStatus {
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<(ModelImportState) -> Unit>()
    @Volatile var state: ModelImportState = ModelImportState()
        private set

    fun observe(listener: (ModelImportState) -> Unit): () -> Unit {
        listeners.add(listener)
        listener(state)
        return { listeners.remove(listener) }
    }

    fun update(next: ModelImportState) {
        state = next
        listeners.forEach { listener -> runCatching { listener(next) } }
    }
}
