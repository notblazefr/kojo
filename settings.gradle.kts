pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "KOJO"
include(":app", ":core", ":platform", ":voice", ":engine-api", ":engine-loader-prototype", ":engine-loader-fixture", ":engine-runtime-android")
