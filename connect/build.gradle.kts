plugins {
    alias(libs.plugins.glypher.android.library)
    `maven-publish`
}

// The library other apps use to talk to Glypher. Plain Java with no dependencies on purpose: it must
// fit into any Android project, whatever its Kotlin version. Its own version number, because it changes
// far less often than the app.
version = providers.gradleProperty("connectVersion").get()
group = "dev.glypher"

android {
    namespace = "dev.glypher.connect"
    enableKotlin = false
    defaultConfig { minSdk = 23 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    publishing { singleVariant("release") { withSourcesJar() } }
}

dependencies {
    // What it sends must be what Glypher reads, so the tests put the two together.
    testImplementation(projects.core.model)
    testImplementation(projects.core.render)
    testImplementation(libs.json)
}

afterEvaluate {
    publishing {
        publications.create<MavenPublication>("release") {
            from(components["release"])
            artifactId = "connect"
            pom {
                name = "Glypher Connect"
                description = "Show your app's events on the Glyph Matrix of the Nothing Phone (4a) Pro, through Glypher"
                url = "https://kono-o.github.io/glypher/"
                licenses { license { name = "MIT"; url = "https://github.com/Kono-o/glypher/blob/main/LICENSE" } }
                scm { url = "https://github.com/Kono-o/glypher" }
            }
        }
        // Published versions are kept in the repository and served with the guide; never change one.
        repositories.maven { name = "guide"; url = uri(rootProject.file("guide/maven")) }
    }
}

// A cookbook edit must invalidate the cached parser and renderer checks.
tasks.withType<Test>().configureEach {
    inputs.dir(rootProject.layout.projectDirectory.dir("guide/src/packs"))
}
