package mx.fame.app.pantallas

import android.Manifest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.isActive
import kotlinx.coroutines.CancellationException
import mx.fame.app.nucleo.Fallo
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import mx.fame.app.nucleo.Calidad
import mx.fame.app.nucleo.minutos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.lia.Oido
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
    LaunchedEffect(u?.id) { if (u == null) return@LaunchedEffect; val nuevos = c.mensajes.filter { !it.mio && !it.esAviso && it.nota == null && it.a > dicho }; if (nuevos.isEmpty()) return@LaunchedEffect; dicho = nuevos.last().a; val h = f.habla ?: return@LaunchedEffect; val v = f.vida.ajustes.voz; if (h.falta() == null) nuevos.forEach { h.decir(it.texto, v.voz, v.velocidad) } }
    DisposableEffect(Unit) { onDispose { f.habla?.callar() } }
}

private enum class Fase(val dice: String) { QUIETA("Toca para hablar"), OYENDO("Te escucho"), PENSANDO("Pensando · Toca para interrumpir"), HABLANDO("Toca para interrumpir") }

/** Conversación por voz a manos libres: te escucha, contesta el mismo modelo del chat y te lo lee. Cada personaje mantiene aparte los turnos de voz. */
@Composable
fun Llamada(slug: String, entrante: Boolean = false) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val s = rememberCoroutineScope()
    var fase by remember { mutableStateOf(Fase.QUIETA) }; var dicho by remember { mutableStateOf("") }; var problema by remember { mutableStateOf<String?>(null) }; var vuelta by remember { mutableStateOf<Job?>(null) }
    var respaldo by remember { mutableStateOf(false) }
    var saludar by remember(slug) { mutableStateOf(entrante) }
    val viva = remember(f, slug) {
        f.vozEnVivo(slug) { frase, local ->
            fase = Fase.HABLANDO
            dicho = frase; respaldo = local
        }
    }
    val falta by produceState<String?>("", viva) {
        value = f.oido?.falta() ?: if (f.oido == null) "La voz no está disponible aquí." else viva.falta()
    }
    fun parar() { vuelta?.cancel(); vuelta = null; viva.soltar(); fase = Fase.QUIETA; dicho = "" }
    val empezar = conMicrofono {
        val oido = f.oido ?: return@conMicrofono
        problema = null; vuelta?.cancel()
        vuelta = s.launch {
            val prioridad = launch {
                while (isActive) { f.preparar(); delay(95_000) }
            }
            var silencios = 0; viva.abrirLlamada(f.vida.ajustes.voz.ambiente)
            try {
                launch { if (saludar) delay(4_000); f.prepararReacciones() }
                if (saludar) {
                    saludar = false
                    fase = Fase.PENSANDO
                    f.saludar(slug, viva)
                    delay(260)
                }
                while (isActive) {
                    fase = Fase.OYENDO; dicho = ""; taller.vibrar(Toque.LIGERO); f.leerAntes(slug)
                    var callado: Job? = null
                    val o = try {
                        oido.escuchar { t ->
                            dicho = t; callado?.cancel()
                            callado = launch { delay(320); f.adivinar(slug, t, viva); delay(880); oido.parar() }
                        }
                    } finally { callado?.cancel() }
                    if (o is Oido.Oyo.Fallo) { problema = o.por; break }
                    if (o !is Oido.Oyo.Texto) f.soltarAdivinada()
                    if (o !is Oido.Oyo.Texto) { if (++silencios >= 2) { problema = "No escuché nada. Toca cuando quieras seguir."; break }; continue }
                    silencios = 0; dicho = o.t; fase = Fase.PENSANDO
                    val seguir = f.llamarLia(o.t, viva, { capas.ayuda() }, {
                        fase = Fase.PENSANDO; dicho = ""
                    }, slug)
                    if (!seguir) break
                    if (f.propuestas[slug] != null) {
                        problema = "Hay una tarea por confirmar en el chat."
                        break
                    }
                    delay(120)
                }
            } catch (e: CancellationException) { throw e }
              catch (e: Fallo) { problema = e.message }
              catch (_: Exception) { problema = "No se pudo continuar. Toca para volver a intentarlo." }
              finally {
                prioridad.cancel(); f.soltarAdivinada()
                if (isActive) { fase = Fase.QUIETA; viva.soltar() }
            }
        }
    }
    val vida = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(slug, vida) {
        f.pararNota(); f.enLlamada = slug; f.abrir(slug); f.leerAntes(slug)
        val ciclo = LifecycleEventObserver { _, evento -> if (evento == Lifecycle.Event.ON_STOP) parar() }
        vida.addObserver(ciclo)
        onDispose { vida.removeObserver(ciclo); f.cerrar(slug); f.enLlamada = null; parar() }
    }
    LaunchedEffect(falta) {
        if (saludar && falta == null && vida.currentState.isAtLeast(Lifecycle.State.STARTED)) empezar()
    }
    var desde by remember(slug) { mutableStateOf<Long?>(null) }; var ahora by remember { mutableLongStateOf(0L) }
    LaunchedEffect(fase) { if (fase != Fase.QUIETA && desde == null) { desde = System.currentTimeMillis(); ahora = desde!! } }
    LaunchedEffect(desde) { while (desde != null) { ahora = System.currentTimeMillis(); delay(500) } }
    val activa = fase != Fase.QUIETA
    val escribir = { parar(); nav.volver(); if (nav.actual != Ruta.Charla(slug)) nav.ir(Ruta.Charla(slug)) }
    Column(Modifier.fillMaxSize().background(color.fondo).statusBarsPadding().navigationBarsPadding().padding(18.dp, 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f).widthIn(max = 480.dp).fillMaxWidth()) {
            val cara = minOf(168.dp, maxHeight * .27f)
            Resplandor(Modifier.fillMaxSize())
            BotonRedondo(Ico.AJUSTES, "Voz", Modifier.align(Alignment.TopEnd).padding(21.dp), 40.dp, Color.White.copy(alpha = .22f), Color.White) { parar(); nav.ir(Ruta.DeLia("voz")) }
            Column(Modifier.fillMaxSize().padding(26.dp, 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TextoAjustado(f.nombre(slug), Modifier.padding(horizontal = 44.dp).aparece(1), Letra.titulo, Azul.tinta)
                Texto(desde?.let { minutos(ahora - it) } ?: "Llamada de voz", Modifier.padding(top = 2.dp), Letra.cifras(Letra.subtitulo), Azul.tinta.copy(alpha = .72f), 1)
                Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp), Alignment.Center) {
                    val t = falta?.takeIf { it.isNotEmpty() } ?: problema ?: when { dicho.isNotEmpty() -> if (fase == Fase.HABLANDO) "“$dicho”" else dicho; activa -> ""; else -> "Toca su foto para hablar. Lo que digan no se mezcla con el chat." }
                    if (t.isNotEmpty()) BasicText(t, Modifier.fillMaxWidth().aparece(0, 8.dp, if (fase == Fase.OYENDO) fase else t), Letra.titulo.copy(color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight(600), lineHeight = 1.24.em), overflow = TextOverflow.Ellipsis, maxLines = 7, autoSize = TextAutoSize.StepBased(14.sp, 25.sp, 1.sp))
                    else if (fase == Fase.PENSANDO) Puntos(Color.White, 9.dp)
                }
                Box(Modifier.pulsable(.96f, que = if (falta?.isNotEmpty() == true) "La voz no está lista" else fase.dice, activo = falta == null) { when (fase) { Fase.QUIETA -> empezar(); Fase.OYENDO -> f.oido?.parar(); Fase.HABLANDO, Fase.PENSANDO -> { parar(); empezar() } } }, Alignment.Center) {
                    Esfera(cara, fase == Fase.HABLANDO || fase == Fase.OYENDO, if (fase == Fase.HABLANDO) 620 else 1_300)
                    Avatar(slug, cara, Modifier.aparece(), compartido = Modifier.viaja("a-$slug"))
                }
                Texto(if (falta?.isNotEmpty() == true) "La voz no está lista" else fase.dice, Modifier.padding(top = 14.dp), Letra.menorFuerte, Color.White.copy(alpha = .86f), 1)
                Texto((if (respaldo) "Voz del teléfono" else "Lia voz ${f.vida.ajustes.voz.vozLia}") + if (viva.volumen < .5f) " · Volumen bajo" else "", Modifier.padding(top = 1.dp), Letra.nota, Color.White.copy(alpha = .6f), 1)
            }
        }
        Row(Modifier.padding(top = 14.dp).background(color.superficie, CircleShape).padding(14.dp, 10.dp), Arrangement.spacedBy(22.dp), Alignment.CenterVertically) {
            BotonRedondo(if (activa) Ico.MICROFONO else Ico.MICROFONO_NO, if (activa) "Pausar" else "Hablar", tam = 62.dp, fondo = color.hundida, habilitado = falta == null) { if (activa) parar() else empezar() }
            Box(Modifier.size(70.dp).pulsable(.9f, haptica = Toque.MEDIO, que = "Colgar") { parar(); nav.volver() }.background(Brush.verticalGradient(listOf(Color(0xFFE5484D), Color(0xFFF0605A), Color(0xFFFFA26B))), CircleShape), Alignment.Center) { Icono(Ico.TELEFONO, Modifier.rotate(135f), 33.dp, Color.White, activo = true, que = "Colgar") }
            BotonRedondo(Ico.CHAT, "Escribirle", tam = 62.dp, fondo = color.hundida, alTocar = escribir)
        }
    }
}

