package cl.wenasea.wenagastos.domain

import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El historial personal no importa plata: aporta la categoría de cada comercio. Lo que se prueba
 * acá es que las filas se lean, que los comercios se agrupen con sus conflictos y que el cruce no
 * se lleve movimientos que no le tocan.
 */
class HistoryTrainingTest {

    private val day = Dates.startOfDay(LocalDate.of(2026, 11, 18))

    private fun movement(
        id: Long = 1,
        amount: Long = 12_345L,
        at: Long = day,
        categoryId: Long? = null,
        isTransfer: Boolean = false,
    ) = TransactionEntity(
        id = id,
        accountId = 1,
        occurredAt = at,
        amount = amount,
        direction = Direction.DEBIT,
        merchantRaw = "Comercio",
        merchantNorm = "comercio",
        categoryId = categoryId,
        isTransfer = isTransfer,
    )

    private fun entry(
        amount: Long = 12_345L,
        merchant: String = "LIDER",
        category: String = "Supermercado",
        at: Long = day,
    ) = TrainingEntry(at = at, amount = amount, merchant = merchant, category = category)

    @Test
    fun `detecta las columnas por el encabezado`() {
        val columns = HistoryTraining.detectColumns(
            listOf("Fecha", "Monto", "Descripción", "Tipo de comercio"),
        )!!

        assertEquals(0, columns.at)
        assertEquals(1, columns.amount)
        assertEquals(2, columns.merchant)
        assertEquals(3, columns.category)
    }

    @Test
    fun `sin fecha monto descripcion y categoria no hay planilla`() {
        assertNull(HistoryTraining.detectColumns(listOf("Fecha", "Monto", "Detalle")))
    }

    @Test
    fun `lee las filas y salta las que no puede`() {
        val rows = listOf(
            listOf("18/11/2026", "12.345", "LIDER", "Supermercado"),
            listOf("", "", "Total mes", ""),
            listOf("19/11/2026", "8.000,50", "JUMBO", "Supermercado"),
        )
        val columns = HistoryTraining.TrainingColumns(at = 0, amount = 1, merchant = 2, category = 3)

        val entries = HistoryTraining.entries(rows, columns)

        assertEquals(2, entries.size)
        assertEquals(12_345L, entries.first().amount)
        assertEquals(8_000L, entries.last().amount)
    }

    @Test
    fun `agrupa por comercio y ordena por frecuencia`() {
        val tallies = HistoryTraining.tally(
            listOf(
                entry(category = "Supermercado"),
                entry(category = "Hogar"),
                entry(category = "Supermercado"),
            ),
        )

        val tally = tallies.single()
        assertEquals("Supermercado", tally.top.name)
        assertEquals(2, tally.top.count)
        assertEquals(3, tally.total)
        assertTrue(tally.conflicted)
    }

    @Test
    fun `propone la categoria de la app mas parecida`() {
        val names = listOf("Supermercado", "Transporte", "Restaurantes")

        assertEquals("Supermercado", HistoryTraining.bestCategory("Supermercado", names))
        assertEquals("Transporte", HistoryTraining.bestCategory("Transporte público", names))
        assertNull(HistoryTraining.bestCategory("Verdulería", names))
    }

    @Test
    fun `cruza por monto y fecha cercana`() {
        val preview = HistoryTraining.match(
            listOf(entry(at = day)),
            listOf(movement(at = day + 2 * 86_400_000L)),
        )

        assertEquals(1, preview.applicable)
        assertEquals(1L, preview.matches.single().transaction.id)
    }

    @Test
    fun `un monto distinto o una fecha lejana no se cruzan`() {
        val preview = HistoryTraining.match(
            listOf(entry(amount = 12_345L)),
            listOf(movement(amount = 12_346L), movement() ),
        )

        // El segundo candidato calza; el primero no. Y la fila de 12.345 se queda con el que
        // corresponde, así que la prueba es sobre el monto: se vuelve a cruzar con otro lejano.
        assertEquals(1, preview.applicable)

        val far = HistoryTraining.match(
            listOf(entry(at = day)),
            listOf(movement(at = day + 10 * 86_400_000L)),
        )
        assertEquals(0, far.applicable)
        assertEquals(1, far.unmatched.size)
    }

    @Test
    fun `dos candidatos con el mismo monto quedan dudosos`() {
        val preview = HistoryTraining.match(
            listOf(entry()),
            listOf(
                movement(id = 1, at = day - 86_400_000L),
                movement(id = 2, at = day + 86_400_000L),
            ),
        )

        assertEquals(0, preview.applicable)
        assertEquals(1, preview.ambiguous.size)
    }

    @Test
    fun `no toca lo que ya tiene categoria ni los traspasos`() {
        val preview = HistoryTraining.match(
            listOf(entry(), entry(amount = 50_000L)),
            listOf(movement(categoryId = 7), movement(id = 2, amount = 50_000L, isTransfer = true)),
        )

        assertEquals(0, preview.applicable)
        assertEquals(2, preview.unmatched.size)
    }
}
