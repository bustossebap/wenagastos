package cl.wenasea.wenagastos.data.local.entity

/**
 * Instituciones soportadas. Google Wallet se usa como fuente de datos, no como cuenta.
 * [colorHex] es el color por defecto de una cuenta nueva de esa institución, así el alta no
 * tiene que pedir un color aparte.
 */
enum class Institution(val label: String, val emoji: String, val colorHex: String) {
    SANTANDER("Santander", "S", "#EC0000"),
    BANCO_CHILE("Banco de Chile", "B", "#004A97"),
    BANCO_ESTADO("Banco Estado", "E", "#F58220"),
    FALABELLA("Falabella", "F", "#7CB342"),
    BCI("BCI", "B", "#0F5DA8"),
    ITAU("Itaú", "I", "#EC7000"),
    SCOTIABANK("Scotiabank", "S", "#EC111A"),
    SECURITY("Banco Security", "S", "#003C71"),
    BICE("BICE", "B", "#005A8E"),
    MERCADOPAGO("MercadoPago", "M", "#00A1E0"),
    OTHER("Otra", "·", "#607D8B"),
    ;

    companion object {
        /**
         * Las que se ofrecen al dar de alta, en el orden del menú. «Efectivo» ya no existe: la app
         * trabaja con dinero digital, y el billete no tiene cartola ni tarjeta.
         */
        val picker: List<Institution> = listOf(
            SANTANDER,
            BANCO_CHILE,
            BANCO_ESTADO,
            FALABELLA,
            BCI,
            ITAU,
            SCOTIABANK,
            SECURITY,
            BICE,
            MERCADOPAGO,
            OTHER,
        )
    }
}

enum class AccountKind(val label: String) {
    CHECKING("Cuenta corriente"),

    /** Histórico: el alta ya no lo ofrece, pero hay cuentas viejas que lo usan. */
    DEBIT("Tarjeta de débito"),
    CREDIT("Tarjeta de crédito"),
    SAVINGS("Cuenta vista"),
    ;

    companion object {
        /** Los tipos que ofrece el alta. Efectivo se fue con el dinero en papel. */
        val picker: List<AccountKind> = listOf(CHECKING, SAVINGS, CREDIT)
    }
}

/** DEBIT = sale plata de la cuenta. CREDIT = entra plata. */
enum class Direction { DEBIT, CREDIT }

enum class CategoryKind(val label: String) {
    EXPENSE("Gasto"),
    INCOME("Ingreso"),
    TRANSFER("Transferencia"),
}

/**
 * De qué clase es un gasto (Fase 9.5): lo que se paga sí o sí, lo que depende del mes y la plata
 * que se guarda. Una categoría de gasto tiene una sola naturaleza y el editor la usa para ofrecer
 * solo las categorías del tipo elegido: quien anota un arriendo no quiere ver «Gustitos» al lado.
 *
 * El ahorro está acá aunque no sea un gasto: sale de la cuenta igual y hay que verlo aparte, no
 * mezclado con lo que se consumió.
 */
enum class CategoryNature(val label: String) {
    FIXED("Fijo"),
    VARIABLE("Variable"),
    SAVINGS("Ahorro"),
}

enum class TransactionSource(val label: String) {
    MANUAL("Manual"),
    NOTIFICATION("Notificación"),
    WALLET("Google Wallet"),
    SMS("SMS"),
    CSV("Cartola"),
}

enum class TransactionStatus(val label: String) {
    PENDING("Por revisar"),
    CONFIRMED("Confirmado"),
    IGNORED("Ignorado"),
}

/**
 * De dónde salió un saldo confirmado: escrito a mano en la app o leído de una cartola del banco
 * (Fase 8). La diferencia es solo para mostrarla: los dos son cortes iguales de fiar.
 */
enum class SnapshotSource(val label: String) {
    MANUAL("A mano"),
    CARTOLA("Cartola"),
}
