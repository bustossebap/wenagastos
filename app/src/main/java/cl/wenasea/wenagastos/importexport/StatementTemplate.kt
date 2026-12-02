package cl.wenasea.wenagastos.importexport

import cl.wenasea.wenagastos.domain.TextNorm

/**
 * Cómo leer las filas de una cartola: en qué columna está la fecha, cuál trae el comercio y cómo
 * viene el monto.
 *
 * La primera importación de cada banco deduce la plantilla de la cabecera del archivo y la
 * recuerda (`Prefs`, por institución), para que la cartola del mes siguiente —que trae las mismas
 * columnas— no dependa de que la heurística acierte otra vez. Si el banco cambia el formato, la
 * plantilla no calza con ninguna fila y se vuelve a deducir de cero.
 *
 * Las cartolas chilenas vienen de dos maneras: con `Cargo` y `Abono` en columnas separadas (la
 * cuenta corriente) o con un solo `Monto`, que en la tarjeta de crédito es siempre una compra y por
 * eso se lee como gasto salvo que venga con signo menos.
 */
data class StatementTemplate(
    /** Nombre de la columna de la fecha, tal como vino en la cabecera. */
    val dateColumn: String,
    /** Nombre de la columna con el comercio o la descripción del movimiento. */
    val merchantColumn: String,
    /** Columna de los cargos (lo que sale). */
    val debitColumn: String? = null,
    /** Columna de los abonos (lo que entra). */
    val creditColumn: String? = null,
    /** Una sola columna de monto, cuando el banco no separa cargo de abono. */
    val amountColumn: String? = null,
    /** Columna del saldo que va dejando la cartola. Opcional: la tarjeta no lo trae. */
    val balanceColumn: String? = null,
    /**
     * Columna que dice en qué cuota va la compra (`NºCUOTA`, `CUOTAS PENDIENTES`). Fase 9.3: la
     * cuota de la tarjeta no es el precio de la compra, y leerla como monto infla el mes.
     */
    val installmentColumn: String? = null,
    /**
     * Columna con la plata que se cobra cada mes (`VALOR CUOTA`), cuando el banco la separa del
     * monto. En las filas que van en cuotas esta columna manda sobre [amountColumn], y entonces el
     * monto de la compra queda en [originColumn].
     */
    val installmentAmountColumn: String? = null,
    /**
     * Columna con el precio de la compra completa (`MONTO ORIGEN`), cuando la tarjeta lo informa
     * aparte de la cuota. Opcional.
     */
    val originColumn: String? = null,
) {

    /**
     * Las columnas canónicas y la clave con que se guardan en `Prefs`. Es la única lista de claves:
     * la serialización, la detección y las dos formas de construir la plantilla la usan.
     */
    enum class Field(val key: String) {
        DATE("fecha"),
        INSTALLMENT("cuota"),
        INSTALLMENT_AMOUNT("valorCuota"),
        ORIGIN("origen"),
        CREDIT("abono"),
        DEBIT("cargo"),
        AMOUNT("monto"),
        MERCHANT("comercio"),
        BALANCE("saldo"),
    }

    /** `true` cuando el monto viene en una sola columna, con signo o sin él. */
    val hasSingleAmount: Boolean get() = amountColumn != null

    /** `true` cuando el archivo trae el monto repartido en dos columnas. */
    val hasTwoAmountColumns: Boolean get() = debitColumn != null || creditColumn != null

    /**
     * La fila es la cabecera que esta plantilla espera.
     *
     * La fecha y la descripción las tiene cualquier cartola del banco, así que no alcanzan para
     * reconocerla: Falabella tiene la cuenta corriente y la tarjeta bajo la misma institución, y la
     * plantilla de una —`Cargo` y `Abono`, sin columna de monto— se comía la tabla de la otra y
     * dejaba sus 101 filas sin leer. Lo que dice si la plantilla sirve para este archivo es la
     * plata: sin una columna de monto, de cargo o de abono no hay nada que leer con ella.
     */
    fun matches(row: List<String>): Boolean {
        val cells = row.map { TextNorm.plain(it) }
        fun has(name: String?): Boolean = name != null && TextNorm.plain(name) in cells
        if (!has(dateColumn) || !has(merchantColumn)) return false
        return has(amountColumn) || has(debitColumn) || has(creditColumn)
    }

    fun toJson(): String = Json.write(COLUMNS.associate { it.field.key to it.read(this) })

    companion object {

        /**
         * Las nueve columnas que una plantilla puede recordar, en el orden en que se reclaman de
         * la cabecera (la cuota antes que el cargo, el cargo antes que el monto). Serialización,
         * detección y deserialización salen de esta misma lista para que agregar una columna no
         * exija tocar cuatro lugares.
         */
        private class ColumnSpec(
            val field: Field,
            val required: Boolean = false,
            val matches: (String) -> Boolean,
            val read: (StatementTemplate) -> String?,
            val write: (StatementTemplate, String?) -> StatementTemplate,
        )

        private val COLUMNS = listOf(
            ColumnSpec(
                field = Field.DATE,
                required = true,
                matches = ::isDate,
                read = { it.dateColumn },
                write = { template, value -> template.copy(dateColumn = value.orEmpty()) },
            ),
            ColumnSpec(
                field = Field.INSTALLMENT,
                matches = ::isInstallment,
                read = { it.installmentColumn },
                write = { template, value -> template.copy(installmentColumn = value) },
            ),
            ColumnSpec(
                field = Field.INSTALLMENT_AMOUNT,
                matches = ::isInstallmentAmount,
                read = { it.installmentAmountColumn },
                write = { template, value -> template.copy(installmentAmountColumn = value) },
            ),
            ColumnSpec(
                field = Field.ORIGIN,
                matches = ::isOriginAmount,
                read = { it.originColumn },
                write = { template, value -> template.copy(originColumn = value) },
            ),
            ColumnSpec(
                field = Field.CREDIT,
                matches = ::isCredit,
                read = { it.creditColumn },
                write = { template, value -> template.copy(creditColumn = value) },
            ),
            ColumnSpec(
                field = Field.DEBIT,
                matches = ::isDebit,
                read = { it.debitColumn },
                write = { template, value -> template.copy(debitColumn = value) },
            ),
            ColumnSpec(
                field = Field.AMOUNT,
                matches = ::isAmount,
                read = { it.amountColumn },
                write = { template, value -> template.copy(amountColumn = value) },
            ),
            ColumnSpec(
                field = Field.MERCHANT,
                required = true,
                matches = ::isMerchant,
                read = { it.merchantColumn },
                write = { template, value -> template.copy(merchantColumn = value.orEmpty()) },
            ),
            ColumnSpec(
                field = Field.BALANCE,
                matches = ::isBalance,
                read = { it.balanceColumn },
                write = { template, value -> template.copy(balanceColumn = value) },
            ),
        )

        /** Cuántas filas se revisan buscando la cabecera: algunos bancos ponen un título arriba. */
        const val HEADER_SCAN = 10

        /**
         * La plantilla que corresponde a esta cabecera, o `null` si no se reconoce. Sin fecha o sin
         * descripción no hay movimiento que anotar; y sin ninguna forma de leer el monto, tampoco.
         */
        fun detect(headers: List<String>): StatementTemplate? {
            val columns = headers.map { TextNorm.plain(it) }
            val claimed = mutableSetOf<Int>()
            val values = mutableMapOf<Field, String?>()

            // La cuota se reclama antes que el cargo y que el monto: «CARGO DEL MES NºCUOTA» habla
            // de la cuota de la compra, no de plata, y «VALOR CUOTA» es la cuota y no el total. El
            // cargo y el abono van antes que el monto: "Monto cargo" es un cargo.
            for (spec in COLUMNS) {
                val index = columns.indices.firstOrNull {
                    it !in claimed && spec.matches(columns[it])
                }
                if (index != null) {
                    claimed += index
                    values[spec.field] = headers[index].trim()
                } else if (spec.required) {
                    return null
                }
            }
            return build { values[it] }
        }

        /** Lee la plantilla guardada. Un JSON viejo o dañado se ignora y se vuelve a deducir. */
        fun fromJson(text: String): StatementTemplate? {
            val map = try {
                Json.read(text)
            } catch (e: Json.JsonFormatException) {
                return null
            } as? Map<*, *> ?: return null
            // Un JSON guardado antes de la Fase 9.3 no trae las columnas de cuota: `as? String`
            // devuelve `null` y la cartola se lee como antes, sin cuotas.
            return build { field -> map[field.key] as? String }
        }

        /** Arma la plantilla desde las columnas ya resueltas; las claves viven en [Field]. */
        fun fromColumns(values: Map<Field, String?>): StatementTemplate? = build { values[it] }

        /**
         * Arma la plantilla con lo que [valueOf] sepa de cada columna canónica, exigiendo las
         * obligatorias y descartando la que no sirve para leer plata. Lo comparten la detección,
         * la deserialización y [fromColumns].
         */
        private fun build(valueOf: (Field) -> String?): StatementTemplate? {
            var template = StatementTemplate(dateColumn = "", merchantColumn = "")
            for (spec in COLUMNS) {
                val value = valueOf(spec.field)
                if (spec.required && value == null) return null
                template = spec.write(template, value)
            }
            return template.takeIf { it.hasSingleAmount || it.hasTwoAmountColumns }
        }

        private fun isDate(column: String): Boolean =
            column.startsWith("fecha") || column == "date" || column.contains("date") || column == "dia"

        private fun isMerchant(column: String): Boolean =
            column.startsWith("descripcion") || column.startsWith("detalle") ||
                column.startsWith("glosa") || column.startsWith("concepto") ||
                column == "comercio" || column == "nombre" ||
                column.contains("description") || column == "merchant"

        private fun isDebit(column: String): Boolean =
            column.contains("cargo") || column.contains("giro") || column.contains("retiro") ||
                column.contains("egreso") || column.contains("debit") || column.startsWith("debito")

        private fun isCredit(column: String): Boolean =
            column.contains("abono") || column.contains("deposito") || column.contains("ingreso") ||
                column.contains("credit") || column.startsWith("credito")

        private fun isAmount(column: String): Boolean =
            column.startsWith("monto") || column == "importe" || column == "valor" || column == "amount"

        private fun isBalance(column: String): Boolean =
            column.startsWith("saldo") || column == "balance"

        /**
         * La columna que dice en qué cuota va la compra: `NºCUOTA`, `CUOTA`, `CARGO DEL MES NºCUOTA`
         * o `CUOTAS PENDIENTES`. Ahí no hay plata —el banco escribe `05/06`, o cuántas faltan—, así
         * que leerla como monto corre la fila entera.
         */
        private fun isInstallment(column: String): Boolean =
            column.contains("cuota") && !column.startsWith("valor") && !column.contains("monto")

        /** La plata que se cobra cada mes cuando el banco separa el total de la cuota. */
        private fun isInstallmentAmount(column: String): Boolean =
            column.contains("cuota") && (column.startsWith("valor") || column.contains("monto"))

        /** El precio de la compra completa, cuando la tarjeta lo informa aparte de la cuota. */
        private fun isOriginAmount(column: String): Boolean =
            column.contains("origen") || column.contains("precio")
    }
}
