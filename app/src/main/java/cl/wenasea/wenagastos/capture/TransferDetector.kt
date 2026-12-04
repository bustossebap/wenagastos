package cl.wenasea.wenagastos.capture

import cl.wenasea.wenagastos.domain.TextNorm

/**
 * Reconoce los traspasos entre cuentas propias ("Transferencia desde/hacia tu cuenta").
 *
 * No basta con la palabra "transferencia" ni con "tu cuenta": un "Transferiste $50.000 a
 * MARIA SOTO desde tu cuenta corriente" es plata que se fue de verdad y cuenta como gasto,
 * y un "Recibiste una transferencia de JUAN PEREZ en tu cuenta" es un ingreso.
 *
 * La pata que **sale** se puede decidir con el texto: si nombra la cuenta propia y no tiene
 * destinatario, esa plata cambió de bolsillo. La pata que **entra** no: Santander escribe
 * «se realizó una Transferencia hacia tu cuenta 000093987888 por $ 7.040» igual cuando la manda
 * un tercero que cuando viene de otra cuenta del mismo dueño (aviso real del 04-12-2026). Por eso
 * ahí solo se marca el candidato y la decisión queda para cuando aparezca la otra mitad.
 */
object TransferDetector {

    private val TRANSFER = Regex(
        """\b(transferencia|transferiste|transferi|transferir|transfiere|transfirio|""" +
            """traspaso|traspasaste|traspasar)\b""",
        RegexOption.IGNORE_CASE,
    )

    /** "hacia tu cuenta", "desde tus cuentas", "entre mis cuentas": la plata se mueve en casa. */
    private val OWN_ACCOUNT = Regex(
        """\b(?:hacia|desde|entre)\s+(?:tu|tus|mis)\s+cuentas?\b""",
        RegexOption.IGNORE_CASE,
    )

    /** La cuenta propia como destino: la plata entró. */
    private val INTO_OWN = Regex(
        """\b(?:hacia|a)\s+(?:tu|tus|mis)\s+cuentas?\b""",
        RegexOption.IGNORE_CASE,
    )

    /** La cuenta propia como origen: la plata salió, aunque sea hacia otra cuenta tuya. */
    private val FROM_OWN = Regex(
        """\bdesde\s+(?:tu|tus|mis)\s+cuentas?\b""",
        RegexOption.IGNORE_CASE,
    )

    fun isOwnAccountTransfer(text: String): Boolean {
        val plain = TextNorm.plain(text)
        return TRANSFER.containsMatchIn(plain) && OWN_ACCOUNT.containsMatchIn(plain)
    }

    /**
     * «Hacia tu cuenta» sin «desde tu cuenta»: entró plata a una cuenta propia y el aviso no dice
     * de dónde. No alcanza para decir traspaso —un tercero que transfiere usa la misma frase—,
     * así que solo señala el candidato: quien llama lo anota como ingreso y espera la otra pata.
     */
    fun pointsIntoOwnAccount(text: String): Boolean {
        val plain = TextNorm.plain(text)
        return TRANSFER.containsMatchIn(plain) &&
            INTO_OWN.containsMatchIn(plain) &&
            !FROM_OWN.containsMatchIn(plain)
    }
}
