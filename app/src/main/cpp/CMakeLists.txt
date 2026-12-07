cmake_minimum_required(VERSION 3.22.1)
project(framepatch C)

add_library(framepatch SHARED
  frame_hpatch_jni.c
  hdiffpatch/libHDiffPatch/HPatch/patch.c
)

target_include_directories(framepatch PRIVATE
  ${CMAKE_CURRENT_SOURCE_DIR}/hdiffpatch
  ${CMAKE_CURRENT_SOURCE_DIR}/hdiffpatch/libHDiffPatch/HPatch
)

target_compile_definitions(framepatch PRIVATE
  ANDROID_NDK=1
  NDEBUG=1
  _LARGEFILE_SOURCE=1
  _FILE_OFFSET_BITS=64
  _IS_USED_MULTITHREAD=0
  _IS_NEED_DEFAULT_CompressPlugin=0
  _IS_NEED_CACHE_OLD_BY_COVERS=0
  _IS_NEED_CACHE_OLD_ALL=0
  _CompressPlugin_zlib=1
)

target_compile_options(framepatch PRIVATE
  -Os
  -fvisibility=hidden
  -fstack-protector-strong
  -D_FORTIFY_SOURCE=2
  -ffunction-sections
  -fdata-sections
  -Wall
  -Wextra
  -Wno-unused-parameter
  -Wno-sign-compare
  -Wno-unused-function
)

target_link_options(framepatch PRIVATE
  -Wl,-z,max-page-size=16384
  -Wl,--gc-sections
)

target_link_libraries(framepatch PRIVATE z log)
