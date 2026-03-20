#ifndef AUDIO_PIPELINE_SESSION_H_
#define AUDIO_PIPELINE_SESSION_H_

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef enum NativeErrorKind {
  kNativeErrorNone = 0,
  kNativeErrorInvalidArgument,
  kNativeErrorRuntime,
} NativeErrorKind;

typedef struct NativeStatus {
  NativeErrorKind kind;
  const char* message;
} NativeStatus;

static inline bool NativeStatus_IsOk(NativeStatus status) {
  return status.kind == kNativeErrorNone;
}

static inline NativeStatus OkStatus(void) {
  NativeStatus status = {kNativeErrorNone, NULL};
  return status;
}

static inline NativeStatus InvalidArgumentStatus(const char* message) {
  NativeStatus status = {kNativeErrorInvalidArgument, message};
  return status;
}

static inline NativeStatus RuntimeStatus(const char* message) {
  NativeStatus status = {kNativeErrorRuntime, message};
  return status;
}

typedef struct AudioSampleBuffer {
  int16_t* data;
  size_t size;
  size_t capacity;
} AudioSampleBuffer;

typedef struct AudioChunkResultNative {
  AudioSampleBuffer resampled_output;
  bool has_speech;
  int speech_frame_count;
} AudioChunkResultNative;

typedef struct AudioPipelineSession AudioPipelineSession;

NativeStatus AudioPipelineSession_Create(int input_sample_rate_hz,
                                         int output_sample_rate_hz,
                                         int vad_mode,
                                         int vad_frame_duration_ms,
                                         int min_speech_duration_ms,
                                         AudioPipelineSession** session_out);

void AudioPipelineSession_Destroy(AudioPipelineSession* session);

NativeStatus AudioPipelineSession_ProcessAndDetect(
    AudioPipelineSession* session,
    const int16_t* input_samples,
    size_t input_sample_count,
    AudioChunkResultNative* result_out);

void AudioChunkResultNative_Destroy(AudioChunkResultNative* result);

#ifdef __cplusplus
}
#endif

#endif  // AUDIO_PIPELINE_SESSION_H_
