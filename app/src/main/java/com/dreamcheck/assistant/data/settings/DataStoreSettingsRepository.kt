package com.dreamcheck.assistant.data.settings

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dreamcheck.assistant.domain.ReminderMode
import com.dreamcheck.assistant.domain.ReminderMessages
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.domain.TimeWindow
import com.dreamcheck.assistant.domain.VibrationIntensity
import java.io.IOException
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.reminderSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "reminder_settings",
)

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {
    constructor(context: Context) : this(context.reminderSettingsDataStore)

    override val settings: Flow<ReminderSettings> = dataStore.data
        .catch { error ->
            if (error is IOException || error is CorruptionException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map(::readSettings)
        .distinctUntilChanged()

    override suspend fun update(settings: ReminderSettings) {
        val validated = ReminderSettings(
            enabled = settings.enabled,
            window = TimeWindow(settings.window.start, settings.window.endExclusive),
            reminderMode = settings.reminderMode,
            intervalMinutes = settings.intervalMinutes,
            alignmentAnchorAtEpochMillis = settings.alignmentAnchorAtEpochMillis?.takeIf {
                settings.reminderMode == ReminderMode.ALIGNED && settings.intervalMinutes > 60
            },
            lastMessageIndex = settings.lastMessageIndex?.takeIf { it in ReminderMessages.all.indices },
            nextScheduledAtEpochMillis = settings.nextScheduledAtEpochMillis?.takeIf { it >= 0 },
            vibrationIntensity = settings.vibrationIntensity,
        )

        dataStore.edit { preferences ->
            preferences[ENABLED] = validated.enabled
            preferences[START_TIME] = validated.window.start.toString()
            preferences[END_TIME] = validated.window.endExclusive.toString()
            preferences[REMINDER_MODE] = validated.reminderMode.name
            preferences[INTERVAL_MINUTES] = validated.intervalMinutes
            validated.alignmentAnchorAtEpochMillis?.let {
                preferences[ALIGNMENT_ANCHOR_AT_EPOCH_MILLIS] = it
            } ?: preferences.remove(ALIGNMENT_ANCHOR_AT_EPOCH_MILLIS)
            validated.lastMessageIndex?.let { preferences[LAST_MESSAGE_INDEX] = it }
                ?: preferences.remove(LAST_MESSAGE_INDEX)
            validated.nextScheduledAtEpochMillis?.let { preferences[NEXT_SCHEDULED_AT_EPOCH_MILLIS] = it }
                ?: preferences.remove(NEXT_SCHEDULED_AT_EPOCH_MILLIS)
            preferences[VIBRATION_INTENSITY] = validated.vibrationIntensity.name
        }
    }

    private fun readSettings(preferences: Preferences): ReminderSettings {
        val defaults = ReminderSettings()
        val enabled = preferences.booleanValueOrNull(ENABLED) ?: defaults.enabled
        val start = preferences.stringValueOrNull(START_TIME).parseOrDefault(defaults.window.start)
        val end = preferences.stringValueOrNull(END_TIME).parseOrDefault(defaults.window.endExclusive)
        val reminderMode = preferences.stringValueOrNull(REMINDER_MODE)
            ?.let { stored -> ReminderMode.entries.firstOrNull { it.name == stored } }
            ?: ReminderMode.ALIGNED
        val storedInterval = preferences.intValueOrNull(INTERVAL_MINUTES)
        val rawInterval = when {
            storedInterval != null && storedInterval in 1..120 -> storedInterval
            storedInterval != null && storedInterval in 125..180 && storedInterval % 5 == 0 -> 120
            else -> defaults.intervalMinutes
        }
        val interval = reminderMode.normalize(rawInterval)
        val alignmentAnchorAt = preferences.longValueOrNull(ALIGNMENT_ANCHOR_AT_EPOCH_MILLIS)
            ?.takeIf { it >= 0 && reminderMode == ReminderMode.ALIGNED && interval > 60 }
        val lastMessageIndex = preferences.intValueOrNull(LAST_MESSAGE_INDEX)
            ?.takeIf { it in ReminderMessages.all.indices }
        val nextScheduledAt = preferences.longValueOrNull(NEXT_SCHEDULED_AT_EPOCH_MILLIS)?.takeIf { it >= 0 }
        val vibrationIntensity = preferences.stringValueOrNull(VIBRATION_INTENSITY)
            ?.let { stored -> VibrationIntensity.entries.firstOrNull { it.name == stored } }
            ?: defaults.vibrationIntensity

        return runCatching {
            ReminderSettings(
                enabled = enabled,
                window = TimeWindow(start, end),
                reminderMode = reminderMode,
                intervalMinutes = interval,
                alignmentAnchorAtEpochMillis = alignmentAnchorAt,
                lastMessageIndex = lastMessageIndex,
                nextScheduledAtEpochMillis = nextScheduledAt,
                vibrationIntensity = vibrationIntensity,
            )
        }.getOrElse {
            ReminderSettings(enabled = enabled, vibrationIntensity = vibrationIntensity)
        }
    }

    private fun Preferences.booleanValueOrNull(key: Preferences.Key<Boolean>): Boolean? =
        try {
            this[key]
        } catch (_: ClassCastException) {
            null
        }

    private fun Preferences.stringValueOrNull(key: Preferences.Key<String>): String? =
        try {
            this[key]
        } catch (_: ClassCastException) {
            null
        }

    private fun Preferences.intValueOrNull(key: Preferences.Key<Int>): Int? =
        try {
            this[key]
        } catch (_: ClassCastException) {
            null
        }

    private fun Preferences.longValueOrNull(key: Preferences.Key<Long>): Long? =
        try {
            this[key]
        } catch (_: ClassCastException) {
            null
        }

    private fun String?.parseOrDefault(default: LocalTime): LocalTime =
        this?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: default

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val START_TIME = stringPreferencesKey("start_time")
        val END_TIME = stringPreferencesKey("end_time")
        val REMINDER_MODE = stringPreferencesKey("reminder_mode")
        val INTERVAL_MINUTES = intPreferencesKey("interval_minutes")
        val ALIGNMENT_ANCHOR_AT_EPOCH_MILLIS = longPreferencesKey("alignment_anchor_at_epoch_millis")
        val LAST_MESSAGE_INDEX = intPreferencesKey("last_message_index")
        val NEXT_SCHEDULED_AT_EPOCH_MILLIS = longPreferencesKey("next_scheduled_at_epoch_millis")
        val VIBRATION_INTENSITY = stringPreferencesKey("vibration_intensity")
    }
}
