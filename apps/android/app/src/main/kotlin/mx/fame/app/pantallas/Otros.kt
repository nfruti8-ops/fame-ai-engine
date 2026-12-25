package mx.fame.app.pantallas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Fame.Companion.esVideo
import mx.fame.app.nucleo.Social

/** Visor: la foto llega desde donde estaba; se acerca con dos dedos o doble toque y se cierra arrastrando. */
@Composable
fun Visor(r: Ruta.Visor) {
    val nav = LocalNav.current; val pag = rememberPagerState(r.i) { r.fotos.size }; val baja = remember { Animatable(0f) }; val s = rememberCoroutineScope(); var acercado by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f }.background(Color.Black.copy(alpha = (1f - abs(baja.value) / 1400f).coerceIn(.2f, 1f)))) {
        HorizontalPager(pag, Modifier.fillMaxSize(), pageSpacing = 16.dp, userScrollEnabled = !acercado) { i ->
            var z by remember { mutableFloatStateOf(1f) }; var x by remember { mutableFloatStateOf(0f) }; var y by remember { mutableFloatStateOf(0f) }
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (z > 1f) { z = 1f; x = 0f; y = 0f } else z = 2.5f; acercado = z > 1f }) }
                    .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(false); do { val e = awaitPointerEvent(); if (e.changes.size > 1 || z > 1f) { z = (z * e.calculateZoom()).coerceIn(1f, 5f); val p = e.calculatePan(); val lx = size.width * (z - 1) / 2; val ly = size.height * (z - 1) / 2; x = (x + p.x).coerceIn(-lx, lx); y = (y + p.y).coerceIn(-ly, ly); acercado = z > 1f; e.changes.forEach { it.consume() } } } while (e.changes.any { it.pressed }) } }
                    .then(if (acercado) Modifier else Modifier.pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (abs(baja.value) > size.height * .13f) nav.volver() else s.launch { baja.animateTo(0f, spring(.7f, 400f)) } }) { _, d -> s.launch { baja.snapTo(baja.value + d) } } })
                    .graphicsLayer { translationY = baja.value; val k = 1 - (abs(baja.value) / size.height) * .35f; scaleX = k; scaleY = k },
                Alignment.Center,
            ) { if (r.fotos[i].esVideo) Video(r.fotos[i], pag.currentPage == i, Modifier.fillMaxSize()) else Foto(r.fotos[i], Modifier.viaja("${r.origen}-${r.fotos[i]}", RoundedCornerShape(0.dp)).fillMaxSize().graphicsLayer { scaleX = z; scaleY = z; translationX = x; translationY = y }, 1400, ContentScale.Fit, "Foto ${i + 1} de ${r.fotos.size}") }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(14.dp, 7.dp), verticalAlignment = Alignment.CenterVertically) { BotonRedondo(Ico.CERRAR, "Cerrar", fondo = Color.White.copy(alpha = .16f), tinte = Color.White) { nav.volver() }; Spacer(Modifier.weight(1f)); if (r.fotos.size > 1) Texto("${pag.currentPage + 1} de ${r.fotos.size}", estilo = Letra.cifras(Letra.menorFuerte), color = Color.White) }
    }
}

/** Todavía no hay voz: la pantalla lo dice y no aparenta marcar. */
@Composable
fun Llamada(slug: String) {
    val f = LocalFame.current; val nav = LocalNav.current
    Box(Modifier.fillMaxSize()) {
        Graffiti(Mezcla.llamada(), Modifier.fillMaxSize(), deriva = true)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth()) { BotonRedondo(Ico.CERRAR, "Cerrar", fondo = Color.White.copy(alpha = .14f), tinte = Color.White) { nav.volver() } }
            Spacer(Modifier.weight(1f)); Avatar(slug, 164.dp, Modifier.aparece(), compartido = Modifier.viaja("a-$slug"))
            Texto(f.nombre(slug), Modifier.padding(top = 22.dp).aparece(1), Letra.titular, Color.White, centro = true)
            Texto("Las llamadas aún no están disponibles", Modifier.padding(top = 10.dp).aparece(2), Letra.subtitulo, Color.White, centro = true)
            Texto("FAME todavía no tiene voz propia. Cuando la tenga, podrás llamarle desde aquí.", Modifier.padding(top = 6.dp).widthIn(max = 300.dp).aparece(3), Letra.cuerpo, Color(0xFFC0C0C6), centro = true)
            Spacer(Modifier.weight(1.3f)); Boton("Escribirle", Modifier.fillMaxWidth().widthIn(max = 460.dp).aparece(4), Tono.VIDRIO, Ico.CHAT) { nav.volver(); if (nav.actual != Ruta.Charla(slug)) nav.ir(Ruta.Charla(slug)) }
        }
    }
}

