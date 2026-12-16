// Gratis native — Phase 0 shell. Its own Gradle build, completely separate from the old WebView app in
// android/ (that project is untouched by this folder).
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
    }
}

rootProject.name = "gratis-native"
include(":app")
