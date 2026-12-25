plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "ru.podsstatus"
    compileSdk = 35
    defaultConfig {
        applicationId = "ru.podsstatus"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.5.0-airpods5-variants"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
