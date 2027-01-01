import java.net.URL
import java.security.MessageDigest

plugins {
    id("com.android.library")
}

android {
    namespace = "com.kojo.voice"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig { minSdk = 29 }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions { unitTests.isIncludeAndroidResources = true }
}

// The JitPack JVM artifact does not reliably package its nested Android JNI
// libraries into an Android APK. Use the official v2.0.4 Android AAR instead.
val sherpaOnnxAar = layout.buildDirectory.file("downloads/sherpa-onnx-2.0.4.aar")
val downloadSherpaOnnxAar by tasks.registering {
    outputs.file(sherpaOnnxAar)
    doLast {
        val target = sherpaOnnxAar.get().asFile
        target.parentFile.mkdirs()
        if (!target.isFile) {
            val temporary = target.resolveSibling("${target.name}.part")
            try {
                URL("https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar")
                    .openConnection()
                    .apply {
                        connectTimeout = 30_000
                        readTimeout = 120_000
                    }
                    .getInputStream()
                    .use { input -> temporary.outputStream().use(input::copyTo) }
                val actual = MessageDigest.getInstance("SHA-256")
                    .digest(temporary.readBytes())
                    .joinToString("") { "%02x".format(it) }
                check(actual == "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc") {
                    "Sherpa-ONNX Android AAR checksum mismatch: $actual"
                }
                check(temporary.length() > 10_000_000L) { "Downloaded Sherpa-ONNX AAR is unexpectedly small." }
                check(temporary.renameTo(target)) { "Could not move verified Sherpa-ONNX AAR into place." }
            } finally {
                temporary.delete()
            }
        }
        val actual = MessageDigest.getInstance("SHA-256")
            .digest(target.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(actual == "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc") {
            "Cached Sherpa-ONNX Android AAR checksum mismatch: $actual"
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(downloadSherpaOnnxAar)
}

dependencies {
    // Official Android AAR includes the JNI wrapper and ABI-specific .so files.
    implementation(files(sherpaOnnxAar).builtBy(downloadSherpaOnnxAar))
    // Sherpa 2.x no longer bundles eSpeak/Piper phonemization; this Android AAR provides it.
    implementation("com.github.csukuangfj.piper-phonemize:piper-phonemize:v1.6.1")
    implementation("org.apache.commons:commons-compress:1.27.1")
    testImplementation("junit:junit:4.13.2")
}
