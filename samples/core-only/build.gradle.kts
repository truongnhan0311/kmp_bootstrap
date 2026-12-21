plugins { kotlin("jvm") version "2.1.21"; application }
repositories { mavenCentral() }
dependencies {
    implementation("kmp.bootstrap:appkit-core")      // languages, logs, storage, crypto, cache only — NO Ktor/Firebase
}
application { mainClass.set("MainKt") }
