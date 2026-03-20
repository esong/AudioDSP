package com.yksong.audiopipeline.recording

class OneSecondPcmBufferAggregator(
    private val samplesPerBuffer: Int,
) {
    private val pending = ShortArray(samplesPerBuffer)
    private var pendingSize = 0

    fun append(
        samples: ShortArray,
        sampleCount: Int,
    ): List<ShortArray> {
        require(sampleCount in 0..samples.size) { "sampleCount must be within the source array bounds." }
        if (sampleCount == 0) {
            return emptyList()
        }

        val completed = mutableListOf<ShortArray>()
        var sourceOffset = 0
        while (sourceOffset < sampleCount) {
            val copyCount = minOf(samplesPerBuffer - pendingSize, sampleCount - sourceOffset)
            samples.copyInto(
                destination = pending,
                destinationOffset = pendingSize,
                startIndex = sourceOffset,
                endIndex = sourceOffset + copyCount,
            )
            pendingSize += copyCount
            sourceOffset += copyCount

            if (pendingSize == samplesPerBuffer) {
                completed += pending.copyOf()
                pendingSize = 0
            }
        }

        return completed
    }

    fun reset() {
        pendingSize = 0
    }
}
