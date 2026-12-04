package cl.wenasea.wenagastos.data.repo

import cl.wenasea.wenagastos.data.local.dao.AccountDao
import cl.wenasea.wenagastos.data.local.dao.AccountSnapshotDao
import cl.wenasea.wenagastos.data.local.dao.CaptureLogDao
import cl.wenasea.wenagastos.data.local.dao.CategoryDao
import cl.wenasea.wenagastos.data.local.dao.MerchantRuleDao
import cl.wenasea.wenagastos.data.local.dao.TransactionDao
import cl.wenasea.wenagastos.data.local.entity.AccountEntity
import cl.wenasea.wenagastos.data.local.entity.AccountSnapshotEntity
import cl.wenasea.wenagastos.data.local.entity.CaptureLogEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.MerchantRuleEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.domain.TextNorm

class AccountRepository(private val dao: AccountDao) {

    fun observeAll() = dao.observeAll()

    fun observeActive() = dao.observeActive()

    suspend fun get(id: Long) = dao.getById(id)

    suspend fun listActive() = dao.getAllActive()

    suspend fun findByLast4(last4: String) = dao.findByLast4(last4)

    suspend fun add(account: AccountEntity) = dao.insert(account)

    suspend fun addAll(accounts: List<AccountEntity>) = dao.insertAll(accounts)

    suspend fun update(account: AccountEntity) = dao.update(account)

    /** Solo para cuentas sin movimientos: la FK `CASCADE` borraría su historia. */
    suspend fun delete(id: Long) = dao.deleteById(id)

    fun observeMovementCounts() = dao.observeMovementCounts()

    suspend fun countMovements(id: Long) = dao.countMovements(id)

    suspend fun count() = dao.count()
}

/**
 * Cortes de saldo (Fase 7). Son de solo agregar: un corte nuevo manda desde su fecha, y si se
 * cargó mal se borra para que vuelva a mandar el anterior. Los movimientos no se tocan: el saldo
 * actual se calcula, no se guarda.
 */
class SnapshotRepository(private val dao: AccountSnapshotDao) {

    fun observeAll() = dao.observeAll()

    fun observeFor(accountId: Long) = dao.observeFor(accountId)

    suspend fun latest(accountId: Long) = dao.latestFor(accountId)

    suspend fun list() = dao.getAll()

    suspend fun count() = dao.count()

    suspend fun add(snapshot: AccountSnapshotEntity) = dao.insert(snapshot)

    suspend fun delete(id: Long) = dao.deleteById(id)

    /** El último corte que dejó una cartola, con la cuenta y el momento en que entró. */
    suspend fun lastImported() = dao.lastImported()

    /** Los cortes que dejó una cartola en una ventana: se olvidan al borrar ese documento. */
    suspend fun importedWindow(accountId: Long, from: Long, until: Long) =
        dao.importedWindow(accountId, from, until)

    /** Borra el corte vigente: el saldo vuelve a no saberse y manda el corte anterior, si hay. */
    suspend fun forgetLatest(accountId: Long) {
        dao.latestFor(accountId)?.let { dao.deleteById(it.id) }
    }
}

class CategoryRepository(private val dao: CategoryDao) {

    fun observeAll() = dao.observeAll()

    suspend fun get(id: Long) = dao.getById(id)

    suspend fun listActive() = dao.getAllActive()

    suspend fun add(category: CategoryEntity) = dao.insert(category)

    suspend fun addAll(categories: List<CategoryEntity>) = dao.insertAll(categories)

    suspend fun update(category: CategoryEntity) = dao.update(category)

    /**
     * Presupuesto mensual de una categoría. `null` (o 0) lo deja sin presupuesto; el resto de los
     * campos se conserva, así cambiar el monto no toca el nombre ni el color.
     */
    suspend fun setMonthlyBudget(id: Long, budget: Long?) {
        val category = dao.getById(id) ?: return
        val clean = budget?.takeIf { it > 0L }
        if (category.monthlyBudget == clean) return
        dao.update(category.copy(monthlyBudget = clean))
    }

