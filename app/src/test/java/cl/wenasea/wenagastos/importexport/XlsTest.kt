package cl.wenasea.wenagastos.importexport

import cl.wenasea.wenagastos.data.local.entity.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * El Excel de antes (.xls) es un contenedor binario, así que la prueba no puede partir de un archivo
 * de texto como las demás: arma el libro byte por byte. Son pocas las piezas que hacen falta —los
 * registros del libro, el contenedor con sus sectores y su directorio— y armarlas acá deja la prueba
 * sin dependencias y con la cartola escrita a la vista, que es lo que se quiere leer.
 */
class XlsTest {

    @Test
    fun `la cartola de cinco columnas se lee como la del xlsx`() {
        val book = XlsBook()
        book.statement(
            listOf(
                listOf("Fecha", "Descripcion", "Cargo", "Abono", "Saldo"),
                listOf("26-11-2026", "TRANSF PAGO TARJETA CMR", "", "$ 415.773", "$840.634"),
                listOf("25-11-2026", "COMPRA LIDER", "$ 60.000", "", "$ 424.861"),
            ),
        )

        // `pad` agrega relleno para que el flujo pase de 4 KB y viaje en los sectores del archivo,
        // que es donde lo guarda Excel con una cartola de verdad.
        val sheet = Xls.sheet(book.build(pad = true))!!

        assertEquals(
            listOf("26-11-2026", "TRANSF PAGO TARJETA CMR", "", "$ 415.773", "$840.634"),
            sheet.rows[1],
        )
        val movements = StatementImport.read(sheet)!!
        assertEquals(2, movements.rows.size)
        assertEquals(0, movements.skipped)
        // El abono es plata que entró, aunque el número venga sin signo.
        assertEquals(Direction.CREDIT, movements.rows[0].direction)
        assertEquals(415_773L, movements.rows[0].amount)
        assertEquals(Direction.DEBIT, movements.rows[1].direction)
        assertEquals(60_000L, movements.rows[1].amount)
        // El corte es el saldo de la fila más nueva que lo trae.
        assertEquals(840_634L, movements.balance)
    }

    @Test
    fun `un libro corto viaja en la mini cadena y se lee igual`() {
        val book = XlsBook()
        book.text(0, 0, "Fecha")
        book.text(0, 1, "Monto")
        book.text(1, 0, "26-11-2026")
        book.text(1, 1, "1.234")

        assertEquals(listOf("26-11-2026", "1.234"), Xls.sheet(book.build())!!.rows[1])
    }

    @Test
    fun `los numeros se entregan como los escribe el banco`() {
        val book = XlsBook()
        book.format(164, "dd-mm-yyyy")
        book.style(0)
        book.style(14)
        book.style(164)

        book.text(0, 0, "Fecha")
        book.text(0, 1, "Cargo")
        // Tres maneras de guardar lo mismo: un decimal de ocho bytes, un `RK` en centavos y una
        // tira de `RK` para varias columnas seguidas.
        book.number(1, 0, 46330.0, style = 1)
        book.number(1, 1, 9_079.0)
        book.rkInt(2, 0, 46330, style = 2)
        book.rkCents(2, 1, 415_773_00)
        book.multiRk(3, 0, listOf(1_234, 56))

        val sheet = Xls.sheet(book.build(pad = true))!!
        assertEquals(listOf("04/11/2026", "9.079"), sheet.rows[1])
        // La fecha del formato propio se escribe igual que la del formato de Excel.
        assertEquals(listOf("04/11/2026", "415.773"), sheet.rows[2])
        assertEquals(listOf("12,34", "0,56"), sheet.rows[3])
    }

    @Test
    fun `un texto con formato no corre a los que siguen`() {
        val book = XlsBook()
        book.text(0, 0, "Fecha")
        book.text(0, 1, "Descripcion")
        book.richText(1, 0, "26-11-2026")
        book.richText(1, 1, "COMPRA LIDER")
        book.text(2, 0, "25-11-2026")
        book.text(2, 1, "OTRA COMPRA")

        val sheet = Xls.sheet(book.build())!!
        assertEquals(listOf("26-11-2026", "COMPRA LIDER"), sheet.rows[1])
        assertEquals(listOf("25-11-2026", "OTRA COMPRA"), sheet.rows[2])
    }

    @Test
    fun `un texto que sigue en otro registro conserva su primer caracter`() {
        val book = XlsBook()
        book.text(0, 0, "Fecha")
        book.text(0, 1, "Descripcion")
        book.text(1, 0, "26-11-2026")
        book.text(1, 1, "COMPRA LIDER")
        book.continueAtFirstChar()

        val sheet = Xls.sheet(book.build())!!
        assertEquals(listOf("26-11-2026", "COMPRA LIDER"), sheet.rows[1])
    }

