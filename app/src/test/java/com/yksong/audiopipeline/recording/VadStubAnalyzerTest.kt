package com.yksong.audiopipeline.recording

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VadStubAnalyzerTest {
    @Test
    fun silenceDoesNotTriggerVad() {
        val result = VadStubAnalyzer.analyze(ShortArray(16), threshold = 100)

        assertFalse(result.triggered)
    }

    @Test
    fun loudSignalTriggersVad() {
        val samples = ShortArray(16) { 4_000 }

        val result = VadStubAnalyzer.analyze(samples, threshold = 500)

        assertTrue(result.triggered)
    }
}
