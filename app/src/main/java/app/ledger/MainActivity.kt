package app.ledger

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.ledger.notif.ReasonNotifier
import app.ledger.ui.LedgerRoot
import app.ledger.ui.LedgerTheme

class MainActivity : ComponentActivity() {
    private var inboxSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent { LedgerTheme { LedgerRoot(openInboxSignal = inboxSignal) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        if (i?.getBooleanExtra(ReasonNotifier.EXTRA_OPEN_INBOX, false) == true) inboxSignal++
    }
}
