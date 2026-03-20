package com.yksong.audiodsp

import com.yksong.audiodsp.internal.NativeAudioPipelineBridge
import com.yksong.audiodsp.internal.NativeChunkResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AudioPipelineSessionTest {
    @Test
    fun rejectsUseAfterClose() {
        val bridge = FakeBridge()
        val session = AudioPipelineSession(defaultConfig(), bridge)

        session.close()

        assertThrows(IllegalStateException::class.java) {
            session.processPcm16(shortArrayOf(1, 2, 3))
        }
        assertEquals(1, bridge.closedHandles.size)
    }

    @Test
    fun mapsNativeResultsIntoPublicModels() {
        val bridge = FakeBridge(
            processResult = NativeChunkResult(
                resampledOutput = shortArrayOf(3, 4, 5),
                frameIndices = longArrayOf(10, 11),
                speechFlags = booleanArrayOf(false, true),
                discardedTrailingInputSamples = 0,
            ),
        )
        val session = AudioPipelineSession(defaultConfig(), bridge)

        val result = session.processPcm16(shortArrayOf(9, 8, 7))

        assertArrayEquals(shortArrayOf(3, 4, 5), result.resampledOutput)
        assertEquals(2, result.vadFrames.size)
        assertEquals(VadFrameResult(frameIndex = 10, isSpeech = false), result.vadFrames[0])
        assertEquals(VadFrameResult(frameIndex = 11, isSpeech = true), result.vadFrames[1])
        session.close()
    }

    @Test
    fun flushReturnsNativeTrailingDiscardCount() {
        val bridge = FakeBridge(
            flushResult = NativeChunkResult(
                resampledOutput = shortArrayOf(),
                frameIndices = longArrayOf(),
                speechFlags = booleanArrayOf(),
                discardedTrailingInputSamples = 80,
            ),
        )
        val session = AudioPipelineSession(defaultConfig(), bridge)

        val result = session.flush()

        assertEquals(80, result.discardedTrailingInputSamples)
        session.close()
    }

    private fun defaultConfig() = AudioPipelineConfig(
        inputSampleRateHz = 48_000,
        resampledOutputSampleRateHz = 16_000,
    )

    private class FakeBridge(
        private val processResult: NativeChunkResult = NativeChunkResult(
            resampledOutput = shortArrayOf(),
            frameIndices = longArrayOf(),
            speechFlags = booleanArrayOf(),
            discardedTrailingInputSamples = 0,
        ),
        private val flushResult: NativeChunkResult = NativeChunkResult(
            resampledOutput = shortArrayOf(),
            frameIndices = longArrayOf(),
            speechFlags = booleanArrayOf(),
            discardedTrailingInputSamples = 0,
        ),
    ) : NativeAudioPipelineBridge {
        val closedHandles = mutableListOf<Long>()

        override fun createSession(config: AudioPipelineConfig): Long = 1L

        override fun process(handle: Long, input: ShortArray): NativeChunkResult = processResult

        override fun flush(handle: Long): NativeChunkResult = flushResult

        override fun close(handle: Long) {
            closedHandles += handle
        }
    }
}
