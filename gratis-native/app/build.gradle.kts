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
    }

    buildTypes {
        release {
            // SIGNED WITH THE DEBUG KEY ON PURPOSE: the release build exists so the animation can be
            // measured without the debug tooling in the way (the owner's own instruction). It is installed
            // on this phone only and is never uploaded anywhere.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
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
