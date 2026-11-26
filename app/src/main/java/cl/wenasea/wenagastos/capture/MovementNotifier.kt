package cl.wenasea.wenagastos.capture

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import cl.wenasea.wenagastos.MainActivity
import cl.wenasea.wenagastos.R
import cl.wenasea.wenagastos.data.local.entity.TransactionEntity
import cl.wenasea.wenagastos.data.local.entity.TransactionStatus
import cl.wenasea.wenagastos.data.repo.CategoryRepository
import cl.wenasea.wenagastos.domain.Money

/**
 * Avisa en la barra cuando la captura anota un movimiento sin que el usuario lo pida.
 *
 * Es la confirmación de que el aviso del banco se entendió: sin ella, que la captura dejó de
 * funcionar se descubre días después, mirando la lista. Solo lo llama [CaptureEngine] para los
 * movimientos **nuevos**; lo que el usuario escribe a mano acaba de escribirlo él, y los avisos
 * que solo completan una fila existente no son una novedad.
 *
 * El título es el nombre de la app, no el tipo de movimiento: en la barra este aviso convive con
 * el del banco y con los de las otras apps, y un título como «Gasto anotado» obliga a leer la
 * letra chica para saber quién habla. Lo que importa —comercio, categoría y monto— va en la
 * descripción, con el signo en lugar de las palabras «Gasto»/«Ingreso».
 *
 * El contenido va como [NotificationCompat.VISIBILITY_PRIVATE] con una versión pública genérica
 * («Nuevo movimiento», sin monto). Las dos versiones viajan en el mismo aviso y **el teléfono**
 * elige cuál se ve en la pantalla de bloqueo: desde Android 11 la app no puede fijarlo
 * (`setLockscreenVisibility` no tiene efecto). Con «mostrar contenido sensible» encendido —el
 * ajuste del A34— se lee la línea completa, monto incluido; el texto genérico sale solo cuando el
 * usuario pide ocultar el contenido sensible. Quien quiera el monto fuera de la pantalla de
 * bloqueo apaga esa opción: el aviso no puede hacerlo por él.
 */
class MovementNotifier(
    private val context: Context,
    private val categories: CategoryRepository,
) {

    /**
     * Muestra el aviso del movimiento. Si los avisos están apagados no hace nada: `notify` se
     * descarta en silencio, así que se comprueba antes para no tocar el disco ni crear el canal.
     */
    // `notify` pide POST_NOTIFICATIONS para lint, pero acá ya se preguntó por el permiso: en
    // Android 13+ `areNotificationsEnabled` es `false` mientras no se haya concedido.
    @SuppressLint("MissingPermission")
    suspend fun show(movement: TransactionEntity) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        ensureChannel()

        val category = movement.categoryId?.let { categories.get(it)?.name }
        val detail = movementLine(movement, category)

        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle("Nuevo movimiento")
                    .setContentText("Wenagastos anotó un movimiento")
                    .build(),
            )
            .build()

        // Un id por movimiento: dos compras seguidas se apilan en vez de pisarse.
        manager.notify(movement.id.toInt(), notification)
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Movimientos anotados",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Lo que la captura de avisos del banco anota sola."
            },
        )
    }

    private companion object {
        const val CHANNEL_ID = "movimientos"
    }
}

/**
 * La descripción del aviso: comercio, categoría y monto.
 *
 * El comercio puede faltar —el banco no siempre lo dice— y ahí la línea empieza por la categoría.
 * Un traspaso no lleva categoría a propósito (la plata no se gastó, cambió de cuenta): decir «Sin
 * categoría» sería tratarlo como un gasto sin etiquetar, así que dice «Traspaso».
 */
internal fun movementLine(movement: TransactionEntity, category: String?): String = buildList {
    if (movement.merchantRaw.isNotBlank()) add(movement.merchantRaw)
    add(category ?: if (movement.isTransfer) "Traspaso" else "Sin categoría")
    add(Money.formatSigned(movement.direction, movement.amount))
    if (movement.status != TransactionStatus.CONFIRMED) add(movement.status.label)
}.joinToString(" · ")
