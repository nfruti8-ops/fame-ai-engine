package mx.fame.app.pantallas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Entrante
import mx.fame.app.nucleo.Fame
import mx.fame.app.nucleo.Llamadas

object Telefono { val verde = Color(0xFF34C759); val rojo = Color(0xFFFF3B30); val negro = Color(0xFF0B0B0C); val gris = Color(0xFFA7A3A6) }

/** Botón redondo de teléfono: verde contesta, rojo cuelga. */
@Composable
fun BotonDeLlamada(que: String, fondo: Color, tam: Dp, colgar: Boolean = false, icono: Ico = Ico.TELEFONO, debajo: Boolean = false, alTocar: () -> Unit) =
    Column(Modifier.pulsable(.9f, haptica = Toque.MEDIO, que = que, alTocar = alTocar), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(tam).background(fondo, CircleShape), Alignment.Center) { Icono(icono, if (colgar) Modifier.rotate(135f) else Modifier, tam * .46f, Color.White, activo = true, que = if (debajo) null else que) }
        if (debajo) Texto(que, Modifier.padding(top = 4.dp), Letra.nota, Color.White, 1)
    }

/** Solo cita algo que de verdad escribió al avisar que marcaba. */
private fun motivo(f: Fame, e: Entrante): String = f.chat(e.personaje).mensajes.lastOrNull()?.takeIf { it.de == e.personaje && Llamadas.ofrece(it.texto) }?.let { "“${it.texto}”" } ?: "Llamada de voz"

/** Con la app abierta: una pastilla arriba que no tapa lo que estás haciendo. Funciona aunque las notificaciones estén apagadas. */
@Composable
fun BoxScope.AvisoLlamada(nav: Nav) {
    val f = LocalFame.current; val e = f.vida.entrante; val m = motor
    LaunchedEffect(e?.token) { if (e != null) { delay((e.vence - System.currentTimeMillis()).coerceAtLeast(0L)); f.resolver(e.token, false) } }
    var ultima by remember { mutableStateOf(e) }; if (e != null) ultima = e
    val hay = e != null && f.vida.adulto && e.vence > System.currentTimeMillis() && f.motor.existe(e.personaje)
    AnimatedVisibility(hay, Modifier.align(Alignment.TopCenter), enter = slideInVertically(m.resorte(.8f, 380f)) { -it } + fadeIn(m.entra(160)), exit = slideOutVertically(m.entra(240)) { -it } + fadeOut(m.sale())) {
        val x = ultima ?: return@AnimatedVisibility; val forma = RoundedCornerShape(38.dp)
        Row(
            Modifier.statusBarsPadding().padding(10.dp, 8.dp).widthIn(max = 460.dp).fillMaxWidth().flota(forma, 22.dp).clip(forma).background(Telefono.negro).then(if (color.oscuro) Modifier.border(1.dp, Color.White.copy(alpha = .12f), forma) else Modifier).padding(14.dp, 12.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Box { Avatar(x.personaje, 56.dp); Box(Modifier.align(Alignment.TopEnd).size(13.dp).background(Telefono.negro, CircleShape).padding(2.dp).background(Telefono.verde, CircleShape)) }
            Column(Modifier.weight(1f)) {
                Texto(f.nombre(x.personaje), estilo = Letra.subtitulo, color = Color.White, lineas = 1)
                Texto(motivo(f, x), Modifier.padding(top = 1.dp), Letra.nota, Color.White.copy(alpha = .72f), 2)
            }
            BotonDeLlamada("Ignorar", Telefono.rojo, 46.dp, colgar = true, debajo = true) { f.resolver(x.token, false) }
            BotonDeLlamada("Contestar", Telefono.verde, 46.dp, debajo = true) { f.resolver(x.token, true)?.let { nav.ir(Ruta.Llamada(it, true)) } }
        }
    }
}

/** Con el teléfono bloqueado: su foto llena la pantalla y abajo están los tres botones. */
@Composable
fun TimbreLleno(e: Entrante, alContestar: () -> Unit, alIgnorar: () -> Unit, alEscribir: () -> Unit) {
    val f = LocalFame.current; val m = motor
    val late = if (m.quieto) null else rememberInfiniteTransition(label = "").animateFloat(1f, 1.045f, infiniteRepeatable(tween(2_600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "")
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        val forma = RoundedCornerShape(bottomStart = 44.dp, bottomEnd = 44.dp)
        Box(Modifier.weight(1f).fillMaxWidth().clip(forma)) {
            Box(Modifier.fillMaxSize().graphicsLayer { late?.value?.let { scaleX = it; scaleY = it } }) {
                Cara(e.personaje, Modifier.fillMaxSize(), 200) // sale al instante; la grande la tapa en cuanto está
                Nitida(e.personaje)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .28f), .25f to Color.Transparent, .8f to Color.Transparent, 1f to Color.Black.copy(alpha = .3f))))
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).size(120.dp, 5.dp).background(Color.White.copy(alpha = .75f), CircleShape))
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp, 26.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TextoAjustado(f.nombre(e.personaje), estilo = Letra.titulo, color = Color.White)
                TextoAjustado("LLAMADA ENTRANTE", Modifier.padding(top = 3.dp), Letra.menorFuerte, Telefono.verde, 9.sp)
            }
            BotonDeLlamada("Contestar", Telefono.verde, 60.dp, alTocar = alContestar)
            BotonDeLlamada("Rechazar", Telefono.rojo, 60.dp, colgar = true, alTocar = alIgnorar)
            BotonDeLlamada("Mejor escribirle", Telefono.gris, 60.dp, icono = Ico.CHAT, alTocar = alEscribir)
        }
    }
}

/** Su foto en grande, sin fondo mientras se prepara. */
@Composable
private fun Nitida(de: String) {
    val f = LocalFame.current; val a = f.apariencia(de)
    val img by produceState<ImageBitmap?>(null, a.foto, a.retrato) { value = withContext(Dispatchers.Default) { a.foto?.let { Fotos.leer(f.almacen.fotos, it, 1080) } ?: Retratos.dibujar(a.retrato ?: Retratos.de(de), 1080) } }
    img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}
