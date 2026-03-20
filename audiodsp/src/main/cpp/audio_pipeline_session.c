#include "audio_pipeline_session.h"

#include <stdlib.h>
#include <string.h>

#include "common_audio/vad/include/webrtc_vad.h"
#include "speex_resampler.h"

enum {
  kVadWorkingSampleRateHz = 16000,
  kSpeexQuality = SPEEX_RESAMPLER_QUALITY_VOIP,
};

static const char* kAllocationFailedMessage =
    "AudioPipelineSession allocation failed";
static const char* kResamplerStalledMessage =
    "resampler made no forward progress";
static const char* kVadCreateFailedMessage = "WebRtcVad_Create failed";
static const char* kVadInitFailedMessage = "WebRtcVad_Init failed";
static const char* kVadSetModeFailedMessage = "WebRtcVad_set_mode failed";
static const char* kVadProcessFailedMessage = "WebRtcVad_Process failed";
static const char* kInvalidMinSpeechDurationMessage =
    "minSpeechDurationMs must be positive";
static const char* kUnsupportedVadFrameDurationMessage =
    "Unsupported VAD frame duration";
static const char* kMissingSessionMessage = "AudioPipelineSession is null";
static const char* kMissingProcessResultMessage =
    "AudioChunkResultNative output is null";
static const char* kMissingSessionOutputMessage =
    "AudioPipelineSession output is null";

struct AudioPipelineSession {
  int input_sample_rate_hz;
  int output_sample_rate_hz;
  int vad_mode;
  size_t vad_frame_sample_count;
  int required_speech_frame_count;
  SpeexResamplerState* output_resampler;
  SpeexResamplerState* vad_resampler;
  VadInst* vad;
  AudioSampleBuffer vad_buffer;
};

static void AudioSampleBuffer_Reset(AudioSampleBuffer* buffer) {
  if (buffer != NULL) {
    buffer->size = 0;
  }
}

static void AudioSampleBuffer_Destroy(AudioSampleBuffer* buffer) {
  if (buffer == NULL) {
    return;
  }
  free(buffer->data);
  buffer->data = NULL;
  buffer->size = 0;
  buffer->capacity = 0;
}

static NativeStatus AudioSampleBuffer_Reserve(AudioSampleBuffer* buffer,
                                              size_t required_capacity) {
  size_t new_capacity;
  int16_t* new_data;

  if (buffer == NULL) {
    return RuntimeStatus(kAllocationFailedMessage);
  }
  if (required_capacity <= buffer->capacity) {
    return OkStatus();
  }
  if (required_capacity > SIZE_MAX / sizeof(int16_t)) {
    return RuntimeStatus(kAllocationFailedMessage);
  }

  new_capacity = buffer->capacity;
  if (new_capacity < 64) {
    new_capacity = 64;
  }
  while (new_capacity < required_capacity) {
    if (new_capacity > SIZE_MAX / 2) {
      new_capacity = required_capacity;
      break;
    }
    new_capacity *= 2;
  }

  new_data =
      (int16_t*)realloc(buffer->data, new_capacity * sizeof(int16_t));
  if (new_data == NULL) {
    return RuntimeStatus(kAllocationFailedMessage);
  }

  buffer->data = new_data;
  buffer->capacity = new_capacity;
  return OkStatus();
}

static NativeStatus AudioSampleBuffer_Assign(AudioSampleBuffer* buffer,
                                             const int16_t* input_samples,
                                             size_t input_sample_count) {
  NativeStatus status;

  if (buffer == NULL) {
    return RuntimeStatus(kAllocationFailedMessage);
  }
  AudioSampleBuffer_Reset(buffer);
  if (input_sample_count == 0) {
    return OkStatus();
  }

  status = AudioSampleBuffer_Reserve(buffer, input_sample_count);
  if (!NativeStatus_IsOk(status)) {
    return status;
  }

  memcpy(buffer->data, input_samples, input_sample_count * sizeof(int16_t));
  buffer->size = input_sample_count;
  return OkStatus();
}

static NativeStatus AudioSampleBuffer_Append(AudioSampleBuffer* buffer,
                                             const int16_t* input_samples,
                                             size_t input_sample_count) {
  NativeStatus status;
  size_t destination_offset;

  if (buffer == NULL) {
    return RuntimeStatus(kAllocationFailedMessage);
  }
  if (input_sample_count == 0) {
    return OkStatus();
  }
  if (buffer->size > SIZE_MAX - input_sample_count) {
    return RuntimeStatus(kAllocationFailedMessage);
  }

  destination_offset = buffer->size;
  status =
      AudioSampleBuffer_Reserve(buffer, destination_offset + input_sample_count);
  if (!NativeStatus_IsOk(status)) {
    return status;
  }

  memcpy(buffer->data + destination_offset, input_samples,
         input_sample_count * sizeof(int16_t));
  buffer->size += input_sample_count;
  return OkStatus();
}

