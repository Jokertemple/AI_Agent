cmake_minimum_required(VERSION 3.18.1)

project("llm_jni")

add_library(llm_jni SHARED
    llm_jni.cpp
)

find_library(log-lib log)

target_link_libraries(llm_jni
    ${log-lib}
)
