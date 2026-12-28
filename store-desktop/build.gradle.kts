plugins {
    `java-library`
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

dependencies {
    api(project(":store"))
    implementation(libs.sqlite.jdbc.crypt)
    implementation(libs.jna.platform)

    testImplementation(testFixtures(project(":store")))
    testImplementation(libs.junit4)
}
