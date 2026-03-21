#include "audiodsp_vad.h"

#include <stdlib.h>

#include "common_audio/vad/vad_core.h"

struct AudiodspVad {
  VadInstT core;
};

AudiodspVad* AudiodspVad_Create(void) {
  return (AudiodspVad*)calloc(1, sizeof(AudiodspVad));
}

void AudiodspVad_Destroy(AudiodspVad* vad) {
  free(vad);
}

int AudiodspVad_Init(AudiodspVad* vad) {
  if (vad == NULL) {
    return -1;
  }
  return WebRtcVad_InitCore(&vad->core);
}

int AudiodspVad_SetMode(AudiodspVad* vad, int mode) {
  if (vad == NULL) {
    return -1;
  }
  return WebRtcVad_set_mode_core(&vad->core, mode);
}

int AudiodspVad_IsValid16kFrameLength(size_t frame_length) {
  return frame_length == 160u || frame_length == 320u || frame_length == 480u;
}

int AudiodspVad_Process16k(AudiodspVad* vad,
                           const int16_t* frame,
                           size_t frame_length) {
  if (vad == NULL || frame == NULL || !AudiodspVad_IsValid16kFrameLength(frame_length)) {
    return -1;
  }
  return WebRtcVad_CalcVad16khz(&vad->core, frame, frame_length);
}
