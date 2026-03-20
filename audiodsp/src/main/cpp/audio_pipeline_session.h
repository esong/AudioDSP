#ifndef AUDIO_PIPELINE_SESSION_H_
#define AUDIO_PIPELINE_SESSION_H_

#include <cstddef>
#include <cstdint>
#include <vector>

struct AudioPipelineVadFrame {
  int64_t frame_index;
  bool is_speech;
};

struct AudioPipelineChunkResultNative {
  std::vector<int16_t> resampled_output;
  std::vector<AudioPipelineVadFrame> vad_frames;
  int discarded_trailing_input_samples = 0;
};

class AudioPipelineSession {
 public:
  AudioPipelineSession(int input_sample_rate_hz,
                       int output_sample_rate_hz,
                       int vad_mode,
                       int vad_frame_duration_ms);
  ~AudioPipelineSession();

  AudioPipelineChunkResultNative Process(const int16_t* input_samples,
                                         size_t input_sample_count);
  AudioPipelineChunkResultNative Flush();

 private:
  struct Impl;
  Impl* impl_;
};

#endif  // AUDIO_PIPELINE_SESSION_H_
