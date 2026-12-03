package cl.wenasea.wenagastos.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.wenasea.wenagastos.data.local.entity.CategoryKind
import cl.wenasea.wenagastos.data.local.entity.CategoryNature
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.domain.Installments
import cl.wenasea.wenagastos.domain.Money
import cl.wenasea.wenagastos.domain.transferColumns
import cl.wenasea.wenagastos.domain.transferEnds
import cl.wenasea.wenagastos.ui.common.LocalContainer
import cl.wenasea.wenagastos.ui.common.VmFactories
import cl.wenasea.wenagastos.ui.common.WenaButton
import cl.wenasea.wenagastos.ui.common.WenaChip
import cl.wenasea.wenagastos.ui.common.digitsOnly

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorScreen(
    txId: Long,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalContainer.current
    val viewModel: EditorViewModel = viewModel(factory = VmFactories.editor(container, txId))
    val state by viewModel.state.collectAsStateWithLifecycle()

    var amountText by rememberSaveable { mutableStateOf("") }
    var merchant by rememberSaveable { mutableStateOf("") }
    var accountId by rememberSaveable { mutableLongStateOf(-1L) }
    var categoryId by rememberSaveable { mutableLongStateOf(-1L) }
    var direction by rememberSaveable { mutableStateOf(Direction.DEBIT) }
    var isTransfer by rememberSaveable { mutableStateOf(false) }
    // El tipo de gasto se elige a mano; si queda en `null` sigue a la categoría ya puesta, que es
    // lo que hace falta al abrir un movimiento viejo.
    var chosenType by rememberSaveable { mutableStateOf<ExpenseType?>(null) }
    var occurredAt by rememberSaveable { mutableLongStateOf(0L) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var prefilled by rememberSaveable { mutableStateOf(false) }
    // Cuentas del traspaso: el origen y el destino se eligen aparte del sentido del movimiento.
    var originId by rememberSaveable { mutableLongStateOf(-1L) }
    var destinationId by rememberSaveable { mutableLongStateOf(-1L) }
    var createCounterpart by rememberSaveable { mutableStateOf(true) }
    // Fase 3: por defecto NO se aprende nada; el usuario marca la casilla a propósito.
    var rememberRule by rememberSaveable { mutableStateOf(false) }
    // Fase 9.3: la cuota. Plegada por defecto, porque la mayoría de los gastos no va en cuotas.
    var installmentOn by rememberSaveable { mutableStateOf(false) }
    var installmentNumberText by rememberSaveable { mutableStateOf("") }
    var installmentTotalText by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(state.transaction) {
        val stored = state.transaction ?: return@LaunchedEffect
        if (!prefilled) {
            amountText = stored.amount.toString()
            merchant = stored.merchantRaw
            accountId = stored.accountId
            categoryId = stored.categoryId ?: -1L
            direction = stored.direction
            isTransfer = stored.isTransfer
            occurredAt = stored.occurredAt
            // Fase 9.3: si la compra venía en cuotas, la casilla se abre con lo que traía.
            installmentOn = stored.installmentTotal != null
            installmentNumberText = stored.installmentNumber?.toString().orEmpty()
            installmentTotalText = stored.installmentTotal?.toString().orEmpty()
            if (stored.isTransfer) {
                val ends = stored.transferEnds()
                originId = ends.originId ?: -1L
                destinationId = ends.destinationId ?: -1L
            }
            prefilled = true
        }
    }

    LaunchedEffect(state.accounts, isTransfer) {
        if (accountId <= 0 && state.accounts.isNotEmpty()) {
            accountId = state.accounts.first().id
        }
        if (isTransfer && state.accounts.isNotEmpty()) {
            // Si venía de un movimiento normal, su cuenta es el origen del traspaso.
            if (originId <= 0) originId = accountId.takeIf { it > 0 } ?: state.accounts.first().id
            if (destinationId <= 0) {
                destinationId = state.accounts.firstOrNull { it.id != originId }?.id ?: -1L
            }
        }
    }

    // Consulta si la otra pata ya está anotada cada vez que cambia algo que la identifica.
    LaunchedEffect(isTransfer, originId, destinationId, direction, amountText, occurredAt) {
        if (isTransfer) {
            viewModel.checkCounterpart(
                amountText = amountText,
                direction = direction,
                accountId = originId.takeIf { it > 0 },
                transferAccountId = destinationId.takeIf { it > 0 },
                occurredAtMillis = if (occurredAt > 0L) occurredAt else Dates.todayMillis(),
            )
        }
    }

    // La casilla viene marcada solo si falta la otra pata: si ya está, se enlaza y no se duplica.
    LaunchedEffect(state.counterpartExists) {
        createCounterpart = !state.counterpartExists
    }

    // ¿Este comercio ya tiene una categoría recordada? (un traspaso no aprende reglas)
    LaunchedEffect(merchant, direction, isTransfer) {
        if (isTransfer) {
            rememberRule = false
        }
        viewModel.checkRule(if (isTransfer) "" else merchant, direction)
    }

    LaunchedEffect(state.saved) {
        if (state.saved) onDone()
    }

    // La naturaleza que se está pidiendo: la que se tocó, o la de la categoría ya puesta (al
    // editar un movimiento viejo) para que sus chips aparezcan donde corresponde.
    val storedCategory = state.categories.firstOrNull { it.id == categoryId }
    val spendType = chosenType
        ?: storedCategory?.let { category -> ExpenseType.of(category.nature) }
        ?: ExpenseType.VARIABLE
    val visibleCategories = state.categories.filter { category ->
        when {
            // Un traspaso no lleva categoría: no es gasto ni ingreso.
            isTransfer -> false
            direction == Direction.DEBIT ->
                category.kind == CategoryKind.EXPENSE && category.nature == spendType.nature
            else -> category.kind == CategoryKind.INCOME
        }
    }
    val effectiveCategoryId = categoryId.takeIf { id ->
        id > 0 && visibleCategories.any { it.id == id }
    }
    // La regla guardada ya apunta a la categoría elegida: no hay nada nuevo que aprender.
    val alreadyRemembered =
        state.rememberedCategoryId != null && state.rememberedCategoryId == effectiveCategoryId

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDone) { Text("Cancelar") }
            Text(
                text = if (state.isEditing) "Editar movimiento" else "Nuevo movimiento",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
        }

        val pendingNote = state.transaction
            ?.takeIf { it.status == TransactionStatus.PENDING }
            ?.notes
        if (pendingNote != null) {
            // Nota de papel aparte, no bloque de color: el aviso tiene que leerse, no gritar.
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Por revisar: $pendingNote",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Text(
            text = "Movimiento",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WenaChip(
                text = "Gasto",
                selected = !isTransfer && direction == Direction.DEBIT,
                onClick = {
                    isTransfer = false
                    direction = Direction.DEBIT
                },
            )
            WenaChip(
                text = "Ingreso",
                selected = !isTransfer && direction == Direction.CREDIT,
                onClick = {
                    isTransfer = false
                    direction = Direction.CREDIT
                },
            )
            WenaChip(
                text = "Traspaso",
                selected = isTransfer,
                onClick = {
                    // El traspaso no se clasifica: se suelta la categoría y el origen manda.
                    if (!isTransfer) direction = Direction.DEBIT
                    isTransfer = true
                    categoryId = -1L
                },
            )
        }

        // «Tipo» solo existe en un gasto: un ingreso se elige por su categoría y un traspaso no se
        // clasifica. Con el sentido ya elegido arriba, el control no repite el botón.
        if (!isTransfer && direction == Direction.DEBIT) {
            Text(
                text = "Tipo",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExpenseType.entries.forEach { option ->
                    WenaChip(
                        text = option.label,
                        selected = spendType == option,
                        onClick = { chosenType = option },
                    )
                }
            }
        }
        Text(
            text = when {
                isTransfer -> "Mueve plata de una cuenta a otra: no suma en gastos ni en ingresos."
                direction == Direction.DEBIT ->
                    "Abajo se ofrecen las categorías de este tipo, no todas."
                else -> "Un ingreso se elige por su categoría."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = amountText,
            onValueChange = { input ->
                amountText = digitsOnly(input, 12)
            },
            label = { Text("Monto") },
            prefix = { Text("$") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = merchant,
            onValueChange = { merchant = it.take(60) },
            label = { Text("¿Dónde / en qué?") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        // Fase 9.3: una compra en cuotas se anota mes a mes, así que el monto de arriba es la
        // cuota y no el precio de la compra. Solo se pregunta en un gasto: un ingreso o un
        // traspaso no se compra en cuotas.
        if (!isTransfer && direction == Direction.DEBIT) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Compra en cuotas",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = if (installmentOn) {
                            installmentHint(amountText, installmentNumberText, installmentTotalText)
                        } else {
                            "El monto es lo que te cobraron este mes, no el precio de la compra."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Checkbox(
                    checked = installmentOn,
                    onCheckedChange = { on -> installmentOn = on },
                )
            }
            if (installmentOn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = installmentNumberText,
                        onValueChange = { input ->
                            installmentNumberText = digitsOnly(input, 2)
                        },
                        label = { Text("Cuota") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = installmentTotalText,
                        onValueChange = { input ->
                            installmentTotalText = digitsOnly(input, 2)
                        },
                        label = { Text("de") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        val dateMillis = if (occurredAt > 0L) occurredAt else Dates.todayMillis()
        Surface(
            onClick = { showDatePicker = true },
            shape = RoundedCornerShape(5.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = Dates.dayLabel(dateMillis),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        text = "Fecha del movimiento",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = Dates.fullDateLabel(dateMillis),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "Cambiar",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (showDatePicker) {
            val initialDate = if (occurredAt > 0L) occurredAt else Dates.todayMillis()
            val pickerState = rememberDatePickerState(
                initialSelectedDateMillis = Dates.toPickerMillis(initialDate),
            )
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pickerState.selectedDateMillis?.let { picked ->
                                occurredAt = Dates.fromPickerMillis(picked)
                            }
                            showDatePicker = false
                        },
                    ) {
                        Text("OK")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) {
                        Text("Cancelar")
                    }
                },
            ) {
                DatePicker(state = pickerState)
            }
        }

        if (isTransfer) {
            Text(
                text = "Origen",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.accounts, key = { it.id }) { account ->
                    WenaChip(
                        text = account.name,
                        selected = originId == account.id,
                        onClick = {
                            originId = account.id
                            if (destinationId == account.id) destinationId = -1L
                        },
                    )
                }
            }
            Text(
                text = "Destino",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    items = state.accounts.filter { it.id != originId },
                    key = { it.id },
                ) { account ->
                    WenaChip(
                        text = account.name,
                        selected = destinationId == account.id,
                        onClick = { destinationId = account.id },
                    )
                }
            }
        } else {
            Text(
                text = "Cuenta",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.accounts, key = { it.id }) { account ->
                    WenaChip(
                        text = account.name,
                        selected = accountId == account.id,
                        onClick = { accountId = account.id },
                    )
                }
            }
        }

        if (isTransfer && originId > 0 && destinationId > 0) {
            val counterpartAmount = Money.parse(amountText)
            val destinationName = state.accounts.firstOrNull { it.id == destinationId }?.name
                ?: "la cuenta de destino"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Registrar la otra pata",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = if (state.counterpartExists) {
                            "Ya está anotada en $destinationName: se enlazan las dos."
                        } else if (counterpartAmount != null) {
                            "Anota ${Money.format(counterpartAmount)} en $destinationName con " +
                                "el sentido contrario."
                        } else {
                            "Anota el mismo monto en $destinationName con el sentido contrario."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Checkbox(
                    checked = createCounterpart && !state.counterpartExists,
                    onCheckedChange = { createCounterpart = it },
                    enabled = !state.counterpartExists,
                )
            }
        }

        if (!isTransfer) {
            Text(
                text = if (direction == Direction.DEBIT) {
                    "Categoría · ${spendType.label}"
                } else {
                    "Categoría"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (visibleCategories.isEmpty()) {
                Text(
                    text = if (direction == Direction.DEBIT) {
                        "No hay categorías de tipo ${spendType.label}. Se crean en Reportes → " +
                            "Presupuestos → Editar."
                    } else {
                        "No hay categorías de ingreso. Se crean en Reportes → Presupuestos → Editar."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visibleCategories, key = { it.id }) { category ->
                    WenaChip(
                        text = "${category.emoji} ${category.name}",
                        selected = effectiveCategoryId == category.id,
                        onClick = {
                            categoryId = if (categoryId == category.id) -1L else category.id
                        },
                    )
                }
            }
        }

        if (!isTransfer) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Recordar para este comercio",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = when {
                            effectiveCategoryId == null ->
                                "Elige una categoría para poder recordarla."
                            alreadyRemembered ->
                                "Ya está recordado: este comercio siempre se anota aquí."
                            state.hasRule ->
                                "Se recuerda otra categoría; marca para cambiarla."
                            else ->
                                "El próximo aviso de este comercio se anota en esta categoría."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Checkbox(
                    checked = rememberRule && effectiveCategoryId != null,
                    onCheckedChange = { rememberRule = it },
                    enabled = effectiveCategoryId != null && !alreadyRemembered,
                )
            }
        }

        state.error?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(Modifier.height(8.dp))

        WenaButton(
            text = if (state.isEditing) "Guardar cambios" else "Guardar",
            onClick = {
                // Un traspaso guarda la cuenta propia en `accountId` y la otra punta en
                // `transferAccountId`, según si la plata sale o entra.
                val columns = if (isTransfer && originId > 0 && destinationId > 0) {
                    transferColumns(direction, originId, destinationId)
                } else {
                    null
                }
                viewModel.save(
                    amountText = amountText,
                    merchant = merchant,
                    accountId = columns?.accountId ?: accountId.takeIf { it > 0 },
                    categoryId = effectiveCategoryId,
                    direction = direction,
                    isTransfer = isTransfer,
                    transferAccountId = columns?.transferAccountId,
                    createCounterpart = createCounterpart && !state.counterpartExists,
                    rememberRule = rememberRule && !alreadyRemembered,
                    // Las casillas solo se mandan si la compra va en cuotas y es un gasto; el
                    // ViewModel igual las descarta si no calzan.
                    installmentNumber = installmentNumberText
                        .toIntOrNull()
                        ?.takeIf { installmentOn && !isTransfer && direction == Direction.DEBIT },
                    installmentTotal = installmentTotalText
                        .toIntOrNull()
                        ?.takeIf { installmentOn && !isTransfer && direction == Direction.DEBIT },
                    occurredAtMillis = if (occurredAt > 0L) occurredAt else Dates.todayMillis(),
                )
            },
            enabled = !state.saving,
            modifier = Modifier.fillMaxWidth(),
        )

        if (state.isEditing) {
            TextButton(
                onClick = { viewModel.delete(onDone) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Eliminar movimiento", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/**
 * Qué se lee debajo de las casillas de la cuota: qué falta escribir, qué está mal o cuánto queda por
 * pagar con lo que ya se escribió.
 *
 * La cuenta se hace con el monto del movimiento —que en una compra en cuotas es la cuota del mes—
 * porque es lo único que la app sabe de esta compra sin mirar la cartola.
 */
private fun installmentHint(amountText: String, numberText: String, totalText: String): String {
    val total = totalText.toIntOrNull()
    val number = numberText.toIntOrNull()
    if (total == null || total < 2) return "¿En cuántas cuotas? Por ejemplo 12."
    Installments.validate(number, total)?.let { return "$it." }
    if (number == null) return "Son $total cuotas: se anota una por mes."
    val remaining = total - number
    val perCharge = Money.parse(amountText)
    return when {
        remaining == 0 -> "Cuota $number de $total: con esta queda pagada."
        perCharge == null ->
            if (remaining == 1) "Cuota $number de $total · queda 1." else
                "Cuota $number de $total · quedan $remaining."
        remaining == 1 -> "Cuota $number de $total · queda 1 por pagar de ${Money.format(perCharge)}."
        else -> "Cuota $number de $total · quedan $remaining por pagar de " +
            Money.format(perCharge) + " cada una."
    }
}

/**
 * El tipo de gasto que se elige antes de la categoría. Los tres primeros son la naturaleza de la
 * categoría (`CategoryNature`); el traspaso no es un gasto ni lleva categoría, pero se elige en el
 * mismo lugar porque es la misma pregunta: «¿qué es esto?».
 *
 * Vive acá y no en el dominio porque no se guarda: la naturaleza queda en la categoría y el
 * traspaso en `TransactionEntity.isTransfer`. Esto es solo el orden en que se pregunta.
 */
private enum class ExpenseType(val label: String, val nature: CategoryNature) {
    FIXED("Fijo", CategoryNature.FIXED),
    VARIABLE("Variable", CategoryNature.VARIABLE),
    SAVINGS("Ahorro", CategoryNature.SAVINGS),
    ;

    companion object {
        /** La naturaleza de una categoría, como tipo elegible. Nunca devuelve `null`. */
        fun of(nature: CategoryNature): ExpenseType =
            entries.firstOrNull { it.nature == nature } ?: VARIABLE
    }
}

