pluginManagement {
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
        google()
        mavenCentral()
    }
}

rootProject.name = "DesaAndroidAdmin"

include(":app")
include(":core:model")
include(":core:auth")
include(":core:network")
include(":core:database")
include(":core:ui")
include(":feature:auth")
include(":feature:dashboard")
include(":feature:meetings")
include(":feature:records")
include(":feature:content")
include(":feature:settings")
