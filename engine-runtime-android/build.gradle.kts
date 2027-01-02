import java.util.zip.ZipFile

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

val runtimeAar = layout.buildDirectory.file("outputs/aar/engine-runtime-android-debug.aar")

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
