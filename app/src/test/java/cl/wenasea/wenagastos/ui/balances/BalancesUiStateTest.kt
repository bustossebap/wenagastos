package cl.wenasea.wenagastos.ui.balances

import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.Institution
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus
import cl.wenasea.wenagastos.domain.AccountBalance
import cl.wenasea.wenagastos.domain.Dates
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * El desglose Fijos · Variables · Ahorros de *Saldos* suma **solo las cuentas de efectivo**
 * (`docs/pruebas.md`). Una tarjeta de crédito tiene sus propias cuotas y compras, y esas no entran
 * en este corte: son deuda, no gasto del mes de la cuenta. `breakdownTotals` es el cálculo que
 * llena `BalancesUiState.totalFixed/totalVariable/totalSavings`.
 */
class BalancesUiStateTest {

    private val checking = AccountEntity(
        id = 1,
        name = "Cuenta corriente",
        institution = Institution.SANTANDER,
        kind = AccountKind.CHECKING,
        colorHex = "#FF0000",
    )
    private val card = AccountEntity(
        id = 3,
        name = "CMR",
        institution = Institution.FALABELLA,
        kind = AccountKind.CREDIT,
        colorHex = "#00FF00",
    )

    private fun rows(vararg accounts: AccountEntity) = accounts.map { AccountBalance(it, null, 0L, 0) }

    private fun tx(
        accountId: Long,
        amount: Long,
        installmentTotal: Int? = null,
        isTransfer: Boolean = false,
    ) = TransactionEntity(
        accountId = accountId,
        occurredAt = Dates.startOfDay(LocalDate.of(2026, 11, 10)),
        amount = amount,
        direction = Direction.DEBIT,
        merchantRaw = "Comercio",
        merchantNorm = "comercio",
        status = TransactionStatus.CONFIRMED,
        isTransfer = isTransfer,
        installmentTotal = installmentTotal,
    )

    @Test
    fun `el desglose suma solo las cuentas de efectivo`() {
        // La tarjeta tiene cuotas (fijos), compras sueltas (variables) y un pago (ahorro) por
        // mucho más; ninguno puede aparecer en el desglose de Saldos.
        val movements = listOf(
            tx(1, 5_000L, installmentTotal = 3),
            tx(1, 7_000L),
            tx(1, 2_000L, isTransfer = true),
            tx(3, 90_000L, installmentTotal = 12),
            tx(3, 80_000L),
            tx(3, 70_000L, isTransfer = true),
        )

        val (fixed, variable, savings) = breakdownTotals(rows(checking, card), movements)

        assertEquals(5_000L, fixed)
        assertEquals(7_000L, variable)
        assertEquals(2_000L, savings)
    }

    @Test
    fun `sin cuentas de efectivo el desglose queda en cero`() {
        val movements = listOf(
            tx(3, 90_000L, installmentTotal = 12),
            tx(3, 80_000L),
            tx(3, 70_000L, isTransfer = true),
        )

        val (fixed, variable, savings) = breakdownTotals(rows(card), movements)

        assertEquals(0L, fixed)
        assertEquals(0L, variable)
        assertEquals(0L, savings)
    }
}
