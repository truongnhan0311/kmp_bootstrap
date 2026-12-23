// -PdesktopOnly=true: build only the JVM target, for machines that cannot reach Google Maven (CI, sandboxes). By default Android + iOS too.
val desktopOnly = providers.gradleProperty("desktopOnly").orNull == "true"

pluginManagement {
    val desktopOnlyProp = providers.gradleProperty("desktopOnly").orNull == "true"
    repositories {
        mavenCentral()
        gradlePluginPortal()
        if (!desktopOnlyProp) google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        if (!desktopOnly) google()
    }
}

rootProject.name = "kmp_bootstrap"
include(":appkit-core", ":appkit-network", ":appkit-push", ":appkit-reminder", ":appkit-platform", ":appkit-iot", ":appkit-mqtt", ":appkit-webrtc", ":appkit-ui", ":appkit-hig")
