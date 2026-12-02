package cl.wenasea.wenagastos.importexport

/**
 * Arma la hoja de filas a partir de las celdas que trae una planilla.
 *
 * XLS y XLSX entregan las celdas como "fila -> columna -> texto", sin las vacías: una celda que no
 * existe no corre a las demás. Acá se decide el ancho —la columna más lejana que trajo algo—, se
 * ordenan las filas y se descartan las que quedaron completamente vacías. Las dos lecturas deben
 * producir exactamente la misma [Csv.Sheet].
 */
internal object StatementGrid {

    fun fromCells(cells: Map<Int, Map<Int, String>>): List<List<String>> {
        if (cells.isEmpty()) return emptyList()
        val width = cells.values.maxOf { row -> (row.keys.maxOrNull() ?: -1) + 1 }
        if (width == 0) return emptyList()
        return cells.keys.sorted().map { row ->
            val line = cells.getValue(row)
            (0 until width).map { column -> line[column].orEmpty() }
        }.filter { line -> line.any { it.isNotBlank() } }
    }
}
