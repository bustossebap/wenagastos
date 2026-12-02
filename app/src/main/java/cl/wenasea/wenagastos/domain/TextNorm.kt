package cl.wenasea.wenagastos.domain

import java.text.Normalizer

/** Utilidades para comparar texto de notificaciones sin depender de tildes ni mayúsculas. */
object TextNorm {

    private val MARKS = Regex("\\p{Mn}+")
    private val SPACES = Regex("\\s+")
    private val NON_ALNUM = Regex("[^a-z0-9 ]")

    /** Minúsculas, sin tildes, sin espacios dobles. */
    fun plain(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return decomposed.replace(MARKS, "")
            .lowercase()
            .replace('\u00A0', ' ')
            .replace(SPACES, " ")
            .trim()
    }

    /** Igual que [plain] pero además deja solo letras, dígitos y espacios. */
    fun key(text: String): String = plain(text)
        .replace(NON_ALNUM, " ")
        .replace(SPACES, " ")
        .trim()
}
