package cl.wenasea.wenagastos.ui.common

import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryKind
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.Institution
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Un traspaso se lee sin categoría: `↔️` en el globo y "Santander → Falabella" debajo. Decir "Sin
 * categoría" sería tratarlo como un gasto al que le falta la etiqueta, y un traspaso no es un gasto.
 */
class TransactionTextTest {

    private val santander = AccountEntity(
        id = 1L,
        name = "Santander Cta. Cte.",
        institution = Institution.SANTANDER,
        kind = AccountKind.CHECKING,
        colorHex = "#D32F2F",
    )

    private val falabella = AccountEntity(
        id = 2L,
        name = "Falabella Cta. Cte.",
        institution = Institution.FALABELLA,
        kind = AccountKind.CHECKING,
        colorHex = "#7CB342",
    )

    private val tarjeta = AccountEntity(
        id = 3L,
        name = "Santander MC Platinum Latam",
        institution = Institution.SANTANDER,
        kind = AccountKind.CREDIT,
        colorHex = "#EC0000",
    )

    private val supermercado = CategoryEntity(
        id = 10L,
        name = "Supermercado",
        emoji = "🛒",
        colorHex = "#2E7D32",
        kind = CategoryKind.EXPENSE,
    )

    private val accounts = listOf(santander, falabella, tarjeta).associateBy { it.id }
    private val categories = mapOf(supermercado.id to supermercado)

    @Test
    fun `un traspaso se dibuja con la flecha de ida y vuelta`() {
        val row = transfer(santander.id, falabella.id, Direction.DEBIT)

        assertEquals("↔️", categoryEmoji(row, categories))
        assertEquals(TRANSFER_EMOJI, categoryEmoji(row, categories))
    }

    @Test
    fun `un traspaso se lee como el par de cuentas, sin categoria`() {
        val sale = transfer(santander.id, falabella.id, Direction.DEBIT)
        val entra = transfer(falabella.id, santander.id, Direction.CREDIT)

        assertEquals("Santander Cta. Cte. → Falabella Cta. Cte.", transactionSubtitle(sale, categories, accounts))
        // Las dos patas dicen lo mismo: la plata va de Santander a Falabella.
        assertEquals("Santander Cta. Cte. → Falabella Cta. Cte.", transactionSubtitle(entra, categories, accounts))
        assertFalse(transactionSubtitle(sale, categories, accounts).contains("Sin categoría"))
    }

    @Test
    fun `un pago de tarjeta se identifica en las dos patas`() {
        // Efectivo → tarjeta: no es un traspaso cualquiera, es el pago de la factura.
        val sale = transfer(santander.id, tarjeta.id, Direction.DEBIT)
        val entra = transfer(tarjeta.id, santander.id, Direction.CREDIT)

        assertEquals(CARD_PAYMENT_EMOJI, categoryEmoji(sale, categories, accounts))
        assertEquals(CARD_PAYMENT_EMOJI, categoryEmoji(entra, categories, accounts))
        assertEquals(CARD_PAYMENT_LABEL, transactionTitle(sale, accounts))
        assertEquals(CARD_PAYMENT_LABEL, transactionTitle(entra, accounts))
        assertEquals(
            "Santander Cta. Cte. → Santander MC Platinum Latam",
            transactionSubtitle(entra, categories, accounts),
        )
    }

    @Test
    fun `un traspaso desde la tarjeta a efectivo no es pago de tarjeta`() {
        // El avance o la devolución va al revés: la tarjeta no es el destino, no se paga.
        val avance = transfer(tarjeta.id, santander.id, Direction.DEBIT)

        assertEquals(TRANSFER_EMOJI, categoryEmoji(avance, categories, accounts))
        assertEquals("Transferencia", transactionTitle(avance, accounts))
    }

    @Test
    fun `un traspaso sin la otra pata dice traspaso y la cuenta`() {
        val row = transfer(santander.id, null, Direction.DEBIT)

        assertEquals("↔️", categoryEmoji(row, categories))
        assertEquals("Traspaso · Santander Cta. Cte.", transactionSubtitle(row, categories, accounts))
    }

    @Test
    fun `un gasto normal sigue mostrando su categoria`() {
        val row = TransactionEntity(
            accountId = santander.id,
            occurredAt = 1L,
            amount = 2_500L,
            direction = Direction.DEBIT,
            merchantRaw = "Unimarc",
            merchantNorm = "unimarc",
            categoryId = supermercado.id,
        )

        assertEquals("🛒", categoryEmoji(row, categories))
        assertEquals("Supermercado · Santander Cta. Cte.", transactionSubtitle(row, categories, accounts))
    }

    @Test
    fun `una cuota dice en cual va, para poder cuadrarla con Reportes`() {
        // Sin la cuota en la fila, «Cuotas por pagar» en Reportes y esta lista no se pueden cuadrar
        // a ojo: la fila se lee igual que cualquier gasto del mes.
        val row = TransactionEntity(
            accountId = falabella.id,
            occurredAt = 1L,
            amount = 50_000L,
            direction = Direction.DEBIT,
            merchantRaw = "Altamar Spa",
            merchantNorm = "altamar spa",
            categoryId = supermercado.id,
            installmentNumber = 3,
            installmentTotal = 12,
            originAmount = 600_000L,
        )

        assertEquals(
            "Supermercado · Falabella Cta. Cte. · cuota 3/12",
            transactionSubtitle(row, categories, accounts),
        )
    }

    @Test
    fun `si el banco no dijo en cual va, la fila dice en cuantas cuotas`() {
        val row = TransactionEntity(
            accountId = falabella.id,
            occurredAt = 1L,
            amount = 50_000L,
            direction = Direction.DEBIT,
            merchantRaw = "Altamar Spa",
            merchantNorm = "altamar spa",
            categoryId = supermercado.id,
            installmentTotal = 12,
        )

        assertEquals(
            "Supermercado · Falabella Cta. Cte. · en 12 cuotas",
            transactionSubtitle(row, categories, accounts),
        )
    }

    private fun transfer(
        accountId: Long,
        transferAccountId: Long?,
        direction: Direction,
    ) = TransactionEntity(
        accountId = accountId,
        occurredAt = 1L,
        amount = 40_000L,
        direction = direction,
        merchantRaw = "Transferencia",
        merchantNorm = "transferencia",
        categoryId = null,
        isExpense = false,
        isTransfer = true,
        transferAccountId = transferAccountId,
    )
}
