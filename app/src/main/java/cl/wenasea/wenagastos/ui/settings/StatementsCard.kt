package cl.wenasea.wenagastos.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.data.repo.ImportedDocument
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.importexport.DocumentFiles
import cl.wenasea.wenagastos.ui.common.BankLogo
import cl.wenasea.wenagastos.ui.common.SectionHeader
import cl.wenasea.wenagastos.ui.common.TaskNotice
import cl.wenasea.wenagastos.ui.common.WenaButton
import cl.wenasea.wenagastos.ui.common.plural

/**
 * La tarjeta «Añadir historial financiero»: lo que emite el banco, leído de una vez.
 *
 * Vive aparte de «Datos» porque no es una copia de la base sino la entrada del historial: cada
 * archivo es de una cuenta, y hay que elegirla antes de abrir el selector. El aviso de la
 * importación se muestra acá y no en «Datos», por eso [SettingsUiState.noticeFromDocuments]: si
 * saliera en la otra tarjeta, quedaría lejos del botón que lo provocó.
 *
 * «Borrar documento» saca una importación entera —movimientos y cierre de saldo—, incluido lo que
 * se haya corregido sobre esas filas: es el botón para deshacer un archivo que entró mal.
 */
@Composable
internal fun StatementsCard(
    state: SettingsUiState,
    onImportStatement: (AccountEntity, Uri) -> Unit,
    onOpenDocuments: () -> Unit,
    onDeleteDocument: (ImportedDocument) -> Unit,
    modifier: Modifier = Modifier,
) {
    // El documento es de una cuenta, y hay que saberlo antes de abrir el archivo.
    var askStatementAccount by remember { mutableStateOf(false) }
    var statementTarget by remember { mutableStateOf<AccountEntity?>(null) }
    var askWhichDocument by remember { mutableStateOf(false) }
    var documentToDelete by remember { mutableStateOf<ImportedDocument?>(null) }

    // Los bancos no coinciden en el tipo que declaran: el selector abre con varios mime de texto.
    val statementLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val account = statementTarget
        statementTarget = null
        if (uri != null && account != null) onImportStatement(account, uri)
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            SectionHeader(title = "Añadir historial financiero")
            Text(
                text = "Aquí puedes añadir los documentos necesarios para complementar el " +
                    "historial de tus cuentas y tarjetas",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WenaButton(
                    text = "Importar documento",
                    onClick = { askStatementAccount = true },
                    enabled = !state.busy && state.accounts.any { it.isActive },
                    modifier = Modifier.fillMaxWidth(),
                )
                WenaButton(
                    text = "Borrar documento",
                    onClick = {
                        askWhichDocument = true
                        onOpenDocuments()
                    },
                    enabled = !state.busy,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    outlineColor = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // Borrar documento se lleva filas: se elige cuál y se pregunta antes.
            if (askWhichDocument) {
                AlertDialog(
                    onDismissRequest = { askWhichDocument = false },
                    title = { Text("¿Qué documento quieres borrar?") },
                    text = {
                        if (state.documents.isEmpty()) {
                            Text("No hay ningún documento importado todavía.")
                        } else {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                state.documents.forEach { document ->
                                    val account = state.accounts
                                        .firstOrNull { it.id == document.accountId }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                askWhichDocument = false
                                                documentToDelete = document
                                            }
                                            .padding(vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = account?.name ?: "Cuenta",
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                        Text(
                                            text = buildString {
                                                append(Dates.fullDateLabel(document.at))
                                                append(" · ")
                                                append(
                                                    plural(
                                                        document.movements,
                                                        "movimiento",
                                                        "movimientos",
                                                    ),
                                                )
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { askWhichDocument = false }) { Text("Cancelar") }
                    },
                )
            }

            documentToDelete?.let { document ->
                AlertDialog(
                    onDismissRequest = { documentToDelete = null },
                    title = { Text("¿Borrar este documento?") },
                    text = {
                        Text(
                            buildString {
                                append("Se ")
                                if (document.movements == 1) {
                                    append("borra 1 movimiento")
                                } else {
                                    append("borran ${document.movements} movimientos")
                                }
                                append(" de ese documento y el cierre de saldo que traía. ")
                                append("Se van también los que hayas corregido a mano: la ")
                                append("importación desaparece entera.")
                            },
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                documentToDelete = null
                                onDeleteDocument(document)
                            },
                        ) {
                            Text("Borrar", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { documentToDelete = null }) { Text("Cancelar") }
                    },
                )
            }
            if (state.noticeFromDocuments) {
                TaskNotice(
                    busy = state.busy,
                    notice = state.notice,
                    isError = state.noticeIsError,
                )
            }
        }
    }

    if (askStatementAccount) {
        AlertDialog(
            onDismissRequest = { askStatementAccount = false },
            title = { Text("¿De qué cuenta es el documento?") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "Elige la cuenta cuyos movimientos trae el archivo. Lo que ya llegó " +
                            "por aviso del banco no se anota dos veces.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.accounts.filter { it.isActive }.forEach { account ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    askStatementAccount = false
                                    statementTarget = account
                                    statementLauncher.launch(DocumentFiles.TEXT_MIMES)
                                }
                                .padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            BankLogo(
                                institution = account.institution,
                                colorHex = account.colorHex,
                                size = 28,
                            )
                            Column {
                                Text(text = account.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "${account.institution.label} · ${account.kind.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = documentHint(account.kind),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { askStatementAccount = false }) { Text("Cancelar") }
            },
        )
    }
}

/** Qué documento emite el banco para cada tipo de cuenta; el efectivo no emite ninguno. */
private fun documentHint(kind: AccountKind): String = when (kind) {
    AccountKind.CHECKING -> "Cartola o últimos movimientos"
    AccountKind.CREDIT -> "Estado de cuenta o últimos movimientos"
    AccountKind.DEBIT, AccountKind.SAVINGS -> "Últimos movimientos"
    AccountKind.CASH -> "Sin documentos: se anota a mano"
}

