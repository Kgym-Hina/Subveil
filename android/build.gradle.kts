plugins {
    id("com.android.application") version "9.2.1"
    id("com.chaquo.python") version "17.2.0"
}

val appVersion = "0.6.0"
val zeroconfVersion = "0.146.0"

android {
    namespace = "io.github.kgymhina.subveil"
    compileSdk = 34

    defaultConfig {
        applicationId = "io.github.kgymhina.subveil"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = appVersion
        // Python 3.11 is the newest version Chaquopy builds for 32-bit ARM, which
        // many TVs still use.
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
    }

    buildFeatures {
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("AndroidManifest.xml")
            java.directories += "src"
            res.directories += "res"
            assets.directories += "assets"
        }
    }

    signingConfigs {
        create("release") {
            val ks = System.getenv("SUBVEIL_KEYSTORE")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("SUBVEIL_KEYSTORE_PASS")
                keyAlias = System.getenv("SUBVEIL_KEY_ALIAS") ?: "subveil"
                keyPassword = System.getenv("SUBVEIL_KEY_PASS") ?: System.getenv("SUBVEIL_KEYSTORE_PASS")
            } else {
                storeFile = file("debug.keystore")
                storePassword = "android"
                keyAlias = "debug"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

dependencies {
    implementation("com.google.zxing:core:3.5.3")
}

chaquopy {
    defaultConfig {
        version = "3.11"
        System.getenv("SUBVEIL_BUILD_PYTHON")?.let { buildPython(it) }
        pip {
            // pyatv's declared requirements ask for newer native packages than
            // Chaquopy provides; these pins are tested to work together.
            options("--no-deps")
            install("-r", "requirements.txt")
            install("build/wheels/zeroconf-$zeroconfVersion-py3-none-any.whl")
        }
    }
    sourceSets {
        getByName("main") { srcDir("python") }
    }
}
