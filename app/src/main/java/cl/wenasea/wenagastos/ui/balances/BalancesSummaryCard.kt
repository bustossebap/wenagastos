package cl.wenasea.wenagastos.ui.balances

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.wenasea.wenagastos.domain.AccountBalance
import cl.wenasea.wenagastos.domain.CreditUsage
import cl.wenasea.wenagastos.domain.Money
import cl.wenasea.wenagastos.ui.common.BankLogo
import cl.wenasea.wenagastos.ui.common.BreakdownFigures
import cl.wenasea.wenagastos.ui.common.LedgerRule
import cl.wenasea.wenagastos.ui.common.LocalContainer
import cl.wenasea.wenagastos.ui.common.SectionHeader
import cl.wenasea.wenagastos.ui.common.VmFactories

/**
 * Tarjeta de saldos del inicio, en dos bloques que no se mezclan.
 *
 * Arriba, **la plata** bajo el título «Cuentas Bancarias»: una fila por cuenta de efectivo (cta. cte.,
 * vista/ahorro, efectivo) y su suma. Abajo, **lo que se debe**: una fila por tarjeta de crédito
 * con el cupo disponible en negro y la deuda en rojo —deuda y disponible son la misma resta al
 * revés, y se muestran separados porque el disponible es lo que se puede gastar y la deuda lo que
 * ya se gastó—, más el cupo total arriba del bloque. La deuda de una tarjeta no se resta del
 * efectivo: no es plata que se haya ido de la cuenta, es una compra que se paga después.
 *
 * Los dos bloques abren su pantalla: el título de cada uno lleva a `onOpen` (Saldos) y a
 * `onOpenCards` (el detalle de cada tarjeta).
 *
 * Sin ningún saldo escrito igual se muestra: es la única puerta para empezar a anotarlos.
 */
@Composable
fun BalancesSummaryCard(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenCards: () -> Unit = onOpen,
) {
    val container = LocalContainer.current
    val viewModel: BalancesViewModel = viewModel(factory = VmFactories.balances(container))
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Sin cuentas no hay nada que decir: la tarjeta aparecería vacía en Ajustes recién instalado.
    if (state.loaded && state.accountCount == 0) return

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            // «Saldos» como título de la tarjeta se fue: el bloque de arriba es la plata que hay y
            // se llama por su nombre. «Efectivo» se fue también: esa plata vive en las cuentas
            // bancarias, y nombrarla así hacía pensar en billetes. El detalle sigue detrás de
            // «Ver cuentas».
            SectionHeader(
                title = "Cuentas Bancarias",
                actionLabel = "Ver cuentas",
                onAction = onOpen,
            )

            if (state.hasBalances) {
                // Sin etiqueta: el título ya dice «Cuentas Bancarias». Alineado a la derecha para
                // caer sobre la columna de los saldos de abajo.
                Text(
                    text = Money.format(state.total),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                )
                // Fixed / Variable / Savings breakdown
                BreakdownFigures(
                    fixed = state.totalFixed,
                    variable = state.totalVariable,
                    savings = state.totalSavings,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
            } else {
                Text(
                    text = "Todavía no sabes cuánto tienes. En el detalle puedes escribir el " +
                        "saldo que muestra el banco: desde ahí se mueve solo con cada movimiento.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            state.cash.forEach { row ->
                AccountBalanceLine(row = row)
            }

            val unknown = state.unknownCount
            if (state.hasBalances && unknown > 0) {
                Text(
                    text = if (unknown == 1) {
                        "1 cuenta sin saldo no suma."
                    } else {
                        "$unknown cuentas sin saldo no suman."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            if (state.hasCards) {
                LedgerRule(modifier = Modifier.padding(top = 14.dp))
                SectionHeader(
                    title = "Tarjetas de crédito",
                    actionLabel = "Ver tarjetas",
                    onAction = onOpenCards,
                    modifier = Modifier.padding(top = 10.dp),
                )
                // El cupo total sigue arriba del bloque, en el azul del acento: es cupo, no deuda.
                Text(
                    text = creditLabel(state),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.creditKnown == 0) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.padding(top = 2.dp),
                )
                state.cards.forEach { row ->
                    CardBalanceLine(row = row, usage = state.credit[row.account.id])
                }
                if (state.creditKnown < state.cards.size) {
                    Text(
                        text = "El cupo disponible suma solo las tarjetas con cupo y deuda anotados.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

/** «Cupo $2.126.964», o el aviso de que todavía no se sabe. */
private fun creditLabel(state: BalancesUiState): String = if (state.creditKnown == 0) {
    "Cupo sin anotar"
} else {
    "Cupo ${Money.format(state.creditAvailable)}"
}

/**
 * Una cuenta de efectivo: logo del banco, nombre y saldo. La cuenta archivada ya no llega hasta
 * acá —el cálculo la filtra— y la que nunca tuvo corte dice «Sin saldo» en gris: un `$0` sería
 * mentira.
 */
@Composable
private fun AccountBalanceLine(row: AccountBalance) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BankLogo(
            institution = row.account.institution,
            colorHex = row.account.colorHex,
            size = 22,
        )
        Text(
            text = row.account.name,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = row.balance?.let(Money::format) ?: "Sin saldo",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = when {
                row.balance == null -> MaterialTheme.colorScheme.onSurfaceVariant
                row.balance!! < 0 -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

/**
 * Una tarjeta de crédito con los dos números de la misma resta al revés: a la derecha y en negro,
 * el **disponible** —lo que todavía se puede gastar—; debajo, en rojo, la **deuda**. Antes estaban
 * al revés (la deuda ocupaba la cifra grande y el disponible iba de subtítulo) y se leían como si
 * debiera más de lo que queda. Sin deuda escrita no se inventa un cupo completo: se dice qué falta.
 */
@Composable
private fun CardBalanceLine(row: AccountBalance, usage: CreditUsage?) {
    // La deuda sale de `Credit.usage`, no de `row.balance`: un saldo a favor (positivo) no es
    // deuda, y así esta fila dice lo mismo que el detalle de la tarjeta.
    val debt = usage?.debt
    val available = usage?.available
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BankLogo(
            institution = row.account.institution,
            colorHex = row.account.colorHex,
            size = 22,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.account.name,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    debt == null -> "Sin deuda anotada"
                    available == null -> "Deuda ${Money.format(debt)} · cupo sin configurar"
                    else -> "Deuda ${Money.format(debt)}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (debt == null) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.error
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = available?.let(Money::format) ?: "—",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = when {
                available == null -> MaterialTheme.colorScheme.onSurfaceVariant
                available < 0 -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

