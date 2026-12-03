package cl.wenasea.wenagastos.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryKind
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.repo.AccountRepository
import cl.wenasea.wenagastos.data.repo.CategoryRepository
import cl.wenasea.wenagastos.data.repo.TransactionRepository
import cl.wenasea.wenagastos.domain.CategoryFields
import cl.wenasea.wenagastos.domain.CategoryTotal
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.domain.FixedProjection
import cl.wenasea.wenagastos.domain.Installments
import cl.wenasea.wenagastos.domain.Ledger
import cl.wenasea.wenagastos.domain.MonthPoint
import cl.wenasea.wenagastos.domain.Reports
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReportsUiState(
    val month: YearMonth = Dates.currentMonth(),
    /** Cuenta por la que se está mirando el reporte; `null` es «todas». */
    val accountId: Long? = null,
    /** Los últimos meses para el gráfico de barras, del más viejo al elegido. */
    val points: List<MonthPoint> = emptyList(),
    /** Categorías de gasto del mes, de mayor a menor. */
    val categories: List<CategoryTotal> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val accounts: Map<Long, AccountEntity> = emptyMap(),
    val categoriesById: Map<Long, CategoryEntity> = emptyMap(),
    val expenses: Long = 0L,
    val income: Long = 0L,
    val dailyAverage: Long = 0L,
    /** Gasto fijo del mes: las cuotas de tarjeta. */
    val fixedExpenses: Long = 0L,
    /** Gasto variable del mes: los débitos sueltos, ni cuota ni traspaso. */
    val variableExpenses: Long = 0L,
    /** Ahorro del mes: la pata que sale de un traspaso entre cuentas propias. */
    val savings: Long = 0L,
    /** Suma de los presupuestos configurados. */
    val budgetTotal: Long = 0L,
    /** Lo gastado dentro de las categorías que sí tienen presupuesto. */
    val budgetSpent: Long = 0L,
    /** Las compras en cuotas que todavía se están pagando, de la que más debe a la que menos. */
    val installments: List<Installments.Plan> = emptyList(),
    /**
     * Proyección plana de los fijos recurrentes (9.8). Solo existe en el mes actual; en cualquier
     * otro mes la tarjeta no aparece. `null` también cuando no hay fijos que proyectar.
     */
    val projection: FixedProjection? = null,
) {
    val balance: Long get() = income - expenses

    /** El nombre de la cuenta filtrada, para los títulos; `null` cuando se ven todas. */
    val accountName: String? get() = accountId?.let { id -> accounts[id]?.name }
}

/** Los datos de la base que alimentan un reporte, antes de recortarlos por cuenta o mes. */
private data class ReportsInputs(
    val monthTransactions: List<TransactionEntity>,
    val windowTransactions: List<TransactionEntity>,
    val allCategories: List<CategoryEntity>,
    val allAccounts: List<AccountEntity>,
    val installmentTransactions: List<TransactionEntity>,
)

