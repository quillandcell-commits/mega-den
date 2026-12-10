# ---------------------------------------------------------------------------------------------
# libclownmdemu_libretro.so: the ClownMDEmu Mega Drive / Genesis (+ Mega CD) emulator core,
# libretro port, AGPLv3. Built as one unity translation unit, exactly like upstream's
# libretro Makefile (Makefile.common: SOURCES_C := unity.c).
# ---------------------------------------------------------------------------------------------
cmake_minimum_required(VERSION 3.22.1)
project(clownmdemu_core C)

set(CORE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/clownmdemu-libretro")

add_library(clownmdemu_libretro SHARED ${CORE_DIR}/unity.c)
target_include_directories(clownmdemu_libretro PRIVATE ${CORE_DIR}/libretro-common/include)
target_compile_definitions(clownmdemu_libretro PRIVATE __LIBRETRO__ GIT_VERSION=" a4e557c")
set_target_properties(clownmdemu_libretro PROPERTIES
    C_STANDARD 99
    C_VISIBILITY_PRESET hidden)
# -O3: the 68000/Z80 interpreters and the FM synth are the hot paths.
target_compile_options(clownmdemu_libretro PRIVATE -O3 -fno-strict-aliasing
    -Wno-unused-parameter -Wno-unused-function -Wno-sign-compare -Wno-implicit-fallthrough)
target_link_libraries(clownmdemu_libretro m)

# Only the libretro API is exported.
target_link_options(clownmdemu_libretro PRIVATE
    "-Wl,--version-script=${CORE_DIR}/link.T"
    # 16 KB page-size alignment, required for Play uploads targeting Android 15+.
    "-Wl,-z,max-page-size=16384")
