package com.dreamcheck.assistant.data.db

import androidx.room.TypeConverter
import com.dreamcheck.assistant.domain.DiagnosticType
import java.time.Instant
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun instantToEpochMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun epochMillisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun localDateToIso(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun isoToLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun diagnosticTypeToString(value: DiagnosticType?): String? = value?.name

    @TypeConverter
    fun stringToDiagnosticType(value: String?): DiagnosticType? = value?.let(DiagnosticType::valueOf)
}
