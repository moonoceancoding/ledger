package app.ledger.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ledger.LedgerViewModel
import app.ledger.Money
import app.ledger.data.TransactionEntity
import app.ledger.data.TxType
import app.ledger.inMonth
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import app.ledger.LedgerApp
import app.ledger.sync.SyncManager
import app.ledger.sync.SyncPrefs
import kotlinx.coroutines.launch
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.core.app.NotificationManagerCompat

private val rowDateFmt = DateTimeFormatter.ofPattern("dd MMM, hh:mm a")

private fun fmtDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(rowDateFmt)

private fun signed(t: TransactionEntity): String =
    (if (t.type == TxType.INCOME) "+" else "-") + Money.format(t.amountMinor)

@Composable
private fun amountColor(t: TransactionEntity) =
    if (t.type == TxType.INCOME) IncomeGreen else ExpenseRed

@Composable
private fun MonthBar(vm: LedgerViewModel) {
    val month by vm.month.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = vm::prevMonth) { Icon(Icons.Default.KeyboardArrowLeft, "Previous month") }
        Text(
            month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + month.year,
            style = MaterialTheme.typography.titleMedium,
        )
        IconButton(onClick = vm::nextMonth, enabled = month < YearMonth.now()) {
            Icon(Icons.Default.KeyboardArrowRight, "Next month")
        }
    }
}

// ───────────────────────── Overview ─────────────────────────

