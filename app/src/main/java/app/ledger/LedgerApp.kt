package app.ledger

import android.app.Application
import app.ledger.data.AppDatabase
import app.ledger.data.LedgerRepository
import app.ledger.sync.SyncScheduler

class LedgerApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val repository: LedgerRepository by lazy {
        LedgerRepository(database.transactionDao()) { SyncScheduler.request(this@LedgerApp) }
    }

    override fun onCreate() {
        super.onCreate()
        SyncScheduler.schedulePeriodic(this)
        SyncScheduler.request(this)
    }
}
