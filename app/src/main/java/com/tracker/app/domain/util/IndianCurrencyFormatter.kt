package com.tracker.app.domain.util

import kotlin.math.abs

/**
 * Formats paise (Long) into Indian rupee strings like ₹1,23,456.00 or ₹1,23,456.
 */
object IndianCurrencyFormatter {

    fun format(
        amountPaise: Long,
        showDecimals: Boolean = true,
        includeSymbol: Boolean = true,
        isMasked: Boolean = false
    ): String {
        if (isMasked) {
            return if (includeSymbol) "₹ ••••" else "••••"
        }
        val negative = amountPaise < 0
        val absPaise = abs(amountPaise)
        val rupees = absPaise / 100
        val paise = (absPaise % 100).toInt()

        val formattedRupees = formatIndianGrouping(rupees)
        val prefix = buildString {
            if (negative) append("-")
            if (includeSymbol) append("₹")
        }

        return if (showDecimals || paise != 0) {
            val decimals = paise.toString().padStart(2, '0')
            "$prefix$formattedRupees.$decimals"
        } else {
            "$prefix$formattedRupees"
        }
    }

    fun formatCompact(amountPaise: Long, isMasked: Boolean = false): String {
        if (isMasked) return "₹••••"
        val negative = amountPaise < 0
        val absRupees = abs(amountPaise) / 100.0
        val sign = if (negative) "-" else ""
        return when {
            absRupees >= 1_00_000 -> {
                val lakhs = absRupees / 1_00_000.0
                "${sign}₹${trimTrailingZero(lakhs)}L"
            }
            absRupees >= 1_000 && (abs(amountPaise) % 100_000L == 0L) -> {
                val k = (absRupees / 1_000.0).toInt()
                "${sign}₹${k}k"
            }
            else -> format(
                amountPaise = amountPaise,
                showDecimals = abs(amountPaise) % 100L != 0L,
                includeSymbol = true,
                isMasked = false
            )
        }
    }

    fun formatIndianGrouping(number: Long): String {
        val digits = number.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val groupedRest = StringBuilder()
        var count = 0
        for (i in rest.length - 1 downTo 0) {
            groupedRest.append(rest[i])
            count++
            if (count == 2 && i != 0) {
                groupedRest.append(',')
                count = 0
            }
        }
        return "${groupedRest.reverse()},$lastThree"
    }

    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim()
            .replace("₹", "")
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        val value = cleaned.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        return Math.round(value * 100.0)
    }

    private fun trimTrailingZero(value: Double): String {
        val formatted = String.format(java.util.Locale.US, "%.1f", value)
        return if (formatted.endsWith(".0")) formatted.dropLast(2) else formatted
    }
}
