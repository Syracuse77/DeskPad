# Modified by Syracuse77 for DeX Touch Pro.
# Modified for the DeX Touch Pro mouse validation build.
cmake_minimum_required(VERSION 3.22.1)
project("deskpad")
add_library(deskpad SHARED uinput_jni.cpp)
target_compile_features(deskpad PRIVATE cxx_std_17)
target_link_options(deskpad PRIVATE "-Wl,-z,max-page-size=16384")
target_link_libraries(deskpad PRIVATE log)
