package com.tracker.app.worker

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDateTime

class NightlyReviewSchedulerTest {

    @Test
    fun schedulesSameDayWhenTargetTimeIsLater() {
        val now = LocalDateTime.of(2026, 12, 1, 18, 0)
        val delayMs = NightlyReviewScheduler.computeInitialDelayMillis(21, 30, now)
        assertThat(delayMs).isEqualTo(12_600_000L)
    }

    @Test
    fun schedulesNextDayWhenTargetTimePassed() {
        val now = LocalDateTime.of(2026, 12, 1, 22, 0)
        val delayMs = NightlyReviewScheduler.computeInitialDelayMillis(21, 30, now)
        assertThat(delayMs).isEqualTo(84_600_000L)
    }
}
