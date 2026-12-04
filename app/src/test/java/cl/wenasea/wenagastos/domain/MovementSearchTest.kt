package cl.wenasea.wenagastos.domain

import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * El buscador de Movimientos (R1.5). Es una función pura sobre el mes ya cargado: no consulta la
 * base ni cambia el filtro de cuenta, así que se prueba sin emulador.
 */
class MovementSearchTest {

    private fun movement(
        id: Long,
        merchant: String,
        amount: Long = 10_000L,
        direction: Direction = Direction.DEBIT,
        categoryId: Long? = null,
        notes: String? = null,
        isTransfer: Boolean = false,
        status: TransactionStatus = TransactionStatus.CONFIRMED,
    ) = TransactionEntity(
        id = id,
        accountId = 1,
        occurredAt = 1_000L * id,
        amount = amount,
        direction = direction,
        merchantRaw = merchant,
        merchantNorm = TextNorm.key(merchant),
        categoryId = categoryId,
        status = status,
        isTransfer = isTransfer,
        notes = notes,
    )

    private fun ids(transactions: List<TransactionEntity>) = transactions.map { it.id }

    /** Un movimiento en una fecha concreta, para probar el filtro por día. */
    private fun movementOn(fecha: String, id: Long) = TransactionEntity(
        id = id,
        accountId = 1,
        occurredAt = Dates.startOfDay(LocalDate.parse(fecha)),
        amount = 10_000L,
        direction = Direction.DEBIT,
        merchantRaw = "Movimiento $id",
        merchantNorm = "movimiento $id",
    )

    @Test
    fun `sin fecha no recorta nada`() {
        val transactions = listOf(movementOn("2026-12-03", 1), movementOn("2026-12-04", 2))

        assertEquals(listOf(1L, 2L), ids(MovementSearch.byDate(transactions, null, null)))
    }

    @Test
    fun `un dia suelto deja solo ese dia`() {
        val transactions = listOf(
            movementOn("2026-12-03", 1),
            movementOn("2026-12-04", 2),
            movementOn("2026-12-05", 3),
        )
        val dia = LocalDate.parse("2026-12-04")

        assertEquals(listOf(2L), ids(MovementSearch.byDate(transactions, dia, dia)))
    }

    @Test
    fun `un rango incluye los dos extremos`() {
        val transactions = listOf(
            movementOn("2026-12-02", 1),
            movementOn("2026-12-03", 2),
            movementOn("2026-12-04", 3),
            movementOn("2026-12-05", 4),
        )

        assertEquals(
            listOf(2L, 3L),
            ids(
                MovementSearch.byDate(
                    transactions,
                    LocalDate.parse("2026-12-03"),
                    LocalDate.parse("2026-12-04"),
                ),
            ),
        )
    }

    @Test
    fun `el rango mira la fecha del movimiento y no la de carga`() {
        // Un aviso que llegó el 5 pero por una compra del 3 pertenece al 3.
        val transactions = listOf(movementOn("2026-12-03", 1))
        val dia = LocalDate.parse("2026-12-03")

        assertEquals(listOf(1L), ids(MovementSearch.byDate(transactions, dia, dia)))
    }

    @Test
    fun `texto vacio devuelve todo en el mismo orden`() {
        val transactions = listOf(
            movement(id = 1, merchant = "Uno"),
            movement(id = 2, merchant = "Dos"),
        )

        assertEquals(listOf(1L, 2L), ids(MovementSearch.filter(transactions, "")))
    }

    @Test
    fun `busca en el comercio sin tildes ni mayusculas`() {
        val transactions = listOf(
            movement(id = 1, merchant = "Café Andino"),
            movement(id = 2, merchant = "Farmacia"),
        )

        assertEquals(listOf(1L), ids(MovementSearch.filter(transactions, "CAFE andino")))
    }

    @Test
    fun `busca tambien en las notas`() {
        val transactions = listOf(
            movement(id = 1, merchant = "Traspaso", notes = "Cuenta Vista"),
            movement(id = 2, merchant = "Traspaso", notes = "Ahorro"),
        )

        assertEquals(listOf(1L), ids(MovementSearch.filter(transactions, "cuenta vista")))
    }

    @Test
    fun `las notas nulas no rompen la busqueda`() {
        val transactions = listOf(
            movement(id = 1, merchant = "Sin nota"),
            movement(id = 2, merchant = "Con nota", notes = "Cuenta Vista"),
        )

        assertEquals(listOf(2L), ids(MovementSearch.filter(transactions, "cuenta")))
        assertEquals(emptyList<Long>(), ids(MovementSearch.filter(transactions, "nota ausente")))
    }

