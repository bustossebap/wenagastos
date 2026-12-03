package cl.wenasea.wenagastos.domain

import cl.wenasea.wenagastos.data.local.entity.CategoryEntity
import cl.wenasea.wenagastos.data.local.entity.CategoryKind
import cl.wenasea.wenagastos.data.local.entity.Direction
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import java.time.LocalDate
import java.time.YearMonth

/** Un mes de la serie mensual del reporte. */
data class MonthPoint(
    val month: YearMonth,
    val expenses: Long,
    val income: Long,
)

/**
 * La proyección plana de gastos fijos recurrentes (9.8): el monto del último mes cerrado repetido
 * en [months]. Es una estimación explicable, no un modelo de rentas ni de servicios.
 */
data class FixedProjection(
    /** El mes completo que sirve de base: el anterior al mes actual. */
    val baseMonth: YearMonth,
    /** El monto mensual estimado: lo fijo recurrente de [baseMonth]. */
    val monthly: Long,
    /** Los meses proyectados, del actual en adelante. */
    val months: List<YearMonth>,
)

/**
 * Qué tan cerca está una categoría de su presupuesto.
 * [OK] mientras va bajo el 80 %, [NEAR] desde el 80 % y [OVER] al llegar o pasarse.
 */
enum class BudgetLevel { OK, NEAR, OVER }

data class BudgetStatus(
    val budget: Long,
    val spent: Long,
    /** Lo que queda; negativo cuando ya se pasó. */
    val remaining: Long,
    /** `spent / budget`; puede pasar de 1. */
    val fraction: Float,
    val level: BudgetLevel,
)

/** Una categoría del reporte del mes, con su parte del total y su presupuesto si tiene. */
data class CategoryTotal(
    val category: CategoryEntity?,
    val spent: Long,
    val share: Float,
    val budget: BudgetStatus?,
)

/**
 * El recorte de un gráfico de partes: las categorías que más gastan ([head]) y lo que suma el
 * resto ([restShare], con [restCount] categorías). Quince rebanadas son confeti; cinco se leen.
 */
data class CategoryTop(
    val head: List<CategoryTotal>,
    val restShare: Float,
    val restCount: Int,
)

/**
 * Los números de Reportes y presupuestos. Todo se calcula desde la lista de movimientos del mes,
 * así Reportes, Inicio y las alertas nunca dicen cosas distintas.
 *
 * Igual que en el inicio, **no cuentan** los movimientos *Por revisar* (todavía no se sabe con qué
 * cuenta se pagaron) ni los traspasos entre cuentas propias (la plata no se gastó). La excepción es
 * `savings`, que los cuenta a propósito: el desglose del mes quiere saber cuánto se movió de una
 * cuenta propia a otra.
 */
object Reports {

    /** Desde qué parte del presupuesto se avisa que se está cerca del límite. */
    const val NEAR_RATIO = 0.8f

    fun counted(transactions: List<TransactionEntity>): List<TransactionEntity> =
        Spending.counted(transactions)

    fun expenses(transactions: List<TransactionEntity>): Long =
        Spending.expenses(transactions)

    fun income(transactions: List<TransactionEntity>): Long =
        Spending.income(transactions)

    /**
     * Gastos e ingresos de [months] (en orden, normalmente del más viejo al más nuevo). Los meses
     * sin movimientos quedan en cero: la serie siempre tiene el mismo largo.
     */
    fun series(
        transactions: List<TransactionEntity>,
        months: List<YearMonth>,
    ): List<MonthPoint> {
        val totals = Spending.counted(transactions).groupBy { YearMonth.from(Dates.toLocalDate(it.occurredAt)) }
        return months.map { month ->
            val ofMonth = totals[month].orEmpty()
            MonthPoint(
                month = month,
                expenses = ofMonth.filter { it.direction == Direction.DEBIT }.sumOf { it.amount },
                income = ofMonth.filter { it.direction == Direction.CREDIT }.sumOf { it.amount },
            )
        }
    }

    /**
     * Gastos del mes agrupados por categoría, de mayor a menor. Lo que no tiene categoría cae en
     * una fila propia (`category == null`) para que las partes siempre sumen el 100 %.
     */
    fun byCategory(
        monthTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
    ): List<CategoryTotal> {
        val total = expenses(monthTransactions)
        val byId = categories.associateBy { it.id }
        return Spending.counted(monthTransactions)
            .filter { it.direction == Direction.DEBIT }
            .groupBy { it.categoryId }
            .map { (categoryId, group) ->
                val category = categoryId?.let { byId[it] }
                val spent = group.sumOf { it.amount }
                CategoryTotal(
                    category = category,
                    spent = spent,
                    share = if (total > 0) spent.toFloat() / total else 0f,
                    budget = budgetStatus(spent, category?.monthlyBudget),
                )
            }
            .sortedByDescending { it.spent }
    }

