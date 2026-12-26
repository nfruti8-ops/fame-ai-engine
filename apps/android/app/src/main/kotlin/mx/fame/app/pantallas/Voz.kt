package mx.fame.app.pantallas

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.lia.Oido
import mx.fame.app.nucleo.AYUDA
import mx.fame.app.nucleo.Chat
import mx.fame.app.nucleo.Fame

/** Pide el micrófono solo cuando hace falta y avisa una vez quién escucha. */
@Composable
fun conMicrofono(alTener: () -> Unit): () -> Unit {
    val f = LocalFame.current; val capas = LocalCapas.current; val ctx = LocalContext.current; val hacer by rememberUpdatedState(alTener)
    val pide = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si -> if (si) hacer() else capas.avisar(Ico.MICROFONO, "Sin permiso del micrófono no puedo escucharte") }
    fun seguir() { if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) hacer() else pide.launch(Manifest.permission.RECORD_AUDIO) }
    return {
        val falta = f.oido.let { if (it == null) "La voz no está disponible aquí." else it.falta() }
        if (falta != null) capas.avisar(Ico.MICROFONO, falta)
        else if (f.vida.ajustes.voz.avisado) seguir()
        else capas.dialogo("Antes de hablar") { c ->
            Texto("Antes de hablar", estilo = Letra.titulo, centro = true)
            Texto("Quien convierte tu voz en texto es el reconocimiento de tu teléfono, casi siempre el de Google, y puede enviar el audio a sus servidores. FAME recibe solo el texto y no guarda audio.", Modifier.padding(top = 8.dp, bottom = 20.dp), color = color.suave, centro = true)
            Boton("Entendido", Modifier.fillMaxWidth()) { c.cerrar(); f.ajustar { it.copy(voz = it.voz.copy(avisado = true)) }; seguir() }
            Boton("Ahora no", Modifier.padding(top = 8.dp).fillMaxWidth(), Tono.SUAVE) { c.cerrar() }
        }
    }
}

class Dictado(val oyendo: Boolean, val alTocar: () -> Unit)

/** Dicta en el campo del chat. No manda nada: tú revisas y envías. */
@Composable
fun dictado(texto: TextFieldState, alEmpezar: () -> Unit): Dictado {
    val f = LocalFame.current; val capas = LocalCapas.current; val s = rememberCoroutineScope(); var oyendo by remember { mutableStateOf(false) }
    val empezar = conMicrofono {
        val oido = f.oido ?: return@conMicrofono
        s.launch {
            oyendo = true; alEmpezar(); f.habla?.callar(); val antes = texto.text.toString().trimEnd().let { if (it.isEmpty()) "" else "$it " }
            try { when (val o = oido.escuchar { texto.setTextAndPlaceCursorAtEnd(antes + it) }) { is Oido.Oyo.Texto -> texto.setTextAndPlaceCursorAtEnd(antes + o.t.replaceFirstChar { it.lowercase() }); Oido.Oyo.Nada -> capas.avisar(Ico.MICROFONO, "No escuché nada"); is Oido.Oyo.Fallo -> capas.avisar(Ico.MICROFONO, o.por) } } finally { oyendo = false }
        }
    }
    return Dictado(oyendo) { if (oyendo) f.oido?.parar() else empezar() }
}

private var leyendo: Job? = null
/** Lee en voz alta; si ya estaba leyendo, empieza con lo nuevo. */
fun Capas.leer(f: Fame, t: String) {
    val h = f.habla ?: return; leyendo?.cancel()
    leyendo = CoroutineScope(Dispatchers.Main).launch { val falta = h.falta(); if (falta != null) avisar(Ico.SONIDO, falta) else { val v = f.vida.ajustes.voz; h.decir(t, v.voz, v.velocidad) } }
}

/** Con «leer lo que me escribe» activado, lee cada mensaje que llega con el chat abierto. */
@Composable
fun LeerLoNuevo(c: Chat, desde: Long) {
    val f = LocalFame.current; val u = c.mensajes.lastOrNull(); var dicho by remember { mutableStateOf(desde) }
    LaunchedEffect(u?.id) { if (u == null) return@LaunchedEffect; val nuevos = c.mensajes.filter { !it.mio && !it.esAviso && it.a > dicho }; if (nuevos.isEmpty()) return@LaunchedEffect; dicho = nuevos.last().a; val h = f.habla ?: return@LaunchedEffect; val v = f.vida.ajustes.voz; if (h.falta() == null) nuevos.forEach { h.decir(it.texto, v.voz, v.velocidad) } }
    DisposableEffect(Unit) { onDispose { f.habla?.callar() } }
}

private enum class Fase(val dice: String) { QUIETA("Toca para hablar"), OYENDO("Te escucho"), PENSANDO("Pensando"), HABLANDO("Toca para interrumpir") }

