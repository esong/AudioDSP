#ifndef AUDIO_PIPELINE_SESSION_H_
#define AUDIO_PIPELINE_SESSION_H_

#include <cstddef>
#include <cstdint>
#include <vector>

struct AudioChunkResultNative {
  std::vector<int16_t> resampled_output;
  bool has_speech = false;
  int speech_frame_count = 0;
};

class AudioPipelineSession {
 public:
  AudioPipelineSession(int input_sample_rate_hz,
                       int output_sample_rate_hz,
                       int vad_mode,
                       int vad_frame_duration_ms,
                       int min_speech_duration_ms);
  ~AudioPipelineSession();

  AudioChunkResultNative ProcessAndDetect(const int16_t* input_samples,
                                          size_t input_sample_count);

 private:
  struct Impl;
  Impl* impl_;
};

#endif  // AUDIO_PIPELINE_SESSION_H_
