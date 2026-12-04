// VEGA Drive: native Kotlin/Compose car UI for Android head units (1920x720). Standalone; not part of the VEGA voice app build.
pluginManagement {
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral() }
}
rootProject.name = "ivi-native"
include(":app")
