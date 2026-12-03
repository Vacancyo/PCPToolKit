cmake_minimum_required(VERSION 3.22.1)

add_library(hotupdate_core STATIC
  src/Base64.cpp
  src/Crypto.cpp
  src/Converter.cpp
)
target_include_directories(hotupdate_core PUBLIC include)
target_link_libraries(hotupdate_core PUBLIC common rton_core z)   # Rijndael / MD5 复用 RTON 库
