plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.vega.webshell"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.vega.webshell"
        minSdk = 28
        targetSdk = 35
        versionCode = 2
        versionName = "0.2-eval"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug") // private evaluation build
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    // GLB models are already compressed; keep them stored so the WebView reads them quickly
    androidResources { noCompress += listOf("glb", "wasm", "webp") }
}

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
}
