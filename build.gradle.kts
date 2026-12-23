buildscript {
    if (providers.gradleProperty("desktopOnly").orNull != "true") {
        repositories { google(); mavenCentral() }
        dependencies { classpath("com.android.tools.build:gradle:${libs.versions.agp.get()}") }
    }
}

plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
}

// Binary releases (other apps reuse the kit without its sources): every module publishes into a Maven repo in
// build/kit-repo; the .github/workflows/release.yml workflow zips it as kit-repo.zip and attaches it to the tag's GitHub Release.
// Apps download the zip of their pinned version, unpack it and declare `maven { url = uri(".kit-repo") }`.
subprojects {
    pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
        apply(plugin = "maven-publish")
        extensions.configure<PublishingExtension> {
            repositories { maven { name = "dist"; url = uri(rootProject.layout.buildDirectory.dir("kit-repo")) } }
        }
    }
}
