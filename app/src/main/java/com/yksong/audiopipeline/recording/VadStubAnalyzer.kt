package com.yksong.audiopipeline.recording

import kotlin.math.sqrt

data class VadStubResult(
    val amplitudeLevel: Int,
    val triggered: Boolean,
)

object VadStubAnalyzer {
    const val DefaultThreshold = 1200

    fun analyze(
        samples: ShortArray,
        threshold: Int = DefaultThreshold,
    ): VadStubResult {
        if (samples.isEmpty()) {
            return VadStubResult(amplitudeLevel = 0, triggered = false)
        }

        var energy = 0.0
        for (sample in samples) {
            val value = sample.toDouble()
            energy += value * value
        }
        val rms = sqrt(energy / samples.size).toInt()
        return VadStubResult(
            amplitudeLevel = rms,
            triggered = rms >= threshold,
        )
    }
}
