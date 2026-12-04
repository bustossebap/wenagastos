package cl.wenasea.wenagastos.data.repo

/**
 * Ejecuta un bloque dentro de una transacción de Room: lo que se escribe en bloque se deshace
 * entero si algo falla. Vive acá, y no dentro de un repositorio concreto, porque lo usan varios
 * (importación de cartolas, historial personal y el contenedor de la app).
 */
interface TransactionRunner {
    suspend fun <T> run(block: suspend () -> T): T
}
