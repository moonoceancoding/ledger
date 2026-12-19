package app.ledger.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.ledger.LedgerApp
import java.util.concurrent.TimeUnit

/** Runs only when the phone has internet, so offline changes are uploaded as soon as it reconnects. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result =
        when (SyncManager.syncNow(applicationContext as LedgerApp)) {
            is SyncOutcome.Offline -> Result.retry()
            else -> Result.success()
        }
}

object SyncScheduler {
    private val needsNetwork =
        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Sync soon (after a local change or app start). No-op until the user has signed in. */
    fun request(ctx: Context) {
        if (!SyncPrefs(ctx).signedIn) return
        val work = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(needsNetwork)
            .setInitialDelay(3, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("ledger-sync-now", ExistingWorkPolicy.REPLACE, work)
    }

    /** Also sync every 15 minutes in the background, to receive changes made on the web. */
    fun schedulePeriodic(ctx: Context) {
        val work = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(needsNetwork)
            .build()
        WorkManager.getInstance(ctx)
            .enqueueUniquePeriodicWork("ledger-sync-periodic", ExistingPeriodicWorkPolicy.KEEP, work)
    }
}
