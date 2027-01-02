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
    compileOnly(project(":engine-api"))
}

val fixtureOutput = layout.buildDirectory.dir("generated/engine-fixture")
val fixtureAar = layout.buildDirectory.file("outputs/aar/engine-loader-fixture-debug.aar")
val fixtureClassesJar = layout.buildDirectory.file("generated/engine-fixture/classes.jar")
val fixtureDexOutput = layout.buildDirectory.dir("generated/engine-fixture/dex")
val hostApiJar = project(":engine-api").layout.buildDirectory.file(
    "intermediates/compile_library_classes_jar/debug/bundleLibCompileToJarDebug/classes.jar"
)
val androidSdk = File(
    System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
        ?: error("ANDROID_HOME or ANDROID_SDK_ROOT must be set")
)

tasks.register<JavaExec>("convertFixtureClassesToDex") {
    dependsOn("assembleDebug", ":engine-api:bundleLibCompileToJarDebug")
    val d8Jar = File(androidSdk, "build-tools/36.0.0/lib/d8.jar")
    val androidJar = File(androidSdk, "platforms/android-37.1/android.jar")
    classpath = files(d8Jar)
    mainClass.set("com.android.tools.r8.D8")
    val d8Arguments = listOf(
        "--min-api", "29",
        "--lib", androidJar.absolutePath,
        "--classpath", hostApiJar.get().asFile.absolutePath,
        "--output", fixtureDexOutput.get().asFile.absolutePath,
        fixtureClassesJar.get().asFile.absolutePath
    )
    args(d8Arguments)
    doFirst {
        check(d8Jar.isFile) { "D8 not found at $d8Jar" }
        check(androidJar.isFile) { "Android API jar not found at $androidJar" }
        check(hostApiJar.get().asFile.isFile) {
            "Host API classes jar not found at ${hostApiJar.get().asFile}"
        }
        val output = fixtureClassesJar.get().asFile
        output.parentFile.mkdirs()
        ZipFile(fixtureAar.get().asFile).use { zip ->
            val entry = zip.getEntry("classes.jar") ?: error("Missing classes.jar in fixture AAR")
            zip.getInputStream(entry).use { input ->
                output.outputStream().use { destination -> input.copyTo(destination) }
            }
        }
        ZipFile(output).use { classes ->
            val duplicateApiClasses = classes.entries().asSequence()
                .map { it.name }
                .filter { it.startsWith("com/kojo/engineprototype/") }
                .toList()
            check(duplicateApiClasses.isEmpty()) {
                "Fixture DEX input must not bundle host API classes: $duplicateApiClasses"
            }
        }
        fixtureDexOutput.get().asFile.mkdirs()
    }
}

tasks.register("exportEngineFixture") {
    dependsOn("assembleDebug", "convertFixtureClassesToDex")
    val outputDirectory = layout.buildDirectory.dir("generated/engine-fixture")
    val testAssetsDirectory = project(":engine-loader-prototype").file("src/androidTest/assets/engine-fixture")
    outputs.dir(testAssetsDirectory)
    doLast {
        val output = outputDirectory.get().asFile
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
        val dexOutput = fixtureDexOutput.get().asFile
        testAssetsDirectory.deleteRecursively()
        val assets = testAssetsDirectory.apply { mkdirs() }
        File(dexOutput, "classes.dex").copyTo(File(assets, "plugin.dex"), overwrite = true)
        nativeByAbi.forEach { (abi, native) ->
            native.copyTo(File(assets, "lib-$abi.so"), overwrite = true)
        }
    }
}
