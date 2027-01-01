cmake_minimum_required(VERSION 3.22.1)
project(soundpad CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
add_library(soundpad SHARED jni.cpp)
# Optimised in debug builds too: an unoptimised synth engine cannot keep up with real time.
target_compile_options(soundpad PRIVATE -O3 -ffast-math -fno-finite-math-only -Wall -Wextra -Wno-unused-parameter)
target_link_libraries(soundpad aaudio log)
