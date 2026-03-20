package com.yksong.audiodsp.internal

import com.yksong.audiodsp.AudioPipelineConfig

internal data class NativeChunkResult(
    val resampledOutput: ShortArray,
    val hasSpeech: Boolean,
    val speechFrameCount: Int,
)

internal interface NativeAudioPipelineBridge {
    fun createPipeline(config: AudioPipelineConfig): Long

    fun processAndDetect(handle: Long, input: ShortArray): NativeChunkResult

    fun close(handle: Long)
}

internal object JniAudioPipelineBridge : NativeAudioPipelineBridge {
    init {
        System.loadLibrary("audiodsp")
    }

    override fun createPipeline(config: AudioPipelineConfig): Long =
        nativeCreatePipeline(
            inputSampleRateHz = config.inputSampleRateHz,
            outputSampleRateHz = config.resampledOutputSampleRateHz,
            vadMode = config.vadMode.nativeValue,
            vadFrameDurationMs = config.vadFrameDurationMs,
            minSpeechDurationMs = config.minSpeechDurationMs,
        )

    override fun processAndDetect(handle: Long, input: ShortArray): NativeChunkResult =
        nativeProcessAndDetect(handle, input)

    override fun close(handle: Long) {
        nativeClose(handle)
    }

    private external fun nativeCreatePipeline(
        inputSampleRateHz: Int,
        outputSampleRateHz: Int,
        vadMode: Int,
        vadFrameDurationMs: Int,
        minSpeechDurationMs: Int,
    ): Long

    private external fun nativeProcessAndDetect(
        handle: Long,
        input: ShortArray,
    ): NativeChunkResult

    private external fun nativeClose(handle: Long)
}
