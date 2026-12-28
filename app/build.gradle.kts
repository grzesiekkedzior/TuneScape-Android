buildscript {
    dependencyLocking {
        lockMode.set(LockMode.STRICT)
    }
    configurations.named("classpath") {
        resolutionStrategy.activateDependencyLocking()
    }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

dependencyLocking {
    lockAllConfigurations()
    lockMode.set(LockMode.STRICT)
}

android {
    namespace = "io.github.grzesiekkedzior.tunescape"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "io.github.grzesiekkedzior.tunescape"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "io.github.grzesiekkedzior.tunescape.PlaybackTestRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets {
        getByName("test").kotlin.directories.add("src/sharedTest/kotlin")
        getByName("androidTest").kotlin.directories.add("src/sharedTest/kotlin")
    }
}

dependencies {
    constraints {
        // AGP 9.5.3 resolves its Lint worker separately. An AGP upgrade must reverify this configuration.
        add("androidLintTool", "com.google.guava:guava:${providers.gradleProperty("buildToolGuavaVersion").get()}") {
            because("CVE-2026-102554 in the independent Lint worker")
        }
        implementation(libs.guava) { because("CVE-2026-102554") }
    }

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.okhttp)
    implementation(libs.gson)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.startup.runtime)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.session)
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.okhttp.tls)
    androidTestImplementation(libs.mockwebserver)
    androidTestImplementation(libs.okhttp.tls)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

val legalAssets = layout.buildDirectory.dir("generated/legalAssets")
val releaseModules = configurations.matching { it.name == "releaseRuntimeClasspath" }.elements.map { it.single() }.flatMap {
    it.incoming.artifacts.resolvedArtifacts
}.map { artifacts ->
    artifacts.mapNotNull { artifact ->
        (artifact.id.componentIdentifier as? org.gradle.api.artifacts.component.ModuleComponentIdentifier)
            ?.displayName
    }.distinct().sorted()
}

val prepareLegalAssets = tasks.register<Sync>("prepareLegalAssets") {
    into(legalAssets)
    from(rootProject.file("LICENSE"))
    from(rootProject.file("docs/licenses/stage-1b2a3")) {
        include("androidx-LICENSE.txt", "public-suffix-*.txt", "source-attributions.txt")
    }
    from(rootProject.file("docs/audits/stage-1b2a2/notices")) {
        include("kotlin-*.txt")
        exclude("kotlin-NOTICE.txt")
    }
    val modules = releaseModules
    inputs.property("modules", modules)
    doLast {
        destinationDir.resolve("modules.txt").writeText(modules.get().joinToString("\n"))
    }
}

android.sourceSets["main"].assets.srcDir(legalAssets.get().asFile)
tasks.named("preBuild").configure { dependsOn(prepareLegalAssets) }
