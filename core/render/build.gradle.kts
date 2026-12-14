plugins {
    alias(libs.plugins.glypher.jvm.library)
}

dependencies {
    api(projects.core.model)
    api(projects.core.matrix)
}
