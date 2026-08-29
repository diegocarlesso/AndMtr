cmake_minimum_required(VERSION 3.22.1)
project(andmtr C)

add_library(andmtr SHARED andmtr_core.c andmtr_jni.c)

target_compile_definitions(andmtr PRIVATE _GNU_SOURCE)
target_link_libraries(andmtr log)

# Nothing here needs the C++ runtime; keeping it out shaves the APK down to the probe code.
set_target_properties(andmtr PROPERTIES LINKER_LANGUAGE C)
