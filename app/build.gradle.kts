plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ajmalhussain.deskmode"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ajmalhussain.deskmode"
        minSdk = 29          // Android 10: launch-display + freeform window APIs
        targetSdk = 35
        versionCode = 3
        versionName = "0.3.0"
    }

    // One fixed key for every build, so new versions install over old ones.
    // It is public (it lives in this repo); swap in a private key before publishing to a store.
    signingConfigs {
        create("deskmode") {
            storeFile = file("deskmode-public.keystore")
            storePassword = "deskmode"
            keyAlias = "deskmode"
            keyPassword = "deskmode"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("deskmode")
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("deskmode")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

// No libraries on purpose: plain Android framework only, so the APK stays tiny.
