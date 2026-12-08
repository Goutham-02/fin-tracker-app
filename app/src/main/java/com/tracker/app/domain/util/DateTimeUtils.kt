package com.tracker.app.domain.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

object DateTimeUtils {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    private val monthOnlyFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
    private val dateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val dayHeaderFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
    private val fullDateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)
    private val yearMonthKeyFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.ENGLISH)
    private val backupFileTimestampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ENGLISH)

    fun currentYearMonth(): YearMonth = YearMonth.now(zone)

    fun monthBoundsMillis(yearMonth: YearMonth): Pair<Long, Long> {
        val start = yearMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = yearMonth.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    fun todayBoundsMillis(): Pair<Long, Long> {
        val today = LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    fun monthKey(yearMonth: YearMonth): String = yearMonth.format(yearMonthKeyFormatter)

    fun formatMonthChip(yearMonth: YearMonth): String {
        val now = YearMonth.now(zone)
        return if (yearMonth.year == now.year) {
            yearMonth.format(monthOnlyFormatter)
        } else {
            yearMonth.format(monthYearFormatter)
        }
    }

    fun formatDate(timestampMs: Long): String {
        return Instant.ofEpochMilli(timestampMs).atZone(zone).format(dateFormatter)
    }

    fun formatTime(timestampMs: Long): String {
        return Instant.ofEpochMilli(timestampMs).atZone(zone).format(timeFormatter)
    }

    fun toUtcDateMillis(timestampMs: Long, zoneId: ZoneId = zone): Long {
        val localDate = Instant.ofEpochMilli(timestampMs).atZone(zoneId).toLocalDate()
        return localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }

    fun withUpdatedDate(timestampMs: Long, utcDateMillis: Long, zoneId: ZoneId = zone): Long {
        val pickedDate = Instant.ofEpochMilli(utcDateMillis).atZone(ZoneOffset.UTC).toLocalDate()
        val existingTime = Instant.ofEpochMilli(timestampMs).atZone(zoneId).toLocalTime()
        return ZonedDateTime.of(pickedDate, existingTime, zoneId).toInstant().toEpochMilli()
    }

    fun withUpdatedTime(timestampMs: Long, hour: Int, minute: Int, zoneId: ZoneId = zone): Long {
        val existingDate = Instant.ofEpochMilli(timestampMs).atZone(zoneId).toLocalDate()
        val pickedTime = LocalTime.of(hour, minute)
        return ZonedDateTime.of(existingDate, pickedTime, zoneId).toInstant().toEpochMilli()
    }

    fun formatFullDateTime(timestampMs: Long): String {
        return Instant.ofEpochMilli(timestampMs).atZone(zone).format(fullDateTimeFormatter)
    }

    fun formatBackupTimestamp(timestampMs: Long = System.currentTimeMillis()): String {
        return Instant.ofEpochMilli(timestampMs).atZone(zone).format(backupFileTimestampFormatter)
    }

    fun formatDayHeader(timestampMs: Long): String {
        val date = Instant.ofEpochMilli(timestampMs).atZone(zone).toLocalDate()
        val today = LocalDate.now(zone)
        return when (date) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> date.format(dayHeaderFormatter)
        }
    }

    fun localDateOf(timestampMs: Long): LocalDate {
        return Instant.ofEpochMilli(timestampMs).atZone(zone).toLocalDate()
    }

    fun greeting(userName: String = ""): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val base = when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
        val clean = userName.trim()
        return if (clean.isNotEmpty()) "$base, $clean" else base
    }
}
