package com.tracker.app.domain.categorizer

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MerchantCleanerTest {

    @Test
    fun cleansSwiggyBangaloreStoreString() {
        assertThat(MerchantCleaner.clean("SWIGGY*BLR 8827")).isEqualTo("Swiggy")
    }

    @Test
    fun cleansUpiVpaAndGatewayPrefix() {
        assertThat(MerchantCleaner.clean("UPI-ZOMATO-123456@okicici")).isEqualTo("Zomato")
        assertThat(MerchantCleaner.clean("RAZ*BIGBASKET")).isEqualTo("BigBasket")
        assertThat(MerchantCleaner.clean("PAYTM*UBER INDIA")).isEqualTo("Uber")
    }

    @Test
    fun preservesReadableMultiWordMerchant() {
        assertThat(MerchantCleaner.clean("BLUE TOKAI COFFEE BLR 421")).isEqualTo("Blue Tokai Coffee")
    }
}
