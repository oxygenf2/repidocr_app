# RepidOcr native OCR pre/post-processing.
# Pure C++17 + JNI: no OpenCV. ONNX Runtime itself is consumed from Kotlin via
# the onnxruntime-android AAR; this library covers the pixel-level work that is
# too slow in Kotlin — det preprocessing, DB post-processing (connected
# components -> convex hull -> min-area rect -> unclip), rotated rect crop for
# recognition, and CTC greedy decoding against the PP-OCRv5 dictionary.
cmake_minimum_required(VERSION 3.22.1)
project("repidocr" CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -O3 -ffast-math -fvisibility=hidden")

add_library(${CMAKE_PROJECT_NAME} SHARED
        repidocr_native.cpp)

find_library(log-lib log)
target_link_libraries(${CMAKE_PROJECT_NAME}
        ${log-lib}
        android)
