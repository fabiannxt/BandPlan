pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "BandPlan"
include(":app")
// Gemeinsamer Teil für Android und Windows (Kotlin Multiplatform)
include(":shared")
// Windows-App (nur Demos)
include(":desktopApp")
