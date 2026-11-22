package com.tracker.app.domain.parser

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class OneLinerParserTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    // Fixed reference time: 2026-12-01T18:30:00+05:30
    private val fixedNow = ZonedDateTime.of(2026, 12, 1, 18, 30, 0, 0, zone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun parsesItemThenAmount() {
        val result = OneLinerParser.parse("coffee 120", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(12_000L)
        assertThat(result.text).isEqualTo("Coffee")
        assertThat(result.timestampMs).isEqualTo(fixedNow)
        assertThat(result.hasExplicitDate).isFalse()
    }

    @Test
    fun parsesAmountThenItem() {
        val result = OneLinerParser.parse("120 coffee", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(12_000L)
        assertThat(result.text).isEqualTo("Coffee")
    }

    @Test
    fun parsesYesterdayDate() {
        val result = OneLinerParser.parse("uber 340 yesterday", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(34_000L)
        assertThat(result.text).isEqualTo("Uber")
        assertThat(result.hasExplicitDate).isTrue()
        val date = Instant.ofEpochMilli(result.timestampMs).atZone(zone).toLocalDate()
        assertThat(date).isEqualTo(LocalDate.of(2026, 11, 30))
    }

    @Test
    fun parsesRupeeSymbolAndKSuffix() {
        val result = OneLinerParser.parse("₹1.2k rent", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(120_000L)
        assertThat(result.text).isEqualTo("Rent")
    }

    @Test
    fun parsesUppercaseKSuffixAndRsPrefix() {
        val result = OneLinerParser.parse("rs 2.5K groceries", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(250_000L)
        assertThat(result.text).isEqualTo("Groceries")
    }

    @Test
    fun parsesExplicitOnDayMonth() {
        val result = OneLinerParser.parse("lunch 250 on 12 nov", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(25_000L)
        assertThat(result.text).isEqualTo("Lunch")
        assertThat(result.hasExplicitDate).isTrue()
        val date = Instant.ofEpochMilli(result.timestampMs).atZone(zone).toLocalDate()
        assertThat(date).isEqualTo(LocalDate.of(2026, 11, 12))
    }

    @Test
    fun parsesCommaAmountAndDecimals() {
        val result = OneLinerParser.parse("1,234.50 electricity bill", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(123_450L)
        assertThat(result.text).isEqualTo("Electricity bill")
    }

    @Test
    fun parsesDaysAgo() {
        val result = OneLinerParser.parse("metro 60 3 days ago", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(6_000L)
        assertThat(result.text).isEqualTo("Metro")
        val date = Instant.ofEpochMilli(result.timestampMs).atZone(zone).toLocalDate()
        assertThat(date).isEqualTo(LocalDate.of(2026, 11, 28))
    }

    @Test
    fun parsesTodayExplicitly() {
        val result = OneLinerParser.parse("chai 20 today", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(2_000L)
        assertThat(result.text).isEqualTo("Chai")
        assertThat(result.hasExplicitDate).isTrue()
    }

    @Test
    fun parsesSlashDate() {
        val result = OneLinerParser.parse("dinner 850 on 15/11", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(85_000L)
        assertThat(result.text).isEqualTo("Dinner")
        val date = Instant.ofEpochMilli(result.timestampMs).atZone(zone).toLocalDate()
        assertThat(date).isEqualTo(LocalDate.of(2026, 11, 15))
    }

    @Test
    fun parsesMonthFirstDate() {
        val result = OneLinerParser.parse("nov 5 flight 4.5k", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(450_000L)
        assertThat(result.text).isEqualTo("Flight")
        val date = Instant.ofEpochMilli(result.timestampMs).atZone(zone).toLocalDate()
        assertThat(date).isEqualTo(LocalDate.of(2026, 11, 5))
    }

    @Test
    fun parsesAmountOnlyInput() {
        val result = OneLinerParser.parse("450", fixedNow, zone)
        assertThat(result).isNotNull()
        assertThat(result!!.amountPaise).isEqualTo(45_000L)
        assertThat(result.text).isEmpty()
    }

    @Test
    fun rejectsZeroOrTextWithoutAmount() {
        assertThat(OneLinerParser.parse("coffee")).isNull()
        assertThat(OneLinerParser.parse("coffee 0")).isNull()
        assertThat(OneLinerParser.parse("   ")).isNull()
    }
}
