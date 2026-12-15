pluginManagement {
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral() }
}
rootProject.name = "VEGA"
include(":app")
// Shared voice-engine library (also used by Gem): vega-engine/core
include(":vega-engine-core")
project(":vega-engine-core").projectDir = file("vega-engine/core")
// Head-unit test app for the voice stack: vega-engine/voicelab
include(":vega-engine-voicelab")
project(":vega-engine-voicelab").projectDir = file("vega-engine/voicelab")