    suspend fun count() = dao.count()
}

/**
 * Reglas por comercio: lo que el usuario corrige se recuerda y gana sobre la semilla
 * `MerchantCategories`. Una regla cuya categoría se archivó o desapareció se ignora, así el
 * motor cae a la semilla en vez de dejar el movimiento sin categoría válida.
 */
class MerchantRuleRepository(
    private val dao: MerchantRuleDao,
    private val categories: CategoryRepository,
) {

    fun observeAll() = dao.observeAll()

    suspend fun count() = dao.count()

    /** La regla guardada para [merchant], sin validar la categoría (la usa el editor). */
    suspend fun ruleFor(merchant: String, direction: Direction): MerchantRuleEntity? {
        val key = TextNorm.key(merchant)
        if (key.isEmpty()) return null
        return dao.find(key, direction.name)
    }

    /** Categoría recordada para [merchant] en ese sentido, si la regla sigue vigente. */
    suspend fun resolve(merchant: String, direction: Direction): Long? {
        val categoryId = ruleFor(merchant, direction)?.categoryId ?: return null
        val stillActive = categories.listActive().any { it.id == categoryId }
        return if (stillActive) categoryId else null
    }

    /**
     * Aprende la categoría de [merchant]. Si ya había una regla para ese comercio y sentido se
     * corrige y suma un uso: nunca se duplica.
     */
    suspend fun remember(merchant: String, direction: Direction, categoryId: Long) {
        val key = TextNorm.key(merchant)
        if (key.isEmpty() || categoryId <= 0L) return
        val label = merchant.trim().take(LABEL_MAX)
        val now = System.currentTimeMillis()
        val existing = dao.find(key, direction.name)
        if (existing == null) {
            dao.insert(
                MerchantRuleEntity(
                    merchantKey = key,
                    merchantLabel = label,
                    direction = direction,
                    categoryId = categoryId,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        } else {
            dao.update(
                existing.copy(
                    merchantLabel = label,
                    categoryId = categoryId,
                    uses = existing.uses + 1,
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun forget(id: Long) = dao.deleteById(id)

    /**
     * Aprende de una planilla: crea la regla con la cantidad de apariciones como usos. No suma un
     * uso, porque no la enseñó el motor movimiento a movimiento sino el historial del usuario.
     */
    suspend fun learn(merchant: String, direction: Direction, categoryId: Long, uses: Int) {
        val key = TextNorm.key(merchant)
        if (key.isEmpty() || categoryId <= 0L) return
        val label = merchant.trim().take(LABEL_MAX)
        val now = System.currentTimeMillis()
        val existing = dao.find(key, direction.name)
        if (existing == null) {
            dao.insert(
                MerchantRuleEntity(
                    merchantKey = key,
                    merchantLabel = label,
                    direction = direction,
                    categoryId = categoryId,
                    uses = uses.coerceAtLeast(1),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        } else {
            dao.update(
                existing.copy(
                    merchantLabel = label,
                    categoryId = categoryId,
                    uses = maxOf(existing.uses, uses),
                    updatedAt = now,
                ),
            )
        }
    }

    /** Cambia la categoría de una regla sin sumar un uso: no la enseñó el motor, la editaste tú. */
    suspend fun updateCategory(rule: MerchantRuleEntity, categoryId: Long) {
        if (categoryId <= 0L) return
        dao.update(rule.copy(categoryId = categoryId, updatedAt = System.currentTimeMillis()))
    }

    private companion object {
        /** Los nombres de comercio de los bancos son cortos; el resto suele ser relleno. */
        const val LABEL_MAX = 60
    }
}

class TransactionRepository(private val dao: TransactionDao) {

    fun observeBetween(from: Long, to: Long) = dao.observeBetween(from, to)

    fun observeRecent(limit: Int) = dao.observeRecent(limit)

    fun observePendingCount() = dao.observePendingCount()

    /** Las compras en cuotas de todos los meses, para saber cuánto falta pagar (Fase 9.3). */
    fun observeInstallments() = dao.observeInstallments()

    /** Lo que puede mover un saldo: todo lo posterior al corte más viejo (ver el DAO). */
    fun observeSinceSnapshotCutoffs() = dao.observeSinceSnapshotCutoffs()

    suspend fun get(id: Long) = dao.getById(id)

    /** Inserta si [transaction].id == 0, actualiza en caso contrario. */
    suspend fun save(transaction: TransactionEntity): Long {
        val now = System.currentTimeMillis()
        return if (transaction.id == 0L) {
            dao.insert(transaction.copy(createdAt = now, updatedAt = now))
        } else {
            dao.update(transaction.copy(updatedAt = now))
            transaction.id
        }
    }

    suspend fun delete(transaction: TransactionEntity) = dao.delete(transaction)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    /** Movimientos anotados en una cuenta, para que el diálogo de borrado diga cuántos son. */
    suspend fun countForAccount(accountId: Long) = dao.countForAccount(accountId)

    /** Las filas que entraron por cartola, de la más nueva a la más vieja. */
    suspend fun importedRows() = dao.importedRows()

    /** Los movimientos que esperan categoría: candidatos del historial personal. */
    suspend fun uncategorized() = dao.uncategorized()

    /** Pone la categoría de un movimiento ya anotado; devuelve 0 si ya tenía una. */
    suspend fun setCategory(id: Long, categoryId: Long): Int =
        dao.setCategory(id, categoryId, System.currentTimeMillis())

    /** Los movimientos que esperan revisión. */
    suspend fun pending() = dao.pending()

    /** Confirma un pendiente con su categoría y le limpia la nota del motivo. */
    suspend fun confirm(id: Long, categoryId: Long): Int =
        dao.confirm(id, categoryId, System.currentTimeMillis())

    /**
     * Borra una importación entera, sin mirar `updatedAt`: sacar el documento se lleva también lo
     * que el usuario había corregido sobre esas filas.
     */
    suspend fun deleteImportedWindow(accountId: Long, from: Long, until: Long) =
        dao.deleteImportedWindow(accountId, from, until)

    /**
     * Borra todo lo anotado en una cuenta antes de reimportar sus cartolas. El corte de saldo no se
     * toca: el saldo vuelve a lo que el banco dijo en ese corte.
     */
    suspend fun deleteForAccount(accountId: Long) = dao.deleteForAccount(accountId)

    /** La última fila que entró por cartola; `null` si nunca se importó ninguna. */
    suspend fun lastImported() = dao.lastImported()

    /** Borra lo que anotó una importación sin tocar lo que el usuario corrigió después. */
    suspend fun deleteImportedSince(accountId: Long, since: Long) =
        dao.deleteImportedSince(accountId, since)

    /** Los de esa importación que se quedan porque se revisaron o corrigieron después. */
    suspend fun countEditedSince(accountId: Long, since: Long) =
        dao.countEditedSince(accountId, since)

    suspend fun existsByHash(hash: String) = dao.countByHash(hash) > 0

    /** Movimiento con el mismo monto y sentido dentro de ±[windowMillis] milisegundos. */
    suspend fun findNearby(
        amount: Long,
        direction: Direction,
        at: Long,
        windowMillis: Long = 5 * 60_000L,
    ): TransactionEntity? = dao.findNearby(amount, direction.name, at - windowMillis, at + windowMillis)

    /**
     * Lo mismo, pero en una cuenta concreta y con todos los parecidos. La importación de cartolas
     * la usa con una ventana ancha —el aviso del banco y la cartola hablan del mismo gasto con
     * horas, o un día, de diferencia— y necesita la lista: si el mismo gasto está dos veces, cada
     * fila de la cartola calza con uno.
     */
    suspend fun findAllNearbyIn(
        accountId: Long,
        amount: Long,
        direction: Direction,
        at: Long,
        windowMillis: Long = 5 * 60_000L,
    ): List<TransactionEntity> = dao.findAllNearbyIn(
        accountId,
        amount,
        direction.name,
        at - windowMillis,
        at + windowMillis,
    )

    /** La otra pata de un traspaso que ya está anotada en [accountId]. */
    suspend fun findCounterpart(
        amount: Long,
        direction: Direction,
        accountId: Long,
        at: Long,
        windowMillis: Long = COUNTERPART_WINDOW,
    ): TransactionEntity? = dao.findCounterpart(
        amount,
        direction.name,
        accountId,
        at - windowMillis,
        at + windowMillis,
    )

    /** La otra pata de un traspaso cuando todavía no se sabe en qué cuenta quedó. */
    suspend fun findOppositeLeg(
        amount: Long,
        direction: Direction,
        accountId: Long,
        excludeId: Long,
        at: Long,
        windowMillis: Long = 5 * 60_000L,
    ): TransactionEntity? = dao.findOppositeLeg(
        amount,
        direction.name,
        accountId,
        excludeId,
        at - windowMillis,
        at + windowMillis,
    )

    /**
     * La otra pata de un traspaso que todavía no está enlazada, en cualquier otra cuenta.
     *
     * La importación de cartolas la usa con una ventana de días: el pago de la tarjeta sale de la
     * cuenta corriente un día y llega a la tarjeta al siguiente, y las dos patas viajan en archivos
     * distintos. Gana la más cercana en el tiempo —dos traspasos del mismo monto en la misma semana
     * son posibles— y sólo se enlaza una vez: la pata que ya tiene pareja no se toca.
     */
    suspend fun findUnlinkedLeg(
        amount: Long,
        direction: Direction,
        accountId: Long,
        excludeId: Long,
        at: Long,
        windowMillis: Long = LEG_WINDOW,
    ): TransactionEntity? = dao.findUnlinkedLeg(
        amount,
        direction.name,
        accountId,
        excludeId,
        at,
        at - windowMillis,
        at + windowMillis,
    )

    /**
     * Deja las dos patas de un traspaso apuntándose entre sí, con un `transferGroupId` común, y
     * **marca las dos como traspaso**: enlazar es la prueba de que la plata cambió de bolsillo y no
     * se gastó. La pata que entró pudo haberse anotado como ingreso —el banco no dice de dónde
     * viene— y acá se corrige, soltando la categoría, que un traspaso no lleva.
     */
    suspend fun linkTransfer(leg: TransactionEntity, counterpart: TransactionEntity) {
        if (leg.id == 0L || counterpart.id == 0L) return
        val groupId = leg.transferGroupId ?: counterpart.transferGroupId ?: leg.id
        val mine = leg.copy(
            isTransfer = true,
            isExpense = false,
            categoryId = null,
            transferAccountId = counterpart.accountId,
            transferGroupId = groupId,
        )
        val other = counterpart.copy(
            isTransfer = true,
            isExpense = false,
            categoryId = null,
            transferAccountId = leg.accountId,
            transferGroupId = groupId,
        )
        if (mine != leg) save(mine)
        if (other != counterpart) save(other)
    }

    private companion object {
        /** Las dos patas de un traspaso pueden llegar con minutos de diferencia entre bancos. */
        const val COUNTERPART_WINDOW = 6 * 60 * 60_000L

        /**
         * Las dos patas de un traspaso que vienen de cartolas distintas no caen el mismo día: lo que
         * se transfiere el viernes llega el lunes, y el pago de una tarjeta sale de la cuenta
         * corriente un día y aparece en el estado de cuenta al siguiente. Tres días cubren el fin de
         * semana chileno y no alcanzan al traspaso del mes pasado, que ya está enlazado o no lo está.
         */
        const val LEG_WINDOW = 3 * 24 * 60 * 60_000L
    }
}

/** Bitácora de lo que ven las notificaciones (para la pantalla de diagnóstico). */
class CaptureLogRepository(private val dao: CaptureLogDao) {

    fun observeRecent(limit: Int = 100) = dao.observeRecent(limit)

    suspend fun add(log: CaptureLogEntity): Long {
        val id = dao.insert(log)
        dao.trim(CaptureLogEntity.MAX_ROWS)
        return id
    }

    suspend fun clear() = dao.clearAll()
}

