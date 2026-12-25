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
        versionCode = 4
        versionName = "0.4.0-connection-monitor"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
