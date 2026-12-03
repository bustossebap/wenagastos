package cl.wenasea.wenagastos.ui.reports

import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryKind
import cl.wenasea.wenagastos.data.local.entity.CategoryNature
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.Institution
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.domain.Reports
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * R4 (9.8): la proyección de gastos fijos recurrentes.
 *
 * La base es el último mes cerrado —el anterior al mes actual— y solo suma débitos confirmados,
 * sin cuota ni traspaso, de categorías FIJO activas. El mismo monto se repite en el mes actual y
 * los dos siguientes; el mes visible tiene que ser el actual. Los totales de 9.5b (donde «fijo»
 * sigue siendo la cuota) y la tendencia no cambian.
 */
class ReportsProjectionTest {

    private val currentMonth = YearMonth.of(2026, 12)
    private val baseMonth = YearMonth.of(2026, 11)
    private val months = listOf(YearMonth.of(2026, 10), baseMonth, currentMonth)

    private val fijo = category(id = 10, name = "Arriendo", nature = CategoryNature.FIXED)
    private val variable = category(id = 11, name = "Gustitos", nature = CategoryNature.VARIABLE)
    private val ahorro = category(id = 12, name = "Ahorro", nature = CategoryNature.SAVINGS)
    private val fijoArchivado = category(
        id = 13,
        name = "Fijo viejo",
        nature = CategoryNature.FIXED,
        archived = true,
    )
    private val categories = listOf(fijo, variable, ahorro, fijoArchivado)

    private val cuentaA = account(id = 1, name = "Cuenta A")
    private val tarjetaB = account(id = 2, name = "Tarjeta B")
    private val cuentaQuieta = account(id = 3, name = "Cuenta quieta")
    private val accounts = listOf(cuentaA, tarjetaB, cuentaQuieta)

    // Noviembre: la base. Hay un movimiento por cada caso que debe quedar fuera.
    private val noviembre = listOf(
        // Dos fijos normales de la cuenta A.
        tx(30_000L, accountId = 1, categoryId = 10, date = LocalDate.of(2026, 11, 5)),
        tx(20_000L, accountId = 1, categoryId = 10, date = LocalDate.of(2026, 11, 6)),
        // Un fijo de la tarjeta B.
        tx(70_000L, accountId = 2, categoryId = 10, date = LocalDate.of(2026, 11, 7)),
        // Fijo con cuota: no entra, ya está en «Cuotas por pagar».
        tx(
            50_000L,
            accountId = 1,
            categoryId = 10,
            date = LocalDate.of(2026, 11, 8),
            installmentTotal = 3,
            installmentNumber = 1,
        ),
        // Variable, ahorro y traspaso: no son fijos recurrentes.
        tx(40_000L, accountId = 1, categoryId = 11, date = LocalDate.of(2026, 11, 9)),
        tx(35_000L, accountId = 1, categoryId = 12, date = LocalDate.of(2026, 11, 10)),
        tx(
            45_000L,
            accountId = 1,
            categoryId = 10,
            date = LocalDate.of(2026, 11, 11),
            isTransfer = true,
        ),
        // Pendiente e ignorado: no cuentan.
        tx(
            25_000L,
            accountId = 1,
            categoryId = 10,
            date = LocalDate.of(2026, 11, 12),
            status = TransactionStatus.PENDING,
        ),
        tx(
            26_000L,
            accountId = 1,
            categoryId = 10,
            date = LocalDate.of(2026, 11, 13),
            status = TransactionStatus.IGNORED,
        ),
        // Ingreso: no es gasto.
        tx(
            100_000L,
            accountId = 1,
            date = LocalDate.of(2026, 11, 14),
            direction = Direction.CREDIT,
        ),
        // Categoría FIJO archivada: no se proyecta.
        tx(60_000L, accountId = 1, categoryId = 13, date = LocalDate.of(2026, 11, 15)),
        // Sin categoría: tampoco.
        tx(15_000L, accountId = 1, date = LocalDate.of(2026, 11, 16)),
    )

