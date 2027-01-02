import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    id("com.android.library")
}

android {
    namespace = "com.kojo.engine.runtime"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

val sherpaAar = project(":voice").layout.buildDirectory.file("downloads/sherpa-onnx-2.0.4.aar")
val sherpaCompileJar = layout.buildDirectory.file("generated/sherpaCompile/classes.jar")
val runtimeAar = layout.buildDirectory.file("outputs/aar/engine-runtime-android-debug.aar")
val bundleRoot = layout.buildDirectory.dir("generated/engine-bundle")
val bundleZip = layout.buildDirectory.file(
    "outputs/bundle/kojo-sherpa-piper-2.0.4-piper-phonemize-1.6.1-arm64-v8a.zip"
)
val hostApiJar = project(":engine-api").layout.buildDirectory.file(
    "intermediates/compile_library_classes_jar/debug/bundleLibCompileToJarDebug/classes.jar"
)

tasks.named("preBuild").configure {
    dependsOn(":voice:downloadSherpaOnnxAar")
}

// AGP does not expose classes from a local AAR on a compileOnly configuration
// consistently. Extract only its classes.jar for compilation; the full AAR
// remains an external runtime payload and is not embedded in this plugin AAR.
val extractSherpaCompileJar by tasks.registering {
    dependsOn(":voice:downloadSherpaOnnxAar")
    inputs.file(sherpaAar)
    outputs.file(sherpaCompileJar)
    doLast {
        val source = sherpaAar.get().asFile
        check(source.isFile) { "Sherpa AAR is missing: $source" }
        val output = sherpaCompileJar.get().asFile
        output.parentFile.mkdirs()
        ZipFile(source).use { aar ->
            val classes = aar.getEntry("classes.jar")
                ?: error("Sherpa AAR does not contain classes.jar")
            aar.getInputStream(classes).use { input ->
                output.outputStream().use { target -> input.copyTo(target) }
            }
        }
        check(output.isFile && output.length() > 0L) {
            "Sherpa compile classpath JAR was not extracted."
        }
    }
}

dependencies {
    // The host owns the API classes. Never package a second copy in the plugin DEX.
    compileOnly(project(":engine-api"))
    // Compile against Sherpa's Java/Kotlin API without nesting the local AAR.
    compileOnly(files(sherpaCompileJar).builtBy(extractSherpaCompileJar))
    implementation("com.github.csukuangfj.piper-phonemize:piper-phonemize:v1.6.1")
}

tasks.register("verifyRuntimeApiIsolation") {
    dependsOn("assembleDebug")
    doLast {
        val aarFile = runtimeAar.get().asFile
        check(aarFile.isFile) { "Runtime AAR was not produced: $aarFile" }
        ZipFile(aarFile).use { aar ->
            val classesEntry = aar.getEntry("classes.jar")
                ?: error("Runtime AAR does not contain classes.jar")
            val classesJar = temporaryDir.resolve("runtime-classes.jar")
            aar.getInputStream(classesEntry).use { input ->
                classesJar.outputStream().use { output -> input.copyTo(output) }
            }
            ZipFile(classesJar).use { classes ->
                val duplicateApiClasses = classes.entries().asSequence()
                    .map { it.name }
                    .filter { it.startsWith("com/kojo/engineprototype/") }
                    .toList()
                check(duplicateApiClasses.isEmpty()) {
                    "Runtime AAR must not bundle host engine API classes: $duplicateApiClasses"
                }
            }
        }
    }
}

/**
 * Produces the first self-contained ARM64 runtime payload expected by
 * NativeEnginePluginLoader: one DEX, all required native libraries and
 * phonemizer resources. The manifest is intentionally unsigned; release
 * publisher signing is a separate security-controlled step.
 */
tasks.register("packageEngineBundle") {
    dependsOn("assembleDebug", ":engine-api:bundleLibCompileToJarDebug", extractSherpaCompileJar)
    outputs.file(bundleZip)
    doLast {
        val sherpaFile = sherpaAar.get().asFile
        check(sherpaFile.isFile) { "Sherpa AAR is missing: $sherpaFile" }
        val runtimeFile = runtimeAar.get().asFile
        check(runtimeFile.isFile) { "Runtime AAR is missing: $runtimeFile" }
        val apiJar = hostApiJar.get().asFile
        check(apiJar.isFile) { "Host engine API JAR is missing: $apiJar" }

        val piperArtifact = configurations.getByName("debugRuntimeClasspath")
            .resolvedConfiguration.resolvedArtifacts
            .firstOrNull {
                it.moduleVersion.id.name == "piper-phonemize" &&
                    it.moduleVersion.id.version == "v1.6.1" &&
                    it.file.extension.equals("aar", ignoreCase = true)
            } ?: error("Resolved Piper phonemizer v1.6.1 AAR was not found.")
        val piperFile = piperArtifact.file
        check(piperFile.isFile) { "Piper phonemizer AAR is missing: $piperFile" }

        val root = bundleRoot.get().asFile
        root.deleteRecursively()
        val dexDirectory = File(root, "dex").apply { mkdirs() }
        val nativeDirectory = File(root, "lib/arm64-v8a").apply { mkdirs() }
        val assetsDirectory = File(root, "assets").apply { mkdirs() }
        val classesDirectory = File(root, "classes").apply { mkdirs() }

        fun extractClasses(aarFile: File, output: File) {
            ZipFile(aarFile).use { aar ->
                val entry = aar.getEntry("classes.jar")
                    ?: error("AAR has no classes.jar: $aarFile")
                aar.getInputStream(entry).use { input ->
                    output.outputStream().use { target -> input.copyTo(target) }
                }
            }
            check(output.isFile && output.length() > 0L) {
                "Could not extract classes.jar from $aarFile"
            }
        }

        val runtimeClasses = File(classesDirectory, "runtime.jar")
        val sherpaClasses = File(classesDirectory, "sherpa.jar")
        val piperClasses = File(classesDirectory, "piper.jar")
        extractClasses(runtimeFile, runtimeClasses)
        extractClasses(sherpaFile, sherpaClasses)
        extractClasses(piperFile, piperClasses)

        val androidSdk = File(
            System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
                ?: error("ANDROID_HOME or ANDROID_SDK_ROOT must be set")
        )
        val d8Jar = File(androidSdk, "build-tools/36.0.0/lib/d8.jar")
        val androidJar = File(androidSdk, "platforms/android-37.1/android.jar")
        check(d8Jar.isFile) { "D8 not found at $d8Jar" }
        check(androidJar.isFile) { "Android API jar not found at $androidJar" }
        val d8Command = listOf(
            "java", "-cp", d8Jar.absolutePath, "com.android.tools.r8.D8",
            "--min-api", "29",
            "--lib", androidJar.absolutePath,
            "--classpath", apiJar.absolutePath,
            "--output", dexDirectory.absolutePath,
            runtimeClasses.absolutePath,
            sherpaClasses.absolutePath,
            piperClasses.absolutePath
        )
        val d8Process = ProcessBuilder(d8Command)
            .redirectErrorStream(true)
            .start()
        val d8Output = d8Process.inputStream.bufferedReader().use { it.readText() }
        val d8ExitCode = d8Process.waitFor()
        check(d8ExitCode == 0) {
            "D8 failed with exit code $d8ExitCode:\n$d8Output"
        }
        if (d8Output.isNotBlank()) logger.lifecycle(d8Output)
        val dexFile = File(dexDirectory, "classes.dex")
        check(dexFile.isFile && dexFile.length() > 0L) { "D8 did not produce the engine plugin DEX." }
        val generatedDexFiles = dexDirectory.listFiles()?.filter { it.isFile && it.extension.equals("dex", ignoreCase = true) }.orEmpty()
        check(generatedDexFiles.size == 1 && generatedDexFiles.single().name == "classes.dex") {
            "Engine loader currently supports one DEX only; D8 produced: ${generatedDexFiles.map { it.name }}"
        }
        val nativeNames = linkedSetOf<String>()
        listOf(sherpaFile, piperFile).forEach { aarFile ->
            ZipFile(aarFile).use { aar ->
                aar.entries().asSequence()
                    .filter { !it.isDirectory && it.name.startsWith("jni/arm64-v8a/") && it.name.endsWith(".so") }
                    .forEach { entry ->
                        val name = entry.name.substringAfterLast('/')
                        check(nativeNames.add(name)) { "Duplicate ARM64 native library in engine inputs: $name" }
                        val output = File(nativeDirectory, name)
                        aar.getInputStream(entry).use { input ->
                            output.outputStream().use { target -> input.copyTo(target) }
                        }
                    }
            }
        }
        val requiredNative = setOf(
            "libsherpa-onnx-jni.so",
            "libsherpa-onnx-c-api.so",
            "libsherpa-onnx-cxx-api.so",
            "libonnxruntime.so",
            "libpiper-phonemize-jni.so"
        )
        check(nativeNames.containsAll(requiredNative)) {
            "Engine bundle is missing native libraries: ${requiredNative - nativeNames}"
        }

        ZipFile(piperFile).use { aar ->
            val resourceEntries = aar.entries().asSequence()
                .filter { !it.isDirectory && it.name.startsWith("assets/") }
                .toList()
            check(resourceEntries.any { it.name.startsWith("assets/espeak-ng-data/") }) {
                "Piper AAR does not contain eSpeak NG phonemizer resources."
            }
            resourceEntries.forEach { entry ->
                val output = File(root, entry.name)
                output.parentFile.mkdirs()
                aar.getInputStream(entry).use { input ->
                    output.outputStream().use { target -> input.copyTo(target) }
                }
            }
        }

        fun sha256(file: File): String =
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

        val dexHash = sha256(dexFile)
        val nativeFiles = nativeNames.sorted().associateWith { name ->
            sha256(File(nativeDirectory, name))
        }
        val nativeJson = nativeFiles.entries.joinToString(",\n") {
            "    \"${it.key}\": \"${it.value}\""
        }
        val assetFiles = assetsDirectory.walkTopDown()
            .filter { it.isFile }
            .associate { it.relativeTo(assetsDirectory).invariantSeparatorsPath to sha256(it) }
            .toSortedMap()
        check(assetFiles.isNotEmpty()) { "Engine bundle contains no authenticated asset files." }
        val assetJson = assetFiles.entries.joinToString(",\n") {
            "    \"${it.key}\": \"${it.value}\""
        }
        val manifest = """{
  "schemaVersion": 1,
  "engineId": "sherpa-onnx-piper",
  "engineVersion": "2.0.4-piper-phonemize-1.6.1",
  "entryPoint": "com.kojo.engine.runtime.SherpaPiperEnginePlugin",
  "hostApiVersion": 2,
  "supportedAbis": ["arm64-v8a"],
  "dexFile": "plugin.dex",
  "dexSha256": "$dexHash",
  "nativeDirectory": "lib/arm64-v8a",
  "nativeLibraries": {
$nativeJson
  },
  "assetsDirectory": "assets",
  "assetFiles": {
$assetJson
  }
}
"""
        File(root, "manifest.json").writeText(manifest)

        val outputZip = bundleZip.get().asFile
        outputZip.parentFile.mkdirs()
        outputZip.delete()
        ZipOutputStream(outputZip.outputStream().buffered()).use { zip ->
            listOf(File(root, "manifest.json"), dexFile).forEach { file ->
                val entryName = if (file.name == "classes.dex") "plugin.dex" else file.name
                zip.putNextEntry(ZipEntry(entryName))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            listOf(nativeDirectory, assetsDirectory).forEach { directory ->
                directory.walkTopDown().filter { it.isFile }.forEach { file ->
                    val entryName = file.relativeTo(root).invariantSeparatorsPath
                    zip.putNextEntry(ZipEntry(entryName))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        check(outputZip.isFile && outputZip.length() > 0L) { "Engine bundle ZIP was not created." }
        logger.lifecycle("Created unsigned ARM64 engine bundle: ${outputZip.absolutePath} (${outputZip.length()} bytes)")
        logger.lifecycle("Engine DEX SHA-256: $dexHash")
        logger.lifecycle("Engine native libraries: ${nativeFiles.keys.joinToString()}")
    }
}
