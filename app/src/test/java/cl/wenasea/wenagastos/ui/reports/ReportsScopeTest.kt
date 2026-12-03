package cl.wenasea.wenagastos.ui.reports

import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryKind
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.Institution
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus
import cl.wenasea.wenagastos.domain.Dates
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R3: el reporte recortado por cuenta.
 *
 * `buildReportsState` es la misma función que usa el ViewModel, así que estas pruebas fijan el
 * alcance sin flujos: «Todas» no cambia, una cuenta recorta mes, tendencia, desglose, categorías y
 * cuotas, y el presupuesto sigue siendo global aunque el gasto sea de la cuenta.
 */
class ReportsScopeTest {

    private val noviembre = YearMonth.of(2026, 11)
    private val octubre = YearMonth.of(2026, 10)
    private val ventana = listOf(octubre, noviembre)

    private val comida = category(id = 10L, name = "Comida", budget = 100_000L)
    private val categorias = listOf(comida)

    private val cuentaA = account(id = 1L, name = "Cuenta A", kind = AccountKind.CHECKING)
    private val cuentaB = account(id = 2L, name = "Tarjeta B", kind = AccountKind.CREDIT)
    private val cuentaVacia = account(id = 3L, name = "Cuenta quieta", kind = AccountKind.SAVINGS)
    private val cuentas = listOf(cuentaA, cuentaB, cuentaVacia)

    private val mes = listOf(
        // Cuenta A: un gasto variable y un ingreso.
        tx(30_000L, accountId = 1L, categoryId = 10L, date = LocalDate.of(2026, 11, 5)),
        tx(
            200_000L,
            accountId = 1L,
            direction = Direction.CREDIT,
            date = LocalDate.of(2026, 11, 1),
        ),
        // Tarjeta B: una cuota fija, un traspaso y un pendiente que no suma.
        tx(
            50_000L,
            accountId = 2L,
            categoryId = 10L,
            date = LocalDate.of(2026, 11, 7),
            installmentTotal = 3,
            installmentNumber = 2,
        ),
        tx(
            40_000L,
            accountId = 2L,
            date = LocalDate.of(2026, 11, 8),
            isTransfer = true,
        ),
        tx(
            99_000L,
            accountId = 2L,
            date = LocalDate.of(2026, 11, 9),
            status = TransactionStatus.PENDING,
        ),
    )

    private val ventanaMovimientos = mes + listOf(
        tx(20_000L, accountId = 1L, date = LocalDate.of(2026, 10, 10)),
        tx(10_000L, accountId = 2L, date = LocalDate.of(2026, 10, 11)),
    )

    // Dos cuotas de la misma compra en la tarjeta B; la cuenta A no tiene cuotas.
    private val cuotas = listOf(
        tx(
            50_000L,
            accountId = 2L,
            date = LocalDate.of(2026, 10, 7),
            installmentTotal = 3,
            installmentNumber = 1,
        ),
        tx(
            50_000L,
            accountId = 2L,
            date = LocalDate.of(2026, 11, 7),
            installmentTotal = 3,
            installmentNumber = 2,
        ),
    )

    @Test
    fun `todas conserva el mes completo`() {
        val state = state(accountId = null)

        assertNull(state.accountId)
        assertNull(state.accountName)
        assertEquals(5, state.transactions.size)
        assertEquals(80_000L, state.expenses)
        assertEquals(200_000L, state.income)
        assertEquals(50_000L, state.fixedExpenses)
        assertEquals(30_000L, state.variableExpenses)
        assertEquals(40_000L, state.savings)
        assertEquals(80_000L, state.categories.single().spent)
        assertEquals(100_000L, state.budgetTotal)
        assertEquals(80_000L, state.budgetSpent)
        assertEquals(80_000L, state.points.last().expenses)
    }

