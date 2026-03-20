package com.yksong.audiodsp

import com.yksong.audiodsp.internal.NativeAudioPipelineBridge
import com.yksong.audiodsp.internal.NativeChunkResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPipelineTest {
    @Test
    fun rejectsUseAfterClose() {
        val bridge = FakeBridge()
        val pipeline = AudioPipeline(defaultConfig(), bridge)

        pipeline.close()

        assertThrows(IllegalStateException::class.java) {
            pipeline.processAndDetect(shortArrayOf(1, 2, 3))
        }
        assertEquals(listOf(42L), bridge.closedHandles)
    }

    @Test
    fun closeIsIdempotent() {
        val bridge = FakeBridge()
        val pipeline = AudioPipeline(defaultConfig(), bridge)

        pipeline.close()
        pipeline.close()

        assertEquals(listOf(42L), bridge.closedHandles)
    }

    @Test
    fun rejectsNullNativeHandleFromBridge() {
        val bridge = FakeBridge(createHandle = 0L)

        assertThrows(IllegalStateException::class.java) {
            AudioPipeline(defaultConfig(), bridge)
        }
    }

    @Test
    fun forwardsStoredHandleToBridge() {
        val bridge = FakeBridge(
            processResult = NativeChunkResult(
                resampledOutput = shortArrayOf(3, 4, 5),
                hasSpeech = true,
                speechFrameCount = 4,
            ),
        )
        val pipeline = AudioPipeline(defaultConfig(), bridge)

        val result = pipeline.processAndDetect(shortArrayOf(9, 8, 7))

        assertEquals(listOf(42L), bridge.processHandles)
        assertArrayEquals(shortArrayOf(3, 4, 5), result.resampledOutput)
        assertTrue(result.hasSpeech)
        assertEquals(4, result.speechFrameCount)
        pipeline.close()
    }

    @Test
    fun emptyInputReturnsNoSpeechWithoutCallingNative() {
        val bridge = FakeBridge()
        val pipeline = AudioPipeline(defaultConfig(), bridge)

        val result = pipeline.processAndDetect(shortArrayOf())

        assertTrue(result.resampledOutput.isEmpty())
        assertFalse(result.hasSpeech)
        assertEquals(0, result.speechFrameCount)
        assertTrue(bridge.processHandles.isEmpty())
        pipeline.close()
    }

    private fun defaultConfig() = AudioPipelineConfig(
        inputSampleRateHz = 48_000,
        resampledOutputSampleRateHz = 16_000,
    )

    private class FakeBridge(
        private val createHandle: Long = 42L,
        private val processResult: NativeChunkResult = NativeChunkResult(
            resampledOutput = shortArrayOf(),
            hasSpeech = false,
            speechFrameCount = 0,
        ),
    ) : NativeAudioPipelineBridge {
        val processHandles = mutableListOf<Long>()
        val closedHandles = mutableListOf<Long>()

        override fun createPipeline(config: AudioPipelineConfig): Long = createHandle

        override fun processAndDetect(handle: Long, input: ShortArray): NativeChunkResult {
            processHandles += handle
            return processResult
        }

        override fun close(handle: Long) {
            closedHandles += handle
        }
    }
}
