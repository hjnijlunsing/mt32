cmake_minimum_required(VERSION 3.22)
project(mt32_android LANGUAGES CXX)

include(FetchContent)
set(libmt32emu_SHARED ON CACHE BOOL "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
FetchContent_Declare(munt
    URL https://codeload.github.com/munt/munt/tar.gz/5ee078a761d35cdd3d27000b551c12d11df6a60b
    URL_HASH SHA256=f2c0885a6a9b40329019424afddf800d53b4a85b2f8d23658a246d2883201b0c
    SOURCE_SUBDIR mt32emu)
FetchContent_MakeAvailable(munt)
add_library(mt32_android SHARED bridge.cpp)
target_compile_definitions(mt32_android PRIVATE MT32EMU_API_TYPE=1)
target_link_libraries(mt32_android PRIVATE mt32emu)
