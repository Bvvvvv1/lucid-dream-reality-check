package com.dreamcheck.assistant.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dreamcheck.assistant.domain.ReminderMode
import com.dreamcheck.assistant.domain.ReminderSettings
import com.dreamcheck.assistant.domain.TimeWindow
import com.dreamcheck.assistant.domain.VibrationIntensity
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRepositoryTest {
    @Test
    fun `missing mode migrates to aligned and normalizes legacy interval`() = runTest {
        val dataStore = newPreferencesDataStore()
        dataStore.edit { preferences ->
            preferences[intPreferencesKey("interval_minutes")] = 17
            preferences[longPreferencesKey("alignment_anchor_at_epoch_millis")] = 1_784_342_400_000L
        }

        val settings = DataStoreSettingsRepository(dataStore).settings.first()

        assertEquals(ReminderMode.ALIGNED, settings.reminderMode)
        assertEquals(15, settings.intervalMinutes)
        assertEquals(null, settings.alignmentAnchorAtEpochMillis)
    }

    @Test
    fun `mode and long interval anchor round trip`() = runTest {
        val repository = DataStoreSettingsRepository(newPreferencesDataStore())
        val expected = ReminderSettings(
            enabled = true,
            reminderMode = ReminderMode.ALIGNED,
            intervalMinutes = 90,
            alignmentAnchorAtEpochMillis = 1_784_342_400_000L,
        )

        repository.update(expected)

        assertEquals(expected, repository.settings.first())
    }

    @Test
    fun `continuous mode preserves seventeen minutes`() = runTest {
        val dataStore = newPreferencesDataStore()
        dataStore.edit { preferences ->
            preferences[stringPreferencesKey("reminder_mode")] = ReminderMode.CONTINUOUS.name
            preferences[intPreferencesKey("interval_minutes")] = 17
        }

        val settings = DataStoreSettingsRepository(dataStore).settings.first()

        assertEquals(ReminderMode.CONTINUOUS, settings.reminderMode)
        assertEquals(17, settings.intervalMinutes)
    }

    @Test
    fun `unknown mode falls back to aligned policy`() = runTest {
        val dataStore = newPreferencesDataStore()
        dataStore.edit { preferences ->
            preferences[stringPreferencesKey("reminder_mode")] = "RANDOM"
            preferences[intPreferencesKey("interval_minutes")] = 11
        }

        val settings = DataStoreSettingsRepository(dataStore).settings.first()

        assertEquals(ReminderMode.ALIGNED, settings.reminderMode)
        assertEquals(10, settings.intervalMinutes)
    }

    @Test
    fun `round trips every reminder setting field`() = runTest {
        val repository = DataStoreSettingsRepository(newPreferencesDataStore())
        val expected = ReminderSettings(
            enabled = true,
            window = TimeWindow(LocalTime.of(22, 30), LocalTime.of(6, 15)),
            intervalMinutes = 30,
            lastMessageIndex = 7,
            nextScheduledAtEpochMillis = 1_746_576_000_000L,
            vibrationIntensity = VibrationIntensity.STRONG,
        )

        repository.update(expected)

        assertEquals(expected, repository.settings.first())
    }

    @Test
    fun `vibration intensity round trips and missing value defaults to medium`() = runTest {
        val repository = DataStoreSettingsRepository(newPreferencesDataStore())

        assertEquals(VibrationIntensity.MEDIUM, repository.settings.first().vibrationIntensity)

        repository.update(
            ReminderSettings(vibrationIntensity = VibrationIntensity.STRONG),
        )

        assertEquals(VibrationIntensity.STRONG, repository.settings.first().vibrationIntensity)
    }

    @Test
    fun `unknown vibration intensity falls back to medium`() = runTest {
        val dataStore = newPreferencesDataStore()
        dataStore.edit { preferences ->
            preferences[stringPreferencesKey("vibration_intensity")] = "MAXIMUM"
        }

        assertEquals(
            VibrationIntensity.MEDIUM,
            DataStoreSettingsRepository(dataStore).settings.first().vibrationIntensity,
        )
    }

    @Test
    fun `corrupt and out of range persisted values fall back safely`() = runTest {
        val dataStore = newPreferencesDataStore()
        dataStore.edit { preferences ->
            preferences[booleanPreferencesKey("enabled")] = true
            preferences[stringPreferencesKey("start_time")] = "not-a-local-time"
            preferences[stringPreferencesKey("end_time")] = "09:00"
            preferences[intPreferencesKey("interval_minutes")] = 0
            preferences[intPreferencesKey("last_message_index")] = 50
            preferences[longPreferencesKey("next_scheduled_at_epoch_millis")] = -1L
        }

        val settings = DataStoreSettingsRepository(dataStore).settings.first()

        assertEquals(ReminderSettings(enabled = true), settings)
    }

    @Test
    fun `legacy interval above the new maximum is capped without losing other settings`() = runTest {
        val dataStore = newPreferencesDataStore()
        dataStore.edit { preferences ->
            preferences[booleanPreferencesKey("enabled")] = true
            preferences[stringPreferencesKey("start_time")] = "08:30"
            preferences[stringPreferencesKey("end_time")] = "23:15"
            preferences[intPreferencesKey("interval_minutes")] = 180
        }

        val settings = DataStoreSettingsRepository(dataStore).settings.first()

        assertEquals(true, settings.enabled)
        assertEquals(TimeWindow(LocalTime.of(8, 30), LocalTime.of(23, 15)), settings.window)
        assertEquals(120, settings.intervalMinutes)
    }

    @Test
    fun `wrongly typed persisted values fall back safely`() = runTest {
        val dataStore = newPreferencesDataStore()
        dataStore.edit { preferences ->
            preferences[stringPreferencesKey("enabled")] = "true"
            preferences[intPreferencesKey("start_time")] = 900
            preferences[stringPreferencesKey("interval_minutes")] = "30"
            preferences[stringPreferencesKey("last_message_index")] = "7"
            preferences[stringPreferencesKey("next_scheduled_at_epoch_millis")] = "1746576000000"
        }

        assertEquals(ReminderSettings(), DataStoreSettingsRepository(dataStore).settings.first())
    }
    private fun TestScope.newPreferencesDataStore() = PreferenceDataStoreFactory.create(
        scope = backgroundScope,
        produceFile = { File.createTempFile("reminder-settings", ".preferences_pb").also { it.delete() } },
    )
}
