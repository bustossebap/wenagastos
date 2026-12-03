package cl.wenasea.wenagastos.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.importexport.DocumentFiles
import cl.wenasea.wenagastos.ui.common.LocalContainer
import cl.wenasea.wenagastos.ui.common.SectionHeader
import cl.wenasea.wenagastos.ui.common.SubscreenHeader
import cl.wenasea.wenagastos.ui.common.VmFactories
import cl.wenasea.wenagastos.ui.common.WenaButton
import cl.wenasea.wenagastos.ui.common.WenaChip
import cl.wenasea.wenagastos.ui.common.plural

/**
 * Entrenar las categorías con el historial personal.
 *
 * La planilla del usuario no trae plata al historial: trae **la categoría** que él le ponía a cada
 * comercio. Se cruza con los movimientos ya anotados —mismo monto, fecha cercana— y se aprende una
 * regla por comercio repetido. Nada se aplica sin pasar por la revisión de esta pantalla.
 */
@Composable
fun TrainingScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalContainer.current
    val viewModel: TrainingViewModel = viewModel(factory = VmFactories.training(container))
    val state by viewModel.state.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.pick(uri) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SubscreenHeader(
                title = "Entrenar categorías",
                subtitle = "Sube la planilla con la que llevabas tus gastos: dice qué categoría le " +
                    "dabas a cada comercio. No se importan movimientos, solo se aprende de ella.",
                onBack = onBack,
                backLabel = "‹ Ajustes",
            )
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader(title = "1. Tu planilla")
                    Text(
                        text = "Excel o CSV con columnas de fecha, monto, descripción y categoría. " +
                            "Lo que ya está importado del banco no se duplica: se usa para cruzar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    state.fileName?.let { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    WenaButton(
                        text = "Elegir planilla",
                        onClick = { picker.launch(DocumentFiles.TEXT_MIMES) },
                        enabled = !state.busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                    )
                }
            }
        }

        if (state.entries > 0) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SectionHeader(title = "2. Categorías")
                        Text(
                            text = "Leí ${plural(state.entries, "fila", "filas")} de " +
                                "${plural(state.tallies.size, "comercio", "comercios")}. " +
                                "Esta es la traducción propuesta: tócala para cambiarla, o crea " +
                                "la categoría si no existe.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        state.proposals.forEach { proposal ->
                            val times = state.tallies
                                .firstOrNull { tally -> tally.top.name == proposal.name }
                                ?.total
                            ProposalRow(
                                proposal = proposal,
                                categories = state.categories,
                                times = times,
                                onChoose = { id -> viewModel.choose(proposal, id) },
                                onCreate = { viewModel.create(proposal) },
                            )
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val preview = state.preview
                        SectionHeader(title = "3. Cruce")
                        Text(
                            text = buildString {
                                append("Se categorizan ")
                                append(preview?.applicable ?: 0)
                                append(" movimientos ya anotados; ")
                                append(preview?.ambiguous?.size ?: 0)
                                append(" son dudosos —monto y fecha calzan con más de uno— y ")
                                append(preview?.unmatched?.size ?: 0)
                                append(" filas no encontraron pareja.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        if (state.pending > 0) {
                            Text(
                                text = "Faltan ${state.pending} categorías por asociar o crear.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        WenaButton(
                            text = "Aplicar y aprender",
                            onClick = viewModel::apply,
                            enabled = !state.busy && state.pending == 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                        )
                    }
                }
            }
        }

        state.error?.let { message ->
            item { NoticeCard(text = message, isError = true) }
        }
        state.notice?.let { message ->
            item { NoticeCard(text = message, isError = false) }
        }
    }
}

/** Una categoría de la planilla con la categoría de la app a la que se traduce. */
@Composable
private fun ProposalRow(
    proposal: CategoryProposal,
    categories: List<CategoryEntity>,
    times: Int?,
    onChoose: (Long) -> Unit,
    onCreate: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(top = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = proposal.name, style = MaterialTheme.typography.bodyLarge)
            times?.let {
                Text(
                    text = plural(it, "vez", "veces"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (proposal.categoryId == null) {
            TextButton(onClick = onCreate) { Text("Crear «${proposal.name}»") }
        } else {
            val chosen = categories.firstOrNull { it.id == proposal.categoryId }?.name ?: "…"
            WenaChip(text = chosen, selected = true, onClick = { expanded = true })
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                categories.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(category.name) },
                        onClick = {
                            expanded = false
                            onChoose(category.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(text: String, isError: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(16.dp),
        )
    }
}