    @Test
    fun `un monto con puntos encuentra el monto completo`() {
        val transfer = movement(id = 1, merchant = "Traspaso", amount = 752_941L)

        assertEquals(listOf(1L), ids(MovementSearch.filter(listOf(transfer), "752.941")))
    }

    @Test
    fun `un monto sin separadores encuentra el mismo monto`() {
        val transfer = movement(id = 1, merchant = "Traspaso", amount = 752_941L)

        assertEquals(listOf(1L), ids(MovementSearch.filter(listOf(transfer), "752941")))
    }

    @Test
    fun `un monto con signo peso encuentra el mismo monto`() {
        val transfer = movement(id = 1, merchant = "Traspaso", amount = 752_941L)

        assertEquals(listOf(1L), ids(MovementSearch.filter(listOf(transfer), "\$752.941")))
    }

    @Test
    fun `un monto parcial no coincide por diseno`() {
        val transfer = movement(id = 1, merchant = "Traspaso", amount = 752_941L)

        assertEquals(emptyList<Long>(), ids(MovementSearch.filter(listOf(transfer), "752")))
    }

    @Test
    fun `el monto coincide en debito y credito`() {
        val transactions = listOf(
            movement(id = 1, merchant = "Sale", amount = 12_500L, direction = Direction.DEBIT),
            movement(id = 2, merchant = "Entra", amount = 12_500L, direction = Direction.CREDIT),
        )

        assertEquals(listOf(1L, 2L), ids(MovementSearch.filter(transactions, "12.500")))
    }

    @Test
    fun `todas las categorias no recorta`() {
        val transactions = listOf(
            movement(id = 1, merchant = "Con categoria", categoryId = 10),
            movement(id = 2, merchant = "Sin categoria"),
        )

        assertEquals(
            listOf(1L, 2L),
            ids(MovementSearch.filter(transactions, "", CategoryFilter.All)),
        )
    }

    @Test
    fun `sin categoria incluye los traspasos`() {
        val transactions = listOf(
            movement(id = 1, merchant = "Con categoria", categoryId = 10),
            movement(id = 2, merchant = "Traspaso", isTransfer = true),
        )

        assertEquals(
            listOf(2L),
            ids(MovementSearch.filter(transactions, "", CategoryFilter.Uncategorized)),
        )
    }

    @Test
    fun `una categoria filtra solo sus movimientos`() {
        val transactions = listOf(
            movement(id = 1, merchant = "Uno", categoryId = 10),
            movement(id = 2, merchant = "Dos", categoryId = 20),
        )

        assertEquals(
            listOf(2L),
            ids(MovementSearch.filter(transactions, "", CategoryFilter.One(20))),
        )
    }

    @Test
    fun `texto y categoria se combinan con and`() {
        val transactions = listOf(
            movement(id = 1, merchant = "Café Andino", categoryId = 10),
            movement(id = 2, merchant = "Café Andino", categoryId = 20),
            movement(id = 3, merchant = "Farmacia", categoryId = 20),
        )

        assertEquals(
            listOf(2L),
            ids(MovementSearch.filter(transactions, "cafe", CategoryFilter.One(20))),
        )
    }

    @Test
    fun `incluye los pendientes visibles`() {
        val pending = movement(
            id = 1,
            merchant = "Por revisar",
            status = TransactionStatus.PENDING,
        )

        assertEquals(listOf(1L), ids(MovementSearch.filter(listOf(pending), "revisar")))
    }

    @Test
    fun `filtrar no altera la lista original`() {
        val transactions = listOf(
            movement(id = 1, merchant = "Café"),
            movement(id = 2, merchant = "Farmacia"),
        )

        MovementSearch.filter(transactions, "farmacia")

        assertEquals(listOf(1L, 2L), ids(transactions))
    }

    @Test
    fun `el monto puro se reconoce sin importar los separadores`() {
        assertEquals(752_941L, MovementSearch.amountOf("752.941"))
        assertEquals(752_941L, MovementSearch.amountOf("752941"))
        assertEquals(752_941L, MovementSearch.amountOf("\$ 752.941"))
        assertNull(MovementSearch.amountOf("gasto 752"))
        assertNull(MovementSearch.amountOf("\$"))
    }
}
