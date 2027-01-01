# Ported from the supplied Android.mk / Application.mk.
# Keep the existing JNI shared library and C++ static runtime.
add_library(pcp_sandbox_dobby STATIC IMPORTED)
set_target_properties(pcp_sandbox_dobby PROPERTIES
    IMPORTED_LOCATION "${CMAKE_CURRENT_SOURCE_DIR}/Dobby/${ANDROID_ABI}/libdobby.a")

add_library(pcp_sandbox_xdl STATIC
    xdl/xdl.c
    xdl/xdl_iterate.c
    xdl/xdl_linker.c
    xdl/xdl_lzma.c
    xdl/xdl_util.c
)
set_target_properties(pcp_sandbox_xdl PROPERTIES POSITION_INDEPENDENT_CODE ON)
target_include_directories(pcp_sandbox_xdl PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")

add_library(pcp_sandbox SHARED
    SandboxNativeCore.cpp
    hidden_api.cpp
    IO.cpp
    utils/elf_util.cpp
    hook/DexFileHook.cpp
    hook/FileSystemHook.cpp
    utils/VirtualSpoof.cpp
    utils/HexDump.cpp
    utils/AntiDetection.cpp
    hook/VMClassLoaderHook.cpp
    hook/UnixFileSystemHook.cpp
    hook/BinderHook.cpp
    hook/RuntimeHook.cpp
    hook/SpeedHook.cpp
    hook/BaseHook.cpp
    jnihook/JNIHook.cpp
)
set_target_properties(pcp_sandbox PROPERTIES
    CXX_STANDARD 17
    CXX_STANDARD_REQUIRED ON
    CXX_EXTENSIONS OFF)
target_include_directories(pcp_sandbox PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_options(pcp_sandbox PRIVATE
    -Wno-error=format-security -fvisibility=hidden -ffunction-sections
    -fdata-sections -w -Werror -fms-extensions -fexceptions)
if(ANDROID_ABI STREQUAL "armeabi-v7a")
    target_compile_options(pcp_sandbox PRIVATE -marm)
endif()
target_link_options(pcp_sandbox PRIVATE
    -Wl,--gc-sections -Wl,-z,max-page-size=16384)
target_link_libraries(pcp_sandbox PRIVATE pcp_sandbox_dobby pcp_sandbox_xdl log android z dl)
