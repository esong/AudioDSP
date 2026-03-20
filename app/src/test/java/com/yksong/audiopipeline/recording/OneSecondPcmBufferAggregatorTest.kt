package com.yksong.audiopipeline.recording

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class OneSecondPcmBufferAggregatorTest {
    @Test
    fun emitsOneBufferPerFullSecond() {
        val aggregator = OneSecondPcmBufferAggregator(samplesPerBuffer = 4)

        val completed = aggregator.append(shortArrayOf(1, 2, 3, 4, 5, 6, 7, 8), 8)

        assertEquals(2, completed.size)
        assertArrayEquals(shortArrayOf(1, 2, 3, 4), completed[0])
        assertArrayEquals(shortArrayOf(5, 6, 7, 8), completed[1])
    }

    @Test
    fun carriesPartialBuffersAcrossAppends() {
        val aggregator = OneSecondPcmBufferAggregator(samplesPerBuffer = 4)

        val first = aggregator.append(shortArrayOf(1, 2, 3), 3)
        val second = aggregator.append(shortArrayOf(4, 5), 2)

        assertEquals(0, first.size)
        assertEquals(1, second.size)
        assertArrayEquals(shortArrayOf(1, 2, 3, 4), second.single())
    }

    @Test
    fun resetDropsPartialBuffer() {
        val aggregator = OneSecondPcmBufferAggregator(samplesPerBuffer = 4)

        aggregator.append(shortArrayOf(1, 2, 3), 3)
        aggregator.reset()
        val completed = aggregator.append(shortArrayOf(8, 9, 10, 11), 4)

        assertEquals(1, completed.size)
        assertArrayEquals(shortArrayOf(8, 9, 10, 11), completed.single())
    }
}
