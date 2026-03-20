#include <jni.h>

#include <stdbool.h>
#include <stdint.h>

#include "audio_pipeline_session.h"

static const char* kBridgeClassName =
    "com/yksong/audiodsp/internal/JniAudioPipelineBridge";
static const char* kNativeChunkResultClassName =
    "com/yksong/audiodsp/internal/NativeChunkResult";
static const char* kIllegalArgumentExceptionClassName =
    "java/lang/IllegalArgumentException";
static const char* kRuntimeExceptionClassName = "java/lang/RuntimeException";
static const char* kNullHandleMessage = "AudioPipeline handle is null";
static const char* kNullInputMessage = "Audio input array is null";
static const char* kUnknownNativeFailureMessage = "Native operation failed";

static AudioPipelineSession* FromHandle(jlong handle) {
  return (AudioPipelineSession*)(intptr_t)handle;
}

static void ThrowJavaException(JNIEnv* env,
                               const char* class_name,
                               const char* message) {
  jclass exception_class = (*env)->FindClass(env, class_name);
  if (exception_class == NULL) {
    return;
  }

  (*env)->ThrowNew(env, exception_class,
                   message == NULL ? kUnknownNativeFailureMessage : message);
  (*env)->DeleteLocalRef(env, exception_class);
}

static void ThrowJavaExceptionForStatus(JNIEnv* env, NativeStatus status) {
  const char* class_name;

  if (NativeStatus_IsOk(status)) {
    return;
  }

  class_name = status.kind == kNativeErrorInvalidArgument
                   ? kIllegalArgumentExceptionClassName
                   : kRuntimeExceptionClassName;
  ThrowJavaException(env, class_name, status.message);
}

static jobject CreateChunkResult(JNIEnv* env,
                                 const AudioChunkResultNative* native_result) {
  jclass result_class;
  jmethodID constructor;
  jshortArray resampled_output;
  jobject result;
  jsize output_size = (jsize)native_result->resampled_output.size;

  resampled_output = (*env)->NewShortArray(env, output_size);
  if (resampled_output == NULL) {
    return NULL;
  }
  if (output_size > 0) {
    (*env)->SetShortArrayRegion(env, resampled_output, 0, output_size,
                                (const jshort*)native_result->resampled_output.data);
    if ((*env)->ExceptionCheck(env)) {
      (*env)->DeleteLocalRef(env, resampled_output);
      return NULL;
    }
  }

  result_class = (*env)->FindClass(env, kNativeChunkResultClassName);
  if (result_class == NULL) {
    (*env)->DeleteLocalRef(env, resampled_output);
    return NULL;
  }

  constructor = (*env)->GetMethodID(env, result_class, "<init>", "([SZI)V");
  if (constructor == NULL) {
    (*env)->DeleteLocalRef(env, result_class);
    (*env)->DeleteLocalRef(env, resampled_output);
    return NULL;
  }

  result = (*env)->NewObject(env, result_class, constructor, resampled_output,
                             native_result->has_speech ? JNI_TRUE : JNI_FALSE,
                             native_result->speech_frame_count);
  (*env)->DeleteLocalRef(env, result_class);
  (*env)->DeleteLocalRef(env, resampled_output);
  return result;
}

static jlong NativeCreatePipeline(JNIEnv* env,
                                  jobject thiz,
                                  jint input_sample_rate_hz,
                                  jint output_sample_rate_hz,
                                  jint vad_mode,
                                  jint vad_frame_duration_ms,
                                  jint min_speech_duration_ms) {
  AudioPipelineSession* session = NULL;
  NativeStatus status;

  (void)thiz;

  status = AudioPipelineSession_Create(input_sample_rate_hz, output_sample_rate_hz,
                                       vad_mode, vad_frame_duration_ms,
                                       min_speech_duration_ms, &session);
  if (!NativeStatus_IsOk(status)) {
    ThrowJavaExceptionForStatus(env, status);
    return 0L;
  }

  return (jlong)(intptr_t)session;
}

static jobject NativeProcessAndDetect(JNIEnv* env,
                                      jobject thiz,
                                      jlong handle,
                                      jshortArray input_array) {
  AudioPipelineSession* session = FromHandle(handle);
  AudioChunkResultNative native_result = {0};
  jshort* input_elements = NULL;
  jsize input_size;
  NativeStatus status;
  jobject result;

  (void)thiz;

  if (session == NULL) {
    ThrowJavaException(env, kIllegalArgumentExceptionClassName,
                       kNullHandleMessage);
    return NULL;
  }
  if (input_array == NULL) {
    ThrowJavaException(env, kIllegalArgumentExceptionClassName,
                       kNullInputMessage);
    return NULL;
  }

  input_size = (*env)->GetArrayLength(env, input_array);
  if (input_size > 0) {
    input_elements = (*env)->GetShortArrayElements(env, input_array, NULL);
    if (input_elements == NULL) {
      return NULL;
    }
  }

  status = AudioPipelineSession_ProcessAndDetect(
      session, (const int16_t*)input_elements, (size_t)input_size, &native_result);
  if (input_elements != NULL) {
    (*env)->ReleaseShortArrayElements(env, input_array, input_elements, JNI_ABORT);
  }
  if (!NativeStatus_IsOk(status)) {
    ThrowJavaExceptionForStatus(env, status);
    AudioChunkResultNative_Destroy(&native_result);
    return NULL;
  }

  result = CreateChunkResult(env, &native_result);
  AudioChunkResultNative_Destroy(&native_result);
  return result;
}

static void NativeClose(JNIEnv* env, jobject thiz, jlong handle) {
  (void)env;
  (void)thiz;

  if (handle == 0) {
    return;
  }
  AudioPipelineSession_Destroy(FromHandle(handle));
}

static bool RegisterBridgeMethods(JNIEnv* env) {
  jclass bridge_class = (*env)->FindClass(env, kBridgeClassName);
  jint register_result;
  static JNINativeMethod kBridgeMethods[] = {
      {(char*)"nativeCreatePipeline", (char*)"(IIIII)J",
       (void*)NativeCreatePipeline},
      {(char*)"nativeProcessAndDetect",
       (char*)"(J[S)Lcom/yksong/audiodsp/internal/NativeChunkResult;",
       (void*)NativeProcessAndDetect},
      {(char*)"nativeClose", (char*)"(J)V", (void*)NativeClose},
  };

  if (bridge_class == NULL) {
    return false;
  }

  register_result = (*env)->RegisterNatives(
      env, bridge_class, kBridgeMethods,
      (jint)(sizeof(kBridgeMethods) / sizeof(kBridgeMethods[0])));
  (*env)->DeleteLocalRef(env, bridge_class);
  return register_result == JNI_OK;
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* reserved) {
  JNIEnv* env = NULL;

  (void)reserved;

  if ((*vm)->GetEnv(vm, (void**)&env, JNI_VERSION_1_6) != JNI_OK ||
      env == NULL) {
    return JNI_ERR;
  }
  if (!RegisterBridgeMethods(env)) {
    return JNI_ERR;
  }
  return JNI_VERSION_1_6;
}
