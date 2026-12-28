plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "io.github.geeree04.tokas"
    compileSdk {
        version = release(libs.versions.sdk.get().toInt()) {
            minorApiLevel = libs.versions.sdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "io.github.geeree04.tokas"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.sdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    lint {
        // Also looks through the engine and the storage for Java that older phones do not have.
        checkDependencies = true
        warningsAsErrors = true
        // Versions are raised on purpose, not because a newer one appeared overnight.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":screens"))
    implementation(project(":store-android"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    // Its model is inside the app, so photos are read without internet.
    implementation(libs.mlkit.text)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
