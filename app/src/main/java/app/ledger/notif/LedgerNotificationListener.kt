package app.ledger.notif

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.ledger.LedgerApp
import app.ledger.data.TxSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reads notifications ONLY from the payment and bank apps listed below. Notification text is parsed
 * in memory; the text itself is never stored. Edit WATCHED to add or remove apps.
 */
class LedgerNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val label = WATCHED[sbn.packageName] ?: return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val text = "$title $body".trim()
        if (text.isEmpty()) return

        val appContext = applicationContext
        val repo = (appContext as LedgerApp).repository
        val postedAt = sbn.postTime
        CoroutineScope(Dispatchers.IO).launch {
            repo.ingest(TxSource.NOTIFICATION, "$label notification", text, postedAt)
                ?.let { ReasonNotifier.post(appContext, it) }
        }
    }

    private companion object {
        val WATCHED = mapOf(
            "com.google.android.apps.nbu.paisa.user" to "Google Pay",
            "com.phonepe.app" to "PhonePe",
            "net.one97.paytm" to "Paytm",
            "in.org.npci.upiapp" to "BHIM",
            "com.dreamplug.androidapp" to "CRED",
            "com.snapwork.hdfc" to "HDFC Bank",
            "com.sbi.lotusintouch" to "SBI YONO",
            "com.csam.icici.bank.imobile" to "ICICI iMobile",
            "com.axis.mobile" to "Axis Mobile",
            "com.msf.kbank.mobile" to "Kotak",
        )
    }
}
