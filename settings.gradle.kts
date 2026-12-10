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

rootProject.name = "Mega Den"

include(":app")
// The ClownMDEmu emulator core (AGPLv3), built as its own native library. See core-clownmdemu/README.txt.
include(":core-clownmdemu")
