package cl.wenasea.wenagastos.importexport

import java.math.BigDecimal

/**
 * La cartola que el banco entrega en el Excel de antes (.xls) como hoja de filas, para que se lea
 * igual que la de CSV, la de PDF y la de .xlsx: [StatementImport] recibe filas y no le importa de
 * dónde salieron.
 *
 * Un `.xls` no es un ZIP con XML como el `.xlsx`: es un contenedor OLE —el de los documentos de
 * Office de los noventa— con un flujo binario adentro, y ese flujo es una fila de registros
 * numerados. Leerlo son tres partes, y las tres son chicas: el contenedor (sectores de 512 bytes,
 * una tabla FAT y un directorio de entradas de 128), el libro (qué hoja trae y dónde empieza cada
 * una) y las celdas (cada una dice su fila y su columna, así que una celda vacía no corre a las
 * demás, igual que en el `.xlsx`).
 *
 * Se lee BIFF8, el formato de Excel 97 a 2003, que es el que entregan los bancos cuando ofrecen
 * «Excel» y dan un `.xls`. Quedan fuera a propósito el BIFF5 de Excel 95 —guarda los textos de otra
 * manera—, un libro con contraseña (`FILEPASS`) y el resultado de texto de una fórmula, que viaja en
 * un registro aparte. Cuando el archivo cae en alguno de esos casos se devuelve `null`: es un
 * documento que no sirve, no una falla del programa.
 *
 * Una fecha y un monto tampoco acá se ven como se leen: son números, y el estilo de la celda es lo
 * único que dice que uno de ellos es una fecha. Esa cuenta la hace [Xlsx], que ya tenía la regla —la
 * serie de días de Excel y su error de 1900—, en vez de tener dos copias que se separen con el
 * tiempo.
 */
object Xls {

    /**
     * Las filas de la primera hoja de cálculo del libro, o `null` si el archivo no es un `.xls` que
     * se sepa leer. Las filas vacías no se devuelven y una celda vacía queda en su columna.
     */
    fun sheet(bytes: ByteArray): Csv.Sheet? = runCatching { read(bytes) }.getOrNull()

    private fun read(bytes: ByteArray): Csv.Sheet? {
        val stream = Container(bytes).stream(WORKBOOK) ?: return null
        val book = substream(stream, 0)
        val head = book.firstOrNull() ?: return null
        // El primer registro del libro dice la versión: si no es BIFF8, los textos no se leen igual.
        if (head.id != BOF || head.u16(0) != BIFF8) return null
        if (book.any { it.id == FILEPASS }) return null

        val at = sheetOffset(book) ?: return null
        val sheet = substream(stream, at)
        if (sheet.isEmpty()) return null

        val rows = cells(
            sheet = sheet,
            strings = strings(stream, book),
            dates = dateStyles(book),
            // Los archivos viejos de Mac cuentan los días desde 1904; el resto, desde 1900.
            epoch1904 = book.firstOrNull { it.id == DATEMODE }?.u16(0) == 1,
        )
        if (rows.isEmpty()) return null
        return Csv.Sheet(rows = rows)
    }

    /**
     * Los registros de un flujo binario hasta su `EOF`: identificador, largo y contenido, en orden.
     *
     * El `EOF` cierra el tramo —el libro y la hoja son tramos distintos del mismo flujo—, así que
     * no se sigue leyendo y no se materializa dos veces lo que viene después; el libro y la hoja
     * comparten el flujo, y el segundo tramo se pide por su propio desplazamiento.
     */
    private fun records(stream: ByteArray, from: Int): List<Record> {
        val out = ArrayList<Record>()
        var at = from
        while (at + HEADER_RECORD <= stream.size) {
            val id = stream.u16(at)
            val length = stream.u16(at + 2)
            if (id < 0 || length < 0 || id == EOF) break
            val end = at + HEADER_RECORD + length
            // Un registro que se sale del flujo está cortado: lo que sigue ya no se puede creer.
            if (end > stream.size) break
            out += Record(id, at + HEADER_RECORD, length, stream)
            at = end
        }
        return out
    }

    /** El libro empieza con sus datos generales y cierra con EOF; la hoja es otro tramo igual. */
    private fun substream(stream: ByteArray, from: Int): List<Record> = records(stream, from)

