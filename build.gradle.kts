plugins {
    alias(libs.plugins.android.lint) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose) apply false
}

subprojects {
    tasks.withType<Test>().configureEach {
        // Tests leave nothing in the folders of the person who runs them.
        val own = temporaryDir.path
        systemProperty("java.io.tmpdir", own)
        systemProperty("pdfbox.fontcache", own)
    }
}
