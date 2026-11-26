package cl.wenasea.wenagastos.capture

import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * El texto del aviso de la barra. Lo que no se prueba acá es el aviso en sí —eso necesita Android—
 * sino la línea que se lee, que es lo que el usuario compara de reojo con el aviso del banco:
 * comercio, categoría y monto, en ese orden.
 */
class MovementNotifierTest {

    @Test
    fun `una compra confirmada se lee comercio, categoria y monto`() {
        val movement = movement(merchant = "FARMACIA AHUMADA", amount = 7_890)

        assertEquals("FARMACIA AHUMADA · Salud · -$7.890", movementLine(movement, "Salud"))
    }

    @Test
    fun `lo que quedo por revisar lo dice al final`() {
        val movement = movement(
            merchant = "PEDIDOSYA",
            amount = 9_990,
            status = TransactionStatus.PENDING,
        )

        assertEquals(
            "PEDIDOSYA · Sin categoría · -$9.990 · Por revisar",
            movementLine(movement, null),
        )
    }

    @Test
    fun `un traspaso no se lee como un gasto sin categoria`() {
        val movement = movement(
            merchant = "TRANSFERENCIA A FALABELLA",
            amount = 60_000,
            isTransfer = true,
        )

        assertEquals(
            "TRANSFERENCIA A FALABELLA · Traspaso · -$60.000",
            movementLine(movement, null),
        )
    }

    @Test
    fun `un ingreso lleva mas y no menos`() {
        val movement = movement(merchant = "SUELDO", amount = 5_000, direction = Direction.CREDIT)

        assertEquals("SUELDO · Sin categoría · +$5.000", movementLine(movement, null))
    }

    /** Sin comercio la línea no empieza con el separador colgando. */
    @Test
    fun `sin comercio la linea parte por la categoria`() {
        val movement = movement(merchant = "", amount = 1_000)

        assertEquals("Sin categoría · -$1.000", movementLine(movement, null))
    }

    private fun movement(
        merchant: String = "COMERCIO",
        amount: Long = 1_000,
        direction: Direction = Direction.DEBIT,
        status: TransactionStatus = TransactionStatus.CONFIRMED,
        isTransfer: Boolean = false,
    ) = TransactionEntity(
        accountId = 1,
        occurredAt = 0,
        amount = amount,
        direction = direction,
        merchantRaw = merchant,
        merchantNorm = merchant.lowercase(),
        status = status,
        isTransfer = isTransfer,
    )
}
