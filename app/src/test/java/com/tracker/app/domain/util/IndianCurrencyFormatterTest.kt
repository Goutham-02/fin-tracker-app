package com.tracker.app.domain.util

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class IndianCurrencyFormatterTest {

    @Test
    fun formatsIndianGroupingCorrectly() {
        assertThat(IndianCurrencyFormatter.format(12_345_600L)).isEqualTo("₹1,23,456.00")
        assertThat(IndianCurrencyFormatter.format(50_000L, showDecimals = false)).isEqualTo("₹500")
        assertThat(IndianCurrencyFormatter.format(1_00_00_000L, showDecimals = false)).isEqualTo("₹1,00,000")
        assertThat(IndianCurrencyFormatter.format(12_345_678L)).isEqualTo("₹1,23,456.78")
    }

    @Test
    fun masksWhenPrivacyModeEnabled() {
        assertThat(IndianCurrencyFormatter.format(50_000L, isMasked = true)).isEqualTo("₹ ••••")
        assertThat(IndianCurrencyFormatter.formatCompact(50_000L, isMasked = true)).isEqualTo("₹••••")
    }
}
