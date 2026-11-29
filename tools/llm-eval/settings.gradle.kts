// Standalone JVM tool: runs VEGA's on-device-model fallback (same prompt code as the app) with the real model file
// through LiteRT-LM's JVM build, to measure answer quality before it reaches a head unit. Not part of the app build.
pluginManagement {
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral() }
}
rootProject.name = "llm-eval"
