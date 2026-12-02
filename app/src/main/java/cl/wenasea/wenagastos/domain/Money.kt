package cl.wenasea.wenagastos.domain

import cl.wenasea.wenagastos.data.local.entity.Direction
import kotlin.math.abs

/** Formato de moneda chilena sin decimales: 1234567 → "$1.234.567". */
object Money {

    fun format(amount: Long): String {
        val sign = if (amount < 0) "-" else ""
        val digits = abs(amount).toString()
        val grouped = digits
            .reversed()
            .chunked(3)
            .joinToString(".")
            .reversed()
        return "$sign$$grouped"
    }

    fun formatSigned(direction: Direction, amount: Long): String =
        if (direction == Direction.DEBIT) "-${format(amount)}" else "+${format(amount)}"

    /** Acepta "12.500", "$12500" o "12500" y devuelve 12500. */
    fun parse(text: String): Long? {
        val digits = text.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        return digits.toLongOrNull()?.takeIf { it > 0 }
    }
}
