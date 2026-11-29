plugins {
    kotlin("jvm") version "2.1.0"
    kotlin("plugin.serialization") version "2.1.0"
    application
}
kotlin { jvmToolchain(21); compilerOptions { freeCompilerArgs.add("-Xskip-metadata-version-check") } }
sourceSets["main"].kotlin.srcDirs(
    "src/main/kotlin",
    "../../app/src/main/java/com/vega/ivi/voice/nlu",       // the app's command engine, unchanged
    "../../app/src/main/java/com/vega/ivi/assistant/llm",   // prompt + answer parsing (pure Kotlin only)
)
dependencies {
    implementation("com.google.ai.edge.litertlm:litertlm-jvm:0.16.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}
application { mainClass.set("vega.eval.MainKt") }
tasks.named<JavaExec>("run") {
    workingDir = rootDir.parentFile.parentFile; jvmArgs("-Xmx6g")
    System.getProperty("vega.variant")?.let { systemProperty("vega.variant", it) }
}
