package app.ledger.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import app.ledger.LedgerApp
import app.ledger.notif.ReasonNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Receives live incoming SMS only. The raw message body is parsed in memory and never stored. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val first = messages.firstOrNull() ?: return
        val sender = first.originatingAddress ?: return
        if (!SmsParser.looksLikeBankSender(sender)) return

        val body = messages.joinToString("") { it.messageBody ?: "" }
        val timestamp = first.timestampMillis
        val appContext = context.applicationContext
        val repo = (appContext as LedgerApp).repository

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                repo.ingestSms(sender, body, timestamp)?.let { ReasonNotifier.post(appContext, it) }
            } finally {
                pending.finish()
            }
        }
    }
}
