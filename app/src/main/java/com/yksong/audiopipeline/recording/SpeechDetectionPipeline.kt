package com.yksong.audiopipeline.recording

import com.yksong.audiodsp.AudioPipeline
import com.yksong.audiodsp.AudioPipelineConfig
import com.yksong.audiodsp.VadMode
import java.io.Closeable

data class SpeechDetectionResult(
    val hasSpeech: Boolean,
    val speechFrameCount: Int,
    val resampledSampleCount: Int,
)

interface SpeechDetectionPipeline : Closeable {
    fun process(input: ShortArray): SpeechDetectionResult
}

fun interface SpeechDetectionPipelineFactory {
    fun create(inputSampleRateHz: Int): SpeechDetectionPipeline
}

class AudiodspSpeechDetectionPipeline(
    private val delegate: AudioPipeline,
) : SpeechDetectionPipeline {
    override fun process(input: ShortArray): SpeechDetectionResult {
        val result = delegate.processAndDetect(input)
        return SpeechDetectionResult(
            hasSpeech = result.hasSpeech,
            speechFrameCount = result.speechFrameCount,
            resampledSampleCount = result.resampledOutput.size,
        )
    }

    override fun close() {
        delegate.close()
    }
}

object DefaultSpeechDetectionPipelineFactory : SpeechDetectionPipelineFactory {
    private const val VadOutputSampleRateHz = 16_000

    override fun create(inputSampleRateHz: Int): SpeechDetectionPipeline {
        return AudiodspSpeechDetectionPipeline(
            AudioPipeline(
                AudioPipelineConfig(
                    inputSampleRateHz = inputSampleRateHz,
                    resampledOutputSampleRateHz = VadOutputSampleRateHz,
                    vadMode = VadMode.BALANCED,
                    vadFrameDurationMs = 20,
                    minSpeechDurationMs = 80,
                ),
            ),
        )
    }
}
