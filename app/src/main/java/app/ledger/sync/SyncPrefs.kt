package app.ledger.sync

import android.content.Context

/** Sync settings and session tokens, stored in app-private storage (backup is disabled in the manifest). */
class SyncPrefs(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("ledger_sync", Context.MODE_PRIVATE)

    private fun str(k: String, d: String = "") = p.getString(k, d) ?: d

    var url: String get() = str("url"); set(v) { p.edit().putString("url", v).apply() }
    var anonKey: String get() = str("anonKey"); set(v) { p.edit().putString("anonKey", v).apply() }
    var email: String get() = str("email"); set(v) { p.edit().putString("email", v).apply() }
    var accessToken: String get() = str("access"); set(v) { p.edit().putString("access", v).apply() }
    var refreshToken: String get() = str("refresh"); set(v) { p.edit().putString("refresh", v).apply() }
    var expiresAt: Long get() = p.getLong("exp", 0L); set(v) { p.edit().putLong("exp", v).apply() }
    var cursor: String get() = str("cursor", EPOCH); set(v) { p.edit().putString("cursor", v).apply() }
    var lastStatus: String get() = str("status"); set(v) { p.edit().putString("status", v).apply() }
    var lastSyncAt: Long get() = p.getLong("lastSync", 0L); set(v) { p.edit().putLong("lastSync", v).apply() }

    val signedIn: Boolean get() = refreshToken.isNotEmpty() && url.isNotEmpty()

    fun clearSession() {
        p.edit().remove("access").remove("refresh").remove("exp").remove("cursor").remove("status").apply()
    }

    companion object {
        const val EPOCH = "1970-01-01T00:00:00Z"
    }
}