/** Conversación por voz a manos libres: te escucha, contesta el mismo modelo del chat y te lo lee. Todo queda escrito en la conversación. */
@Composable
fun Llamada(slug: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val s = rememberCoroutineScope()
    var fase by remember { mutableStateOf(Fase.QUIETA) }; var dicho by remember { mutableStateOf("") }; var problema by remember { mutableStateOf<String?>(null) }; var vuelta by remember { mutableStateOf<Job?>(null) }
    val falta by produceState<String?>("", f.habla) { value = f.oido?.falta() ?: if (f.habla == null || f.oido == null) "La voz no está disponible aquí." else f.habla!!.falta() }
    fun parar() { vuelta?.cancel(); vuelta = null; f.habla?.callar(); fase = Fase.QUIETA }
    val empezar = conMicrofono {
        val oido = f.oido ?: return@conMicrofono; val habla = f.habla ?: return@conMicrofono
        problema = null; vuelta?.cancel()
        vuelta = s.launch {
            var silencios = 0
            try {
                while (true) {
                    fase = Fase.OYENDO; dicho = ""; taller.vibrar(Toque.LIGERO)
                    val o = oido.escuchar { dicho = it }
                    if (o is Oido.Oyo.Fallo) { problema = o.por; break }
                    if (o !is Oido.Oyo.Texto) { if (++silencios >= 2) { problema = "No escuché nada. Toca cuando quieras seguir."; break }; continue }
                    silencios = 0; dicho = o.t; fase = Fase.PENSANDO
                    val antes = f.chat(slug).mensajes.size
                    if (!f.enviar(slug, o.t)) { problema = "Eso no se puede enviar."; break }
                    val nuevos = f.esperarRespuesta(slug, antes)
                    if (nuevos.any { it.de == AYUDA }) { capas.ayuda(); break }
                    f.fallos[slug]?.let { problema = it }; if (problema != null) break
                    if (f.propuestas[slug] != null) { problema = "Te dejé una tarjeta en el chat para que la confirmes."; }
                    fase = Fase.HABLANDO; val v = f.vida.ajustes.voz
                    for (m in nuevos.filter { !it.esAviso }) { dicho = m.texto; if (!habla.decir(m.texto, v.voz, v.velocidad)) break }
                    if (problema != null) break
                    delay(250)
                }
            } finally { fase = Fase.QUIETA }
        }
    }
    DisposableEffect(slug) { f.abrir(slug); onDispose { f.cerrar(slug); vuelta?.cancel(); f.habla?.callar() } }
    val late = rememberInfiniteTransition(label = "").animateFloat(0f, 1f, infiniteRepeatable(tween(1_100), RepeatMode.Reverse), label = "")
    val blanda = Color(0xFFC0C0C6)
    Box(Modifier.fillMaxSize()) {
        Graffiti(Mezcla.llamada(), Modifier.fillMaxSize(), deriva = true)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { BotonRedondo(Ico.CERRAR, "Terminar", fondo = Color.White.copy(alpha = .14f), tinte = Color.White) { parar(); nav.volver() }; BotonRedondo(Ico.AJUSTES, "Voz", fondo = Color.White.copy(alpha = .14f), tinte = Color.White) { parar(); nav.ir(Ruta.DeLia("voz")) } }
            Spacer(Modifier.weight(1f))
            Box(Modifier.pulsable(.96f, que = fase.dice, activo = falta == null) { when (fase) { Fase.QUIETA -> empezar(); Fase.OYENDO -> f.oido?.parar(); Fase.HABLANDO -> f.habla?.callar(); Fase.PENSANDO -> {} } }, Alignment.Center) {
                Box(Modifier.size(210.dp).graphicsLayer { val k = if (fase == Fase.OYENDO || fase == Fase.HABLANDO) .86f + .14f * late.value else .8f; scaleX = k; scaleY = k; alpha = if (fase == Fase.QUIETA) 0f else .22f }.background(Color.White, CircleShape))
                Avatar(slug, 164.dp, Modifier.aparece(), compartido = Modifier.viaja("a-$slug"))
            }
            Texto(f.nombre(slug), Modifier.padding(top = 18.dp).aparece(1), Letra.titular, Color.White, centro = true)
            AnimatedContent(if (falta?.isNotEmpty() == true) "La voz no está lista" else fase.dice, label = "") { Texto(it, Modifier.padding(top = 6.dp), Letra.subtitulo, Color.White, centro = true) }
            if (fase == Fase.PENSANDO) Box(Modifier.padding(top = 10.dp)) { Puntos(Color.White, 7.dp) }
            Texto(falta?.takeIf { it.isNotEmpty() } ?: problema ?: dicho.ifEmpty { if (fase == Fase.QUIETA) "Hablan a manos libres con la voz de tu teléfono. Lo que se digan queda escrito en el chat." else "" }, Modifier.padding(top = 10.dp).widthIn(max = 320.dp).heightIn(min = 76.dp), Letra.cuerpo, blanda, 5, true)
            Spacer(Modifier.weight(1.2f))
            Row(Modifier.fillMaxWidth().widthIn(max = 460.dp), Arrangement.spacedBy(10.dp)) {
                Boton("Escribirle", Modifier.weight(1f), Tono.VIDRIO, Ico.CHAT) { parar(); nav.volver(); if (nav.actual != Ruta.Charla(slug)) nav.ir(Ruta.Charla(slug)) }
                if (falta == null) Boton(if (vuelta?.isActive == true && fase != Fase.QUIETA) "Pausar" else "Hablar", Modifier.weight(1f), Tono.FUERTE, Ico.MICROFONO) { if (fase == Fase.QUIETA) empezar() else parar() }
            }
        }
    }
}
