package cl.wenasea.wenagastos.ui.common

import cl.wenasea.wenagastos.data.local.entity.Institution
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Los logos de banco van empacados en `res/drawable-nodpi/`: la app no pide `INTERNET`, así que un
 * banco con marca **tiene** que resolverse a un dibujo y los que no tienen marca tienen que caer
 * al emoji. Si alguien borra un PNG, esta prueba falla acá y no en el teléfono.
 */
class BankLogoTest {

    @Test
    fun `todos los bancos del catalogo tienen logo empacado`() {
        val sinLogo = Institution.entries.filter { it != Institution.OTHER && it.logoRes() == null }
        assertEquals(emptyList<Institution>(), sinLogo)
    }

    @Test
    fun `solo Otra cae a la letra`() {
        assertEquals(null, Institution.OTHER.logoRes())
    }

    @Test
    fun `cada banco dibuja una marca distinta`() {
        val logos = Institution.entries.mapNotNull { it.logoRes() }
        assertEquals(Institution.entries.size - 1, logos.size)
        assertEquals(logos.size, logos.toSet().size)
    }
}
