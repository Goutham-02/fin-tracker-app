package com.tracker.app.domain.util

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class DateTimeUtilsTest {

    @Test
    fun withUpdatedDate_preservesTimeOfDay() {
        val zone = ZoneId.of("Asia/Kolkata")
        val initial = ZonedDateTime.of(2026, 12, 8, 14, 26, 0, 0, zone).toInstant().toEpochMilli()
        val newDateUtc = LocalDate.of(2026, 11, 20).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        val updated = DateTimeUtils.withUpdatedDate(initial, newDateUtc, zone)
        val updatedZdt = java.time.Instant.ofEpochMilli(updated).atZone(zone)

        assertThat(updatedZdt.toLocalDate()).isEqualTo(LocalDate.of(2026, 11, 20))
        assertThat(updatedZdt.toLocalTime()).isEqualTo(LocalTime.of(14, 26))
    }

    @Test
    fun withUpdatedTime_preservesDate() {
        val zone = ZoneId.of("Asia/Kolkata")
        val initial = ZonedDateTime.of(2026, 12, 8, 14, 26, 0, 0, zone).toInstant().toEpochMilli()

        val updated = DateTimeUtils.withUpdatedTime(initial, 9, 15, zone)
        val updatedZdt = java.time.Instant.ofEpochMilli(updated).atZone(zone)

        assertThat(updatedZdt.toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 8))
        assertThat(updatedZdt.toLocalTime()).isEqualTo(LocalTime.of(9, 15))
    }
}
