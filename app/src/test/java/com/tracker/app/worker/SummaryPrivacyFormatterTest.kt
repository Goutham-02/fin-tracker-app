package com.tracker.app.worker

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SummaryPrivacyFormatterTest {
    @Test
    fun privacyModeHidesAmountsAndCategoryNamesFromNotifications() {
        val content = "Spent ₹1,234 · Dining up 20% · Upcoming: Gym"

        val masked = SummaryPrivacyFormatter.body(privacyMode = true, fullBody = content)

        assertThat(masked).doesNotContain("₹1,234")
        assertThat(masked).doesNotContain("Dining")
        assertThat(masked).doesNotContain("Gym")
    }
}
