plugins {
    id("com.android.application")
}

android {
    namespace = "com.mwatch.watchface"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mwatch.watchface"
        minSdk = 34
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}
