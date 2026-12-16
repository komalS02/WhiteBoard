plugins {
    id("com.android.application")
}

android {
    namespace = "com.ifp.whiteboard"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ifp.whiteboard"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Intentionally empty: the app depends on nothing but the Android SDK and Kotlin stdlib.
dependencies {
}
