package cl.wenasea.wenagastos.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.repo.CategoryRepository
import cl.wenasea.wenagastos.data.repo.HistoryTrainingRepository
import cl.wenasea.wenagastos.domain.HistoryTraining
import cl.wenasea.wenagastos.domain.MerchantTally
import cl.wenasea.wenagastos.domain.TextNorm
import cl.wenasea.wenagastos.domain.TrainingEntry
import cl.wenasea.wenagastos.domain.TrainingPreview
import cl.wenasea.wenagastos.importexport.DocumentFiles
import cl.wenasea.wenagastos.importexport.StatementException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Una categoría de la planilla del usuario y a cuál de la app queda asociada. */
data class CategoryProposal(
    /** Tal como la escribió el usuario. */
    val name: String,
    /** La categoría de la app elegida; `null` si no hay equivalente y hay que crearla. */
    val categoryId: Long? = null,
) {
    val key: String = TextNorm.key(name)
}

data class TrainingUiState(
    val busy: Boolean = false,
    val error: String? = null,
    val fileName: String? = null,
    /** Filas legibles de la planilla. */
    val entries: Int = 0,
    val columns: HistoryTraining.TrainingColumns? = null,
    val tallies: List<MerchantTally> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val proposals: List<CategoryProposal> = emptyList(),
    val preview: TrainingPreview? = null,
    val notice: String? = null,
) {
    /** Nombre -> id, listo para el repositorio. */
    val mapping: Map<String, Long> = proposals
        .mapNotNull { proposal -> proposal.categoryId?.let { proposal.key to it } }
        .toMap()

    val pending: Int = proposals.count { it.categoryId == null }
}

/**
 * Aprender del historial personal: leer la planilla vieja, proponer el mapeo de categorías y
 * cruzar sus filas con los movimientos que ya están anotados.
 *
 * No importa movimientos: la planilla aporta la categoría, no la plata.
 */
class TrainingViewModel(
    private val files: DocumentFiles,
    private val history: HistoryTrainingRepository,
    private val categories: CategoryRepository,
) : ViewModel() {

    private val local = MutableStateFlow(TrainingUiState())

    val state: StateFlow<TrainingUiState> = local

    /** Lee la planilla y deja todo listo para revisar. */
    fun pick(uri: Uri) = viewModelScope.launch {
        local.update { it.copy(busy = true, error = null, notice = null) }
        try {
            val loaded = withContext(Dispatchers.IO) { load(uri) }
            local.update { it.copy(busy = false, notice = loaded) }
        } catch (e: StatementException) {
            local.update { it.copy(busy = false, error = e.message) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            local.update {
                it.copy(busy = false, error = "No pude leer la planilla: ${e.message}")
            }
        }
    }

    /** Cambia la categoría de la app a la que se traduce la de la planilla. */
    fun choose(proposal: CategoryProposal, categoryId: Long) {
        local.update { state ->
            state.copy(
                proposals = state.proposals.map { current ->
                    if (current.key == proposal.key) current.copy(categoryId = categoryId) else current
                },
            )
        }
    }

    /** Crea la categoría que la planilla usa y la app no tiene, y la asocia. */
    fun create(proposal: CategoryProposal) = viewModelScope.launch {
        val id = withContext(Dispatchers.IO) { history.createCategory(proposal.name) }
        val active = withContext(Dispatchers.IO) { categories.listActive() }
        local.update { state ->
            state.copy(
                categories = active,
                proposals = state.proposals.map { current ->
                    if (current.key == proposal.key) current.copy(categoryId = id) else current
                },
            )
        }
    }

    /** Aplica el cruce: categoriza lo que calza y aprende reglas de lo que se repite. */
    fun apply() = viewModelScope.launch {
        val current = local.value
        val preview = current.preview ?: return@launch
        local.update { it.copy(busy = true, error = null) }
        try {
            val message = withContext(Dispatchers.IO) {
                history.apply(preview, current.tallies, current.mapping)
            }
            local.update { it.copy(busy = false, notice = message) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            local.update { it.copy(busy = false, error = "No pude aplicar: ${e.message}") }
        }
    }

    private suspend fun load(uri: Uri): String {
        val rows = files.statement(uri).sheet.rows
        val headerIndex = rows.take(HEADER_SCAN).indexOfFirst {
            HistoryTraining.detectColumns(it) != null
        }
        if (headerIndex < 0) {
            throw StatementException(
                "No encontré una fila de títulos con fecha, monto, descripción y categoría.",
            )
        }
        val columns = HistoryTraining.detectColumns(rows[headerIndex])!!
        val entries = HistoryTraining.entries(rows.drop(headerIndex + 1), columns)
        if (entries.isEmpty()) {
            throw StatementException("El archivo no tiene filas que pueda leer con esas columnas.")
        }
        val tallies = HistoryTraining.tally(entries)
        val active = categories.listActive()
        val proposed = history.proposals(tallies)
        val proposals = proposed.map { (name, appName) ->
            CategoryProposal(name = name, categoryId = idOf(appName, active))
        }.sortedByDescending { proposal -> tallies.firstOrNull { it.top.name == proposal.name }?.total ?: 0 }
        val preview = history.preview(entries)
        local.update {
            it.copy(
                fileName = files.name(uri),
                entries = entries.size,
                columns = columns,
                tallies = tallies,
                categories = active,
                proposals = proposals,
                preview = preview,
            )
        }
        return "Leí ${entries.size} filas de ${tallies.size} comercios."
    }

    private fun idOf(name: String, active: List<CategoryEntity>): Long? =
        active.firstOrNull { TextNorm.plain(it.name) == TextNorm.plain(name) }?.id

    private companion object {
        /** Encabezados repetidos o un título arriba: se buscan en las primeras filas. */
        const val HEADER_SCAN = 12
    }
}
