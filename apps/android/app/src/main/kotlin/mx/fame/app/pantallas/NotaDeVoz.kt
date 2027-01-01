package mx.fame.app.pantallas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Mensaje
import mx.fame.app.nucleo.minutos

private val SinOir = Color(0xFF25C366); private val Oida = Color(0xFF3BB2F0)

/** Un audio en el chat: play, ondas del sonido de verdad, cuánto dura y su foto con el micrófono (verde sin oír, azul oído). */
@Composable
fun NotaDeVoz(x: Mensaje, tinta: Color, fondo: Color, alTocar: (() -> Unit)?) {
    val f = LocalFame.current; val capas = LocalCapas.current; val n = x.nota ?: return
    val suena = f.sonando == x.id; val corre = suena && !f.notaEnPausa
    var transcribir by remember(x.id) { mutableStateOf(false) }
    DisposableEffect(x.id) { onDispose { if (f.sonando == x.id) f.pararNota() } }
    val punto = if (n.oida) Oida else SinOir
    Column(Modifier.width(262.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).pulsable(.88f, que = if (corre) "Pausar nota de voz" else "Reproducir nota de voz") { if (alTocar != null) alTocar() else f.reproducirNota(x) { capas.avisar(Ico.SONIDO, "Su voz no contesta ahora. Se vuelve a grabar sola en un momento") } }, Alignment.Center) {
                if (corre) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { repeat(2) { Box(Modifier.size(5.dp, 19.dp).background(tinta.copy(alpha = .75f), CircleShape)) } }
                else Icono(Ico.PLAY, tam = 31.dp, tinte = tinta.copy(alpha = .75f), activo = true)
            }
            Column(Modifier.weight(1f)) {
                Canvas(Modifier.padding(top = 5.dp).fillMaxWidth().height(28.dp)) {
                    val p = if (suena) f.avanceNota else 0f; val barras = n.onda.size.takeIf { it > 0 } ?: 40
                    val paso = size.width / barras; val ancho = paso * .56f
                    for (i in 0 until barras) {
                        val alto = (size.height * (n.onda.getOrElse(i) { 0 } / 100f)).coerceAtLeast(ancho) // sin audio todavía: puntos
                        drawRoundRect(tinta.copy(alpha = if (i / barras.toFloat() < p) .72f else .28f), Offset(i * paso + (paso - ancho) / 2, (size.height - alto) / 2), Size(ancho, alto), CornerRadius(ancho))
                    }
                    val r = 6.dp.toPx(); drawCircle(punto, r, Offset(r + (size.width - 2 * r) * p, size.height / 2))
                }
                Texto(when { n.dura == 0 -> "Grabándose…"; suena -> minutos((n.dura * f.avanceNota).toLong()); else -> minutos(maxOf(1_000L, (n.dura + 500L))) }, Modifier.padding(top = 1.dp), Letra.cifras(Letra.nota), tinta.copy(alpha = .62f))
            }
            if (suena) Box(Modifier.size(48.dp), Alignment.Center) {
                Box(Modifier.pulsable(.9f, que = "Cambiar velocidad") { f.otroRitmo() }.background(tinta.copy(alpha = .5f), CircleShape).padding(8.dp, 5.dp)) { Texto(when (f.ritmoNota) { 1f -> "1×"; 1.5f -> "1.5×"; else -> "2×" }, estilo = Letra.nota.copy(fontWeight = FontWeight.Bold), color = fondo, lineas = 1) }
            } else Box(Modifier.size(48.dp)) {
                Avatar(x.de, 46.dp, Modifier.align(Alignment.CenterEnd))
                Box(Modifier.align(Alignment.BottomStart).offset((-3).dp, 1.dp).size(20.dp).background(fondo, CircleShape), Alignment.Center) { Icono(Ico.MICROFONO, tam = 17.dp, tinte = punto, activo = true, grosor = 2.2f) }
            }
        }
        Texto(if (transcribir) "Ocultar transcripción" else "Ver transcripción", Modifier.pulsable(.97f) { transcribir = !transcribir }.padding(8.dp, 5.dp), Letra.nota, tinta.copy(alpha = .62f))
        if (transcribir) Texto(x.texto, Modifier.padding(start = 8.dp, bottom = 4.dp), Letra.menor, tinta)
    }
}
