package cl.wenasea.wenagastos.data.repo

import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryKind
import cl.wenasea.wenagastos.data.local.entity.CategoryNature
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.domain.HistoryTraining
import cl.wenasea.wenagastos.domain.MerchantTally
import cl.wenasea.wenagastos.domain.TextNorm
import cl.wenasea.wenagastos.domain.TrainingEntry
import cl.wenasea.wenagastos.domain.TrainingPreview

/**
 * El historial personal del usuario: la planilla vieja dice qué categoría le daba a cada comercio.
 *
 * **No crea movimientos.** Cruza cada fila con un movimiento que ya está anotado y le pone la
 * categoría; además aprende reglas para que las próximas cartolas entren categorizadas solas.
 */
class HistoryTrainingRepository(
    private val runner: TransactionRunner,
    private val transactions: TransactionRepository,
    private val rules: MerchantRuleRepository,
    private val categories: CategoryRepository,
) {

    /** Los nombres de categoría de la planilla, cada uno con la categoría de la app más parecida. */
    suspend fun proposals(tallies: List<MerchantTally>): Map<String, String> {
        val names = categories.listActive().map { it.name }
        return tallies
            .flatMap { tally -> tally.categories.map { it.name } }
            .distinct()
            .associateWith { name -> HistoryTraining.bestCategory(name, names).orEmpty() }
    }

    /** Lo que el cruce haría: aplicadas, dudosas y sin pareja. No escribe nada. */
    suspend fun preview(entries: List<TrainingEntry>): TrainingPreview =
        HistoryTraining.match(entries, transactions.uncategorized())

    /**
     * Categoriza los movimientos cruzados y aprende las reglas de los comercios que se repiten.
     * Todo dentro de una transacción: o queda entero, o no queda nada.
     *
     * [mapping] va de `TextNorm.key` del nombre de la planilla al id de la categoría de la app.
     */
    suspend fun apply(
        preview: TrainingPreview,
        tallies: List<MerchantTally>,
        mapping: Map<String, Long>,
    ): String = runner.run {
        var categorized = 0
        for (match in preview.matches) {
            val categoryId = mapping[TextNorm.key(match.entry.category)] ?: continue
            categorized += transactions.setCategory(match.transaction.id, categoryId)
        }
        var learned = 0
        for (tally in tallies) {
            if (tally.total < HistoryTraining.MIN_RULE_USES) continue
            val categoryId = mapping[TextNorm.key(tally.top.name)] ?: continue
            rules.learn(tally.label, Direction.DEBIT, categoryId, tally.total)
            learned++
        }
        "Categoricé $categorized movimientos y aprendí $learned reglas de comercio."
    }

    /** Crea la categoría que la planilla usa y la app no tiene; devuelve su id. */
    suspend fun createCategory(name: String): Long = categories.add(
        CategoryEntity(
            name = name.trim().take(CATEGORY_NAME_MAX),
            emoji = "🏷️",
            colorHex = "#616161",
            kind = CategoryKind.EXPENSE,
            sortOrder = 900,
            nature = CategoryNature.VARIABLE,
        ),
    )

    private companion object {
        const val CATEGORY_NAME_MAX = 40
    }
}
