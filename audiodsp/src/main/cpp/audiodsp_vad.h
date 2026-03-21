#ifndef AUDIODSP_VAD_H_
#define AUDIODSP_VAD_H_

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct AudiodspVad AudiodspVad;

AudiodspVad* AudiodspVad_Create(void);
void AudiodspVad_Destroy(AudiodspVad* vad);
int AudiodspVad_Init(AudiodspVad* vad);
int AudiodspVad_SetMode(AudiodspVad* vad, int mode);
int AudiodspVad_IsValid16kFrameLength(size_t frame_length);
int AudiodspVad_Process16k(AudiodspVad* vad,
                           const int16_t* frame,
                           size_t frame_length);

#ifdef __cplusplus
}
#endif

#endif  // AUDIODSP_VAD_H_
