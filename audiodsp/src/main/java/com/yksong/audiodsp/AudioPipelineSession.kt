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
    }
}

enum class VadMode(internal val nativeValue: Int) {
    QUALITY(0),
    BALANCED(1),
    AGGRESSIVE(2),
    VERY_AGGRESSIVE(3),
}

data class VadFrameResult(
    val frameIndex: Long,
    val isSpeech: Boolean,
)

data class AudioPipelineChunkResult(
    val resampledOutput: ShortArray,
    val vadFrames: List<VadFrameResult>,
    val discardedTrailingInputSamples: Int,
)

class AudioPipelineSession private constructor(
    private val bridge: NativeAudioPipelineBridge,
    nativeHandle: Long,
) : Closeable {
    constructor(config: AudioPipelineConfig) : this(config, JniAudioPipelineBridge)

    internal constructor(
        config: AudioPipelineConfig,
        bridge: NativeAudioPipelineBridge,
    ) : this(
        bridge = bridge,
        nativeHandle = bridge.createSession(config),
    )

    private var nativeHandle: Long = 0L
    private var closed = false

    fun processPcm16(input: ShortArray): AudioPipelineChunkResult {
        ensureOpen()
        if (input.isEmpty()) {
            return AudioPipelineChunkResult(
                resampledOutput = shortArrayOf(),
                vadFrames = emptyList(),
                discardedTrailingInputSamples = 0,
            )
        }
        return bridge.process(nativeHandle, input).toPublicResult()
    }

    fun flush(): AudioPipelineChunkResult {
        ensureOpen()
        return bridge.flush(nativeHandle).toPublicResult()
    }

    override fun close() {
        if (closed) {
            return
        }
        bridge.close(nativeHandle)
        nativeHandle = 0L
        closed = true
    }

    private fun ensureOpen() {
        check(!closed) { "AudioPipelineSession has already been closed." }
    }
}

private fun NativeChunkResult.toPublicResult(): AudioPipelineChunkResult {
    require(frameIndices.size == speechFlags.size) {
        "NativeChunkResult frame index and speech flag counts must match."
    }
    return AudioPipelineChunkResult(
        resampledOutput = resampledOutput,
        vadFrames = frameIndices.indices.map { index ->
            VadFrameResult(
                frameIndex = frameIndices[index],
                isSpeech = speechFlags[index],
            )
        },
        discardedTrailingInputSamples = discardedTrailingInputSamples,
    )
}
