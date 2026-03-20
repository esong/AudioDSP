#include <jni.h>

#include <cstdint>
#include <stdexcept>
#include <string>
#include <vector>

#include "audio_pipeline_session.h"

namespace {

constexpr const char* kNativeChunkResultClassName =
    "com/yksong/audiodsp/internal/NativeChunkResult";

AudioPipelineSession* FromHandle(jlong handle) {
  return reinterpret_cast<AudioPipelineSession*>(
      static_cast<intptr_t>(handle));
}

void ThrowJavaException(JNIEnv* env,
                        const char* class_name,
                        const std::string& message) {
  jclass exception_class = env->FindClass(class_name);
  if (exception_class != nullptr) {
    env->ThrowNew(exception_class, message.c_str());
  }
}

jobject CreateChunkResult(JNIEnv* env,
                          const AudioChunkResultNative& native_result) {
  jshortArray resampled_output =
      env->NewShortArray(static_cast<jsize>(native_result.resampled_output.size()));
  if (resampled_output == nullptr) {
    return nullptr;
  }
  if (!native_result.resampled_output.empty()) {
    env->SetShortArrayRegion(
        resampled_output, 0,
        static_cast<jsize>(native_result.resampled_output.size()),
        native_result.resampled_output.data());
  }

  jclass result_class = env->FindClass(kNativeChunkResultClassName);
  if (result_class == nullptr) {
    return nullptr;
  }
  jmethodID constructor = env->GetMethodID(result_class, "<init>",
                                           "([SZI)V");
  if (constructor == nullptr) {
    return nullptr;
  }

  return env->NewObject(result_class, constructor, resampled_output,
                        native_result.has_speech ? JNI_TRUE : JNI_FALSE,
                        native_result.speech_frame_count);
}

std::vector<int16_t> ToVector(JNIEnv* env, jshortArray input_array) {
  const jsize size = env->GetArrayLength(input_array);
  std::vector<int16_t> input(static_cast<size_t>(size));
  if (size > 0) {
    env->GetShortArrayRegion(input_array, 0, size, input.data());
  }
  return input;
}

}  // namespace
extern "C" JNIEXPORT jlong JNICALL
Java_com_yksong_audiodsp_internal_JniAudioPipelineBridge_nativeCreatePipeline(
    JNIEnv* env,
    jobject /* thiz */,
    jint input_sample_rate_hz,
    jint output_sample_rate_hz,
    jint vad_mode,
    jint vad_frame_duration_ms,
    jint min_speech_duration_ms) {
  try {
    auto* session = new AudioPipelineSession(input_sample_rate_hz,
                                             output_sample_rate_hz, vad_mode,
                                             vad_frame_duration_ms,
                                             min_speech_duration_ms);
    return static_cast<jlong>(reinterpret_cast<intptr_t>(session));
  } catch (const std::invalid_argument& error) {
    ThrowJavaException(env, "java/lang/IllegalArgumentException", error.what());
  } catch (const std::exception& error) {
    ThrowJavaException(env, "java/lang/RuntimeException", error.what());
  }
  return 0L;
}

extern "C" JNIEXPORT jobject JNICALL
Java_com_yksong_audiodsp_internal_JniAudioPipelineBridge_nativeProcessAndDetect(
    JNIEnv* env,
    jobject /* thiz */,
    jlong handle,
    jshortArray input_array) {
  try {
    auto* session = FromHandle(handle);
    if (session == nullptr) {
      throw std::invalid_argument("AudioPipeline handle is null");
    }
    std::vector<int16_t> input = ToVector(env, input_array);
    return CreateChunkResult(
        env, session->ProcessAndDetect(input.data(), input.size()));
  } catch (const std::invalid_argument& error) {
    ThrowJavaException(env, "java/lang/IllegalArgumentException", error.what());
  } catch (const std::exception& error) {
    ThrowJavaException(env, "java/lang/RuntimeException", error.what());
  }
  return nullptr;
}

extern "C" JNIEXPORT void JNICALL
Java_com_yksong_audiodsp_internal_JniAudioPipelineBridge_nativeClose(
    JNIEnv* env,
    jobject /* thiz */,
    jlong handle) {
  if (handle == 0) {
    return;
  }
  try {
    delete FromHandle(handle);
  } catch (const std::exception& error) {
    ThrowJavaException(env, "java/lang/RuntimeException", error.what());
  }
}
