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

// For other apps: the library, and an app that shows how to use it.
include(":connect")
include(":sample:workout")

// Pretend apps for looking at the connected apps screens. Left out unless asked for: ./gradlew -Pdemos :sample:demos:assembleDebug
if (providers.gradleProperty("demos").isPresent) include(":sample:demos")
