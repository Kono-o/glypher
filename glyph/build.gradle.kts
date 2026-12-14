plugins {
    alias(libs.plugins.glypher.android.library)
}

android {
    namespace = "dev.glypher.glyph"
}

dependencies {
    api(projects.core.matrix)
    api(libs.kotlinx.coroutines.android)
    // Nothing's Glyph Matrix SDK. Not redistributable: run scripts/fetch-glyph-sdk.sh.
    // compileOnly here; :app packages it. This is the ONLY module that may import com.nothing.*.
    compileOnly(files("../app/libs/glyph-matrix-sdk-2.0.aar"))

    testImplementation(libs.kotlinx.coroutines.test)
}
