package com.kojo.engineprototype

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.AtomicMoveNotSupportedException

/**
 * Installs a signed engine archive into an app-private immutable version directory.
 *
 * Archive format is intentionally ordered: manifest.json, manifest.sig, then payload files.
 * No payload is extracted until the detached signature has been checked against the host's
 * trusted publisher key. The caller must supply a key from trusted host configuration.
 */
class EnginePackageInstaller {
    companion object {
        const val MAX_ARCHIVE_BYTES = 768L * 1024L * 1024L
        const val MAX_EXPANDED_BYTES = 768L * 1024L * 1024L
        const val MAX_ENTRY_BYTES = 256L * 1024L * 1024L
        const val MAX_ENTRIES = 5000
        private const val MANIFEST_ENTRY = "manifest.json"
        private const val SIGNATURE_ENTRY = "manifest.sig"
    }

    fun install(archive: File, installRoot: File, trustedPublisherKey: java.security.PublicKey): File {
        require(archive.isFile && archive.length() in 1..MAX_ARCHIVE_BYTES) {
            "Engine archive is missing or exceeds the compressed size limit."
        }
        require(trustedPublisherKey.algorithm.equals("EC", ignoreCase = true)) {
            "Trusted engine publisher key must be an EC key."
        }
        check(installRoot.mkdirs() || installRoot.isDirectory) {
            "Cannot create engine installation directory."
        }
        val root = installRoot.canonicalFile
        val staging = Files.createTempDirectory(root.toPath(), ".engine-staging-").toFile()
        var published: File? = null
        try {
            ZipInputStream(BufferedInputStream(archive.inputStream())).use { zip ->
                val manifestEntry = zip.nextEntry
                require(manifestEntry != null && manifestEntry.name == MANIFEST_ENTRY && !manifestEntry.isDirectory) {
                    "Engine archive must begin with manifest.json."
                }
                val manifestBytes = readBounded(zip, EnginePackageManifestParser.MAX_MANIFEST_BYTES)
                zip.closeEntry()

                val signatureEntry = zip.nextEntry
                require(signatureEntry != null && signatureEntry.name == SIGNATURE_ENTRY && !signatureEntry.isDirectory) {
                    "Engine archive must contain manifest.sig immediately after manifest.json."
                }
                val signature = readBounded(zip, 256)
                require(signature.isNotEmpty()) { "Engine package signature is empty." }
                zip.closeEntry()

                val manifest = EnginePackageManifestParser.parse(manifestBytes)
                require(EnginePackageSignatureVerifier.verify(manifest, signature, trustedPublisherKey)) {
                    "Engine package publisher signature is invalid."
                }

                File(staging, MANIFEST_ENTRY).writeBytes(manifestBytes)
                File(staging, SIGNATURE_ENTRY).writeBytes(signature)
                val expected = expectedPayloadPaths(manifest) + setOf(MANIFEST_ENTRY, SIGNATURE_ENTRY)
                val seen = linkedSetOf(MANIFEST_ENTRY, SIGNATURE_ENTRY)
                var entryCount = 2
                var expandedBytes = manifestBytes.size.toLong() + signature.size
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount++
                    require(entryCount <= MAX_ENTRIES) { "Engine archive contains too many entries." }
                    require(!entry.isDirectory && safeArchivePath(entry.name)) {
                        "Engine archive contains an unsafe or directory entry."
                    }
                    require(seen.add(entry.name)) { "Engine archive contains a duplicate entry." }
                    require(entry.name in expected) { "Engine archive contains an undeclared payload." }
                    val output = EnginePackageFiles.resolveChild(staging, entry.name)
                    check(output.parentFile.mkdirs() || output.parentFile.isDirectory) {
                        "Cannot create engine payload directory."
                    }
                    var entryBytes = 0L
                    BufferedOutputStream(FileOutputStream(output)).use { target ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            entryBytes += count
                            expandedBytes += count
                            require(entryBytes <= MAX_ENTRY_BYTES && expandedBytes <= MAX_EXPANDED_BYTES) {
                                "Engine archive exceeds expanded size limits."
                            }
                            target.write(buffer, 0, count)
                        }
                    }
                    zip.closeEntry()
                    if (entry.name == MANIFEST_ENTRY) {
                        require(output.readBytes().contentEquals(manifestBytes)) {
                            "Embedded engine manifest differs from the authenticated manifest."
                        }
                    } else if (entry.name == SIGNATURE_ENTRY) {
                        require(output.readBytes().contentEquals(signature)) {
                            "Embedded engine signature differs from the authenticated signature."
                        }
                    }
                }
                require(seen == expected) { "Engine archive is missing declared payload files." }
                verifyPayloadHashes(staging, manifest)

                val signatureHash = sha256(signature)
                val destination = File(root, "engine-$signatureHash")
                require(!destination.exists()) { "This signed engine package is already installed." }
                try {
                    Files.move(staging.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
                } catch (error: AtomicMoveNotSupportedException) {
                    throw IllegalStateException("Atomic engine package publication is not supported.", error)
                }
                published = destination
            }
            return requireNotNull(published)
        } finally {
            if (staging.exists()) staging.deleteRecursively()
        }
    }

    private fun expectedPayloadPaths(manifest: NativeEnginePluginLoader.Manifest): Set<String> {
        val paths = linkedSetOf(manifest.dexFile)
        manifest.nativeLibraries.keys.forEach { paths += "${manifest.nativeDirectory}/$it" }
        val assetsDirectory = requireNotNull(manifest.assetsDirectory) {
            "Signed engine manifest must declare its asset directory."
        }
        manifest.assetFiles.keys.forEach { paths += "$assetsDirectory/$it" }
        require(paths.size == 1 + manifest.nativeLibraries.size + manifest.assetFiles.size) {
            "Engine manifest contains overlapping payload paths."
        }
        return paths
    }

    private fun verifyPayloadHashes(root: File, manifest: NativeEnginePluginLoader.Manifest) {
        require(sha256(EnginePackageFiles.resolveChild(root, manifest.dexFile)) == manifest.dexSha256.lowercase()) {
            "Engine DEX checksum mismatch."
        }
        manifest.nativeLibraries.forEach { (name, hash) ->
            require(sha256(EnginePackageFiles.resolveChild(root, "${manifest.nativeDirectory}/$name")) == hash.lowercase()) {
                "Engine native library checksum mismatch."
            }
        }
        manifest.assetFiles.forEach { (relative, hash) ->
            require(sha256(EnginePackageFiles.resolveChild(root, "${manifest.assetsDirectory}/$relative")) == hash.lowercase()) {
                "Engine asset checksum mismatch."
            }
        }
    }

    private fun safeArchivePath(path: String): Boolean =
        path.isNotBlank() && path.length <= 512 &&
            !path.startsWith("/") && !path.startsWith("\\\\") &&
            '\\\\' !in path && ':' !in path &&
            path.split('/').all { it.isNotBlank() && it != "." && it != ".." }

    private fun readBounded(input: java.io.InputStream, maximum: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maximum) { "Engine archive metadata exceeds size limits." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun sha256(file: File): String =
        file.inputStream().use { input ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
}
