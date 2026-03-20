package com.yksong.audiodsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AudioPipelineConfigTest {
    @Test
    fun rejectsStereoInput() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioPipelineConfig(
                inputSampleRateHz = 48_000,
                resampledOutputSampleRateHz = 16_000,
                channelCount = 2,
            )
        }
    }

    @Test
    fun rejectsUnsupportedFrameDuration() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioPipelineConfig(
                inputSampleRateHz = 48_000,
                resampledOutputSampleRateHz = 16_000,
                vadFrameDurationMs = 25,
            )
        }
    }

    @Test
    fun rejectsNonPositiveSpeechDuration() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioPipelineConfig(
                inputSampleRateHz = 48_000,
                resampledOutputSampleRateHz = 16_000,
                minSpeechDurationMs = 0,
            )
        }
    }

    @Test
    fun acceptsDefaultMonoConfig() {
        val config = AudioPipelineConfig(
            inputSampleRateHz = 48_000,
            resampledOutputSampleRateHz = 16_000,
        )

        assertEquals(VadMode.BALANCED, config.vadMode)
        assertEquals(20, config.vadFrameDurationMs)
        assertEquals(80, config.minSpeechDurationMs)
    }
}
