package app.ledger.data

import app.ledger.sms.SmsParser
import java.security.MessageDigest

/** [onChange] is called after every local write so a background sync can be scheduled. */
class LedgerRepository(
    private val dao: TransactionDao,
    private val onChange: () -> Unit = {},
) {
    val confirmed = dao.observeConfirmed()
    val pending = dao.observePending()

    suspend fun add(t: TransactionEntity) {
        dao.insert(t.copy(updatedAt = System.currentTimeMillis(), syncedAt = null))
        onChange()
    }

    suspend fun update(t: TransactionEntity) {
        dao.update(t.copy(updatedAt = System.currentTimeMillis(), syncedAt = null))
        onChange()
    }

    /** Soft delete, so the deletion reaches the cloud and the web app. */
    suspend fun delete(t: TransactionEntity) = update(t.copy(deleted = true))

    suspend fun reject(t: TransactionEntity) = update(t.copy(status = TxStatus.REJECTED))

    suspend fun rejectById(id: Long) {
        dao.getById(id)?.let { reject(it) }
    }

    /** Called from the "What was this for?" notification: saves the reason and confirms the entry. */
    suspend fun confirmWithReason(id: Long, reason: String) {
        val t = dao.getById(id) ?: return
        val category =
            if (t.category == "Other") Categories.guess("${t.merchant} $reason", t.type) else t.category
        update(t.copy(note = reason, category = category, status = TxStatus.CONFIRMED))
    }

    /**
     * Parses an SMS or app notification and, if it is a real transaction, adds it to the review
     * inbox. Returns the new pending transaction, or null if it was ignored or a duplicate.
     */
    suspend fun ingest(source: String, label: String, text: String, timestamp: Long): TransactionEntity? {
        val p = SmsParser.parse(text) ?: return null

        // Duplicate guard 1: same type + amount within +/- 3 minutes, from any source.
        if (dao.countSimilar(p.type, p.amountMinor, timestamp - WINDOW, timestamp + WINDOW) > 0) return null

        // Duplicate guard 2: unique fingerprint (ref number, or a 5-minute time bucket).
        val seed = p.refId ?: "t${timestamp / BUCKET}"
        val fingerprint = sha256("${p.type}|${p.amountMinor}|$seed")

        val entity = TransactionEntity(
            type = p.type,
            amountMinor = p.amountMinor,
            merchant = p.merchant,
            category = Categories.guess(p.merchant, p.type),
            note = "",
            dateMillis = timestamp,
            source = source,
            status = TxStatus.PENDING,
            fingerprint = fingerprint,
        )
        val id = dao.insert(entity)
        if (id == -1L) return null
        onChange()
        return entity.copy(id = id)
    }

    suspend fun ingestSms(sender: String, body: String, timestamp: Long): TransactionEntity? =
        ingest(TxSource.SMS, "${SmsParser.senderLabel(sender)} SMS", body, timestamp)

    // ---- sync helpers (do not trigger onChange, to avoid loops) ----
    suspend fun unsynced(): List<TransactionEntity> = dao.getUnsynced()

    suspend fun markSynced(t: TransactionEntity) =
        dao.markSynced(t.uuid, t.updatedAt, System.currentTimeMillis())

    /** Last-write-wins: a remote row replaces the local one only if it is newer. */
    suspend fun applyRemote(rows: List<TransactionEntity>) {
        val now = System.currentTimeMillis()
        for (r in rows) {
            val local = dao.getByUuid(r.uuid)
            if (local == null) {
                dao.insert(r.copy(id = 0, syncedAt = now))
            } else if (r.updatedAt > local.updatedAt) {
                dao.update(r.copy(id = local.id, syncedAt = now))
            }
        }
    }

    private fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val WINDOW = 3 * 60_000L
        const val BUCKET = 5 * 60_000L
    }
}
