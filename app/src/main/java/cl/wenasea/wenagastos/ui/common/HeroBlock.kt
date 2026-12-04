package cl.wenasea.wenagastos.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cl.wenasea.wenagastos.ui.theme.HeroAmount
import cl.wenasea.wenagastos.ui.theme.Wena

/**
 * Bloque protagonista: marino, cifra en VG5000 al trigo y borde superior rasgado, como las bandas
 * de la portada del manual. El rasgado se dibuja una sola vez por pantalla — aquí, en Inicio — y no
 * se repite en tarjetas normales.
 *
 * @param label el rótulo chico de arriba ("Gastos del mes").
 * @param amount el monto ya formateado con [cl.wenasea.wenagastos.domain.Money.format].
 * @param stats pares rótulo/valor que van en la línea de abajo; vacío = sin línea.
 * @param verde pide el verde del manual (Salvia `#73B193`) en vez del marino, como el bloque de
 *   *Gastos del mes* en Inicio. Solo cambia en tema claro: en oscuro el salvia está medido para
 *   papel y sobre la noche no alcanza AA, así que el bloque sigue en `MarinoAlto`. Sobre el verde
 *   el rótulo y los valores van en **tinta** (5,08:1, AA) y la cifra grande en **marino**
 *   (4,39:1, suficiente para texto grande); en crema no alcanzaría ni para la cifra (2,17:1).
 *   El rótulo y los valores van a opacidad plena porque cualquier velo los deja bajo AA.
 */
@Composable
fun HeroBlock(
    label: String,
    amount: String,
    modifier: Modifier = Modifier,
    stats: List<Pair<String, String>> = emptyList(),
    verde: Boolean = false,
) {
    val paleta = Wena.paleta
    val enVerde = verde && !paleta.esOscuro
    val fondo = if (enVerde) paleta.salvia else paleta.heroFondo
    // Sobre salvia el marino se queda en 4,39:1: alcanza para la cifra grande, no para el rótulo
    // ni los valores chicos, que van en tinta (5,08:1).
    val texto = if (enVerde) paleta.texto else paleta.heroTexto
    val cifra = if (enVerde) paleta.marino else paleta.heroCifra
    // El velo del rótulo es lo que da jerarquía sobre el marino; sobre el verde se come el
    // contraste, así que ahí va pleno.
    val opacidad = if (enVerde) 1f else 0.8f
    val rasgado = 7.dp
    // Una vuelta cada 9 segundos: se mueve lo justo para notarse sin distraer.
    val vaiven = rememberInfiniteTransition(label = "rasgado")
    val fase by vaiven.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9_000, easing = LinearEasing),
        ),
        label = "fase",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
            .background(fondo),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = rasgado + 12.dp, bottom = 18.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = texto.copy(alpha = opacidad),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = amount,
                style = HeroAmount,
                color = cifra,
                maxLines = 1,
                softWrap = false,
            )
            if (stats.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    stats.forEach { (statLabel, statValue) ->
                        HeroStat(
                            label = statLabel,
                            value = statValue,
                            texto = texto,
                            opacidad = opacidad,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        TornTopEdge(
            // El primer tono del degradé, no el plano: el borde tiene que leerse como un recorte
            // del bloque, no como una franja encima del papel.
            color = paleta.papel,
            height = rasgado,
            progress = fase,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun HeroStat(
    label: String,
    value: String,
    texto: Color,
    opacidad: Float,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = texto.copy(alpha = opacidad),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = texto,
        )
    }
}

/*
 * Perfil del rasgado, en fracciones de la altura del borde. Es fijo — no aleatorio — para que el
 * borde no cambie de forma entre recomposiciones ni entre pantallas. Los extremos quedan en la
 * mitad para que las esquinas no se coman el bloque con una diagonal larga.
 */
private val PerfilRasgado = floatArrayOf(
    0.55f, 0.12f, 0.62f, 0.34f, 0.06f, 0.48f, 0.20f, 0.68f,
    0.30f, 0.04f, 0.54f, 0.24f, 0.72f, 0.18f, 0.58f,
)

/**
 * Pinta el papel del fondo sobre la franja de arriba del bloque con un borde inferior irregular:
 * el bloque queda como una banda arrancada.
 *
 * [progress] (0 a 2π) hace que el perfil **recorra** la franja: las mismas crestas, corridas un
 * poco, como si el papel se acomodara. Se mueve en horizontal a propósito: un vaivén vertical del
 * tamaño que se veía antes (`height * 0.8f`) no cabe en la franja, y lo que no cabe el `Canvas` lo
 * corta en recto contra el techo. Desplazando el perfil, todas las alturas siguen entre 0 y
 * `height` y no hay nada que recortar.
 */
@Composable
fun TornTopEdge(
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
    progress: Float = 0f,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val puntos = PerfilRasgado.size
        // El perfil se repite en ciclo, así que se puede muestrear en cualquier punto de la vuelta.
        fun perfil(t: Float): Float {
            val x = ((t % 1f) + 1f) % 1f * puntos
            val i = x.toInt() % puntos
            val resto = x - x.toInt()
            val a = PerfilRasgado[i]
            val b = PerfilRasgado[(i + 1) % puntos]
            return a + (b - a) * resto
        }

        val vuelta = (progress / (2 * Math.PI)).toFloat()
        val muestras = 48
        val ys = FloatArray(muestras + 1) { k -> perfil(k.toFloat() / muestras + vuelta) }

        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height * ys[muestras])
            for (k in muestras - 1 downTo 0) {
                val xk = size.width * k / muestras
                val xk1 = size.width * (k + 1) / muestras
                // Curva suave: el punto muestreado hace de control y el destino es el punto medio
                // entre dos muestras. Como todas las alturas están en [0, height], la curva también.
                quadraticTo(
                    x1 = xk1,
                    y1 = size.height * ys[k + 1],
                    x2 = (xk + xk1) / 2f,
                    y2 = size.height * (ys[k] + ys[k + 1]) / 2f,
                )
            }
            lineTo(0f, size.height * ys[0])
            close()
        }
        drawPath(path, color)
    }
}
