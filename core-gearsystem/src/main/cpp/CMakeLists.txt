# ---------------------------------------------------------------------------------------------
# libgearsystem_libretro.so: the Gearsystem Master System / Game Gear / SG-1000 emulator core,
# libretro port, GPLv3. Mega Den change: its YM2413 (FM sound) emulator is Okazaki's emu2413
# (MIT) instead of the non-commercial Genesis Plus GX code (see third_party/README.txt).
# ---------------------------------------------------------------------------------------------
cmake_minimum_required(VERSION 3.22.1)
project(gearsystem_core C CXX)

set(GS_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/gearsystem-libretro")
set(EMU2413_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/emu2413")
set(SRC ${GS_DIR}/src)

file(GLOB GS_MEMORY_RULES ${SRC}/*MemoryRule.cpp)
add_library(gearsystem_libretro SHARED
    ${GS_DIR}/platforms/libretro/libretro.cpp
    ${GS_DIR}/platforms/libretro/libretro_link.cpp
    ${SRC}/Audio.cpp
    ${SRC}/Cartridge.cpp
    ${SRC}/GameGearIOPorts.cpp
    ${SRC}/MarkIIILink.cpp
    ${SRC}/GearsystemCore.cpp
    ${SRC}/Input.cpp
    ${GS_MEMORY_RULES}
    ${SRC}/Memory.cpp
    ${SRC}/opcodes.cpp
    ${SRC}/opcodes_cb.cpp
    ${SRC}/opcodes_ed.cpp
    ${SRC}/Processor.cpp
    ${SRC}/SmsIOPorts.cpp
    ${SRC}/Video.cpp
    ${SRC}/YM2413.cpp
    ${SRC}/VgmRecorder.cpp
    ${SRC}/TraceLogger.cpp
    ${SRC}/Profiler.cpp
    ${SRC}/audio/Blip_Buffer.cpp
    ${SRC}/audio/Sms_Apu.cpp
    ${SRC}/audio/Stereo_Buffer.cpp
    ${SRC}/audio/emu2413/ym2413_shim.c
    ${EMU2413_DIR}/emu2413.c
    ${GS_DIR}/platforms/shared/dependencies/miniz/miniz.c)

target_include_directories(gearsystem_libretro PRIVATE
    ${GS_DIR}/platforms/libretro ${SRC} ${GS_DIR}/platforms/shared/dependencies/miniz)
target_compile_definitions(gearsystem_libretro PRIVATE
    __LIBRETRO__ GS_DISABLE_DISASSEMBLER GS_DISABLE_VGMRECORDER MINIZ_NO_TIME
    EMULATOR_BUILD="3.9-den")
set_target_properties(gearsystem_libretro PROPERTIES
    C_STANDARD 99
    CXX_STANDARD 11
    C_VISIBILITY_PRESET hidden
    CXX_VISIBILITY_PRESET hidden)
target_compile_options(gearsystem_libretro PRIVATE -O3 -fno-strict-aliasing -fno-exceptions
    -Wno-unused-parameter -Wno-unused-function -Wno-sign-compare -Wno-unused-variable)
target_link_libraries(gearsystem_libretro m)

# Only the libretro API is exported.
target_link_options(gearsystem_libretro PRIVATE
    "-Wl,--version-script=${GS_DIR}/platforms/libretro/link.T"
    # 16 KB page-size alignment, required for Play uploads targeting Android 15+.
    "-Wl,-z,max-page-size=16384")