@Composable
fun OverviewScreen(vm: LedgerViewModel, onOpenInbox: () -> Unit) {
    val all by vm.confirmed.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()

    val list = remember(all, month) { all.inMonth(month) }
    val income = list.filter { it.type == TxType.INCOME }.sumOf { it.amountMinor }
    val expense = list.filter { it.type == TxType.EXPENSE }.sumOf { it.amountMinor }
    val balance = all.sumOf { if (it.type == TxType.INCOME) it.amountMinor else -it.amountMinor }
    val byCategory = remember(list) {
        list.filter { it.type == TxType.EXPENSE }
            .groupBy { it.category }
            .map { (cat, items) -> cat to items.sumOf { it.amountMinor } }
            .sortedByDescending { it.second }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { MonthBar(vm) }
        if (pending.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenInbox() },
                ) {
                    Text(
                        "${pending.size} detected transaction(s) waiting for review",
                        modifier = Modifier.padding(16.dp),
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Available balance (recorded transactions)", style = MaterialTheme.typography.labelMedium)
                    Text(Money.format(balance), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(Modifier.weight(1f)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Income", style = MaterialTheme.typography.labelMedium)
                        Text(Money.format(income), color = IncomeGreen, fontWeight = FontWeight.Bold)
                    }
                }
                Card(Modifier.weight(1f)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Expenses", style = MaterialTheme.typography.labelMedium)
                        Text(Money.format(expense), color = ExpenseRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Text("Net this month: " + Money.format(income - expense), style = MaterialTheme.typography.bodyMedium)
        }
        item { Text("Spending by category", style = MaterialTheme.typography.titleMedium) }
        if (byCategory.isEmpty()) {
            item { Text("No expenses recorded this month.") }
        } else {
            items(byCategory, key = { it.first }) { (cat, amt) ->
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(cat)
                        Text(Money.format(amt))
                    }
                    LinearProgressIndicator(
                        progress = { if (expense > 0) amt.toFloat() / expense else 0f },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

// ───────────────────────── Transactions ─────────────────────────

@Composable
fun TransactionsScreen(vm: LedgerViewModel, onEdit: (TransactionEntity) -> Unit) {
    val all by vm.confirmed.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("ALL") }
    var allTime by rememberSaveable { mutableStateOf(false) }

    val list = remember(all, month, query, filter, allTime) {
        (if (allTime) all else all.inMonth(month)).filter {
            (filter == "ALL" || it.type == filter) &&
                (query.isBlank() ||
                    it.merchant.contains(query, true) ||
                    it.category.contains(query, true) ||
                    it.note.contains(query, true))
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (!allTime) MonthBar(vm)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(filter == "ALL", { filter = "ALL" }, label = { Text("All") })
            FilterChip(filter == TxType.EXPENSE, { filter = TxType.EXPENSE }, label = { Text("Expense") })
            FilterChip(filter == TxType.INCOME, { filter = TxType.INCOME }, label = { Text("Income") })
            FilterChip(allTime, { allTime = !allTime }, label = { Text("All time") })
        }
        if (list.isEmpty()) {
            Text("No transactions found.", modifier = Modifier.padding(top = 24.dp))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { it.id }) { t ->
                    ListItem(
                        headlineContent = { Text(t.merchant) },
                        supportingContent = { Text("${t.category} · ${fmtDate(t.dateMillis)}") },
                        trailingContent = {
                            Text(signed(t), color = amountColor(t), fontWeight = FontWeight.Bold)
                        },
                        modifier = Modifier.clickable { onEdit(t) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

// ───────────────────────── Inbox ─────────────────────────

@Composable
fun InboxScreen(vm: LedgerViewModel, onEditAndApprove: (TransactionEntity) -> Unit) {
    val pending by vm.pending.collectAsStateWithLifecycle()

    if (pending.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Review inbox", style = MaterialTheme.typography.titleLarge)
            Text(
                "Transactions detected from bank SMS alerts appear here. Approve, edit or reject each one.",
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(pending, key = { it.id }) { t ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(t.merchant, fontWeight = FontWeight.Medium)
                        Text(signed(t), color = amountColor(t), fontWeight = FontWeight.Bold)
                    }
                    Text("${t.category} · ${fmtDate(t.dateMillis)}", style = MaterialTheme.typography.bodySmall)
                    if (t.note.isNotBlank()) Text(t.note, style = MaterialTheme.typography.bodySmall)
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        TextButton(onClick = { vm.reject(t) }) { Text("Reject") }
                        OutlinedButton(onClick = { onEditAndApprove(t) }) { Text("Edit") }
                        Button(onClick = { vm.approve(t) }) { Text("Approve") }
                    }
                }
            }
        }
    }
}

// ───────────────────────── Settings ─────────────────────────

private fun buildCsv(list: List<TransactionEntity>): String {
    fun q(v: String): String {
        val s = if (v.isNotEmpty() && v[0] in "=+-@") "'$v" else v
        return "\"" + s.replace("\"", "\"\"") + "\""
    }
    val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    val sb = StringBuilder("Date,Type,Amount,Merchant,Category,Note\n")
    list.sortedBy { it.dateMillis }.forEach { t ->
        val row = listOf(
            Instant.ofEpochMilli(t.dateMillis).atZone(ZoneId.systemDefault()).format(fmt),
            t.type, Money.toInput(t.amountMinor), t.merchant, t.category, t.note,
        )
        sb.append(row.joinToString(",") { q(it) }).append('\n')
    }
    return sb.toString()
}

@Composable
fun SettingsScreen(vm: LedgerViewModel) {
    val context = LocalContext.current
    val all by vm.confirmed.collectAsStateWithLifecycle()

    fun smsOk() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) ==
        PackageManager.PERMISSION_GRANTED
    fun accessOk() = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    fun postOk() = NotificationManagerCompat.from(context).areNotificationsEnabled()

    var sms by remember { mutableStateOf(smsOk()) }
    var access by remember { mutableStateOf(accessOk()) }
    var post by remember { mutableStateOf(postOk()) }

    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sms = it }
    val postLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { post = postOk() }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(buildCsv(all).toByteArray()) }
            }
        }
    }
    val app = context.applicationContext as LedgerApp
    val prefs = remember { SyncPrefs(context) }
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(prefs.url) }
    var anon by remember { mutableStateOf(prefs.anonKey) }
    var email by remember { mutableStateOf(prefs.email) }
    var password by remember { mutableStateOf("") }
    var signedIn by remember { mutableStateOf(prefs.signedIn) }
    var busy by remember { mutableStateOf(false) }
    var syncStatus by remember { mutableStateOf(prefs.lastStatus.ifEmpty { "Not synced yet" }) }

    LifecycleResumeEffect(Unit) {
        sms = smsOk(); access = accessOk(); post = postOk()
        syncStatus = prefs.lastStatus.ifEmpty { "Not synced yet" }
        onPauseOrDispose { }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Automatic detection", style = MaterialTheme.typography.titleMedium)

        Text(if (sms) "1. SMS permission: granted ✔" else "1. SMS permission: not granted")
        if (!sms) Button(onClick = { smsLauncher.launch(Manifest.permission.RECEIVE_SMS) }) { Text("Grant SMS permission") }

        Text(if (access) "2. Notification access: on ✔" else "2. Notification access: off (needed for Google Pay, PhonePe and bank apps)")
        if (!access) {
            Button(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }) { Text("Open notification access settings") }
            Text("Find Ledger in the list and switch it on.", style = MaterialTheme.typography.bodySmall)
        }

        Text(if (post) "3. Reason prompts: allowed ✔" else "3. Reason prompts: blocked")
        if (!post) {
            Button(onClick = {
                if (Build.VERSION.SDK_INT >= 33) postLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }) { Text("Allow notifications") }
        }

        Text(
            "Xiaomi/Redmi phones: also turn on Autostart for Ledger and set its Battery saver to " +
                "No restrictions, or MIUI may stop detection in the background.",
            style = MaterialTheme.typography.bodySmall,
        )
        HorizontalDivider()

        Text("Cloud sync", style = MaterialTheme.typography.titleMedium)
        Text(
            "Works offline. Changes are saved on the phone and sync automatically when internet is available.",
            style = MaterialTheme.typography.bodySmall,
        )
        if (!signedIn) {
            OutlinedTextField(url, { url = it }, label = { Text("Supabase project URL") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(anon, { anon = it }, label = { Text("Anon / publishable key") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth())
            Button(
                enabled = !busy && url.isNotBlank() && anon.isNotBlank() && email.isNotBlank() && password.isNotEmpty(),
                onClick = {
                    busy = true
                    scope.launch {
                        syncStatus = SyncManager.signInAndSync(app, url, anon, email, password)
                        password = ""
                        signedIn = prefs.signedIn
                        busy = false
                    }
                },
            ) { Text(if (busy) "Working…" else "Sign in & sync") }
        } else {
            Text("Signed in as ${prefs.email}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch { syncStatus = SyncManager.syncMessage(app); busy = false }
                    },
                ) { Text(if (busy) "Syncing…" else "Sync now") }
                OutlinedButton(onClick = { prefs.clearSession(); signedIn = false; syncStatus = "Signed out" }) {
                    Text("Sign out")
                }
            }
        }
        Text(syncStatus, style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()

        Text("Your data", style = MaterialTheme.typography.titleMedium)
        Text("${all.size} confirmed transactions on this device")
        OutlinedButton(onClick = { exportLauncher.launch("ledger-export.csv") }) { Text("Export CSV") }
        Text(
            "A backup you can open in Excel or import into the web app (Data tab → Import CSV).",
            style = MaterialTheme.typography.bodySmall,
        )
        HorizontalDivider()

        Text("Privacy", style = MaterialTheme.typography.titleMedium)
        Text(
            "• Only new SMS from bank-style senders are read; your inbox history is never read.\n" +
                "• Notifications are read only from Google Pay, PhonePe, Paytm, BHIM, CRED and a few bank apps.\n" +
                "• Only amount, type, merchant, time and your reason are saved. Message text is never stored.\n" +
                "• Messages with OTP/CVV/PIN wording are ignored.\n" +
                "• Data is saved on this phone first. If you sign in to cloud sync, transactions are also copied to your own private Supabase project.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
