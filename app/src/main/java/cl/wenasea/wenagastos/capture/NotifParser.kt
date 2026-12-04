package cl.wenasea.wenagastos.capture

import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.domain.TextNorm

/** Resultado de leer una notificación bancaria. */
data class ParsedNotification(
    val amount: Long,
    val merchant: String,
    /** `false` si el comercio se inventó a partir del título: el movimiento queda "Por revisar". */
    val merchantFound: Boolean,
    val direction: Direction,
    val last4: String?,
    val cardIsCredit: Boolean,
    val source: BankSource,
    val occurredAt: Long,
    val rawText: String,
    /** Traspaso entre cuentas propias: la plata no se gastó, solo cambió de cuenta. */
    val isTransfer: Boolean = false,
    /**
     * Plata que entró a una cuenta propia sin decir de dónde («se realizó una Transferencia hacia
     * tu cuenta …»). Se anota como ingreso porque puede ser de un tercero; pasa a traspaso solo si
     * aparece la pata que sale, del mismo monto, en otra cuenta.
     */
    val incomingTransfer: Boolean = false,
    /**
     * El aviso viene del banco de la contraparte (MACH avisando a una cuenta Falabella): nombra
     * la cuenta propia que recibió la plata, pero no es la cuenta del usuario en ese banco. Solo
     * sirve para completar un movimiento ya anotado; nunca crea uno con esa cuenta.
     */
    val isCounterpart: Boolean = false,
) {
    /** Confianza suficiente para registrar el movimiento como confirmado. */
    val isConfident: Boolean get() = amount > 0 && (merchantFound || isTransfer)
}

sealed interface ParseResult {
    data class Parsed(val notification: ParsedNotification) : ParseResult

    data class Rejected(val reason: String) : ParseResult
}

/**
 * Traduce una notificación a un movimiento.
 *
 * Rechaza solo dos casos: avisos que no son movimientos (claves, promociones, versiones)
 * y textos donde no hay ningún monto en pesos. Si falta el comercio igual se registra,
 * pero marcado como "Por revisar" para que lo completes a mano.
 */
object NotifParser {

    private val NOISE = listOf(
        Regex(
            """(codigo|clave|otp|token|pin)\s*(de|:)?\s*(verificacion|seguridad|acceso|dinamico)""",
            RegexOption.IGNORE_CASE,
        ),
        Regex("""(inicia|iniciar)\s+sesion""", RegexOption.IGNORE_CASE),
        Regex("""bienvenid[oa]""", RegexOption.IGNORE_CASE),
        Regex("""(actualizamos|nueva\s+version|mantencion|mantenimiento)""", RegexOption.IGNORE_CASE),
        Regex("""(agregaste|agregamos|bloqueaste|desbloqueaste)\s+tu\s+tarjeta""", RegexOption.IGNORE_CASE),
        Regex("""(promocion|beneficio|descuento\s+exclusivo|sorteo)""", RegexOption.IGNORE_CASE),
        // Promociones que igual traen un monto y ninguna de las palabras de arriba: «$3.000 de
        // regalo. Compra en Mercado Libre y obtén $3.000 de regalo pagando con Mercado Crédito»
        // (MercadoPago, 24-11-2026) entraba como gasto de $3.000. Se busca «de regalo» y no
        // «regalo» a secas: una compra en una tienda que se llame «Regalos» es un gasto real.
        Regex("""\bde\s+regalo\b""", RegexOption.IGNORE_CASE),
        // Promo de Black Friday de MercadoPago (30-11-2026): «Point Smart 2 a $39.900 con
        // 60% OFF. Compra tu máquina aquí» traía monto y se anotaba como gasto.
        Regex(Regex.escape("Point Smart 2 a $39.900 con 60% OFF"), RegexOption.IGNORE_CASE),
        Regex("""\b(obten|obtene|obtienes)\s+\$""", RegexOption.IGNORE_CASE),
        Regex("""\bganaste\b""", RegexOption.IGNORE_CASE),
        Regex("""\bcupon\b""", RegexOption.IGNORE_CASE),
        // Promociones con monto que no usan ninguna de las palabras de arriba. Santander manda
        // cosas como «¡Gana $4.000 de vuelta en tus compras!» y el monto se anotaba como gasto.
        // Se buscan frases que no aparecen en un aviso de movimiento: un cargo no dice «de
        // vuelta», «cashback» ni «reintegro», y «gana» no es un verbo de una transacción.
        Regex("""\b(de\s+vuelta|cashback|reintegro)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(gana|ganan|ganemos)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(inscribete|inscríbete|suscribete)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bvalido\s+hasta\b""", RegexOption.IGNORE_CASE),
        Regex("""\btope\s+(de|por)\s+(reintegro|descuento|cashback)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(tu\s+clave|clave\s+de\s+acceso)\b""", RegexOption.IGNORE_CASE),
    )

