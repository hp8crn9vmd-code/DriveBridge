pluginManagement {
    resolutionStrategy.eachPlugin {
        if (requested.id.id == "com.android.library") useModule("com.android.tools.build:gradle:${requested.version ?: "9.4.1"}")
    }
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
        // Kadb's pairing implementation uses the pinned SPAKE2 Java library.
        maven("https://jitpack.io") {
            content { includeGroup("com.github.Flyfish233") }
        }
    }
}

rootProject.name = "headswap"
include(":app", ":aap-transport", ":aap-transport:wire", ":desktop-panel-sdk")
project(":desktop-panel-sdk").projectDir = file("../sdk/desktop-panel-v1")

// Disposable integration fixture: never included in normal product builds.
if (providers.gradleProperty("drivebridge.launcherQaFixture").orNull == "true") {
    include(":launcher-qa-fixture")
}
