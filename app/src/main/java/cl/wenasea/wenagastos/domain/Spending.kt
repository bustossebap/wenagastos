package cl.wenasea.wenagastos.domain

import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryNature
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus

/**
 * Las reglas financieras del mes en un solo lugar.
 *
 * *Reportes*, *Saldos* y *Tarjetas* miran recortes distintos de la misma lista de movimientos
 * (todas las cuentas, una cuenta, un ciclo de tarjeta), pero el criterio de qué cuenta y de qué
 * cubo es siempre este. Las funciones reciben movimientos ya recortados y devuelven un total, así
 * que los alcances se fijan fuera y acá no se repite el filtro.
 *
 * Un traspaso que además trae cuota cuenta en [fixed] y en [savings]: es la limitación conocida de
 * hoy y este objeto la conserva a propósito.
 */
internal object Spending {

    /** Movimientos confirmados que no son traspaso: lo que suma en los totales del mes. */
    fun counted(transactions: List<TransactionEntity>): List<TransactionEntity> =
        transactions.filter { it.status == TransactionStatus.CONFIRMED && !it.isTransfer }

    /** Gastos: débitos de [counted]. */
    fun expenses(transactions: List<TransactionEntity>): Long =
        counted(transactions).filter { it.direction == Direction.DEBIT }.sumOf { it.amount }

    /** Ingresos: créditos de [counted]. */
    fun income(transactions: List<TransactionEntity>): Long =
        counted(transactions).filter { it.direction == Direction.CREDIT }.sumOf { it.amount }

    /**
     * Gasto fijo: las cuotas de tarjeta. Es el mismo criterio de los totales por cuenta: hoy
     * «fijo» es la cuota, que es lo que se repite solo.
     */
    fun fixed(transactions: List<TransactionEntity>): Long =
        confirmedDebits(transactions)
            .filter { it.installmentTotal != null }
            .sumOf { it.amount }

    /** Gasto variable: débitos sueltos, ni cuota ni traspaso. */
    fun variable(transactions: List<TransactionEntity>): Long =
        looseDebits(transactions).sumOf { it.amount }

    /**
     * Ahorro: la pata que **sale** de un traspaso entre cuentas propias.
     *
     * Sólo el débito: un traspaso tiene dos patas y sumar las dos diría el doble de lo que se
     * movió. Limitación conocida: el pago de la tarjeta también es un traspaso y hoy cae acá.
     */
    fun savings(transactions: List<TransactionEntity>): Long =
        confirmedDebits(transactions)
            .filter { it.isTransfer }
            .sumOf { it.amount }

    /**
     * Gasto fijo **recurrente** (9.8): débitos confirmados, sin cuota y sin traspaso, de
     * categorías con [CategoryNature.FIXED] activas.
     *
     * No es [fixed]: ese cubo sigue siendo la cuota, que ya se paga sola y tiene su propia
     * tarjeta. Acá se busca lo que se repite todos los meses por naturaleza de la categoría, no
     * por haberlo comprado en cuotas; mezclar ambos contaría dos veces la misma compra.
     */
    fun recurringFixed(
        transactions: List<TransactionEntity>,
        categoriesById: Map<Long, CategoryEntity>,
    ): Long = looseDebits(transactions)
        .filter {
            categoriesById[it.categoryId]?.let { category ->
                !category.isArchived && category.nature == CategoryNature.FIXED
            } == true
        }
        .sumOf { it.amount }

    /**
     * Débitos confirmados sueltos: ni cuota ni traspaso.
     *
     * Es la base compartida de [variable] y [recurringFixed]; tenerla en un solo lugar evita que el
     * desglose del mes y la proyección se separen si mañana cambia el criterio.
     */
    private fun looseDebits(transactions: List<TransactionEntity>): List<TransactionEntity> =
        confirmedDebits(transactions)
            .filter { it.installmentTotal == null && !it.isTransfer }

    /**
     * Débitos confirmados crudos, traspasos **incluidos**.
     *
     * No sirve [counted] para partir el gasto en tres: descarta los traspasos justamente para los
     * totales, así que filtrar su resultado por `isTransfer` daría siempre $0. El desglose mira los
     * débitos crudos y decide caso por caso.
     */
    private fun confirmedDebits(transactions: List<TransactionEntity>): List<TransactionEntity> =
        transactions.filter {
            it.status == TransactionStatus.CONFIRMED && it.direction == Direction.DEBIT
        }
}
