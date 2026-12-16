// Gratis native — root build file. Every plugin is declared here with `apply false` so the version lives in
// exactly one place (gradle/libs.versions.toml) and the app module only says `alias(...)`.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.roborazzi) apply false
}
