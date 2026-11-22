package com.tracker.app.domain.parser

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToLong

data class ParsedOneLiner(
    val amountPaise: Long,
    val text: String,
    val timestampMs: Long,
    val hasExplicitDate: Boolean
)

/**
 * Parses quick natural-language expense one-liners:
 * - "coffee 120"
 * - "120 coffee"
 * - "uber 340 yesterday"
 * - "₹1.2k rent"
 * - "lunch 250 on 12 nov"
 */
object OneLinerParser {

    private val monthMap = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )

    private val explicitDateMonthNameRegex = Regex(
        """(?i)\b(?:on\s+)?(\d{1,2})(?:st|nd|rd|th)?\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?:\s+(\d{4}))?\b"""
    )
    private val explicitDateMonthFirstRegex = Regex(
        """(?i)\b(?:on\s+)?(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\s+(\d{1,2})(?:st|nd|rd|th)?(?:\s+(\d{4}))?\b"""
    )
    private val slashDateRegex = Regex("""(?i)\b(?:on\s+)?(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?\b""")
    private val daysAgoRegex = Regex("""(?i)\b(\d{1,2})\s+days?\s+ago\b""")
    private val yesterdayRegex = Regex("""(?i)\b(?:yesterday|ystrday)\b""")
    private val todayRegex = Regex("""(?i)\btoday\b""")

    private val amountRegex = Regex(
        """(?i)(?:^|\s)(?:₹|rs\.?|inr)?\s*(\d+(?:,\d+)*(?:\.\d{1,2})?)\s*([kK])?(?=\s|$)"""
    )
    private val attachedCurrencyAmountRegex = Regex(
        """(?i)(?:₹|rs\.?|inr)\s*(\d+(?:,\d+)*(?:\.\d{1,2})?)\s*([kK])?"""
    )

    fun parse(
        input: String,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedOneLiner? {
        val raw = input.trim()
        if (raw.isEmpty()) return null

        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val (dateAdjustedZdt, withoutDate, hasDate) = extractDate(raw, nowZdt)

        val amountMatch = attachedCurrencyAmountRegex.find(withoutDate)
            ?: amountRegex.find(withoutDate)
            ?: return null

        val numStr = amountMatch.groupValues[1].replace(",", "")
        val baseValue = numStr.toDoubleOrNull() ?: return null
        val multiplier = if (amountMatch.groupValues[2].equals("k", ignoreCase = true)) 1000.0 else 1.0
        val amountPaise = (baseValue * multiplier * 100.0).roundToLong()
        if (amountPaise <= 0L) return null

        val cleanedText = withoutDate
            .removeRange(amountMatch.range)
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('-', ',', '.', ':')
            .trim()

        val displayText = if (cleanedText.isNotEmpty()) {
            cleanedText.replaceFirstChar { it.uppercaseChar() }
        } else {
            ""
        }

        return ParsedOneLiner(
            amountPaise = amountPaise,
            text = displayText,
            timestampMs = dateAdjustedZdt.toInstant().toEpochMilli(),
            hasExplicitDate = hasDate
        )
    }

    private data class DateExtraction(
        val dateTime: ZonedDateTime,
        val remainingText: String,
        val hasExplicitDate: Boolean
    )

    private fun extractDate(text: String, now: ZonedDateTime): DateExtraction {
        val today = now.toLocalDate()
        val timeOfDay: LocalTime = now.toLocalTime()

        yesterdayRegex.find(text)?.let { match ->
            val targetDate = today.minusDays(1)
            return DateExtraction(
                dateTime = ZonedDateTime.of(targetDate, timeOfDay, now.zone),
                remainingText = text.removeRange(match.range).trim(),
                hasExplicitDate = true
            )
        }

        todayRegex.find(text)?.let { match ->
            return DateExtraction(
                dateTime = now,
                remainingText = text.removeRange(match.range).trim(),
                hasExplicitDate = true
            )
        }

        daysAgoRegex.find(text)?.let { match ->
            val days = match.groupValues[1].toLongOrNull()
            if (days != null && days in 0..365) {
                return DateExtraction(
                    dateTime = ZonedDateTime.of(today.minusDays(days), timeOfDay, now.zone),
                    remainingText = text.removeRange(match.range).trim(),
                    hasExplicitDate = true
                )
            }
        }

        explicitDateMonthNameRegex.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = monthMap[match.groupValues[2].lowercase()]
            val year = match.groupValues[3].toIntOrNull()
            val resolved = resolveMonthDay(day, month, year, today)
            if (resolved != null) {
                return DateExtraction(
                    dateTime = ZonedDateTime.of(resolved, timeOfDay, now.zone),
                    remainingText = text.removeRange(match.range).trim(),
                    hasExplicitDate = true
                )
            }
        }

        explicitDateMonthFirstRegex.find(text)?.let { match ->
            val month = monthMap[match.groupValues[1].lowercase()]
            val day = match.groupValues[2].toIntOrNull()
            val year = match.groupValues[3].toIntOrNull()
            val resolved = resolveMonthDay(day, month, year, today)
            if (resolved != null) {
                return DateExtraction(
                    dateTime = ZonedDateTime.of(resolved, timeOfDay, now.zone),
                    remainingText = text.removeRange(match.range).trim(),
                    hasExplicitDate = true
                )
            }
        }

        slashDateRegex.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = match.groupValues[2].toIntOrNull()
            val rawYear = match.groupValues[3].toIntOrNull()
            val year = when {
                rawYear == null -> null
                rawYear < 100 -> 2000 + rawYear
                else -> rawYear
            }
            val resolved = resolveMonthDay(day, month, year, today)
            if (resolved != null) {
                return DateExtraction(
                    dateTime = ZonedDateTime.of(resolved, timeOfDay, now.zone),
                    remainingText = text.removeRange(match.range).trim(),
                    hasExplicitDate = true
                )
            }
        }

        return DateExtraction(now, text, false)
    }

    private fun resolveMonthDay(
        day: Int?,
        month: Int?,
        explicitYear: Int?,
        today: LocalDate
    ): LocalDate? {
        if (day == null || month == null || month !in 1..12) return null
        val targetYear = explicitYear ?: today.year
        val ym = YearMonth.of(targetYear, month)
        if (day !in 1..ym.lengthOfMonth()) return null
        var candidate = LocalDate.of(targetYear, month, day)
        // If user typed "on 12 nov" during January, assume previous year's Nov
        if (explicitYear == null && candidate.isAfter(today.plusDays(7))) {
            val prevYm = YearMonth.of(targetYear - 1, month)
            if (day <= prevYm.lengthOfMonth()) {
                candidate = LocalDate.of(targetYear - 1, month, day)
            }
        }
        return candidate
    }
}
