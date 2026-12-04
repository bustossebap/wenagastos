package cl.wenasea.wenagastos.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import cl.wenasea.wenagastos.R
import cl.wenasea.wenagastos.data.local.entity.Institution

/**
 * La marca de un banco como tecla: el logo se recorta con la misma forma y el mismo borde de 1 dp
 * que [CategoryAvatar], así que en una lista se lee como un sello y no como una calcomanía.
 *
 * Los logos van **empacados** en `res/drawable-nodpi/` y no se descargan nunca: la app no pide
 * `INTERNET`, y una pantalla de saldos tiene que abrir en el metro igual que en la casa. Efectivo
 * y «Otra» no tienen marca, así que siguen con el emoji de [Institution].
 */
@Composable
fun BankLogo(
    institution: Institution,
    colorHex: String,
    modifier: Modifier = Modifier,
    size: Int = 28,
) {
    val logo = institution.logoRes()
    if (logo == null) {
        CategoryAvatar(
            emoji = institution.emoji,
            color = colorHex.asColor(),
            modifier = modifier,
            size = size,
        )
        return
    }
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        Image(
            painter = painterResource(logo),
            contentDescription = institution.label,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * El dibujo de cada institución. `null` es «no hay logo»: quien llama cae al emoji.
 *
 * El tamaño manda: una tecla de 34 dp en una pantalla de 3× pide ~100 px, y un favicon de 16 px
 * se ve como una mancha. Santander, Falabella y MercadoPago van a 144 px y BICE a 128 px (sus
 * `apple-touch-icon` / íconos de app). Itaú (32 px) y Banco de Chile (16 px) son lo más grande
 * que el banco publica, así que se ven algo blandos pero son su marca real.
 *
 * BancoEstado, BCI, Scotiabank y Security **no tienen logo todavía**: sus dominios no exponen
 * favicon y Google devuelve un globo genérico, que se ve peor que la letra. Hasta tener el
 * archivo bueno, esas cuatro quedan con el emoji de la institución. Para agregarlas basta con
 * poner `ic_banco_<banco>.png` en `res/drawable-nodpi/` (≥ 128 px), devolver el `R.drawable`
 * acá y actualizar `BankLogoTest`.
 */
fun Institution.logoRes(): Int? = when (this) {
    Institution.SANTANDER -> R.drawable.ic_banco_santander
    Institution.FALABELLA -> R.drawable.ic_banco_falabella
    Institution.MERCADOPAGO -> R.drawable.ic_banco_mercadopago
    Institution.BANCO_CHILE -> R.drawable.ic_banco_bancochile
    Institution.ITAU -> R.drawable.ic_banco_itau
    Institution.BICE -> R.drawable.ic_banco_bice
    Institution.BANCO_ESTADO,
    Institution.BCI,
    Institution.SCOTIABANK,
    Institution.SECURITY,
    Institution.OTHER,
    -> null
}