    /** Dónde empieza la primera hoja de cálculo, según los índices que trae el libro. */
    private fun sheetOffset(book: List<Record>): Int? {
        val at = book
            .filter { it.id == BOUNDSHEET }
            .firstOrNull { it.u8(5) == WORKSHEET }
            ?.u32(0)
            ?: return null
        return if (at in 0L..Int.MAX_VALUE.toLong()) at.toInt() else null
    }

    /**
     * Los textos del libro, en el orden en que las celdas los citan: Excel guarda cada nombre de
     * comercio una sola vez y la celda trae su número, así que esta tabla es la mitad de la hoja.
     *
     * Un texto puede partirse en un registro `CONTINUE`, y cuando la partición cae a mitad de los
     * caracteres el trozo siguiente empieza con su propio byte de flags: por eso se lee con [Split]
     * y no juntando los pedazos y ya.
     */
    private fun strings(stream: ByteArray, book: List<Record>): List<String> {
        val start = book.indexOfFirst { it.id == SST }
        if (start < 0) return emptyList()
        var end = start + 1
        while (end < book.size && book[end].id == CONTINUE) end++

        val chunks = book.subList(start, end)
        val flat = ByteArray(chunks.sumOf { it.length })
        val bounds = ArrayList<Int>()
        var at = 0
        for (chunk in chunks) {
            if (at > 0) bounds += at
            System.arraycopy(stream, chunk.at, flat, at, chunk.length)
            at += chunk.length
        }

        // Los dos primeros números son cuántos textos hay y cuántos son distintos: acá solo el segundo.
        val unique = flat.u32(4)
        if (unique < 0 || unique > MAX_STRINGS) return emptyList()

        val split = Split(flat, bounds)
        split.pos = 8
        val out = ArrayList<String>(unique.toInt())
        repeat(unique.toInt()) {
            val count = split.u16()
            val flags = split.u8()
            if (count < 0 || flags < 0) return out
            // BIFF8 guarda la cabecera, después los caracteres y recién al final los formatos y los
            // extras. Leer el largo de esos dos primeros y saltearlos antes del texto correría el
            // texto a la parte de atrás de la cadena.
            val runs = if (flags and FLAG_RICH != 0) split.u16().coerceAtLeast(0) else 0
            val extra = if (flags and FLAG_EXTRA != 0) {
                val size = split.u32()
                if (size in 0L..MAX_STRINGS.toLong()) size.toInt() else 0
            } else {
                0
            }
            out += split.text(count, double = flags and FLAG_DOUBLE != 0)
            if (runs > 0) split.skip(runs * 4)
            if (extra > 0) split.skip(extra)
        }
        return out
    }

    /**
     * El hilo de un texto que puede cruzar de un registro a otro. [bounds] son las posiciones donde
     * empieza un `CONTINUE`: si una cae a mitad de los caracteres, ahí viene un byte de flags nuevo
     * que dice si el resto está escrito con uno o con dos bytes por carácter.
     */
    private class Split(private val chars: ByteArray, private val bounds: List<Int>) {

        var pos = 0
        private var next = 0

        fun u8(): Int {
            if (pos < 0 || pos >= chars.size) return -1
            val value = chars[pos].toInt() and 0xFF
            pos++
            sync()
            return value
        }

        fun u16(): Int {
            val low = u8()
            val high = u8()
            return if (low < 0 || high < 0) -1 else low or (high shl 8)
        }

        fun u32(): Long {
            val low = u16()
            val high = u16()
            val value = (low.toLong() and 0xFFFF) or ((high.toLong() and 0xFFFF) shl 16)
            return if (low < 0 || high < 0) -1 else value
        }

        fun skip(count: Int) {
            pos += count
            sync()
        }

        fun text(count: Int, double: Boolean): String {
            var wide = double
            val out = StringBuilder(count)
            var left = count
            while (left > 0) {
                if (next < bounds.size && bounds[next] == pos) {
                    wide = chars[pos].toInt() and 0x1 == 0x1
                    pos++
                    next++
                }
                if (pos < 0 || pos + (if (wide) 2 else 1) > chars.size) break
                val value = if (wide) chars.u16(pos) else chars.u8(pos)
                out.append(value.toChar())
                pos += if (wide) 2 else 1
                left--
            }
            sync()
            return out.toString()
        }

