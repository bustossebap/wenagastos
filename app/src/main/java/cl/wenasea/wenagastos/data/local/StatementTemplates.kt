package cl.wenasea.wenagastos.data.local

import android.content.Context
import cl.wenasea.wenagastos.data.local.entity.Institution
import cl.wenasea.wenagastos.importexport.StatementTemplate

/**
 * La plantilla con la que se leyó la última cartola de cada banco.
 *
 * Envuelve [Prefs] igual que [BackupStamp]: la plantilla es una preferencia de lectura del
 * archivo, no historia de plata. Existe para que `SettingsViewModel` no guarde un `Context`
 * —el `StaticFieldLeak` de lint— y las preferencias sigan viviendo en un solo lugar.
 */
class StatementTemplates(private val context: Context) {

    /** La plantilla recordada de ese banco, o `null` si todavía no se leyó ninguna cartola suya. */
    fun of(institution: Institution): StatementTemplate? =
        Prefs.statementTemplateFor(context, institution)

    /** Se llama solo con una lectura exitosa: la próxima cartola de ese banco usa esta plantilla. */
    fun remember(institution: Institution, template: StatementTemplate) =
        Prefs.rememberStatementTemplate(context, institution, template)
}
