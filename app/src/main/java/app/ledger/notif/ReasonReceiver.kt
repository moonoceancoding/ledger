package app.ledger.notif

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import app.ledger.LedgerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Handles the inline "Add reason" reply and the "Not a transaction" button. */
class ReasonReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ReasonNotifier.EXTRA_ID, -1L)
        if (id < 0) return
        val reason = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(ReasonNotifier.KEY_REASON)?.toString()?.trim()
        val appContext = context.applicationContext
        val repo = (appContext as LedgerApp).repository

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ReasonNotifier.ACTION_REPLY -> if (!reason.isNullOrEmpty()) repo.confirmWithReason(id, reason)
                    ReasonNotifier.ACTION_REJECT -> repo.rejectById(id)
                }
            } finally {
                NotificationManagerCompat.from(appContext).cancel(id.toInt())
                pending.finish()
            }
        }
    }
}
