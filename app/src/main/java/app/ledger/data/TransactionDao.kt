package app.ledger.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    /** Returns -1 when a row with the same fingerprint or uuid already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(t: TransactionEntity): Long

    @Update
    suspend fun update(t: TransactionEntity)

    @Delete
    suspend fun delete(t: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE uuid = :uuid LIMIT 1")
    suspend fun getByUuid(uuid: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE deleted = 0 AND status = 'CONFIRMED' ORDER BY dateMillis DESC, id DESC")
    fun observeConfirmed(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE deleted = 0 AND status = 'PENDING' ORDER BY dateMillis DESC, id DESC")
    fun observePending(): Flow<List<TransactionEntity>>

    /** Same type + amount within a short window, from any source (SMS, notification or manual). */
    @Query(
        "SELECT COUNT(*) FROM transactions WHERE deleted = 0 AND type = :type " +
            "AND amountMinor = :amountMinor AND dateMillis BETWEEN :from AND :to"
    )
    suspend fun countSimilar(type: String, amountMinor: Long, from: Long, to: Long): Int

    // ---- sync ----
    @Query("SELECT * FROM transactions WHERE syncedAt IS NULL")
    suspend fun getUnsynced(): List<TransactionEntity>

    /** Only marks the row synced if it has not been edited again since it was pushed. */
    @Query("UPDATE transactions SET syncedAt = :syncedAt WHERE uuid = :uuid AND updatedAt = :updatedAt")
    suspend fun markSynced(uuid: String, updatedAt: Long, syncedAt: Long)
}
