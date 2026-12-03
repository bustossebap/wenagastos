package cl.wenasea.wenagastos.domain

import cl.wenasea.wenagastos.data.local.entity.AccountSnapshotEntity
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * El saldo corrido de un mes (9.4). Es una función pura: recibe los cortes y los movimientos ya
 * cargados y un límite exclusivo. Fija las decisiones que lo hacen honesto: gana el último corte
 * **anterior** al límite —nunca el más nuevo global—, los pendientes e ignorados no mueven nada y
 * el traspaso sí mueve la cuenta.
 */
class BalanceAtTest {

    private val accountId = 1L

    private fun snapshot(
        id: Long = 1,
        accountId: Long = this.accountId,
        asOf: Long = 1_000L,
        balance: Long,
    ) = AccountSnapshotEntity(
        id = id,
        accountId = accountId,
        asOf = asOf,
        balance = balance,
    )

    private fun movement(
        id: Long = 1,
        accountId: Long = this.accountId,
        amount: Long = 10_000L,
        direction: Direction = Direction.DEBIT,
        at: Long = 2_000L,
        status: TransactionStatus = TransactionStatus.CONFIRMED,
        isTransfer: Boolean = false,
        transferAccountId: Long? = null,
    ) = TransactionEntity(
        id = id,
        accountId = accountId,
        occurredAt = at,
        amount = amount,
        direction = direction,
        merchantRaw = "Comercio",
        merchantNorm = "comercio",
        status = status,
        isTransfer = isTransfer,
        transferAccountId = transferAccountId,
    )

    @Test
    fun `sin corte anterior al limite el saldo no se sabe y no es cero`() {
        val later = snapshot(asOf = 5_000L, balance = 100_000L)

        assertNull(Balances.balanceAt(accountId, listOf(later), emptyList(), 1_000L))
        assertNull(Balances.balanceAt(accountId, emptyList(), listOf(movement()), 1_000L))
    }

    @Test
    fun `el saldo es el corte mas lo confirmado entre el corte y el limite`() {
        val cut = snapshot(asOf = 1_000L, balance = 100_000L)
        val movements = listOf(
            movement(id = 1, at = 500L, amount = 999_999L), // antes del corte: ya está dentro
            movement(id = 2, at = 1_000L, amount = 999_999L), // en el corte: también
            movement(id = 3, at = 2_000L, amount = 30_000L),
            movement(id = 4, at = 3_000L, amount = 5_000L, direction = Direction.CREDIT),
            movement(id = 5, at = 4_000L, amount = 999_999L, status = TransactionStatus.PENDING),
            movement(id = 6, at = 5_000L, amount = 999_999L, status = TransactionStatus.IGNORED),
            movement(id = 7, at = 6_000L, accountId = 2, amount = 999_999L),
            movement(id = 8, at = 7_000L, amount = 999_999L), // en el límite: fuera
        )

        val balance = Balances.balanceAt(accountId, listOf(cut), movements, beforeExclusive = 7_000L)

        assertEquals(100_000L - 30_000L + 5_000L, balance)
    }

    @Test
    fun `gana el ultimo corte anterior al limite y no el mas nuevo global`() {
        val first = snapshot(id = 1, asOf = 1_000L, balance = 10_000L)
        val middle = snapshot(id = 2, asOf = 5_000L, balance = 50_000L)
        val later = snapshot(id = 3, asOf = 9_000L, balance = 90_000L)
        val movements = listOf(
            movement(id = 1, at = 2_000L, amount = 30_000L), // antes del corte elegido: fuera
            movement(id = 2, at = 6_000L, amount = 7_000L),
            movement(id = 3, at = 8_000L, amount = 3_000L, direction = Direction.CREDIT),
            movement(id = 4, at = 9_500L, amount = 50_000L), // después del límite: fuera
        )

        val balance = Balances.balanceAt(
            accountId,
            listOf(first, middle, later),
            movements,
            beforeExclusive = 9_000L,
        )

        assertEquals(50_000L - 7_000L + 3_000L, balance)
    }

    @Test
    fun `un corte justo en el limite no sirve para el mes que termina`() {
        val month = YearMonth.of(2026, 11)
        val limit = Dates.monthEndExclusive(month)
        val cutAtBoundary = snapshot(asOf = limit, balance = 100_000L)

        assertNull(Balances.balanceAt(accountId, listOf(cutAtBoundary), emptyList(), limit))
    }

    @Test
    fun `los pendientes e ignorados no mueven el saldo y el traspaso si`() {
        val cut = snapshot(asOf = 1_000L, balance = 100_000L)
        val movements = listOf(
            movement(id = 1, at = 2_000L, amount = 10_000L),
            movement(
                id = 2,
                at = 2_100L,
                amount = 4_000L,
                direction = Direction.CREDIT,
                isTransfer = true,
                transferAccountId = 2,
            ),
            movement(id = 3, at = 2_200L, amount = 8_000L, status = TransactionStatus.PENDING),
            movement(id = 4, at = 2_300L, amount = 9_000L, status = TransactionStatus.IGNORED),
            movement(id = 5, at = 2_400L, amount = 50_000L, isTransfer = true, transferAccountId = 2),
        )

        val balance = Balances.balanceAt(accountId, listOf(cut), movements, beforeExclusive = 3_000L)

        assertEquals(100_000L - 10_000L + 4_000L - 50_000L, balance)
    }

    @Test
    fun `una tarjeta conserva el signo de deuda o de saldo a favor`() {
        val debt = snapshot(accountId = 3L, asOf = 1_000L, balance = -250_000L)
        val favor = snapshot(id = 2, accountId = 3L, asOf = 1_000L, balance = 30_000L)

        assertEquals(-250_000L, Balances.balanceAt(3L, listOf(debt), emptyList(), 2_000L))
        assertEquals(30_000L, Balances.balanceAt(3L, listOf(favor), emptyList(), 2_000L))
    }

    @Test
    fun `el corte del mes en curso es ahora el de un mes pasado es su cierre y el futuro no tiene`() {
        val today = YearMonth.of(2026, 12)
        val now = 1_765_000_000_000L
        val past = YearMonth.of(2026, 11)
        val future = YearMonth.of(2027, 1)

        assertEquals(now, Balances.balanceCutoff(today, today, now))
        assertEquals(Dates.monthEndExclusive(past), Balances.balanceCutoff(past, today, now))
        assertNull(Balances.balanceCutoff(future, today, now))
    }
}
