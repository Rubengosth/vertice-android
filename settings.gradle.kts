pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Official Google Cloud Maven Central mirror, limited to the Kotlin dependencies.
        maven {
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
            content { includeGroup("org.jetbrains.kotlin"); includeGroup("org.jetbrains.kotlinx") }
        }
        mavenCentral()
    }
}
rootProject.name = "Vertice"
include(":app")
