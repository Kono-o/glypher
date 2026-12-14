plugins {
    alias(libs.plugins.glypher.android.application)
    alias(libs.plugins.glypher.android.compose)
}

android {
    namespace = "dev.glypher.app"

    defaultConfig {
        applicationId = "dev.glypher"
        versionCode = 1
        versionName = "0.1.0-dev"
        // Nothing's API key. Not required when targeting Android 16+, but Nothing recommends keeping
        // the entry. Debug/dev builds use "test"; pass -PglypherNothingKey=... for a real key.
        manifestPlaceholders["nothingKey"] = providers.gradleProperty("glypherNothingKey").getOrElse("test")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Unsigned unless a signing config is added locally (never commit keystores).
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

val glyphSdk = file("libs/glyph-matrix-sdk-2.0.aar")
if (!glyphSdk.exists()) {
    throw GradleException(
        "Missing ${glyphSdk.relativeTo(rootDir)}. Run ./scripts/fetch-glyph-sdk.sh first " +
            "(Nothing's SDK licence does not allow it to be committed to this repository).",
    )
}

dependencies {
    implementation(projects.engine)
    // Nothing Glyph Matrix SDK, packaged into the APK. Fetched by scripts/fetch-glyph-sdk.sh.
    implementation(files(glyphSdk))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
