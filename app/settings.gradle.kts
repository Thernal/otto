@file:Suppress("UnstableApiUsage")

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        // JediTerm, the desktop app's terminal, is published only to JetBrains' own repository.
        maven("https://packages.jetbrains.team/maven/p/ij/intellij-dependencies") {
            mavenContent { includeGroup("org.jetbrains.jediterm") }
        }
    }
}

rootProject.name = "Otto"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

// build-kit: includeBuild("build-logic"), module discovery under app.modules.areas, `create`'s arguments.
apply(from = "gradle/app-settings.gradle.kts")
