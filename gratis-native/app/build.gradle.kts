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
        versionCode = 2
        versionName = "0.1.0-phase0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // ROUND 2 BUILD (owner, 2026-12-23): A RELEASE APK, debuggable=false, signed with ONE FIXED KEY kept
    // in CI secrets and NEVER committed. The key is staged by the workflow OUTSIDE the repository (the
    // path comes in through GRATIS_RELEASE_KEYSTORE, and the passwords/alias through the three other
    // GRATIS_RELEASE_* environment variables fed from repository secrets).
    //
    // ROUND 15 ITEM 3 (owner, 2026-12-28): the key is now created once by the one-time "release-key-setup"
    // workflow and stored in the four repository secrets (see RELEASE_KEY_SETUP.md):
    //   GRATIS_RELEASE_KEYSTORE_BASE64  (the JKS file, base64)
    //   GRATIS_RELEASE_STORE_PASSWORD   (the store/key password)
    //   GRATIS_RELEASE_KEY_ALIAS        (gratis-release)
    //   GRATIS_RELEASE_KEY_PASSWORD     (the same password)
    // When ALL FOUR exist the release APK is signed with this one permanent key, so later builds install
    // over earlier ones without an uninstall. When the key is absent the build falls back to the CI debug
    // key (a NEW key every run, so an uninstall is needed); the workflow prints a loud warning and the
    // verification step says which signer the APK really has. A STAGED KEY WITHOUT ITS PASSWORDS/ALIAS IS
    // A CONFIGURATION ERROR, not a silent fallback.
    val releaseKeystorePath: String? = System.getenv("GRATIS_RELEASE_KEYSTORE")
    val releaseStorePassword: String? = System.getenv("GRATIS_RELEASE_STORE_PASSWORD")
    val releaseKeyAlias: String? = System.getenv("GRATIS_RELEASE_KEY_ALIAS")
    val releaseKeyPassword: String? = System.getenv("GRATIS_RELEASE_KEY_PASSWORD")
    val hasReleaseKey = !releaseKeystorePath.isNullOrBlank() && file(releaseKeystorePath).exists()
    if (hasReleaseKey) {
        val missingCredentials = buildList {
            if (releaseStorePassword.isNullOrBlank()) add("GRATIS_RELEASE_STORE_PASSWORD")
            if (releaseKeyAlias.isNullOrBlank()) add("GRATIS_RELEASE_KEY_ALIAS")
            if (releaseKeyPassword.isNullOrBlank()) add("GRATIS_RELEASE_KEY_PASSWORD")
        }
        if (missingCredentials.isNotEmpty()) {
            throw GradleException(
                "The permanent release keystore is staged at $releaseKeystorePath but these repository " +
                    "secrets are missing: ${missingCredentials.joinToString()}. Add all four " +
                    "GRATIS_RELEASE_* secrets (RELEASE_KEY_SETUP.md), or remove the keystore secret to " +
                    "build with the CI debug key."
            )
        }
        signingConfigs.create("release") {
            storeFile = file(releaseKeystorePath!!)
            // The setup workflow creates a classic JKS keystore; state the type so it never depends on
            // the JDK's default keystore type.
            storeType = "JKS"
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }

    buildTypes {
        release {
            // A RELEASE build: isDebuggable = false is stated rather than relied on, and the CI checks the
            // built APK's manifest for it. Signed with the fixed release key when its secrets exist,
            // otherwise with the debug key (and the report says so).
            isDebuggable = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            // ROUND 14 (owner, 2026-12-28): the release build is MINIFIED (R8); the round-14 and round-15
            // APKs shipped this way. The debug build and all JVM tests are unchanged.
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
