package cl.wenasea.wenagastos.ui.settings

import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.domain.accountNumber
import cl.wenasea.wenagastos.domain.cardNumbers
import cl.wenasea.wenagastos.ui.common.BankLogo
import cl.wenasea.wenagastos.ui.common.LocalContainer
import cl.wenasea.wenagastos.ui.common.SectionHeader
import cl.wenasea.wenagastos.ui.common.VmFactories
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
    // La tecla menos abre la lista de cuentas: elegir una la archiva o la borra, según tenga
    // movimientos (lo decide el repositorio).
    var askRemoveAccount by remember { mutableStateOf(false) }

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Cuentas (${state.accounts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { askRemoveAccount = true },
                            enabled = state.accounts.isNotEmpty(),
                        ) {
                            Text("−", style = MaterialTheme.typography.headlineSmall)
                        }
                        TextButton(onClick = { editTarget = AccountEditTarget(account = null) }) {
                            Text("+", style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                    Text(
                        text = "Ojo: si usas tarjeta de débito incluye esos datos en la cuenta " +
                            "bancaria correspondiente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    val bankAccounts = state.accounts.filter { it.kind != AccountKind.CREDIT }
                    val creditCards = state.accounts.filter { it.kind == AccountKind.CREDIT }
                    if (bankAccounts.isNotEmpty()) {
                        GroupLabel(text = "Cuentas Bancarias")
                    }
                    bankAccounts.forEach { account ->
                        AccountRow(
                            account = account,
                            movements = state.movementCount(account),
                            onClick = { editTarget = AccountEditTarget(account) },
                        )
                    }
                    if (creditCards.isNotEmpty()) {
                        GroupLabel(text = "Tarjetas de Crédito")
                    }
                    creditCards.forEach { account ->
                        AccountRow(
                            account = account,
                            movements = state.movementCount(account),
                            onClick = { editTarget = AccountEditTarget(account) },
                        )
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

    if (askRemoveAccount) {
        AlertDialog(
            onDismissRequest = { askRemoveAccount = false },
            title = { Text("¿Qué cuenta quieres eliminar?") },
            text = {
                Column {
                    state.accounts.forEach { account ->
                        TextButton(
                            onClick = {
                                askRemoveAccount = false
                                viewModel.removeAccount(account)
                            },
                        ) {
                            Text(account.name)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { askRemoveAccount = false }) { Text("Cancelar") }
            },
        )
    }

    editTarget?.let { target ->
        val editing = target.account
        AccountEditDialog(
            account = editing,
            movementCount = editing?.let(state::movementCount) ?: 0,
            mergeCandidates = editing?.let { account -> mergeCandidates(state.accounts, account) }
                .orEmpty(),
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
            onMerge = { candidate ->
                editing?.let { viewModel.previewMerge(it, candidate) }
            },
            onSetActive = { active ->
                editing?.let { viewModel.setActive(it, active) }
            },
            onDelete = { editing?.let(viewModel::removeAccount) },
        )
    }

    // Unir dos cuentas mueve historia y borra traspasos internos: se confirma con el resumen.
    state.mergePlan?.let { plan ->
        AlertDialog(
            onDismissRequest = viewModel::cancelMerge,
            title = { Text("Unir cuentas") },
            text = { Text(plan.describe()) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmMerge) { Text("Unir") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelMerge) { Text("Cancelar") }
            },
        )
    }
}

/**
 * Con quién se puede unir [account]: misma institución y misma familia de saldo. Una tarjeta de
 * crédito se debe aparte, así que no se mezcla con una cuenta corriente ni con una de débito.
 */
private fun mergeCandidates(
    accounts: List<AccountEntity>,
    account: AccountEntity,
): List<AccountEntity> = accounts.filter { candidate ->
    candidate.id != account.id &&
        candidate.isActive &&
        candidate.institution == account.institution &&
        (candidate.kind == AccountKind.CREDIT) == (account.kind == AccountKind.CREDIT)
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

