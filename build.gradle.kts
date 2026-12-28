// Top-level build file where you can add configuration options common to all sub-projects/modules.
// Resolve the AGP plugin's JVM Guava independently of the app runtime.
buildscript {
    dependencyLocking {
        lockMode.set(LockMode.STRICT)
    }
    configurations.named("classpath") {
        resolutionStrategy.activateDependencyLocking()
    }
    val guavaVersion = providers.gradleProperty("buildToolGuavaVersion").get()
    val checkerQualVersion = providers.gradleProperty("buildToolCheckerQualVersion").get()
    dependencies {
        constraints {
            add("classpath", "com.google.guava:guava:$guavaVersion") {
                because("CVE-2026-102554")
            }
            add("classpath", "org.checkerframework:checker-qual:$checkerQualVersion") {
                because("Retain the audited version used by AGP tooling after Guava drops its request")
            }
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
