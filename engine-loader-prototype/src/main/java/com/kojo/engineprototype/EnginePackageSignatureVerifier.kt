package com.kojo.engineprototype

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.PublicKey
import java.security.Signature

/**
 * Verifies the detached publisher signature over the complete, canonical package manifest.
 *
 * The trusted key must come from KOJO's trusted host configuration (for example, a pinned
 * release public key), never from the engine package being verified.
 */
object EnginePackageSignatureVerifier {
    private const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
    private const val DOMAIN = "KOJO-ENGINE-PACKAGE-MANIFEST-V2"

    @JvmStatic
    fun verify(
        manifest: NativeEnginePluginLoader.Manifest,
        detachedSignature: ByteArray,
        trustedPublisherKey: PublicKey,
    ): Boolean {
        if (detachedSignature.isEmpty() || detachedSignature.size > 256) return false
        if (!trustedPublisherKey.algorithm.equals("EC", ignoreCase = true)) return false

        return runCatching {
            val verifier = Signature.getInstance(SIGNATURE_ALGORITHM)
            verifier.initVerify(trustedPublisherKey)
            verifier.update(canonicalBytes(manifest))
            verifier.verify(detachedSignature)
        }.getOrDefault(false)
    }

    /**
     * Length-prefixed binary encoding avoids ambiguous concatenation and makes ordering stable.
     * All executable payload hashes and package compatibility metadata are covered by the
     * signature. Payload bytes are subsequently checked against these signed hashes by the loader.
     */
    @JvmStatic
    fun canonicalBytes(manifest: NativeEnginePluginLoader.Manifest): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeUTF(DOMAIN)
            out.writeInt(manifest.schemaVersion)
            out.writeUTF(manifest.engineId)
            out.writeUTF(manifest.engineVersion)
            out.writeInt(manifest.hostApiVersion)
            out.writeUTF(manifest.entryPoint)
            out.writeUTF(manifest.dexFile)
            out.writeUTF(manifest.dexSha256.lowercase())
            out.writeUTF(manifest.nativeDirectory)
            out.writeInt(manifest.supportedAbis.size)
            manifest.supportedAbis.sorted().forEach(out::writeUTF)
            out.writeInt(manifest.nativeLibraries.size)
            manifest.nativeLibraries.toSortedMap().forEach { (name, hash) ->
                out.writeUTF(name)
                out.writeUTF(hash.lowercase())
            }
            out.writeBoolean(manifest.assetsDirectory != null)
            manifest.assetsDirectory?.let(out::writeUTF)
            out.writeInt(manifest.assetFiles.size)
            manifest.assetFiles.toSortedMap().forEach { (path, hash) ->
                out.writeUTF(path)
                out.writeUTF(hash.lowercase())
            }
        }
        return bytes.toByteArray()
    }
}