        /**
         * Deja [next] en la primera frontera que todavía no quedó atrás.
         *
         * Una frontera justo en [pos] no quedó atrás: puede ser el comienzo de los caracteres de
         * un texto, y ahí viene el byte de flags de la continuación. [text] lo consume; cualquier
         * otro campo lo lee como su primer byte.
         */
        private fun sync() {
            while (next < bounds.size && bounds[next] < pos) next++
        }
    }

    /**
     * Las celdas repartidas en filas y columnas. Cada registro dice su fila y su columna, así que lo
     * que falta no existe y no corre a lo que sigue; el ancho es la columna más lejana que trajo algo.
     */
    private fun cells(
        sheet: List<Record>,
        strings: List<String>,
        dates: Set<Int>,
        epoch1904: Boolean,
    ): List<List<String>> {
        val grid = HashMap<Int, HashMap<Int, String>>()

        fun put(row: Int, column: Int, text: String?) {
            if (text == null || row < 0 || column < 0 || column >= MAX_COLUMNS) return
            grid.getOrPut(row) { HashMap() }[column] = text
        }

        for (record in sheet) {
            val row = record.u16(0)
            val column = record.u16(2)
            val style = record.u16(4)
            when (record.id) {
                LABELSST -> put(row, column, strings.getOrNull(record.u32(6).toInt()))
                LABEL -> put(row, column, record.text(6))
                NUMBER -> put(row, column, number(record.f64(6), style, dates, epoch1904))
                RK -> put(row, column, number(rk(record.u32(6)), style, dates, epoch1904))
                BOOLERR -> if (record.u8(7) == 0) {
                    put(row, column, if (record.u8(6) != 0) "VERDADERO" else "FALSO")
                }
                // Una fórmula trae su resultado numérico ya calculado. Si dio texto o error, ese
                // texto viene en el registro siguiente y la celda se queda vacía.
                FORMULA -> if (!record.special()) {
                    put(row, column, number(record.f64(6), style, dates, epoch1904))
                }
                MULRK -> {
                    val last = record.u16(record.length - 2)
                    var at = 4
                    var index = record.u16(2)
                    while (index in 0..last && at + 6 <= record.length - 2) {
                        val cellStyle = record.u16(at)
                        put(row, index, number(rk(record.u32(at + 2)), cellStyle, dates, epoch1904))
                        at += 6
                        index++
                    }
                }
            }
        }

        return StatementGrid.fromCells(grid)
    }

    /**
     * Un número de celda. Si su estilo es de fecha es un día y [Xlsx] lo escribe `dd/mm/aaaa`; si
     * no, un monto con punto de miles, que es lo que la lectura de movimientos sabe entender.
     */
    private fun number(value: Double, style: Int, dates: Set<Int>, epoch1904: Boolean): String {
        if (value.isNaN() || value.isInfinite()) return ""
        if (style in dates) Xlsx.date(value, epoch1904)?.let { return it }
        return Xlsx.grouped(BigDecimal.valueOf(value).toPlainString())
    }

    /**
     * Un `RK` es un número guardado a la mitad: o un entero de 30 bits, o los 32 bits altos de un
     * decimal, y los dos bits bajos dicen cuál de las dos cosas es y si va dividido por 100. Es la
     * manera en que Excel ahorraba bytes, y la razón de que un archivo de banco no esté hecho de
     * `NUMBER` de ocho bytes.
     */
    private fun rk(raw: Long): Double {
        val bits = raw.toInt()
        val value = if (bits and 2 != 0) {
            ((bits and RK_MASK) shr 2).toDouble()
        } else {
            java.lang.Double.longBitsToDouble((bits and RK_MASK).toLong() shl 32)
        }
        return if (bits and 1 != 0) value / 100 else value
    }

    /**
     * Qué posiciones de la tabla de estilos son una fecha: `XF` dice el formato de cada celda y
     * `FORMAT` los formatos propios (`dd-mm-yyyy`); del 14 al 22 están los de fecha que ya trae
     * Excel. Si un código es de fecha lo contesta [Xlsx], que para eso tiene la regla.
     */
    private fun dateStyles(book: List<Record>): Set<Int> {
        val custom = HashMap<Int, String>()
        for (record in book) if (record.id == FORMAT) custom[record.u16(0)] = record.text(2)
        val formats = book.filter { it.id == XF }.map { it.u16(2) }
        return formats.indices.filter { Xlsx.isDate(formats[it], custom) }.toSet()
    }

    /** Un registro del flujo: qué es y dónde está su contenido, sin copiarlo a otro lado. */
    private class Record(val id: Int, val at: Int, val length: Int, private val bytes: ByteArray) {

