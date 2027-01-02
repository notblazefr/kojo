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

tasks.named("preBuild").configure {
    dependsOn(":voice:downloadSherpaOnnxAar")
}

dependencies {
    // The host owns the API classes. Never package a second copy in the plugin DEX.
    compileOnly(project(":engine-api"))
    // Sherpa is a separate runtime payload; compile against its AAR without embedding a local AAR in this AAR.\n    compileOnly(files(sherpaAar))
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
