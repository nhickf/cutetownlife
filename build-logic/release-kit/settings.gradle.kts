// mobile-release-kit Gradle convention (plugin id "releasekit.app"), an included build:
// settings.gradle.kts of the app → pluginManagement { includeBuild("build-logic/release-kit") }.
dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
    versionCatalogs {
        create("libs") {
            // The app's catalog (needs an `agp` version); the fallback only lets the kit compile on its own.
            val appCatalog = file("../../gradle/libs.versions.toml")
            from(files(if (appCatalog.exists()) appCatalog else file("kit.versions.toml")))
        }
    }
}

rootProject.name = "release-kit"
