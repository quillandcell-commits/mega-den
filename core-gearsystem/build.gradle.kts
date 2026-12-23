// :core-gearsystem - the Gearsystem libretro emulator core (Master System, Game Gear, SG-1000),
// isolated in its own module.
//
// License: GNU GPL v3 (Gearsystem; its FM chip is emu2413, MIT). Contains no app code: it only
// compiles third_party/gearsystem-libretro into libgearsystem_libretro.so. The app loads it at
// runtime (dlopen) through the libretro C API, between games (see EmulatorSession).
plugins {
    id("com.android.library")
}

android {
    namespace = "com.quillandcell.megaden.core.gearsystem"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        ndk {
            // arm64 / armv7 = real phones and TV boxes; x86_64 = the Android Studio emulator
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                // Must match the app module (one shared C++ runtime per app).
                arguments += "-DANDROID_STL=c++_shared"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
