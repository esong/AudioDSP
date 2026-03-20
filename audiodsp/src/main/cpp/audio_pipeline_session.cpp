#include "audio_pipeline_session.h"

#include <algorithm>
#include <cstdint>
#include <limits>
#include <memory>
#include <stdexcept>
#include <string>
#include <vector>

extern "C" {
#include "common_audio/vad/include/webrtc_vad.h"
#include "speex_resampler.h"
}

namespace {

constexpr int kVadWorkingSampleRateHz = 16000;
constexpr int kSpeexQuality = SPEEX_RESAMPLER_QUALITY_VOIP;

std::string BuildErrorMessage(const char* prefix, int error_code) {
  return std::string(prefix) + ": " + speex_resampler_strerror(error_code);
}

std::vector<int16_t> CopySamples(const int16_t* input_samples,
                                 size_t input_sample_count) {
  return std::vector<int16_t>(input_samples, input_samples + input_sample_count);
}

std::vector<int16_t> ResampleChunk(SpeexResamplerState* state,
                                   const int16_t* input_samples,
                                   size_t input_sample_count,
                                   int input_sample_rate_hz,
                                   int output_sample_rate_hz) {
  if (input_sample_count == 0) {
    return {};
  }
  if (state == nullptr || input_sample_rate_hz == output_sample_rate_hz) {
    return CopySamples(input_samples, input_sample_count);
  }

  std::vector<int16_t> output;
  size_t input_offset = 0;
  while (input_offset < input_sample_count) {
    const auto remaining_input =
        static_cast<spx_uint32_t>(input_sample_count - input_offset);
    const auto estimated_output =
        static_cast<size_t>(
            (static_cast<uint64_t>(remaining_input) * output_sample_rate_hz +
             input_sample_rate_hz - 1) /
            input_sample_rate_hz) +
        64;

    const auto output_offset = output.size();
    output.resize(output_offset + estimated_output);
    spx_uint32_t input_length = remaining_input;
    spx_uint32_t output_length = static_cast<spx_uint32_t>(estimated_output);

    const int error = speex_resampler_process_int(
        state, 0, input_samples + input_offset, &input_length,
        output.data() + output_offset, &output_length);
    if (error != RESAMPLER_ERR_SUCCESS) {
      throw std::runtime_error(
          BuildErrorMessage("speex_resampler_process_int failed", error));
    }

    output.resize(output_offset + output_length);
    input_offset += input_length;
    if (input_length == 0 && output_length == 0) {
      throw std::runtime_error("resampler made no forward progress");
    }
  }

  return output;
}

SpeexResamplerState* CreateResampler(int input_sample_rate_hz,
                                     int output_sample_rate_hz) {
  if (input_sample_rate_hz == output_sample_rate_hz) {
    return nullptr;
  }
  int error = RESAMPLER_ERR_SUCCESS;
  SpeexResamplerState* state = speex_resampler_init(
      1, static_cast<spx_uint32_t>(input_sample_rate_hz),
      static_cast<spx_uint32_t>(output_sample_rate_hz), kSpeexQuality, &error);
  if (state == nullptr) {
    throw std::runtime_error(
        BuildErrorMessage("speex_resampler_init failed", error));
  }
  speex_resampler_skip_zeros(state);
  return state;
}

void ResetResampler(SpeexResamplerState* state) {
  if (state == nullptr) {
    return;
  }
  speex_resampler_reset_mem(state);
  speex_resampler_skip_zeros(state);
}

void DestroyResampler(SpeexResamplerState* state) {
  if (state != nullptr) {
    speex_resampler_destroy(state);
  }
}

VadInst* CreateVad(int vad_mode) {
  VadInst* vad = WebRtcVad_Create();
  if (vad == nullptr) {
    throw std::runtime_error("WebRtcVad_Create failed");
  }
  if (WebRtcVad_Init(vad) != 0) {
    WebRtcVad_Free(vad);
    throw std::runtime_error("WebRtcVad_Init failed");
  }
  if (WebRtcVad_set_mode(vad, vad_mode) != 0) {
    WebRtcVad_Free(vad);
    throw std::runtime_error("WebRtcVad_set_mode failed");
  }
  return vad;
}

}  // namespace