class ReportsViewModel(
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
    private val accounts: AccountRepository,
) : ViewModel() {

    private val month = MutableStateFlow(Dates.currentMonth())

    /**
     * El filtro por cuenta no vuelve a consultar la base: el mes y la ventana ya llegaron enteros
     * y se recortan con `Ledger.scope`, igual que en Movimientos. Así «Todas», la tendencia y las
     * cuotas no pueden decir cosas distintas.
     */
    private val accountId = MutableStateFlow<Long?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ReportsUiState> = month
        .flatMapLatest { yearMonth ->
            val months = window(yearMonth)
            val currentMonth = Dates.currentMonth()
            combine(
                transactions.observeBetween(
                    Dates.monthStart(yearMonth),
                    Dates.monthEndExclusive(yearMonth),
                ),
                transactions.observeBetween(
                    Dates.monthStart(months.first()),
                    Dates.monthEndExclusive(yearMonth),
                ),
                categories.observeAll(),
                accounts.observeAll(),
                // Las cuotas no dependen del mes: una compra en 12 cuotas sigue viva aunque se esté
                // mirando un mes en que no se cobró.
                transactions.observeInstallments(),
            ) { monthTransactions, windowTransactions, allCategories, allAccounts, installments ->
                ReportsInputs(
                    monthTransactions = monthTransactions,
                    windowTransactions = windowTransactions,
                    allCategories = allCategories,
                    allAccounts = allAccounts,
                    installmentTransactions = installments,
                )
            }.combine(accountId) { inputs, account ->
                buildReportsState(
                    yearMonth = yearMonth,
                    months = months,
                    accountId = account,
                    monthTransactions = inputs.monthTransactions,
                    windowTransactions = inputs.windowTransactions,
                    allCategories = inputs.allCategories,
                    allAccounts = inputs.allAccounts,
                    installmentTransactions = inputs.installmentTransactions,
                    currentMonth = currentMonth,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ReportsUiState(),
        )

    fun previousMonth() = month.update { it.minusMonths(1) }

    fun nextMonth() = month.update { it.plusMonths(1) }

    fun selectMonth(yearMonth: YearMonth) {
        month.value = yearMonth
    }

    /** «Todas» pasa `null`; tocar una cuenta la filtra. */
    fun selectAccount(id: Long?) {
        accountId.value = id
    }

    /** Presupuesto mensual de una categoría; `null` lo quita. */
    fun setBudget(categoryId: Long, amount: Long?) {
        viewModelScope.launch { categories.setMonthlyBudget(categoryId, amount) }
    }

    /**
     * Alta o edición de una categoría desde Reportes → Presupuestos.
     *
     * Una nueva entra al final de su grupo: el orden es el mayor `sortOrder` del mismo tipo más
     * cinco, así no se cuela entre las que el usuario ya tiene ordenadas. Si la categoría cambió
     * de tipo, el orden se recalcula en el grupo nuevo; si no, se conserva.
     */
    fun saveCategory(original: CategoryEntity?, fields: CategoryFields) {
        viewModelScope.launch {
            val order = if (original == null || original.kind != fields.kind) {
                nextSortOrder(fields.kind)
            } else {
                original.sortOrder
            }
            val base = original ?: CategoryEntity(
                name = fields.name,
                emoji = fields.emoji,
                colorHex = fields.colorHex,
                kind = fields.kind,
                sortOrder = order,
            )
            categories.update(
                base.copy(
                    name = fields.name,
                    emoji = fields.emoji,
                    colorHex = fields.colorHex,
                    kind = fields.kind,
                    monthlyBudget = fields.monthlyBudget,
                    nature = fields.nature,
                    sortOrder = order,
                ),
            )
        }
    }

    /**
     * Saca la categoría del catálogo. No se borra: los movimientos ya anotados le apuntan y
     * perderían su clasificación, así que la historia se queda y la categoría deja de ofrecerse.
     */
    fun archiveCategory(category: CategoryEntity) {
        viewModelScope.launch { categories.update(category.copy(isArchived = true)) }
    }

    private fun nextSortOrder(kind: CategoryKind): Int {
        val max = state.value.categoriesById.values
            .filter { it.kind == kind }
            .maxOfOrNull { it.sortOrder }
        return (max ?: 0) + 5
    }

    /** Los 6 meses que terminan en [yearMonth], del más viejo al más nuevo. */
    private fun window(yearMonth: YearMonth): List<YearMonth> =
        (WINDOW_MONTHS - 1 downTo 0).map { yearMonth.minusMonths(it.toLong()) }

    private companion object {
        /** Cuántos meses muestra el gráfico de barras. */
        const val WINDOW_MONTHS = 6
    }
}

/**
 * Arma el estado de Reportes recortando el mes, la ventana de 6 meses y las cuotas a [accountId].
 *
 * Es una función pura y `internal` para poder probar el alcance por cuenta sin flujos ni base: con
 * `accountId = null` tiene que dar exactamente lo mismo que antes de R3.
 */
internal fun buildReportsState(
    yearMonth: YearMonth,
    months: List<YearMonth>,
    accountId: Long?,
    monthTransactions: List<TransactionEntity>,
    windowTransactions: List<TransactionEntity>,
    allCategories: List<CategoryEntity>,
    allAccounts: List<AccountEntity>,
    installmentTransactions: List<TransactionEntity>,
    currentMonth: YearMonth = Dates.currentMonth(),
): ReportsUiState {
    val scopedMonth = Ledger.scope(monthTransactions, accountId)
    val scopedWindow = Ledger.scope(windowTransactions, accountId)
    val scopedInstallments = Ledger.scope(installmentTransactions, accountId)
    val totals = Reports.byCategory(scopedMonth, allCategories)
    // 9.8: la proyección se ancla al último mes cerrado y solo se muestra en el mes actual. La
    // ventana ya está recortada por cuenta, así que el fijo de una cuenta no se cuela en otra.
    val projection = if (yearMonth == currentMonth) {
        Reports.fixedProjection(scopedWindow, allCategories, currentMonth)
    } else {
        null
    }
    return ReportsUiState(
        month = yearMonth,
        accountId = accountId,
        points = Reports.series(scopedWindow, months),
        categories = totals,
        transactions = scopedMonth,
        accounts = allAccounts.associateBy { it.id },
        categoriesById = allCategories.associateBy { it.id },
        expenses = Reports.expenses(scopedMonth),
        income = Reports.income(scopedMonth),
        dailyAverage = Reports.dailyAverage(scopedMonth, yearMonth),
        fixedExpenses = Reports.fixedExpenses(scopedMonth),
        variableExpenses = Reports.variableExpenses(scopedMonth),
        savings = Reports.savings(scopedMonth),
        // El tope es global: filtrar una cuenta no achica el presupuesto, solo el gasto que se
        // compara contra él. `budgetSpent` sale de las categorías ya recortadas.
        budgetTotal = Reports.totalBudget(allCategories),
        budgetSpent = totals.filter { it.budget != null }.sumOf { it.spent },
        installments = Installments.plans(scopedInstallments),
        projection = projection,
    )
}
