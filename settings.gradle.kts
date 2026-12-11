pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "yilinreading"

include(":app")
include(":core:model")
include(":core:common")
include(":core:network")
include(":core:data")
include(":core:designsystem")
include(":media")
include(":feature:bookshelf")
include(":feature:home")
include(":feature:study")
include(":feature:shadowing")
include(":feature:login")
