package com.tracker.app.notification

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.tracker.app.R
import com.tracker.app.widget.WidgetSnapshot
import com.tracker.app.widget.WidgetUpdater
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationAndWidgetTest {

    @Test
    fun persistentChannelIsMinimizedAndSilent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)

        NotificationHelper.ensureChannels(context)

        val channel = manager.getNotificationChannel(NotificationHelper.CHANNEL_PERSISTENT)
        assertThat(channel).isNotNull()
        assertThat(channel.importance).isEqualTo(NotificationManager.IMPORTANCE_LOW)
        assertThat(channel.sound).isNull()
        assertThat(channel.canShowBadge()).isFalse()

        val notif = NotificationHelper.buildPersistentNotification(
            context = context,
            todaySpentPaise = 42_500L,
            privacyMode = false,
            lastQuickReplyConfirmation = "Added ₹120 · Coffee"
        )
        assertThat(notif.flags and Notification.FLAG_ONGOING_EVENT).isNotEqualTo(0)
        assertThat(notif.extras.getCharSequenceArray(NotificationCompat.EXTRA_REMOTE_INPUT_HISTORY)).isNull()
        assertThat(notif.extras.getString(Notification.EXTRA_TITLE)).contains("425")
    }

    @Test
    fun todayWidgetAppliesAmountsAndPrivacyMask() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = FrameLayout(context)

        val normalViews = WidgetUpdater.buildTodaySpendViews(
            context = context,
            appWidgetId = 1,
            snapshot = WidgetSnapshot(
                monthLabel = "December",
                todaySpentPaise = 34_000L,
                monthSpentPaise = 1_250_000L,
                budgetLimitPaise = 2_000_000L,
                pendingReviewCount = 0,
                privacyMode = false
            )
        ).apply(context, container)

        val amountTv = normalViews.findViewById<TextView>(R.id.widget_today_amount)
        val subtitleTv = normalViews.findViewById<TextView>(R.id.widget_today_subtitle)
        assertThat(amountTv.text.toString()).isEqualTo("₹340")
        assertThat(subtitleTv.text.toString()).contains("December ₹12,500")
        assertThat(subtitleTv.text.toString()).contains("₹7,500 left")

        val maskedViews = WidgetUpdater.buildTodaySpendViews(
            context = context,
            appWidgetId = 2,
            snapshot = WidgetSnapshot(
                monthLabel = "December",
                todaySpentPaise = 34_000L,
                monthSpentPaise = 1_250_000L,
                budgetLimitPaise = 2_000_000L,
                pendingReviewCount = 0,
                privacyMode = true
            )
        ).apply(context, container)

        assertThat(maskedViews.findViewById<TextView>(R.id.widget_today_amount).text.toString())
            .isEqualTo("₹ ••••")
    }

    @Test
    fun monthlyWidgetShowsBudgetProgressAndReviewBadge() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = FrameLayout(context)

        val views = WidgetUpdater.buildMonthlyOverviewViews(
            context = context,
            appWidgetId = 10,
            snapshot = WidgetSnapshot(
                monthLabel = "December",
                todaySpentPaise = 50_000L,
                monthSpentPaise = 1_500_000L,
                budgetLimitPaise = 2_000_000L,
                pendingReviewCount = 3,
                privacyMode = false
            )
        ).apply(context, container)

        assertThat(views.findViewById<TextView>(R.id.widget_monthly_title).text.toString())
            .isEqualTo("Spent in December")
        assertThat(views.findViewById<TextView>(R.id.widget_monthly_amount).text.toString())
            .isEqualTo("₹15,000")
        assertThat(views.findViewById<TextView>(R.id.widget_monthly_today).text.toString())
            .isEqualTo("Today ₹500")
        assertThat(views.findViewById<TextView>(R.id.widget_monthly_budget_status).text.toString())
            .isEqualTo("₹5,000 left")

        val reviewPill = views.findViewById<TextView>(R.id.widget_monthly_review_pill)
        assertThat(reviewPill.visibility).isEqualTo(View.VISIBLE)
        assertThat(reviewPill.text.toString()).isEqualTo("3 to review")

        val progress = views.findViewById<ProgressBar>(R.id.widget_monthly_progress)
        assertThat(progress.visibility).isEqualTo(View.VISIBLE)
        assertThat(progress.progress).isEqualTo(75)
    }
}
