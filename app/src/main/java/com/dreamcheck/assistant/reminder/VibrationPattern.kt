package com.dreamcheck.assistant.reminder

import com.dreamcheck.assistant.domain.VibrationIntensity

data class VibrationWaveform(
    val timings: LongArray,
    val amplitudes: IntArray,
    val repeatIndex: Int,
) {
    init {
        require(timings.size == amplitudes.size)
    }

    val durationMillis: Long get() = timings.sum()
}

object VibrationPatterns {
    private data class Pulse(val onMillis: Long, val amplitude: Int, val restMillis: Long)

    private fun pulse(intensity: VibrationIntensity): Pulse = when (intensity) {
        VibrationIntensity.LIGHT -> Pulse(700L, 170, 1300L)
        VibrationIntensity.MEDIUM -> Pulse(850L, 220, 1000L)
        VibrationIntensity.STRONG -> Pulse(1000L, 255, 750L)
    }

    fun repeating(intensity: VibrationIntensity): VibrationWaveform {
        val pulse = pulse(intensity)
        return VibrationWaveform(
            timings = longArrayOf(0L, pulse.onMillis, pulse.restMillis),
            amplitudes = intArrayOf(0, pulse.amplitude, 0),
            repeatIndex = 1,
        )
    }

    fun preview(intensity: VibrationIntensity): VibrationWaveform {
        val pulse = pulse(intensity)
        return VibrationWaveform(
            timings = longArrayOf(0L, pulse.onMillis, pulse.restMillis, pulse.onMillis),
            amplitudes = intArrayOf(0, pulse.amplitude, 0, pulse.amplitude),
            repeatIndex = -1,
        )
    }
}
