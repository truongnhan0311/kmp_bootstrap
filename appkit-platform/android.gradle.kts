// The module's Android setup, loaded with `apply(from = ...)` from build.gradle.kts (only when NOT desktopOnly).
//
// Do NOT write `extensions.configure<com.android.build.gradle.LibraryExtension>(...)`: a script loaded this way cannot see the Android Gradle
// Plugin classes at compile time ("Unresolved reference: android" on CI/Mac), so configure through (dynamic) property names, with no AGP class dependency.
// Nested blocks are fetched with a getter and then set: `"defaultConfig" { }` does not work because it takes an Action with a parameter.
extensions.getByName("android").withGroovyBuilder {
    setProperty("namespace", "kmp.bootstrap.appkit.platform")
    setProperty("compileSdk", 36)
    (getProperty("defaultConfig") as Any).withGroovyBuilder { setProperty("minSdk", 26) }
    (getProperty("compileOptions") as Any).withGroovyBuilder {
        setProperty("sourceCompatibility", JavaVersion.VERSION_17)
        setProperty("targetCompatibility", JavaVersion.VERSION_17)
    }
}
