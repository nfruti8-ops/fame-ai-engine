package mx.fame.app.pantallas

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Chat
import mx.fame.app.nucleo.Estado
import mx.fame.app.nucleo.LIA
import mx.fame.app.nucleo.Motor
import mx.fame.app.nucleo.YO

@Composable
fun Mensajes() {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val ahora = ahoraVivo()
    val q = rememberTextFieldState(); var filtro by rememberSaveable { mutableIntStateOf(0) }
    val n = Motor.doblar(q.text.trim().toString())
    val todos = if (f.soloLia) listOf(f.chat(LIA)) else f.chats.values.filter { it.mensajes.isNotEmpty() || it.esGrupo }
    // Con una sola persona no hay nada que filtrar: arriba está su chat, y al buscar salen los mensajes.
    val hallados = if (!f.soloLia || n.isEmpty()) emptyList() else todos.flatMap { c -> c.mensajes.filter { !it.esAviso && n in Motor.doblar(it.texto) }.map { c to it } }.sortedByDescending { it.second.a }.take(60)
    val vistos = todos.filter { c -> if (f.soloLia) return@filter true; when (filtro) { 1 -> c.sinLeer > 0 && !c.archivado; 2 -> c.esGrupo && !c.archivado; 3 -> c.archivado; else -> !c.archivado } }
        .filter { c -> n.isEmpty() || n in Motor.doblar(f.titulo(c)) || !f.soloLia && c.mensajes.any { n in Motor.doblar(it.texto) } }
        .sortedWith(compareByDescending<Chat> { it.fijado }.thenByDescending { it.mensajes.lastOrNull()?.a ?: 0 })
    val lista = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        Graffiti(Mezcla.cabecera(color, 8), Modifier.fillMaxWidth().height(300.dp).graphicsLayer { translationY = if (lista.firstVisibleItemIndex == 0) -lista.firstVisibleItemScrollOffset * .55f else -size.height })
        LazyColumn(Modifier.fillMaxSize(), lista, PaddingValues(bottom = AltoBarra + 24.dp)) {
            item("cabeza") {
                Column(Modifier.statusBarsPadding().padding(20.dp, 10.dp, 14.dp, 0.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Texto("Mensajes", Modifier.weight(1f).semantics { heading() }, Letra.titular)
                        if (f.soloLia) BotonRedondo(Ico.TELEFONO, "Llamar a Lía", fondo = color.boton, tinte = color.enBoton) { nav.ir(Ruta.Llamada(LIA)) }
                        else BotonRedondo(Ico.MAS, "Nuevo", fondo = color.boton, tinte = color.enBoton) { capas.menuNuevo(nav) }
                    }
                }
            }
            item("busca") { Campo(q, if (f.soloLia) "Buscar en lo que han platicado" else "Buscar en tus chats", Modifier.padding(20.dp, 14.dp, 20.dp, 4.dp), Ico.BUSCAR, fondo = color.fondo.copy(alpha = .6f), forma = RoundedCornerShape(26.dp)) }
            if (n.isEmpty()) {
                item("historias") { FilaHistorias(Modifier.padding(top = 14.dp, bottom = 6.dp)) }
                if (!f.soloLia) item("filtros") { LazyRow(Modifier.padding(vertical = 8.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(listOf("Todos", "Sin leer", "Grupos", "Archivados")) { i, t -> Ficha(t, i == filtro) { filtro = i } } } }
            }
            if (vistos.isEmpty() && hallados.isEmpty()) item("vacio") {
                when {
                    n.isNotEmpty() -> Vacio(Ico.BUSCAR, "Sin resultados", if (f.soloLia) "Nadie ha dicho «${q.text}»." else "Ningún chat dice «${q.text}».")
                    filtro == 1 -> Vacio(Ico.DOBLE, "Todo leído", "Aquí aparecen los chats con mensajes nuevos.")
                    filtro == 2 -> Vacio(Ico.GRUPO, "Aún no tienes grupos", "Junta a varios personajes en una misma conversación.", boton = "Crear grupo") { nav.ir(Ruta.CrearGrupo) }
                    filtro == 3 -> Vacio(Ico.ARCHIVAR, "Nada archivado", "Desliza un chat hacia la izquierda para guardarlo aquí.")
                    else -> Vacio(Ico.CHAT, "Escribe el primer mensaje", "Elige a alguien y di hola. Te contesta de verdad, a su manera.", boton = "Elegir personaje") { capas.elegirPersonaje("Nuevo chat") { nav.ir(Ruta.Charla(it)) } }
                }
            }
            items(vistos, { it.id }) { c -> FilaChat(c, ahora, Modifier.animateItem(placementSpec = motor.resorte(.85f, 380f))) }
            items(hallados, { "m" + it.second.id }) { (c, x) -> Fila(Modifier.animateItem().padding(horizontal = 20.dp), { Avatar(if (x.mio) YO else c.id, 46.dp) }, if (x.mio) "Tú" else f.titulo(c), x.texto, { Texto(horaODia(x.a, ahora), estilo = Letra.nota, color = color.tenue) }) { nav.ir(Ruta.Charla(c.id)) } }
        }
    }
}

