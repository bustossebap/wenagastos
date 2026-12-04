package cl.wenasea.wenagastos.ui.settings

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.wenasea.wenagastos.data.local.Prefs
import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.domain.accountNumber
import cl.wenasea.wenagastos.domain.cardNumbers
import cl.wenasea.wenagastos.ui.common.BankLogo
import cl.wenasea.wenagastos.ui.common.LocalContainer
import cl.wenasea.wenagastos.ui.common.SectionHeader
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import cl.wenasea.wenagastos.ui.common.VmFactories
import cl.wenasea.wenagastos.ui.common.WenaButton
import cl.wenasea.wenagastos.ui.common.plural

@Composable
fun SettingsScreen(
    onOpenRules: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenTraining: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val container = LocalContainer.current
    val viewModel: SettingsViewModel = viewModel(factory = VmFactories.settings(container))
    val state by viewModel.state.collectAsStateWithLifecycle()

    var editTarget by remember { mutableStateOf<AccountEditTarget?>(null) }
    var accountToDelete by remember { mutableStateOf<AccountEntity?>(null) }
    var editingAccounts by remember { mutableStateOf(false) }
    // El orden guardado en el teléfono: es una preferencia, no un dato de la base.
    val savedOrder = remember { Prefs.accountOrder(container.app) }
    var ordered by remember(state.accounts) {
        mutableStateOf(
            state.accounts.sortedBy { account ->
                savedOrder.indexOf(account.id).let { if (it < 0) Int.MAX_VALUE else it }
            },
        )
    }

    // Guardar, archivar y borrar avisan por `saved`: acá se cierra el diálogo.
    LaunchedEffect(state.saved) {
        if (state.saved) {
            editTarget = null
            viewModel.consumeSaved()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Ajustes",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Todo se guarda solo en este teléfono",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            GroupTitle(text = "Tus Datos Bancarios")
        }

        item {
            StatementsCard(
                state = state,
                onImportStatement = viewModel::importStatement,
                onOpenDocuments = viewModel::loadDocuments,
                onDeleteDocument = viewModel::deleteDocument,
            )
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Administración de Cuentas y Tarjetas",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val bankAccounts = ordered.filter { it.kind != AccountKind.CREDIT }
                    val creditCards = ordered.filter { it.kind == AccountKind.CREDIT }
                    if (bankAccounts.isNotEmpty()) {
                        GroupLabel(text = "Cuentas Bancarias")
                    }
                    bankAccounts.forEach { account ->
                        // `key`: al reordenar, cada fila sigue siendo la misma cuenta y el gesto no
                        // salta a la fila vecina.
                        key(account.id) {
                            if (editingAccounts) {
                                EditableAccountRow(
                                    account = account,
                                    onDelete = { accountToDelete = account },
                                    onMove = { delta ->
                                        val nuevo = ordered.moved(account.id, delta)
                                        if (nuevo != ordered) {
                                            ordered = nuevo
                                            Prefs.setAccountOrder(container.app, ordered.map { it.id })
                                            true
                                        } else {
                                            false
                                        }
                                    },
                                )
                            } else {
                                AccountRow(
                                    account = account,
                                    movements = state.movementCount(account),
                                    onClick = { editTarget = AccountEditTarget(account) },
                                )
                            }
                        }
                    }
                    if (creditCards.isNotEmpty()) {
                        GroupLabel(text = "Tarjetas de Crédito")
                    }
                    creditCards.forEach { account ->
                        key(account.id) {
                            if (editingAccounts) {
                                EditableAccountRow(
                                    account = account,
                                    onDelete = { accountToDelete = account },
                                    onMove = { delta ->
                                        val nuevo = ordered.moved(account.id, delta)
                                        if (nuevo != ordered) {
                                            ordered = nuevo
                                            Prefs.setAccountOrder(container.app, ordered.map { it.id })
                                            true
                                        } else {
                                            false
                                        }
                                    },
                                )
                            } else {
                                AccountRow(
                                    account = account,
                                    movements = state.movementCount(account),
                                    onClick = { editTarget = AccountEditTarget(account) },
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        WenaButton(
                            text = "Agregar cuenta",
                            onClick = { editTarget = AccountEditTarget(account = null) },
                            modifier = Modifier.weight(1f),
                        )
                        if (ordered.isNotEmpty()) {
                            WenaButton(
                                text = if (editingAccounts) "Listo" else "Editar",
                                onClick = {
                                    if (editingAccounts) {
                                        Prefs.setAccountOrder(container.app, ordered.map { it.id })
                                    }
                                    editingAccounts = !editingAccounts
                                },
                                containerColor = if (editingAccounts) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                contentColor = if (editingAccounts) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                // «Editar» es la acción secundaria de las dos, así que lleva
                                // contorno: sin él se leía como un bloque más del fondo.
                                outlineColor = if (editingAccounts) {
                                    null
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        item {
            GroupTitle(text = "Tus Categorías")
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader(title = "Entrenar categorías")
                    Text(
                        text = "Sube la planilla con la que llevabas tus gastos para enseñarle " +
                            "a la app qué categoría le dabas a cada comercio. No importa " +
                            "movimientos: cruza esos datos con lo que ya está anotado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    TextButton(onClick = onOpenTraining) { Text("Abrir entrenamiento") }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader(title = "Reglas por comercio")
                    Text(
                        text = "Los comercios que ya te aprendiste: la categoría que elegiste se " +
                            "anota sola la próxima vez, incluso si la lista fija diría otra cosa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    TextButton(onClick = onOpenRules) { Text("Ver reglas") }
                }
            }
        }

        item {
            GroupTitle(text = "Aplicación")
        }

        item {
            DataCard(
                state = state,
                onExportCsv = viewModel::exportCsv,
                onExportJson = viewModel::exportJson,
                onCreateBackup = viewModel::createBackup,
                onRestoreBackup = viewModel::restoreBackup,
            )
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionHeader(title = "Avisos de los bancos")
                    Text(
                        text = "El texto crudo de lo que publicaron las apps de tus bancos y qué " +
                            "hizo la app con cada aviso. Es la pantalla que explica por qué un " +
                            "gasto no se anotó: si el banco no avisó, ahí no hay nada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    TextButton(onClick = onOpenDiagnostics) { Text("Ver últimos avisos") }
                }
            }
        }

        item {
            LockCard(lock = container.appLock)
        }

        item {
            ThemeCard()
        }
    }

    accountToDelete?.let { account ->
        AlertDialog(
            onDismissRequest = { accountToDelete = null },
            title = { Text("¿Eliminar ${account.name}?") },
            text = {
                Text(
                    if (state.movementCount(account) > 0) {
                        "Tiene movimientos, así que se archiva: deja de ofrecerse y sus avisos " +
                            "nuevos quedan en Por revisar."
                    } else {
                        "No tiene movimientos: se borra de forma definitiva."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        ordered = ordered.filterNot { it.id == account.id }
                        accountToDelete = null
                        viewModel.removeAccount(account)
                    },
                ) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { accountToDelete = null }) { Text("Cancelar") }
            },
        )
    }

    editTarget?.let { target ->
        val editing = target.account
        AccountEditDialog(
            account = editing,
            movementCount = editing?.let(state::movementCount) ?: 0,
            error = state.error,
            onDismiss = {
                editTarget = null
                viewModel.clearError()
            },
            onSave = { name, institution, kind, accountNumber, cards, credit ->
                viewModel.saveAccount(
                    editing,
                    name,
                    institution,
                    kind,
                    accountNumber,
                    cards,
                    credit,
                )
            },
            onSetActive = { active ->
                editing?.let { viewModel.setActive(it, active) }
            },
            onDelete = { editing?.let(viewModel::removeAccount) },
        )
    }

}

/** «•••• 1483 + débito •••• 4321»: la cuenta primero y después las tarjetas que gastan de ella. */
private fun AccountEntity.numbersLabel(): String {
    val account = accountNumber()
    val cards = cardNumbers()
    return when {
        kind == AccountKind.CREDIT ->
            cards.joinToString(" · ") { "•••• $it" }.ifEmpty { "sin números" }
        account == null && cards.isEmpty() -> "sin números"
        account == null -> cards.joinToString(" · ") { "•••• $it" }
        cards.isEmpty() -> "•••• $account"
        else -> "•••• $account + débito " + cards.joinToString(" · ") { "•••• $it" }
    }
}

/** Encabezado de cada grupo de Ajustes: datos bancarios, categorías y aplicación. */
@Composable
private fun GroupTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** Encabezado de cada grupo dentro de «Cuentas»: corriente/vista arriba, crédito abajo. */
@Composable
private fun GroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp, bottom = 2.dp),
    )
}

/** Una cuenta en la lista de Ajustes: logo, nombre y el detalle del número y los movimientos. */
@Composable
private fun AccountRow(
    account: AccountEntity,
    movements: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BankLogo(
            institution = account.institution,
            colorHex = account.colorHex,
            size = 34,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (account.isActive) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                if (!account.isActive) {
                    Text(
                        text = "archivada",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            Text(
                text = buildString {
                    append(account.institution.label)
                    append(" · ")
                    append(account.kind.label)
                    append(" · ")
                    append(account.numbersLabel())
                    append(" · ")
                    append(plural(movements, "movimiento", "movimientos"))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Una cuenta en modo edición: se arrastra **toda la fila** —asa, logo y nombre— y se borra con la ×.
 *
 * El gesto se toma en la fila, sin pulsación larga: dentro de una lista que se desplaza, el
 * long-press lo ganaba el scroll y la cuenta nunca se movía.
 *
 * El movimiento se compensa: al cambiar de puesto la fila salta su propia altura de golpe, así que
 * se le devuelve esa altura al desplazamiento. Dibujada queda exactamente donde estaba y sigue al
 * dedo: no se ve ningún salto, y el puesto cambia cuando se cruza la mitad de la fila vecina. Al
 * soltar, el resto se acomoda con una animación corta en vez de encajar de un tirón.
 */
@Composable
private fun EditableAccountRow(
    account: AccountEntity,
    onDelete: () -> Unit,
    onMove: (Int) -> Boolean,
) {
    var offset by remember(account.id) { mutableFloatStateOf(0f) }
    var altura by remember(account.id) { mutableFloatStateOf(0f) }
    var arrastrando by remember(account.id) { mutableStateOf(false) }
    var asentando by remember(account.id) { mutableStateOf<Job?>(null) }
    val alcance = rememberCoroutineScope()
    val haptica = LocalHapticFeedback.current
    val forma = MaterialTheme.shapes.small
    // El realce entra y sale suave; si apareciera de golpe, el salto se notaría más.
    val realce by animateFloatAsState(
        targetValue = if (arrastrando) 1f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "realce",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .onSizeChanged { altura = it.height.toFloat() }
            .zIndex(if (arrastrando) 1f else 0f)
            .graphicsLayer {
                translationY = offset
                val escala = 1f + 0.02f * realce
                scaleX = escala
                scaleY = escala
            }
            .shadow(elevation = 6.dp * realce, shape = forma)
            .background(
                color = lerp(Color.Transparent, MaterialTheme.colorScheme.surfaceContainerHighest, realce),
                shape = forma,
            )
            .border(
                width = 2.dp,
                color = lerp(Color.Transparent, MaterialTheme.colorScheme.primary, realce),
                shape = forma,
            )
            .pointerInput(account.id) {
                detectDragGestures(
                    onDragStart = {
                        asentando?.cancel()
                        arrastrando = true
                        haptica.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        if (altura <= 0f) return@detectDragGestures
                        val mitad = altura / 2f
                        var nuevo = offset + drag.y
                        while (nuevo > mitad) {
                            // En el borde la fila no se mueve de puesto: se frena, no se escapa.
                            if (!onMove(1)) {
                                nuevo = mitad
                                break
                            }
                            nuevo -= altura
                        }
                        while (nuevo < -mitad) {
                            if (!onMove(-1)) {
                                nuevo = -mitad
                                break
                            }
                            nuevo += altura
                        }
                        offset = nuevo
                    },
                    onDragEnd = {
                        arrastrando = false
                        asentando = alcance.launch {
                            animate(
                                initialValue = offset,
                                targetValue = 0f,
                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            ) { valor, _ -> offset = valor }
                        }
                    },
                    onDragCancel = {
                        arrastrando = false
                        asentando = alcance.launch {
                            animate(
                                initialValue = offset,
                                targetValue = 0f,
                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            ) { valor, _ -> offset = valor }
                        }
                    },
                )
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "≡",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        BankLogo(
            institution = account.institution,
            colorHex = account.colorHex,
            size = 34,
        )
        Text(
            text = account.name,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDelete) {
            Text(
                text = "×",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/**
 * Intercambia una cuenta con el vecino que se ve **arriba o abajo** en su mismo grupo (cuentas con
 * cuentas, tarjetas con tarjetas). En el orden guardado las dos familias pueden estar mezcladas, así
 * que no sirve mirar el índice siguiente: se busca el vecino dentro del grupo y se intercambian las
 * posiciones, de modo que el resto no se mueve.
 *
 * El grupo es el que se ve en pantalla, no el tipo exacto: una cuenta vista (MercadoPago) se lista
 * junto a las corrientes, así que también se mueve entre ellas.
 */
internal fun List<AccountEntity>.moved(id: Long, delta: Int): List<AccountEntity> {
    val index = indexOfFirst { it.id == id }
    if (index < 0) return this
    val esTarjeta = get(index).kind == AccountKind.CREDIT
    val group = filter { (it.kind == AccountKind.CREDIT) == esTarjeta }.map { it.id }
    val target = group.indexOf(id) + delta
    if (target !in group.indices) return this
    val other = indexOfFirst { it.id == group[target] }
    if (other < 0) return this
    val swapped = toMutableList()
    val mine = swapped[index]
    swapped[index] = swapped[other]
    swapped[other] = mine
    return swapped
}

