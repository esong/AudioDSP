package com.yksong.audiodsp

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class AudioPipelineInstrumentedTest {
    @Test
    fun silenceProducesNoSpeech() {
        AudioPipeline(
            AudioPipelineConfig(
                inputSampleRateHz = 48_000,
                resampledOutputSampleRateHz = 16_000,
            ),
        ).use { pipeline ->
            val result = pipeline.processAndDetect(ShortArray(48_000))

            assertFalse(result.hasSpeech)
            assertTrue(result.speechFrameCount == 0)
            assertTrue(abs(result.resampledOutput.size - 16_000) <= 64)
        }
    }

    @Test
    fun speechThenSilenceDoesNotCarrySpeechIntoNextChunk() {
        AudioPipeline(
            AudioPipelineConfig(
                inputSampleRateHz = 16_000,
                resampledOutputSampleRateHz = 16_000,
            ),
        ).use { pipeline ->
            val first = pipeline.processAndDetect(generateSpeechLikePcm16(16_000))
            val second = pipeline.processAndDetect(ShortArray(16_000))

            assertTrue(first.hasSpeech)
            assertTrue(first.speechFrameCount >= 4)
            assertFalse(second.hasSpeech)
            assertTrue(second.speechFrameCount == 0)
        }
    }

    @Test
    fun chunkResultFieldsStayConsistent() {
        AudioPipeline(
            AudioPipelineConfig(
                inputSampleRateHz = 16_000,
                resampledOutputSampleRateHz = 16_000,
            ),
        ).use { pipeline ->
            val silence = pipeline.processAndDetect(ShortArray(16_000))
            val speech = pipeline.processAndDetect(generateSpeechLikePcm16(16_000))

            assertFalse(silence.hasSpeech)
            assertTrue(silence.speechFrameCount == 0)
            assertTrue(speech.speechFrameCount >= 4)
            assertTrue(speech.hasSpeech)
        }
    }

    private fun generateSpeechLikePcm16(sampleCount: Int): ShortArray {
        val samples = ShortArray(sampleCount)
        for (index in 0 until sampleCount) {
            val time = index / 16_000.0
            val envelope = when {
                index < sampleCount / 8 -> 0.0
                index > sampleCount * 7 / 8 -> 0.0
                else -> 0.8
            }
            val signal =
                (0.6 * kotlin.math.sin(2.0 * Math.PI * 180.0 * time)) +
                    (0.3 * kotlin.math.sin(2.0 * Math.PI * 360.0 * time)) +
                    (0.1 * kotlin.math.sin(2.0 * Math.PI * 540.0 * time))
            samples[index] = (signal * envelope * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return samples
    }
}
