package cl.wenasea.wenagastos.ui.settings

import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.data.local.entity.Institution
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * El arrastre de cuentas en Ajustes: la lista que se guarda es una sola, pero en pantalla se ve en
 * dos grupos (cuentas y tarjetas de crédito), así que mover una cuenta tiene que intercambiarla con
 * su vecina **dentro del grupo** y no con la fila que esté al lado en el orden guardado.
 */
class SettingsOrderTest {

    private fun account(id: Long, kind: AccountKind) = AccountEntity(
        id = id,
        name = "Cuenta $id",
        institution = Institution.SANTANDER,
        kind = kind,
        colorHex = "#7BA98F",
    )

    private val bank1 = account(1, AccountKind.CHECKING)
    private val bank2 = account(2, AccountKind.CHECKING)
    private val card1 = account(3, AccountKind.CREDIT)
    private val card2 = account(4, AccountKind.CREDIT)

    @Test
    fun `mover abajo intercambia con la siguiente del mismo grupo`() {
        val moved = listOf(bank1, bank2).moved(bank1.id, 1)
        assertEquals(listOf(bank2.id, bank1.id), moved.map { it.id })
    }

    @Test
    fun `mover arriba intercambia con la anterior del mismo grupo`() {
        val moved = listOf(bank1, bank2).moved(bank2.id, -1)
        assertEquals(listOf(bank2.id, bank1.id), moved.map { it.id })
    }

    @Test
    fun `mover con las dos familias mezcladas no salta al otro grupo`() {
        val moved = listOf(card1, bank1, card2, bank2).moved(card1.id, 1)
        assertEquals(listOf(card2.id, bank1.id, card1.id, bank2.id), moved.map { it.id })
    }

    @Test
    fun `una cuenta vista se mueve entre las corrientes, que es donde se ve`() {
        val vista = account(5, AccountKind.SAVINGS)
        val moved = listOf(bank1, vista, bank2).moved(vista.id, -1)
        assertEquals(listOf(vista.id, bank1.id, bank2.id), moved.map { it.id })
    }

    @Test
    fun `en el borde de arriba no pasa nada`() {
        val original = listOf(bank1, bank2)
        assertEquals(original, original.moved(bank1.id, -1))
    }

    @Test
    fun `en el borde de abajo no pasa nada`() {
        val original = listOf(bank1, bank2)
        assertEquals(original, original.moved(bank2.id, 1))
    }

    @Test
    fun `una sola cuenta por grupo no se mueve`() {
        val original = listOf(bank1, card1)
        assertEquals(original, original.moved(bank1.id, 1))
    }

    @Test
    fun `mover no duplica ni pierde cuentas`() {
        val moved = listOf(bank1, bank2, card1, card2).moved(bank2.id, -1)
        assertEquals(4, moved.size)
        assertEquals(listOf(1L, 2L, 3L, 4L), moved.map { it.id }.sorted())
    }
}