static void AudioSampleBuffer_ConsumeFront(AudioSampleBuffer* buffer,
                                           size_t sample_count) {
  size_t remaining;

  if (buffer == NULL || sample_count == 0) {
    return;
  }
  if (sample_count >= buffer->size) {
    buffer->size = 0;
    return;
  }

  remaining = buffer->size - sample_count;
  memmove(buffer->data, buffer->data + sample_count,
          remaining * sizeof(int16_t));
  buffer->size = remaining;
}

void AudioChunkResultNative_Destroy(AudioChunkResultNative* result) {
  if (result == NULL) {
    return;
  }
  AudioSampleBuffer_Destroy(&result->resampled_output);
  result->has_speech = false;
  result->speech_frame_count = 0;
}

static NativeStatus CopySamples(const int16_t* input_samples,
                                size_t input_sample_count,
                                AudioSampleBuffer* output) {
  if (input_sample_count == 0) {
    AudioSampleBuffer_Reset(output);
    return OkStatus();
  }
  return AudioSampleBuffer_Assign(output, input_samples, input_sample_count);
}

static NativeStatus ResampleChunk(SpeexResamplerState* state,
                                  const int16_t* input_samples,
                                  size_t input_sample_count,
                                  int input_sample_rate_hz,
                                  int output_sample_rate_hz,
                                  AudioSampleBuffer* output) {
  size_t input_offset = 0;

  if (output == NULL) {
    return RuntimeStatus(kAllocationFailedMessage);
  }
  AudioSampleBuffer_Reset(output);
  if (input_sample_count == 0) {
    return OkStatus();
  }
  if (state == NULL || input_sample_rate_hz == output_sample_rate_hz) {
    return CopySamples(input_samples, input_sample_count, output);
  }

  while (input_offset < input_sample_count) {
    spx_uint32_t input_length;
    spx_uint32_t output_length;
    spx_uint32_t remaining_input =
        (spx_uint32_t)(input_sample_count - input_offset);
    uint64_t estimated_output_u64;
    size_t estimated_output;
    size_t output_offset;
    NativeStatus status;
    int error;

    estimated_output_u64 =
        (((uint64_t)remaining_input * (uint64_t)output_sample_rate_hz) +
         (uint64_t)input_sample_rate_hz - 1u) /
            (uint64_t)input_sample_rate_hz +
        64u;
    if (estimated_output_u64 > SIZE_MAX) {
      return RuntimeStatus(kAllocationFailedMessage);
    }

    estimated_output = (size_t)estimated_output_u64;
    output_offset = output->size;
    if (output_offset > SIZE_MAX - estimated_output) {
      return RuntimeStatus(kAllocationFailedMessage);
    }

    status = AudioSampleBuffer_Reserve(output, output_offset + estimated_output);
    if (!NativeStatus_IsOk(status)) {
      AudioSampleBuffer_Reset(output);
      return status;
    }

    input_length = remaining_input;
    output_length = (spx_uint32_t)estimated_output;
    error = speex_resampler_process_int(
        state, 0, input_samples + input_offset, &input_length,
        output->data + output_offset, &output_length);
    if (error != RESAMPLER_ERR_SUCCESS) {
      AudioSampleBuffer_Reset(output);
      return RuntimeStatus(speex_resampler_strerror(error));
    }

    output->size = output_offset + output_length;
    input_offset += input_length;
    if (input_length == 0 && output_length == 0) {
      AudioSampleBuffer_Reset(output);
      return RuntimeStatus(kResamplerStalledMessage);
    }
  }

  return OkStatus();
}

static NativeStatus CreateResampler(int input_sample_rate_hz,
                                    int output_sample_rate_hz,
                                    SpeexResamplerState** state_out) {
  int error = RESAMPLER_ERR_SUCCESS;
  SpeexResamplerState* state;

  *state_out = NULL;
  if (input_sample_rate_hz == output_sample_rate_hz) {
    return OkStatus();
  }

  state = speex_resampler_init(1, (spx_uint32_t)input_sample_rate_hz,
                               (spx_uint32_t)output_sample_rate_hz,
                               kSpeexQuality, &error);
  if (state == NULL) {
    return RuntimeStatus(speex_resampler_strerror(error));
  }

  speex_resampler_skip_zeros(state);
  *state_out = state;
  return OkStatus();
}

static void DestroyResampler(SpeexResamplerState* state) {
  if (state != NULL) {
    speex_resampler_destroy(state);
  }
}

static NativeStatus CreateVad(int vad_mode, VadInst** vad_out) {
  *vad_out = WebRtcVad_Create();
  if (*vad_out == NULL) {
    return RuntimeStatus(kVadCreateFailedMessage);
  }
  if (WebRtcVad_Init(*vad_out) != 0) {
    WebRtcVad_Free(*vad_out);
    *vad_out = NULL;
    return RuntimeStatus(kVadInitFailedMessage);
  }
  if (WebRtcVad_set_mode(*vad_out, vad_mode) != 0) {
    WebRtcVad_Free(*vad_out);
    *vad_out = NULL;
    return RuntimeStatus(kVadSetModeFailedMessage);
  }
  return OkStatus();
}

