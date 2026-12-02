package cl.wenasea.wenagastos.ui.common

/** «1 movimiento» / «3 movimientos», para no repetir el mismo `if` en cada pantalla. */
fun plural(count: Int, singular: String, plural: String): String =
    if (count == 1) "1 $singular" else "$count $plural"

/** Deja solo los dígitos de [text], con un tope opcional de largo. */
fun digitsOnly(text: String, max: Int = Int.MAX_VALUE): String =
    text.filter(Char::isDigit).take(max)
