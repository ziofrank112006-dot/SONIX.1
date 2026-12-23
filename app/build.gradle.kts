plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val sonixKeystorePath = providers.environmentVariable("SONIX_KEYSTORE_PATH").orNull
val sonixKeystorePassword = providers.environmentVariable("SONIX_KEYSTORE_PASSWORD").orNull
val sonixKeyAlias = providers.environmentVariable("SONIX_KEY_ALIAS").orNull
val sonixKeyPassword = providers.environmentVariable("SONIX_KEY_PASSWORD").orNull
val hasReleaseSigning = !sonixKeystorePath.isNullOrBlank() &&
    !sonixKeystorePassword.isNullOrBlank() &&
    !sonixKeyAlias.isNullOrBlank() &&
    !sonixKeyPassword.isNullOrBlank()

android {
    namespace = "it.sonix.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "it.sonix.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("sonixRelease") {
                storeFile = file(sonixKeystorePath!!)
                storePassword = sonixKeystorePassword
                keyAlias = sonixKeyAlias
                keyPassword = sonixKeyPassword
            }
        }
    }

    buildTypes {
        getByName("release") {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("sonixRelease")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("dev.ihorshevchuk.piper:piper-engine")
    implementation("dev.ihorshevchuk.piper:piper-utils")
    implementation("dev.ihorshevchuk.piper:piper-player")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
