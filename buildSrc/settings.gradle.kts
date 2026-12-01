// buildSrc is a build of its own: the root settings' repositories and catalog do not reach it.
// It holds build logic only (VersionCode.kt, docs/adr/0003). The version catalog is shared so
// JUnit's version lives in one place.
dependencyResolutionManagement {
    repositories {
        // Google's Maven Central mirror first, as in the root settings (HTTP 429s, issue #42).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "buildSrc"
