package com.kojo.engineprototype

import android.content.Context
import android.os.Build
import dalvik.system.DexClassLoader
import java.io.File
import java.security.MessageDigest

/** Experimental loader. Authenticate downloaded packages before calling this. */
class NativeEnginePluginLoader(context: Context) {
    private val appContext = context.applicationContext

    data class Manifest(
        val entryPoint: String,
        val hostApiVersion: Int,
        val supportedAbis: Set<String>,
        val dexFile: String,
        val dexSha256: String,
        val nativeDirectory: String,
        val nativeLibraries: Map<String, String>,
    )

    fun load(packageDirectory: File, manifest: Manifest): KojoEnginePlugin {
        val root = packageDirectory.canonicalFile
        require(root.isDirectory) { "Engine package directory is missing." }
        require(manifest.hostApiVersion == KojoEngineApi.VERSION) {
            "Engine package requires an incompatible KOJO engine API."
        }
        require(Build.SUPPORTED_ABIS.any(manifest.supportedAbis::contains)) {
            "Engine package does not support this device ABI."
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
        manifest.nativeLibraries.forEach { (name, expectedHash) ->
            require(EnginePackageFiles.isNativeLibraryName(name)) {
                "Invalid native library filename."
            }
            val library = EnginePackageFiles.resolveChild(nativeDirectory, name)
            require(library.isFile && sha256(library) == expectedHash.lowercase()) {
                "Native library missing or checksum mismatch: $name"
            }
        }

        val optimized = File(appContext.codeCacheDir, "speech-engines/" + dex.nameWithoutExtension)
            .apply { check(mkdirs() || isDirectory) { "Cannot create DEX optimization directory." } }
        val loader = DexClassLoader(
            dex.absolutePath,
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
        require(plugin.hostApiVersion == KojoEngineApi.VERSION) {
            "Loaded engine reports an incompatible host API."
        }
        check(plugin.healthCheck()) { "Engine plugin health check failed." }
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
}
