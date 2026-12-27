package mx.fame.app.pantallas

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.AVISO
import mx.fame.app.nucleo.AYUDA
import mx.fame.app.nucleo.Chat
import mx.fame.app.nucleo.Estado
import mx.fame.app.nucleo.Fame
import mx.fame.app.nucleo.Mensaje
import mx.fame.app.nucleo.Motor
import mx.fame.app.nucleo.YO
import mx.fame.app.nucleo.esDeRed

val REACCIONES = listOf("❤️", "😂", "😮", "😢", "🔥", "👍")
private val ENLACE = Regex("https?://[^\\s]+")
private fun conEnlaces(t: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    for (m in ENLACE.findAll(t)) { append(t.substring(i, m.range.first)); pushLink(LinkAnnotation.Url(m.value, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)))); append(m.value); pop(); i = m.range.last + 1 }
    append(t.substring(i))
}

@Composable
fun Conversacion(id: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val a = LocalAjustes.current
    val c = f.chat(id); val ahora = ahoraVivo(); val s = rememberCoroutineScope(); val m = motor
    val texto = rememberTextFieldState(c.borrador)
    val fotos = remember { mutableStateListOf<String>() }
    var responde by remember { mutableStateOf<String?>(null) }; var edita by remember { mutableStateOf<String?>(null) }
    val elegidos = remember { mutableStateListOf<String>() }
    var teclado by remember { mutableStateOf(false) }; var delTelefono by remember { mutableStateOf(!a.tecladoFame) }; var busca by remember { mutableStateOf(false) }
    val foco = remember { FocusRequester() }; val enfoque = LocalFocusManager.current; val lista = rememberLazyListState()
    val abri = remember { System.currentTimeMillis() }
    DisposableEffect(id) { f.abrir(id); onDispose { f.cerrar(id) } }
    LaunchedEffect(Unit) { snapshotFlow { texto.text.toString() }.collectLatest { if (it.isNotEmpty()) f.preparar(); kotlinx.coroutines.delay(400); if (edita == null && f.chats[id] != null && f.chat(id).borrador != it) f.cambiarChat(id) { x -> x.copy(borrador = it) } } }
    BackHandler(teclado || elegidos.isNotEmpty() || busca) { when { teclado -> { teclado = false; enfoque.clearFocus() }; elegidos.isNotEmpty() -> elegidos.clear(); else -> busca = false } }
    LaunchedEffect(c.mensajes.size) { if (c.mensajes.lastOrNull()?.mio == true || lista.firstVisibleItemIndex < 3) lista.animateScrollToItem(0) }

    LaunchedEffect(f.escribiendo[id]) { if (f.escribiendo[id] != null && lista.firstVisibleItemIndex < 3) lista.animateScrollToItem(0) }

    fun irA(mid: String) { val i = c.mensajes.asReversed().indexOfFirst { it.id == mid }; if (i >= 0) s.launch { lista.animateScrollToItem(i + (if (f.escribiendo[id] != null) 1 else 0), -200) } }
    fun mandar() {
        val t = texto.text.toString()
        if (t.isBlank() && fotos.isEmpty()) return
        edita?.let { e -> f.editarMensaje(id, e) { it.copy(texto = t.trim(), editado = true) }; edita = null; texto.clearText(); taller.vibrar(Toque.LIGERO); return }
        val ok = f.enviar(id, t, fotos.toList(), responde)
        taller.sonar(if (ok) Sonido.ENVIAR else Sonido.ERROR); taller.vibrar(if (ok) Toque.MEDIO else Toque.ERROR)
        texto.clearText(); fotos.clear(); responde = null
    }
    val elegir = elegirFotos(12, videos = true) { fotos.addAll(it.take(12 - fotos.size)) }
    val dictar = dictado(texto) { taller.vibrar(Toque.LIGERO) }
    if (a.voz.leerSolo) LeerLoNuevo(c, abri)
    val propias = remember(c.mensajes.size) { c.mensajes.filter { it.mio }.takeLast(200).flatMap { it.texto.split(Regex("[^\\p{L}]+")) }.filter { it.length > 3 }.groupingBy { it }.eachCount().filter { it.value > 1 }.toList().sortedByDescending { it.second }.map { it.first }.take(150) }

    Column(Modifier.fillMaxSize()) {
        AnimatedContent(if (elegidos.isNotEmpty()) 1 else if (busca) 2 else 0, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "") { modo ->
            when (modo) {
                0 -> Cabecera(c, ahora) { capas.opcionesDeCharla(id, { busca = true }) }
                1 -> Barra("${elegidos.size} elegidos", final = {
                    BotonRedondo(Ico.ESTRELLA, "Destacar") { elegidos.toList().forEach { x -> f.editarMensaje(id, x) { it.copy(destacado = true) } }; elegidos.clear() }
                    val ctx = LocalContext.current
                    BotonRedondo(Ico.COPIAR, "Copiar") { copiar(ctx, c.mensajes.filter { it.id in elegidos }.joinToString("\n") { "${f.nombre(it.de)}: ${it.texto}" }); capas.avisar(Ico.COPIAR, "Mensajes copiados"); elegidos.clear() }
                    BotonRedondo(Ico.BASURA, "Eliminar", tinte = Senal.rojo) { val q = elegidos.toSet(); capas.confirmarBorrado("¿Eliminar ${q.size} mensajes?", "Se borran de este teléfono.", "Sostén para eliminar") { f.borrarMensajes(id, q); elegidos.clear() } }
                }) { elegidos.clear() }
                else -> BuscaEnCharla(c, { irA(it) }) { busca = false }
            }
        }
        c.mensajeFijado?.let { x -> c.mensajes.find { it.id == x } }?.let { x ->
            Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp).fillMaxWidth().pulsable(.98f) { irA(x.id) }.clip(RoundedCornerShape(16.dp)).background(color.superficie).padding(14.dp, 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Icono(Ico.FIJAR, tam = 18.dp, activo = true); Texto(x.texto.ifEmpty { "Fotos" }, Modifier.weight(1f), Letra.menor, lineas = 1); Icono(Ico.CERRAR, Modifier.pulsable(que = "Desfijar") { f.cambiarChat(id) { it.copy(mensajeFijado = null) } }, 17.dp, color.suave) }
        }
        Box(Modifier.weight(1f)) {
            val orden = c.mensajes.asReversed()
            if (orden.isEmpty()) InicioDeCharla(c, Modifier.align(Alignment.Center)) { texto.setTextAndPlaceCursorAtEnd(it); foco.requestFocus() }
            LazyColumn(Modifier.fillMaxSize().desvanecer(22.dp).pointerInput(Unit) { detectTapGestures { teclado = false; enfoque.clearFocus() } }, lista, PaddingValues(horizontal = 14.dp, vertical = 12.dp), reverseLayout = true) {
                f.escribiendo[id]?.let { q -> item("escribe") { BurbujaEscribe(q, c.esGrupo, Modifier.animateItem(tween(160), m.resorte(.85f, 420f), tween(120))) } }
                itemsIndexed(orden, { _, x -> x.id }) { i, x ->
                    val antes = orden.getOrNull(i + 1); val despues = orden.getOrNull(i - 1)
                    val corte = antes == null || !mismoDia(antes.a, x.a)
                    Column(Modifier.animateItem(null, m.resorte(.86f, 420f), tween(160)).fillMaxWidth()) {
                        if (corte) Texto(dia(x.a, ahora), Modifier.align(Alignment.CenterHorizontally).padding(vertical = 14.dp), Letra.nota, color.tenue)
                        when (x.de) {
                            AVISO -> Texto(x.texto, Modifier.align(Alignment.CenterHorizontally).padding(24.dp, 8.dp), Letra.nota, color.tenue, centro = true)
                            AYUDA -> TarjetaDeAyuda(Modifier.padding(vertical = 10.dp).aparece(clave = x.id))
                            else -> Burbuja(
                                c, x, nuevo = x.a > abri, primera = corte || antes?.de != x.de || x.a - (antes?.a ?: 0) > 600_000, ultima = despues?.de != x.de || !mismoDia(despues.a, x.a) || despues.a - x.a > 600_000,
                                elegido = if (elegidos.isEmpty()) null else x.id in elegidos,
                                alTocar = { if (elegidos.isNotEmpty()) { if (!elegidos.remove(x.id)) elegidos += x.id; taller.vibrar(Toque.SELECCION) } },
                                alMantener = { taller.vibrar(Toque.MEDIO); teclado = false; enfoque.clearFocus(); capas.menuMensaje(id, x, { responde = x.id; edita = null; foco.requestFocus() }, { edita = x.id; responde = null; texto.setTextAndPlaceCursorAtEnd(x.texto); foco.requestFocus() }) { elegidos += x.id } },
                                alResponder = { responde = x.id; edita = null; foco.requestFocus() }, irA = { irA(it) },
                            )
                        }
                    }
                }
            }
            val lejos by remember { derivedStateOf { lista.firstVisibleItemIndex > 6 } }
            androidx.compose.animation.AnimatedVisibility(lejos, Modifier.align(Alignment.BottomEnd).padding(16.dp), fadeIn(tween(160)) + scaleIn(m.toque(), .6f), fadeOut(tween(120)) + scaleOut(tween(140), .6f)) { BotonRedondo(Ico.ABAJO, "Ir al final", fondo = color.elevada, elevado = true) { s.launch { lista.animateScrollToItem(0) } } }
        }
        // estado real de la conexión
        AnimatedVisibility(f.fallos[id] != null || f.conectando[id] == true, enter = expandVertically(m.entra(240)) + fadeIn(), exit = shrinkVertically(tween(200)) + fadeOut()) {
            val e = f.fallos[id]
            Row(Modifier.padding(14.dp, 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(color.superficie).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp).heightIn(min = 42.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (e == null) { Puntos(); Texto(if (f.mirando[id] == true) "Viendo lo que mandaste" else "Conectando con FAME", Modifier.weight(1f), Letra.menor, color.suave) }
                else { Icono(Ico.LUNA, tam = 19.dp, tinte = color.suave); Texto(e, Modifier.weight(1f), Letra.menor, color.suave); if (f.ajeno) Boton("Entrar", alto = 40.dp) { capas.pedirEntrada() } else Boton("Reintentar", alto = 40.dp) { f.reintentar(id) } }
            }
        }
        TarjetaDeTarea(id)
        // respuesta, edición y fotos por enviar
        AnimatedVisibility(responde != null || edita != null, enter = expandVertically(m.entra(220)) + fadeIn(), exit = shrinkVertically(tween(180)) + fadeOut()) {
            val x = c.mensajes.find { it.id == (edita ?: responde) }
            Row(Modifier.padding(20.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icono(if (edita != null) Ico.LAPIZ else Ico.RESPONDER, tam = 20.dp)
                Column(Modifier.weight(1f)) { Texto(if (edita != null) "Editar mensaje" else "Responder a ${x?.let { if (it.mio) "ti" else f.nombre(it.de) } ?: ""}", estilo = Letra.menorFuerte); Texto(x?.texto?.ifEmpty { "Fotos" } ?: "", estilo = Letra.menor, color = color.suave, lineas = 1) }
                BotonRedondo(Ico.CERRAR, "Cancelar", tam = 34.dp) { if (edita != null) texto.clearText(); responde = null; edita = null }
            }
        }
        if (fotos.isNotEmpty()) Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(fotos.size, { fotos[it] }) { i -> Box(Modifier.animateItem().size(76.dp).clip(RoundedCornerShape(16.dp))) { Foto(fotos[i], Modifier.fillMaxSize(), 200); BotonRedondo(Ico.CERRAR, "Quitar", Modifier.align(Alignment.TopEnd).padding(4.dp), 26.dp, Color.Black.copy(alpha = .55f), Color.White) { fotos.removeAt(i) } } } }
            Texto(if (f.sinVista) "Tu servidor todavía no sabe ver: sabrán que lo mandaste. Reinícialo para actualizarlo." else "Van a ver lo que mandas" + (if (fotos.size > Fame.MIRA) ", hasta ${Fame.MIRA} por mensaje" else "") + (if (fotos.any { it.endsWith(".mp4") }) ". De un video ven 4 momentos, sin sonido." else "."), Modifier.padding(top = 6.dp), Letra.nota, color.tenue)
        }
        val propio = teclado && !delTelefono
        Redactor(texto, foco, a.enterEnvia, delTelefono, edita != null, fotos.isNotEmpty(), Modifier.then(if (propio) Modifier else Modifier.navigationBarsPadding().imePadding()), dictar = dictar, alMas = { capas.adjuntar(if (f.esPareja(id)) id else null, elegir) }, alEnfocar = { teclado = it }, alEnviar = ::mandar)
        AnimatedVisibility(propio, enter = expandVertically(m.resorte(.92f, 520f), Alignment.Top) + fadeIn(tween(120)), exit = shrinkVertically(tween(200), Alignment.Top) + fadeOut(tween(160))) {
            TecladoFame(texto, propias, Modifier.navigationBarsPadding(), alSistema = { delTelefono = true; taller.vibrar(Toque.MEDIO); enfoque.clearFocus(); s.launch { kotlinx.coroutines.delay(60); foco.requestFocus() } }, alEnviar = ::mandar)
        }
    }
}

