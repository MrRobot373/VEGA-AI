// Vega Voice Lab: a test app for the head unit. Speak a command, see what each stage heard and decided, and how long
// each stage took on this hardware. Models are fetched by fetch_models.sh into assets-gen/ and libs/ (not in git).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.vega.voicelab"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.vega.voicelab"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a") }   // the GT6 (Snapdragon 665) is 64-bit ARM
    }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("debug") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    sourceSets["main"].assets.srcDir("assets-gen")
    androidResources { noCompress += listOf("onnx", "tsv", "wav") }
    packaging {
        jniLibs { pickFirsts += "**/libonnxruntime.so"; useLegacyPackaging = true }   // sherpa-onnx and ORT both ship ORT 1.28
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(project(":vega-engine-core"))
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.28.0")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
}
