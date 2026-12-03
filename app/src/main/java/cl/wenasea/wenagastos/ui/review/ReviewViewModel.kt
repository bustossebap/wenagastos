package cl.wenasea.wenagastos.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryKind
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.repo.CategoryRepository
import cl.wenasea.wenagastos.data.repo.TransactionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReviewUiState(
    val pending: List<TransactionEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val reviewed: Int = 0,
    val busy: Boolean = false,
    val error: String? = null,
)

/**
 * Revisión en lote de lo que quedó «Por revisar».
 *
 * Un movimiento pendiente está así porque le falta la categoría o el comercio. Acá se le pone la
 * categoría y se confirma en el mismo toque, sin abrir el editor movimiento por movimiento.
 */
class ReviewViewModel(
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
) : ViewModel() {

    private val local = MutableStateFlow(ReviewUiState())

    val state: StateFlow<ReviewUiState> = local

    fun load() = viewModelScope.launch {
        local.update { it.copy(busy = true, error = null) }
        try {
            val (open, active) = withContext(Dispatchers.IO) {
                transactions.pending() to categories.listActive()
            }
            local.update { it.copy(busy = false, pending = open, categories = active) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            local.update { it.copy(busy = false, error = "No pude leer los pendientes.") }
        }
    }

    /** La categoría elegida confirma el movimiento y lo saca de la lista. */
    fun confirm(transaction: TransactionEntity, categoryId: Long) = viewModelScope.launch {
        try {
            val changed = withContext(Dispatchers.IO) { transactions.confirm(transaction.id, categoryId) }
            if (changed > 0) {
                local.update { current ->
                    current.copy(
                        pending = current.pending.filterNot { it.id == transaction.id },
                        reviewed = current.reviewed + 1,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            local.update { it.copy(error = "No pude confirmar ese movimiento.") }
        }
    }

    /** Las categorías que le sirven a un movimiento: gasto o ingreso, según su sentido. */
    fun categoriesFor(transaction: TransactionEntity, active: List<CategoryEntity>) =
        active.filter { category ->
            category.kind == if (transaction.direction == Direction.DEBIT) {
                CategoryKind.EXPENSE
            } else {
                CategoryKind.INCOME
            }
        }
}
