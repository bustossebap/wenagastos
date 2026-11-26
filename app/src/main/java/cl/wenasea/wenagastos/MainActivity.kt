package cl.wenasea.wenagastos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cl.wenasea.wenagastos.capture.NotificationAccess
import cl.wenasea.wenagastos.ui.common.LocalContainer
import cl.wenasea.wenagastos.ui.db.DbBrokenScreen
import cl.wenasea.wenagastos.ui.lock.LockScreen
import cl.wenasea.wenagastos.ui.nav.WenagastosNavHost
import cl.wenasea.wenagastos.ui.theme.WenagastosTheme

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        // Primero el idioma y después el modo de color: el segundo copia la configuración del
        // primero, así que el locale no se pierde.
        super.attachBaseContext(AppAppearance.wrap(AppLocale.wrap(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as WenagastosApp).container
        setContent {
            val lock = container.appLock
            val lifecycleOwner = LocalLifecycleOwner.current

            // Al volver de segundo plano (o del selector de archivos) se decide si se pide otra vez.
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> lock.onLeave()
                        Lifecycle.Event.ON_START -> lock.onReturn()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            CompositionLocalProvider(LocalContainer provides container) {
                WenagastosTheme {
                    AskNotificationPermission()
                    val problem = container.dbProblem
                    if (problem != null) {
                        // La base no abre: sin esto cualquier consulta reventaría la app.
                        DbBrokenScreen(
                            problem = problem,
                            onDiscard = container::discardDatabase,
                        )
                    } else if (lock.locked) {
                        // Tapa la app entera: no hay pestañas ni datos detrás de la cortina.
                        LockScreen(onUnlock = lock::unlock)
                    } else {
                        WenagastosNavHost()
                    }
                }
            }
        }
    }
}

/**
 * Pide el permiso de avisos (Android 13 y siguientes) una vez por arranque, y solo a quien ya
 * tiene la captura encendida: es el único caso en que la app tiene algo que avisar, y preguntarlo
 * en el primer arranque, cuando todavía no hay ninguna cuenta ni banco configurado, solo estorba.
 *
 * Si el usuario dice que no, no se insiste: Android deja de mostrar el diálogo tras dos negativas
 * y la captura sigue funcionando en silencio. Se puede volver a conceder en los Ajustes del sistema.
 */
@Composable
private fun AskNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Concedido o no, la captura no depende de esto. */ }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted && NotificationAccess.isEnabled(context)) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
