cmake_minimum_required(VERSION 3.22.1)

project("svgengine")

# Compila el núcleo nativo en C++17 como librería compartida (.so) cargada vía JNI.
add_library(
    svgengine
    SHARED
    svg_native_engine.cpp
)

target_compile_features(svgengine PRIVATE cxx_std_17)

find_library(log-lib log)

target_link_libraries(
    svgengine
    ${log-lib}
)