    // Diciembre: el mes visible. Su cuota fija sigue siendo «fijo» de 9.5b, y un fijo normal de
    // diciembre no debe alterar la base de noviembre.
    private val diciembre = listOf(
        tx(
            15_000L,
            accountId = 1,
            categoryId = 10,
            date = LocalDate.of(2026, 12, 2),
            installmentTotal = 6,
            installmentNumber = 1,
        ),
        tx(10_000L, accountId = 1, categoryId = 10, date = LocalDate.of(2026, 12, 3)),
        tx(5_000L, accountId = 1, categoryId = 11, date = LocalDate.of(2026, 12, 4)),
    )

    private val windowTransactions = noviembre + diciembre

    @Test
    fun `la base suma solo los fijos propios sin cuota ni traspaso`() {
        val projection = Reports.fixedProjection(windowTransactions, categories, currentMonth)

        assertNotNull(projection)
        assertEquals(baseMonth, projection!!.baseMonth)
        // 30.000 + 20.000 de la cuenta A + 70.000 de la tarjeta B.
        assertEquals(120_000L, projection.monthly)
        assertEquals(
            listOf(currentMonth, YearMonth.of(2027, 1), YearMonth.of(2027, 2)),
            projection.months,
        )
    }

    @Test
    fun `sin fijos en el ultimo mes cerrado no hay tarjeta`() {
        val soloVariables = listOf(
            tx(40_000L, accountId = 1, categoryId = 11, date = LocalDate.of(2026, 11, 9)),
            tx(35_000L, accountId = 1, categoryId = 12, date = LocalDate.of(2026, 11, 10)),
        )

        assertNull(Reports.fixedProjection(soloVariables, categories, currentMonth))
        assertNull(state(windowTransactions = soloVariables).projection)
    }

    @Test
    fun `todas proyecta la suma de las cuentas en el mes actual`() {
        val all = state()

        assertEquals(120_000L, all.projection!!.monthly)
        assertEquals(
            listOf(currentMonth, YearMonth.of(2027, 1), YearMonth.of(2027, 2)),
            all.projection!!.months,
        )
        // 9.5b no cambia: «fijo» sigue siendo la cuota de diciembre y la tendencia es la de siempre.
        assertEquals(15_000L, all.fixedExpenses)
        assertEquals(15_000L, all.variableExpenses)
        assertEquals(30_000L, all.points.last().expenses)
    }

    @Test
    fun `una cuenta recorta la base y deja las otras afuera`() {
        val a = state(accountId = 1L)
        val b = state(accountId = 2L)

        assertEquals(50_000L, a.projection!!.monthly)
        assertEquals(70_000L, b.projection!!.monthly)
        assertEquals(a.projection!!.months, b.projection!!.months)
    }

    @Test
    fun `una cuenta sin fijos no proyecta aunque otra los tenga`() {
        assertNull(state(accountId = 3L).projection)
        assertEquals(120_000L, state().projection!!.monthly)
    }

    @Test
    fun `la proyeccion solo aparece en el mes actual`() {
        assertNotNull(state(yearMonth = currentMonth).projection)
        assertNull(
            state(yearMonth = baseMonth, monthTransactions = noviembre).projection,
        )
        assertNull(
            state(yearMonth = YearMonth.of(2027, 1), monthTransactions = emptyList()).projection,
        )
    }

    private fun state(
        yearMonth: YearMonth = currentMonth,
        accountId: Long? = null,
        monthTransactions: List<TransactionEntity> = diciembre,
        windowTransactions: List<TransactionEntity> = this.windowTransactions,
    ): ReportsUiState = buildReportsState(
        yearMonth = yearMonth,
        months = months,
        accountId = accountId,
        monthTransactions = monthTransactions,
        windowTransactions = windowTransactions,
        allCategories = categories,
        allAccounts = accounts,
        installmentTransactions = windowTransactions,
        currentMonth = currentMonth,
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

    private fun category(
        id: Long,
        name: String,
        nature: CategoryNature,
        archived: Boolean = false,
    ) = CategoryEntity(
        id = id,
        name = name,
        emoji = "🏠",
        colorHex = "#FF0000",
        kind = CategoryKind.EXPENSE,
        nature = nature,
        isArchived = archived,
    )

    private fun account(id: Long, name: String) = AccountEntity(
        id = id,
        name = name,
        institution = Institution.SANTANDER,
        kind = AccountKind.CHECKING,
        colorHex = "#EC0000",
    )
}