private object Azul { val tinta = Color(0xFF0B3C78); val tonos = arrayOf(0f to Color(0xFF9BE4FF), .22f to Color(0xFF6CCBFF), .46f to Color(0xFF2F8BF0), .7f to Color(0xFF1048C4), 1f to Color(0xFF0B1787)) }

/** El recuadro azul con las orillas difuminadas. Sin desenfoque (Android 11 o antes, o ahorro de energía) queda con la orilla limpia. */
@Composable
private fun Resplandor(modifier: Modifier) {
    val suave = android.os.Build.VERSION.SDK_INT >= 31 && LocalCalidad.current != Calidad.AHORRO
    Box(modifier.padding(if (suave) 12.dp else 2.dp).then(if (suave) Modifier.blur(16.dp, BlurredEdgeTreatment.Unbounded) else Modifier).background(Brush.verticalGradient(*Azul.tonos), RoundedCornerShape(44.dp)))
}

/** La luz alrededor de su foto: respira cuando escucha y late más rápido cuando habla. */
@Composable
private fun Esfera(cara: Dp, viva: Boolean, ms: Int) {
    val fijo = motor.quieto; val late = if (viva && !fijo) rememberInfiniteTransition(label = "").animateFloat(0f, 1f, infiniteRepeatable(tween(ms), RepeatMode.Reverse), label = "") else null
    Box(Modifier.size(cara * 1.42f).graphicsLayer { val k = .9f + .1f * (late?.value ?: if (viva) 1f else 0f); scaleX = k; scaleY = k; alpha = if (viva) .95f else .55f }.background(Brush.radialGradient(.62f to Color(0xFF3FE0FF), .78f to Color(0x8829B6FF), 1f to Color(0x0029B6FF)), CircleShape))
    Box(Modifier.size(cara + 8.dp).background(Brush.linearGradient(listOf(Color(0xFF8FF3FF), Color(0xFF1C6BFF), Color(0xFF7FD8FF))), CircleShape))
}
