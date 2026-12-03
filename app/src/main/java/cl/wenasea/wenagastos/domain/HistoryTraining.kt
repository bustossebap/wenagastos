package cl.wenasea.wenagastos.domain

import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import kotlin.math.abs

/** Una fila del historial personal, con sus columnas ya elegidas. */
data class TrainingEntry(
    /** El día del movimiento, en milisegundos. */
    val at: Long,
    /** Monto positivo: el sentido lo decide la transacción con la que se cruza. */
    val amount: Long,
    val merchant: String,
    /** La categoría tal como la escribió el usuario en su planilla. */
    val category: String,
)

/** Cuántas veces apareció una categoría para un comercio. */
data class CategoryCount(val name: String, val count: Int)

/** Un comercio de la planilla con las categorías que le puso el usuario. */
data class MerchantTally(
    val key: String,
    val label: String,
    /** Ordenadas por frecuencia: la primera es la propuesta. */
    val categories: List<CategoryCount>,
) {
    val total: Int = categories.sumOf { it.count }

    val top: CategoryCount = categories.first()

    /** El usuario le puso más de una categoría al mismo comercio. */
    val conflicted: Boolean = categories.size > 1
}

/** Una fila de la planilla y la transacción que ya estaba anotada. */
data class TrainingMatch(
    val transaction: TransactionEntity,
    val entry: TrainingEntry,
)

/** Lo que el cruce haría si se aplicara, separado por confianza. */
data class TrainingPreview(
    val matches: List<TrainingMatch>,
    /** Monto y fecha calzan con más de un movimiento: no se aplican solos. */
    val ambiguous: List<TrainingMatch>,
    val unmatched: List<TrainingEntry>,
) {
    val applicable: Int = matches.size
}

/**
 * Aprender del historial personal: la planilla vieja del usuario dice qué categoría le daba a cada
 * comercio, y las transacciones ya importadas esperan la etiqueta.
 *
 * Todo es puro: la lectura del archivo y la escritura en la base viven afuera, así el cruce se
 * puede probar sin Android.
 */
object HistoryTraining {

    /** Con una sola aparición no se aprende una regla: es ruido, no un patrón. */
    const val MIN_RULE_USES = 2

    /** Días de tolerancia: el usuario anota el día de la compra y el banco puede postear después. */
    const val MATCH_DAYS = 5L

    private const val DAY_MS = 86_400_000L

    /**
     * Agrupa las filas por comercio normalizado y ordena las categorías por frecuencia. El comercio
     * con dos categorías queda marcado en [MerchantTally.conflicted] para que la pantalla pregunte.
     */
    fun tally(entries: List<TrainingEntry>): List<MerchantTally> = entries
        .filter { TextNorm.key(it.merchant).isNotEmpty() && it.category.isNotBlank() }
        .groupBy { TextNorm.key(it.merchant) }
        .map { (key, rows) ->
            val counts = rows
                .groupingBy { it.category.trim() }
                .eachCount()
                .map { CategoryCount(name = it.key, count = it.value) }
                .sortedWith(compareByDescending<CategoryCount> { it.count }.thenBy { it.name })
            MerchantTally(key = key, label = rows.first().merchant.trim(), categories = counts)
        }
        .sortedByDescending { it.total }

    /**
     * Parecido entre dos nombres, de 0 a 1: palabras en común sobre el total de palabras.
     *
     * Se queda en las palabras a propósito: "Supermercado" y "Super" comparten una palabra de dos,
     * y eso basta para proponer; una distancia por letras confundiría "Taxi" con "Taxis" y también
     * con cualquier comercio de cuatro letras.
     */
    fun similarity(a: String, b: String): Double {
        val left = words(a)
        val right = words(b)
        if (left.isEmpty() || right.isEmpty()) return 0.0
        return left.intersect(right).size.toDouble() / left.union(right).size
    }

    /** La categoría de la app más parecida a [name], si supera [threshold]. */
    fun bestCategory(
        name: String,
        candidates: List<String>,
        threshold: Double = 0.34,
    ): String? = candidates
        .map { it to similarity(name, it) }
        .filter { it.second >= threshold }
        .maxByOrNull { it.second }
        ?.first

