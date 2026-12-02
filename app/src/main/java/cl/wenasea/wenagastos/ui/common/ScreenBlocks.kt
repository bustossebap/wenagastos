package cl.wenasea.wenagastos.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.wenasea.wenagastos.domain.CreditCycle
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.domain.Money

/**
 * La cabecera de una subpantalla: la vuelta, el título y la explicación de qué se está mirando.
 *
 * Las cuatro pantallas que cuelgan de Inicio o de Ajustes repetían la misma estructura; con
 * [actionLabel] la de captura conserva su «Limpiar» a la derecha de la vuelta.
 */
@Composable
fun SubscreenHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backLabel: String = "‹ Inicio",
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onBack,
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                Text(backLabel, fontSize = 14.sp)
            }
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onAction) {
                    Text(actionLabel, fontSize = 13.sp)
                }
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * «Trabajando…» y el aviso del último trabajo de archivo.
 *
 * Las dos tarjetas de Ajustes muestran el aviso de un flujo distinto —Datos y Documentos—, así
 * que cada una decide cuándo mostrarlo; el bloque de texto es el mismo.
 */
@Composable
fun TaskNotice(
    busy: Boolean,
    notice: String?,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    if (busy) {
        Text(
            text = "Trabajando…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(top = 8.dp),
        )
    }
    notice?.let { message ->
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.primary
            },
            modifier = modifier.padding(top = 8.dp),
        )
    }
}

/** Las tres cifras del desglose —fijos, variables, ahorros— con su etiqueta. */
@Composable
fun BreakdownFigures(
    fixed: Long,
    variable: Long,
    savings: Long,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = MaterialTheme.typography.bodySmall,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BreakdownFigure("Fijos", fixed, valueStyle, Modifier.weight(1f))
        BreakdownFigure("Variables", variable, valueStyle, Modifier.weight(1f))
        BreakdownFigure("Ahorros", savings, valueStyle, Modifier.weight(1f))
    }
}

@Composable
private fun BreakdownFigure(
    label: String,
    amount: Long,
    valueStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = Money.format(amount),
            style = valueStyle,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * El ciclo de una tarjeta y el vencimiento de su factura.
 *
 * [cycleColor] conserva el color que cada pantalla usa para la línea del ciclo; el vencimiento va
 * siempre en gris. [missingDueText] es el aviso cuando la cuenta no tiene día de pago, y
 * [dueSuffix] la puntuación que cada pantalla trae.
 */
@Composable
fun CreditCycleLines(
    cycle: CreditCycle,
    spent: Long,
    modifier: Modifier = Modifier,
    cycleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    missingDueText: String? = null,
    dueSuffix: String = "",
) {
    Column(modifier = modifier) {
        Text(
            text = "Ciclo ${Dates.shortDateLabel(Dates.toLocalDate(cycle.start))} → " +
                "${Dates.shortDateLabel(cycle.closing)}: ${Money.format(spent)} en compras",
            style = MaterialTheme.typography.labelSmall,
            color = cycleColor,
        )
        val due = cycle.due
        when {
            due != null -> Text(
                text = "El pago de esa factura vence el ${Dates.shortDateLabel(due)}$dueSuffix",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            missingDueText != null -> Text(
                text = missingDueText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
