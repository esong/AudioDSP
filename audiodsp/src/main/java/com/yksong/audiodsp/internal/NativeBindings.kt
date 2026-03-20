package com.yksong.audiodsp.internal

import com.yksong.audiodsp.AudioPipelineConfig

internal data class NativeChunkResult(
    val resampledOutput: ShortArray,
    val frameIndices: LongArray,
    val speechFlags: BooleanArray,
    val discardedTrailingInputSamples: Int,
)

internal interface NativeAudioPipelineBridge {
    fun createSession(config: AudioPipelineConfig): Long

    fun process(handle: Long, input: ShortArray): NativeChunkResult

    fun flush(handle: Long): NativeChunkResult

    fun close(handle: Long)
}

internal object JniAudioPipelineBridge : NativeAudioPipelineBridge {
    init {
        System.loadLibrary("audiodsp")
    }

    override fun createSession(config: AudioPipelineConfig): Long =
        nativeCreateSession(
            inputSampleRateHz = config.inputSampleRateHz,
            outputSampleRateHz = config.resampledOutputSampleRateHz,
            vadMode = config.vadMode.nativeValue,
            vadFrameDurationMs = config.vadFrameDurationMs,
        )

    override fun process(handle: Long, input: ShortArray): NativeChunkResult =
        nativeProcess(handle, input)

    override fun flush(handle: Long): NativeChunkResult =
        nativeFlush(handle)

    override fun close(handle: Long) {
        nativeClose(handle)
    }

    private external fun nativeCreateSession(
        inputSampleRateHz: Int,
        outputSampleRateHz: Int,
        vadMode: Int,
        vadFrameDurationMs: Int,
    ): Long

    private external fun nativeProcess(
        handle: Long,
        input: ShortArray,
    ): NativeChunkResult

    private external fun nativeFlush(handle: Long): NativeChunkResult

    private external fun nativeClose(handle: Long)
}
