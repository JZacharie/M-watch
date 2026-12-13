plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mwatch.watch"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mwatch.watch"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "WATCH_NUMBER", "\"+33688163956\"")
        buildConfigField("String", "GUARDIAN_NUMBER", "\"+33663144269\"")
        buildConfigField("String", "OFFICE_NUMBER", "\"+33699945152\"")
        buildConfigField("String", "API_BASE_URL", "\"https://mwatch.p.zacharie.org\"")
        buildConfigField("int", "RINGS_BEFORE_ANSWER", "4")
        buildConfigField("long", "RING_DURATION_MS", "3000L")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.03.00"))
    implementation("androidx.wear.compose:compose-material:1.4.1")
    implementation("androidx.wear.compose:compose-foundation:1.4.1")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("androidx.wear.tiles:tiles:1.4.1")
    implementation("androidx.wear.protolayout:protolayout:1.2.1")
    implementation("androidx.wear.protolayout:protolayout-material:1.2.1")
    implementation("com.google.guava:guava:33.3.1-android")
}
