cmake_minimum_required(VERSION 3.22.1)

project(audiodsp LANGUAGES C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

set(REPO_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/../../../..)
set(THIRD_PARTY_DIR ${REPO_ROOT}/third_party)
set(WEBRTC_COMPAT_DIR ${CMAKE_CURRENT_SOURCE_DIR}/webrtc_compat)

set(SPEEXDSP_DIR ${THIRD_PARTY_DIR}/speexdsp)
set(WEBRTC_VAD_DIR ${THIRD_PARTY_DIR}/webrtc_vad)
set(AUDIODSP_EXPORTS_FILE ${CMAKE_CURRENT_SOURCE_DIR}/audiodsp.map.txt)

function(configure_release_size_flags target_name)
    if(NOT CMAKE_BUILD_TYPE STREQUAL "Debug")
        target_compile_options(${target_name} PRIVATE
            -Os
            -ffunction-sections
            -fdata-sections
            -fvisibility=hidden
        )
    endif()
endfunction()

function(configure_release_linker_flags target_name)
    if(NOT CMAKE_BUILD_TYPE STREQUAL "Debug")
        target_link_options(${target_name} PRIVATE
            -Wl,--gc-sections
            -Wl,--exclude-libs,ALL
            -Wl,--version-script,${AUDIODSP_EXPORTS_FILE}
        )
    endif()
endfunction()

add_library(speexdsp STATIC
    ${SPEEXDSP_DIR}/libspeexdsp/resample.c
)
target_include_directories(speexdsp PRIVATE
    ${SPEEXDSP_DIR}/include/speex
    ${SPEEXDSP_DIR}/libspeexdsp
)
target_compile_definitions(speexdsp PRIVATE
    OUTSIDE_SPEEX
    FLOATING_POINT
    RANDOM_PREFIX=audiodsp
)
target_compile_options(speexdsp PRIVATE -w)
configure_release_size_flags(speexdsp)

add_library(webrtc_vad STATIC
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/complex_bit_reverse.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/complex_fft.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/cross_correlation.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/division_operations.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/downsample_fast.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/energy.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/get_scaling_square.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/min_max_operations.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/real_fft.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/resample_48khz.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/resample_by_2_internal.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/resample_fractional.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/spl_init.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/spl_inl.c
    ${WEBRTC_VAD_DIR}/common_audio/signal_processing/vector_scaling_operations.c
    ${WEBRTC_VAD_DIR}/common_audio/third_party/spl_sqrt_floor/spl_sqrt_floor.c
    ${WEBRTC_VAD_DIR}/common_audio/vad/vad_core.c
    ${WEBRTC_VAD_DIR}/common_audio/vad/vad_filterbank.c
    ${WEBRTC_VAD_DIR}/common_audio/vad/vad_gmm.c
    ${WEBRTC_VAD_DIR}/common_audio/vad/vad_sp.c
    ${WEBRTC_VAD_DIR}/common_audio/vad/webrtc_vad.c
)
target_include_directories(webrtc_vad PRIVATE
    ${WEBRTC_COMPAT_DIR}
    ${WEBRTC_VAD_DIR}
)
target_compile_options(webrtc_vad PRIVATE -w)
configure_release_size_flags(webrtc_vad)

add_library(audiodsp SHARED
    audio_pipeline_jni.c
    audio_pipeline_session.c
)
target_include_directories(audiodsp PRIVATE
    ${WEBRTC_COMPAT_DIR}
    ${WEBRTC_VAD_DIR}
    ${SPEEXDSP_DIR}/include/speex
    ${SPEEXDSP_DIR}/libspeexdsp
)
target_compile_definitions(audiodsp PRIVATE
    OUTSIDE_SPEEX
    FLOATING_POINT
    RANDOM_PREFIX=audiodsp
)
target_link_libraries(audiodsp PRIVATE
    speexdsp
    webrtc_vad
    m
)
configure_release_size_flags(audiodsp)
configure_release_linker_flags(audiodsp)
