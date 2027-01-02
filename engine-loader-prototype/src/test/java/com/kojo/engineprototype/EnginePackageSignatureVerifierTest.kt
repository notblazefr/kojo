package com.kojo.engineprototype

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnginePackageSignatureVerifierTest {
    @Test
    fun acceptsManifestSignedByTrustedEcPublisher() {
        val publisher = keyPair()
        val manifest = manifest()
        assertTrue(
            EnginePackageSignatureVerifier.verify(
                manifest,
                sign(manifest, publisher),
                publisher.public,
            ),
        )
    }

    @Test
    fun rejectsManifestChangedAfterSigning() {
        val publisher = keyPair()
        val original = manifest()
        val signature = sign(original, publisher)
        val modified = original.copy(entryPoint = "com.attacker.Payload")

        assertFalse(
            EnginePackageSignatureVerifier.verify(modified, signature, publisher.public),
        )
    }

    @Test
    fun rejectsEngineIdentityChangedAfterSigning() {
        val publisher = keyPair()
        val original = manifest()
        val signature = sign(original, publisher)
        val modified = original.copy(engineId = "attacker-engine", engineVersion = "999")

        assertFalse(
            EnginePackageSignatureVerifier.verify(modified, signature, publisher.public),
        )
    }

    @Test
    fun rejectsSignatureFromDifferentPublisher() {
        val signer = keyPair()
        val otherPublisher = keyPair()
        val manifest = manifest()

        assertFalse(
            EnginePackageSignatureVerifier.verify(
                manifest,
                sign(manifest, signer),
                otherPublisher.public,
            ),
        )
    }

    @Test
    fun rejectsEmptyOrCorruptedSignatures() {
        val publisher = keyPair()
        val manifest = manifest()
        val valid = sign(manifest, publisher)

        assertFalse(
            EnginePackageSignatureVerifier.verify(manifest, byteArrayOf(), publisher.public),
        )
        val corrupted = valid.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 0x01).toByte() }
        assertFalse(
            EnginePackageSignatureVerifier.verify(manifest, corrupted, publisher.public),
        )
    }

    @Test
    fun rejectsAssetInventoryChangedAfterSigning() {
        val publisher = keyPair()
        val original = manifest().copy(
            assetsDirectory = "assets",
            assetFiles = mapOf("espeak-ng-data/phontab" to "e".repeat(64)),
        )
        val signature = sign(original, publisher)
        val modified = original.copy(
            assetFiles = mapOf("espeak-ng-data/phontab" to "f".repeat(64)),
        )
        assertFalse(EnginePackageSignatureVerifier.verify(modified, signature, publisher.public))
    }

    @Test
    fun canonicalEncodingDoesNotDependOnSetOrMapInsertionOrder() {
        val first = manifest(
            abis = linkedSetOf("arm64-v8a", "x86_64"),
            libraries = linkedMapOf("libz.so" to "b".repeat(64), "liba.so" to "a".repeat(64)),
        )
        val second = manifest(
            abis = linkedSetOf("x86_64", "arm64-v8a"),
            libraries = linkedMapOf("liba.so" to "a".repeat(64), "libz.so" to "b".repeat(64)),
        )

        assertTrue(
            EnginePackageSignatureVerifier.canonicalBytes(first)
                .contentEquals(EnginePackageSignatureVerifier.canonicalBytes(second)),
        )
    }

    @Test
    fun rejectsSchemaVersionChangedAfterSigning() {
        val publisher = keyPair()
        val original = manifest()
        val signature = sign(original, publisher)
        val modified = original.copy(schemaVersion = original.schemaVersion + 1)
        assertFalse(EnginePackageSignatureVerifier.verify(modified, signature, publisher.public))
    }
    private fun keyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()

    private fun sign(
        manifest: NativeEnginePluginLoader.Manifest,
        publisher: KeyPair,
    ): ByteArray =
        Signature.getInstance("SHA256withECDSA").run {
            initSign(publisher.private)
            update(EnginePackageSignatureVerifier.canonicalBytes(manifest))
            sign()
        }

    private fun manifest(
        abis: Set<String> = setOf("arm64-v8a"),
        libraries: Map<String, String> = mapOf("libfixture.so" to "c".repeat(64)),
    ) = NativeEnginePluginLoader.Manifest(
        engineId = "dex-jni-fixture",
        engineVersion = "2",
        entryPoint = "com.kojo.fixture.NativePlugin",
        hostApiVersion = KojoEngineApi.VERSION,
        supportedAbis = abis,
        dexFile = "plugin.dex",
        dexSha256 = "d".repeat(64),
        nativeDirectory = "lib",
        nativeLibraries = libraries,
    )
}
