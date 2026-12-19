package app.ledger.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.ledger.LedgerViewModel
import app.ledger.data.TransactionEntity

private data class Tab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Overview", Icons.Default.Home),
    Tab("Transactions", Icons.Default.Receipt),
    Tab("Inbox", Icons.Default.Inbox),
    Tab("Settings", Icons.Default.Settings),
)

/** [tx] null = new manual entry. [approve] = editing a pending SMS item before approving it. */
private data class DialogState(val tx: TransactionEntity?, val approve: Boolean)

@Composable
fun LedgerRoot(openInboxSignal: Int = 0, vm: LedgerViewModel = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf<DialogState?>(null) }
    val pending by vm.pending.collectAsStateWithLifecycle()

    LaunchedEffect(openInboxSignal) { if (openInboxSignal > 0) tab = 2 }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = {
                            if (i == 2 && pending.isNotEmpty()) {
                                BadgedBox(badge = { Badge { Text("${pending.size}") } }) { Icon(t.icon, null) }
                            } else {
                                Icon(t.icon, null)
                            }
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab != 3) {
                FloatingActionButton(onClick = { dialog = DialogState(null, false) }) {
                    Icon(Icons.Default.Add, contentDescription = "Add transaction")
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> OverviewScreen(vm, onOpenInbox = { tab = 2 })
                1 -> TransactionsScreen(vm, onEdit = { dialog = DialogState(it, false) })
                2 -> InboxScreen(
                    vm,
                    onEditAndApprove = { dialog = DialogState(it, true) },
                )
                else -> SettingsScreen(vm)
            }
        }
    }

    dialog?.let { d ->
        TransactionDialog(
            initial = d.tx,
            confirmLabel = if (d.approve) "Approve" else "Save",
            onDismiss = { dialog = null },
            onSave = { vm.save(it, approve = d.approve); dialog = null },
            onDelete = if (d.tx != null && !d.approve) {
                { vm.delete(d.tx); dialog = null }
            } else null,
        )
    }
}
