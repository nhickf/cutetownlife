rootProject.name = "cutetownlife"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    // Release convention from mobile-release-kit (releasekit.app): version source + release signing.
    includeBuild("build-logic/release-kit")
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
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

include(":composeApp")

include(":core:model")
include(":core:common")
include(":core:sim")
include(":core:ai")
include(":core:saves")
include(":core:netplay")
include(":core:designsystem")
include(":core:render")
include(":core:data")
include(":core:ui")
include(":core:testing")

include(":feature:setup")
include(":feature:world")
include(":feature:settings")
include(":feature:play")

include(":tools:sim-bots")
include(":tools:atlas")
