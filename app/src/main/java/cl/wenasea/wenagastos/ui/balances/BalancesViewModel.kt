package cl.wenasea.wenagastos.ui.balances

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.data.local.entity.AccountSnapshotEntity
import cl.wenasea.wenagastos.data.local.entity.SnapshotSource
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.repo.AccountRepository
import cl.wenasea.wenagastos.data.repo.SnapshotRepository
import cl.wenasea.wenagastos.data.repo.TransactionRepository
import cl.wenasea.wenagastos.domain.AccountBalance
import cl.wenasea.wenagastos.domain.Balances
import cl.wenasea.wenagastos.domain.Credit
import cl.wenasea.wenagastos.domain.CreditUsage
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.domain.InstitutionBalance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BalancesUiState(
    val institutions: List<InstitutionBalance> = emptyList(),
    /** Gasto del mes en curso por cuenta: lo que se lleva la tarjeta de cada cuenta. */
    val monthSpend: Map<Long, Long> = emptyMap(),
    /** Cuotas fijas del mes (Fijos del desglose), solo cuentas de efectivo. */
    val totalFixed: Long = 0L,
    /** Gastos variables del mes, solo cuentas de efectivo. */
    val totalVariable: Long = 0L,
    /** Ahorros del mes (traspasos), solo cuentas de efectivo. */
    val totalSavings: Long = 0L,
    /** Cupo, ciclo y compras del ciclo de cada tarjeta de crédito, por id de cuenta. */
    val credit: Map<Long, CreditUsage> = emptyMap(),
    val loaded: Boolean = false,
) {
    /** Todas las cuentas activas, en el orden del cálculo (por id). */
    val rows: List<AccountBalance> get() = institutions.flatMap { it.accounts }

    /** La plata que hay: cta. cte., ahorro/billetera y efectivo. */
    val cash: List<AccountBalance> get() = rows.filter { it.account.kind != AccountKind.CREDIT }

    /** Lo que se debe: las tarjetas de crédito van aparte de la plata. */
    val cards: List<AccountBalance> get() = rows.filter { it.account.kind == AccountKind.CREDIT }

    /**
     * El patrimonio es **solo el efectivo**: la suma de los saldos conocidos de las cuentas.
     * La deuda de una tarjeta no se resta acá, porque no es plata que se haya ido de la cuenta
     * (la tarjeta tiene su propio bloque, con su cupo) y restarla dejaría un patrimonio que no
     * es lo que se puede girar.
     */
    val total: Long get() = cash.sumOf { it.balance ?: 0L }

    val accountCount: Int get() = rows.size

    val knownCount: Int get() = cash.count { it.known }

    val unknownCount: Int get() = cash.size - knownCount

    val hasBalances: Boolean get() = knownCount > 0

    val hasCards: Boolean get() = cards.isNotEmpty()

    /** Suma de lo que queda disponible en las tarjetas que tienen cupo y deuda anotados. */
    val creditAvailable: Long get() =
        cards.sumOf { row -> credit[row.account.id]?.available ?: 0L }

    /** Suma de los cupos escritos, para decir «de cuánto». */
    val creditLimit: Long get() = cards.sumOf { it.account.creditLimit ?: 0L }

    /** Cuántas tarjetas aportan al cupo disponible; el resto no tiene cupo o deuda escrita. */
    val creditKnown: Int get() = cards.count { credit[it.account.id]?.available != null }
}

/**
 * El aviso que deja el borrado de movimientos de una cuenta: cuántos se fueron, o el error.
 * La pantalla lo muestra y lo descarta.
 */
data class DeleteResult(val message: String, val failed: Boolean = false)

/**
 * Saldos por cuenta (Fase 7).
 *
 * El cálculo no se guarda: se arma con el último corte de cada cuenta (tabla
 * `account_snapshots`) más los movimientos confirmados posteriores. Por eso la pantalla se
 * corrige sola cuando llega una notificación, se edita un movimiento o se escribe un saldo.
 *
 * Desde la Fase 7.1 la tarjeta de crédito suma `Credit`: cupo, ciclo en curso y compras del ciclo.
 * Ese cálculo es aparte del saldo a propósito —el saldo es lo que dijo el banco, las compras del
 * ciclo son lo que llegó por aviso— y se lee con una sola consulta de movimientos por la ventana
 * de dos meses, no una por tarjeta.
 */
