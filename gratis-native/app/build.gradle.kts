// Gratis native — the app module.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

android {
    // namespace and applicationId differ ON PURPOSE: the namespace is the Kotlin package (com.gratis.app),
    // and the "-native" suffix may only appear in the applicationId. That suffix is what lets this app be
    // installed next to the old WebView build on the same phone.
    namespace = "com.gratis.app"
    compileSdk = 35

    defaultConfig {
        // LOCK (owner's order 2026-12-21): the bare composer that won the four-APK comparison IS the app now,
        // so this is the normal id again. The ".b" suffix belonged to the comparison build only; the
        // experiment branches (h-a, h-b, h-c, h-d) carry their own suffixes and are recorded on the
        // composer-experiments branch.
        applicationId = "com.gratis.app.native"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-phase0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // ROUND 14 (owner, 2026-12-28): the diagnostic build's commit hash and the switch that draws the
        // on-screen debug box. The commit comes from the CI's own GITHUB_SHA (7 chars), "local" off CI;
        // the debug box is OFF here and turned ON only in the release build type below, so the JVM tests
        // (debug) and the normal debug app are unchanged.
        val buildCommit = (System.getenv("GITHUB_SHA") ?: System.getenv("GRATIS_BUILD_COMMIT") ?: "local")
            .trim().take(7).ifBlank { "local" }
        buildConfigField("String", "BUILD_COMMIT", "\"" + buildCommit + "\"")
        buildConfigField("boolean", "DIAG_BUILD", "false")
    }

    // ROUND 2 BUILD (owner, 2026-12-23): A RELEASE APK, debuggable=false, signed with ONE FIXED KEY kept
    // in CI secrets and NEVER committed. The key is staged by the workflow OUTSIDE the repository (the
    // path comes in through GRATIS_RELEASE_KEYSTORE, and the passwords/alias through the three other
    // GRATIS_RELEASE_* environment variables fed from repository secrets). When those secrets are not
    // set the release build falls back to the CI debug key, which is what this project can do today -
    // the build tells the owner which key signed the APK in the CI log and summary.
    val releaseKeystorePath: String? = System.getenv("GRATIS_RELEASE_KEYSTORE")
    val hasReleaseKey = !releaseKeystorePath.isNullOrBlank() && file(releaseKeystorePath).exists()
    if (hasReleaseKey) {
        signingConfigs.create("release") {
            storeFile = file(releaseKeystorePath!!)
            storePassword = System.getenv("GRATIS_RELEASE_STORE_PASSWORD")
            keyAlias = System.getenv("GRATIS_RELEASE_KEY_ALIAS")
            keyPassword = System.getenv("GRATIS_RELEASE_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            // A RELEASE build: isDebuggable = false is stated rather than relied on, and the CI checks the
            // built APK's manifest for it. Signed with the fixed release key when its secrets exist,
            // otherwise with the debug key (and the report says so).
            isDebuggable = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            // ROUND 14 (owner, 2026-12-28): "REPRODUCE ON A CI EMULATOR WITH A RELEASE (MINIFIED) BUILD".
            // Until this round the release build was NOT minified (isMinifyEnabled = false), so R8 was
            // never exercised by the shipped APK. It is now ON for the release build; the debug build and
            // all JVM tests are unchanged. proguard-rules.pro keeps the source file/line attributes so the
            // diagnostic stack lines stay readable.
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // ROUND 14: THIS diagnostic release build draws the on-screen debug box.
            buildConfigField("boolean", "DIAG_BUILD", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            // Robolectric needs the merged resources and the manifest to inflate a real Activity.
            isIncludeAndroidResources = true
            all { test ->
                // Roborazzi is a JVM renderer: it compares what Robolectric drew. The record flag comes from
                // Gradle (-Proborazzi.test.record=true) so CI decides, not the code.
                test.systemProperty("roborazzi.test.record", providers.gradleProperty("roborazzi.test.record").getOrElse("false"))
                // Robolectric downloads android-all-instrumented at TEST time from Maven Central. Run
                // 51328683878 got HTTP 429 from repo1.maven.org and all 224 Robolectric tests failed before
                // their code ran. Point it at the canonical host instead (env override allowed).
                test.systemProperty(
                    "robolectric.dependency.repo.url",
                    System.getenv("ROBOLECTRIC_REPO_URL") ?: "https://repo.maven.apache.org/maven2",
                )
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // The BOM pins every androidx.compose.* version, so none of the lines below takes a number.
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
