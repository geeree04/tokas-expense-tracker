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
        versionCode = 6
        versionName = providers.gradleProperty("tokas.version").get()
        testInstrumentationRunner = "io.github.geeree04.tokas.TestRunner"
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
    implementation(project(":model"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    // Its model is inside the app, so photos are read without internet.
    implementation(libs.mlkit.text)
    // Asks for the permission for the hidden folder in Google Drive.
    implementation(libs.play.auth)
    // Reads the words of bank statements. It asks for an old Bouncy Castle, which opens PDFs with
    // a password, so the newest is named here. The rest of it is only for signed files.
    implementation(libs.pdfbox.android) {
        exclude(group = "org.bouncycastle", module = "bcpkix-jdk15to18")
        exclude(group = "org.bouncycastle", module = "bcutil-jdk15to18")
    }
    implementation(libs.bouncycastle)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
