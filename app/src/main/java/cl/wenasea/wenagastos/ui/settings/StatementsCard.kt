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
import androidx.compose.ui.unit.dp
import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.importexport.DocumentFiles
import cl.wenasea.wenagastos.ui.common.BankLogo
import cl.wenasea.wenagastos.ui.common.SectionHeader
import cl.wenasea.wenagastos.ui.common.TaskNotice

/**
 * La tarjeta "Documentos de cuenta": lo que emite el banco, leído de una vez.
 *
 * Vive aparte de "Datos" porque no es una copia de la base sino la entrada del historial: cada
 * archivo es de una cuenta, y hay que elegirla antes de abrir el selector. El aviso de la
 * importación se muestra acá y no en "Datos", por eso [SettingsUiState.noticeFromDocuments]: si
 * saliera en la otra tarjeta, quedaría lejos del botón que lo provocó.
 */
@Composable
internal fun StatementsCard(
    state: SettingsUiState,
    onImportStatement: (AccountEntity, Uri) -> Unit,
    onUndoImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // El documento es de una cuenta, y hay que saberlo antes de abrir el archivo.
    var askStatementAccount by remember { mutableStateOf(false) }
    var statementTarget by remember { mutableStateOf<AccountEntity?>(null) }
    var askUndo by remember { mutableStateOf(false) }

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
            SectionHeader(title = "Documentos de cuenta")
            Text(
                text = "Cada archivo es de una cuenta, y el banco le pone el nombre según lo que " +
                    "traiga: la cartola de la cuenta corriente y el estado de cuenta de la " +
                    "tarjeta vienen con el ciclo ya cerrado —el saldo del cierre o lo que se " +
                    "debe—; los últimos movimientos vienen con el ciclo que corre. Sirve CSV, PDF " +
                    "y la planilla de Excel del banco. Se cruza por día, monto y sentido: lo que " +
                    "ya está anotado no se duplica.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(modifier = Modifier.padding(top = 4.dp)) {
                TextButton(
                    onClick = { askStatementAccount = true },
                    enabled = !state.busy && state.accounts.any { it.isActive },
                ) {
                    Text("Importar documento")
                }
                TextButton(
                    onClick = { askUndo = true },
                    enabled = !state.busy,
                ) {
                    Text("Deshacer la última")
                }
            }
            // Deshacer borra filas: se pregunta antes, y el aviso de abajo cuenta qué pasó.
            if (askUndo) {
                AlertDialog(
                    onDismissRequest = { askUndo = false },
                    title = { Text("¿Deshacer la última importación?") },
                    text = {
                        Text(
                            "Se borran los movimientos que anotó la última importación y el cierre " +
                                "de saldo que traía. Lo que llegó por aviso del banco, y lo que " +
                                "revisaste o corregiste después, no se toca.",
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                askUndo = false
                                onUndoImport()
                            },
                        ) {
                            Text("Deshacer", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { askUndo = false }) { Text("Cancelar") }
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