@Composable
fun Avisos() {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val ahora = ahoraVivo(); val nuevos = remember { f.vida.avisos.filter { !it.visto }.map { it.id }.toSet() }
    DisposableEffect(Unit) { f.cambiar { v -> v.copy(avisos = v.avisos.map { it.copy(visto = true) }) }; onDispose {} }
    Column(Modifier.fillMaxSize()) {
        Barra("Notificaciones", final = { if (f.vida.avisos.isNotEmpty()) BotonRedondo(Ico.BASURA, "Borrar todas") { f.cambiar { it.copy(avisos = emptyList()) } } }) { nav.volver() }
        if (f.vida.avisos.isEmpty()) Vacio(Ico.CAMPANA, "Todo en calma", "Aquí llegan los comentarios, las publicaciones que programas y tus logros.")
        LazyColumn(contentPadding = PaddingValues(20.dp, 6.dp, 20.dp, 40.dp)) {
            itemsIndexed(f.vida.avisos, { _, x -> x.id }) { i, x ->
                if (i == 0 || !mismoDia(f.vida.avisos[i - 1].a, x.a)) Texto(dia(x.a, ahora), Modifier.padding(top = 14.dp, bottom = 4.dp), Letra.menorFuerte, color.suave)
                Row(Modifier.animateItem().aparece(i).fillMaxWidth().pulsable(.98f) { if (x.tipo == "logro") nav.ir(Ruta.Logros) else if (x.tipo == "publicacion" && x.de != null) nav.ir(Ruta.DePersonaje(x.de)) else if (x.ref != null && f.vida.publicaciones.any { it.id == x.ref }) capas.comentarios(x.ref) }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    if (x.de != null) Avatar(x.de, 48.dp) else Box(Modifier.size(48.dp).clip(CircleShape), Alignment.Center) { Graffiti(Mezcla.portada(0, 4), Modifier.fillMaxSize()); Icono(Ico.TROFEO, tam = 23.dp, tinte = Color.White, activo = true) }
                    Column(Modifier.weight(1f)) { Texto(if (x.tipo == "logro") "Logro: ${x.texto}" else x.texto, estilo = Letra.menor, lineas = 3); Texto(hora(x.a), estilo = Letra.cifras(Letra.nota), color = color.tenue) }
                    if (x.id in nuevos) Box(Modifier.size(9.dp).background(Senal.azul, CircleShape))
                }
            }
        }
    }
}

@Composable
fun Recuerdos(slug: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val ahora = ahoraVivo(); val l = f.chat(slug).recuerdos
    Column(Modifier.fillMaxSize()) {
        Barra("Lo que ${f.nombre(slug)} recuerda", nota = "Guardado solo en este teléfono", final = { if (l.isNotEmpty()) BotonRedondo(Ico.BASURA, "Olvidar todo") { capas.confirmarBorrado("¿Que olvide todo?", "${f.nombre(slug)} dejará de saber esto de ti. El chat no se borra.", "Sostén para olvidar") { f.cambiarChat(slug) { it.copy(recuerdos = emptyList()) } } } }) { nav.volver() }
        if (l.isEmpty()) Vacio(Ico.CHISPA, "Aún no sabe mucho de ti", "Cuéntale algo tuyo y lo recordará en la próxima plática.")
        LazyColumn(contentPadding = PaddingValues(20.dp, 8.dp, 20.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(l.asReversed(), { "${it.at}${it.text}" }) { x -> Row(Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Texto("«${x.text}»"); Texto(dia(x.at, ahora), Modifier.padding(top = 2.dp), Letra.nota, color.tenue) }; BotonRedondo(Ico.CERRAR, "Olvidar esto", tam = 36.dp, fondo = color.hundida) { f.cambiarChat(slug) { c -> c.copy(recuerdos = c.recuerdos - x) } } } }
        }
    }
}

