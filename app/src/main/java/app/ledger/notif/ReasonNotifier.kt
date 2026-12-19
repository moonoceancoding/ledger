package app.ledger.notif

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import app.ledger.MainActivity
import app.ledger.Money
import app.ledger.R
import app.ledger.data.TransactionEntity
import app.ledger.data.TxType

/** Posts a "What was this for?" notification with an inline reply box for each detected transaction. */
object ReasonNotifier {
    const val CHANNEL = "ledger_detected"
    const val KEY_REASON = "reason"
    const val ACTION_REPLY = "app.ledger.REASON_REPLY"
    const val ACTION_REJECT = "app.ledger.REASON_REJECT"
    const val EXTRA_ID = "tx_id"
    const val EXTRA_OPEN_INBOX = "open_inbox"

    private fun ensureChannel(ctx: Context) {
        val ch = NotificationChannel(CHANNEL, "Detected transactions", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "Asks what each detected bank transaction was for"
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    @SuppressLint("MissingPermission")
    fun post(ctx: Context, t: TransactionEntity) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        ensureChannel(ctx)

        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val id = t.id.toInt()

        val replyPi = PendingIntent.getBroadcast(
            ctx, id * 2,
            Intent(ctx, ReasonReceiver::class.java).setAction(ACTION_REPLY).putExtra(EXTRA_ID, t.id),
            PendingIntent.FLAG_UPDATE_CURRENT or mutable,
        )
        val rejectPi = PendingIntent.getBroadcast(
            ctx, id * 2 + 1,
            Intent(ctx, ReasonReceiver::class.java).setAction(ACTION_REJECT).putExtra(EXTRA_ID, t.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openPi = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java)
                .putExtra(EXTRA_OPEN_INBOX, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val remote = RemoteInput.Builder(KEY_REASON).setLabel("Reason, e.g. lunch").build()
        val reply = NotificationCompat.Action.Builder(R.drawable.ic_notification, "Add reason", replyPi)
            .addRemoteInput(remote)
            .build()

        val kind = if (t.type == TxType.INCOME) "Credit" else "Debit"
        val merchant = t.merchant.ifBlank { "Unknown" }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$kind ${Money.format(t.amountMinor)} · $merchant")
            .setContentText("What was this for?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .addAction(reply)
            .addAction(0, "Not a transaction", rejectPi)
            .build()

        try {
            nm.notify(id, n)
        } catch (_: SecurityException) {
            // Notification permission revoked; the item stays in the review inbox.
        }
    }
}
