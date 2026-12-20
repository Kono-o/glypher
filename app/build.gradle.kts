import java.util.Properties

plugins {
    alias(libs.plugins.glypher.android.application)
    alias(libs.plugins.glypher.android.compose)
}

android {
    namespace = "dev.glypher.app"

    defaultConfig {
        applicationId = "dev.glypher"
        // One number to bump for a release; the tag is v<version>.
        val version = providers.gradleProperty("glypherVersion").get()
        versionName = version
        versionCode = version.substringBefore('-').split('.').map(String::toInt).let { (major, minor, patch) -> maxOf(1, major * 10_000 + minor * 100 + patch) }
        // Nothing's API key. Not required when targeting Android 16+, but Nothing recommends keeping
        // the entry. Debug/dev builds use "test"; pass -PglypherNothingKey=... for a real key.
        manifestPlaceholders["nothingKey"] = providers.gradleProperty("glypherNothingKey").getOrElse("test")
    }

    // Signing details live outside the repository: keystore.properties on a developer's machine,
    // environment variables on the build server. Without them release builds are left unsigned.
    val signing = Properties().apply { rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }
    fun secret(key: String, env: String): String? = signing.getProperty(key) ?: providers.environmentVariable(env).orNull
    val store = secret("storeFile", "GLYPHER_KEYSTORE")?.let(::file)?.takeIf { it.exists() }
    if (store != null) signingConfigs.create("release") {
        storeFile = store
        storePassword = secret("storePassword", "GLYPHER_KEYSTORE_PASSWORD")
        keyAlias = secret("keyAlias", "GLYPHER_KEY_ALIAS") ?: "glypher"
        keyPassword = secret("keyPassword", "GLYPHER_KEY_PASSWORD") ?: storePassword
    }

    buildFeatures.buildConfig = true

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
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
