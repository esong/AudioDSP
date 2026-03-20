package com.yksong.audiodsp

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class AudioPipelineSessionInstrumentedTest {
    @Test
    fun silenceProducesNoSpeechFrames() {
        AudioPipelineSession(
            AudioPipelineConfig(
                inputSampleRateHz = 48_000,
                resampledOutputSampleRateHz = 16_000,
            ),
        ).use { session ->
            val result = session.processPcm16(ShortArray(48_000))

            assertEquals(50, result.vadFrames.size)
            assertTrue(result.vadFrames.none { it.isSpeech })
            assertTrue(abs(result.resampledOutput.size - 16_000) <= 64)
        }
    }

    @Test
    fun preservesFrameIndicesAcrossChunkBoundaries() {
        AudioPipelineSession(
            AudioPipelineConfig(
                inputSampleRateHz = 48_000,
                resampledOutputSampleRateHz = 16_000,
            ),
        ).use { session ->
            val first = session.processPcm16(ShortArray(24_000))
            val second = session.processPcm16(ShortArray(24_000))

            assertEquals(25, first.vadFrames.size)
            assertEquals(25, second.vadFrames.size)
            assertEquals(0L, first.vadFrames.first().frameIndex)
            assertEquals(25L, second.vadFrames.first().frameIndex)
        }
    }

    @Test
    fun flushDropsTrailingVadSamples() {
        AudioPipelineSession(
            AudioPipelineConfig(
                inputSampleRateHz = 48_000,
                resampledOutputSampleRateHz = 16_000,
            ),
        ).use { session ->
            val chunk = session.processPcm16(ShortArray(48_240))
            val flushed = session.flush()

            assertEquals(50, chunk.vadFrames.size)
            assertTrue(flushed.discardedTrailingInputSamples > 0)
            assertTrue(flushed.vadFrames.isEmpty())
        }
    }

    @Test
    fun repeatedSessionLifecycleDoesNotCrash() {
        repeat(20) {
            AudioPipelineSession(
                AudioPipelineConfig(
                    inputSampleRateHz = 44_100,
                    resampledOutputSampleRateHz = 16_000,
                ),
            ).use { session ->
                val result = session.processPcm16(ShortArray(44_100))
                assertFalse(result.vadFrames.isEmpty())
            }
        }
    }
}