    @Test
    fun `una cuenta recorta gastos ingresos desglose y categorias`() {
        val a = state(accountId = 1L)

        assertEquals(1L, a.accountId)
        assertEquals("Cuenta A", a.accountName)
        assertEquals(2, a.transactions.size)
        assertEquals(30_000L, a.expenses)
        assertEquals(200_000L, a.income)
        assertEquals(0L, a.fixedExpenses)
        assertEquals(30_000L, a.variableExpenses)
        assertEquals(0L, a.savings)
        assertEquals(30_000L, a.categories.single().spent)
        // El presupuesto no se escala: es el mismo tope global, con el gasto de la cuenta.
        assertEquals(100_000L, a.budgetTotal)
        assertEquals(30_000L, a.budgetSpent)
    }

    @Test
    fun `la tarjeta suma su cuota y su traspaso pero no el pendiente`() {
        val b = state(accountId = 2L)

        assertEquals(50_000L, b.expenses)
        assertEquals(0L, b.income)
        assertEquals(50_000L, b.fixedExpenses)
        assertEquals(0L, b.variableExpenses)
        assertEquals(40_000L, b.savings)
        assertEquals(50_000L, b.budgetSpent)
    }

    @Test
    fun `la tendencia y las cuotas tambien se recortan por cuenta`() {
        val a = state(accountId = 1L)
        val b = state(accountId = 2L)

        assertEquals(20_000L, a.points.first().expenses)
        assertEquals(30_000L, a.points.last().expenses)
        assertTrue(a.installments.isEmpty())

        assertEquals(10_000L, b.points.first().expenses)
        assertEquals(50_000L, b.points.last().expenses)
        assertEquals(1, b.installments.size)
        assertEquals(2L, b.installments.single().accountId)
    }

    @Test
    fun `una cuenta sin movimientos en el mes queda en cero sin romper`() {
        val vacia = state(accountId = 3L)

        assertEquals(0, vacia.transactions.size)
        assertEquals(0L, vacia.expenses)
        assertEquals(0L, vacia.income)
        assertEquals(0L, vacia.dailyAverage)
        assertTrue(vacia.categories.isEmpty())
        assertTrue(vacia.installments.isEmpty())
        assertEquals(100_000L, vacia.budgetTotal)
        assertEquals(0L, vacia.budgetSpent)
    }

    @Test
    fun `el mes elegido y la cuenta no se pisan`() {
        val state = buildReportsState(
            yearMonth = diciembre,
            months = listOf(noviembre, diciembre),
            accountId = 1L,
            monthTransactions = emptyList(),
            windowTransactions = ventanaMovimientos,
            allCategories = categorias,
            allAccounts = cuentas,
            installmentTransactions = cuotas,
        )

        assertEquals(diciembre, state.month)
        assertEquals(1L, state.accountId)
        assertEquals("Cuenta A", state.accountName)
        assertEquals(30_000L, state.points.first().expenses)
    }

    private val diciembre = YearMonth.of(2026, 12)

    private fun state(accountId: Long?): ReportsUiState = buildReportsState(
        yearMonth = noviembre,
        months = ventana,
        accountId = accountId,
        monthTransactions = mes,
        windowTransactions = ventanaMovimientos,
        allCategories = categorias,
        allAccounts = cuentas,
        installmentTransactions = cuotas,
    )

    private fun tx(
        amount: Long,
        accountId: Long,
        direction: Direction = Direction.DEBIT,
        categoryId: Long? = null,
        date: LocalDate,
        status: TransactionStatus = TransactionStatus.CONFIRMED,
        isTransfer: Boolean = false,
        installmentTotal: Int? = null,
        installmentNumber: Int? = null,
    ) = TransactionEntity(
        accountId = accountId,
        occurredAt = Dates.startOfDay(date),
        amount = amount,
        direction = direction,
        merchantRaw = "Comercio",
        merchantNorm = "comercio",
        categoryId = categoryId,
        status = status,
        isTransfer = isTransfer,
        installmentTotal = installmentTotal,
        installmentNumber = installmentNumber,
    )

    private fun category(id: Long, name: String, budget: Long?) = CategoryEntity(
        id = id,
        name = name,
        emoji = "🍔",
        colorHex = "#FF0000",
        kind = CategoryKind.EXPENSE,
        monthlyBudget = budget,
    )

    private fun account(id: Long, name: String, kind: AccountKind) = AccountEntity(
        id = id,
        name = name,
        institution = Institution.SANTANDER,
        kind = kind,
        colorHex = "#EC0000",
    )
}
