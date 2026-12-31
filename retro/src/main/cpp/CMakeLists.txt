cmake_minimum_required(VERSION 3.22)
project(forjaretro CXX)
set(CMAKE_CXX_STANDARD 17)
add_library(forjaretro SHARED jni.cpp nucleo.cpp tela.cpp xbrz/xbrz.cpp)
target_compile_options(forjaretro PRIVATE -O3 -Wall -Wno-unused-function)
target_link_libraries(forjaretro aaudio android nativewindow log EGL GLESv3 z dl)
target_link_options(forjaretro PRIVATE -Wl,-z,max-page-size=16384 -s)   # -s: sem os símbolos de depuração
