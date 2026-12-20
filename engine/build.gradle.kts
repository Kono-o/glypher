plugins {
    alias(libs.plugins.glypher.android.library)
}

android {
    namespace = "dev.glypher.engine"
}

dependencies {
    api(projects.core.render)
    api(projects.core.rules)
    api(projects.core.toys)
    api(projects.data)
    api(projects.glyph)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.kotlinx.coroutines.test)
}
