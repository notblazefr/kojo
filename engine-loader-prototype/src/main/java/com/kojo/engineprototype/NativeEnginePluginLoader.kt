package com.kojo.engineprototype

import android.content.Context
import android.os.Build
import dalvik.system.DexClassLoader
import java.io.File
import java.security.MessageDigest

/** Experimental loader; downloaded packages must enter through loadVerified(). */
class NativeEnginePluginLoader(context: Context) {
    private val appContext = context.applicationContext

    data class Manifest(
        val engineId: String,
        val engineVersion: String,
        val entryPoint: String,
        val hostApiVersion: Int,
        val supportedAbis: Set<String>,
        val dexFile: String,
        val dexSha256: String,
        val nativeDirectory: String,
        val nativeLibraries: Map<String, String>,
        val assetsDirectory: String? = null,
        val assetFiles: Map<String, String> = emptyMap(),
        val schemaVersion: Int = EnginePackageManifestParser.SUPPORTED_SCHEMA_VERSION,
    )

    /**
     * Public activation entry point. Signature verification happens before package files are
     * inspected or any DEX code can be loaded. The trusted key must be pinned by the host.
     */
    fun loadVerified(
        packageDirectory: File,
        manifest: Manifest,
        detachedSignature: ByteArray,
        trustedPublisherKey: java.security.PublicKey,
    ): KojoEnginePlugin {
        require(EnginePackageSignatureVerifier.verify(manifest, detachedSignature, trustedPublisherKey)) {
            "Engine package publisher signature is invalid."
        }
        return loadAuthenticatedPackage(packageDirectory, manifest)
    }

    /** Internal-only primitive for instrumentation fixtures and already-authenticated callers. */
    internal fun loadAuthenticatedPackage(packageDirectory: File, manifest: Manifest): KojoEnginePlugin {
        require(manifest.schemaVersion == EnginePackageManifestParser.SUPPORTED_SCHEMA_VERSION) {
            "Unsupported engine manifest schema version."
        }
        val root = packageDirectory.canonicalFile
        require(root.isDirectory) { "Engine package directory is missing." }
        require(manifest.engineId.isNotBlank() && manifest.engineVersion.isNotBlank()) {
            "Engine package identity is missing."
        }
        require(manifest.hostApiVersion == KojoEngineApi.VERSION) {
            "Engine package requires an incompatible KOJO engine API."
        }
        require(manifest.supportedAbis.isNotEmpty()) { "Engine package declares no supported ABIs." }
        require(Build.SUPPORTED_ABIS.any(manifest.supportedAbis::contains)) {
            "Engine package does not support this device ABI."
        }
        require(EnginePackageFiles.isClassName(manifest.entryPoint)) {
            "Engine entry point name is invalid."
        }
        require(EnginePackageFiles.isSha256(manifest.dexSha256)) {
            "Engine DEX checksum is invalid."
        }

        val dex = EnginePackageFiles.resolveChild(root, manifest.dexFile)
        val nativeDirectory = EnginePackageFiles.resolveChild(root, manifest.nativeDirectory)
        require(dex.isFile && dex.extension.equals("dex", ignoreCase = true)) {
            "Engine DEX payload is missing or invalid."
        }
        require(nativeDirectory.isDirectory) { "Engine native library directory is missing." }
        require(sha256(dex) == manifest.dexSha256.lowercase()) {
            "Engine DEX checksum mismatch."
        }
        require(manifest.nativeLibraries.isNotEmpty()) {
            "Engine package declares no native libraries."
        }
        require(manifest.nativeLibraries.values.all(EnginePackageFiles::isSha256)) {
            "A native library checksum is invalid."
        }
        require(EnginePackageFiles.nativeDirectoryMatchesManifest(nativeDirectory, manifest.nativeLibraries.keys)) {
            "Engine native directory contains missing or undeclared files."
        }
        manifest.nativeLibraries.forEach { (name, expectedHash) ->
            require(EnginePackageFiles.isNativeLibraryName(name)) {
                "Invalid native library filename."
            }
            val library = EnginePackageFiles.resolveChild(nativeDirectory, name)
            require(library.isFile && sha256(library) == expectedHash.lowercase()) {
                "Native library missing or checksum mismatch: $name"
            }
        }

        if (manifest.assetFiles.isNotEmpty()) {
            val relativeAssetsDirectory = requireNotNull(manifest.assetsDirectory) {
                "Engine package asset directory is missing."
            }
            val assetsDirectory = EnginePackageFiles.resolveChild(root, relativeAssetsDirectory)
            require(assetsDirectory.isDirectory) { "Engine asset directory is missing." }
            require(manifest.assetFiles.values.all(EnginePackageFiles::isSha256)) {
                "An engine asset checksum is invalid."
            }
            require(EnginePackageFiles.assetDirectoryMatchesManifest(
                root, assetsDirectory, manifest.assetFiles.keys
            )) { "Engine asset directory contains missing, unsafe or undeclared files." }
            manifest.assetFiles.forEach { (relativePath, expectedHash) ->
                val asset = EnginePackageFiles.resolveChild(assetsDirectory, relativePath)
                require(asset.isFile && sha256(asset) == expectedHash.lowercase()) {
                    "Engine asset missing or checksum mismatch: $relativePath"
                }
            }
        } else {
            require(manifest.assetsDirectory == null) {
                "An engine asset directory was declared without an authenticated asset inventory."
            }
        }

        val optimized = File(
            appContext.codeCacheDir,
            "speech-engines/" + manifest.dexSha256.lowercase(),
        ).apply { check(mkdirs() || isDirectory) { "Cannot create DEX optimization directory." } }
        // Android 14+ rejects DEX files that are writable when DexClassLoader opens them.
        // Stage a verified, app-private, read-only copy rather than loading from the package directory.
        val stagedDex = File(optimized, "plugin.dex")
        if (!stagedDex.isFile || sha256(stagedDex) != manifest.dexSha256.lowercase() || stagedDex.canWrite()) {
            stagedDex.delete()
            val temporaryDex = File(optimized, "plugin.dex.tmp")
            temporaryDex.delete()
            dex.copyTo(temporaryDex, overwrite = true)
            require(sha256(temporaryDex) == manifest.dexSha256.lowercase()) {
                "Staged engine DEX checksum mismatch."
            }
            check(temporaryDex.setReadable(true, true) &&
                temporaryDex.setWritable(false, true) &&
                !temporaryDex.canWrite()) {
                "Cannot make staged engine DEX read-only."
            }
            check(temporaryDex.renameTo(stagedDex)) { "Cannot publish staged engine DEX." }
        }
        require(stagedDex.isFile && !stagedDex.canWrite() &&
            sha256(stagedDex) == manifest.dexSha256.lowercase()) {
            "Staged engine DEX is writable or has an invalid checksum."
        }
        val loader = DexClassLoader(
            stagedDex.absolutePath,
            optimized.absolutePath,
            nativeDirectory.absolutePath,
            KojoEnginePlugin::class.java.classLoader,
        )
        val pluginClass = loader.loadClass(manifest.entryPoint)
            .asSubclass(KojoEnginePlugin::class.java)
        require(pluginClass.classLoader === loader) {
            "Engine entry point must be defined by the package DEX, not the host class loader."
        }
        val plugin = pluginClass.getDeclaredConstructor().newInstance()
        try {
            require(plugin.hostApiVersion == KojoEngineApi.VERSION) {
                "Loaded engine reports an incompatible host API."
            }
            require(plugin.engineId == manifest.engineId && plugin.engineVersion == manifest.engineVersion) {
                "Loaded engine identity does not match the signed package manifest."
            }
            plugin.initialize(appContext, root)
            check(runCatching { plugin.healthCheck() }.getOrDefault(false)) {
                "Engine plugin health check failed."
            }
        } catch (error: Throwable) {
            runCatching { plugin.close() }
            throw error
        }
        synchronized(activeLoaders) { activeLoaders += loader }
        return plugin
    }

