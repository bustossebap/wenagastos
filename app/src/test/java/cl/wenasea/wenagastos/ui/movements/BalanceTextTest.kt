package cl.wenasea.wenagastos.ui.movements

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * El texto de la línea de saldo (9.4). En una cuenta de efectivo es «Saldo»; en una tarjeta el
 * signo decide entre «Deuda» y «Saldo a favor». Sin corte anterior no se inventa cero.
 */
class BalanceTextTest {

    @Test
    fun `una cuenta de efectivo muestra saldo con su monto`() {
        assertEquals("Saldo $150.000", balanceText(150_000L, credit = false))
    }

    @Test
    fun `una tarjeta con saldo negativo muestra deuda`() {
        assertEquals("Deuda $250.000", balanceText(-250_000L, credit = true))
    }

    @Test
    fun `una tarjeta con saldo positivo muestra saldo a favor`() {
        assertEquals("Saldo a favor $30.000", balanceText(30_000L, credit = true))
    }

    @Test
    fun `sin corte anterior el saldo no se sabe`() {
        assertEquals("Sin saldo", balanceText(null, credit = true))
        assertEquals("Sin saldo", balanceText(null, credit = false))
    }
}
