package cl.wenasea.wenagastos.ui.movements

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.domain.CategoryFilter
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.domain.Ledger
import cl.wenasea.wenagastos.domain.Money
import cl.wenasea.wenagastos.domain.MovementSearch
import cl.wenasea.wenagastos.domain.Reports
import cl.wenasea.wenagastos.ui.common.AccountChip
import cl.wenasea.wenagastos.ui.common.AddMovementButton
import cl.wenasea.wenagastos.ui.common.EmptyState
import cl.wenasea.wenagastos.ui.common.LedgerRule
import cl.wenasea.wenagastos.ui.common.LocalContainer
import cl.wenasea.wenagastos.ui.common.MonthSwitcher
import cl.wenasea.wenagastos.ui.common.TransactionRow
import cl.wenasea.wenagastos.ui.common.VmFactories
import cl.wenasea.wenagastos.ui.common.plural
import cl.wenasea.wenagastos.ui.home.colorFor
import cl.wenasea.wenagastos.ui.home.emojiFor
import cl.wenasea.wenagastos.ui.home.subtitleFor
import cl.wenasea.wenagastos.ui.home.titleFor
import cl.wenasea.wenagastos.ui.ledger.LedgerViewModel
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun MovementsScreen(
    modifier: Modifier = Modifier,
    /** Mes con el que abre: llega desde «Ver movimientos» en Inicio. */
    initialMonth: YearMonth? = null,
    /** Cuenta con la que abre: llega desde «Movimientos» en el detalle de Saldos. */
    initialAccountId: Long? = null,
    onOpenTransaction: (Long) -> Unit = {},
    onAddMovement: () -> Unit = {},
) {
    val container = LocalContainer.current
    val viewModel: LedgerViewModel =
        viewModel(factory = VmFactories.ledger(container, initialMonth, initialAccountId))
    val state by viewModel.state.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var categoryKey by rememberSaveable { mutableStateOf(CATEGORY_ALL_KEY) }
    // Filtro por día o por rango, en días epoch; 0 es «sin filtro». Saveable para la rotación.
    var desdeDia by rememberSaveable { mutableLongStateOf(0L) }
    var hastaDia by rememberSaveable { mutableLongStateOf(0L) }
    var fechaAbierta by remember { mutableStateOf(false) }

    // Las opciones son las categorías que aparecen en el mes/alcance, más «Sin categoría»: el
    // selector no ofrece una categoría que no tendría resultados.
    val categoryChoices = remember(state.categories, state.transactions) {
        val used = state.transactions.mapNotNull { it.categoryId }.toSet()
        buildList {
            add(CategoryChoice(CATEGORY_ALL_KEY, "Todas"))
            add(CategoryChoice(CATEGORY_UNCATEGORIZED_KEY, "Sin categoría"))
            state.categories.values
                .filter { it.id in used }
                .forEach { category ->
                    add(
                        CategoryChoice(
                            key = "$CATEGORY_ID_PREFIX${category.id}",
                            label = "${category.emoji} ${category.name}",
                        ),
                    )
                }
        }
    }

    // Si el mes o la cuenta dejan fuera la categoría elegida, se vuelve a «Todas» en vez de
    // mostrar una lista vacía que parece un error.
    LaunchedEffect(categoryChoices) {
        if (categoryChoices.none { it.key == categoryKey }) {
            categoryKey = CATEGORY_ALL_KEY
        }
    }

    val categoryFilter = remember(categoryKey) { categoryFilterOf(categoryKey) }
    val fromDate = if (desdeDia > 0L) LocalDate.ofEpochDay(desdeDia) else null
    val toDate = if (hastaDia > 0L) LocalDate.ofEpochDay(hastaDia) else null
    val filtered = remember(state.transactions, query, categoryFilter, desdeDia, hastaDia) {
        MovementSearch.byDate(
            MovementSearch.filter(state.transactions, query, categoryFilter),
            fromDate,
            toDate,
        )
    }
    val filtersActive = query.isNotBlank() || categoryFilter != CategoryFilter.All ||
        fromDate != null || toDate != null

    // La tecla del filtro de fecha se lee con lo que hace: todo el mes, un día o un rango.
    val dateLabel = when {
        fromDate == null && toDate == null -> "Fecha: todo"
        fromDate != null && toDate == null -> "Fecha: ${Dates.shortDateLabel(fromDate)}"
        fromDate == null && toDate != null -> "Fecha: hasta ${Dates.shortDateLabel(toDate)}"
        fromDate != null && toDate != null && fromDate == toDate ->
            "Fecha: ${Dates.shortDateLabel(fromDate)}"
        fromDate != null && toDate != null ->
            "Fecha: ${Dates.shortDateLabel(fromDate)} a ${Dates.shortDateLabel(toDate)}"
        else -> "Fecha: todo"
    }

    val grouped = remember(filtered) {
        filtered.groupBy { Dates.toLocalDate(it.occurredAt) }
    }
    // Las cuentas del filtro, en el orden del cálculo: las archivadas no se ofrecen.
    val filterAccounts = remember(state.accounts) { Ledger.selectable(state.accounts.values) }
    // El subtotal del encabezado sólo aparece si hay algo que sumar: "$0" en cada día que sólo
    // tuvo abonos se lee como un error. Al buscar, el total es el de lo filtrado.
    val filteredExpenses = remember(filtered) { Reports.expenses(filtered) }
    val filteredIncome = remember(filtered) { Reports.income(filtered) }
    val expensesLabel = when {
        filteredExpenses > 0 -> "Gastos ${Money.format(filteredExpenses)}"
        filteredIncome > 0 -> "Ingresos ${Money.format(filteredIncome)}"
        else -> ""
    }
    // 9.4: el saldo es de la cuenta elegida y del mes, no del resultado del buscador.
    val balanceLabel = if (state.balanceVisible) {
        val isCredit = state.accountId
            ?.let { state.accounts[it]?.kind == AccountKind.CREDIT }
            ?: false
        balanceText(state.balance, isCredit)
    } else {
        null
    }

    if (fechaAbierta) {
        DateFilterDialog(
            desde = desdeDia,
            hasta = hastaDia,
            onDismiss = { fechaAbierta = false },
            onApply = { from, to ->
                desdeDia = from
                hastaDia = to
                fechaAbierta = false
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                Text(
                    text = "Movimientos",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = state.accountName?.let { "Lo que pasó en $it" }
                        ?: "Todo lo que entró y salió este mes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (balanceLabel != null) {
                    Text(
                        text = balanceLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        item {
            MonthSwitcher(
                month = state.month,
                onPrevious = viewModel::previousMonth,
                onNext = viewModel::nextMonth,
            )
        }

        // Fase 9.2: el mismo mes, visto desde una cuenta. Los chips son cuentas y no categorías:
        // la pregunta es «¿qué se movió en esta cuenta?», no «en qué se fue la plata».
        if (filterAccounts.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AccountChip(
                        label = "Todas",
                        account = null,
                        selected = state.accountId == null,
                        onClick = { viewModel.selectAccount(null) },
                    )
                    filterAccounts.forEach { account ->
                        AccountChip(
                            label = account.name,
                            account = account,
                            selected = state.accountId == account.id,
                            onClick = { viewModel.selectAccount(account.id) },
                        )
                    }
                }
            }
        }

        // El bloque para agregar va pegado a los chips: el filtro de cuenta y el botón que anota un
        // movimiento en esa cuenta son la misma pregunta, y al final de la lista había que
        // scrollear todo un mes para encontrarlo.
        item {
            AddMovementButton(
                onClick = onAddMovement,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
        }

        item {
            Column(modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(60) },
                    label = { Text("Buscar") },
                    placeholder = { Text("Nombre o monto exacto") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            Text(
                                text = "Limpiar",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clickable { query = "" }
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                        }
                    },
                )
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CategoryDropdown(
                        selectedLabel = categoryChoices.firstOrNull { it.key == categoryKey }?.label
                            ?: "Todas",
                        choices = categoryChoices,
                        onSelect = { categoryKey = it.key },
                        modifier = Modifier.weight(1.4f),
                    )
                    DateFilterButton(
                        label = dateLabel,
                        active = fromDate != null || toDate != null,
                        onClick = { fechaAbierta = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = plural(filtered.size, "movimiento", "movimientos"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = expensesLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LedgerRule()
            }
        }

        if (grouped.isEmpty()) {
            item {
                if (filtersActive) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(
                            title = "Sin resultados",
                            hint = if (state.accountId != null) {
                                "Esta cuenta no tiene coincidencias con el filtro en " +
                                    "${Dates.monthLabel(state.month)}."
                            } else {
                                "Ningún movimiento de ${Dates.monthLabel(state.month)} " +
                                    "coincide con el filtro."
                            },
                        )
                        TextButton(
                            onClick = {
                                query = ""
                                categoryKey = CATEGORY_ALL_KEY
                                desdeDia = 0L
                                hastaDia = 0L
                            },
                        ) {
                            Text("Limpiar filtros")
                        }
                    }
                } else {
                    EmptyState(
                        title = "Sin movimientos",
                        hint = if (state.accountId != null) {
                            "Esta cuenta no tuvo movimientos en ${Dates.monthLabel(state.month)}."
                        } else {
                            "Cuando agregues un gasto o llegue una notificación del banco, " +
                                "aparecerá acá."
                        },
                    )
                }
            }
        } else {
            grouped.forEach { (date, dayTransactions) ->
                item(key = "day-$date") {
                    Column(modifier = Modifier.padding(top = 20.dp, bottom = 6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = Dates.dayLabel(dayTransactions.first().occurredAt),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            // Mismo criterio que el encabezado del mes: sin *Por revisar* ni
                            // traspasos, para que un día nunca sume más que el total del mes.
                            val dayExpenses = Reports.expenses(dayTransactions)
                            if (dayExpenses > 0) {
                                Text(
                                    text = Money.format(dayExpenses),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        LedgerRule(modifier = Modifier.padding(top = 6.dp))
                    }
                }
                itemsIndexed(
                    items = dayTransactions,
                    key = { _, transaction -> transaction.id },
                ) { index, transaction ->
                    if (index > 0) LedgerRule()
                    TransactionRow(
                        emoji = state.emojiFor(transaction),
                        emojiColor = state.colorFor(transaction),
                        title = state.titleFor(transaction),
                        subtitle = state.subtitleFor(transaction),
                        direction = transaction.direction,
                        amount = transaction.amount,
                        onClick = { onOpenTransaction(transaction.id) },
                    )
                }
            }
        }
    }
}

private const val CATEGORY_ALL_KEY = "all"
private const val CATEGORY_UNCATEGORIZED_KEY = "uncategorized"
private const val CATEGORY_ID_PREFIX = "id:"

/** Una opción del selector de categoría. La clave se guarda en `rememberSaveable`. */
private data class CategoryChoice(val key: String, val label: String)

private fun categoryFilterOf(key: String): CategoryFilter = when {
    key == CATEGORY_ALL_KEY -> CategoryFilter.All
    key == CATEGORY_UNCATEGORIZED_KEY -> CategoryFilter.Uncategorized
    else -> key.removePrefix(CATEGORY_ID_PREFIX)
        .toLongOrNull()
        ?.let { CategoryFilter.One(it) }
        ?: CategoryFilter.All
}

/**
 * Selector compacto de categoría: el mismo bloque-tecla de los filtros, con un menú desplegable.
 * No se usa `FilterChip` porque la fila de categorías presentes puede ser larga y el menú se lee
 * mejor en vertical.
 */
@Composable
private fun CategoryDropdown(
    selectedLabel: String,
    choices: List<CategoryChoice>,
    onSelect: (CategoryChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(5.dp)
    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 36.dp)
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .clickable { expanded = true }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Categoría: $selectedLabel",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "▾",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.label) },
                    onClick = {
                        onSelect(choice)
                        expanded = false
                    },
                )
            }
        }
    }
}

/**
 * La línea de saldo del encabezado (9.4). En una cuenta de efectivo es lo que hay; en una tarjeta
 * el signo decide el texto: negativo es deuda y positivo, saldo a favor. Sin corte anterior, el
 * saldo no se sabe y no se inventa un cero.
 */
internal fun balanceText(balance: Long?, credit: Boolean): String = when {
    balance == null -> "Sin saldo"
    credit && balance < 0 -> "Deuda ${Money.format(-balance)}"
    credit && balance > 0 -> "Saldo a favor ${Money.format(balance)}"
    else -> "Saldo ${Money.format(balance)}"
}

/** Botón-tecla del filtro de fecha: mismo dibujo que el de categoría, con su propia etiqueta. */
@Composable
private fun DateFilterButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(5.dp)
    val border = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 36.dp)
                .clip(shape)
                .border(1.dp, border, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "▾",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Selector de un día. Material 3 trabaja en milisegundos UTC, así que la traducción pasa por
 * `Dates`; el resultado se devuelve como día epoch para que sobreviva a la rotación.
 *
 * Se elige un día y no un rango porque el selector de rango de Material está pensado para una
 * pantalla completa: dentro de un diálogo el encabezado se parte en cuatro renglones. El mes ya lo
 * elige el conmutador de arriba, así que acá falta solo el día.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateFilterDialog(
    desde: Long,
    hasta: Long,
    onDismiss: () -> Unit,
    onApply: (Long, Long) -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = desde.takeIf { it > 0L }
            ?.let { Dates.toPickerMillis(Dates.startOfDay(LocalDate.ofEpochDay(it))) },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val dia = state.selectedDateMillis
                    // Sin día elegido no hay nada que filtrar: se cierra y queda como estaba. Para
                    // soltar el filtro está «Quitar», que es una acción explícita.
                    if (dia != null) {
                        val day = Dates.toLocalDate(Dates.fromPickerMillis(dia)).toEpochDay()
                        onApply(day, day)
                    } else {
                        onDismiss()
                    }
                },
            ) { Text("Filtrar") }
        },
        dismissButton = {
            Row {
                if (desde > 0L || hasta > 0L) {
                    TextButton(onClick = { onApply(0L, 0L) }) { Text("Quitar") }
                }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        },
    ) {
        Column {
            Text(
                text = "Filtrar por un día",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 8.dp),
            )
            DatePicker(
                state = state,
                title = null,
                headline = null,
                showModeToggle = false,
            )
        }
    }
}

