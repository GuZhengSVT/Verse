cmake_minimum_required(VERSION 3.22)
project(verse_extract C)
set(archive "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/sqlite/sqlite-amalgamation-3550000.zip")
set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${archive}")
file(SHA256 "${archive}" digest)
if(NOT digest STREQUAL "c3408626159420e3096ff78825648787eb92e3e1250ecbae1ea096cfeb1fd782")
    message(FATAL_ERROR "Wrong SQLite source archive")
endif()
file(ARCHIVE_EXTRACT INPUT "${archive}" DESTINATION "${CMAKE_CURRENT_BINARY_DIR}")
set(sqlite "${CMAKE_CURRENT_BINARY_DIR}/sqlite-amalgamation-3550000")
add_library(verse_extract SHARED extract.c "${sqlite}/sqlite3.c")
target_include_directories(verse_extract PRIVATE "${sqlite}")
target_compile_options(verse_extract PRIVATE -fvisibility=hidden -Os)
target_compile_definitions(verse_extract PRIVATE
    SQLITE_OMIT_LOAD_EXTENSION SQLITE_OMIT_SHARED_CACHE SQLITE_OMIT_AUTOINIT
    SQLITE_DQS=0 SQLITE_TEMP_STORE=3 SQLITE_MAX_MMAP_SIZE=0 SQLITE_TRUSTED_SCHEMA=0
    SQLITE_DEFAULT_MEMSTATUS=1 SQLITE_DEFAULT_CACHE_SIZE=-1024)
target_link_options(verse_extract PRIVATE "-Wl,-z,max-page-size=16384")
