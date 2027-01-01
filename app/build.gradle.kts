plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.kojo.assistant"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.kojo.assistant"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("kojoRelease") {
            storeFile = file(System.getenv("KOJO_KEYSTORE_PATH") ?: "missing-kojo-release.p12")
            storePassword = System.getenv("KOJO_KEYSTORE_PASSWORD") ?: ""
            keyAlias = "kojo"
            keyPassword = System.getenv("KOJO_KEYSTORE_PASSWORD") ?: ""
            storeType = "pkcs12"
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("kojoRelease")
            isMinifyEnabled = false
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions { unitTests.isIncludeAndroidResources = true }
}

// The app's release dependency report can run before the voice module's
// preBuild task. Declare the AAR download dependency directly to avoid Gradle's
// implicit-task-dependency validation failure.
tasks.configureEach {
    if (name == "collectReleaseDependencies" || name == "collectDebugDependencies") {
        dependsOn(project(":voice").tasks.named("downloadSherpaOnnxAar"))
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":platform"))
    implementation(project(":voice"))
    implementation("org.apache.commons:commons-compress:1.27.1")

    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
