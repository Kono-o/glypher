pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "glypher"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

// Pure Kotlin/JVM modules: no Android dependency, fully unit-testable on the JVM.
include(":core:model")
include(":core:matrix")
include(":core:render")
include(":core:rules")
include(":core:toys")
include(":core:glyphtone")

// Android modules.
include(":data")
include(":glyph")
include(":engine")
include(":app")
