package app.ledger.sync

import app.ledger.data.TransactionEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ApiException(val code: Int, message: String) : Exception(message)

/** Minimal Supabase client (Auth + PostgREST) with no extra libraries. Call from a background thread. */
class SupabaseApi(private val prefs: SyncPrefs) {

    private fun base() = prefs.url.trim().trimEnd('/')

    private fun call(method: String, url: String, headers: Map<String, String>, body: String?): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            return code to text
        } finally {
            c.disconnect()
        }
    }

    private fun errorText(text: String): String = try {
        val o = JSONObject(text)
        listOf("error_description", "msg", "message", "error")
            .firstNotNullOfOrNull { k -> o.optString(k, "").takeIf { it.isNotEmpty() && it != "null" } }
            ?: text.take(120)
    } catch (e: Exception) {
        text.take(120)
    }

    private fun saveSession(text: String) {
        val o = JSONObject(text)
        prefs.accessToken = o.getString("access_token")
        prefs.refreshToken = o.getString("refresh_token")
        prefs.expiresAt = System.currentTimeMillis() + o.getLong("expires_in") * 1000
    }

    fun signIn(url: String, anonKey: String, email: String, password: String) {
        prefs.url = url.trim().trimEnd('/')
        prefs.anonKey = anonKey.trim()
        prefs.email = email.trim()
        val body = JSONObject().put("email", email.trim()).put("password", password).toString()
        val (code, text) = call(
            "POST", "${base()}/auth/v1/token?grant_type=password",
            mapOf("apikey" to prefs.anonKey, "Content-Type" to "application/json"), body,
        )
        if (code !in 200..299) throw ApiException(code, errorText(text))
        saveSession(text)
        prefs.cursor = SyncPrefs.EPOCH
    }

    private fun refresh() {
        val body = JSONObject().put("refresh_token", prefs.refreshToken).toString()
        val (code, text) = call(
            "POST", "${base()}/auth/v1/token?grant_type=refresh_token",
            mapOf("apikey" to prefs.anonKey, "Content-Type" to "application/json"), body,
        )
        if (code in 400..499) {
            prefs.clearSession()
            throw ApiException(code, "Session expired. Please sign in again.")
        }
        if (code !in 200..299) throw IOException("Refresh failed ($code)")
        saveSession(text)
    }

    private fun headers(): Map<String, String> {
        if (System.currentTimeMillis() > prefs.expiresAt - 60_000) refresh()
        return mapOf(
            "apikey" to prefs.anonKey,
            "Authorization" to "Bearer ${prefs.accessToken}",
            "Content-Type" to "application/json",
        )
    }

    fun push(rows: List<TransactionEntity>) {
        if (rows.isEmpty()) return
        val arr = JSONArray()
        rows.forEach { arr.put(toRemote(it)) }
        val h = headers() + ("Prefer" to "resolution=merge-duplicates,return=minimal")
        val (code, text) = call("POST", "${base()}/rest/v1/transactions?on_conflict=id", h, arr.toString())
        if (code !in 200..299) throw ApiException(code, "Upload failed: " + errorText(text))
    }

    fun pull(cursor: String): List<JSONObject> {
        val q = URLEncoder.encode(cursor, "UTF-8")
        val url = "${base()}/rest/v1/transactions?select=*&updated_at=gt.$q&order=updated_at.asc&limit=$PAGE"
        val (code, text) = call("GET", url, headers(), null)
        if (code !in 200..299) throw ApiException(code, "Download failed: " + errorText(text))
        val arr = JSONArray(text)
        return List(arr.length()) { arr.getJSONObject(it) }
    }

    companion object {
        const val PAGE = 1000

        fun toRemote(t: TransactionEntity): JSONObject = JSONObject()
            .put("id", t.uuid)
            .put("type", t.type)
            .put("amount_minor", t.amountMinor)
            .put("merchant", t.merchant)
            .put("category", t.category)
            .put("note", t.note)
            .put("date_millis", t.dateMillis)
            .put("source", t.source)
            .put("status", t.status)
            .put("fingerprint", t.fingerprint ?: JSONObject.NULL)
            .put("client_updated_at", t.updatedAt)
            .put("deleted", t.deleted)

        private fun JSONObject.text(k: String): String = if (isNull(k)) "" else getString(k)

        fun fromRemote(o: JSONObject) = TransactionEntity(
            uuid = o.getString("id"),
            type = o.getString("type"),
            amountMinor = o.getLong("amount_minor"),
            merchant = o.text("merchant"),
            category = o.text("category"),
            note = o.text("note"),
            dateMillis = o.getLong("date_millis"),
            source = o.text("source"),
            status = o.text("status"),
            fingerprint = if (o.isNull("fingerprint")) null else o.getString("fingerprint"),
            updatedAt = o.getLong("client_updated_at"),
            deleted = o.optBoolean("deleted", false),
        )
    }
}
