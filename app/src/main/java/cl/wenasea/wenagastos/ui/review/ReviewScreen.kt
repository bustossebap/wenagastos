package cl.wenasea.wenagastos.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.domain.Money
import cl.wenasea.wenagastos.ui.common.EmptyState
import cl.wenasea.wenagastos.ui.common.LocalContainer
import cl.wenasea.wenagastos.ui.common.SubscreenHeader
import cl.wenasea.wenagastos.ui.common.VmFactories
import cl.wenasea.wenagastos.ui.common.WenaChip
import cl.wenasea.wenagastos.ui.common.plural

/**
 * Revisión en lote: cada movimiento que quedó «Por revisar» con sus categorías a un toque.
 *
 * Elegir la categoría confirma el movimiento en el mismo gesto y lo saca de la lista. La nota que
 * explica el motivo se muestra arriba, para saber por qué estaba pendiente.
 */
@Composable
fun ReviewScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalContainer.current
    val viewModel: ReviewViewModel = viewModel(factory = VmFactories.review(container))
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.load() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SubscreenHeader(
                title = "Por revisar",
                subtitle = "Movimientos que entraron sin lo necesario para clasificarlos. Elige " +
                    "la categoría y quedan confirmados: no hay que abrir el editor uno por uno.",
                onBack = onBack,
                backLabel = "‹ Inicio",
            )
        }

        if (state.reviewed > 0) {
            item {
                Text(
                    text = "${plural(state.reviewed, "confirmado", "confirmados")} en esta sesión.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.pending.isEmpty() && !state.busy) {
            item {
                EmptyState(
                    title = "Nada por revisar",
                    hint = "Todo lo que entró está confirmado o ignorado.",
                )
            }
        }

        items(state.pending, key = { it.id }) { transaction ->
            PendingCard(
                transaction = transaction,
                categories = viewModel.categoriesFor(transaction, state.categories),
                onConfirm = { categoryId -> viewModel.confirm(transaction, categoryId) },
            )
        }

        state.error?.let { message ->
            item {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun PendingCard(
    transaction: TransactionEntity,
    categories: List<CategoryEntity>,
    onConfirm: (Long) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = transaction.merchantRaw.ifBlank { "Sin comercio" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = buildString {
                    append(Money.formatSigned(transaction.direction, transaction.amount))
                    append(" · ")
                    append(Dates.fullDateLabel(transaction.occurredAt))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            transaction.notes?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (categories.isEmpty()) {
                Text(
                    text = "No hay categorías para este tipo de movimiento.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    items(categories, key = { it.id }) { category ->
                        WenaChip(
                            text = "${category.emoji} ${category.name}",
                            selected = false,
                            onClick = { onConfirm(category.id) },
                        )
                    }
                }
            }
        }
    }
}
