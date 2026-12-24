plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The version shown in the app and checked by the release workflow.
val narratorVersion = "1.0.0"
val narratorCode = 1

android {
    namespace = "io.github.super07s.narrator"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.super07s.narrator"
        minSdk = 26
        targetSdk = 35
        versionCode = narratorCode
        versionName = narratorVersion
    }

    // Release builds are signed with the key kept in the repository's
    // secrets, so every new version installs over the last one.
    val keystore = System.getenv("NARRATOR_KEYSTORE")
    signingConfigs {
        create("release") {
            if (keystore != null && file(keystore).exists()) {
                storeFile = file(keystore)
                storePassword = System.getenv("NARRATOR_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("NARRATOR_KEY_ALIAS")
                keyPassword = System.getenv("NARRATOR_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (keystore != null && file(keystore).exists()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    androidResources {
        noCompress += listOf("wasm", "onnx")
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Text recognition that runs on the device (Latin script, model bundled in the app).
    implementation("com.google.mlkit:text-recognition:16.0.1")
    testImplementation("junit:junit:4.13.2")
}
