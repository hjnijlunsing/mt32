cmake_minimum_required(VERSION 3.22)
project(soundfont_module LANGUAGES CXX)

include(FetchContent)
FetchContent_Declare(fluid_android
    URL https://github.com/FluidSynth/fluidsynth/releases/download/v2.6.3/fluidsynth-v2.6.3-android24.zip
    URL_HASH SHA256=bd857239cceb9ac22e1b3702910b2639f77159be8262ea922a25fd34e66c8141)
FetchContent_GetProperties(fluid_android)
if(NOT fluid_android_POPULATED)
    FetchContent_Populate(fluid_android)
endif()

add_library(soundfont_module SHARED bridge.cpp)
target_compile_features(soundfont_module PRIVATE cxx_std_17)
target_include_directories(soundfont_module PRIVATE "${fluid_android_SOURCE_DIR}/include")

# Import the upstream Android shared library and the runtime dependencies it loads.
foreach(lib fluidsynth sndfile oboe FLAC ogg opus vorbis vorbisenc)
    add_library(${lib} SHARED IMPORTED)
    set_target_properties(${lib} PROPERTIES IMPORTED_LOCATION
        "${fluid_android_SOURCE_DIR}/lib/${ANDROID_ABI}/lib${lib}.so")
    target_link_libraries(soundfont_module PRIVATE ${lib})
endforeach()
