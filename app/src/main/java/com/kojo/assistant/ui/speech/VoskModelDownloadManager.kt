package com.kojo.assistant.ui.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

internal object VoskModelDownloadManager {
    private const val MODEL_NAME = "vosk-model-small-en-in-0.4"
    private const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"
    private const val PREFS = "speech_engine_evaluation"
    private const val STATE_KEY = "vosk_model_download_state"
    private const val ERROR_KEY = "vosk_model_download_error"

    @Volatile
    var isDownloading: Boolean = false
        private set

    @Volatile
    var isInstalled: Boolean = false
        private set

    @Volatile
    var status: String = "Checking for the Vosk model…"
        private set

    @Volatile
    var progressPercent: Int = 0
        private set

    @Volatile
    var downloadedBytes: Long = 0L
        private set

    @Volatile
    var totalBytes: Long = -1L
        private set

    fun modelDirectory(context: Context): File =
        File(context.filesDir, "speech-models/$MODEL_NAME")

    @Synchronized
    fun refresh(context: Context) {
        if (isDownloading) return

        val installed = File(modelDirectory(context), "am/final.mdl").isFile
        isInstalled = installed
        if (installed) {
            status = "Indian English model is installed and ready."
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(STATE_KEY, "installed").remove(ERROR_KEY).apply()
            return
        }

        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        when (preferences.getString(STATE_KEY, null)) {
            "downloading" -> status = "The previous download was interrupted. Tap Retry to download again."
            "failed" -> status = "The previous download failed: ${preferences.getString(ERROR_KEY, "unknown error")}. Tap Retry."
            else -> status = "Model not downloaded yet. About 36 MB; extra space is needed while extracting."
        }
    }

    @Synchronized
    fun start(context: Context) {
        refresh(context)
        if (isDownloading || isInstalled) return

        isDownloading = true
        progressPercent = 0
        downloadedBytes = 0L
        totalBytes = -1L
        status = "Connecting to download the Indian English model…"
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(STATE_KEY, "downloading").remove(ERROR_KEY).apply()

        Thread {
            val base = File(context.filesDir, "speech-models")
            val archive = File(base, "$MODEL_NAME.zip.tmp")
            val temporary = File(base, "$MODEL_NAME.tmp")
            val target = modelDirectory(context)
            var connection: HttpURLConnection? = null
            try {
                if (!base.exists() && !base.mkdirs()) error("Couldn't create model storage")
                archive.delete()
                temporary.deleteRecursively()
                if (!temporary.mkdirs()) error("Couldn't prepare temporary model storage")

                connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20000
                    readTimeout = 120000
                    instanceFollowRedirects = true
                }
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    error("Download failed (HTTP ${connection.responseCode})")
                }
                totalBytes = connection.contentLengthLong
                connection.inputStream.use { input ->
                    FileOutputStream(archive).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloadedBytes += count
                            if (totalBytes > 0L) {
                                progressPercent = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                status = "Downloading Vosk model… $progressPercent%"
                            } else {
                                status = "Downloading Vosk model… ${downloadedBytes / (1024 * 1024)} MB"
                            }
                        }
                    }
                }

                Handler(Looper.getMainLooper()).post {
                    progressPercent = 100
                    status = "Download complete. Extracting model files…"
                }
                ZipInputStream(archive.inputStream().buffered()).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val entryName = entry.name.removePrefix("$MODEL_NAME/")
                        if (entryName.isNotBlank()) {
                            val output = File(temporary, entryName)
                            val canonicalRoot = temporary.canonicalPath + File.separator
                            if (!output.canonicalPath.startsWith(canonicalRoot)) error("Invalid model archive path")
                            if (entry.isDirectory) {
                                if (!output.exists() && !output.mkdirs()) error("Couldn't create model folder")
                            } else {
                                output.parentFile?.let { parent ->
                                    if (!parent.exists() && !parent.mkdirs()) error("Couldn't create model folder")
                                }
                                FileOutputStream(output).use { out -> zip.copyTo(out) }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
                if (!File(temporary, "am/final.mdl").isFile) error("Downloaded archive is missing the model files")
                target.deleteRecursively()
                if (!temporary.renameTo(target)) error("Couldn't install the downloaded model")
                archive.delete()

                Handler(Looper.getMainLooper()).post {
                    isInstalled = true
                    isDownloading = false
                    progressPercent = 100
                    status = "Indian English model downloaded, installed, and verified."
                    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putString(STATE_KEY, "installed").remove(ERROR_KEY).apply()
                }
            } catch (error: Exception) {
                archive.delete()
                temporary.deleteRecursively()
                val message = error.message ?: "unknown error"
                Handler(Looper.getMainLooper()).post {
                    isInstalled = false
                    isDownloading = false
                    progressPercent = 0
                    status = "Model download failed: $message. Check Wi-Fi and storage, then retry."
                    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putString(STATE_KEY, "failed").putString(ERROR_KEY, message).apply()
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }
}