@Composable
fun CrearGrupo() {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current
    val nombre = rememberTextFieldState(); val desc = rememberTextFieldState(); var foto by remember { mutableStateOf<String?>(null) }; val gente = remember { mutableStateListOf<String>() }; var solo by remember { mutableStateOf(false) }
    val elegir = elegirFotos(1) { n -> capas.recortar(f, n.first(), true) { foto = it } }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(14.dp, 7.dp), verticalAlignment = Alignment.CenterVertically) { BotonRedondo(Ico.CERRAR, "Cancelar") { nav.volver() }; Texto("Crear grupo", Modifier.weight(1f), Letra.subtitulo, centro = true); Spacer(Modifier.size(46.dp)) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 8.dp), Arrangement.spacedBy(14.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                Box(Modifier.size(88.dp).pulsable(que = "Foto del grupo", alTocar = elegir).clip(CircleShape).background(color.hundida), Alignment.Center) { foto?.let { Foto(it, Modifier.fillMaxSize(), 300) } ?: Icono(Ico.CAMARA, tam = 30.dp, tinte = color.suave) }
                Campo(nombre, "Nombre del grupo", maximo = 40, estilo = Letra.subtitulo, fondo = color.hundida, teclas = KeyboardOptions(KeyboardCapitalization.Sentences))
                Campo(desc, "Descripción (opcional)", lineas = 3, maximo = 160, fondo = color.hundida, teclas = KeyboardOptions(KeyboardCapitalization.Sentences))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(18.dp)) {
                Texto("Integrantes", estilo = Letra.fuerte); Texto(if (gente.size < 2) "Elige al menos dos" else gente.joinToString { f.nombre(it) }, Modifier.padding(bottom = 14.dp), Letra.menor, color.suave)
                androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(14.dp), maxItemsInEachRow = 3) {
                    f.personajes.forEach { p -> val si = p.slug in gente; val m = motor; val v by androidx.compose.animation.core.animateFloatAsState(if (si) 1f else 0f, m.toque(), label = "")
                        Column(Modifier.weight(1f).pulsable(.92f, sonido = Sonido.CAMBIO, haptica = Toque.SELECCION, rol = androidx.compose.ui.semantics.Role.Checkbox) { if (!gente.remove(p.slug)) gente += p.slug }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box { Avatar(p.slug, 68.dp, Modifier.graphicsLayer { val k = 1f - .06f * v; scaleX = k; scaleY = k }, historia = if (si) true else null); Box(Modifier.align(Alignment.BottomEnd).graphicsLayer { scaleX = v; scaleY = v }.size(25.dp).background(color.superficie, CircleShape).padding(2.dp).background(color.boton, CircleShape), Alignment.Center) { Icono(Ico.PALOMA, tam = 14.dp, tinte = color.enBoton, grosor = 2.8f) } }
                            Texto(p.name, Modifier.padding(top = 5.dp), Letra.nota, lineas = 1)
                        } }
                }
            }
            Grupo { RenglonInterruptor("Solo si los mencionas", solo, "Nadie contesta hasta que escribes su nombre", Ico.CHAT) { solo = it } }
        }
        Boton("Crear grupo", Modifier.padding(16.dp, 10.dp).fillMaxWidth(), activo = nombre.text.isNotBlank() && gente.size >= 2, sonido = Sonido.EXITO) { taller.vibrar(Toque.EXITO); nav.cambiarPor(Ruta.Charla(f.crearGrupo(nombre.text.toString(), desc.text.toString(), foto, gente.toList(), solo))) }
    }
}

@Composable
fun InfoDeGrupo(id: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val c = f.chat(id); if (c.nombre == null) return
    val ed = rememberTextFieldState(c.nombre); val fotos = c.mensajes.flatMap { it.fotos }
    val elegir = elegirFotos(1) { n -> capas.recortar(f, n.first(), true) { r -> f.cambiarChat(id) { it.copy(foto = r) } } }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        Barra("Grupo", final = { if (ed.text.toString() != c.nombre) Boton("Guardar", alto = 44.dp, activo = ed.text.isNotBlank()) { f.cambiarChat(id) { it.copy(nombre = ed.text.trim().toString()) } } }) { nav.volver() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
            Box(Modifier.pulsable(que = "Cambiar foto del grupo", alTocar = elegir)) { AvatarGrupo(c.foto, c.miembros, 112.dp) }
            Campo(ed, "Nombre del grupo", maximo = 40, estilo = Letra.subtitulo); if (c.descripcion.isNotEmpty()) Texto(c.descripcion, color = color.suave, centro = true)
            Grupo("Integrantes") { c.miembros.forEach { m -> Renglon(f.nombre(m), nota = f.motor.personaje(m).occupation.replaceFirstChar { it.uppercase() }, alTocar = { nav.ir(Ruta.DePersonaje(m)) }, cara = m) { if (c.miembros.size > 2) BotonRedondo(Ico.CERRAR, "Sacar a ${f.nombre(m)}", tam = 34.dp, fondo = color.hundida) { f.cambiarChat(id) { it.copy(miembros = it.miembros - m) } } } }
                val faltan = f.personajes.filter { it.slug !in c.miembros }; if (faltan.isNotEmpty()) Renglon("Agregar a alguien", icono = Ico.MAS, alTocar = { capas.menu("Agregar") { v -> faltan.forEachIndexed { i, p -> OpcionMenu(Ico.PERFIL, p.name, p.occupation, i) { v.cerrar(); f.cambiarChat(id) { it.copy(miembros = it.miembros + p.slug) } } } } }) }
            Grupo { RenglonInterruptor("Solo si los mencionas", c.soloSiMenciono, "Nadie contesta hasta que escribes su nombre") { v -> f.cambiarChat(id) { it.copy(soloSiMenciono = v) } }; RenglonInterruptor("Silenciar", c.silenciado) { v -> f.cambiarChat(id) { it.copy(silenciado = v) } } }
            if (fotos.isNotEmpty()) Galeria("Fotos del grupo", fotos, "gr-$id")
            Boton("Eliminar grupo", Modifier.fillMaxWidth(), Tono.PELIGRO, Ico.BASURA) { capas.confirmarBorrado("¿Eliminar este grupo?", "Se borran todos sus mensajes.", "Sostén para eliminar") { nav.aTab(3); f.borrarGrupo(id) } }
        }
    }
}
