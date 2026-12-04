package cl.wenasea.wenagastos.capture

import cl.wenasea.wenagastos.data.local.entity.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifParserTest {

    private val postedAt = 1_700_000_000_000L

    private fun parse(
        packageName: String,
        title: String,
        text: String,
        bigText: String? = null,
    ): ParseResult {
        val source = requireNotNull(BankSource.of(packageName)) { "paquete no soportado" }
        return NotifParser.parse(
            RawNotification(
                packageName = packageName,
                title = title,
                text = text,
                bigText = bigText,
                postedAt = postedAt,
            ),
            source,
        )
    }

    private fun parsed(
        packageName: String,
        title: String,
        text: String,
        bigText: String? = null,
    ): ParsedNotification {
        val result = parse(packageName, title, text, bigText)
        assertTrue("se esperaba Parsed y llegó $result", result is ParseResult.Parsed)
        return (result as ParseResult.Parsed).notification
    }

    private fun rejectedReason(
        packageName: String,
        title: String,
        text: String,
    ): String? = (parse(packageName, title, text) as? ParseResult.Rejected)?.reason

    @Test
    fun `compra con tarjeta de debito del Santander`() {
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Compra con tarjeta",
            text = "Compraste $12.500 en LIDER EXPRESS con tu tarjeta de débito " +
                "terminada en 4321. Saldo disponible: $85.000",
        )

        assertEquals(12_500L, n.amount)
        assertEquals(Direction.DEBIT, n.direction)
        assertEquals("LIDER EXPRESS", n.merchant)
        assertTrue(n.merchantFound)
        assertEquals("4321", n.last4)
        assertFalse(n.cardIsCredit)
        assertTrue(n.isConfident)
        assertEquals(postedAt, n.occurredAt)
    }

    @Test
    fun `compra con tarjeta de credito CMR`() {
        val n = parsed(
            packageName = "cl.santander.santanderpasschile",
            title = "CMR",
            text = "Compraste $89.990 en PARIS con tu tarjeta de crédito terminada en 1234.",
        )

        assertEquals(89_990L, n.amount)
        assertEquals("1234", n.last4)
        assertTrue(n.cardIsCredit)
        assertEquals("PARIS", n.merchant)
    }

    // Avisos sintéticos del banco: fijan cómo debe leerse el texto, no afirman que use
    // exactamente estas palabras. `cl.android` es su applicationId real (BANCO_FALABELLA).
    @Test
    fun `compra en Falabella con cupo que no es el monto`() {
        val n = parsed(
            packageName = "cl.android",
            title = "Banco Falabella",
            text = "Realizaste una compra por $45.990 en FALABELLA RETAIL con tu CMR. " +
                "Cupo disponible: $500.000",
        )

        assertEquals(45_990L, n.amount)
        assertEquals(Direction.DEBIT, n.direction)
        assertEquals("FALABELLA RETAIL", n.merchant)
        assertTrue(n.cardIsCredit)
    }

    @Test
    fun `retiro en cajero con la CMR queda como gasto`() {
        val n = parsed(
            packageName = "cl.android",
            title = "Banco Falabella",
            text = "Realizaste un giro por $20.000 en CAJERO AUTOMATICO PROVIDENCIA con tu CMR. " +
                "Cupo disponible: $480.000",
        )

        assertEquals(20_000L, n.amount)
        assertEquals(Direction.DEBIT, n.direction)
        assertEquals("CAJERO AUTOMATICO PROVIDENCIA", n.merchant)
        assertTrue(n.cardIsCredit)
        assertTrue(n.isConfident)
    }

    @Test
    fun `avance en efectivo gana al recibiste que viene despues`() {
        val n = parsed(
            packageName = "cl.android",
            title = "Banco Falabella",
            text = "Avance en efectivo por $50.000 en CAJERO AUTOMATICO. " +
                "Recibiste el dinero en efectivo.",
        )

        assertEquals(50_000L, n.amount)
        assertEquals(Direction.DEBIT, n.direction)
    }

    @Test
    fun `transferencia recibida usa el remitente como comercio`() {
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Transferencia",
            text = "Recibiste una transferencia de JUAN PEREZ por $30.000 en tu Cuenta RUT.",
        )

        assertEquals(30_000L, n.amount)
        assertEquals(Direction.CREDIT, n.direction)
        assertEquals("JUAN PEREZ", n.merchant)
        assertTrue(n.merchantFound)
    }

    @Test
    fun `transferencia enviada queda como gasto`() {
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Transferencia",
            text = "Transferiste $50.000 a MARIA SOTO desde tu cuenta corriente.",
        )

        assertEquals(50_000L, n.amount)
        assertEquals(Direction.DEBIT, n.direction)
        assertEquals("MARIA SOTO", n.merchant)
    }

    @Test
    fun `cobro de MercadoPago sin comercio queda por revisar`() {
        val n = parsed(
            packageName = "com.mercadopago.wallet",
            title = "Mercado Pago",
            text = "Te pagaron $15.000. El dinero ya está disponible en tu cuenta.",
        )

        assertEquals(15_000L, n.amount)
        assertEquals(Direction.CREDIT, n.direction)
        assertFalse(n.merchantFound)
        assertFalse(n.isConfident)
        assertEquals("Movimiento MercadoPago", n.merchant)
    }

    @Test
    fun `Google Wallet en ingles con el comercio en el titulo`() {
        val n = parsed(
            packageName = "com.google.android.apps.walletnfcrel",
            title = "Lider Express",
            text = "You paid CLP 12,500.00 with Visa ••••4321",
        )

        assertEquals(12_500L, n.amount)
        assertEquals(Direction.DEBIT, n.direction)
        assertEquals("Lider Express", n.merchant)
        assertTrue(n.merchantFound)
        assertTrue(n.isConfident)
        assertEquals("4321", n.last4)
    }

    @Test
    fun `Google Wallet en ingles con 'at' en el texto`() {
        val n = parsed(
            packageName = "com.google.android.apps.walletnfcrel",
            title = "Google Wallet",
            text = "You paid CLP 12,500.00 with Visa ••••4321 at LIDER EXPRESS",
        )

        assertEquals("LIDER EXPRESS", n.merchant)
        assertTrue(n.merchantFound)
    }

    @Test
    fun `el texto grande de la notificacion tambien sirve`() {
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Santander",
            text = "Tienes un nuevo movimiento",
            bigText = "Compraste $7.990 en UBER EATS con tu tarjeta terminada en 9988",
        )

        assertEquals(7_990L, n.amount)
        assertEquals("UBER EATS", n.merchant)
        assertEquals("9988", n.last4)
    }

    @Test
    fun `rechaza avisos que no son movimientos`() {
        assertEquals(
            "Aviso no transaccional",
            rejectedReason(
                "cl.santander.smartphone",
                "Seguridad",
                "Tu código de verificación es 123456",
            ),
        )
        assertEquals(
            "Aviso no transaccional",
            rejectedReason(
                "cl.santander.smartphone",
                "Promoción",
                "Gana $50.000 en el sorteo de Santander",
            ),
        )
    }

    @Test
    fun `rechaza la promo de mercado credito que igual trae monto`() {
        // El aviso real del 24-11-2026: se estaba anotando como gasto de $3.000.
        assertEquals(
            "Aviso no transaccional",
            rejectedReason(
                "com.mercadopago.wallet",
                "Mercado Pago",
                "$3.000 de regalo. Compra en Mercado Libre y obtén $3.000 de regalo " +
                    "pagando con Mercado Crédito.",
            ),
        )
    }

    @Test
    fun `rechaza la promo de black friday de mercadopago`() {
        // El aviso real del 30-11-2026: se estaba anotando como gasto de $39.900.
        assertEquals(
            "Aviso no transaccional",
            rejectedReason(
                "com.mercadopago.wallet",
                "Mercado Pago",
                "Black Friday ⚡ Point Smart 2 a $39.900 con 60% OFF. " +
                    "Compra tu máquina aquí 👈",
            ),
        )
    }

    @Test
    fun `rechaza la promo real de Santander de 4000`() {
        // El aviso del 03-12-2026 18:09: se estaba anotando como gasto de $4.000.
        assertEquals(
            "Aviso no transaccional",
            rejectedReason(
                "cl.santander.smartphone",
                "$4.000 para ti y tu amigo",
                "¡Gana hasta $100.000 al mes invitando a tus amigos a abrir su Cuenta " +
                    "Corriente Digital! Revisa cómo hacerlo aquí.",
            ),
        )
    }

    @Test
    fun `rechaza promociones con monto en cualquier banco`() {
        assertEquals(
            "Aviso no transaccional",
            rejectedReason(
                "cl.santander.smartphone",
                "Santander",
                "¡Gana $4.000 de vuelta en tus compras! Válido hasta el 31 de diciembre.",
            ),
        )
        assertEquals(
            "Aviso no transaccional",
            rejectedReason(
                "cl.android",
                "Banco Falabella",
                "Tope de reintegro $5.000 en tus compras con CMR.",
            ),
        )
        assertEquals(
            "Aviso no transaccional",
            rejectedReason(
                "com.mercadopago.wallet",
                "Mercado Pago",
                "Cashback de $2.000 en tu próxima compra.",
            ),
        )
    }

    @Test
    fun `una compra real con marketing al final sigue siendo un gasto`() {
        // «puntos» y «participa» quedan fuera del filtro a propósito: los bancos los pegan al
        // aviso de una compra real, y rechazarla perdería el gasto.
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Compra con tarjeta",
            text = "Compraste $12.500 en LIDER EXPRESS. Acumula puntos con tu tarjeta.",
        )

        assertEquals(12_500L, n.amount)
        assertEquals("LIDER EXPRESS", n.merchant)
    }

    @Test
    fun `una compra en una tienda de regalos sigue siendo un gasto`() {
        // El filtro busca «de regalo», no «regalo»: una tienda con ese nombre es plata que salió.
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Compra con tarjeta",
            text = "Compraste $15.000 en REGALOS EL SOL con tu tarjeta de débito terminada en 4321",
        )

        assertEquals(15_000L, n.amount)
    }

    @Test
    fun `rechaza avisos sin monto en pesos`() {
        assertEquals(
            "Es un saldo, no un movimiento",
            rejectedReason(
                "cl.santander.smartphone",
                "Santander",
                "Tu saldo disponible es $150.000",
            ),
        )
        assertEquals(
            "No encontré un monto en pesos",
            rejectedReason(
                "cl.santander.smartphone",
                "Santander",
                "Compraste US$25,00 en AMAZON PRIME",
            ),
        )
        assertEquals(
            "No encontré un monto en pesos",
            rejectedReason(
                "cl.santander.smartphone",
                "Santander",
                "Tienes un nuevo movimiento",
            ),
        )
    }

    @Test
    fun `rechaza notificaciones vacias`() {
        assertEquals(
            "Notificación sin texto",
            rejectedReason("cl.santander.smartphone", "", ""),
        )
    }

    @Test
    fun `los paquetes desconocidos no son una fuente conocida`() {
        assertNull(BankSource.of("com.whatsapp"))
        assertEquals(BankSource.SANTANDER, BankSource.of("cl.santander.smartphone"))
    }

    @Test
    fun `el banco Falabella se reconoce por su paquete cl android`() {
        // El banco publicó la app con un applicationId que no nombra al banco (framework
        // Technisys): si se cae esta línea, volverá a descartar sus avisos en silencio.
        assertEquals(BankSource.BANCO_FALABELLA, BankSource.of("cl.android"))
        assertEquals("Banco Falabella", BankSource.BANCO_FALABELLA.label)
    }

    @Test
    fun `la app de la tienda Falabella no se lee`() {
        // La tienda (`falabella.com`) avisa compras con CMR, no movimientos de cuenta: se dejó
        // fuera a propósito. El banco sí se lee, aunque su paquete no nombre al banco.
        assertNull(BankSource.of("com.falabella.falabellaApp"))
        assertEquals(BankSource.BANCO_FALABELLA, BankSource.of("cl.android"))
    }

    @Test
    fun `aviso del banco Falabella sin comercio no toma el titulo como comercio`() {
        val n = parsed(
            packageName = "cl.android",
            title = "Banco Falabella",
            text = "Te pagaron $15.000. El dinero ya está disponible en tu cuenta.",
        )

        assertEquals(15_000L, n.amount)
        assertFalse(n.merchantFound)
        assertEquals("Movimiento Banco Falabella", n.merchant)
    }

    @Test
    fun `una transferencia que entra no se marca traspaso hasta ver la otra pata`() {
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Santander",
            text = "El 20-11-2026 08:05:41 se realizó una Transferencia hacia tu cuenta " +
                "000095441483 por $ 40.000. Saludos",
        )

        assertEquals(40_000L, n.amount)
        assertEquals(Direction.CREDIT, n.direction)
        assertEquals("1483", n.last4)
        assertEquals("Transferencia recibida", n.merchant)
        // El banco usa la misma frase si la manda un tercero: ingreso hasta ver la pata que sale.
        assertFalse(n.isTransfer)
        assertTrue(n.incomingTransfer)
        assertTrue(n.isConfident)
    }

    @Test
    fun `el aviso real de una transferencia de un tercero queda como ingreso`() {
        // Texto tal cual llegó de Santander el 04-12-2026: $7.040 de otra persona.
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Santander",
            text = "El 04-12-2026 14:42:49 se realizó una Transferencia hacia tu cuenta " +
                "000093987888 por $ 7.040. Saludos",
        )

        assertEquals(7_040L, n.amount)
        assertEquals(Direction.CREDIT, n.direction)
        assertEquals("7888", n.last4)
        assertFalse(n.isTransfer)
        assertTrue(n.incomingTransfer)
    }

    @Test
    fun `un traspaso desde tu cuenta sale como gasto`() {
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Santander",
            text = "El 20-11-2026 08:08:00 se realizó una Transferencia desde tu cuenta " +
                "000095441483 por $ 22.000.",
        )

        assertEquals(22_000L, n.amount)
        assertEquals(Direction.DEBIT, n.direction)
        assertEquals("1483", n.last4)
        assertTrue(n.isTransfer)
        assertTrue(n.isConfident)
    }

    @Test
    fun `una transferencia a otra persona no es traspaso entre cuentas propias`() {
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Transferencia",
            text = "Transferiste $50.000 a MARIA SOTO",
        )

        assertEquals(Direction.DEBIT, n.direction)
        assertFalse(n.isTransfer)
        assertEquals("MARIA SOTO", n.merchant)
    }

    @Test
    fun `un monto no se confunde con un numero de cuenta`() {
        val n = parsed(
            packageName = "cl.santander.smartphone",
            title = "Santander",
            text = "Compraste $12.500 en JUMBO COSTA con tu cuenta por $ 1.250.000",
        )

        assertNull(n.last4)
        assertEquals(Direction.DEBIT, n.direction)
    }

    @Test
    fun `el push de Falabella que solo trae el monto no inventa un comercio`() {
        val n = parsed(
            packageName = "cl.android",
            title = "Recibiste $12.000",
            text = "Te transfirieron $12.000 a tu Cuenta Banco Falabella 8777. " +
                "¡Ingresa a la App y revisa tus movimientos!",
        )

        assertEquals(12_000L, n.amount)
        assertEquals(Direction.CREDIT, n.direction)
        // "tu Cuenta Banco Falabella 8777" es una frase del aviso, no un comercio.
        assertEquals("Transferencia recibida", n.merchant)
        assertFalse(n.merchantFound)
        assertFalse(n.isConfident)
        assertEquals("8777", n.last4)
    }

    @Test
    fun `el numero corto de la cuenta se lee sin decir terminada en`() {
        val n = parsed(
            packageName = "cl.android",
            title = "Recibiste $12.000",
            text = "Te transfirieron $12.000 a tu Cuenta Banco Falabella 8777",
        )

        assertEquals("8777", n.last4)
    }
}
