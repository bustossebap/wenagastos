package cl.wenasea.wenagastos.capture

import cl.wenasea.wenagastos.data.local.entity.Direction

/** Lo que [ParseSupport.amountOrReject] encontró: el monto o el motivo del rechazo. */
internal sealed interface AmountResult {
    data class Found(val amount: Long) : AmountResult

    data class Rejected(val reason: String) : AmountResult
}

/**
 * La política de aceptación que comparten las dos fuentes de captura (notificación y correo).
 *
 * Solo se comparte lo genérico —descartar avisos que no son movimientos, buscar el monto,
 * decidir el sentido por defecto y reconocer un traspaso entre cuentas propias—. Las listas de
 * ruido, la frase de movimiento obligatoria y el comercio de respaldo siguen en cada parser:
 * no son la misma regla y unificarlas cambiaría capturas que hoy funcionan.
 */
internal object ParseSupport {

    /** Motivo de rechazo si [normalized] cae en alguna de las [noise] del parser, o `null`. */
    fun rejectNoise(normalized: String, noise: List<Regex>, reason: String): String? =
        if (noise.any { it.containsMatchIn(normalized) }) reason else null

    /**
     * El primer monto confiable de [texts], en orden. Si no hay, el motivo distingue un aviso que
     * solo trae saldo o cupo de uno que no trae ningún monto en pesos. El último texto es el
     * cuerpo completo, que es el que decide ese motivo.
     */
    fun amountOrReject(texts: List<String>): AmountResult {
        for (text in texts) {
            AmountExtractor.find(text)?.let { return AmountResult.Found(it) }
        }
        val body = texts.lastOrNull().orEmpty()
        return AmountResult.Rejected(
            if (AmountExtractor.looksLikeBalanceOnly(body)) {
                "Es un saldo, no un movimiento"
            } else {
                "No encontré un monto en pesos"
            },
        )
    }

    /** Sentido por el cuerpo y, si no dice nada, por el texto completo; débito por defecto. */
    fun directionOrDebit(body: String, text: String): Direction =
        DirectionDetector.detect(body.ifBlank { text })
            ?: DirectionDetector.detect(text)
            ?: Direction.DEBIT

    /**
     * Traspaso entre cuentas propias: la plata no se gastó, solo cambió de bolsillo. Solo aplica
     * cuando el aviso no nombra un destinatario; si lo nombra, la plata se fue de verdad.
     *
     * Y solo se decide con la pata que **sale**: la que entra viene con la misma frase tanto si es
     * un traspaso como si la mandó un tercero (ver [isIncomingOwnTransfer]).
     */
    fun isOwnTransfer(text: String, hasTarget: Boolean, direction: Direction): Boolean {
        if (hasTarget || direction == Direction.CREDIT) return false
        return TransferDetector.isOwnAccountTransfer(text)
    }

    /**
     * La pata que entra de un posible traspaso: «hacia tu cuenta» sin remitente ni destinatario.
     *
     * Se anota como **ingreso** —no se puede saber si la mandó un tercero— y
     * `CaptureEngine` la convierte en traspaso solo cuando aparece la pata que sale del mismo monto
     * en otra cuenta, cerca en el tiempo. Sin pareja se queda como ingreso, que es lo que pasó con
     * las transferencias de $6.600 y $7.040 del 03 y 04-12-2026.
     */
    fun isIncomingOwnTransfer(text: String, hasTarget: Boolean, direction: Direction): Boolean =
        !hasTarget && direction == Direction.CREDIT && TransferDetector.pointsIntoOwnAccount(text)
}
