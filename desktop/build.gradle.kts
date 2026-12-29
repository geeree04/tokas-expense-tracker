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

// The name of the app at Google. It is public, as in every app that signs in.
val googleClientId = tasks.register("googleClientId") {
    val id = providers.gradleProperty("tokas.googleClientId").orElse("")
    val folder = layout.buildDirectory.dir("google")
    inputs.property("id", id)
    outputs.dir(folder)
    doLast { folder.get().file("google-client-id.txt").asFile.writeText(id.get()) }
}
sourceSets.main { resources.srcDir(googleClientId) }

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
            packageVersion = providers.gradleProperty("tokas.version").get()
            description = "A private expenses tracker"
            vendor = "ToKas"
            // The libraries use these. ./gradlew :desktop:suggestRuntimeModules lists them.
            modules("java.instrument", "java.sql", "jdk.crypto.ec", "jdk.unsupported")
            windows {
                iconFile = project.file("src/main/icons/tokas.ico")
                // Never changed: Windows sees by it that a newer installer replaces the older one.
                upgradeUuid = "27644c03-4af3-4321-a08d-2e4b3490476f"
                // Only for the person who installs it, so no administrator is needed.
                perUserInstall = true
                // Not in the folder with the data, which has to stay when the app is removed.
                // One folder only: with a folder inside a folder, the installer cannot be made.
                installationPath = "ToKas-app"
                menu = true
                shortcut = true
            }
        }
    }
}
