package com.dreamcheck.assistant.reminder

import com.dreamcheck.assistant.domain.VibrationIntensity

data class ReminderPresentation(
    val reminderId: String,
    val messageIndex: Int,
    val title: String,
    val message: String,
    val testOnly: Boolean,
)

interface ReminderPresenter {
    /** Returns true only when either the full-screen or fallback notification was published. */
    suspend fun present(presentation: ReminderPresentation): Boolean

    fun dismiss(reminderId: String)
}

fun interface VibrationPreviewer {
    fun preview(intensity: VibrationIntensity)
}

interface VibrationGateway : VibrationPreviewer {
    fun start(reminderId: String, intensity: VibrationIntensity)
    fun stop(reminderId: String)
}
