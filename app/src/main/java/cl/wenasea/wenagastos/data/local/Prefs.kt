package cl.wenasea.wenagastos.data.local

import android.content.Context
import cl.wenasea.wenagastos.data.local.entity.Institution
import cl.wenasea.wenagastos.importexport.StatementTemplate

/**
 * Preferencias que no son datos financieros: el bloqueo al abrir, el modo de color y la fecha del
 * último respaldo. Van en `SharedPreferences` y no en Room a propósito: son de la instalación, no
 * del historial, y no tienen por qué viajar en el respaldo.
 */
object Prefs {

    private const val FILE = "wenagastos.prefs"
    private const val KEY_LOCK = "bloqueo_al_abrir"
    private const val KEY_BACKUP = "ultimo_respaldo"
    private const val KEY_THEME = "tema"
    private const val KEY_STATEMENT = "cartola_"
    private const val KEY_ORDER = "orden_cuentas"

    /**
     * El orden en que el usuario dejó sus cuentas. Es una preferencia de la instalación —vive en
     * el teléfono y no viaja en el respaldo—, así que no toca el esquema ni el `.wena`.
     */
    fun accountOrder(context: Context): List<Long> =
        prefs(context).getString(KEY_ORDER, null)
            ?.split(',')
            ?.mapNotNull { it.toLongOrNull() }
            .orEmpty()

    fun setAccountOrder(context: Context, ids: List<Long>) {
        prefs(context).edit().putString(KEY_ORDER, ids.joinToString(",")).apply()
    }

    fun isLockEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_LOCK, false)

    fun setLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LOCK, enabled).apply()
    }

    /**
     * Modo de color elegido: `"sistema"`, `"claro"` u `"oscuro"`. `null` —lo que no eligió nadie—
     * se lee como automático, el modo del teléfono.
     */
    fun themeKey(context: Context): String? = prefs(context).getString(KEY_THEME, null)

    fun setThemeKey(context: Context, key: String) {
        prefs(context).edit().putString(KEY_THEME, key).apply()
    }

    /**
     * Cuándo se escribió el último `.wena` completo, en milisegundos. `0` cuando nunca hubo uno:
     * el recordatorio del inicio usa la fecha de instalación como punto de partida en ese caso.
     */
    fun lastBackupAt(context: Context): Long = prefs(context).getLong(KEY_BACKUP, 0L)

    fun setLastBackupAt(context: Context, millis: Long) {
        prefs(context).edit().putLong(KEY_BACKUP, millis).apply()
    }

    /**
     * La plantilla con la que se leyó la última cartola de este banco. Va acá y no en Room porque
     * es una preferencia de lectura del archivo, no historia de plata: si se pierde, la próxima
     * importación vuelve a deducir las columnas y nada más.
     */
    fun statementTemplate(context: Context, institution: Institution): String? =
        prefs(context).getString(KEY_STATEMENT + institution.name, null)

    fun setStatementTemplate(context: Context, institution: Institution, template: String) {
        prefs(context).edit().putString(KEY_STATEMENT + institution.name, template).apply()
    }

    /**
     * La plantilla con la que se leyó la última cartola, ya decodificada. [statementTemplate]
     * guarda el JSON en texto; acá se lee y se vuelve a escribir como objeto.
     */
    fun statementTemplateFor(context: Context, institution: Institution): StatementTemplate? =
        statementTemplate(context, institution)?.let(StatementTemplate::fromJson)

    fun rememberStatementTemplate(context: Context, institution: Institution, template: StatementTemplate) {
        setStatementTemplate(context, institution, template.toJson())
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