fun Capas.menuNuevo(nav: Nav) = menu("Nuevo") { c ->
    OpcionMenu(Ico.CHAT, "Nuevo chat", "Escríbele a un personaje", 0) { c.cerrar(); elegirPersonaje("Nuevo chat") { nav.ir(Ruta.Charla(it)) } }
    OpcionMenu(Ico.GRUPO, "Nuevo grupo", "Varios personajes, una conversación", 1) { c.cerrar(); nav.ir(Ruta.CrearGrupo) }
    OpcionMenu(Ico.CIRCULO, "Nueva historia", "Dura 24 horas", 2) { c.cerrar(); nav.ir(Ruta.Publicar(historia = true)) }
}

/** Deslizar a la izquierda: archivar, silenciar, eliminar. A la derecha: fijar. Cada umbral se siente. */
@Composable
private fun FilaChat(c: Chat, ahora: Long, modifier: Modifier) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val m = motor
    val x = remember { Animatable(0f) }; val s = rememberCoroutineScope(); val d = LocalDensity.current
    val abre = with(d) { 204.dp.toPx() }; val fija = with(d) { 84.dp.toPx() }
    var paso by remember { mutableStateOf(false) }
    val u = c.ultimo; val escribe = f.escribiendo[c.id]
    fun cerrar() { s.launch { x.animateTo(0f, m.resorte(.8f, 420f)) } }
    fun archivar() { f.cambiarChat(c.id) { it.copy(archivado = !it.archivado, fijado = false) }; capas.avisar(Ico.ARCHIVAR, if (c.archivado) "Chat de vuelta en la lista" else "Chat archivado") { f.cambiarChat(c.id) { it.copy(archivado = c.archivado) } } }
    fun borrar() = capas.confirmarBorrado("¿Eliminar este chat?", if (c.esGrupo) "Se borra el grupo con todos sus mensajes." else "Se borran los mensajes y lo que ${f.titulo(c)} recuerda de ti.", "Sostén para eliminar") { if (c.esGrupo) f.borrarGrupo(c.id) else f.vaciar(c.id) }
    fun fijar() = f.cambiarChat(c.id) { it.copy(fijado = !it.fijado) }
    fun silenciar() = f.cambiarChat(c.id) { it.copy(silenciado = !it.silenciado) }
    Box(modifier.fillMaxWidth()) {
        if (x.value < 0) Row(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).graphicsLayer { val k = (-x.value / abre).coerceIn(0f, 1f); alpha = k; scaleX = .7f + .3f * k; scaleY = scaleX }, Arrangement.spacedBy(8.dp)) {
            BotonRedondo(Ico.ARCHIVAR, if (c.archivado) "Desarchivar" else "Archivar", tam = 54.dp) { cerrar(); archivar() }
            BotonRedondo(if (c.silenciado) Ico.CAMPANA else Ico.CAMPANA_NO, if (c.silenciado) "Quitar silencio" else "Silenciar", tam = 54.dp) { cerrar(); silenciar() }
            BotonRedondo(Ico.BASURA, "Eliminar", tam = 54.dp, fondo = Senal.rojo, tinte = Color.White) { cerrar(); borrar() }
        }
        if (x.value > 0) Box(Modifier.align(Alignment.CenterStart).padding(start = 20.dp).size(48.dp).graphicsLayer { val k = (x.value / fija).coerceIn(0f, 1.15f); alpha = k.coerceAtMost(1f); scaleX = k; scaleY = k }.background(if (paso) color.boton else color.hundida, CircleShape), Alignment.Center) { Icono(Ico.FIJAR, tam = 22.dp, tinte = if (paso) color.enBoton else color.tinta, activo = paso) }
        Row(
            Modifier.offset { IntOffset(x.value.roundToInt(), 0) }.fillMaxWidth()
                .draggable(rememberDraggableState { v -> s.launch { val n = x.value + v; x.snapTo(if (n > fija) fija + (n - fija) * .3f else if (n < -abre) -abre + (n + abre) * .3f else n); val ya = x.value > fija * .9f || x.value < -abre * .5f; if (ya != paso) { paso = ya; if (ya) taller.vibrar(Toque.UMBRAL) } } }, Orientation.Horizontal,
                    onDragStopped = { v -> s.launch { if (x.value > fija * .9f) { fijar(); taller.sonar(Sonido.CAMBIO); x.animateTo(0f, m.resorte(.7f, 420f)) } else if (x.value < -abre * .4f || v < -1500 && x.value < 0) x.animateTo(-abre, m.resorte(.8f, 420f)) else x.animateTo(0f, m.resorte(.75f, 420f)); paso = false } })
                .semantics { customActions = listOf(CustomAccessibilityAction(if (c.fijado) "Desfijar" else "Fijar") { fijar(); true }, CustomAccessibilityAction("Archivar") { archivar(); true }, CustomAccessibilityAction("Silenciar") { silenciar(); true }, CustomAccessibilityAction("Eliminar") { borrar(); true }) }
                .pulsable(.985f, sonido = Sonido.TOQUE, alMantener = { capas.menuChat(c.id) }) { if (abs(x.value) > 1f) cerrar() else nav.ir(Ruta.Charla(c.id)) }.padding(20.dp, 9.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            if (c.esGrupo) AvatarGrupo(c.foto, c.miembros, 58.dp) else Avatar(c.id, 58.dp, compartido = Modifier.viaja("a-${c.id}"))
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Texto(f.titulo(c), Modifier.weight(1f, false), Letra.subtitulo, lineas = 1)
                    if (c.fijado) Icono(Ico.FIJAR, tam = 14.dp, tinte = color.tenue, activo = true, que = "Fijado"); if (c.silenciado) Icono(Ico.CAMPANA_NO, tam = 14.dp, tinte = color.tenue, que = "Silenciado")
                }
                if (escribe != null) Texto(if (c.esGrupo) "${f.nombre(escribe)} está escribiendo…" else "escribiendo…", estilo = Letra.menorFuerte, lineas = 1)
                else if (c.borrador.isNotBlank()) Row { Texto("Borrador: ", estilo = Letra.menorFuerte, color = Senal.rojo); Texto(c.borrador, estilo = Letra.menor, color = color.suave, lineas = 1) }
                else Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (u?.mio == true) Icono(when (u.estado) { Estado.ENVIANDO -> Ico.RELOJ; Estado.ENVIADO -> Ico.PALOMA; else -> Ico.DOBLE }, tam = 15.dp, tinte = color.tenue)
                    val t = when { u == null -> "Di hola"; u.fotos.isNotEmpty() && u.texto.isEmpty() -> if (u.fotos.size == 1) "Foto" else "${u.fotos.size} fotos"; else -> u.texto.replace('\n', ' ') }
                    Texto(if (c.esGrupo && u != null && !u.mio) "${f.nombre(u.de)}: $t" else t, estilo = if (c.sinLeer > 0) Letra.menorFuerte else Letra.menor, color = if (c.sinLeer > 0) color.tinta else color.suave, lineas = 1)
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) { Texto(c.mensajes.lastOrNull()?.let { horaODia(it.a, ahora) } ?: "", estilo = Letra.cifras(Letra.nota), color = if (c.sinLeer > 0) color.tinta else color.tenue); if (c.sinLeer > 0) Insignia(c.sinLeer, fondo = if (c.silenciado) color.tenue else Senal.azul) else Box(Modifier.height(20.dp)) }
        }
    }
}