static void AudioPipelineSession_Release(AudioPipelineSession* session) {
  if (session == NULL) {
    return;
  }
  DestroyResampler(session->output_resampler);
  DestroyResampler(session->vad_resampler);
  if (session->vad != NULL) {
    WebRtcVad_Free(session->vad);
  }
  AudioSampleBuffer_Destroy(&session->vad_buffer);
}

NativeStatus AudioPipelineSession_Create(int input_sample_rate_hz,
                                         int output_sample_rate_hz,
                                         int vad_mode,
                                         int vad_frame_duration_ms,
                                         int min_speech_duration_ms,
                                         AudioPipelineSession** session_out) {
  AudioPipelineSession* session;
  NativeStatus status;

  if (session_out == NULL) {
    return RuntimeStatus(kMissingSessionOutputMessage);
  }
  *session_out = NULL;

  if (min_speech_duration_ms <= 0) {
    return InvalidArgumentStatus(kInvalidMinSpeechDurationMessage);
  }

  session = (AudioPipelineSession*)calloc(1, sizeof(AudioPipelineSession));
  if (session == NULL) {
    return RuntimeStatus(kAllocationFailedMessage);
  }

  session->input_sample_rate_hz = input_sample_rate_hz;
  session->output_sample_rate_hz = output_sample_rate_hz;
  session->vad_mode = vad_mode;
  session->vad_frame_sample_count =
      (size_t)(kVadWorkingSampleRateHz * vad_frame_duration_ms / 1000);
  session->required_speech_frame_count =
      (min_speech_duration_ms + vad_frame_duration_ms - 1) /
      vad_frame_duration_ms;

  if (WebRtcVad_ValidRateAndFrameLength(kVadWorkingSampleRateHz,
                                        session->vad_frame_sample_count) != 0) {
    free(session);
    return InvalidArgumentStatus(kUnsupportedVadFrameDurationMessage);
  }

  status = CreateResampler(input_sample_rate_hz, output_sample_rate_hz,
                           &session->output_resampler);
  if (!NativeStatus_IsOk(status)) {
    AudioPipelineSession_Destroy(session);
    return status;
  }

  status = CreateResampler(input_sample_rate_hz, kVadWorkingSampleRateHz,
                           &session->vad_resampler);
  if (!NativeStatus_IsOk(status)) {
    AudioPipelineSession_Destroy(session);
    return status;
  }

  status = CreateVad(vad_mode, &session->vad);
  if (!NativeStatus_IsOk(status)) {
    AudioPipelineSession_Destroy(session);
    return status;
  }

  *session_out = session;
  return OkStatus();
}

void AudioPipelineSession_Destroy(AudioPipelineSession* session) {
  if (session == NULL) {
    return;
  }
  AudioPipelineSession_Release(session);
  free(session);
}

NativeStatus AudioPipelineSession_ProcessAndDetect(
    AudioPipelineSession* session,
    const int16_t* input_samples,
    size_t input_sample_count,
    AudioChunkResultNative* result_out) {
  AudioSampleBuffer vad_input = {0};
  NativeStatus status;

  if (session == NULL) {
    return RuntimeStatus(kMissingSessionMessage);
  }
  if (result_out == NULL) {
    return RuntimeStatus(kMissingProcessResultMessage);
  }

  result_out->resampled_output.size = 0;
  result_out->has_speech = false;
  result_out->speech_frame_count = 0;

  status = ResampleChunk(session->output_resampler, input_samples,
                         input_sample_count, session->input_sample_rate_hz,
                         session->output_sample_rate_hz,
                         &result_out->resampled_output);
  if (!NativeStatus_IsOk(status)) {
    return status;
  }

  status = ResampleChunk(session->vad_resampler, input_samples, input_sample_count,
                         session->input_sample_rate_hz, kVadWorkingSampleRateHz,
                         &vad_input);
  if (!NativeStatus_IsOk(status)) {
    AudioSampleBuffer_Reset(&result_out->resampled_output);
    AudioSampleBuffer_Destroy(&vad_input);
    return status;
  }

  status = AudioSampleBuffer_Append(&session->vad_buffer, vad_input.data,
                                    vad_input.size);
  AudioSampleBuffer_Destroy(&vad_input);
  if (!NativeStatus_IsOk(status)) {
    AudioSampleBuffer_Reset(&result_out->resampled_output);
    return status;
  }

  while (session->vad_buffer.size >= session->vad_frame_sample_count) {
    int vad_value = WebRtcVad_Process(
        session->vad, kVadWorkingSampleRateHz, session->vad_buffer.data,
        session->vad_frame_sample_count);
    if (vad_value < 0) {
      AudioSampleBuffer_Reset(&result_out->resampled_output);
      return RuntimeStatus(kVadProcessFailedMessage);
    }
    if (vad_value == 1) {
      ++result_out->speech_frame_count;
    }
    AudioSampleBuffer_ConsumeFront(&session->vad_buffer,
                                   session->vad_frame_sample_count);
  }

  result_out->has_speech =
      result_out->speech_frame_count >= session->required_speech_frame_count;
  return OkStatus();
}