    @Test
    fun `una celda vacia no corre a las que siguen`() {
        val book = XlsBook()
        book.text(0, 0, "Fecha")
        book.text(0, 1, "Descripcion")
        book.text(0, 3, "Monto")
        book.text(1, 0, "26-11-2026")
        book.text(1, 1, "COMPRA LIDER")
        // La columna 2 no viene: el monto sigue en la suya y la descripción no se corre.
        book.rkCents(1, 3, 907_900)

        assertEquals(listOf("26-11-2026", "COMPRA LIDER", "", "9.079"), Xls.sheet(book.build())!!.rows[1])
    }

    @Test
    fun `un libro con contraseña o de una version anterior no devuelve filas`() {
        val locked = XlsBook()
        locked.password()
        locked.text(0, 0, "Fecha")
        assertNull(Xls.sheet(locked.build()))

        val old = XlsBook()
        old.version(0x0500)
        old.text(0, 0, "Fecha")
        assertNull(Xls.sheet(old.build()))

        assertNull(Xls.sheet(ByteArray(0)))
        assertNull(Xls.sheet("no es un excel viejo".toByteArray()))
    }
}

/*
 * El libro de prueba, escrito a mano: los registros del libro, el contenedor con sus sectores y su
 * directorio. Un `.xls` de verdad trae además fuentes, paletas y celdas de relleno; acá solo va lo
 * que la lectura necesita ver.
 */

private const val SECTOR = 512
private const val MINI = 64
private const val SHEET_NAME = "Page 1"

/** Los valores especiales de una tabla de sectores, como los lee el formato: enteros negativos. */
private const val FREE_SECTOR = -1
private const val END_SECTOR = -2
private const val FAT_SECTOR = -3

private val SIGNATURE = byteArrayOf(
    0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
    0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte(),
)

private class XlsBook {

    private val strings = ArrayList<ByteArray>()
    private val styles = ArrayList<Int>()
    private val formats = LinkedHashMap<Int, String>()
    private val cells = ArrayList<ByteArray>()
    private var biff = 0x0600
    private var locked = false
    private var splitFirstChar = false

    /** El formato del libro: 0x0600 es BIFF8 y 0x0500 el de Excel 95, que no se lee. */
    fun version(value: Int) {
        biff = value
    }

    /** Un libro con contraseña guarda `FILEPASS` y nada más se puede leer. */
    fun password() {
        locked = true
    }

    /** Un formato de número propio, como el `dd-mm-yyyy` con que los bancos escriben la fecha. */
    fun format(id: Int, code: String) {
        formats[id] = code
    }

    /** Un estilo de celda: su posición en la lista es el número que citan las celdas. */
    fun style(numberFormat: Int) {
        styles += numberFormat
    }

    fun text(row: Int, column: Int, value: String, style: Int = 0) {
        strings += string(value)
        cells += record(LABELSST, u16(row), u16(column), u16(style), u32(strings.size - 1))
    }

    /** Un texto con un formato aplicado: la tabla de formatos viaja después de los caracteres. */
    fun richText(row: Int, column: Int, value: String, style: Int = 0) {
        strings += string(value, rich = true)
        cells += record(LABELSST, u16(row), u16(column), u16(style), u32(strings.size - 1))
    }

    /** Parte el primer texto justo al empezar sus caracteres, como un `CONTINUE` de Excel. */
    fun continueAtFirstChar() {
        splitFirstChar = true
    }

    fun number(row: Int, column: Int, value: Double, style: Int = 0) {
        cells += record(NUMBER, u16(row), u16(column), u16(style), f64(value))
    }

    /** Un `RK` en centavos: los dos bits bajos dicen que va dividido por 100. */
    fun rkCents(row: Int, column: Int, cents: Int, style: Int = 0) {
        cells += record(RK, u16(row), u16(column), u16(style), u32((cents shl 2) or 3))
    }

    /** Un `RK` entero, que es como Excel guarda una fecha: el número de días y nada más. */
    fun rkInt(row: Int, column: Int, value: Int, style: Int = 0) {
        cells += record(RK, u16(row), u16(column), u16(style), u32((value shl 2) or 2))
    }

    /** Varios `RK` seguidos en una fila: la manera barata de guardar una fila de montos. */
    fun multiRk(row: Int, from: Int, cents: List<Int>, style: Int = 0) {
        val body = ArrayList<ByteArray>()
        body += u16(row)
        body += u16(from)
        for (value in cents) {
            body += u16(style)
            body += u32((value shl 2) or 3)
        }
        body += u16(from + cents.size - 1)
        cells += record(MULRK, *body.toTypedArray())
    }