struct AudioPipelineSession::Impl {
  Impl(int input_sample_rate_hz_in,
       int output_sample_rate_hz_in,
       int vad_mode_in,
       int vad_frame_duration_ms_in)
      : input_sample_rate_hz(input_sample_rate_hz_in),
        output_sample_rate_hz(output_sample_rate_hz_in),
        vad_mode(vad_mode_in),
        vad_frame_duration_ms(vad_frame_duration_ms_in),
        vad_frame_sample_count(
            static_cast<size_t>(kVadWorkingSampleRateHz *
                                vad_frame_duration_ms_in / 1000)),
        output_resampler(
            CreateResampler(input_sample_rate_hz_in, output_sample_rate_hz_in)),
        vad_resampler(
            CreateResampler(input_sample_rate_hz_in, kVadWorkingSampleRateHz)),
        vad(CreateVad(vad_mode_in)) {
    if (WebRtcVad_ValidRateAndFrameLength(kVadWorkingSampleRateHz,
                                          vad_frame_sample_count) != 0) {
      throw std::invalid_argument("Unsupported VAD frame duration");
    }
  }

  ~Impl() {
    DestroyResampler(output_resampler);
    DestroyResampler(vad_resampler);
    if (vad != nullptr) {
      WebRtcVad_Free(vad);
    }
  }

  AudioPipelineChunkResultNative Process(const int16_t* input_samples,
                                         size_t input_sample_count) {
    AudioPipelineChunkResultNative result;
    result.resampled_output = ResampleChunk(output_resampler, input_samples,
                                            input_sample_count,
                                            input_sample_rate_hz,
                                            output_sample_rate_hz);

    auto vad_input = ResampleChunk(vad_resampler, input_samples, input_sample_count,
                                   input_sample_rate_hz, kVadWorkingSampleRateHz);
    vad_buffer.insert(vad_buffer.end(), vad_input.begin(), vad_input.end());

    while (vad_buffer.size() >= vad_frame_sample_count) {
      const int vad_value = WebRtcVad_Process(vad, kVadWorkingSampleRateHz,
                                              vad_buffer.data(),
                                              vad_frame_sample_count);
      if (vad_value < 0) {
        throw std::runtime_error("WebRtcVad_Process failed");
      }
      result.vad_frames.push_back(
          AudioPipelineVadFrame{next_frame_index++, vad_value == 1});
      vad_buffer.erase(vad_buffer.begin(),
                       vad_buffer.begin() +
                           static_cast<std::ptrdiff_t>(vad_frame_sample_count));
    }

    return result;
  }

  AudioPipelineChunkResultNative Flush() {
    AudioPipelineChunkResultNative result;
    result.discarded_trailing_input_samples =
        static_cast<int>(std::min<size_t>(
            vad_buffer.size(), static_cast<size_t>(std::numeric_limits<int>::max())));
    vad_buffer.clear();
    ResetResampler(output_resampler);
    ResetResampler(vad_resampler);
    if (WebRtcVad_Init(vad) != 0 || WebRtcVad_set_mode(vad, vad_mode) != 0) {
      throw std::runtime_error("Failed to reset WebRTC VAD");
    }
    return result;
  }

  int input_sample_rate_hz;
  int output_sample_rate_hz;
  int vad_mode;
  int vad_frame_duration_ms;
  size_t vad_frame_sample_count;
  SpeexResamplerState* output_resampler = nullptr;
  SpeexResamplerState* vad_resampler = nullptr;
  VadInst* vad = nullptr;
  std::vector<int16_t> vad_buffer;
  int64_t next_frame_index = 0;
};

AudioPipelineSession::AudioPipelineSession(int input_sample_rate_hz,
                                           int output_sample_rate_hz,
                                           int vad_mode,
                                           int vad_frame_duration_ms)
    : impl_(new Impl(input_sample_rate_hz,
                     output_sample_rate_hz,
                     vad_mode,
                     vad_frame_duration_ms)) {}

AudioPipelineSession::~AudioPipelineSession() {
  delete impl_;
}

AudioPipelineChunkResultNative AudioPipelineSession::Process(
    const int16_t* input_samples,
    size_t input_sample_count) {
  return impl_->Process(input_samples, input_sample_count);
}

AudioPipelineChunkResultNative AudioPipelineSession::Flush() {
  return impl_->Flush();
}
