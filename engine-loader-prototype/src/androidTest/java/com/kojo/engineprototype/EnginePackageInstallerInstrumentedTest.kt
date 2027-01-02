package com.kojo.engineprototype

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class EnginePackageInstallerInstrumentedTest {
    @Test
    fun installsAuthenticatedPackageAtomically() {
        val fixture = fixture()
        val destination = EnginePackageInstaller().install(
            fixture.archive, fixture.root, fixture.keyPair.public
        )
        assertTrue(destination.isDirectory)
        assertTrue(File(destination, "manifest.json").isFile)
        assertTrue(File(destination, "manifest.sig").isFile)
        assertTrue(File(destination, "plugin.dex").readBytes().contentEquals(fixture.dex))
        assertTrue(File(destination, "lib/arm64-v8a/libfixture.so").readBytes().contentEquals(fixture.library))
        assertTrue(File(destination, "assets/espeak-ng-data/phontab").readBytes().contentEquals(fixture.asset))
    }

    @Test
    fun rejectsTamperedManifestSignatureBeforePublishing() {
        val fixture = fixture(tamperSignature = true)
        expectRejected(fixture)
    }

    @Test
    fun rejectsUndeclaredPayloadAndCleansStagingDirectory() {
        expectRejected(fixture(extraEntry = true))
    }

    @Test
    fun rejectsMissingDeclaredPayloadWithoutPublishing() {
        expectRejected(fixture(missingAsset = true))
    }

    @Test
    fun rejectsPayloadHashMismatchWithoutPublishing() {
        expectRejected(fixture(corruptAsset = true))
    }

    private data class Fixture(
        val root: File,
        val archive: File,
        val keyPair: KeyPair,
        val dex: ByteArray,
        val library: ByteArray,
        val asset: ByteArray,
    )

    private fun fixture(
        extraEntry: Boolean = false,
        tamperSignature: Boolean = false,
        missingAsset: Boolean = false,
        corruptAsset: Boolean = false,
    ): Fixture {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, "installer-test-${System.nanoTime()}").apply { mkdirs() }
        val dex = byteArrayOf(1, 2, 3, 4)
        val library = byteArrayOf(5, 6, 7, 8)
        val asset = byteArrayOf(9, 10, 11, 12)
        fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256")
            .digest(bytes).joinToString("") { "%02x".format(it) }

        val manifestJson = JSONObject()
            .put("schemaVersion", 1)
            .put("engineId", "installer-fixture")
            .put("engineVersion", "1.0")
            .put("entryPoint", "com.kojo.fixture.Plugin")
            .put("hostApiVersion", KojoEngineApi.VERSION)
            .put("supportedAbis", org.json.JSONArray().put("arm64-v8a"))
            .put("dexFile", "plugin.dex")
            .put("dexSha256", hash(dex))
            .put("nativeDirectory", "lib/arm64-v8a")
            .put("nativeLibraries", JSONObject().put("libfixture.so", hash(library)))
            .put("assetsDirectory", "assets")
            .put("assetFiles", JSONObject().put("espeak-ng-data/phontab", hash(asset)))
            .toString().toByteArray(Charsets.UTF_8)
        val manifest = EnginePackageManifestParser.parse(manifestJson)
        val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val signer = Signature.getInstance("SHA256withECDSA").apply {
            initSign(keyPair.private)
            update(EnginePackageSignatureVerifier.canonicalBytes(manifest))
        }
        val signature = signer.sign().also {
            if (tamperSignature) it[it.lastIndex] = (it.last().toInt() xor 0x01).toByte()
        }
        val archiveBytes = ByteArrayOutputStream()
        ZipOutputStream(archiveBytes).use { zip ->
            fun add(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            add("manifest.json", manifestJson)
            add("manifest.sig", signature)
            add("plugin.dex", dex)
            add("lib/arm64-v8a/libfixture.so", library)
            if (!missingAsset) {
                val packagedAsset = if (corruptAsset) asset + byteArrayOf(99) else asset
                add("assets/espeak-ng-data/phontab", packagedAsset)
            }
            if (extraEntry) add("payload-not-in-manifest.bin", byteArrayOf(42))
        }
        val archive = File(root, "package.zip").apply { writeBytes(archiveBytes.toByteArray()) }
        return Fixture(root, archive, keyPair, dex, library, asset)
    }

    private fun expectRejected(fixture: Fixture) {
        try {
            EnginePackageInstaller().install(fixture.archive, fixture.root, fixture.keyPair.public)
            throw AssertionError("Invalid engine package must be rejected.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(
                "Rejected install must not publish any engine package.",
                fixture.root.listFiles().orEmpty().none { it.name.startsWith("engine-") }
            )
            assertTrue(
                "Rejected install must clean its staging directory.",
                fixture.root.listFiles().orEmpty().none { it.name.startsWith(".engine-staging-") }
            )
        }
    }
}
