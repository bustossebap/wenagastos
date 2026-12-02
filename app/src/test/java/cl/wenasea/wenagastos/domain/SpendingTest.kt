package cl.wenasea.wenagastos.domain

import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.Institution
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Las reglas de gasto compartidas: una matriz de estado, dirección, traspaso, cuota y dos cuentas.
 * Cada cubo tiene que sumar lo mismo por los cuatro caminos —[Spending], [Reports], [Balances] y
 * [Credit]— para que Reportes, Saldos y Tarjetas no puedan divergir.
 */
class SpendingTest {

    private val santander = account(id = 1)
    private val mercadopago = account(id = 2)

    /** Un movimiento por cada combinación relevante de la matriz. */
    private val movements = listOf(
        // Confirmado, débito, suelto: variable.
        tx(id = 1, accountId = 1, amount = 10_000),
        // Por revisar: no cuenta en ningún cubo.
        tx(id = 2, accountId = 1, amount = 20_000, status = TransactionStatus.PENDING),
        // Confirmado, crédito: ingreso.
        tx(id = 3, accountId = 1, amount = 30_000, direction = Direction.CREDIT),
        // Confirmado, débito, traspaso: ahorro.
        tx(id = 4, accountId = 1, amount = 40_000, isTransfer = true),
        // Confirmado, débito, cuota: fijo.
        tx(id = 5, accountId = 1, amount = 50_000, installmentTotal = 3),
        // Otra cuenta, traspaso con cuota: suma en fijo y en ahorro a la vez.
        tx(id = 6, accountId = 2, amount = 60_000, isTransfer = true, installmentTotal = 4),
        // Por revisar y traspaso a la vez: no cuenta.
        tx(id = 7, accountId = 2, amount = 70_000, status = TransactionStatus.PENDING, isTransfer = true),
        // Crédito y traspaso: tampoco cuenta.
        tx(id = 8, accountId = 2, amount = 80_000, direction = Direction.CREDIT, isTransfer = true),
    )

    @Test
    fun `la matriz de estado direccion traspaso y cuota cae en el cubo correcto`() {
        assertEquals(
            listOf(10_000L, 30_000L, 50_000L),
            Spending.counted(movements).map { it.amount },
        )
        assertEquals(60_000L, Spending.expenses(movements))
        assertEquals(30_000L, Spending.income(movements))
        assertEquals(110_000L, Spending.fixed(movements))
        assertEquals(10_000L, Spending.variable(movements))
        assertEquals(100_000L, Spending.savings(movements))
    }

    @Test
    fun `un traspaso con cuota sigue sumando en fijo y en ahorro`() {
        val transferWithInstallment = tx(
            id = 90,
            accountId = 2,
            amount = 60_000,
            isTransfer = true,
            installmentTotal = 4,
        )

        // Comportamiento actual conservado: el traspaso no es gasto, pero su cuota es fija y su
        // pata que sale es ahorro.
        assertEquals(0L, Spending.expenses(listOf(transferWithInstallment)))
        assertEquals(60_000L, Spending.fixed(listOf(transferWithInstallment)))
        assertEquals(60_000L, Spending.savings(listOf(transferWithInstallment)))
    }

    @Test
    fun `Reports y Balances dan el mismo total sumando las cuentas`() {
        val accounts = listOf(santander, mercadopago)

        val spend = Balances.monthSpendByAccount(movements, accounts)
        assertEquals(Reports.expenses(movements), spend.values.sum())
        assertEquals(
            Reports.fixedExpenses(movements),
            accounts.sumOf { Balances.fixedExpensesByAccount(movements, it.id) },
        )
        assertEquals(
            Reports.variableExpenses(movements),
            accounts.sumOf { Balances.variableExpensesByAccount(movements, it.id) },
        )
        assertEquals(
            Reports.savings(movements),
            accounts.sumOf { Balances.savingsByAccount(movements, it.id) },
        )
    }

    @Test
    fun `Credit coincide con Spending dentro del ciclo de la tarjeta`() {
        val today = LocalDate.of(2026, 11, 21)
        val card = account(id = 3, kind = AccountKind.CREDIT, statementDay = 25)
        val cycle = Credit.cycle(card, today)!!

        val cycleMovements = listOf(
            tx(id = 1, accountId = 3, amount = 10_000, date = LocalDate.of(2026, 10, 24)),
            tx(id = 2, accountId = 3, amount = 20_000, date = LocalDate.of(2026, 10, 25)),
            tx(id = 3, accountId = 3, amount = 30_000, date = LocalDate.of(2026, 11, 1)),
            tx(id = 4, accountId = 3, amount = 40_000, date = LocalDate.of(2026, 11, 2), status = TransactionStatus.PENDING),
            tx(id = 5, accountId = 3, amount = 50_000, date = LocalDate.of(2026, 11, 3), isTransfer = true),
            tx(id = 6, accountId = 3, amount = 60_000, date = LocalDate.of(2026, 11, 4), direction = Direction.CREDIT),
            tx(id = 7, accountId = 1, amount = 70_000, date = LocalDate.of(2026, 11, 5)),
        )
        val inCycle = cycleMovements.filter {
            it.accountId == card.id && it.occurredAt >= cycle.start
        }

        assertEquals(50_000L, Credit.spent(cycleMovements, card.id, cycle))
        assertEquals(Spending.expenses(inCycle), Credit.spent(cycleMovements, card.id, cycle))
    }

    private fun account(
        id: Long,
        kind: AccountKind = AccountKind.CHECKING,
        statementDay: Int? = null,
    ) = AccountEntity(
        id = id,
        name = "Cuenta $id",
        institution = Institution.SANTANDER,
        kind = kind,
        colorHex = "#FF0000",
        statementDay = statementDay,
    )

    private fun tx(
        id: Long,
        accountId: Long,
        amount: Long,
        direction: Direction = Direction.DEBIT,
        date: LocalDate = LocalDate.of(2026, 11, 10),
        status: TransactionStatus = TransactionStatus.CONFIRMED,
        isTransfer: Boolean = false,
        installmentTotal: Int? = null,
    ) = TransactionEntity(
        id = id,
        accountId = accountId,
        occurredAt = Dates.startOfDay(date),
        amount = amount,
        direction = direction,
        merchantRaw = "Comercio",
        merchantNorm = "comercio",
        status = status,
        isTransfer = isTransfer,
        installmentTotal = installmentTotal,
    )
}