    /**
     * Cruza cada fila con la transacción que le corresponde.
     *
     * Solo mira movimientos sin categoría y sin traspaso: lo que ya está etiquetado no se pisa, y
     * un traspaso no lleva categoría a propósito. Exige el **mismo monto** y una fecha dentro de
     * [MATCH_DAYS]. Si el monto y la ventana calzan con más de un movimiento, la fila queda en
     * [TrainingPreview.ambiguous] en vez de adivinar.
     */
    fun match(
        entries: List<TrainingEntry>,
        open: List<TransactionEntity>,
    ): TrainingPreview {
        val matches = mutableListOf<TrainingMatch>()
        val ambiguous = mutableListOf<TrainingMatch>()
        val unmatched = mutableListOf<TrainingEntry>()
        val taken = mutableSetOf<Long>()
        val window = MATCH_DAYS * DAY_MS

        for (entry in entries) {
            if (entry.amount <= 0L || entry.category.isBlank()) {
                unmatched += entry
                continue
            }
            val candidates = open.filter { transaction ->
                transaction.id !in taken &&
                    transaction.categoryId == null &&
                    !transaction.isTransfer &&
                    transaction.amount == entry.amount &&
                    abs(transaction.occurredAt - entry.at) <= window
            }
            when {
                candidates.isEmpty() -> unmatched += entry
                candidates.size == 1 -> {
                    taken += candidates.single().id
                    matches += TrainingMatch(candidates.single(), entry)
                }
                // Dos movimientos del mismo monto en la misma ventana: puede ser el mismo gasto
                // anotado dos veces o dos compras parecidas. Se muestra y decide el usuario.
                else -> ambiguous += TrainingMatch(candidates.first(), entry)
            }
        }
        return TrainingPreview(matches = matches, ambiguous = ambiguous, unmatched = unmatched)
    }

    private fun words(text: String): Set<String> =
        TextNorm.key(text).split(' ').filter { it.isNotEmpty() }.toSet()

    /** Las cuatro columnas que la planilla necesita, ya ubicadas. */
    data class TrainingColumns(
        val at: Int,
        val amount: Int,
        val merchant: Int,
        val category: Int,
    )

    /**
     * Detecta las columnas por el nombre del encabezado. `null` cuando falta alguna de las cuatro:
     * sin fecha, monto, comercio y categoría no hay nada que aprender.
     */
    fun detectColumns(header: List<String>): TrainingColumns? {
        fun index(vararg needles: String): Int = header.indexOfFirst { cell ->
            val plain = TextNorm.plain(cell)
            needles.any { plain.contains(it) }
        }
        val at = index("fecha", "dia", "date")
        val amount = index("monto", "cargo", "importe", "total")
        val merchant = index("descripcion", "detalle", "comercio", "glosa", "nombre")
        val category = index("categoria", "rubro", "tipo de comercio")
        if (at < 0 || amount < 0 || merchant < 0 || category < 0) return null
        return TrainingColumns(at = at, amount = amount, merchant = merchant, category = category)
    }

    /**
     * Convierte la hoja en filas de entrenamiento. Las filas sin fecha, sin monto o sin categoría se
     * saltan: la planilla del usuario puede tener subtotales y encabezados repetidos.
     */
    fun entries(rows: List<List<String>>, columns: TrainingColumns): List<TrainingEntry> =
        rows.mapNotNull { row ->
            val at = dateOf(row.getOrNull(columns.at))
            val amount = amountOf(row.getOrNull(columns.amount))?.takeIf { it > 0L }
            val merchant = row.getOrNull(columns.merchant)?.trim().orEmpty()
            val category = row.getOrNull(columns.category)?.trim().orEmpty()
            if (at == null || amount == null || merchant.isEmpty() || category.isEmpty()) {
                null
            } else {
                TrainingEntry(at = at, amount = amount, merchant = merchant, category = category)
            }
        }

    private val DATE_FORMATS = listOf(
        "dd/MM/yyyy",
        "dd-MM-yyyy",
        "yyyy-MM-dd",
        "dd/MM/yy",
        "dd-MM-yy",
        "d/M/yyyy",
        "d-M-yyyy",
    )

    private fun dateOf(cell: String?): Long? {
        val text = cell?.trim().orEmpty().substringBefore(' ')
        if (text.isEmpty()) return null
        for (format in DATE_FORMATS) {
            val parsed = runCatching {
                java.time.LocalDate.parse(text, java.time.format.DateTimeFormatter.ofPattern(format))
            }.getOrNull()
            if (parsed != null) return Dates.startOfDay(parsed)
        }
        return null
    }

    /**
     * Monto absoluto de la celda. Sin coma, el punto separa miles (`12.345`); con coma, la coma es
     * el decimal y el punto también separa miles (`12.345,60`). Nunca devuelve negativos: el signo
     * es del movimiento con el que se cruza, no de la planilla.
     */
    private fun amountOf(cell: String?): Long? {
        val cleaned = cell?.replace(Regex("[^0-9,.-]"), "").orEmpty()
        if (cleaned.isEmpty()) return null
        val number = if (cleaned.contains(',')) {
            cleaned.replace(".", "").replace(',', '.')
        } else {
            cleaned.replace(".", "")
        }
        return number.toDoubleOrNull()?.let { kotlin.math.abs(it).toLong() }
    }
}
