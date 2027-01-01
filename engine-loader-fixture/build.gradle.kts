import java.util.zip.ZipFile

plugins {
    id("com.android.library")
}

android {
    namespace = "com.kojo.enginefixture"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    ndkVersion = "27.2.12479018"
    defaultConfig {
        minSdk = 29
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    externalNativeBuild {
        cmake { path = file("src/main/cpp/CMakeLists.txt") }
    }
}

dependencies {
    compileOnly(project(":engine-loader-prototype"))
}

tasks.register("exportEngineFixture") {
    dependsOn("assembleDebug")
    val outputDirectory = layout.buildDirectory.dir("generated/engine-fixture")
    outputs.dir(outputDirectory)
    doLast {
        val output = outputDirectory.get().asFile
        output.deleteRecursively()
        output.mkdirs()
        val aar = layout.buildDirectory.file("outputs/aar/engine-loader-fixture-debug.aar").get().asFile
        check(aar.isFile) { "Fixture AAR was not produced: $aar" }
        val classesJar = File(output, "classes.jar")
        val nativeByAbi = mapOf(
            "arm64-v8a" to File(output, "lib-arm64-v8a.so"),
            "x86_64" to File(output, "lib-x86_64.so"),
        )
        ZipFile(aar).use { zip ->
            fun extract(entryName: String, destination: File) {
                val entry = zip.getEntry(entryName) ?: error("Missing $entryName in fixture AAR")
                destination.parentFile.mkdirs()
                zip.getInputStream(entry).use { input -> destination.outputStream().use { output -> input.copyTo(output) } }
            }
            extract("classes.jar", classesJar)
            nativeByAbi.forEach { (abi, destination) ->
                extract("jni/$abi/libfixture.so", destination)
            }
        }
        val dexOutput = File(output, "dex").apply { mkdirs() }
        val d8Jar = File(android.sdkDirectory, "build-tools/36.0.0/lib/d8.jar")
        check(d8Jar.isFile) { "D8 not found at $d8Jar" }
        val androidJar = File(android.sdkDirectory, "platforms/android-37.1/android.jar")
        val d8Arguments = mutableListOf("--min-api", "29", "--lib", androidJar.absolutePath)
        configurations.getByName("debugCompileClasspath").files.forEach { dependency ->
            d8Arguments += listOf("--classpath", dependency.absolutePath)
        }
        d8Arguments += listOf("--output", dexOutput.absolutePath, classesJar.absolutePath)
        project.javaexec {
            classpath = files(d8Jar)
            mainClass.set("com.android.tools.r8.D8")
            args(d8Arguments)
        }
        val assets = File(output, "assets/engine-fixture").apply { mkdirs() }
        File(dexOutput, "classes.dex").copyTo(File(assets, "plugin.dex"), overwrite = true)
        nativeByAbi.forEach { (abi, native) ->
            native.copyTo(File(assets, "lib-$abi.so"), overwrite = true)
        }
    }
}
