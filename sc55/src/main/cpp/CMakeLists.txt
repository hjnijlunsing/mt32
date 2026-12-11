cmake_minimum_required(VERSION 3.22)
project(nuked_sc55_android LANGUAGES CXX)

option(SC55_PARALLEL_PCM "Enable the experimental PCM worker" OFF)

include(FetchContent)
find_program(PATCH_EXECUTABLE patch REQUIRED)
FetchContent_Declare(nuked_sc55
    URL https://codeload.github.com/nukeykt/Nuked-SC55/tar.gz/0410d61474da6c013761625e2e27e4cf7643d2e0
    URL_HASH SHA256=bb0cc04ad65d49e2961fd34b0827449e6d7bdf807e27f90f3343b7952f830225)
FetchContent_GetProperties(nuked_sc55)
if(NOT nuked_sc55_POPULATED)
    FetchContent_Populate(nuked_sc55)
endif()

# Patch a build-local copy so the pinned upstream tree stays reusable.
set(core "${CMAKE_CURRENT_BINARY_DIR}/core")
configure_file(android-port.patch android-port.patch COPYONLY)
file(REMOVE_RECURSE "${core}/src")
file(COPY "${nuked_sc55_SOURCE_DIR}/src" DESTINATION "${core}")
execute_process(COMMAND "${PATCH_EXECUTABLE}" -p1 -i "${CMAKE_CURRENT_BINARY_DIR}/android-port.patch"
    WORKING_DIRECTORY "${core}" COMMAND_ERROR_IS_FATAL ANY)

if(SC55_PARALLEL_PCM)
    configure_file(pcm-worker.patch pcm-worker.patch COPYONLY)
    execute_process(COMMAND "${PATCH_EXECUTABLE}" -p1 -i "${CMAKE_CURRENT_BINARY_DIR}/pcm-worker.patch"
        WORKING_DIRECTORY "${core}" COMMAND_ERROR_IS_FATAL ANY)
endif()

add_library(nuked_sc55_android SHARED bridge.cpp
    "${core}/src/mcu.cpp"
    "${core}/src/mcu_interrupt.cpp"
    "${core}/src/mcu_opcodes.cpp"
    "${core}/src/mcu_timer.cpp"
    "${core}/src/submcu.cpp"
    "${core}/src/pcm.cpp"
    "${core}/src/lcd.cpp")
target_include_directories(nuked_sc55_android PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}" "${core}/src")
target_compile_features(nuked_sc55_android PRIVATE cxx_std_17)
target_compile_options(nuked_sc55_android PRIVATE -O2)

target_compile_definitions(nuked_sc55_android PRIVATE SC55_PARALLEL_PCM=$<BOOL:${SC55_PARALLEL_PCM}>)