@Composable
private fun Cabecera(c: Chat, ahora: Long, alMas: () -> Unit) {
    val f = LocalFame.current; val nav = LocalNav.current
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp, 7.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        BotonRedondo(Ico.ATRAS, "Volver") { nav.volver() }
        Row(Modifier.weight(1f).pulsable(.98f) { nav.ir(if (c.esGrupo) Ruta.DeGrupo(c.id) else Ruta.DePersonaje(c.id)) }, Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
            if (c.esGrupo) AvatarGrupo(c.foto, c.miembros, 44.dp) else Avatar(c.id, 44.dp, compartido = Modifier.viaja("a-${c.id}"))
            Column {
                Texto(f.titulo(c), estilo = Letra.subtitulo, lineas = 1)
                val q = f.escribiendo[c.id]
                val t = when { f.grabando[c.id] == true -> "grabando audio"; q != null -> if (c.esGrupo) "${f.nombre(q)} está escribiendo" else "escribiendo"; f.mirando[c.id] == true -> "viendo lo que mandaste"; f.conectando[c.id] == true -> "conectando"; c.esGrupo -> c.miembros.joinToString { f.nombre(it) }; else -> f.motor.actividad(f.motor.personaje(c.id), ahora) }
                AnimatedContent(t, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) }, label = "") { Texto(it, estilo = Letra.nota, color = color.suave, lineas = 1) }
            }
        }
        if (!c.esGrupo) BotonRedondo(Ico.TELEFONO, "Llamar") { nav.ir(Ruta.Llamada(c.id)) }
        BotonRedondo(Ico.PUNTOS, "Opciones", alTocar = alMas)
    }
}