fun Capas.menuChat(id: String) = menu("Opciones del chat") { v ->
    val f = LocalFame.current; val c = f.chat(id)
    OpcionMenu(Ico.FIJAR, if (c.fijado) "Desfijar" else "Fijar arriba", turno = 0) { v.cerrar(); f.cambiarChat(id) { it.copy(fijado = !it.fijado) } }
    OpcionMenu(Ico.DOBLE, if (c.sinLeer > 0) "Marcar como leído" else "Marcar como no leído", turno = 1) { v.cerrar(); f.cambiarChat(id) { it.copy(sinLeer = if (it.sinLeer > 0) 0 else 1) } }
    OpcionMenu(if (c.silenciado) Ico.CAMPANA else Ico.CAMPANA_NO, if (c.silenciado) "Quitar silencio" else "Silenciar", turno = 2) { v.cerrar(); f.cambiarChat(id) { it.copy(silenciado = !it.silenciado) } }
    OpcionMenu(Ico.ARCHIVAR, if (c.archivado) "Sacar del archivo" else "Archivar", turno = 3) { v.cerrar(); f.cambiarChat(id) { it.copy(archivado = !it.archivado, fijado = false) } }
    OpcionMenu(Ico.BASURA, "Eliminar", turno = 4, peligro = true) { v.cerrar(); confirmarBorrado("¿Eliminar este chat?", "También se borra lo que recuerda de ti.", "Sostén para eliminar") { if (c.esGrupo) f.borrarGrupo(id) else f.vaciar(id) } }
}