        fun u8(i: Int): Int = bytes.u8(at + i)

        fun u16(i: Int): Int = bytes.u16(at + i)

        fun u32(i: Int): Long = bytes.u32(at + i)

        fun f64(i: Int): Double = bytes.f64(at + i)

        /** La cadena `XLUnicodeString`: cuántos caracteres, cómo están escritos y dónde empiezan. */
        fun text(i: Int): String {
            val count = u16(i)
            if (count <= 0) return ""
            return bytes.chars(at + i + 3, count, u8(i + 2) and 1 == 1)
        }

        /** `true` cuando la fórmula no dejó un número sino un texto, un booleano o un error. */
        fun special(): Boolean = u8(12) == 0xFF && u8(13) == 0xFF
    }

    /**
     * El contenedor OLE de un documento de Office: una cabecera de 512 bytes, el archivo partido en
     * sectores, una tabla que encadena los sectores de cada cosa (la FAT) y un directorio que nombra
     * los flujos —acá, uno solo: `Workbook`—. Los flujos de menos de 4 KB no viven en esos sectores
     * sino en un flujo aparte, la «mini cadena», que tiene su propia tabla.
     *
     * Se lee solo lo necesario: la FAT, el directorio y el flujo del libro. Lo que no cuadra —una
     * firma que no es, un sector fuera del archivo, una cadena que se muerde la cola— se corta ahí y
     * el libro queda como ilegible, que es lo que es.
     */
    private class Container(private val bytes: ByteArray) {

        private class Entry(val name: String, val type: Int, val start: Long, val size: Long)

        private val sectorSize: Int
        private val miniSize: Int
        private val cutoff: Int
        private val fat: IntArray
        private val entries: List<Entry>
        private val miniFat: IntArray
        private val miniStream: ByteArray

        init {
            require(bytes.size > HEADER && bytes.u32(0) == CONTAINER)
            val shift = bytes.u16(SECTOR_SHIFT)
            require(shift in MIN_SHIFT..MAX_SHIFT)
            sectorSize = 1 shl shift
            val miniShift = bytes.u16(MINI_SHIFT)
            require(miniShift in 0..MAX_SHIFT)
            miniSize = 1 shl miniShift
            cutoff = bytes.u32(CUTOFF).toInt().coerceAtLeast(0)
            fat = fatTable()
            entries = directory()
            miniFat = miniFatTable()
            val root = entries.firstOrNull { it.type == ROOT }
            miniStream = if (root != null && root.size > 0) {
                sectorBytes(chain(root.start), root.size.toInt())
            } else {
                ByteArray(0)
            }
        }

        /** El contenido de un flujo del documento, o `null` si no está o no se puede leer. */
        fun stream(name: String): ByteArray? {
            val entry = entries.firstOrNull { it.type == STREAM && it.name == name } ?: return null
            if (entry.size <= 0 || entry.size > MAX_STREAM) return null
            val size = entry.size.toInt()
            // Un flujo corto no está en los sectores del archivo sino en la mini cadena.
            if (entry.size < cutoff) return miniBytes(entry, size)
            return sectorBytes(chain(entry.start), size)
        }

        private fun offset(at: Int): Int = (at + 1) * sectorSize

        /** Los sectores de una cadena de la FAT, en orden. Con tope: una cadena no es infinita. */
        private fun chain(start: Long): List<Int> {
            val out = ArrayList<Int>()
            var current = start
            while (current in 0L until END && current < fat.size && out.size < MAX_SECTORS) {
                out += current.toInt()
                current = fat[current.toInt()].toLong()
            }
            return out
        }

        private fun sectorBytes(chain: List<Int>, size: Int): ByteArray {
            // Lo que pide el formato no puede ser más grande que el archivo: si la cabecera o una
            // cadena corrupta declaran un tamaño enorme, no se reserva esa memoria. Una cadena de
            // 200 mil sectores sobre un archivo chico pedía cientos de MB antes de este tope.
            val wanted = minOf(size.coerceAtLeast(0).toLong(), bytes.size.toLong())
            val out = ByteArray(minOf(wanted, chain.size.toLong() * sectorSize).toInt())
            var at = 0
            for (index in chain) {
                val from = offset(index)
                val take = minOf(sectorSize, out.size - at)
                if (take <= 0 || from < 0 || from + take > bytes.size) break
                System.arraycopy(bytes, from, out, at, take)
                at += take
            }
            return out
        }

