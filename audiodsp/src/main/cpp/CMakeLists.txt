cmake_minimum_required(VERSION 3.22.1)

project(audiodsp LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(REPO_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/../../../..)
set(THIRD_PARTY_DIR ${REPO_ROOT}/third_party)
set(WEBRTC_COMPAT_DIR ${CMAKE_CURRENT_SOURCE_DIR}/webrtc_compat)

set(SPEEXDSP_DIR ${THIRD_PARTY_DIR}/speexdsp)
set(WEBRTC_VAD_DIR ${THIRD_PARTY_DIR}/webrtc_vad)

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

add_library(audiodsp SHARED
    audio_pipeline_jni.cpp
    audio_pipeline_session.cpp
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
