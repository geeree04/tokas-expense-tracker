pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "tokas"

include(":engine", ":model", ":ai")
include(":store", ":store-android", ":store-desktop", ":sync")
include(":screens")
include(":android", ":desktop")