        /** Un flujo corto, armado con los pedazos de 64 bytes de la mini cadena. */
        private fun miniBytes(entry: Entry, size: Int): ByteArray {
            val out = ByteArray(size)
            var at = 0
            var current = entry.start
            var steps = 0
            while (at < size && current in 0L until END && steps < MAX_SECTORS) {
                val index = current.toInt()
                if (index >= miniFat.size) break
                val from = index * miniSize
                val take = minOf(miniSize, size - at, miniStream.size - from)
                if (take <= 0) break
                System.arraycopy(miniStream, from, out, at, take)
                at += take
                current = miniFat[index].toLong()
                steps++
            }
            return out
        }

        /**
         * La tabla que dice qué sector sigue a cuál. Los primeros 109 vienen en la cabecera y el
         * resto en sectores DIFAT encadenados: así el formato pasa de los 8 MB.
         */
        private fun fatTable(): IntArray {
            val per = sectorSize / 4
            // La tabla no puede tener más entradas FAT que sectores tiene el archivo. Acotar la
            // acumulación contra el tamaño real evita que una cadena DIFAT cíclica o corrupta arme
            // un IntArray gigante (OOM) a partir de un archivo chico.
            val maxSectors = (bytes.size + sectorSize - 1) / sectorSize
            val sectors = ArrayList<Int>()
            for (i in 0 until HEADER_FAT_ENTRIES) {
                if (sectors.size >= maxSectors) break
                val value = bytes.u32(HEADER_FAT + i * 4)
                if (value < 0 || value >= END) break
                sectors += value.toInt()
            }
            var next = bytes.u32(FIRST_DIFAT)
            var steps = 0
            while (next in 0L until END && steps < MAX_SECTORS && sectors.size < maxSectors) {
                val base = offset(next.toInt())
                for (i in 0 until per - 1) {
                    if (sectors.size >= maxSectors) break
                    val value = bytes.u32(base + i * 4)
                    if (value < 0 || value >= END) break
                    sectors += value.toInt()
                }
                next = bytes.u32(base + (per - 1) * 4)
                steps++
            }

            val table = IntArray(sectors.size * per) { FREE }
            for ((n, index) in sectors.withIndex()) {
                val base = offset(index)
                for (i in 0 until per) {
                    val value = bytes.u32(base + i * 4)
                    table[n * per + i] = if (value < 0 || value >= END) FREE else value.toInt()
                }
            }
            return table
        }

        private fun miniFatTable(): IntArray {
            val sectors = chain(bytes.u32(FIRST_MINI_FAT))
            val data = sectorBytes(sectors, sectors.size * sectorSize)
            val out = IntArray(data.size / 4) { FREE }
            for (i in out.indices) {
                val value = data.u32(i * 4)
                out[i] = if (value < 0 || value >= END) FREE else value.toInt()
            }
            return out
        }

        /** Las entradas del directorio que son un flujo o la raíz, con su nombre y dónde empiezan. */
        private fun directory(): List<Entry> {
            val data = sectorBytes(chain(bytes.u32(FIRST_DIR)), MAX_DIRECTORY)
            val out = ArrayList<Entry>()
            var at = 0
            while (at + SIZE_ENTRY <= data.size) {
                val type = data.u8(at + ENTRY_TYPE)
                if (type == ROOT || type == STREAM) {
                    val length = data.u16(at + ENTRY_NAME_LENGTH)
                    val name = if (length in 2..MAX_NAME) {
                        data.chars(at, (length - 2) / 2, wide = true)
                    } else {
                        ""
                    }
                    out += Entry(name, type, data.u32(at + ENTRY_START), data.u32(at + ENTRY_SIZE))
                }
                at += SIZE_ENTRY
            }
            return out
        }
    }

    /** El flujo del libro dentro del contenedor: `Workbook` en BIFF8, `Book` en los anteriores. */
    private const val WORKBOOK = "Workbook"

