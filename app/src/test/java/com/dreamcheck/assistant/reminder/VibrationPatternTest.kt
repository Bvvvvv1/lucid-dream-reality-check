package com.dreamcheck.assistant.reminder

import com.dreamcheck.assistant.domain.VibrationIntensity
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VibrationPatternTest {
    private data class Expected(
        val intensity: VibrationIntensity,
        val onMillis: Long,
        val amplitude: Int,
        val restMillis: Long,
    )

    private val expected = listOf(
        Expected(VibrationIntensity.LIGHT, 700L, 170, 1300L),
        Expected(VibrationIntensity.MEDIUM, 850L, 220, 1000L),
        Expected(VibrationIntensity.STRONG, 1000L, 255, 750L),
    )

    @Test
    fun repeatingProfiles_matchTheApprovedValues() {
        expected.forEach { item ->
            val waveform = VibrationPatterns.repeating(item.intensity)
            assertArrayEquals(longArrayOf(0L, item.onMillis, item.restMillis), waveform.timings)
            assertArrayEquals(intArrayOf(0, item.amplitude, 0), waveform.amplitudes)
            assertEquals(1, waveform.repeatIndex)
        }
    }

    @Test
    fun previewProfiles_playExactlyTwoPulsesWithoutRepeating() {
        expected.forEach { item ->
            val waveform = VibrationPatterns.preview(item.intensity)
            assertArrayEquals(
                longArrayOf(0L, item.onMillis, item.restMillis, item.onMillis),
                waveform.timings,
            )
            assertArrayEquals(
                intArrayOf(0, item.amplitude, 0, item.amplitude),
                waveform.amplitudes,
            )
            assertEquals(-1, waveform.repeatIndex)
            assertTrue(waveform.durationMillis in 2_700L..2_750L)
        }
    }
}