    /** Una cartola escrita como texto, celda por celda, salteando las que vienen vacías. */
    fun statement(rows: List<List<String>>) {
        for ((row, line) in rows.withIndex()) {
            for ((column, cell) in line.withIndex()) if (cell.isNotEmpty()) text(row, column, cell)
        }
    }

    /**
     * [pad] agrega un registro largo que ningún lector conoce: Excel lo usa para crecer y acá sirve
     * para que el libro pase de 4 KB y se guarde en los sectores del archivo, como una cartola de
     * verdad, en vez de en la mini cadena de los flujos chicos.
     */
    fun build(pad: Boolean = false): ByteArray {
        val globals = ArrayList<ByteArray>()
        globals += record(BOF, u16(biff), u16(0x0005), u16(0), u16(0), u32(0))
        if (locked) globals += record(FILEPASS, u16(0), u16(0))
        // El índice de la hoja se arma al final: primero hay que saber dónde termina esta parte.
        val index = globals.size
        globals += boundsheet(0)
        for ((id, code) in formats) globals += record(FORMAT, u16(id), string(code))
        for (numberFormat in styles) globals += record(XF, u16(0), u16(numberFormat), ByteArray(16))
        globals += sst()
        globals += record(EOF)
        globals[index] = boundsheet(globals.sumOf { it.size })

        val sheet = ArrayList<ByteArray>()
        sheet += record(BOF, u16(biff), u16(0x0010), u16(0), u16(0), u32(0))
        if (pad) sheet += record(0x0888, ByteArray(4096))
        sheet += cells
        sheet += record(EOF)

        return container((globals + sheet).join())
    }

    private fun boundsheet(at: Int): ByteArray = record(
        BOUNDSHEET,
        u32(at),
        u8(0),
        u8(0),
        u8(SHEET_NAME.length),
        u8(0),
        SHEET_NAME.toByteArray(Charsets.ISO_8859_1),
    )

    private fun sst(): ByteArray {
        if (splitFirstChar && strings.isNotEmpty()) {
            // La cabecera del primer texto queda en el `SST` y sus caracteres en el `CONTINUE`,
            // que empieza con el byte de flags de la continuación.
            val first = strings.first()
            val header = first.copyOfRange(0, 3)
            val chars = first.copyOfRange(3, first.size)
            val rest = strings.drop(1).join()
            return record(SST, u32(strings.size), u32(strings.size), header) +
                record(CONTINUE, u8(0) + chars + rest)
        }
        return record(SST, u32(strings.size), u32(strings.size), strings.join())
    }
}

/**
 * Una cadena de Excel: cuántos caracteres, cómo están escritos, la tabla de formatos si la hay y
 * los caracteres. En BIFF8 los caracteres van antes de la tabla de formatos.
 */
private fun string(value: String, rich: Boolean = false): ByteArray {
    val wide = value.any { it.code > 0xFF }
    val flags = (if (wide) 1 else 0) or (if (rich) 0x08 else 0)
    val chars = if (wide) {
        value.flatMap { listOf((it.code and 0xFF).toByte(), (it.code shr 8 and 0xFF).toByte()) }
    } else {
        value.map { it.code.toByte() }
    }
    val header = u16(value.length) + u8(flags) + if (rich) u16(1) else ByteArray(0)
    val runs = if (rich) u32(0) else ByteArray(0)
    return header + chars.toByteArray() + runs
}

/**
 * El contenedor OLE: cabecera, tabla de sectores, directorio y el flujo del libro. Un flujo de menos
 * de 4 KB viaja en la mini cadena, igual que en un archivo de verdad.
 */
private fun container(stream: ByteArray): ByteArray {
    val mini = stream.size < 4096
    val chunks = if (mini) (stream.size + MINI - 1) / MINI else 0
    val dataBytes = if (mini) chunks * MINI else stream.size
    // 0 = tabla de sectores, 1 = directorio, 2 = tabla de la mini cadena y después los datos.
    val dataAt = if (mini) 3 else 2
    val count = (dataBytes + SECTOR - 1) / SECTOR

    val fat = IntArray(SECTOR / 4) { FREE_SECTOR }
    fat[0] = FAT_SECTOR
    fat[1] = END_SECTOR
    if (mini) fat[2] = END_SECTOR
    for (i in 0 until count) fat[dataAt + i] = if (i == count - 1) END_SECTOR else dataAt + i + 1

    val parts = ArrayList<ByteArray>()
    parts += header(dir = 1, miniFat = if (mini) 2 else END_SECTOR, miniFatSectors = if (mini) 1 else 0)
    parts += ints(fat)
    parts += directory(mini, dataAt, dataBytes, stream.size)
    if (mini) parts += ints(IntArray(SECTOR / 4) { miniChain(it, chunks) })
    parts += (if (mini) stream.copyOf(chunks * MINI) else stream).copyOf(count * SECTOR)
    return parts.join()
}

