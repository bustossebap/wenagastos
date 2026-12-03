package cl.wenasea.wenagastos.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountSnapshotEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.repo.AccountRepository
import cl.wenasea.wenagastos.data.repo.CategoryRepository
import cl.wenasea.wenagastos.data.repo.SnapshotRepository
import cl.wenasea.wenagastos.data.repo.TransactionRepository
import cl.wenasea.wenagastos.domain.Balances
import cl.wenasea.wenagastos.domain.CategoryTotal
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.domain.Ledger
import cl.wenasea.wenagastos.domain.Reports
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class CategorySlice(
    val category: CategoryEntity?,
    val total: Long,
    val share: Float,
)

data class LedgerUiState(
    val month: YearMonth = Dates.currentMonth(),
    /** Cuenta por la que se está mirando el mes; `null` es «todas». */
    val accountId: Long? = null,
    val expenses: Long = 0L,
    val income: Long = 0L,
    val pendingCount: Int = 0,
    val slices: List<CategorySlice> = emptyList(),
    /** Categorías del mes que ya están cerca del límite o pasadas: la tarjeta de presupuestos. */
    val budgetAlerts: List<CategoryTotal> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val accounts: Map<Long, AccountEntity> = emptyMap(),
    val categories: Map<Long, CategoryEntity> = emptyMap(),
    /**
     * Saldo corrido de la cuenta elegida al cierre del mes visible (9.4), con signo. `null` cuando
     * no hay un corte anterior o cuando la línea no aplica (mes futuro).
     */
    val balance: Long? = null,
    /** `true` solo con una cuenta elegida y un mes que ya empezó: «Todas» y el futuro no llevan. */
    val balanceVisible: Boolean = false,
) {
    /** El mes tal como se lee en Inicio: ingresos menos gastos, no el saldo de una cuenta. */
    val monthBalance: Long get() = income - expenses

    /** El nombre de la cuenta filtrada, para los títulos; `null` cuando se ven todas. */
    val accountName: String? get() = accountId?.let { id -> accounts[id]?.name }
}

/**
 * Los datos que solo hacen falta para el saldo de una cuenta: sus cortes y lo que pudo moverlos.
 * Cuando se miran todas las cuentas se dejan vacíos, así que Inicio y «Todas» no consultan
 * `account_snapshots` ni el flujo de movimientos posteriores al corte más viejo.
 */
private data class BalanceInputs(
    val accountId: Long?,
    val snapshots: List<AccountSnapshotEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
)

class LedgerViewModel(
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
    private val accounts: AccountRepository,
    private val snapshots: SnapshotRepository,
    /**
     * Mes con el que abre la pantalla. Inicio y Movimientos comparten este ViewModel, así que
     * «Ver movimientos» en octubre tiene que abrir Movimientos **en octubre**: sin esto la lista
     * arrancaba siempre en el mes de hoy y el botón parecía no hacer nada.
     */
    initialMonth: YearMonth? = null,
    /**
     * Cuenta con la que abre la pantalla (Fase 9.2). Llega desde el detalle de *Saldos*, donde se
     * toca una cuenta para ver qué se movió en ella. `null` es el mes completo.
     */
    initialAccountId: Long? = null,
) : ViewModel() {

    private val month = MutableStateFlow(initialMonth ?: Dates.currentMonth())

    /**
     * El filtro por cuenta no vuelve a consultar la base: el mes entero llega igual y se recorta
     * acá. Son cien filas, y así el hero, la lista y el «sin movimientos» dicen lo mismo sin que
     * haya dos consultas que se puedan desincronizar.
     */
    private val accountId = MutableStateFlow(initialAccountId)

    /**
     * El saldo solo se calcula con una cuenta elegida. Con «Todas» basta con emitir una entrada
     * vacía: así Inicio —que comparte el ViewModel— no paga las dos consultas de snapshots.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val balanceInputs: Flow<BalanceInputs> = accountId.flatMapLatest { account ->
        if (account == null) {
            flowOf(BalanceInputs(accountId = null))
        } else {
            combine(
                snapshots.observeAll(),
                transactions.observeSinceSnapshotCutoffs(),
            ) { allSnapshots, afterCutoff ->
                BalanceInputs(account, allSnapshots, afterCutoff)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<LedgerUiState> = month
        .flatMapLatest { yearMonth ->
            combine(
                transactions.observeBetween(
                    Dates.monthStart(yearMonth),
                    Dates.monthEndExclusive(yearMonth),
                ),
                categories.observeAll(),
                accounts.observeAll(),
                transactions.observePendingCount(),
                balanceInputs,
            ) { monthTransactions, allCategories, allAccounts, pending, inputs ->
                buildState(yearMonth, monthTransactions, allCategories, allAccounts, pending, inputs)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LedgerUiState(),
        )

    fun previousMonth() = month.update { it.minusMonths(1) }

    fun nextMonth() = month.update { it.plusMonths(1) }

    /** «Todas» pasa `null`; tocar una cuenta la filtra. */
    fun selectAccount(id: Long?) {
        accountId.value = id
    }

    private fun buildState(
        yearMonth: YearMonth,
        monthTransactions: List<TransactionEntity>,
        allCategories: List<CategoryEntity>,
        allAccounts: List<AccountEntity>,
        pending: Int,
        inputs: BalanceInputs,
    ): LedgerUiState {
        val account = inputs.accountId
        // Fase 9.2: mirar una cuenta es mirar el mes a través de ella, no otra pantalla.
        val scoped = Ledger.scope(monthTransactions, account)
        // Reportes ya decide qué movimientos cuentan: lo *Por revisar* no suma y un traspaso
        // tampoco, porque la plata no se gastó, solo cambió de cuenta.
        val expenses = Reports.expenses(scoped)
        val income = Reports.income(scoped)

        val byCategory = Reports.byCategory(scoped, allCategories)
            .map { total ->
                CategorySlice(
                    category = total.category,
                    total = total.spent,
                    share = total.share,
                )
            }

        // 9.4: el saldo es de la cuenta —no del resultado filtrado— y se corta al cierre del mes
        // visible. Un mes futuro no tiene saldo y «Todas» tampoco.
        val cutoff = Balances.balanceCutoff(yearMonth, Dates.currentMonth(), System.currentTimeMillis())
        val balance = if (account != null && cutoff != null) {
            Balances.balanceAt(account, inputs.snapshots, inputs.transactions, cutoff)
        } else {
            null
        }

        return LedgerUiState(
            month = yearMonth,
            accountId = account,
            expenses = expenses,
            income = income,
            pendingCount = pending,
            slices = byCategory,
            budgetAlerts = Reports.budgetAlerts(scoped, allCategories),
            transactions = scoped,
            accounts = allAccounts.associateBy { it.id },
            categories = allCategories.associateBy { it.id },
            balance = balance,
            balanceVisible = account != null && cutoff != null,
        )
    }
}
