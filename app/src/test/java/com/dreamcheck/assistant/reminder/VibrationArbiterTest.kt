package com.dreamcheck.assistant.reminder

import com.dreamcheck.assistant.domain.VibrationIntensity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VibrationArbiterTest {
    @Test
    fun previewIsAllowedOnlyWithoutAFormalReminder() {
        val arbiter = VibrationArbiter()

        assertTrue(arbiter.canPreview())
        arbiter.beginFormal("formal")
        assertFalse(arbiter.canPreview())
        assertFalse(arbiter.finishFormal("stale"))
        assertTrue(arbiter.finishFormal("formal"))
        assertTrue(arbiter.canPreview())
    }

    @Test
    fun missingAndUnknownIntensityDefaultToMedium() {
        assertEquals(VibrationIntensity.MEDIUM, parseVibrationIntensity(null))
        assertEquals(VibrationIntensity.MEDIUM, parseVibrationIntensity("MAXIMUM"))
        assertEquals(VibrationIntensity.LIGHT, parseVibrationIntensity("LIGHT"))
        assertEquals(VibrationIntensity.STRONG, parseVibrationIntensity("STRONG"))
    }
}