    /** Los registros del libro. Cada uno se identifica con estos números de dos bytes. */
    private const val BOF = 0x0809
    private const val EOF = 0x000A
    private const val FILEPASS = 0x002F
    private const val BOUNDSHEET = 0x0085
    private const val DATEMODE = 0x0022
    private const val SST = 0x00FC
    private const val CONTINUE = 0x003C
    private const val FORMAT = 0x041E
    private const val XF = 0x00E0
    private const val LABELSST = 0x00FD
    private const val LABEL = 0x0204
    private const val NUMBER = 0x0203
    private const val RK = 0x027E
    private const val MULRK = 0x00BD
    private const val BOOLERR = 0x0205
    private const val FORMULA = 0x0006

    /** La versión que se lee, y el tipo de hoja que interesa en `BOUNDSHEET`. */
    private const val BIFF8 = 0x0600
    private const val WORKSHEET = 0

    /** El largo de la cabecera de un registro: identificador y largo, dos bytes cada uno. */
    private const val HEADER_RECORD = 4

    /** Los bits de la cabecera de un texto: escrito con dos bytes, con formato o con extras. */
    private const val FLAG_DOUBLE = 0x01
    private const val FLAG_EXTRA = 0x04
    private const val FLAG_RICH = 0x08

    /** La máscara que deja los 30 bits altos de un `RK`: los dos bajos son los flags. */
    private const val RK_MASK = -4

    /** Techos: una cartola no trae cien mil textos ni doscientas columnas. */
    private const val MAX_STRINGS = 100_000
    private const val MAX_COLUMNS = 256

    /** La firma del contenedor OLE leída como el número de cuatro bytes que empieza el archivo. */
    private const val CONTAINER = 0xE011CFD0L

    /** Dónde está cada cosa en la cabecera del contenedor. */
    private const val HEADER = 512
    private const val SECTOR_SHIFT = 0x1E
    private const val MINI_SHIFT = 0x20
    private const val FIRST_DIR = 0x30
    private const val CUTOFF = 0x38
    private const val FIRST_MINI_FAT = 0x3C
    private const val FIRST_DIFAT = 0x44
    private const val HEADER_FAT = 0x4C
    private const val HEADER_FAT_ENTRIES = 109

    /** Y en cada entrada del directorio: 128 bytes, con el nombre en los primeros 64. */
    private const val SIZE_ENTRY = 128
    private const val ENTRY_NAME_LENGTH = 0x40
    private const val ENTRY_TYPE = 0x42
    private const val ENTRY_START = 0x74
    private const val ENTRY_SIZE = 0x78
    private const val MAX_NAME = 64
    private const val STREAM = 2
    private const val ROOT = 5

    /** Los tamaños de sector que admite el formato, y el techo de una cadena de sectores. */
    private const val MIN_SHIFT = 7
    private const val MAX_SHIFT = 12
    private const val MAX_SECTORS = 200_000
    private const val MAX_DIRECTORY = 4 * 1024 * 1024
    private const val MAX_STREAM = 8 * 1024 * 1024

    /** En la FAT, `FREE` es «este sector no sigue» y `END` el fin de una cadena. */
    private const val FREE = -1
    private const val END = 0xFFFFFFFEL
}

/*
 * Los números del formato, leídos sin miedo a que el archivo venga cortado: -1 es «no hay» y quien
 * pregunta lo trata como el fin de lo que estaba leyendo. Van fuera del objeto porque las clases de
 * adentro lo necesitan y no tienen al objeto a mano.
 */

private fun ByteArray.u8(at: Int): Int =
    if (at >= 0 && at < size) this[at].toInt() and 0xFF else -1

private fun ByteArray.u16(at: Int): Int {
    val low = u8(at)
    val high = u8(at + 1)
    return if (low < 0 || high < 0) -1 else low or (high shl 8)
}

private fun ByteArray.u32(at: Int): Long {
    val low = u16(at)
    val high = u16(at + 2)
    if (low < 0 || high < 0) return -1
    return (low.toLong() and 0xFFFF) or ((high.toLong() and 0xFFFF) shl 16)
}

private fun ByteArray.f64(at: Int): Double {
    if (at < 0 || at + 8 > size) return Double.NaN
    return java.lang.Double.longBitsToDouble(u32(at) or (u32(at + 4) shl 32))
}

/** Los caracteres de una cadena de Excel: un byte por carácter, o dos si son de doble byte. */
private fun ByteArray.chars(at: Int, count: Int, wide: Boolean): String {
    val out = StringBuilder(count)
    for (index in 0 until count) {
        val value = if (wide) u16(at + index * 2) else u8(at + index)
        if (value < 0) break
        out.append(value.toChar())
    }
    return out.toString()
}