@Composable
private fun InicioDeCharla(c: Chat, modifier: Modifier, alElegir: (String) -> Unit) {
    val f = LocalFame.current
    Column(modifier.padding(28.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        if (c.esGrupo) AvatarGrupo(c.foto, c.miembros, 104.dp, Modifier.aparece()) else Avatar(c.id, 104.dp, Modifier.aparece())
        Texto(f.titulo(c), Modifier.padding(top = 6.dp).aparece(1), Letra.titulo)
        if (!c.esGrupo) Texto("${f.motor.personaje(c.id).occupation.replaceFirstChar { it.uppercase() }} · ${f.motor.personaje(c.id).city}", Modifier.aparece(2), Letra.menor, color.suave, centro = true)
        if (c.id.esDeRed) Texto("Es un personaje de la red: una inteligencia artificial. Lo que platiquen aquí es privado y nunca se publica allá.", Modifier.padding(top = 4.dp).aparece(2), Letra.nota, color.tenue, centro = true)
        Row(Modifier.padding(top = 14.dp).aparece(3), Arrangement.spacedBy(8.dp)) { for (t in listOf("Hola, ¿cómo vas?", "¿Qué haces?")) Ficha(t, false) { alElegir(t) } }
    }
}

/** Una burbuja con sus esquinas según el lugar que ocupa en el grupo. */
@Composable
private fun Burbuja(c: Chat, x: Mensaje, nuevo: Boolean, primera: Boolean, ultima: Boolean, elegido: Boolean?, alTocar: () -> Unit, alMantener: () -> Unit, alResponder: () -> Unit, irA: (String) -> Unit) {
    val f = LocalFame.current; val taller = LocalTaller.current; val m = motor; val s = rememberCoroutineScope()
    val v = remember { Animatable(if (nuevo && System.currentTimeMillis() - x.a < 1_500) 0f else 1f) }
    LaunchedEffect(Unit) { if (v.value < 1f) v.animateTo(1f, m.resorte(.7f, 340f)) }
    val dx = remember { Animatable(0f) }; val umbral = with(LocalDensity.current) { 58.dp.toPx() }; var paso by remember { mutableStateOf(false) }
    val mio = x.mio; val g = Radio.burbuja; val k = 6.dp
    val forma = if (mio) RoundedCornerShape(g, if (primera) g else k, if (ultima) g else k, g) else RoundedCornerShape(if (primera) g else k, g, g, if (ultima) g else k)
    val acento = if (mio) Color.Unspecified else Acentos.getOrElse(f.apariencia(x.de).acento) { Color.Unspecified }
    val toques = Modifier.semantics { onClick { alTocar(); true }; onLongClick("Opciones") { alMantener(); true } }.pointerInput(x.id, elegido != null) { detectTapGestures(onLongPress = { alMantener() }, onDoubleTap = { if (elegido == null) { taller.vibrar(Toque.REACCION); taller.sonar(Sonido.REACCION); f.editarMensaje(c.id, x.id) { it.copy(reaccion = if (it.reaccion == null) REACCIONES[0] else null) } } }, onTap = { alTocar() }) }
    Row(
        Modifier.fillMaxWidth().padding(top = if (primera) 9.dp else 2.dp).draggable(rememberDraggableState { d -> s.launch { dx.snapTo((dx.value + d * (if (dx.value > umbral) .3f else .8f)).coerceAtLeast(0f)); val ya = dx.value > umbral; if (ya != paso) { paso = ya; if (ya) taller.vibrar(Toque.UMBRAL) } } }, Orientation.Horizontal, onDragStopped = { if (paso) alResponder(); paso = false; s.launch { dx.animateTo(0f, m.resorte(.7f, 480f)) } }),
        if (mio) Arrangement.End else Arrangement.Start, Alignment.Bottom,
    ) {
        if (elegido != null) Box(Modifier.padding(end = 10.dp, bottom = 9.dp).size(24.dp).border(1.6.dp, if (elegido) color.boton else color.tenue, CircleShape).background(if (elegido) color.boton else Color.Transparent, CircleShape), Alignment.Center) { if (elegido) Icono(Ico.PALOMA, tam = 15.dp, tinte = color.enBoton, grosor = 2.6f) }
        if (elegido != null && mio) Spacer(Modifier.weight(1f))
        if (dx.value > 1f) Box(Modifier.width(0.dp)) { Icono(Ico.RESPONDER, Modifier.offset(4.dp, (-8).dp).graphicsLayer { val z = (dx.value / umbral).coerceAtMost(1f); alpha = z; scaleX = z; scaleY = z }, 22.dp, if (paso) color.tinta else color.tenue) }
        if (c.esGrupo && !mio) Box(Modifier.padding(end = 8.dp).size(30.dp)) { if (ultima) Avatar(x.de, 30.dp) }
        Column(Modifier.widthIn(max = 304.dp).graphicsLayer { translationX = dx.value; val z = v.value; alpha = z.coerceIn(0f, 1f); if (!m.quieto) { scaleX = .72f + .28f * z; scaleY = scaleX; translationY = (1 - z) * 26.dp.toPx() }; transformOrigin = TransformOrigin(if (mio) 1f else 0f, 1f) }, horizontalAlignment = if (mio) Alignment.End else Alignment.Start) {
            if (c.esGrupo && !mio && primera) Texto(f.nombre(x.de), Modifier.padding(start = 12.dp, bottom = 3.dp), Letra.nota, if (acento == Color.Unspecified) color.suave else acento)
            if (x.fotos.isNotEmpty()) PilaDeFotos(x, elegido == null, alTocar, alMantener)
            if (x.texto.isNotEmpty() || x.responde != null) {
                val soloEmoji = x.responde == null && x.texto.length <= 12 && x.texto.none { it.isLetterOrDigit() || it in "!?.,:;()'\"-" } && x.texto.any { it.code > 0x2190 }
                if (soloEmoji) Texto(x.texto, Modifier.then(toques).padding(4.dp), Letra.titular.copy(fontSize = 44.sp, lineHeight = 52.sp))
                else Column(Modifier.then(toques).clip(forma).background(if (mio) color.mia else color.suya).then(if (acento != Color.Unspecified) Modifier.border(1.dp, acento.copy(alpha = .4f), forma) else Modifier).padding(14.dp, 9.dp)) {
                    val t = if (mio) color.enMia else color.tinta
                    x.responde?.let { r -> c.mensajes.find { it.id == r } }?.let { r -> Column(Modifier.padding(bottom = 7.dp).pulsable(.97f) { irA(r.id) }.clip(RoundedCornerShape(12.dp)).background(t.copy(alpha = .11f)).padding(11.dp, 7.dp)) { Texto(if (r.mio) "Tú" else f.nombre(r.de), estilo = Letra.nota, color = t); Texto(r.texto.ifEmpty { "Fotos" }, estilo = Letra.menor, color = t.copy(alpha = .75f), lineas = 2) } }
                    if (x.nota == null) Texto(remember(x.texto) { conEnlaces(x.texto) }, color = t)
                    else NotaDeVoz(x, t, if (mio) color.mia else color.suya, alTocar.takeIf { elegido != null })
                    x.informe?.let { i -> val nav = LocalNav.current; val inf = f.vida.informes.find { it.id == i }; if (inf != null) Row(Modifier.padding(top = 9.dp).pulsable(.97f) { nav.ir(Ruta.DeInforme(i)) }.clip(RoundedCornerShape(12.dp)).background(t.copy(alpha = .11f)).padding(11.dp, 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Icono(Ico.BUSCAR, tam = 17.dp, tinte = t); Texto("Ver informe · ${if (inf.fuentes.size == 1) "1 fuente" else "${inf.fuentes.size} fuentes"}", estilo = Letra.menorFuerte, color = t) } }
                }
            }
            x.reaccion?.let { r ->
                val z = remember(r) { Animatable(0f) }; LaunchedEffect(r) { z.animateTo(1f, m.resorte(.42f, 420f)) }
                Box(Modifier.offset(if (mio) (-10).dp else 10.dp, (-7).dp).graphicsLayer { scaleX = z.value; scaleY = z.value }.pulsable(.8f, que = "Quitar reacción") { f.editarMensaje(c.id, x.id) { it.copy(reaccion = null) } }.clip(CircleShape).background(color.fondo).padding(2.dp).background(color.hundida, CircleShape).padding(8.dp, 3.dp)) { Texto(r, estilo = Letra.menor) }
            }
            if (ultima || x.destacado || x.editado) Row(Modifier.padding(6.dp, 3.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                if (x.destacado) Icono(Ico.ESTRELLA, tam = 12.dp, tinte = color.tenue, activo = true, que = "Destacado")
                if (x.editado) Texto("Editado", estilo = Letra.micro, color = color.tenue)
                Texto(hora(x.a), estilo = Letra.cifras(Letra.micro), color = color.tenue)
                if (mio) AnimatedContent(x.estado, transitionSpec = { fadeIn(tween(180)) + scaleIn(m.toque(), .5f) togetherWith fadeOut(tween(100)) }, label = "") { e -> Icono(when (e) { Estado.ENVIANDO -> Ico.RELOJ; Estado.ENVIADO -> Ico.PALOMA; Estado.LEIDO -> Ico.DOBLE }, tam = 15.dp, tinte = if (e == Estado.LEIDO) color.tinta else color.tenue, que = when (e) { Estado.ENVIANDO -> "Enviando"; Estado.ENVIADO -> "Enviado"; Estado.LEIDO -> "Leído" }) }
            }
        }
    }
}

/** Varias fotos: tarjetas en abanico. Al tocarlas viajan al visor. */
@Composable
private fun PilaDeFotos(x: Mensaje, abre: Boolean, alTocar: () -> Unit, alMantener: () -> Unit) {
    val nav = LocalNav.current; val n = x.fotos.size
    fun tocar(i: Int) { if (abre) nav.ir(Ruta.Visor(x.fotos, i, x.id)) else alTocar() }
    if (n == 1) { Foto(x.fotos[0], Modifier.padding(vertical = 2.dp).viaja("${x.id}-${x.fotos[0]}", RoundedCornerShape(22.dp)).size(216.dp, 270.dp).clip(RoundedCornerShape(22.dp)).pulsable(.98f, que = "Ver foto", alMantener = alMantener) { tocar(0) }, 640, que = "Foto"); return }
    val v = remember { Animatable(0f) }; val m = motor; LaunchedEffect(Unit) { v.animateTo(1f, m.resorte(.6f, 160f)) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(vertical = 14.dp).size(284.dp, 200.dp), Alignment.Center) {
            val k = minOf(n, 3)
            for (i in k - 1 downTo 0) {
                val lado = when { i == 0 -> 0f; i == 1 -> 1f; else -> -1f }
                Foto(x.fotos[i], Modifier.graphicsLayer { rotationZ = lado * 11f * v.value - (if (i == 0) 3f * v.value else 0f); translationX = lado * 52.dp.toPx() * v.value; translationY = (if (i == 0) 0f else 7.dp.toPx()) * v.value }.viaja("${x.id}-${x.fotos[i]}", RoundedCornerShape(24.dp)).size(144.dp, 184.dp).flota(RoundedCornerShape(24.dp), 12.dp).border(3.dp, color.fondo, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).pulsable(.96f, que = "Ver $n fotos", alMantener = alMantener) { tocar(i) }, 480)
            }
        }
        if (n > 3) Texto("+${n - 3} más", Modifier.background(color.hundida, CircleShape).padding(12.dp, 5.dp), Letra.nota)
    }
}

@Composable
private fun BurbujaEscribe(de: String, grupo: Boolean, modifier: Modifier) = Row(modifier.padding(top = 9.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
    if (grupo) Avatar(de, 30.dp)
    val v = remember { Animatable(.5f) }; val m = motor; LaunchedEffect(Unit) { v.animateTo(1f, m.resorte(.6f, 420f)) }
    Box(Modifier.graphicsLayer { scaleX = v.value; scaleY = v.value; transformOrigin = TransformOrigin(0f, 1f) }.clip(RoundedCornerShape(Radio.burbuja, Radio.burbuja, Radio.burbuja, 6.dp)).background(color.suya).padding(18.dp, 15.dp)) { Puntos(tam = 7.dp) }
}

@Composable
internal fun Redactor(texto: androidx.compose.foundation.text.input.TextFieldState, foco: FocusRequester, enterEnvia: Boolean, delTelefono: Boolean, editando: Boolean, hayFotos: Boolean, modifier: Modifier, dictar: Dictado, alMas: () -> Unit, alEnfocar: (Boolean) -> Unit, maximo: Int = 1_200, alDetener: (() -> Unit)? = null, alEnviar: () -> Unit) {
    val m = motor; val teclas = LocalSoftwareKeyboardController.current; val fuente = remember { MutableInteractionSource() }
    // tocar el campo otra vez siempre vuelve a mostrar el teclado
    LaunchedEffect(delTelefono) { fuente.interactions.collect { if (it is PressInteraction.Release) { alEnfocar(true); if (delTelefono) teclas?.show() } } }
    Row(modifier.padding(12.dp, 8.dp), Arrangement.spacedBy(9.dp), Alignment.Bottom) {
        BotonRedondo(Ico.MAS, "Adjuntar", tam = 48.dp, habilitado = !editando, alTocar = alMas)
        val campo: @Composable () -> Unit = {
            BasicTextField(
                texto, Modifier.fillMaxWidth().focusRequester(foco).onFocusChanged { alEnfocar(it.isFocused) }.semantics { contentDescription = "Mensaje" }, interactionSource = fuente,
                inputTransformation = InputTransformation.maxLength(maximo), textStyle = Letra.cuerpo.copy(color = color.tinta), cursorBrush = SolidColor(color.tinta), lineLimits = if (enterEnvia) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(1, 6),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = if (enterEnvia) ImeAction.Send else ImeAction.Default), onKeyboardAction = { alEnviar() },
                decorator = { c -> Box(Modifier.clip(RoundedCornerShape(25.dp)).background(color.superficie).border(1.dp, color.linea, RoundedCornerShape(25.dp)).defaultMinSize(minHeight = 48.dp).padding(18.dp, 13.dp), Alignment.CenterStart) { if (texto.text.isEmpty()) Texto("Mensaje", color = color.tenue); c() } },
            )
        }
        // con el teclado de FAME, el del teléfono no se abre
        Box(Modifier.weight(1f)) { if (delTelefono) campo() else InterceptPlatformTextInput({ _, _ -> awaitCancellation() }) { campo() } }
        val listo = texto.text.isNotBlank() || hayFotos
        if (alDetener != null && !listo) BotonRedondo(Ico.PARAR, "Detener", tam = 48.dp, fondo = color.boton, tinte = color.enBoton, activo = true, alTocar = alDetener)
        else if (!listo || dictar.oyendo) BotonRedondo(Ico.MICROFONO, if (dictar.oyendo) "Terminar de dictar" else "Dictar", tam = 48.dp, fondo = if (dictar.oyendo) color.boton else color.superficie, tinte = if (dictar.oyendo) color.enBoton else color.tinta, alTocar = dictar.alTocar)
        val v = remember { Animatable(0f) }; LaunchedEffect(listo) { v.animateTo(if (listo) 1f else 0f, m.resorte(.6f, 520f)) }
        Box(Modifier.width(48.dp * v.value.coerceIn(0f, 1f)).height(48.dp)) { if (v.value > .02f) BotonRedondo(if (editando) Ico.PALOMA else Ico.ENVIAR, if (editando) "Guardar cambios" else "Enviar", Modifier.graphicsLayer { scaleX = v.value; scaleY = v.value; rotationZ = (1 - v.value) * -40f }, 48.dp, color.boton, color.enBoton, habilitado = listo, alTocar = alEnviar) }
    }
}

@Composable
private fun BuscaEnCharla(c: Chat, irA: (String) -> Unit, alCerrar: () -> Unit) {
    val q = rememberTextFieldState(); val foco = remember { FocusRequester() }; var i by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { foco.requestFocus() }
    val n = Motor.doblar(q.text.trim().toString()); val r = if (n.length < 2) emptyList() else c.mensajes.filter { !it.esAviso && n in Motor.doblar(it.texto) }.asReversed()
    LaunchedEffect(n) { i = 0; r.firstOrNull()?.let { irA(it.id) } }
    Row(Modifier.statusBarsPadding().padding(12.dp, 5.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        BotonRedondo(Ico.CERRAR, "Cerrar búsqueda", alTocar = alCerrar)
        Campo(q, "Buscar aquí", Modifier.weight(1f), Ico.BUSCAR, foco = foco, forma = RoundedCornerShape(26.dp)) { if (n.length > 1) Texto(if (r.isEmpty()) "0" else "${i + 1}/${r.size}", estilo = Letra.cifras(Letra.nota), color = color.suave) }
        BotonRedondo(Ico.ABAJO, "Resultado anterior", Modifier.graphicsLayer { rotationZ = 180f }, habilitado = r.isNotEmpty()) { i = (i + 1) % r.size; irA(r[i].id) }
    }
}

fun Capas.menuMensaje(id: String, x: Mensaje, alResponder: () -> Unit, alEditar: () -> Unit, alElegir: () -> Unit) = menu("Mensaje") { v ->
    val f = LocalFame.current; val nav = LocalNav.current; val ctx = LocalContext.current; val taller = LocalTaller.current
    Row(Modifier.fillMaxWidth().padding(14.dp, 4.dp, 14.dp, 8.dp), Arrangement.SpaceBetween) {
        REACCIONES.forEachIndexed { i, r -> Box(Modifier.aparece(i, 22.dp, borroso = 0.dp).size(48.dp).pulsable(.7f, haptica = Toque.REACCION, sonido = Sonido.REACCION, que = "Reaccionar $r") { v.cerrar(); f.editarMensaje(id, x.id) { it.copy(reaccion = if (it.reaccion == r) null else r) } }.background(if (x.reaccion == r) color.boton else color.hundida, CircleShape), Alignment.Center) { Texto(r, estilo = Letra.titulo) } }
    }
    OpcionMenu(Ico.RESPONDER, "Responder", turno = 1) { v.cerrar(); alResponder() }
    if (x.mio && x.texto.isNotEmpty()) OpcionMenu(Ico.LAPIZ, "Editar", turno = 2) { v.cerrar(); alEditar() }
    if (x.texto.isNotEmpty()) OpcionMenu(Ico.COPIAR, "Copiar", turno = 2) { v.cerrar(); copiar(ctx, x.texto); avisar(Ico.COPIAR, "Mensaje copiado") }
    if (x.texto.isNotEmpty() && !x.mio) OpcionMenu(Ico.SONIDO, "Escuchar", turno = 3) { v.cerrar(); leer(f, x.texto) }
    f.visto(x.fotos)?.let { vio -> OpcionMenu(Ico.OJO, "Qué vieron", "La descripción puede tener errores", 3) { v.cerrar(); dialogo("Qué vieron") { c -> Texto("Qué vieron", estilo = Letra.titulo, centro = true); Texto(vio.seVe.replaceFirstChar { it.uppercase() }, Modifier.padding(top = 8.dp, bottom = 20.dp), color = color.suave); Boton("Cerrar", Modifier.fillMaxWidth(), Tono.SUAVE) { c.cerrar() } } } }
    OpcionMenu(Ico.REENVIAR, "Reenviar", turno = 3) { v.cerrar(); elegirPersonaje("Reenviar a", grupos = true) { d -> taller.sonar(Sonido.ENVIAR); f.enviar(d, if (x.mio) x.texto else "${f.nombre(x.de)} me escribió: «${x.texto}»", x.fotos); nav.ir(Ruta.Charla(d)) } }
    OpcionMenu(Ico.ESTRELLA, if (x.destacado) "Quitar destacado" else "Destacar", turno = 4) { v.cerrar(); f.editarMensaje(id, x.id) { it.copy(destacado = !it.destacado) } }
    val fijo = f.chat(id).mensajeFijado == x.id
    OpcionMenu(Ico.FIJAR, if (fijo) "Desfijar" else "Fijar en el chat", turno = 5) { v.cerrar(); f.cambiarChat(id) { it.copy(mensajeFijado = if (fijo) null else x.id) } }
    OpcionMenu(Ico.PALOMA, "Elegir varios", turno = 6) { v.cerrar(); alElegir() }
    OpcionMenu(Ico.BASURA, "Eliminar", turno = 7, peligro = true) { v.cerrar(); taller.sonar(Sonido.BORRAR); f.borrarMensajes(id, setOf(x.id)) }
}

fun Capas.opcionesDeCharla(id: String, alBuscar: () -> Unit) = menu("Opciones del chat") { v ->
    val f = LocalFame.current; val c = f.chat(id); val nav = LocalNav.current
    OpcionMenu(Ico.PERFIL, if (c.esGrupo) "Ver grupo" else "Ver perfil", turno = 0) { v.cerrar(); nav.ir(if (c.esGrupo) Ruta.DeGrupo(id) else Ruta.DePersonaje(id)) }
    OpcionMenu(Ico.BUSCAR, "Buscar en el chat", turno = 1) { v.cerrar(); alBuscar() }
    OpcionMenu(Ico.ESTRELLA, "Destacados", "${c.mensajes.count { it.destacado }} mensajes", 2) { v.cerrar(); destacados(id) }
    OpcionMenu(if (c.silenciado) Ico.CAMPANA else Ico.CAMPANA_NO, if (c.silenciado) "Quitar silencio" else "Silenciar", turno = 3) { v.cerrar(); f.cambiarChat(id) { it.copy(silenciado = !it.silenciado) } }
    OpcionMenu(Ico.BASURA, "Vaciar chat", if (c.esGrupo) null else "También olvida lo que le contaste", 4, true) { v.cerrar(); confirmarBorrado("¿Vaciar este chat?", "Se borran los mensajes y los recuerdos de esta conversación.", "Sostén para vaciar") { f.vaciar(id) } }
}

private fun Capas.destacados(id: String) = hoja("Destacados") { _ ->
    val f = LocalFame.current; val d = f.chat(id).mensajes.filter { it.destacado }; val ahora = ahoraVivo()
    CuerpoHoja("Destacados") {
        if (d.isEmpty()) Vacio(Ico.ESTRELLA, "Sin destacados", "Sostén un mensaje y elige «Destacar».")
        d.asReversed().forEach { x -> Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) { Texto("${if (x.mio) "Tú" else f.nombre(x.de)} · ${horaODia(x.a, ahora)}", estilo = Letra.nota, color = color.suave); Texto(x.texto.ifEmpty { "Fotos" }, Modifier.padding(top = 2.dp)) } }
    }
}

fun Capas.adjuntar(lia: String?, elegir: () -> Unit) = menu("Adjuntar") { v ->
    OpcionMenu(Ico.FOTO, "Fotos y videos", "Hasta 12 a la vez", 0) { v.cerrar(); elegir() }
    if (lia != null) { OpcionMenu(Ico.BUSCAR, "Investigar", "Busca en internet y te hace un informe con sus fuentes", 1) { v.cerrar(); pedirInvestigar(lia) }; OpcionMenu(Ico.RELOJ, "Recordatorio", "También puedes escribirle «recuérdame…»", 2) { v.cerrar(); pedirRecordatorio(lia) } }
}

/** Líneas de ayuda reales. Aparece antes que cualquier respuesta. */
@Composable
fun TarjetaDeAyuda(modifier: Modifier = Modifier) {
    val a = LocalFame.current.motor.ayuda; val ctx = LocalContext.current
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(20.dp), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Icono(Ico.CORAZON, tam = 22.dp, tinte = Senal.rojo, activo = true); Texto(a.title, estilo = Letra.subtitulo) }
        for (r in a.resources) Row(Modifier.fillMaxWidth().pulsable(que = "Llamar a ${r.name}") { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + r.phone.filter { it.isDigit() }))) }.clip(RoundedCornerShape(16.dp)).background(color.elevada).padding(14.dp, 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Texto(r.name, estilo = Letra.fuerte); Texto(r.hours, estilo = Letra.nota, color = color.suave) }
            Texto(r.phone, estilo = Letra.cifras(Letra.fuerte)); Icono(Ico.TELEFONO, tam = 20.dp, activo = true)
        }
        Texto(a.note, estilo = Letra.menor, color = color.suave)
    }
}
fun Capas.ayuda() = hoja("Ayuda") { c -> Column(Modifier.padding(16.dp)) { TarjetaDeAyuda(); Boton("Cerrar", Modifier.padding(top = 12.dp).fillMaxWidth(), Tono.SUAVE) { c.cerrar() } } }
