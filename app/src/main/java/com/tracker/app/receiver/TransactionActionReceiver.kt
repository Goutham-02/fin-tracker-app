package com.tracker.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.tracker.app.TrackerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TransactionActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_UNDO_TX) return
        val txId = intent.getLongExtra(EXTRA_TX_ID, -1L)
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        if (txId <= 0L) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val container = (appContext as TrackerApplication).container

        CoroutineScope(Dispatchers.IO).launch {
            try {
                container.transactionRepository.deleteTransaction(txId)
                if (notifId > 0) {
                    NotificationManagerCompat.from(appContext).cancel(notifId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_UNDO_TX = "com.tracker.app.action.UNDO_TX"
        const val EXTRA_TX_ID = "extra_tx_id"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
