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
                          const AudioPipelineChunkResultNative& native_result) {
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

  std::vector<jlong> frame_indices;
  std::vector<jboolean> speech_flags;
  frame_indices.reserve(native_result.vad_frames.size());
  speech_flags.reserve(native_result.vad_frames.size());
  for (const auto& frame : native_result.vad_frames) {
    frame_indices.push_back(static_cast<jlong>(frame.frame_index));
    speech_flags.push_back(frame.is_speech ? JNI_TRUE : JNI_FALSE);
  }

  jlongArray frame_index_array =
      env->NewLongArray(static_cast<jsize>(frame_indices.size()));
  if (frame_index_array == nullptr) {
    return nullptr;
  }
  if (!frame_indices.empty()) {
    env->SetLongArrayRegion(frame_index_array, 0,
                            static_cast<jsize>(frame_indices.size()),
                            frame_indices.data());
  }

  jbooleanArray speech_flag_array =
      env->NewBooleanArray(static_cast<jsize>(speech_flags.size()));
  if (speech_flag_array == nullptr) {
    return nullptr;
  }
  if (!speech_flags.empty()) {
    env->SetBooleanArrayRegion(speech_flag_array, 0,
                               static_cast<jsize>(speech_flags.size()),
                               speech_flags.data());
  }

  jclass result_class = env->FindClass(kNativeChunkResultClassName);
  if (result_class == nullptr) {
    return nullptr;
  }
  jmethodID constructor = env->GetMethodID(result_class, "<init>",
                                           "([S[J[ZI)V");
  if (constructor == nullptr) {
    return nullptr;
  }

  return env->NewObject(result_class, constructor, resampled_output,
                        frame_index_array, speech_flag_array,
                        native_result.discarded_trailing_input_samples);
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
Java_com_yksong_audiodsp_internal_JniAudioPipelineBridge_nativeCreateSession(
    JNIEnv* env,
    jobject /* thiz */,
    jint input_sample_rate_hz,
    jint output_sample_rate_hz,
    jint vad_mode,
    jint vad_frame_duration_ms) {
  try {
    auto* session = new AudioPipelineSession(input_sample_rate_hz,
                                             output_sample_rate_hz, vad_mode,
                                             vad_frame_duration_ms);
    return static_cast<jlong>(reinterpret_cast<intptr_t>(session));
  } catch (const std::invalid_argument& error) {
    ThrowJavaException(env, "java/lang/IllegalArgumentException", error.what());
  } catch (const std::exception& error) {
    ThrowJavaException(env, "java/lang/RuntimeException", error.what());
  }
  return 0L;
}

extern "C" JNIEXPORT jobject JNICALL
Java_com_yksong_audiodsp_internal_JniAudioPipelineBridge_nativeProcess(
    JNIEnv* env,
    jobject /* thiz */,
    jlong handle,
    jshortArray input_array) {
  try {
    auto* session = FromHandle(handle);
    if (session == nullptr) {
      throw std::invalid_argument("AudioPipelineSession handle is null");
    }
    std::vector<int16_t> input = ToVector(env, input_array);
    return CreateChunkResult(env,
                             session->Process(input.data(), input.size()));
  } catch (const std::invalid_argument& error) {
    ThrowJavaException(env, "java/lang/IllegalArgumentException", error.what());
  } catch (const std::exception& error) {
    ThrowJavaException(env, "java/lang/RuntimeException", error.what());
  }
  return nullptr;
}

extern "C" JNIEXPORT jobject JNICALL
Java_com_yksong_audiodsp_internal_JniAudioPipelineBridge_nativeFlush(
    JNIEnv* env,
    jobject /* thiz */,
    jlong handle) {
  try {
    auto* session = FromHandle(handle);
    if (session == nullptr) {
      throw std::invalid_argument("AudioPipelineSession handle is null");
    }
    return CreateChunkResult(env, session->Flush());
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
  try {
    delete FromHandle(handle);
  } catch (const std::exception& error) {
    ThrowJavaException(env, "java/lang/RuntimeException", error.what());
  }
}
