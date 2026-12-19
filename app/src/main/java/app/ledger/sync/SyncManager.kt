package app.ledger.sync

import app.ledger.LedgerApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface SyncOutcome {
    data class Ok(val pushed: Int, val pulled: Int) : SyncOutcome
    data object Offline : SyncOutcome
    data class Error(val message: String) : SyncOutcome
}

object SyncManager {
    private val mutex = Mutex()

    /** Pushes local changes, then pulls remote changes. Safe to call at any time; runs one at a time. */
    suspend fun syncNow(app: LedgerApp): SyncOutcome = mutex.withLock {
        withContext(Dispatchers.IO) {
            val prefs = SyncPrefs(app)
            if (!prefs.signedIn) return@withContext SyncOutcome.Error("Not signed in")
            val api = SupabaseApi(prefs)
            val repo = app.repository
            try {
                var pushed = 0
                for (batch in repo.unsynced().chunked(200)) {
                    api.push(batch)
                    batch.forEach { repo.markSynced(it) }
                    pushed += batch.size
                }
                var pulled = 0
                var cursor = prefs.cursor
                while (true) {
                    val rows = api.pull(cursor)
                    if (rows.isEmpty()) break
                    repo.applyRemote(rows.map { SupabaseApi.fromRemote(it) })
                    cursor = rows.last().getString("updated_at")
                    prefs.cursor = cursor
                    pulled += rows.size
                    if (rows.size < SupabaseApi.PAGE) break
                }
                prefs.lastSyncAt = System.currentTimeMillis()
                prefs.lastStatus = "Synced (sent $pushed, received $pulled)"
                SyncOutcome.Ok(pushed, pulled)
            } catch (e: IOException) {
                prefs.lastStatus = "Offline. Changes are saved and will sync when internet is back."
                SyncOutcome.Offline
            } catch (e: Exception) {
                prefs.lastStatus = "Sync failed: ${e.message}"
                SyncOutcome.Error(e.message ?: "unknown error")
            }
        }
    }

    suspend fun syncMessage(app: LedgerApp): String {
        syncNow(app)
        return SyncPrefs(app).lastStatus
    }

    suspend fun signInAndSync(app: LedgerApp, url: String, key: String, email: String, password: String): String {
        val prefs = SyncPrefs(app)
        val err = withContext(Dispatchers.IO) {
            try {
                SupabaseApi(prefs).signIn(url, key, email, password)
                null
            } catch (e: ApiException) {
                "Sign-in failed: ${e.message}"
            } catch (e: IOException) {
                "No internet connection, or the project URL is wrong."
            } catch (e: Exception) {
                "Sign-in failed: ${e.message}"
            }
        }
        if (err != null) return err
        return syncMessage(app)
    }
}
