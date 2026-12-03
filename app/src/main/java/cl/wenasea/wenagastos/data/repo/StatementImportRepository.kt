package cl.wenasea.wenagastos.data.repo

import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountKind
import cl.wenasea.wenagastos.data.local.entity.AccountSnapshotEntity
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.SnapshotSource
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionSource
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus
import cl.wenasea.wenagastos.domain.Dates
import cl.wenasea.wenagastos.domain.MerchantQuality
import cl.wenasea.wenagastos.domain.opposite
import cl.wenasea.wenagastos.importexport.StatementImport
import cl.wenasea.wenagastos.importexport.StatementSummary

/**
 * Lo que dejó una importación, con los números que hacen falta para confiar en ella: cuántos
 * movimientos se anotaron, cuántos ya estaban y qué pasó con el saldo.
 */
data class StatementReport(
    val added: Int,
    /** Filas que ya estaban anotadas, por aviso o por una importación anterior. */
    val repeated: Int,
    /** De las nuevas, las que quedaron "Por revisar" porque la cartola no traía el comercio. */
    val pending: Int,
    /** Movimientos que existían a medias y la cartola completó con el nombre. */
    val completed: Int,
    val balance: Long?,
    val snapshotSaved: Boolean,
    /** Filas que no eran movimientos: títulos, totales, líneas en blanco. */
    val skipped: Int,
    /**
     * Filas que eran el pago de la tarjeta. Se anotan como traspaso de una sola pata: bajan la
     * deuda y no suman como ingreso (Fase 9.6).
     */
    val payments: Int = 0,
    /**
     * Filas que el banco escribió como «Traspaso Internet…»: la misma plata cambiando de cuenta
     * propia. No se anotan como gasto ni como ingreso, porque no lo son (Fase 9.6).
     */
    val transfers: Int = 0,
    /**
     * Traspasos que quedaron enlazados con su otra pata: la que ya estaba anotada en otra cuenta,
     * o la que acaba de entrar en esta misma cartola. En la lista se leen como «Santander →
     * Falabella» en vez de dos movimientos sueltos.
     */
    val linked: Int = 0,
    /** El saldo del corte no vino de una columna del archivo sino del resumen de la tarjeta. */
    val balanceFromSummary: Boolean = false,
    /** Cifras del resumen que quedaron guardadas en la cuenta: el cupo y las dos fechas. */
    val learnedLimit: Long? = null,
    val learnedStatementDay: Int? = null,
    val learnedPaymentDay: Int? = null,
    /**
     * Lo que la cuenta tenía antes de que el resumen lo corrigiera. El cupo lo dice el banco, así
     * que pisa lo que se escribió a mano, y el reporte cuenta de cuánto a cuánto fue.
     */
    val limitBefore: Long? = null,
    val statementDayBefore: Int? = null,
    val paymentDayBefore: Int? = null,
    /**
     * La deuda que el resumen imprimía y no se anotó porque la cuenta no es una tarjeta. Se dice en
     * el reporte en vez de callarla: el archivo la traía.
     */
    val ignoredSummary: Long? = null,
)

/**
 * Lo que quedó al deshacer una importación: cuántos movimientos se borraron, cuántos se dejaron
 * porque el usuario los había revisado, y si el corte de saldo de esa cartola también se olvidó.
 */
data class UndoReport(
    val removed: Int,
    /** Los que se quedan: la cartola los anotó, pero después alguien los corrigió. */
    val kept: Int,
    val balanceForgotten: Boolean,
)

/**
 * Una cartola ya importada. Alcanza con el instante en que escribió sus filas y la cuenta para
 * poder sacarla: la importación no se guarda como tal, se reconoce por ese momento.
 */
data class ImportedDocument(
    val at: Long,
    val accountId: Long,
    val movements: Int,
)

