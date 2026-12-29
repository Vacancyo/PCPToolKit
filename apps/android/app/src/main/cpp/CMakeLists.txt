cmake_minimum_required(VERSION 3.22.1)
project(pcpjni LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# 仓库根目录，apps/android/app/src/main/cpp 往上 6 级就是 PCPToolkit/
set(TOOLKIT_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/../../../../../..)

add_subdirectory(${TOOLKIT_ROOT}/libs/common ${CMAKE_BINARY_DIR}/common)
add_subdirectory(${TOOLKIT_ROOT}/libs/script ${CMAKE_BINARY_DIR}/script)
add_subdirectory(${TOOLKIT_ROOT}/libs/rton ${CMAKE_BINARY_DIR}/rton)
add_subdirectory(${TOOLKIT_ROOT}/libs/hotupdate ${CMAKE_BINARY_DIR}/hotupdate)

add_library(pcpjni SHARED
  JniUtils.cpp
  I18nJni.cpp
  RtonJni.cpp
  HotUpdateJni.cpp
  ScriptJni.cpp
  VisionJni.cpp
)
target_link_libraries(pcpjni PRIVATE rton_core hotupdate_core script_core)

# Integrated sandbox runtime (separate shared library to retain the existing JNI ABI).
add_subdirectory(sandbox)