    fun parse(raw: RawNotification, source: BankSource): ParseResult {
        val text = raw.fullText
        if (text.isBlank()) return ParseResult.Rejected("Notificación sin texto")

        // Los avisos que no son movimientos se comparan sin tildes ni mayúsculas.
        val normalized = TextNorm.plain(text)
        ParseSupport.rejectNoise(normalized, NOISE, "Aviso no transaccional")
            ?.let { return ParseResult.Rejected(it) }

        val amount = when (val result = ParseSupport.amountOrReject(listOf(text))) {
            is AmountResult.Found -> result.amount
            is AmountResult.Rejected -> return ParseResult.Rejected(result.reason)
        }

        // El sentido sale del cuerpo: el título suele ser el nombre del banco
        // ("Mercado Pago" haría parecer gasto un cobro recibido).
        val body = listOf(raw.text, raw.bigText, raw.textLines)
            .filterNotNull()
            .joinToString(" ")
            .trim()
        val direction = ParseSupport.directionOrDebit(body, text)

        // Traspaso entre cuentas propias: sin destinatario, "tu cuenta" es el otro extremo. La pata
        // que entra no se decide acá: el banco usa la misma frase si la manda un tercero.
        val extracted = MerchantExtractor.find(text)
        val isTransfer = ParseSupport.isOwnTransfer(text, extracted != null, direction)
        val incomingTransfer = ParseSupport.isIncomingOwnTransfer(text, extracted != null, direction)

        val fallback = fallbackMerchant(raw, source)
        val merchant = when {
            // Un traspaso entre cuentas propias no tiene comercio: se etiqueta por lo que es.
            isTransfer -> TRANSFER_MERCHANT
            extracted != null -> extracted
            incomingTransfer -> INCOMING_MERCHANT
            else -> fallback.name
        }

        return ParseResult.Parsed(
            ParsedNotification(
                amount = amount,
                merchant = merchant,
                merchantFound = extracted != null || fallback.isMerchant || incomingTransfer,
                direction = direction,
                last4 = CardDetector.last4(text),
                cardIsCredit = CardDetector.isCredit(text),
                source = source,
                occurredAt = raw.postedAt,
                rawText = text,
                isTransfer = isTransfer,
                incomingTransfer = incomingTransfer,
            ),
        )
    }

    private data class Fallback(val name: String, val isMerchant: Boolean)

    /**
     * Cuando el texto no dice el comercio se usa el título, pero solo si no es el nombre
     * de la app (Google Wallet manda el comercio en el título; el banco manda "Santander").
     */
    private fun fallbackMerchant(raw: RawNotification, source: BankSource): Fallback {
        val candidate = raw.title.trim()
        // "Recibiste $12.000": el título solo repite el monto, así que no hay comercio que leer.
        if (RECEIPT_TITLE.matches(TextNorm.plain(candidate))) {
            return Fallback(INCOMING_MERCHANT, isMerchant = false)
        }
        val looksLikeName = candidate.length in 2..40 && candidate.any { it.isLetter() }
        val isAppName = TextNorm.plain(candidate) in APP_NAMES || candidate == source.label

        return when {
            looksLikeName && !isAppName -> Fallback(candidate, isMerchant = true)
            else -> Fallback("Movimiento ${source.label}", isMerchant = false)
        }
    }

    /** Título que solo dice cuánto entró ("Recibiste $12.000", "$ 12.000 transferidos"). */
    private val RECEIPT_TITLE = Regex(
        """^(?:(?:recibiste|recibimos|te\s+transfirieron|te\s+transfirio|transferencia)\s+)?""" +
            """\$?\s*[\d.,]+\s*(?:recibidos?|transferidos?)?$""",
        RegexOption.IGNORE_CASE,
    )

    private val APP_NAMES = setOf(
        "google wallet",
        "wallet",
        "santander",
        "banco santander",
        "falabella",
        "cmr falabella",
        "banco falabella",
        "mercado pago",
        "mercadopago",
        "tenpo",
        "banco de chile",
    )

    /** Nombre con el que se muestra un traspaso entre cuentas propias (no hay comercio). */
    private const val TRANSFER_MERCHANT = "Transferencia"

    /** Nombre de plata que entró sin decir de dónde: puede ser traspaso o transferencia de otro. */
    private const val INCOMING_MERCHANT = "Transferencia recibida"
}
