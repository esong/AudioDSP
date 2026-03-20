package com.yksong.audiodsp

import com.yksong.audiodsp.internal.JniAudioPipelineBridge
import com.yksong.audiodsp.internal.NativeAudioPipelineBridge
import com.yksong.audiodsp.internal.NativeChunkResult
import java.io.Closeable

data class AudioPipelineConfig(
    val inputSampleRateHz: Int,
    val resampledOutputSampleRateHz: Int,
    val channelCount: Int = 1,
    val vadMode: VadMode = VadMode.BALANCED,
    val vadFrameDurationMs: Int = 20,
    val minSpeechDurationMs: Int = 80,
) {
    init {
        require(inputSampleRateHz > 0) { "inputSampleRateHz must be positive." }
        require(resampledOutputSampleRateHz > 0) {
            "resampledOutputSampleRateHz must be positive."
        }
        require(channelCount == 1) { "Only mono PCM16 is supported in v1." }
        require(vadFrameDurationMs in setOf(10, 20, 30)) {
            "vadFrameDurationMs must be one of 10, 20, or 30 milliseconds."
        }
        require(minSpeechDurationMs > 0) {
            "minSpeechDurationMs must be positive."
        }
    }
}

enum class VadMode(internal val nativeValue: Int) {
    QUALITY(0),
    BALANCED(1),
    AGGRESSIVE(2),
    VERY_AGGRESSIVE(3),
}

data class AudioChunkResult(
    val resampledOutput: ShortArray,
    // Speech frames detected while processing this chunk only.
    val hasSpeech: Boolean,
    // Count of speech-positive VAD frames detected in this chunk only.
    val speechFrameCount: Int,
)

/**
 * Stateful streaming pipeline for repeated PCM16 mono chunks.
 *
 * This class is not thread-safe. Callers should use one pipeline instance per audio stream.
 */
class AudioPipeline private constructor(
    private val bridge: NativeAudioPipelineBridge,
    private var nativeHandle: Long,
) : Closeable {
    constructor(config: AudioPipelineConfig) : this(config, JniAudioPipelineBridge)

    internal constructor(
        config: AudioPipelineConfig,
        bridge: NativeAudioPipelineBridge,
    ) : this(
        bridge = bridge,
        nativeHandle = createNativeHandle(bridge, config),
    )

    private var closed = false

    fun processAndDetect(input: ShortArray): AudioChunkResult {
        ensureOpen()
        if (input.isEmpty()) {
            return AudioChunkResult(
                resampledOutput = shortArrayOf(),
                hasSpeech = false,
                speechFrameCount = 0,
            )
        }
        return bridge.processAndDetect(nativeHandle, input).toPublicResult()
    }

    override fun close() {
        if (closed) {
            return
        }
        if (nativeHandle != 0L) {
            bridge.close(nativeHandle)
            nativeHandle = 0L
        }
        closed = true
    }

    private fun ensureOpen() {
        check(!closed) { "AudioPipeline has already been closed." }
    }
}

private fun createNativeHandle(
    bridge: NativeAudioPipelineBridge,
    config: AudioPipelineConfig,
): Long {
    val handle = bridge.createPipeline(config)
    check(handle != 0L) { "Native pipeline creation returned a null handle." }
    return handle
}

private fun NativeChunkResult.toPublicResult(): AudioChunkResult =
    AudioChunkResult(
        resampledOutput = resampledOutput,
        hasSpeech = hasSpeech,
        speechFrameCount = speechFrameCount,
    )
