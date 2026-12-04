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
    fun `los bancos con logo empacado lo devuelven`() {
        val conLogo = listOf(
            Institution.SANTANDER,
            Institution.FALABELLA,
            Institution.MERCADOPAGO,
            Institution.BANCO_CHILE,
            Institution.ITAU,
            Institution.BICE,
        )
        assertEquals(emptyList<Institution>(), conLogo.filter { it.logoRes() == null })
    }

    @Test
    fun `los que no tienen logo caen a la letra`() {
        val sinLogo = listOf(
            Institution.BANCO_ESTADO,
            Institution.BCI,
            Institution.SCOTIABANK,
            Institution.SECURITY,
            Institution.OTHER,
        )
        assertEquals(emptyList<Institution>(), sinLogo.filter { it.logoRes() != null })
    }

    @Test
    fun `cada banco dibuja una marca distinta`() {
        val logos = Institution.entries.mapNotNull { it.logoRes() }
        assertEquals(6, logos.size)
        assertEquals(logos.size, logos.toSet().size)
    }
}
