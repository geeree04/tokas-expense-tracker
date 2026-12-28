plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "io.github.geeree04.tokas.store.android"
    compileSdk {
        version = release(libs.versions.sdk.get().toInt()) {
            minorApiLevel = libs.versions.sdkMinor.get().toInt()
        }
    }

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":store"))
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite)

    androidTestImplementation(testFixtures(project(":store")))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
