plugins {
    alias(libs.plugins.glypher.jvm.library)
}

dependencies {
    api(projects.core.matrix)
}
