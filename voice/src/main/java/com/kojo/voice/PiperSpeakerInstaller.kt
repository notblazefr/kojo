package com.kojo.voice

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class PiperSpeakerInstallState(
    val speaker: PiperSpeaker? = null,
    val stage: InstallStage = InstallStage.IDLE,
    val percent: Int = 0,
    val message: String = "",
)

object PiperSpeakerInstaller {
    private val executor = Executors.newSingleThreadExecutor()
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<(PiperSpeakerInstallState) -> Unit>()
    private val busy = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)
    @Volatile var state = PiperSpeakerInstallState()
        private set

    fun observe(listener: (PiperSpeakerInstallState) -> Unit): () -> Unit {
        listeners.add(listener)
        listener(state)
        return { listeners.remove(listener) }
    }

    private fun emit(next: PiperSpeakerInstallState) {
        state = next
        listeners.forEach { runCatching { it(next) } }
    }

    fun start(context: Context, speaker: PiperSpeaker) {
        if (!busy.compareAndSet(false, true)) return
        cancelled.set(false)
        emit(PiperSpeakerInstallState(speaker, InstallStage.DOWNLOADING, 0, "Starting download…"))
        val app = context.applicationContext
        executor.execute {
            val root = File(app.filesDir, "piper-voices").apply { mkdirs() }
            val archive = File(root, speaker.archiveName)
            val part = File(root, speaker.archiveName + ".part")
            val staging = File(root, speaker.directoryName + ".staging")
            try {
                if (archive.isFile && archive.length() != speaker.archiveBytes) archive.delete()
                if (!archive.isFile) {
                    if (part.isFile && part.length() == speaker.archiveBytes) {
                        emit(PiperSpeakerInstallState(speaker, InstallStage.DOWNLOADED, 100, "Recovered completed download."))
                    } else {
                        download(speaker, part)
                    }
                    check(part.length() == speaker.archiveBytes) { "Downloaded archive size does not match the release asset." }
                    check(part.renameTo(archive) || run {
                        part.copyTo(archive, overwrite = true)
                        part.delete()
                        archive.isFile
                    }) { "Couldn't save the voice archive." }
                }
                emit(PiperSpeakerInstallState(speaker, InstallStage.DOWNLOADED, 100, "Download complete."))
                staging.deleteRecursively()
                check(staging.mkdirs() || staging.isDirectory) { "Couldn't create staging directory." }
                emit(PiperSpeakerInstallState(speaker, InstallStage.EXTRACTING, 0, "Extracting model…"))
                PiperVoiceModelManager(app).extractSafely(archive, staging) { cancelled.get() }
                check(!cancelled.get()) { "Installation cancelled." }
                val manager = PiperVoiceModelManager(app)
                val model = manager.locateSpeakerDirectory(staging, speaker)
                    ?: error("Archive is missing the expected model, tokens.txt or espeak-ng-data.")
                manager.installVerified(model, speaker) { stage ->
                    emit(PiperSpeakerInstallState(speaker, stage, 0, stage.name.lowercase().replace('_', ' ') + "…"))
                }
                archive.delete()
                emit(PiperSpeakerInstallState(speaker, InstallStage.COMPLETED, 100, "Installed and activated."))
            } catch (error: Throwable) {
                val wasCancelled = cancelled.get()
                emit(PiperSpeakerInstallState(
                    speaker,
                    if (wasCancelled) InstallStage.CANCELLED else InstallStage.FAILED,
                    message = if (wasCancelled) "Installation cancelled." else error.message ?: error.javaClass.simpleName,
                ))
            } finally {
                staging.deleteRecursively()
                busy.set(false)
            }
        }
    }

    fun cancel() {
        cancelled.set(true)
    }

    private fun download(speaker: PiperSpeaker, part: File) {
        var existing = if (part.isFile) part.length() else 0L
        val connection = URL(speaker.url).openConnection() as HttpURLConnection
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
            val append = existing > 0L && code == HttpURLConnection.HTTP_PARTIAL
            if (code == HttpURLConnection.HTTP_OK) existing = 0L
            val total = connection.getHeaderField("Content-Range")
                ?.substringAfterLast('/')?.toLongOrNull()
                ?: if (code == HttpURLConnection.HTTP_OK && connection.contentLengthLong > 0L)
                    connection.contentLengthLong else speaker.archiveBytes
            var downloaded = existing
            var lastPercent = -1
            connection.inputStream.use { input ->
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        check(!cancelled.get()) { "Installation cancelled." }
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        val percent = (downloaded * 100L / total).toInt().coerceIn(0, 100)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            emit(PiperSpeakerInstallState(speaker, InstallStage.DOWNLOADING, percent, "Downloading…"))
                        }
                    }
                    output.fd.sync()
                }
            }
            check(part.length() == speaker.archiveBytes) {
                "Download is incomplete. The saved partial file will be reused when you retry."
            }
        } finally {
            connection.disconnect()
        }
    }
}
