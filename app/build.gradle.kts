// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    check(versionPropsFile.exists()) { "Missing version.properties at ${versionPropsFile.absolutePath}" }
    versionPropsFile.inputStream().use { load(it) }
}

val appVersionName = versionProps.getProperty("VERSION_NAME")?.trim()
    ?: error("VERSION_NAME missing in version.properties")
val appVersionCode = versionProps.getProperty("VERSION_CODE")?.trim()?.toIntOrNull()
    ?: error("Invalid VERSION_CODE in version.properties")
val appReleaseChannel = versionProps.getProperty("RELEASE_CHANNEL")?.trim()?.lowercase()
    ?: error("RELEASE_CHANNEL missing in version.properties")

val envKeystorePath = System.getenv("AERODESK_KEYSTORE_PATH")?.trim().orEmpty()
val envKeystorePassword = System.getenv("AERODESK_KEYSTORE_PASSWORD").orEmpty()
val envKeyAlias = System.getenv("AERODESK_KEY_ALIAS")?.trim().orEmpty()
val envKeyPassword = System.getenv("AERODESK_KEY_PASSWORD").orEmpty()

val hasReleaseSigning = envKeystorePath.isNotEmpty() &&
    file(envKeystorePath).exists() &&
    envKeystorePassword.isNotEmpty() &&
    envKeyAlias.isNotEmpty() &&
    envKeyPassword.isNotEmpty()

android {
    namespace = "com.alwayspossible.aerodesk"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.alwayspossible.aerodesk"
        minSdk = 28
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        buildConfigField("String", "RELEASE_CHANNEL", "\"$appReleaseChannel\"")
        buildConfigField("boolean", "IS_SIGNED_RELEASE", hasReleaseSigning.toString())
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(envKeystorePath)
                storePassword = envKeystorePassword
                keyAlias = envKeyAlias
                keyPassword = envKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    implementation(project(":core-profiler"))
    implementation(project(":privilege-bridge"))
    implementation(project(":host-bridge"))
    implementation(project(":backend-api"))
    implementation(project(":runtime-manifests"))
    implementation(project(":x11-engine"))

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