/**
 * Escribe en la base lo que [StatementImport] leyó de la cartola.
 *
 * Tres reglas, todas para que importar dos veces el mismo mes no ensucie nada:
 * 1. Un movimiento que ya está —porque llegó como aviso del banco— no se anota dos veces; la
 *    cartola solo lo completa si le faltaba el comercio.
 * 2. El mismo gasto repetido en el archivo (dos cafés de $2.500 el mismo día) se anota dos veces:
 *    cada fila busca su propio parecido y no reusa el que ya calzó con otra fila.
 * 3. El saldo del cierre entra como corte de la cuenta (`SnapshotSource.CARTOLA`), pero solo si es
 *    más nuevo que el que la cuenta ya tenía: un corte viejo no puede pisar uno nuevo.
 *
 * La Fase 9.6 le agregó lo propio de una **tarjeta**: el estado de cuenta no informa saldo, pero sí
 * cuánto se debe y de cuánto es el cupo. La deuda del resumen entra como corte de la tarjeta, el
 * cupo y las fechas del resumen **pisan lo que se había escrito a mano** —lo dice el banco— y el
 * pago de la tarjeta se anota como traspaso en vez de ingreso.
 *
 * La Fase 9.6, en su segunda mitad, agrega lo otro que la cartola escribe y que tampoco es plata que
 * entra o sale: **Traspaso Internet de Cta.Cte.**, **… a T. Crédito**, **… de Cuenta Vista**. Es la
 * misma plata cambiando de bolsillo propio, y anotada como gasto y como ingreso inflaba los dos
 * lados del mes
 * —$675.109 de gastos y $1.101.291 de ingresos en una cartola de noviembre eran traspasos—. Cada
 * pata se anota como traspaso y, cuando la otra ya está en la base, las dos quedan enlazadas
 * apuntándose, así la lista dice «Santander → Falabella» y el mes deja de contar la misma plata dos
 * veces.
 */
