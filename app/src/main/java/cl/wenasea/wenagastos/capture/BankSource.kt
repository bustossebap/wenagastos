package cl.wenasea.wenagastos.capture

import cl.wenasea.wenagastos.data.local.entity.Institution

/**
 * Apps cuyas notificaciones sabemos leer.
 *
 * [priority] define qué fuente gana cuando dos llegan por el mismo gasto:
 * el banco (3) manda sobre Google Wallet (1), porque el banco informa la tarjeta usada.
 */
enum class BankSource(
    val label: String,
    val packages: Set<String>,
    val institution: Institution?,
    val priority: Int,
) {
    SANTANDER(
        label = "Santander",
        packages = setOf("cl.santander.smartphone", "cl.santander.santanderpasschile"),
        institution = Institution.SANTANDER,
        priority = 3,
    ),
    // La app de la tienda (`com.falabella.falabellaApp`, label "Falabella") no está en esta
    // lista a propósito: avisa compras con CMR, no movimientos de cuenta, y confundirla con
    // el banco costó un retiro perdido. El banco es BANCO_FALABELLA (`cl.android`).
    BANCO_FALABELLA(
        label = "Banco Falabella",
        // Su applicationId real es `cl.android` (framework Technisys): no dice "falabella",
        // así que sus avisos se descartaban como si vinieran de una app cualquiera.
        packages = setOf("cl.android"),
        institution = Institution.FALABELLA,
        priority = 3,
    ),
    MERCADOPAGO(
        label = "MercadoPago",
        packages = setOf("com.mercadopago.wallet"),
        institution = Institution.MERCADOPAGO,
        priority = 3,
    ),
    TENPO(
        label = "Tenpo",
        packages = setOf("com.krealo.tenpo"),
        institution = Institution.OTHER,
        priority = 3,
    ),
    BANCO_CHILE(
        label = "Banco de Chile",
        packages = setOf("cl.bancochile.mi_banco"),
        institution = Institution.OTHER,
        priority = 3,
    ),
    // MACH (BCI) no tiene app instalada en el teléfono: avisa por correo, y ese correo es la
    // única fuente que dice **quién** envió la plata cuando el banco que la recibe solo publica
    // el número de cuenta. No tiene paquetes a propósito: solo se llega por `MailSource`.
    MACH(
        label = "MACH",
        packages = emptySet(),
        institution = Institution.OTHER,
        priority = 2,
    ),
    // BancoEstado avisa por correo la transferencia que **sale** hacia la cuenta de quien la
    // recibe, que puede estar en otro banco: el correo trae el nombre de quien la mandó y ningún
    // número de cuenta, así que completa un movimiento ya anotado, nunca crea uno. Tampoco tiene
    // paquetes: sus avisos push no se leen hoy.
    BANCO_ESTADO(
        label = "BancoEstado",
        packages = emptySet(),
        institution = Institution.BANCO_ESTADO,
        priority = 2,
    ),
    WALLET(
        label = "Google Wallet",
        packages = setOf("com.google.android.apps.walletnfcrel"),
        institution = null,
        priority = 1,
    ),

    /** Solo para pruebas: `adb shell cmd notification post` postea como `com.android.shell`. */
    SHELL(
        label = "Prueba (adb)",
        packages = setOf("com.android.shell"),
        institution = null,
        priority = 1,
    ),
    ;

    companion object {
        fun of(packageName: String): BankSource? =
            entries.firstOrNull { packageName in it.packages }
    }
}
