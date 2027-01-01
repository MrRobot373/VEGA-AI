plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.gemai.demoui"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gemai.demoui"
        minSdk = 28
        targetSdk = 35
        versionCode = 9
        versionName = "1.4.2"
        // Head units are ARM: leaving out the x86 copies keeps the APK lean (the speech engine alone is 60 MB per ABI).
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // The offline ear (sherpa-onnx + IndicConformer, and TinyASR) comes from fetch_ear.sh and fetch_tiny.sh, not from git.
    sourceSets["main"].assets.srcDir("ear/assets")
    // The car maker's message list (car-bus.tsv) belongs to the car maker: it is not in this repository. See gemcar/CarBus.kt.
    sourceSets["main"].assets.srcDir("car")
    sourceSets["main"].jniLibs.srcDir("ear/jniLibs")
    androidResources { noCompress += "tzf"; noCompress += "bin" }
    // The speech models are compressed (75 MB less to download); they are unpacked once, in the background, at start.
    // The speech engine's C and C++ interfaces aren't used from Kotlin.
    packaging { jniLibs { excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so") } }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // The simulated USB port and car, used by the tests of both apps.
    sourceSets["test"].java.srcDir("src/testShared/java")
    testOptions { unitTests { isIncludeAndroidResources = true } }

    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    // Live 3D car in the sidebar.
    implementation("com.google.android.filament:filament-android:1.69.5")
    implementation("com.google.android.filament:gltfio-android:1.69.5")
    implementation("com.google.android.filament:filament-utils-android:1.69.5")
    implementation(project(":gemcar"))
    implementation(project(":gemvoice"))
    // Offline speech recognition (Apache-2.0); fetched with its models by fetch_ear.sh.
    implementation(files("ear/libs/sherpa-onnx-2.0.4.aar"))
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
}

// Fetch the offline ear before the first build (checked by SHA-256; skipped when already present).
val fetchEar by tasks.registering(Exec::class) {
    workingDir = projectDir
    commandLine("bash", "fetch_ear.sh")
    onlyIf { !file("ear/libs/sherpa-onnx-2.0.4.aar").exists() || !file("ear/assets/ear/hi/model.int8.onnx").exists() }
}
tasks.named("preBuild") { dependsOn(fetchEar) }