class StatementImportRepository(
    private val runner: TransactionRunner,
    private val transactions: TransactionRepository,
    private val snapshots: SnapshotRepository,
    private val rules: MerchantRuleRepository,
    private val categories: CategoryRepository,
    private val accounts: AccountRepository,
) {

    /**
     * @param origin de dónde salió la cartola (el nombre del archivo), para que el corte de saldo
     * diga de dónde vino. Opcional.
     * @param now el instante de la importación, para recortar el corte de un archivo del día en
     * curso: el cierre de hoy todavía no llegó.
     * @param summary lo que el estado de cuenta imprime fuera de la tabla (cupo, facturado, deuda).
     * Sólo lo trae el PDF de una tarjeta, y sólo se usa si la cuenta es de crédito: en otra cuenta
     * el dato se ignora y el reporte lo dice.
     */
    suspend fun import(
        accountId: Long,
        sheet: StatementImport.Sheet,
        origin: String? = null,
        now: Long = System.currentTimeMillis(),
        summary: StatementSummary? = null,
    ): StatementReport = runner.run {
        // El resumen de la tarjeta sólo sirve en una tarjeta: en una cuenta corriente el saldo es
        // el de su columna, y un cupo no dice nada de la plata que hay.
        val account = accounts.get(accountId)
        val isCard = account?.kind == AccountKind.CREDIT
        val card = summary?.takeIf { isCard && !it.isEmpty }
        // El resumen de una tarjeta en una cuenta que no es tarjeta: el archivo lo traía, así que se
        // dice en el reporte en vez de callarlo (una cuenta corriente no tiene cupo ni facturación).
        val ignoredSummary = summary
            ?.let { it.debt ?: it.billed }
            ?.takeIf { account?.kind != AccountKind.CREDIT }
        val rows = saveRows(accountId, isCard, sheet)
        val linked = linkTransferLegs(rows.legs)
        val snapshot = saveSnapshot(accountId, sheet, card, origin, now)
        val learned = learnCardTerms(account, card)

        StatementReport(
            added = rows.added,
            repeated = rows.repeated,
            pending = rows.pending,
            completed = rows.completed,
            balance = snapshot.balance,
            snapshotSaved = snapshot.saved,
            skipped = sheet.skipped,
            payments = rows.payments,
            transfers = rows.transfers,
            linked = linked,
            balanceFromSummary = snapshot.fromSummary,
            learnedLimit = learned.limit,
            learnedStatementDay = learned.statementDay,
            learnedPaymentDay = learned.paymentDay,
            limitBefore = learned.limitBefore,
            statementDayBefore = learned.statementDayBefore,
            paymentDayBefore = learned.paymentDayBefore,
            ignoredSummary = ignoredSummary,
        )
    }

    /** Lo que dejó anotar las filas: los números del reporte y las patas que hay que enlazar. */
    private data class SavedRows(
        val added: Int,
        val repeated: Int,
        val pending: Int,
        val completed: Int,
        val payments: Int,
        val transfers: Int,
        val legs: List<Long>,
    )

    private suspend fun saveRows(
        accountId: Long,
        isCard: Boolean,
        sheet: StatementImport.Sheet,
    ): SavedRows {
        var added = 0
        var repeated = 0
        var pending = 0
        var completed = 0
        var paymentRows = 0
        var transferRows = 0
        val claimed = mutableSetOf<Long>()
        val pools = mutableMapOf<PoolKey, List<TransactionEntity>>()
        /** Traspasos que dejó esta importación, para buscarles la otra pata al final. */
        val legs = mutableListOf<Long>()

        // En orden: la fila más vieja se queda con el movimiento más viejo. Si el archivo viniera
        // al revés, la de hoy podría reclamar el aviso de ayer y dejar a la de ayer sin pareja.
        for (row in sheet.rows.sortedBy { it.date }) {
            // El pago de la tarjeta no es un ingreso: es plata que llega para bajar la deuda. Se
            // anota como traspaso de una sola pata —la mecánica que la app ya tiene para «esto vino
            // de otra cuenta»—, así mueve el saldo y no suma en gastos ni en ingresos. Sin esto,
            // pagar la tarjeta aparecía como ingreso del mes y el gasto original seguía contado: el
            // mes decía que se había ganado plata que sólo cambió de lugar.
            //
            // Lo que decide es el tipo de cuenta, no el archivo: el abono de una cartola de tarjeta
            // es el pago aunque venga en un Excel o un CSV sin resumen (el Excel de Santander no
            // imprime cupo), y el de una cuenta corriente sigue siendo un depósito.
            val payment = isCard && row.isPayment
            // Y lo que la cartola escribe como «Traspaso Internet…» es la misma mecánica en
            // cualquier cuenta: plata que cambia de bolsillo propio. La palabra la puso el banco, no
            // se adivina (Fase 9.6).
            val transfer = payment || row.isTransfer
            val at = Dates.startOfDay(row.date)
            val key = PoolKey(at, row.amount, row.direction)
            val pool = pools.getOrPut(key) {
                transactions.findAllNearbyIn(accountId, row.amount, row.direction, at, CARTOLA_WINDOW)
            }
            val existing = pool.firstOrNull { it.id !in claimed }
            if (existing != null) {
                claimed += existing.id
                repeated++
                val filled = complete(existing, row, transfer)
                if (filled != null) {
                    transactions.save(filled)
                    if (transfer && !existing.isTransfer) {
                        // Un pago que se corrige no es un comercio que se completa: el reporte los
                        // cuenta aparte para poder decir que esa plata no era un ingreso.
                        if (payment) paymentRows++ else transferRows++
                        if (filled.transferAccountId == null) legs += filled.id
                    } else {
                        completed++
                    }
                }
                continue
            }
            val known = row.merchant.isNotEmpty() && !MerchantQuality.isGeneric(row.merchant)
            val newId = transactions.save(
                TransactionEntity(
                    accountId = accountId,
                    occurredAt = at,
                    amount = row.amount,
                    direction = row.direction,
                    merchantRaw = row.merchant,
                    merchantNorm = row.merchant.lowercase(),
                    categoryId = if (transfer) {
                        null
                    } else {
                        CategoryPick.resolve(
                            rules = rules,
                            categories = categories,
                            merchant = row.merchant,
                            direction = row.direction,
                            rawText = row.rawText,
                            merchantKnown = known,
                        )
                    },
                    status = if (known) TransactionStatus.CONFIRMED else TransactionStatus.PENDING,
                    isExpense = row.direction == Direction.DEBIT && !transfer,
                    // Traspaso con una sola pata: la cuenta de la que salió (o a la que llegó) no
                    // está en este archivo. `transferAccountId` queda en `null` y la búsqueda de la
                    // otra pata, al final, lo completa si ya estaba anotada.
                    isTransfer = transfer,
                    source = TransactionSource.CSV,
                    // Fase 9.3: la cuota y el precio de la compra, para saber cuánto falta pagar.
                    installmentNumber = row.installmentNumber,
                    installmentTotal = row.installmentTotal,
                    originAmount = row.originAmount,
                    rawText = row.rawText,
                    notes = if (known) null else MISSING_MERCHANT,
                ),
            )
            added++
            if (payment) {
                paymentRows++
            } else if (transfer) {
                transferRows++
                legs += newId
            }
            if (!known) pending++
        }

        return SavedRows(
            added = added,
            repeated = repeated,
            pending = pending,
            completed = completed,
            payments = paymentRows,
            transfers = transferRows,
            legs = legs,
        )
    }

    /**
     * Las dos patas del mismo traspaso casi nunca vienen en el mismo archivo: el pago de la
     * tarjeta sale de la cuenta corriente un día y entra a la tarjeta al siguiente, y el
     * traspaso a la cuenta de ahorro se importa por separado. Cuando la otra pata ya está
     * anotada —de esta cartola o de una importada antes—, las dos quedan apuntándose y la lista
     * deja de mostrar dos movimientos sueltos que no cuadran con ningún banco.
     */
    private suspend fun linkTransferLegs(legs: List<Long>): Int {
        var linked = 0
        for (legId in legs) {
            val leg = transactions.get(legId) ?: continue
            if (leg.transferAccountId != null) continue
            val counterpart = transactions.findUnlinkedLeg(
                amount = leg.amount,
                direction = leg.direction.opposite(),
                accountId = leg.accountId,
                excludeId = leg.id,
                at = leg.occurredAt,
                windowMillis = PAIR_WINDOW,
            ) ?: continue
            transactions.linkTransfer(leg, counterpart)
            linked++
        }
        return linked
    }

    /** El saldo que dejó la cartola en el reporte y si quedó guardado como corte. */
    private data class SnapshotSaved(
        val balance: Long?,
        val fromSummary: Boolean,
        val saved: Boolean,
    )

    private suspend fun saveSnapshot(
        accountId: Long,
        sheet: StatementImport.Sheet,
        card: StatementSummary?,
        origin: String?,
        now: Long,
    ): SnapshotSaved {
        // Una tarjeta no informa saldo: lo que debe lo dice su resumen —el cupo utilizado, que ya
        // incluye las cuotas que todavía no se facturan— y, si el banco no lo imprime, la factura
        // del mes. El corte va a la fecha de facturación, que es a la que corresponden esas cifras.
        val cardDebt = card?.let { it.debt ?: it.billed }
        val balance = sheet.balance ?: cardDebt?.let { -it }
        val fromSummary = sheet.balance == null && cardDebt != null
        val balanceDate = sheet.balanceDate
            ?: card?.asOf
            ?: if (cardDebt != null) sheet.rows.maxOfOrNull { it.date } else null
        if (balance == null || balanceDate == null) {
            return SnapshotSaved(balance = balance, fromSummary = fromSummary, saved = false)
        }
        // El saldo es del cierre del día, no del comienzo: un corte a las 00:00 dejaría afuera
        // los movimientos de esa misma jornada. Pero el cierre de hoy todavía no llegó: la
        // cartola del día en curso se clava en este instante, así lo que se compre más tarde
        // ese día sí mueve el saldo (y un saldo escrito a mano después no queda tapado por una
        // fecha futura).
        val asOf = minOf(Dates.endOfDay(balanceDate), now)
        val latest = snapshots.latest(accountId)
        // Volver a importar el mismo archivo de hoy no puede dejar dos cortes del mismo día:
        // el primero quedó clavado en la hora en que se importó, y el segundo caería más
        // adelante con el mismo saldo. Con el mismo saldo y el mismo día, el corte ya está.
        val already = latest != null &&
            latest.source == SnapshotSource.CARTOLA &&
            latest.balance == balance &&
            Dates.toLocalDate(latest.asOf) == balanceDate
        if (already || (latest != null && latest.asOf >= asOf)) {
            return SnapshotSaved(balance = balance, fromSummary = fromSummary, saved = false)
        }
        snapshots.add(
            AccountSnapshotEntity(
                accountId = accountId,
                asOf = asOf,
                balance = balance,
                source = SnapshotSource.CARTOLA,
                note = buildString {
                    // Una tarjeta no tiene «cierre de saldo»: lo que queda anotado es lo
                    // que el banco dice que se debe a esa fecha.
                    append(if (fromSummary) "Cupo utilizado al " else "Cierre del ")
                    append(Dates.fullDateLabel(asOf))
                    if (!origin.isNullOrBlank()) {
                        append(" · ")
                        append(origin.take(60))
                    }
                },
            ),
        )
        return SnapshotSaved(balance = balance, fromSummary = fromSummary, saved = true)
    }

    /** El cupo y las fechas que el resumen le enseñó a la cuenta, con lo que había antes. */
    private data class Learned(
        val limit: Long? = null,
        val statementDay: Int? = null,
        val paymentDay: Int? = null,
        val limitBefore: Long? = null,
        val statementDayBefore: Int? = null,
        val paymentDayBefore: Int? = null,
    )

    private suspend fun learnCardTerms(account: AccountEntity?, card: StatementSummary?): Learned {
        // El resumen trae también el cupo y las fechas de facturación y de pago, y **manda sobre lo
        // escrito a mano**: el cupo de la tarjeta lo dice el banco, y el número que se escribió en el
        // diálogo fue una estimación que puede estar equivocada. Se corrige y el reporte cuenta de
        // cuánto a cuánto, para que el cambio no pase inadvertido.
        if (card == null || account == null) return Learned()
        val limit = card.limit?.takeIf { it > 0 }
        val statementDay = card.asOf?.dayOfMonth
        val paymentDay = card.due?.dayOfMonth
        val updated = account.copy(
            creditLimit = limit ?: account.creditLimit,
            statementDay = statementDay ?: account.statementDay,
            paymentDay = paymentDay ?: account.paymentDay,
        )
        if (updated == account) return Learned()
        accounts.update(updated)
        return Learned(
            limit = limit?.takeIf { it != account.creditLimit },
            statementDay = statementDay?.takeIf { it != account.statementDay },
            paymentDay = paymentDay?.takeIf { it != account.paymentDay },
            limitBefore = limit?.takeIf { it != account.creditLimit }?.let { account.creditLimit },
            statementDayBefore = statementDay
                ?.takeIf { it != account.statementDay }
                ?.let { account.statementDay },
            paymentDayBefore = paymentDay
                ?.takeIf { it != account.paymentDay }
                ?.let { account.paymentDay },
        )
    }

    /**
     * Completa un movimiento que quedó a medias: el aviso del banco dijo "te transfirieron
     * $12.000" y la cartola dice quién fue. Nunca pisa un nombre que ya estaba, y a un traspaso no
     * lo toca: esos no llevan comercio.
     *
     * El segundo arreglo no es del comercio sino de la plata: un pago de la tarjeta que quedó
     * anotado como ingreso —lo escribió el aviso del banco, o una importación de antes de la Fase
     * 9.6— se convierte en traspaso aunque no haya nada más que completar. Lo mismo vale para las
     * filas que el banco escribe como «Traspaso Internet…» y que una importación anterior anotó como
     * gasto o como ingreso (Fase 9.6): reimportar la cartola es justamente el momento de corregirlo,
     * esa plata no se gastó ni se ganó, cambió de cuenta.
     */
    private suspend fun complete(
        existing: TransactionEntity,
        row: StatementImport.Row,
        transfer: Boolean,
    ): TransactionEntity? {
        if (existing.isTransfer) return null
        // Un traspaso se corrige siempre —arriba ya se vio que este movimiento no lo es—; el
        // comercio, sólo si al movimiento le faltaba uno.
        val merchant = row.merchant.takeIf { it.isNotEmpty() && !MerchantQuality.isGeneric(it) }
        val learned = merchant?.takeIf { MerchantQuality.isGeneric(existing.merchantRaw) }
        // La cuota es el otro motivo: el aviso del banco no la trae y la cartola sí, así que
        // reimportar la cartola es como se arregla un movimiento que se anotó sin ella —y sin eso,
        // volver a importar un estado de cuenta no cambiaría nada de lo que ya estaba—.
        val cuota = row.installmentTotal != null && row.installmentTotal != existing.installmentTotal
        if (!transfer && learned == null && !cuota) return null
        return existing.copy(
            merchantRaw = learned ?: existing.merchantRaw,
            merchantNorm = learned?.lowercase() ?: existing.merchantNorm,
            // La cuota la sabe la cartola y el aviso del banco no: si la fila la trae, se anota.
            installmentNumber = row.installmentNumber ?: existing.installmentNumber,
            installmentTotal = row.installmentTotal ?: existing.installmentTotal,
            originAmount = row.originAmount ?: existing.originAmount,
            // Un traspaso queda sin categoría: lo que dice la cartola es que esa plata cambió de
            // cuenta, no que fuera un gasto ni un ingreso.
            categoryId = if (transfer) {
                null
            } else {
                existing.categoryId ?: CategoryPick.resolve(
                    rules = rules,
                    categories = categories,
                    merchant = row.merchant,
                    direction = row.direction,
                    rawText = row.rawText,
                )
            },
            isTransfer = transfer,
            isExpense = existing.isExpense && !transfer,
            // Lo que no se aprendió se deja como estaba: un pago que sólo se convierte en traspaso
            // no gana un comercio que el banco no escribió, ni borra la nota de que falta.
            status = if (learned != null) TransactionStatus.CONFIRMED else existing.status,
            notes = if (learned != null) null else existing.notes,
            rawText = existing.rawText ?: row.rawText,
        )
    }

    /**
     * Las importaciones que quedaron anotadas, de la más nueva a la más vieja.
     *
     * Igual que [undoLast], no hay una tabla de importaciones: cada documento se reconoce por el
     * momento en que escribió sus filas, que caben dentro de [IMPORT_WINDOW].
     */
    suspend fun importedDocuments(): List<ImportedDocument> {
        val rows = transactions.importedRows()
        val documents = mutableListOf<ImportedDocument>()
        var anchor = Long.MIN_VALUE
        var accountId = -1L
        var movements = 0
        for (row in rows) {
            val sameDocument = anchor != Long.MIN_VALUE &&
                row.accountId == accountId &&
                anchor - row.createdAt <= IMPORT_WINDOW
            if (!sameDocument) {
                if (anchor != Long.MIN_VALUE) {
                    documents += ImportedDocument(anchor, accountId, movements)
                }
                anchor = row.createdAt
                accountId = row.accountId
                movements = 0
            }
            movements++
        }
        if (anchor != Long.MIN_VALUE) documents += ImportedDocument(anchor, accountId, movements)
        return documents
    }

    /**
     * Borra una cartola ya importada: sus movimientos y el corte de saldo que dejó.
     *
     * A diferencia de [undoLast], acá se va **todo** lo que el documento escribió, incluso lo que
     * el usuario corrigió después: la acción es «sacar este documento», no «deshacer el último».
     */
    suspend fun deleteDocument(document: ImportedDocument): UndoReport? = runner.run {
        val from = document.at - IMPORT_WINDOW
        val until = document.at + IMPORT_WINDOW
        val removed = transactions.deleteImportedWindow(document.accountId, from, until)
        val forgotten = snapshots.importedWindow(document.accountId, from, until)
        forgotten.forEach { snapshots.delete(it.id) }
        if (removed == 0 && forgotten.isEmpty()) {
            null
        } else {
            UndoReport(removed = removed, kept = 0, balanceForgotten = forgotten.isNotEmpty())
        }
    }

    /**
     * Deshace la última cartola importada: borra los movimientos que anotó y olvida el corte de
     * saldo que dejó, todo dentro de una transacción para que no quede medio deshecho.
     *
     * La importación no se recuerda como tal, así que se reconoce por el momento en que escribió:
     * todas sus filas comparten `createdAt` (se insertan de corrido) y el corte se guarda al final,
     * en el mismo instante. Por eso alcanza con mirar hacia atrás [IMPORT_WINDOW] desde la última
     * fila de cartola.
     *
     * Devuelve `null` cuando no hay ninguna importación que deshacer.
     */
    suspend fun undoLast(): UndoReport? = runner.run {
        val movement = transactions.lastImported()
        val snapshot = snapshots.lastImported()
        val lastMovementAt = movement?.createdAt ?: 0L
        val lastSnapshotAt = snapshot?.createdAt ?: 0L
        val anchor = maxOf(lastMovementAt, lastSnapshotAt)
        if (anchor == 0L) return@run null

        val accountId = if (lastSnapshotAt > lastMovementAt) {
            snapshot!!.accountId
        } else {
            movement!!.accountId
        }
        val since = anchor - IMPORT_WINDOW

        val removed = transactions.deleteImportedSince(accountId, since)
        val kept = transactions.countEditedSince(accountId, since)
        var balanceForgotten = false
        if (snapshot != null && snapshot.accountId == accountId && snapshot.createdAt >= since) {
            snapshots.delete(snapshot.id)
            balanceForgotten = true
        }
        if (removed == 0 && !balanceForgotten) null else UndoReport(removed, kept, balanceForgotten)
    }

    /** Una fila y los movimientos que compiten por ella: mismo día, monto y sentido. */
    private data class PoolKey(val dayStart: Long, val amount: Long, val direction: Direction)

    private companion object {
        /**
         * Las filas de una importación se escriben una detrás de otra: un minuto de margen cubre
         * una cartola de cientos de movimientos sin alcanzar la importación del mes anterior.
         */
        const val IMPORT_WINDOW = 60 * 1000L

        /**
         * La cartola dice el día; el aviso del banco trae la hora del aviso, que puede ser la tarde
         * anterior o la mañana siguiente (compras que el banco registra al día siguiente). Una
         * ventana de día y medio alrededor del comienzo del día cubre los dos casos sin alcanzar la
         * compra de la semana pasada, que es lo que importa: un parecido de más se lleva una fila
         * que había que anotar.
         */
        const val CARTOLA_WINDOW = 36 * 60 * 60_000L

        const val MISSING_MERCHANT = "La cartola no traía el comercio. Revisa y confirma."

        /**
         * Cuántos días de diferencia se toleran entre las dos patas de un traspaso. No es la misma
         * ventana que [CARTOLA_WINDOW]: acá las dos filas vienen de archivos distintos —o de un mismo
         * archivo con el pago de la tarjeta un día después— y lo que se busca es la misma plata
         * entrando en otra cuenta, no el mismo gasto escrito dos veces.
         */
        const val PAIR_WINDOW = 3 * 24 * 60 * 60_000L
    }
}