class BalancesViewModel(
    accounts: AccountRepository,
    private val snapshots: SnapshotRepository,
    private val transactions: TransactionRepository,
) : ViewModel() {

    private val month = Dates.currentMonth()

    /**
     * Ventana para el ciclo de las tarjetas: un ciclo nunca empieza antes del día 1 del mes
     * anterior (el día de corte más tardío es el 31), así que dos meses cubren cualquiera sin
     * tener que reconstruir la consulta cuando se edita el día de corte.
     */
    private val cycleFrom = Dates.monthStart(month.minusMonths(1))

    /** Resultado del último borrado de movimientos: la pantalla lo muestra y lo descarta. */
    private val _deleteResult = MutableStateFlow<DeleteResult?>(null)
    val deleteResult: StateFlow<DeleteResult?> = _deleteResult

    val state: StateFlow<BalancesUiState> = combine(
    accounts.observeActive(),
    snapshots.observeAll(),
    transactions.observeSinceSnapshotCutoffs(),
    transactions.observeBetween(Dates.monthStart(month), Dates.monthEndExclusive(month)),
    transactions.observeBetween(cycleFrom, Long.MAX_VALUE),
) { active, cuts, afterCutoff, monthTransactions, cycleTransactions ->
    val institutions = Balances.institutions(active, cuts, afterCutoff)
    val monthSpend = Balances.monthSpendByAccount(monthTransactions, active)
    val rows = institutions.flatMap { it.accounts }
    val (totalFixed, totalVariable, totalSavings) = breakdownTotals(rows, monthTransactions)
    BalancesUiState(
        institutions = institutions,
        monthSpend = monthSpend,
        totalFixed = totalFixed,
        totalVariable = totalVariable,
        totalSavings = totalSavings,
        credit = rows
            .filter { it.account.kind == AccountKind.CREDIT }
            .associate { row -> row.account.id to Credit.usage(row.account, row.balance, cycleTransactions) },
        loaded = true,
    )
}.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BalancesUiState(),
    )

    /**
     * Escribe el saldo que el banco muestra **ahora**. El corte queda con la hora del teléfono:
     * lo que ya está registrado antes de este instante se considera incluido en ese saldo, y lo
     * que llegue después lo mueve solo.
     *
     * En una tarjeta (`credit = true`) el número que se escribe es la **deuda**, no el saldo:
     * `Credit.balanceFromDebt` la guarda negativa para que se reste del cupo.
     *
     * Devuelve `false` si el texto no es un monto, para que el diálogo no se cierre en vano.
     */
    fun saveBalance(accountId: Long, input: String, credit: Boolean = false): Boolean {
        val balance = (if (credit) Credit.balanceFromDebt(input) else parseBalance(input))
            ?: return false
        viewModelScope.launch {
            snapshots.add(
                AccountSnapshotEntity(
                    accountId = accountId,
                    asOf = System.currentTimeMillis(),
                    balance = balance,
                    source = SnapshotSource.MANUAL,
                ),
            )
        }
        return true
    }

    /** Borra el último saldo de la cuenta: manda el corte anterior o el saldo vuelve a no saberse. */
    fun clearBalance(accountId: Long) {
        viewModelScope.launch { snapshots.forgetLatest(accountId) }
    }

    /** Cuántos movimientos tiene la cuenta: el diálogo de borrado lo dice antes de borrar. */
    suspend fun countMovements(accountId: Long): Int = transactions.countForAccount(accountId)

    /**
     * Borra **todos** los movimientos de una cuenta para volver a importarla.
     *
     * No es «deshacer la última importación» (esa vive en `StatementImportRepository` y respeta lo
     * que el usuario corrigió): acá se va todo, avisos incluidos, que es lo que hace falta cuando
     * se reimporta el mes completo. El corte de saldo se queda, así que el saldo de la cuenta pasa
     * a ser lo que el banco dijo en ese corte; y la otra pata de un traspaso, que está en otra
     * cuenta, queda sin pareja.
     */
    fun deleteMovements(accountId: Long) {
        viewModelScope.launch {
            _deleteResult.value = try {
                val removed = transactions.deleteForAccount(accountId)
                DeleteResult(
                    when (removed) {
                        0 -> "No había movimientos para borrar."
                        1 -> "Se borró 1 movimiento."
                        else -> "Se borraron $removed movimientos."
                    },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DeleteResult(
                    "No se pudieron borrar los movimientos: ${e.message ?: e::class.java.simpleName}",
                    failed = true,
                )
            }
        }
    }

    /** La pantalla ya mostró el resultado del borrado. */
    fun clearDeleteResult() {
        _deleteResult.value = null
    }
}

/**
 * El desglose Fijos · Variables · Ahorros de Saldos. Suma solo las cuentas de efectivo: una
 * tarjeta de crédito tiene su propio bloque y sus cuotas y compras son deuda, no gasto del mes de
 * la cuenta (`docs/pruebas.md`). Devuelve (fijos, variables, ahorros).
 */
internal fun breakdownTotals(
    rows: List<AccountBalance>,
    monthTransactions: List<TransactionEntity>,
): Triple<Long, Long, Long> {
    val cash = rows.filter { it.account.kind != AccountKind.CREDIT }
    return Triple(
        cash.sumOf { Balances.fixedExpensesByAccount(monthTransactions, it.account.id) },
        cash.sumOf { Balances.variableExpensesByAccount(monthTransactions, it.account.id) },
        cash.sumOf { Balances.savingsByAccount(monthTransactions, it.account.id) },
    )
}

/**
 * Acepta "1.250.000", "$1250000" y "-45.000". El signo es parte del dato: un saldo negativo es
 * una deuda (la tarjeta de crédito usada o un sobregiro), no un error de tipeo.
 */
internal fun parseBalance(text: String): Long? {
    val trimmed = text.trim()
    val digits = trimmed.filter(Char::isDigit)
    if (digits.isEmpty()) return null
    val value = digits.toLongOrNull() ?: return null
    return if (trimmed.startsWith("-")) -value else value
}
