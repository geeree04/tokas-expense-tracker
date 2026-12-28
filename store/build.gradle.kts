plugins {
    `java-library`
    `java-test-fixtures`
    alias(libs.plugins.android.lint)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

dependencies {
    api(project(":engine"))

    // The shared tests use JUnit 4, because that is the version that also runs on a phone.
    testFixturesApi(libs.junit4)

    testImplementation(libs.junit4)
}
