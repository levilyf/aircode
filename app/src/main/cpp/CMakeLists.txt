cmake_minimum_required(VERSION 3.22.1)
project(aircode_node LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(libnode SHARED IMPORTED)
set_target_properties(libnode PROPERTIES
    IMPORTED_LOCATION "${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libnode.so"
)

add_library(aircode_node SHARED
    native-lib.cpp
)

target_include_directories(aircode_node PRIVATE
    "${CMAKE_SOURCE_DIR}/include/node"
)

find_library(log-lib log)

target_link_libraries(aircode_node
    libnode
    android
    ${log-lib}
)
