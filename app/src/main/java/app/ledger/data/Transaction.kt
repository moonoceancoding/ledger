package app.ledger.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

object TxType {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
}

object TxStatus {
    const val CONFIRMED = "CONFIRMED"
    const val PENDING = "PENDING"   // detected from SMS, waiting in the review inbox
    const val REJECTED = "REJECTED" // kept so the same alert is never re-added
}

object TxSource {
    const val MANUAL = "MANUAL"
    const val SMS = "SMS"
    const val NOTIFICATION = "NOTIFICATION"
}

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["dateMillis"]),
        Index(value = ["status"]),
        Index(value = ["uuid"], unique = true),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Stable cross-device id, used later for Supabase sync. */
    val uuid: String = UUID.randomUUID().toString(),
    val type: String,
    val amountMinor: Long,
    val merchant: String,
    val category: String,
    val note: String = "",
    val dateMillis: Long,
    val source: String,
    val status: String,
    /** Hash used for duplicate detection of SMS alerts. Never contains raw SMS text. */
    val fingerprint: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    /** Null = not yet synced to the cloud. */
    val syncedAt: Long? = null,
    /** Soft delete, so a deletion can be synced to other devices. */
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
)
