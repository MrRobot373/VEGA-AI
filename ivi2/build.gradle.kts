import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The second look: its own app, installed next to the primary one. It shares the primary app's voice, car and device
// code (the four folders below) and has its own screens; the primary app's screens are not part of it.
val shared = "../app/src/main/java/com/gemai/demoui"

android {
    namespace = "com.gemai.ivi2"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gemai.ivi2"
        minSdk = 29
        targetSdk = 35
        versionCode = 14
        versionName = "1.11.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    sourceSets["main"].java.srcDirs("$shared/platform", "$shared/model", "$shared/voice", "$shared/apps")
    sourceSets["main"].assets.srcDirs("../app/ear/assets", "../app/ear/who", layout.buildDirectory.dir("vehicle"))
    sourceSets["main"].jniLibs.srcDir("../app/ear/jniLibs")
    androidResources { noCompress += "tzf"; noCompress += "bin" }
    sourceSets["test"].java.srcDir("../app/src/testShared/java")
    packaging { jniLibs { excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so") } }

    // The release signature lives outside the repository: -Psigning=/path/to/keystore.properties.
    val signing = (project.findProperty("signing") as String?)?.let(::file)
    if (signing != null) signingConfigs.create("release") {
        val p = Properties().apply { signing.inputStream().use(::load) }
        storeFile = signing.resolveSibling(p.getProperty("storeFile")); storePassword = p.getProperty("storePassword"); keyAlias = p.getProperty("keyAlias"); keyPassword = p.getProperty("keyPassword")
    }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.findByName("release") } }
    lint { checkReleaseBuilds = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    buildFeatures { compose = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation(project(":gemcar"))
    implementation(project(":gemvoice"))
    implementation(files("../app/ear/libs/sherpa-onnx-2.0.4.aar"))
    testImplementation("junit:junit:4.13.2")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
}

// The car in this look's pictures: its features and manual, from the primary app. The pictured car has front fog lamps.
val vehicle by tasks.registering(Sync::class) {
    inputs.property("features", 2) // raise it when the replacements below change: Gradle doesn't see them
    from("../app/src/main/assets/vehicles/gms-se-pet") {
        include("profile.json", "manual.txt")
        filesMatching("profile.json") { filter { it.replace("\"front_fog\": false", "\"front_fog\": true, \"seat_height\": true, \"mood_zones\": true").replace("\"fog_front\": false", "\"fog_front\": true") } }
    }
    into(layout.buildDirectory.dir("vehicle/vehicles/gms-se-pet"))
}
// The offline ear is fetched by the primary app's script (checked by SHA-256; skipped when already present).
val fetchEar by tasks.registering(Exec::class) {
    workingDir = file("../app")
    commandLine("bash", "fetch_ear.sh")
    onlyIf { listOf("libs/sherpa-onnx-2.0.4.aar", "assets/ear/hi/model.int8.onnx", "assets/ear/mix/cached_decode.onnx", "assets/ear/en/encoder.int8.onnx", "who/ear/who.onnx").any { !file("../app/ear/$it").exists() } }
}
tasks.named("preBuild") { dependsOn(vehicle, fetchEar) }
