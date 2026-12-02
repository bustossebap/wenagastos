package cl.wenasea.wenagastos.ui.balances

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.data.local.entity.SnapshotSource
import cl.wenasea.wenagastos.domain.AccountBalance
import cl.wenasea.wenagastos.domain.CreditUsage
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.domain.Money
import cl.wenasea.wenagastos.ui.common.BankLogo
import cl.wenasea.wenagastos.ui.common.CreditCycleLines
import cl.wenasea.wenagastos.ui.common.EmptyState
import cl.wenasea.wenagastos.ui.common.LedgerRule
import cl.wenasea.wenagastos.ui.common.LocalContainer
import cl.wenasea.wenagastos.ui.common.SubscreenHeader
import cl.wenasea.wenagastos.ui.common.VmFactories

/**
 * El detalle de cada tarjeta de crédito, detrás de «Ver tarjetas» en Inicio.
 *
 * Responde lo que la tarjeta del inicio no cabe a decir: cuánto se debe, cuánto queda de cupo, cómo
 * va el ciclo que corre —con su corte y su vencimiento— y qué dijo el último estado de cuenta.
 *
 * Los tres números siguen teniendo dueños distintos y no se mezclan: la **deuda** la dice el banco
 * en el corte, las **compras del ciclo** salen de los avisos (pueden faltar) y el **disponible** es
 * cupo menos deuda, así que puede quedar negativo y no se inventa un cero.
 */
@Composable
fun CreditCardsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onOpenMovements: (Long) -> Unit = {},
) {
    val container = LocalContainer.current
    val viewModel: BalancesViewModel = viewModel(factory = VmFactories.balances(container))
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<AccountBalance?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SubscreenHeader(
                title = "Tarjetas de crédito",
                subtitle = "La deuda la dice el banco en cada estado de cuenta; el disponible es el " +
                    "cupo que escribiste menos esa deuda, y las compras del ciclo salen de los " +
                    "movimientos que llegaron a la app.",
                onBack = onBack,
            )
        }

        if (state.hasCards) {
            item { CreditTotals(state = state) }
        }

        if (state.loaded && !state.hasCards) {
            item {
                EmptyState(
                    title = "Sin tarjetas de crédito",
                    hint = "Cuando agregues una cuenta de tarjeta en Ajustes → Cuentas, aparece acá " +
                        "con su cupo y sus fechas.",
                )
            }
        }

        items(state.cards, key = { it.account.id }) { row ->
            CreditCardDetail(
                row = row,
                usage = state.credit[row.account.id],
                spend = state.monthSpend[row.account.id] ?: 0L,
                onMovements = { onOpenMovements(row.account.id) },
                onEditBalance = { editing = row },
            )
        }
    }

    editing?.let { target ->
        BalanceDialog(
            target = target,
            onDismiss = { editing = null },
            onSave = { text ->
                val saved = viewModel.saveBalance(target.account.id, text, credit = true)
                if (saved) editing = null
                saved
            },
            onClear = {
                viewModel.clearBalance(target.account.id)
                editing = null
            },
        )
    }
}

/** Los totales de todas las tarjetas juntas: lo mismo que el bloque de Inicio, con el cupo total. */
@Composable
private fun CreditTotals(state: BalancesUiState) {
    val debt = state.cards.sumOf { state.credit[it.account.id]?.debt ?: 0L }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Deuda total",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = Money.format(debt),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Disponible",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (state.creditKnown == 0) {
                            "—"
                        } else {
                            Money.format(state.creditAvailable)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            state.creditKnown == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                            state.creditAvailable < 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
            Text(
                text = if (state.creditLimit == 0L) {
                    "Cupos sin anotar"
                } else {
                    "Cupo total ${Money.format(state.creditLimit)}"
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (state.creditLimit == 0L) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.padding(top = 8.dp),
            )
            if (state.creditKnown < state.cards.size) {
                Text(
                    text = "El disponible suma solo las tarjetas con cupo y deuda anotados.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/**
 * Una tarjeta: deuda en rojo y disponible en negro —la misma pareja que en Inicio, acá con el
 * nombre de cada uno—, el cupo, el ciclo que corre con su corte y su vencimiento, el último estado
 * de cuenta y las dos acciones que se hacen desde acá.
 */
@Composable
private fun CreditCardDetail(
    row: AccountBalance,
    usage: CreditUsage?,
    spend: Long,
    onMovements: () -> Unit,
    onEditBalance: () -> Unit,
) {
    val debt = usage?.debt
    val available = usage?.available
    val cycle = usage?.cycle
    val account = row.account
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BankLogo(
                    institution = account.institution,
                    colorHex = account.colorHex,
                    size = 30,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = account.institution.label + " · " + AccountKind.CREDIT.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Deuda",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = debt?.let(Money::format) ?: "Sin anotar",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (debt == null) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Disponible",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = available?.let(Money::format) ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            available == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            available < 0 -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }

            Text(
                text = account.creditLimit?.let { limit -> "Cupo ${Money.format(limit)}" }
                    ?: "Cupo sin anotar",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (account.creditLimit == null) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.padding(top = 8.dp),
            )


            LedgerRule(modifier = Modifier.padding(top = 12.dp))

            if (cycle == null) {
                Text(
                    text = "Sin día de corte no hay ciclo. Se aprende al importar el estado de " +
                        "cuenta o se escribe en la cuenta.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                CreditCycleLines(
                    cycle = cycle,
                    spent = usage?.spent ?: 0L,
                    modifier = Modifier.padding(top = 8.dp),
                    cycleColor = MaterialTheme.colorScheme.onSurface,
                    missingDueText = "Falta el día de pago: no se sabe cuándo vence la factura.",
                    dueSuffix = ".",
                )
            }

            // El último corte es lo único que dice la deuda de verdad: puede venir del estado de
            // cuenta que importó el banco o de un número escrito a mano.
            val statement = row.snapshot?.takeIf { it.source == SnapshotSource.CARTOLA }
            Text(
                text = when {
                    // La fecha y el archivo los dice la nota de abajo: acá va solo el número del
                    // corte y por qué no coincide con la deuda (el saldo del corte más lo posterior).
                    statement != null -> "El banco dice cupo utilizado " +
                        "${Money.format(if (statement.balance < 0) -statement.balance else statement.balance)}; " +
                        "la deuda de arriba es eso más lo que llegó después."
                    row.snapshot != null -> "La deuda es la que escribiste el " +
                        "${Dates.fullDateLabel(row.snapshot.asOf)}; todavía no hay estado de " +
                        "cuenta importado."
                    else -> "Sin deuda anotada: el disponible no se puede calcular."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            row.snapshot?.note?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = if (spend > 0) {
                    "Gastado este mes: ${Money.format(spend)}"
                } else {
                    "Sin gastos este mes"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )

            Row(modifier = Modifier.padding(top = 6.dp)) {
                TextButton(
                    onClick = onMovements,
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Text("Movimientos", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = onEditBalance,
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Text(
                        text = if (debt == null) "Anotar deuda" else "Cambiar la deuda",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

