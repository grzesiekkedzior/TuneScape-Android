pluginManagement {
    // Daemon JVM criteria select a vendor and Java major version only.
    check(System.getProperty("java.vendor") == "Eclipse Adoptium" &&
        System.getProperty("java.runtime.version") == "25.0.5.1+2-LTS"
    ) {
        "TuneScape requires Eclipse Temurin 25.0.5.1+2. Select it as the Gradle JDK."
    }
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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "TuneScape"
include(":app")
