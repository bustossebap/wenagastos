package cl.wenasea.wenagastos.data.repo

import cl.wenasea.wenagastos.capture.fakes.FakeTransactionDao
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.domain.Dates
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Borrar los movimientos de una cuenta para reimportar su cartola.
 *
 * El contrato que se fija acá es el que hace que la operación sea segura: se va **solo** lo de esa
 * cuenta —avisos, cuotas y correcciones incluidas—, lo de las otras cuentas no se toca y el corte
 * de saldo queda donde estaba, porque vive en `account_snapshots` y no en `transactions`. De ahí
 * que después de borrar el saldo de la cuenta vuelva a ser lo que dijo el banco en su corte.
 *
 * La otra pata de un traspaso se borra con la cuenta de la que salió, no con la que recibió: cada
 * pata pertenece a su cuenta.
 */
class DeleteMovementsForAccountTest {

    private val dao = FakeTransactionDao()
    private val transactions = TransactionRepository(dao)

    private fun movement(
        accountId: Long,
        amount: Long,
        day: Int = 3,
        transfer: Boolean = false,
    ) = TransactionEntity(
        accountId = accountId,
        occurredAt = Dates.startOfDay(LocalDate.of(2026, 11, day)),
        amount = amount,
        direction = Direction.DEBIT,
        merchantRaw = "LIDER",
        merchantNorm = "lider",
        isTransfer = transfer,
    )

    @Test
    fun `countForAccount cuenta solo los movimientos de su cuenta`() = runBlocking {
        dao.seed(movement(1, 5_000), movement(1, 7_000), movement(2, 9_000))

        assertEquals(2, transactions.countForAccount(1))
        assertEquals(1, transactions.countForAccount(2))
        assertEquals(0, transactions.countForAccount(3))
    }

    @Test
    fun `deleteForAccount borra solo la cuenta pedida y devuelve cuantos borro`() = runBlocking {
        dao.seed(movement(1, 5_000), movement(1, 7_000), movement(2, 9_000))

        assertEquals(2, transactions.deleteForAccount(1))

        assertEquals(0, transactions.countForAccount(1))
        assertEquals(1, dao.stored.size)
        assertEquals(2L, dao.stored.single().accountId)
    }

    @Test
    fun `deleteForAccount se lleva la pata del traspaso que salio de esa cuenta`() = runBlocking {
        dao.seed(
            movement(1, 50_000, transfer = true),
            movement(2, 50_000, transfer = true),
        )

        assertEquals(1, transactions.deleteForAccount(1))

        assertEquals(2L, dao.stored.single().accountId)
    }

    @Test
    fun `deleteForAccount en una cuenta sin movimientos no borra nada`() = runBlocking {
        dao.seed(movement(1, 5_000))

        assertEquals(0, transactions.deleteForAccount(9))
        assertEquals(1, dao.stored.size)
    }
}
