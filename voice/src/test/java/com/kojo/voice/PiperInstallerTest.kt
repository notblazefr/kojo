package com.kojo.voice

import java.io.File
import java.net.HttpURLConnection
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiperInstallerTest {
    @Test
    fun resumesPartialArchiveWhenServerReturns206() {
        assertTrue(PiperDownloadPolicy.appendPartial(4096L, HttpURLConnection.HTTP_PARTIAL))
        assertEquals(4096L, PiperDownloadPolicy.startingOffset(4096L, HttpURLConnection.HTTP_PARTIAL))
    }

    @Test
    fun restartsFromZeroWhenServerIgnoresRangeAndReturns200() {
        assertFalse(PiperDownloadPolicy.appendPartial(4096L, HttpURLConnection.HTTP_OK))
        assertEquals(0L, PiperDownloadPolicy.startingOffset(4096L, HttpURLConnection.HTTP_OK))
    }

    @Test
    fun reusesCompletedArchive() {
        val root = Files.createTempDirectory("kojo-archive-test").toFile()
        try {
            val archive = File(root, "medium.tar.bz2")
            assertFalse(PiperDownloadPolicy.shouldReuseArchive(archive))
            archive.writeBytes(ByteArray(1_000_001))
            assertTrue(PiperDownloadPolicy.shouldReuseArchive(archive))
            assertTrue(PiperDownloadPolicy.shouldPromoteCompletePartial(archive, 1_000_001L))
            assertFalse(PiperDownloadPolicy.shouldPromoteCompletePartial(archive, 1_000_002L))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun failedValidationRestoresPreviousVoice() {
        val root = Files.createTempDirectory("kojo-rollback-test").toFile()
        try {
            val destination = File(root, "lessac-medium").apply { mkdirs() }
            File(destination, "model.marker").writeText("previous-working-model")
            val staged = File(root, "staged").apply { mkdirs() }
            File(staged, "model.marker").writeText("new-model")
            val result = runCatching {
                PiperModelFiles.install(staged, destination, validate = { false })
            }
            assertTrue(result.isFailure)
            assertEquals("previous-working-model", File(destination, "model.marker").readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun replacingOneVoiceDoesNotDeleteOtherInstalledVoices() {
        val root = Files.createTempDirectory("kojo-import-test").toFile()
        try {
            val low = File(root, "lessac-low").apply { mkdirs() }
            val high = File(root, "lessac-high").apply { mkdirs() }
            File(high, "model.marker").writeText("keep-high")
            val stagedLow = File(root, "staged-low").apply { mkdirs() }
            File(stagedLow, "model.marker").writeText("new-low")

            PiperModelFiles.install(stagedLow, low, validate = { true })

            assertEquals("new-low", File(low, "model.marker").readText())
            assertEquals("keep-high", File(high, "model.marker").readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun duplicateInstallStartIsIgnoredUntilCurrentInstallFinishes() {
        val gate = PiperInstallGate()
        assertTrue(gate.tryStart())
        assertFalse(gate.tryStart())
        gate.finish()
        assertTrue(gate.tryStart())
    }
}
