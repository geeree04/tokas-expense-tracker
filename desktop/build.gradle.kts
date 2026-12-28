import org.gradle.api.tasks.testing.logging.TestExceptionFormat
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
    implementation(project(":model"))
    implementation(project(":ai"))
    implementation(libs.pdfbox)

    testImplementation(kotlin("test"))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.coroutines)
}

tasks.test {
    // Each test class starts from nothing, as the app does.
    forkEvery = 1
    // Says which step of a long test went wrong, also on GitHub's computers.
    testLogging.exceptionFormat = TestExceptionFormat.FULL
}

compose.desktop {
    application {
        mainClass = "io.github.geeree04.tokas.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "ToKas"
            // Windows installers need a version that starts at 1.
            packageVersion = "1.0.0"
            description = "A private expenses tracker"
            vendor = "ToKas"
            // The libraries use these. ./gradlew :desktop:suggestRuntimeModules lists them.
            modules("java.instrument", "java.sql", "jdk.unsupported")
            windows {
                iconFile = project.file("src/main/icons/tokas.ico")
                // Never changed: Windows sees by it that a newer installer replaces the older one.
                upgradeUuid = "27644c03-4af3-4321-a08d-2e4b3490476f"
                // Only for the person who installs it, so no administrator is needed.
                perUserInstall = true
                // Not in the folder with the data, which has to stay when the app is removed.
                // The "\" is there twice, because the file that jpackage reads drops a single one.
                installationPath = """Programs\\ToKas"""
                menu = true
                shortcut = true
            }
        }
    }
}
