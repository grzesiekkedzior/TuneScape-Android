pluginManagement {
    // Daemon JVM criteria select a vendor and Java major version only.
    check(System.getProperty("java.vendor") == "Eclipse Adoptium" &&
        System.getProperty("java.runtime.version") == "25.0.5.1+2-LTS"
    ) {
        "TuneScape requires Eclipse Temurin 25.0.5.1+2. Select it as the Gradle JDK."
    }
    repositories {
        exclusiveContent {
            forRepository { google() }
            filter {
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("androidx")
            }
        }
        exclusiveContent {
            forRepository { gradlePluginPortal() }
            filter {
                includeModule(
                    "org.gradle.toolchains.foojay-resolver-convention",
                    "org.gradle.toolchains.foojay-resolver-convention.gradle.plugin"
                )
                includeModule("org.gradle.toolchains", "foojay-resolver")
            }
        }
        mavenCentral()
    }
}
buildscript {
    dependencyLocking {
        // Keep the settings plugin graph separate from the version catalog.
        lockFile.set(layout.settingsDirectory.file("settings-plugins.lockfile"))
        lockMode.set(LockMode.STRICT)
    }
    configurations.named("classpath") {
        resolutionStrategy.activateDependencyLocking()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        exclusiveContent {
            forRepository { google() }
            filter {
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("androidx")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "TuneScape"
include(":app")