    /**
     * Las [limit] categorías que más gastan y la parte que suman las demás. La lista ya viene de
     * mayor a menor desde [byCategory], así que "las que más" es simplemente el comienzo.
     */
    fun topCategories(totals: List<CategoryTotal>, limit: Int = 5): CategoryTop {
        val head = totals.take(limit.coerceAtLeast(0))
        val rest = totals.drop(head.size)
        return CategoryTop(
            head = head,
            restShare = rest.sumOf { it.share.toDouble() }.toFloat(),
            restCount = rest.size,
        )
    }

    /**
     * Promedio diario del mes: en el mes en curso divide por los días corridos (así el número es
     * comparable a mitad de mes) y en los meses pasados por los días que tiene el mes.
     */
    fun dailyAverage(
        monthTransactions: List<TransactionEntity>,
        yearMonth: YearMonth,
        today: LocalDate = Dates.today(),
    ): Long {
        val total = expenses(monthTransactions)
        if (total <= 0L) return 0L
        val current = YearMonth.from(today)
        val days = when {
            yearMonth.isAfter(current) -> return 0L
            yearMonth == current -> today.dayOfMonth
            else -> yearMonth.lengthOfMonth()
        }
        if (days <= 0) return 0L
        return total / days
    }

    /** Presupuesto de una categoría contra lo gastado; `null` cuando no hay presupuesto. */
    fun budgetStatus(spent: Long, budget: Long?): BudgetStatus? {
        if (budget == null || budget <= 0L) return null
        val fraction = spent.toFloat() / budget
        val level = when {
            spent >= budget -> BudgetLevel.OVER
            fraction >= NEAR_RATIO -> BudgetLevel.NEAR
            else -> BudgetLevel.OK
        }
        return BudgetStatus(
            budget = budget,
            spent = spent,
            remaining = budget - spent,
            fraction = fraction,
            level = level,
        )
    }

    /** Categorías que ya están cerca del límite o pasadas, la más avanzada primero. */
    fun budgetAlerts(
        monthTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
    ): List<CategoryTotal> = byCategory(monthTransactions, categories)
        .filter { it.budget != null && it.budget!!.level != BudgetLevel.OK }
        .sortedByDescending { it.budget?.fraction ?: 0f }

    /**
     * Gasto fijo del mes: las cuotas de tarjeta.
     *
     * Es el mismo criterio de `Balances.fixedExpensesByAccount`, para que *Reportes* y el detalle de
     * una cuenta no digan cosas distintas: hoy «fijo» es la **cuota**, que es lo que se repite solo;
     * la naturaleza FIJO de la categoría todavía no entra en este corte.
     */
    fun fixedExpenses(transactions: List<TransactionEntity>): Long =
        Spending.fixed(transactions)

    /** Gasto variable del mes: débitos sueltos, ni cuota ni traspaso. */
    fun variableExpenses(transactions: List<TransactionEntity>): Long =
        Spending.variable(transactions)

    /**
     * Ahorro del mes: la pata que **sale** de un traspaso entre cuentas propias.
     *
     * Sólo el débito: un traspaso tiene dos patas —la que sale y la que entra— y sumar las dos diría
     * el doble de lo que se movió. Limitación conocida, igual que en Saldos: el pago de la tarjeta
     * también es un traspaso y hoy cae acá.
     */
    fun savings(transactions: List<TransactionEntity>): Long =
        Spending.savings(transactions)

    /**
     * Proyección de gastos fijos recurrentes (9.8).
     *
     * Toma de [windowTransactions] el último mes cerrado —el anterior a [currentMonth]— y suma los
     * débitos confirmados, sin cuota ni traspaso, de categorías FIJO activas ([Spending.recurringFixed]).
     * Ese monto se repite igual en [currentMonth] y los dos meses siguientes: es una estimación
     * plana y así se explica en la tarjeta.
     *
     * [windowTransactions] ya viene recortada por cuenta cuando corresponde, así que acá no se
     * repite ese filtro. Devuelve `null` cuando no hay fijos que proyectar.
     */
    fun fixedProjection(
        windowTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        currentMonth: YearMonth,
    ): FixedProjection? {
        val baseMonth = currentMonth.minusMonths(1)
        val base = Spending.recurringFixed(
            windowTransactions.filter {
                YearMonth.from(Dates.toLocalDate(it.occurredAt)) == baseMonth
            },
            categories.associateBy { it.id },
        )
        if (base <= 0L) return null
        return FixedProjection(
            baseMonth = baseMonth,
            monthly = base,
            months = (0L..2L).map { currentMonth.plusMonths(it) },
        )
    }

    /** Suma de los presupuestos de las categorías de gasto activas. */
    fun totalBudget(categories: List<CategoryEntity>): Long = categories
        .filter { it.kind == CategoryKind.EXPENSE && !it.isArchived }
        .sumOf { it.monthlyBudget ?: 0L }
}

