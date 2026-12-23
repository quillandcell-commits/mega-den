# Host (desktop) tests for the native side: builds the ClownMDEmu core and the app's portable
# libretro frontend for Linux/macOS and runs them against the homebrew test ROM.
# The Android-only pieces (Oboe audio, OpenGL ES renderer, JNI) are covered by the app's
# instrumented test instead (app/src/androidTest).
#
#   python3 tools/testrom/make_test_rom.py        (only if you changed the generator)
#   cmake -S native-tests -B build/native-tests -DCMAKE_BUILD_TYPE=Release
#   cmake --build build/native-tests -j
#   ctest --test-dir build/native-tests --output-on-failure
cmake_minimum_required(VERSION 3.22.1)
project(den_native_tests C CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_subdirectory(../core-clownmdemu/src/main/cpp core-clownmdemu)
add_subdirectory(../core-gearsystem/src/main/cpp core-gearsystem)

set(FRONTEND "${CMAKE_CURRENT_SOURCE_DIR}/../app/src/main/cpp/frontend")
add_executable(den_host_tests
    host_tests.cpp
    ${FRONTEND}/core_api.cpp
    ${FRONTEND}/libretro_host.cpp
    ${FRONTEND}/emu_loop.cpp
    ${FRONTEND}/rewind_buffer.cpp
    ${FRONTEND}/state_file.cpp
    ${FRONTEND}/audio_resampler.cpp
    ${FRONTEND}/clownresampler_impl.c
    ${CMAKE_CURRENT_SOURCE_DIR}/../third_party/lz4/lz4.c)
target_include_directories(den_host_tests PRIVATE ${FRONTEND} ${CMAKE_CURRENT_SOURCE_DIR}/../third_party/lz4
    ${CMAKE_CURRENT_SOURCE_DIR}/../third_party/clownresampler)
target_link_libraries(den_host_tests dl pthread)
target_compile_options(den_host_tests PRIVATE -Wall -Wextra -O2)
add_dependencies(den_host_tests clownmdemu_libretro)

set(TEST_ROM "${CMAKE_CURRENT_SOURCE_DIR}/../app/src/main/assets/testrom/den_test_pattern.gen")
enable_testing()
add_test(NAME den_host_tests
         COMMAND den_host_tests $<TARGET_FILE:clownmdemu_libretro> ${TEST_ROM} ${CMAKE_CURRENT_BINARY_DIR}/scratch)

# 8-bit core (Gearsystem) with Mega Den's homebrew test games (tools/homebrew8).
add_executable(den_host_tests_8bit
    host_tests_8bit.cpp
    ${FRONTEND}/core_api.cpp
    ${FRONTEND}/libretro_host.cpp
    ${FRONTEND}/state_file.cpp
    ${FRONTEND}/audio_resampler.cpp
    ${FRONTEND}/clownresampler_impl.c)
target_include_directories(den_host_tests_8bit PRIVATE ${FRONTEND} ${CMAKE_CURRENT_SOURCE_DIR}/../third_party/clownresampler)
target_link_libraries(den_host_tests_8bit dl pthread)
target_compile_options(den_host_tests_8bit PRIVATE -Wall -Wextra -O2)
add_dependencies(den_host_tests_8bit gearsystem_libretro clownmdemu_libretro)
set(HOMEBREW8 "${CMAKE_CURRENT_SOURCE_DIR}/../app/src/test/resources/homebrew8")
add_test(NAME den_host_tests_8bit
         COMMAND den_host_tests_8bit $<TARGET_FILE:gearsystem_libretro> ${HOMEBREW8} ${CMAKE_CURRENT_BINARY_DIR}/scratch8
                 $<TARGET_FILE:clownmdemu_libretro> ${TEST_ROM})
