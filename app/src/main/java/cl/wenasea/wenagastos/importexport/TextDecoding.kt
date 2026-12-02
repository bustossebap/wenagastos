package cl.wenasea.wenagastos.importexport

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Decodifica el texto que llegó en bytes, que no siempre declara su codificación.
 *
 * Los bancos mezclan dos: los archivos y PDF modernos escriben UTF-8, pero los viejos imprimen en
 * windows-1252 ("dirección" llega como un solo byte). Se prueba UTF-8 estricto primero —un byte
 * suelto inválido lo delata— y recién entonces se cae a windows-1252, que nunca falla. No se lanza
 * excepción: un archivo raro se lee igual, con los caracteres que se puedan.
 */
internal object TextDecoding {

    private val LATIN: Charset = Charset.forName("windows-1252")

    fun decode(bytes: ByteArray): String = decodeUtf8(bytes) ?: String(bytes, LATIN)

    /** El texto si [bytes] es UTF-8 válido; `null` si no, para que el llamador elija el respaldo. */
    fun decodeUtf8(bytes: ByteArray): String? {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (error: CharacterCodingException) {
            null
        }
    }
}
