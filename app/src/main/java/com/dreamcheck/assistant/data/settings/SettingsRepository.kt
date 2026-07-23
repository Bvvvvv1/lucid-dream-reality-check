package com.dreamcheck.assistant.data.settings

import com.dreamcheck.assistant.domain.ReminderSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<ReminderSettings>

    suspend fun update(settings: ReminderSettings)
}
