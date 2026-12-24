plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val authApiBaseUrl = (
    (project.findProperty("metadetectAuthApiBaseUrl") as String?)
        ?: System.getenv("METADETECT_AUTH_API_BASE_URL")
        ?: ""
).trim().trimEnd('/')

val escapedAuthApiBaseUrl = authApiBaseUrl
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")

android {
    buildFeatures {
        buildConfig = true
    }

    namespace = "com.wadetector.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.wadetector.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "AUTH_API_BASE_URL", "\"" + escapedAuthApiBaseUrl + "\"")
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

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget("17"))
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
}
