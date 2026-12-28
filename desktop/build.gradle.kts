import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

java {
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(project(":screens"))
    implementation(project(":store-desktop"))

    testImplementation(kotlin("test"))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.coroutines)
}

tasks.test {
    // Each test class starts from nothing, as the app does.
    forkEvery = 1
}

compose.desktop {
    application {
        mainClass = "io.github.geeree04.tokas.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "ToKas"
            // Windows installers need a version that starts at 1.
            packageVersion = "1.0.0"
            windows { iconFile = project.file("src/main/icons/tokas.ico") }
        }
    }
}