private fun miniChain(index: Int, chunks: Int): Int = when {
    index < chunks - 1 -> index + 1
    index == chunks - 1 -> END_SECTOR
    else -> FREE_SECTOR
}

private fun header(dir: Int, miniFat: Int, miniFatSectors: Int): ByteArray {
    val out = ByteArray(SECTOR)
    put(out, 0, SIGNATURE)
    put(out, 0x18, u16(0x3E)) // versión menor
    put(out, 0x1A, u16(3)) // versión mayor
    put(out, 0x1C, u16(0xFFFE)) // los números van al revés
    put(out, 0x1E, u16(9)) // sectores de 512 bytes
    put(out, 0x20, u16(6)) // pedazos de 64 en la mini cadena
    put(out, 0x2C, u32(1)) // un solo sector de tabla
    put(out, 0x30, u32(dir))
    put(out, 0x38, u32(4096)) // debajo de esto el flujo va a la mini cadena
    put(out, 0x3C, u32(miniFat))
    put(out, 0x40, u32(miniFatSectors))
    put(out, 0x44, u32(END_SECTOR)) // sin sectores DIFAT: el archivo es chico
    for (i in 0 until 109) put(out, 0x4C + i * 4, u32(if (i == 0) 0 else FREE_SECTOR))
    return out
}

private fun directory(mini: Boolean, dataAt: Int, dataBytes: Int, size: Int): ByteArray {
    val out = ByteArray(SECTOR)
    val root = entry(
        name = "Root Entry",
        type = 5,
        child = 1,
        start = if (mini) dataAt else END_SECTOR,
        size = if (mini) dataBytes else 0,
    )
    val book = entry(
        name = "Workbook",
        type = 2,
        child = FREE_SECTOR,
        start = if (mini) 0 else dataAt,
        size = size,
    )
    put(out, 0, root)
    put(out, 128, book)
    return out
}

private fun entry(name: String, type: Int, child: Int, start: Int, size: Int): ByteArray {
    val out = ByteArray(128)
    val chars = name.toByteArray(Charsets.UTF_16LE)
    put(out, 0, chars)
    put(out, 0x40, u16(chars.size + 2)) // el nombre y su terminador
    out[0x42] = type.toByte()
    out[0x43] = 1 // negro: el único color que importa
    put(out, 0x44, u32(FREE_SECTOR))
    put(out, 0x48, u32(FREE_SECTOR))
    put(out, 0x4C, u32(child))
    put(out, 0x74, u32(start))
    put(out, 0x78, u32(size))
    return out
}

private fun record(id: Int, vararg parts: ByteArray): ByteArray {
    val body = parts.toList().join()
    return u16(id) + u16(body.size) + body
}

private fun ints(values: IntArray): ByteArray {
    val out = ByteArray(values.size * 4)
    for ((index, value) in values.withIndex()) put(out, index * 4, u32(value))
    return out
}

private fun put(target: ByteArray, at: Int, bytes: ByteArray) {
    System.arraycopy(bytes, 0, target, at, bytes.size)
}

private fun List<ByteArray>.join(): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    for (part in this) out.write(part)
    return out.toByteArray()
}

private fun u8(value: Int): ByteArray = byteArrayOf(value.toByte())

private fun u16(value: Int): ByteArray =
    byteArrayOf((value and 0xFF).toByte(), ((value shr 8) and 0xFF).toByte())

private fun u32(value: Int): ByteArray = byteArrayOf(
    (value and 0xFF).toByte(),
    ((value shr 8) and 0xFF).toByte(),
    ((value shr 16) and 0xFF).toByte(),
    ((value shr 24) and 0xFF).toByte(),
)

private fun f64(value: Double): ByteArray {
    val bits = java.lang.Double.doubleToLongBits(value)
    return ByteArray(8) { (bits shr (it * 8)).toByte() }
}

/* Los números de los registros, iguales a los que lee `Xls`. */
private const val BOF = 0x0809
private const val EOF = 0x000A
private const val FILEPASS = 0x002F
private const val BOUNDSHEET = 0x0085
private const val SST = 0x00FC
private const val CONTINUE = 0x003C
private const val FORMAT = 0x041E
private const val XF = 0x00E0
private const val LABELSST = 0x00FD
private const val NUMBER = 0x0203
private const val RK = 0x027E
private const val MULRK = 0x00BD
