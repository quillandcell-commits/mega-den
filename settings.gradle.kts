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
// The Gearsystem 8-bit core (GPLv3: Master System, Game Gear, SG-1000). See core-gearsystem/README.txt.
include(":core-gearsystem")
