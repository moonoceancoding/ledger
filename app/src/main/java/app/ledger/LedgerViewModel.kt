package app.ledger

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.ledger.data.TransactionEntity
import app.ledger.data.TxStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.ZoneId

class LedgerViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as LedgerApp).repository

    val confirmed = repo.confirmed.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val pending = repo.pending.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val month = MutableStateFlow(YearMonth.now())

    fun prevMonth() { month.value = month.value.minusMonths(1) }
    fun nextMonth() { month.value = month.value.plusMonths(1) }

    /** Saves a new or edited transaction. [approve] also moves it out of the review inbox. */
    fun save(t: TransactionEntity, approve: Boolean = false) = viewModelScope.launch {
        val toSave = if (approve) t.copy(status = TxStatus.CONFIRMED) else t
        if (toSave.id == 0L) repo.add(toSave) else repo.update(toSave)
    }

    fun approve(t: TransactionEntity) = viewModelScope.launch { repo.update(t.copy(status = TxStatus.CONFIRMED)) }
    fun reject(t: TransactionEntity) = viewModelScope.launch { repo.reject(t) }
    fun delete(t: TransactionEntity) = viewModelScope.launch { repo.delete(t) }
}

fun List<TransactionEntity>.inMonth(ym: YearMonth): List<TransactionEntity> {
    val zone = ZoneId.systemDefault()
    val from = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val to = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return filter { it.dateMillis in from until to }
}
