package cl.wenasea.wenagastos.ui.settings

import cl.wenasea.wenagastos.data.repo.MergePlan
import cl.wenasea.wenagastos.data.repo.StatementReport
import cl.wenasea.wenagastos.data.repo.UndoReport
import cl.wenasea.wenagastos.domain.Money
import cl.wenasea.wenagastos.domain.parseNumbers

/** Lo que se muestra al terminar una importación, en el mismo tono que el resto de la app. */
internal fun StatementReport.describe(): String = buildString {
    when {
        added == 0 && repeated == 0 -> append("No encontré movimientos en esta cartola.")
        added == 0 -> append("Nada nuevo: los movimientos ya estaban anotados.")
        added == 1 -> append("Anoté 1 movimiento.")
        else -> append("Anoté $added movimientos.")
    }
    if (added > 0 && repeated > 0) {
        append(" ")
        append(if (repeated == 1) "Uno ya estaba anotado." else "$repeated ya estaban anotados.")
    }
    if (completed > 0) {
        append(" Completé el comercio de ")
        append(if (completed == 1) "1 que estaba a medias." else "$completed que estaban a medias.")
    }
    if (pending > 0) {
        append(" ")
        append(if (pending == 1) "1 quedó por revisar." else "$pending quedaron por revisar.")
    }
    if (payments > 0) {
        append(" ")
        append(
            if (payments == 1) {
                "El pago de la tarjeta quedó como traspaso, no como ingreso."
            } else {
                "Los $payments pagos de la tarjeta quedaron como traspaso, no como ingreso."
            },
        )
    }
    if (transfers > 0) {
        append(" ")
        append(
            if (transfers == 1) {
                "1 movimiento era un traspaso entre tus cuentas: no suma en gastos ni en ingresos."
            } else {
                "$transfers movimientos eran traspasos entre tus cuentas: " +
                    "no suman en gastos ni en ingresos."
            },
        )
    }
    if (linked > 0) {
        append(" ")
        append(
            if (linked == 1) {
                "Enlacé el traspaso con su otra pata."
            } else {
                "Enlacé $linked traspasos con su otra pata."
            },
        )
    }
    if (skipped > 0) {
        append(" Salteé ")
        append(if (skipped == 1) "1 fila" else "$skipped filas")
        append(" que no eran movimientos.")
    }
    append(" ")
    if (balanceFromSummary && balance != null) {
        // Una tarjeta no informa saldo: la deuda la dice el resumen del banco, y es la que
        // deja el corte.
        append("El banco dice que la tarjeta debe ${Money.format(-balance)}. ")
        append(
            if (snapshotSaved) {
                "Quedó como cierre de la cuenta."
            } else {
                "Ese cierre no es más nuevo que el que ya tenía."
            },
        )
    } else {
        append(
            when {
                balance == null -> "El documento no traía saldo."
                snapshotSaved -> "El saldo que informa quedó como cierre de la cuenta."
                else -> "El saldo que informa no es más nuevo que el cierre que ya tenía la cuenta."
            },
        )
    }
    if (ignoredSummary != null) {
        append(" El resumen dice que se deben ${Money.format(ignoredSummary)}")
        append(", pero esta cuenta no es una tarjeta: no lo anoté como su saldo.")
    }
    if (learnedLimit != null) {
        append(" El cupo de la tarjeta quedó en ${Money.format(learnedLimit)}")
        if (limitBefore != null) append(", antes ${Money.format(limitBefore)}")
        append(": lo dice el banco.")
    }
    if (learnedStatementDay != null) {
        append(" Anoté que la facturación corta el día $learnedStatementDay")
        if (statementDayBefore != null) append(" (antes decía el $statementDayBefore)")
        append(".")
    }
    if (learnedPaymentDay != null) {
        append(" La factura vence el día $learnedPaymentDay")
        if (paymentDayBefore != null) append(" (antes decía el $paymentDayBefore)")
        append(".")
    }
}

/** Lo que quedó al deshacer una importación, para el aviso de Ajustes. */
internal fun UndoReport.describe(): String = buildString {
    when {
        removed == 0 -> append("No borré ningún movimiento.")
        removed == 1 -> append("Borré 1 movimiento de la última importación.")
        else -> append("Borré $removed movimientos de la última importación.")
    }
    if (kept > 0) {
        append(" ")
        append(if (kept == 1) "Dejé 1 que revisaste" else "Dejé $kept que revisaste")
        append(": eso ya no es lo que decía el archivo.")
    }
    append(if (balanceForgotten) " También olvidé el saldo de cierre que traía." else "")
}

/** Lo que quedó al borrar un documento importado, para el aviso de Ajustes. */
internal fun UndoReport.describeDocument(): String = buildString {
    when {
        removed == 0 -> append("No borré ningún movimiento.")
        removed == 1 -> append("Borré 1 movimiento del documento.")
        else -> append("Borré $removed movimientos del documento.")
    }
    if (kept > 0) {
        append(" ")
        append(if (kept == 1) "Dejé 1 que revisaste" else "Dejé $kept que revisaste")
        append(": eso ya no es lo que decía el archivo.")
    }
    append(if (balanceForgotten) " También olvidé el saldo de cierre que traía." else "")
}

/** El resumen que la fusión muestra antes de tocar nada. */
internal fun MergePlan.describe(): String = buildString {
    append("«${merge.name}» pasa a ser parte de «${keep.name}». ")
    if (movements > 0) {
        append("Se mueven ")
        append(if (movements == 1) "1 movimiento" else "$movements movimientos")
        append(" a la cuenta que se queda. ")
    } else {
        append("No tiene movimientos que mover. ")
    }
    if (transfers > 0) {
        append("Se borran ")
        append(if (transfers == 1) "1 traspaso interno" else "$transfers traspasos internos")
        append(" entre las dos, que al unirlas dejan de tener sentido. ")
    }
    if (parseNumbers(merge.cardLast4).isNotEmpty()) {
        append("Sus números de tarjeta pasan a la cuenta que se queda. ")
    }
    append("«${merge.name}» desaparece.")
}
