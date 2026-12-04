package cl.wenasea.wenagastos.domain

import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import java.time.LocalDate

/**
 * El filtro de categoría del buscador de Movimientos (R1.5): todas, las que no tienen categoría
 * —incluidos los traspasos— o una en particular.
 */
sealed interface CategoryFilter {
    data object All : CategoryFilter
    data object Uncategorized : CategoryFilter
    data class One(val categoryId: Long) : CategoryFilter
}

/**
 * El buscador de Movimientos: recorta el mes ya cargado, sin consultar la base ni cambiar el
 * alcance por cuenta.
 *
 * El texto busca en el comercio y en las notas, sin tildes ni mayúsculas. Si es un monto puro
 * —solo dígitos, `$`, espacios y separadores— compara el número completo: `752.941`, `752941` y
 * `$752.941` encuentran lo mismo; un monto parcial no coincide.
 */
object MovementSearch {

    fun filter(
        transactions: List<TransactionEntity>,
        query: String,
        category: CategoryFilter = CategoryFilter.All,
    ): List<TransactionEntity> {
        val amount = amountOf(query)
        val text = TextNorm.plain(query)
        return transactions.filter { transaction ->
            matchesCategory(transaction, category) &&
                if (amount != null) {
                    transaction.amount == amount
                } else {
                    matchesText(transaction, text)
                }
        }
    }

    /**
     * Recorta por día o por rango de días. [from] y [to] en `null` son «sin límite» de ese lado, y
     * los dos nulos devuelven la lista tal cual.
     *
     * Se compara la **fecha del movimiento** —la que dijo el banco o la cartola—, no la de carga:
     * un aviso que llegó hoy por una compra de ayer pertenece a ayer.
     */
    fun byDate(
        transactions: List<TransactionEntity>,
        from: LocalDate?,
        to: LocalDate?,
    ): List<TransactionEntity> {
        if (from == null && to == null) return transactions
        return transactions.filter { transaction ->
            val day = Dates.toLocalDate(transaction.occurredAt)
            (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to))
        }
    }

    /**
     * El monto de [query] cuando es solo un número, o `null` cuando trae letras (o no trae
     * dígitos). Los separadores de miles no cambian el número: `752.941` y `752941` son el mismo.
     */
    fun amountOf(query: String): Long? {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null
        val digits = StringBuilder()
        for (char in trimmed) {
            when {
                char.isDigit() -> digits.append(char)
                char == '$' || char == '.' || char == ',' || char.isWhitespace() -> Unit
                else -> return null
            }
        }
        if (digits.isEmpty()) return null
        return digits.toString().toLongOrNull()
    }

    private fun matchesCategory(transaction: TransactionEntity, category: CategoryFilter): Boolean =
        when (category) {
            CategoryFilter.All -> true
            CategoryFilter.Uncategorized -> transaction.categoryId == null
            is CategoryFilter.One -> transaction.categoryId == category.categoryId
        }

    private fun matchesText(transaction: TransactionEntity, query: String): Boolean {
        if (query.isEmpty()) return true
        if (TextNorm.plain(transaction.merchantRaw).contains(query)) return true
        val notes = transaction.notes?.let { TextNorm.plain(it) }.orEmpty()
        return notes.contains(query)
    }
}