    private fun sha256(file: File): String =
        file.inputStream().use { input ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }

    private companion object {
        // DexClassLoader has no public close operation; retain active loaders.
        val activeLoaders = mutableListOf<ClassLoader>()
    }
}

/** Shared validation helpers, kept internal so tests exercise the production checks. */
internal object EnginePackageFiles {
    fun resolveChild(root: File, relative: String): File {
        require(relative.isNotBlank() && !File(relative).isAbsolute) { "Invalid package path." }
        val canonicalRoot = root.canonicalFile
        val child = File(canonicalRoot, relative).canonicalFile
        require(child.toPath().startsWith(canonicalRoot.toPath()) && child != canonicalRoot) {
            "Engine package path escapes its package directory."
        }
        return child
    }

    fun isNativeLibraryName(name: String): Boolean =
        name.matches(Regex("lib[A-Za-z0-9_.-]+\\.so"))

    fun isSha256(value: String): Boolean =
        value.matches(Regex("[A-Fa-f0-9]{64}"))

    fun isClassName(value: String): Boolean =
        value.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+"))

    fun nativeDirectoryMatchesManifest(directory: File, declared: Set<String>): Boolean {
        val entries = directory.listFiles() ?: return false
        return entries.all(File::isFile) && entries.map(File::getName).toSet() == declared
    }

    fun assetDirectoryMatchesManifest(root: File, directory: File, declared: Set<String>): Boolean {
        if (declared.isEmpty()) return false
        val canonicalRoot = root.canonicalFile.toPath()
        val canonicalDirectory = directory.canonicalFile.toPath()
        val actual = linkedSetOf<String>()
        fun visit(parent: File): Boolean {
            val entries = parent.listFiles() ?: return false
            for (entry in entries) {
                if (java.nio.file.Files.isSymbolicLink(entry.toPath())) return false
                val canonical = entry.canonicalFile.toPath()
                if (!canonical.startsWith(canonicalRoot) || !canonical.startsWith(canonicalDirectory)) return false
                if (entry.isDirectory) {
                    if (!visit(entry)) return false
                } else if (entry.isFile) {
                    actual += entry.relativeTo(directory).invariantSeparatorsPath
                } else {
                    return false
                }
            }
            return true
        }
        return visit(directory) && actual == declared
    }
}
