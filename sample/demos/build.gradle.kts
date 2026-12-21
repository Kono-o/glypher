plugins {
    alias(libs.plugins.glypher.android.application)
    alias(libs.plugins.glypher.android.compose)
}

// Three pretend apps from one source: each has its own name, icon and pack, and a button for every event in it.
android {
    namespace = "dev.glypher.sample.demos"
    defaultConfig {
        applicationId = "dev.glypher.demo"
        versionCode = 1
        versionName = "1.0"
    }
    flavorDimensions += "app"
    productFlavors {
        create("nosh") { dimension = "app"; applicationIdSuffix = ".nosh" }
        create("tomato") { dimension = "app"; applicationIdSuffix = ".tomato" }
        create("pitch") { dimension = "app"; applicationIdSuffix = ".pitch" }
    }
}

dependencies {
    implementation(projects.connect)
    implementation(libs.androidx.activity.compose)
}
