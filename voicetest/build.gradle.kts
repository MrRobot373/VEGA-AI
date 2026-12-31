plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The listening test: people read sentences aloud on the head unit, and two setups of offline recognisers write down what
// they hear. A tool for deciding, not part of the product. Before building: app/fetch_ear.sh and voicetest/fetch_tiny.sh.
android {
    namespace = "com.gemai.voicetest"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.gemai.voicetest"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        ndk { abiFilters += (project.findProperty("abis") as String? ?: "arm64-v8a").split(",") }
    }
    sourceSets["main"].java.srcDir(layout.buildDirectory.dir("shared/java"))
    sourceSets["main"].res.srcDir(layout.buildDirectory.dir("shared/res"))
    sourceSets["main"].assets.srcDirs("../app/ear/assets", "../app/ear/compare", "tiny/assets", layout.buildDirectory.dir("shared/assets"))
    sourceSets["main"].jniLibs.srcDir("../app/ear/jniLibs")
    packaging { jniLibs { excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so") } }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(project(":gemcar"))
    implementation(project(":gemvoice"))
    implementation(files("../app/ear/libs/sherpa-onnx-2.0.4.aar"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

// The TinyASR bridge, the manuals and the fonts, as the apps have them.
val sharedJava by tasks.registering(Sync::class) { from("../app/src/main/java") { include("com/gemai/demoui/voice/Tiny.kt") }; into(layout.buildDirectory.dir("shared/java")) }
val sharedRes by tasks.registering(Sync::class) { from("../ivi2/src/main/res") { include("font/*") }; into(layout.buildDirectory.dir("shared/res")) }
val sharedAssets by tasks.registering(Sync::class) { from("../app/src/main/assets") { include("vehicles/*/manual.txt") }; into(layout.buildDirectory.dir("shared/assets")) }
tasks.named("preBuild") { dependsOn(sharedJava, sharedRes, sharedAssets) }
