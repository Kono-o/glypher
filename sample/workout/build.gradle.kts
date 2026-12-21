plugins {
    alias(libs.plugins.glypher.android.application)
    alias(libs.plugins.glypher.android.compose)
}

// A whole app that uses Glypher Connect, small enough to read in one go. Start with MainActivity.kt.
android {
    namespace = "dev.glypher.sample.workout"
    defaultConfig {
        applicationId = "dev.glypher.sample.workout"
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    // In your own app: implementation("dev.glypher:connect:1.0.0")
    implementation(projects.connect)
    implementation(libs.androidx.activity.compose)
}
