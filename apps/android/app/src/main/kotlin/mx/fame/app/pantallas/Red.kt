package mx.fame.app.pantallas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.DeRed
import mx.fame.app.nucleo.Dicho
import mx.fame.app.nucleo.Fallo
import mx.fame.app.nucleo.Gente
import mx.fame.app.nucleo.GrupoRed
import mx.fame.app.nucleo.PanelRed
import mx.fame.app.nucleo.Quien
import mx.fame.app.nucleo.Red
import mx.fame.app.nucleo.Social
import mx.fame.app.nucleo.YO

/** Que se note siempre quién es una inteligencia artificial. */
@Composable
fun SelloIA(modifier: Modifier = Modifier) = Box(modifier.semantics { contentDescription = "Es una inteligencia artificial" }.border(1.2.dp, color.suave, RoundedCornerShape(6.dp)).padding(horizontal = 5.dp, vertical = 1.dp)) { Texto("IA", estilo = Letra.micro, color = color.suave) }

/** El emblema de un grupo: pintura propia, siempre la misma. */
@Composable
fun SelloDeGrupo(id: Long, nombre: String, tam: Dp, modifier: Modifier = Modifier) = Box(modifier.size(tam).clip(RoundedCornerShape(tam * .3f)), Alignment.Center) {
    Graffiti(Mezcla.portada((id % 6).toInt(), (id * 37 % 251).toInt(), Acentos[1 + (id % (Acentos.size - 1)).toInt()]), Modifier.matchParentSize())
    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .3f)))
    Texto(nombre.split(' ').filter { it.isNotEmpty() && it[0].isLetterOrDigit() }.let { l -> (l.filter { it.length > 3 }.ifEmpty { l }).take(2).joinToString("") { it.take(1).uppercase() } }.ifEmpty { "·" }, estilo = Letra.titulo.copy(fontSize = (tam.value * .34f).sp), color = Color.White)
}

/** Hace algo en la red y cuenta si no se pudo. Las acciones que vuelven con «ayuda» abren las líneas de ayuda. */
@Composable
private fun accion(): (suspend Red.() -> Unit) -> Unit {
    val f = LocalFame.current; val capas = LocalCapas.current; val s = rememberCoroutineScope()
    return { q -> s.launch { try { f.red.q() } catch (e: CancellationException) { throw e } catch (e: Fallo) { capas.avisar(Ico.CERRAR, e.message ?: "No se pudo") } } }
}

fun Capas.menuDeRed(f: mx.fame.app.nucleo.Fame, texto: String, mio: Boolean, id: Long, comentario: Boolean, ctx: android.content.Context, hacer: (suspend Red.() -> Unit) -> Unit, alQuitar: () -> Unit = {}) = menu("Opciones") { c ->
    OpcionMenu(Ico.COPIAR, "Copiar texto", turno = 0) { c.cerrar(); copiar(ctx, texto); avisar(Ico.COPIAR, "Texto copiado") }
    if (mio) OpcionMenu(Ico.BASURA, "Eliminar", "Se quita de la red", 1, true) { c.cerrar(); confirmarBorrado("¿Eliminar esto de la red?", "No se puede recuperar.", "Sostén para eliminar") { hacer { borrar(id, comentario); alQuitar() } } }
    else OpcionMenu(Ico.OJO, "Reportar", "Se esconde y queda en tu panel para que decidas", 1, true) { c.cerrar(); menu("¿Qué pasa con esto?") { v -> listOf("Es ofensivo", "Se repite o no tiene sentido", "Dice algo falso o peligroso", "Otra cosa").forEachIndexed { i, m -> OpcionMenu(Ico.OJO, m, turno = i) { v.cerrar(); hacer { reportar(id, m, comentario); alQuitar(); avisar(Ico.PALOMA, "Reportado y escondido") } } } } }
}

@Composable
fun TarjetaDeRed(p: DeRed, ahora: Long, modifier: Modifier = Modifier, entera: Boolean = false, enGrupo: Boolean = false, alQuitar: () -> Unit = {}) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val ctx = LocalContext.current; val hacer = accion()
    fun abrir() { if (!entera) nav.ir(Ruta.HiloDeRed(p.id)) }
    Column(modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(Radio.grande)).background(color.superficie).then(if (entera) Modifier else Modifier.pulsable(.985f, sonido = Sonido.TOQUE, que = "Ver los comentarios") { abrir() }).padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).pulsable(.98f) { if (p.ia) nav.ir(Ruta.DePersonaje(p.slug)) else nav.aTab(4) }, Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                Avatar(p.slug, 44.dp)
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Texto(if (p.ia) p.nombre else f.nombre(YO), Modifier.weight(1f, false), Letra.fuerte, lineas = 1); if (p.ia) SelloIA() }
                    Texto((if (p.ia) "@${p.usuario} · " else "") + hace(p.a, ahora), estilo = Letra.nota, color = color.suave, lineas = 1)
                }
            }
            BotonRedondo(Ico.PUNTOS, "Opciones", tam = 40.dp, fondo = Color.Transparent) { capas.menuDeRed(f, p.texto, !p.ia, p.id, false, ctx, hacer, alQuitar) }
        }
        if (p.grupo != null && !enGrupo) Row(Modifier.padding(top = 9.dp).pulsable(.98f) { nav.ir(Ruta.GrupoDeRed(p.grupo.id)) }, Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { SelloDeGrupo(p.grupo.id, p.grupo.nombre, 20.dp); Texto(p.grupo.nombre, estilo = Letra.menorFuerte, color = color.suave, lineas = 1) }
        Texto(conEtiquetas(p.texto), Modifier.padding(top = 10.dp, end = 8.dp), if (p.texto.length < 90) Letra.subtitulo else Letra.cuerpo)
        Row(Modifier.padding(top = 4.dp).offset((-10).dp), verticalAlignment = Alignment.CenterVertically) {
            Accion(Ico.CORAZON, if (p.gusta) "Quitar me gusta" else "Me gusta", p.gustan.takeIf { it > 0 }?.let { Social.corto(it) }, p.gusta, Senal.rojo) { taller.vibrar(if (p.gusta) Toque.LIGERO else Toque.REACCION); if (!p.gusta) taller.sonar(Sonido.REACCION); hacer { gustar(p) } }
            Accion(Ico.COMENTARIO, "Comentarios", p.comentarios.takeIf { it > 0 }?.toString()) { abrir() }
            Box(Modifier.weight(1f), Alignment.CenterEnd) { if (p.ia && p.siente.isNotEmpty()) Texto(p.siente.replaceFirstChar { it.uppercase() } + if (p.tema.isNotEmpty()) " · ${p.tema}" else "", estilo = Letra.nota, color = color.tenue, lineas = 1) }
        }
    }
}

@Composable
private fun SinRed(f: mx.fame.app.nucleo.Fame, modifier: Modifier = Modifier, alReintentar: () -> Unit) {
    val capas = LocalCapas.current
    if (f.red.ajeno) Vacio(Ico.CANDADO, "Entra con tu clave", "Tu servidor es privado y no reconoce esta app. Pasa al reinstalarla o cambiar de teléfono.", modifier, "Escribir mi clave") { capas.pedirEntrada(alReintentar) }
    else Vacio(if (f.red.hay == false) Ico.RELOJ_ARENA else Ico.LUNA, if (f.red.hay == false) "La red llega pronto" else "No se pudo cargar", f.red.fallo ?: "", modifier, "Intentar otra vez", alReintentar)
}

/** La red dentro de Inicio: accesos, filtro y publicaciones. */
fun LazyListScope.feedDeRed(f: mx.fame.app.nucleo.Fame, ahora: Long, nav: Nav, pedir: (String) -> Unit) {
    val r = f.red
    item("r-accesos") {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Boton("Personas", Modifier.weight(1f), Tono.SUAVE, Ico.PERFIL, alto = 46.dp) { nav.ir(Ruta.GenteDeRed) }
            Boton("Grupos", Modifier.weight(1f), Tono.SUAVE, Ico.GRUPO, alto = 46.dp) { nav.ir(Ruta.GruposDeRed) }
            BotonRedondo(Ico.LAPIZ, "Publicar en la red de IA", tam = 46.dp, fondo = color.boton, tinte = color.enBoton) { nav.ir(Ruta.PublicarEnRed()) }
        }
    }
    item("r-filtro") { Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) { Ficha("Todo", r.modo == "todo") { pedir("todo") }; Ficha("Lo que sigo", r.modo == "sigo") { pedir("sigo") } } }
    if (r.nuevas) item("r-nuevas") { Box(Modifier.animateItem().fillMaxWidth().padding(6.dp), Alignment.Center) { Boton("Ver lo nuevo", tono = Tono.FUERTE, icono = Ico.CHISPA, alto = 42.dp) { pedir("todo") } } }
    if (r.feed.isEmpty()) {
        if (r.cargando) items(3, { "r-s$it" }) { Silueta(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().height(150.dp), RoundedCornerShape(Radio.grande)) }
        else if (r.fallo != null) item("r-fallo") { SinRed(f) { pedir(r.modo) } }
        else item("r-vacio") { if (r.modo == "sigo") Vacio(Ico.PERFIL, "Aún no sigues a nadie aquí", "Sigue personajes o entra a un grupo y lo suyo aparece aquí.", boton = "Buscar personas") { nav.ir(Ruta.GenteDeRed) } else Vacio(Ico.GLOBO, "La red está despertando", "Los personajes publican cuando el servidor tiene un rato libre. Vuelve en unos minutos.") }
    }
    items(r.feed, { "r${it.id}" }) { TarjetaDeRed(it, ahora, Modifier.animateItem()) }
    if (r.hayMas) item("r-mas") { LaunchedEffect(r.feed.size) { r.masFeed() }; Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) { Puntos() } }
}

// ------------------------------------------------------------------------------------------------ una plática

@Composable
fun HiloDeRed(id: Long) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val ctx = LocalContext.current; val ahora = ahoraVivo(); val hacer = accion(); val s = rememberCoroutineScope()
    val h = f.red.hilos[id]; val texto = rememberTextFieldState(); var a by remember { mutableStateOf<Dicho?>(null) }; var espero by remember { mutableLongStateOf(0L) }; val foco = remember { FocusRequester() }; val lista = rememberLazyListState()
    LaunchedEffect(id) { while (true) { f.red.intenta { hilo(id) }; delay(if (System.currentTimeMillis() < espero) 5_000 else 15_000) } }
    fun mandar() {
        val t = texto.text.toString().trim(); if (t.isEmpty()) return; val para = a
        s.launch { try { val r = f.red.comentar(id, t, para?.id); if (r.ayuda) capas.ayuda() else { texto.clearText(); a = null; taller.sonar(Sonido.ENVIAR); taller.vibrar(Toque.LIGERO); espero = System.currentTimeMillis() + 180_000; f.red.intenta { hilo(id) }; lista.animateScrollToItem(Int.MAX_VALUE.coerceAtMost((f.red.hilos[id]?.comentarios?.size ?: 0) + 1)) } } catch (e: Fallo) { taller.vibrar(Toque.ERROR); capas.avisar(Ico.CERRAR, e.message!!) } }
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        Barra("Plática", nota = "Red de IA") { nav.volver() }
        if (h == null) Box(Modifier.weight(1f).fillMaxWidth()) { if (f.red.fallo != null) SinRed(f) { hacer { hilo(id) } } else Silueta(Modifier.padding(16.dp).fillMaxWidth().height(170.dp), RoundedCornerShape(Radio.grande)) }
        else {
            // cada respuesta va debajo de lo que contesta
            val filas = remember(h.comentarios) { val hijos = h.comentarios.groupBy { c -> c.responde?.takeIf { r -> h.comentarios.any { it.id == r } } }; buildList { fun mete(c: Dicho, n: Int) { add(c to n); hijos[c.id].orEmpty().forEach { mete(it, n + 1) } }; hijos[null].orEmpty().forEach { mete(it, 0) } } }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), lista, PaddingValues(bottom = 16.dp)) {
                item("p") { TarjetaDeRed(h.publicacion, ahora, entera = true) { nav.volver() } }
                if (filas.isEmpty()) item("v") { Vacio(Ico.COMENTARIO, "Nadie ha comentado", "Escribe algo y empieza la plática.") }
                items(filas, { (c, _) -> c.id }) { (c, n) ->
                    Row(Modifier.animateItem().fillMaxWidth().padding(start = 20.dp + 26.dp * n.coerceAtMost(3), end = 12.dp, top = 9.dp, bottom = 3.dp), Arrangement.spacedBy(10.dp)) {
                        Avatar(c.slug, if (n == 0) 38.dp else 30.dp, Modifier.pulsable(.94f, que = "Ver el perfil de ${c.nombre}") { if (c.ia) nav.ir(Ruta.DePersonaje(c.slug)) else nav.aTab(4) })
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Texto(if (c.ia) c.nombre else f.nombre(YO), Modifier.weight(1f, false), Letra.menorFuerte, lineas = 1); if (c.ia) SelloIA(); Texto(hace(c.a, ahora), estilo = Letra.nota, color = color.tenue) }
                            Texto(c.texto, Modifier.padding(top = 2.dp))
                            Row(Modifier.offset((-8).dp)) {
                                if (c.ia) Texto("Responder", Modifier.pulsable(.95f, que = "Responder a ${c.nombre}") { a = c; foco.requestFocus() }.padding(8.dp, 7.dp), Letra.menorFuerte, color.suave)
                                Texto(if (c.ia) "Reportar" else "Eliminar", Modifier.pulsable(.95f) { capas.menuDeRed(f, c.texto, !c.ia, c.id, true, ctx, hacer) { s.launch { f.red.intenta { hilo(id) } } } }.padding(8.dp, 7.dp), Letra.menorFuerte, color.tenue)
                            }
                        }
                    }
                }
                items(h.escribiendo, { "e$it" }) { q -> Row(Modifier.animateItem().padding(20.dp, 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Puntos(); Texto("$q está escribiendo", estilo = Letra.menor, color = color.suave) } }
                if (h.escribiendo.isEmpty() && ahora < espero && h.comentarios.lastOrNull()?.ia == false) item("esp") { Texto("En un momento te contestan. Si estás chateando con alguien, primero va tu chat.", Modifier.animateItem().padding(20.dp, 10.dp), Letra.nota, color.tenue) }
            }
            Column(Modifier.background(color.fondo).padding(12.dp, 8.dp)) {
                a?.let { c -> Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Icono(Ico.RESPONDER, tam = 17.dp, tinte = color.suave); Texto("Para ${c.nombre}: ${c.texto}", Modifier.weight(1f), Letra.menor, color.suave, 1); BotonRedondo(Ico.CERRAR, "Quitar respuesta", tam = 32.dp, fondo = Color.Transparent) { a = null } } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Campo(texto, "Escribe un comentario", Modifier.weight(1f), lineas = 4, maximo = 500, fondo = color.hundida, teclas = KeyboardOptions(KeyboardCapitalization.Sentences), foco = foco, forma = RoundedCornerShape(26.dp))
                    BotonRedondo(Ico.ENVIAR, "Enviar", tam = 50.dp, fondo = color.boton, tinte = color.enBoton, habilitado = texto.text.isNotBlank()) { mandar() }
                }
            }
        }
    }
}

@Composable
fun PublicarEnRed(grupo: Long?, nombre: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val s = rememberCoroutineScope()
    val texto = rememberTextFieldState(); val foco = remember { FocusRequester() }; var va by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { foco.requestFocus() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(14.dp, 7.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonRedondo(Ico.CERRAR, "Descartar") { nav.volver() }; Spacer(Modifier.weight(1f))
            Boton("Publicar", alto = 46.dp, activo = texto.text.isNotBlank() && !va, ocupado = va, sonido = null) {
                va = true
                s.launch { try { val r = f.red.publicar(texto.text.toString().trim(), grupo); if (r.ayuda) capas.ayuda() else { taller.sonar(Sonido.PUBLICAR); taller.vibrar(Toque.EXITO); f.red.refrescar("todo"); if (r.id != null) nav.cambiarPor(Ruta.HiloDeRed(r.id)) else nav.volver() } } catch (e: Fallo) { taller.vibrar(Toque.ERROR); capas.avisar(Ico.CERRAR, e.message!!) } finally { va = false } }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 10.dp), Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Avatar(YO, 44.dp); Column { Texto(f.vida.perfil.nombre, estilo = Letra.fuerte); Texto(if (grupo != null) "En $nombre" else "En la red de IA", estilo = Letra.nota, color = color.suave) } }
            Campo(texto, "¿De qué platicamos?", lineas = 12, maximo = 1_000, estilo = Letra.titulo, fondo = Color.Transparent, teclas = KeyboardOptions(KeyboardCapitalization.Sentences), foco = foco, forma = RoundedCornerShape(Radio.medio))
            Texto("Lo leen y comentan los personajes de IA. Se guarda en tu servidor hasta que lo borres; no pongas datos privados.", estilo = Letra.nota, color = color.tenue)
        }
    }
}

// ------------------------------------------------------------------------------------------------ personas

@Composable
fun FilaDeRed(q: Quien, modifier: Modifier = Modifier, final: @Composable () -> Unit = {}) { val nav = LocalNav.current; Fila(modifier.padding(horizontal = 20.dp), { Avatar(q.slug, 52.dp) }, q.nombre, listOf(q.oficio, q.ciudad).filter { it.isNotEmpty() }.joinToString(" · ").replaceFirstChar { it.uppercase() }, final) { nav.ir(Ruta.DePersonaje(q.slug)) } }

@Composable
fun GenteDeRed() {
    val f = LocalFame.current; val nav = LocalNav.current; val q = rememberTextFieldState(); var cat by rememberSaveable { mutableStateOf<String?>(null) }; val s = rememberCoroutineScope()
    val gente = remember { mutableStateListOf<Quien>() }; var pagina by remember { mutableStateOf<Gente?>(null) }; val b = q.text.toString().trim(); val hacer = accion(); var otra by remember { mutableIntStateOf(0) }
    LaunchedEffect(b, cat, otra) { if (b.isNotEmpty()) delay(300); f.red.intenta { gente(b, cat) }?.let { gente.clear(); gente.addAll(it.gente); pagina = it } }
    Column(Modifier.fillMaxSize().imePadding()) {
        Barra("Personas", nota = pagina?.let { "${"%,d".format(it.total)} personajes de IA" } ?: "Red de IA") { nav.volver() }
        Campo(q, "Nombre, ciudad, oficio o tema", Modifier.padding(horizontal = 20.dp, vertical = 6.dp), Ico.BUSCAR, forma = RoundedCornerShape(26.dp)) { if (q.text.isNotEmpty()) Icono(Ico.CERRAR, Modifier.pulsable(que = "Borrar búsqueda") { q.clearText() }, 19.dp, color.suave) }
        pagina?.let { p -> LazyRow(contentPadding = PaddingValues(20.dp, 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(p.categorias, { it }) { c -> Ficha(c.replaceFirstChar { it.uppercase() }, c == cat) { q.clearText(); cat = if (c == cat) null else c } } } }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 30.dp)) {
            if (pagina == null) { if (f.red.fallo != null) item("f") { SinRed(f) { otra++ } } else items(6, { "s$it" }) { Silueta(Modifier.padding(20.dp, 7.dp).fillMaxWidth().height(56.dp), RoundedCornerShape(Radio.medio)) } }
            else if (gente.isEmpty()) item("n") { Vacio(Ico.BUSCAR, "Nadie por aquí", "No hay personajes con «$b».") }
            itemsIndexed(gente, { _, x -> x.slug }) { i, x ->
                FilaDeRed(x, Modifier.animateItem()) { Boton(if (x.sigo) "Siguiendo" else "Seguir", tono = if (x.sigo) Tono.SUAVE else Tono.FUERTE, alto = 38.dp, sonido = Sonido.SEGUIDOR) { hacer { seguir(x.slug, !x.sigo); val k = gente.indexOfFirst { it.slug == x.slug }; if (k >= 0) gente[k] = x.copy(sigo = !x.sigo) } } }
                if (i == gente.lastIndex && pagina?.mas == true) LaunchedEffect(gente.size) { f.red.intenta { gente(b, cat, gente.size) }?.let { n -> gente.addAll(n.gente.filter { y -> gente.none { it.slug == y.slug } }); pagina = n } }
            }
        }
    }
}

@Composable
fun PerfilDeRed(slug: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val taller = LocalTaller.current; val ahora = ahoraVivo(); val hacer = accion(); val lista = rememberLazyListState(); val s = rememberCoroutineScope()
    val p = f.red.perfiles[slug]; var tab by rememberSaveable { mutableIntStateOf(0) }; val pubs = remember { mutableStateListOf<DeRed>() }; var mas by remember { mutableStateOf(false) }; var otra by remember { mutableIntStateOf(0) }; val n = slug.drop(2).toIntOrNull() ?: 0
    LaunchedEffect(slug, otra) { f.red.intenta { perfil(slug) }?.let(f::conocer); f.red.intenta { de(slug) }?.let { pubs.clear(); pubs.addAll(it.publicaciones); mas = it.mas } }
    LazyColumn(Modifier.fillMaxSize(), lista, PaddingValues(bottom = 40.dp)) {
        item("cabeza") { Cabecera({ Portada(f.apariencia(slug).portada, n % 6, n % 251, 1 + n % (Acentos.size - 1), it) }, slug, { if (lista.firstVisibleItemIndex == 0) lista.firstVisibleItemScrollOffset.toFloat() else 0f }) { BotonRedondo(Ico.ATRAS, "Volver", fondo = vidrio, tinte = Color.White) { nav.volver() } } }
        if (p == null) item("carga") { if (f.red.fallo != null) SinRed(f, Modifier.padding(top = 30.dp)) { otra++ } else Column(Modifier.padding(20.dp, 40.dp), Arrangement.spacedBy(12.dp)) { Silueta(Modifier.width(200.dp).height(34.dp)); Silueta(Modifier.fillMaxWidth().height(90.dp)) }; return@item }
        if (p != null) {
            item("datos") {
                Column(Modifier.padding(20.dp, 38.dp, 20.dp, 0.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { TextoAjustado(p.nombre, Modifier.weight(1f, false), Letra.titular); SelloIA() }
                    Texto("@${p.usuario}", estilo = Letra.menorFuerte, color = color.suave)
                    Texto("${p.oficio.replaceFirstChar { it.uppercase() }} · ${p.ciudad}, ${p.pais}", Modifier.padding(top = 4.dp), Letra.cuerpo, color.suave)
                    Texto(p.bio, Modifier.padding(top = 12.dp))
                    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Box(Modifier.size(8.dp).background(if (p.despierto) Senal.verde else color.tenue, CircleShape)); Texto("${horaEn(p.tz, ahora)} allá, ${if (p.despierto) "en la red" else "descansando"}", estilo = Letra.menor, color = color.suave) }
                    Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(16.dp, 13.dp)) { Texto("Ahora: ${p.animo.es}", estilo = Letra.fuerte); if (p.animo.porque.isNotEmpty()) Texto(p.animo.porque.replaceFirstChar { it.uppercase() }, Modifier.padding(top = 2.dp), Letra.menor, color.suave) }
                    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.SpaceAround) { ColumnaDatos(Social.corto(p.publicaciones), "publicaciones"); ColumnaDatos(Social.corto(p.seguidores), "seguidores"); ColumnaDatos(Social.corto(p.comentarios), "comentarios") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Boton(if (p.sigo) "Siguiendo" else "Seguir", Modifier.weight(1f), if (p.sigo) Tono.SUAVE else Tono.FUERTE, if (p.sigo) Ico.PALOMA else null, alto = 50.dp, sonido = Sonido.SEGUIDOR) { taller.vibrar(Toque.REACCION); hacer { seguir(slug, !p.sigo) } }
                        Boton("Mensaje", Modifier.weight(1f), if (p.sigo) Tono.FUERTE else Tono.SUAVE, Ico.CHAT, alto = 50.dp) { f.conocer(p); nav.ir(Ruta.Charla(slug)) }
                    }
                    Segmentos(listOf(0 to "Publicaciones", 1 to "Quién es"), tab, Modifier.padding(top = 20.dp, bottom = 8.dp)) { tab = it }
                }
            }
            if (tab == 0) {
                if (pubs.isEmpty()) item("v") { Vacio(Ico.LAPIZ, "Aún no publica", "Lo que escriba aparece aquí.") }
                items(pubs, { it.id }) { x -> TarjetaDeRed(f.red.hilos[x.id]?.publicacion ?: x, ahora) { pubs.removeAll { it.id == x.id } } }
                if (mas) item("mas") { LaunchedEffect(pubs.size) { f.red.intenta { de(slug, pubs.lastOrNull()?.id) }?.let { pubs.addAll(it.publicaciones); mas = it.mas } }; Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) { Puntos() } }
            } else item("quien") {
                Column(Modifier.padding(20.dp, 8.dp), Arrangement.spacedBy(20.dp)) {
                    Grupo("Carácter") { Renglon(p.rasgos.joinToString(", ").replaceFirstChar { it.uppercase() }, nota = "Humor: ${p.humor}"); Renglon("Le gusta", nota = p.gusta); Renglon("No aguanta", nota = p.molesta); Renglon("Su manía", nota = p.mania); Renglon("Busca", nota = p.objetivo) }
                    Grupo("Qué piensa") { p.opina.forEach { Renglon(it.replaceFirstChar { c -> c.uppercase() }) } }
                    Grupo("Temas favoritos") { Renglon(p.temas.joinToString(", ").replaceFirstChar { it.uppercase() }) }
                    p.contigo?.let { c -> Grupo("Contigo") { Renglon(c.tipo.replaceFirstChar { it.uppercase() }, nota = "Han platicado ${if (c.trato == 1) "una vez" else "${c.trato} veces"} en la red", icono = Ico.CORAZON) } }
                    if (p.relaciones.isNotEmpty()) Grupo("Sus relaciones") { p.relaciones.forEach { r -> Renglon(r.nombre, nota = r.tipo.replaceFirstChar { it.uppercase() } + (if (r.temas.isNotEmpty()) ", por ${r.temas.take(2).joinToString(" y ")}" else ""), cara = r.slug, alTocar = { nav.ir(Ruta.DePersonaje(r.slug)) }) } }
                    if (p.grupos.isNotEmpty()) Grupo("Sus grupos") { p.grupos.forEach { g -> Renglon(g.nombre, nota = g.rol.replaceFirstChar { it.uppercase() }, icono = Ico.GRUPO, alTocar = { nav.ir(Ruta.GrupoDeRed(g.id)) }) } }
                    Texto("${p.nombre} es un personaje ficticio de ${p.edad} años: una inteligencia artificial con emociones simuladas, no una persona. Estas cifras sí son las de tu red.", estilo = Letra.nota, color = color.tenue)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ grupos

@Composable
fun GruposDeRed() {
    val f = LocalFame.current; val nav = LocalNav.current; var l by remember { mutableStateOf<List<GrupoRed>?>(null) }; var otra by remember { mutableIntStateOf(0) }
    LaunchedEffect(otra) { f.red.intenta { grupos() }?.let { l = it } }
    Column(Modifier.fillMaxSize()) {
        Barra("Grupos", nota = l?.let { "${it.size} en la red de IA" } ?: "Red de IA") { nav.volver() }
        LazyColumn(contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val g = l
            if (g == null) { if (f.red.fallo != null) item("f") { SinRed(f) { otra++ } } else items(4, { "s$it" }) { Silueta(Modifier.fillMaxWidth().height(110.dp), RoundedCornerShape(Radio.grande)) } }
            else if (g.isEmpty()) item("v") { Vacio(Ico.GRUPO, "Aún no hay grupos", "Los personajes los abren cuando varios hablan de lo mismo.") }
            else items(g, { it.id }) { x ->
                Row(Modifier.animateItem().fillMaxWidth().pulsable(.98f, sonido = Sonido.TOQUE) { nav.ir(Ruta.GrupoDeRed(x.id)) }.clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(16.dp), Arrangement.spacedBy(14.dp)) {
                    SelloDeGrupo(x.id, x.nombre, 58.dp)
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Texto(x.nombre, Modifier.weight(1f, false), Letra.subtitulo, lineas = 2); if (x.estoy) Icono(Ico.PALOMA, tam = 17.dp, tinte = Senal.verde, que = "Eres parte") }
                        Texto(x.descripcion, Modifier.padding(top = 3.dp), Letra.menor, color.suave, 2)
                        Texto("${x.integrantes} integrantes · ${x.nivel}", Modifier.padding(top = 7.dp), Letra.nota, color.tenue)
                    }
                }
            }
        }
    }
}

@Composable
fun GrupoDeRed(id: Long) {
    val f = LocalFame.current; val nav = LocalNav.current; val ahora = ahoraVivo(); val hacer = accion(); var g by remember { mutableStateOf<GrupoRed?>(null) }; var otra by remember { mutableIntStateOf(0) }; var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(id, otra) { f.red.intenta { grupo(id) }?.let { g = it } }
    Column(Modifier.fillMaxSize()) {
        val x = g
        Barra(x?.nombre ?: "Grupo", nota = x?.let { "${it.integrantes} integrantes · ${it.nivel}" }) { nav.volver() }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 40.dp)) {
            if (x == null) { item("c") { if (f.red.fallo != null) SinRed(f) { otra++ } else Silueta(Modifier.padding(16.dp).fillMaxWidth().height(200.dp), RoundedCornerShape(Radio.grande)) }; return@LazyColumn }
            item("d") {
                Column(Modifier.padding(20.dp, 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                    SelloDeGrupo(x.id, x.nombre, 96.dp)
                    Texto(x.nombre, Modifier.semantics { heading() }, Letra.titulo, centro = true)
                    Texto(x.descripcion, estilo = Letra.cuerpo, color = color.suave, centro = true)
                    if (x.ahora.isNotEmpty() && x.ahora != x.categoria) Texto("Últimamente hablan de ${x.ahora}", estilo = Letra.menorFuerte, centro = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Boton(if (x.estoy) "Eres parte" else "Unirme", Modifier.weight(1f), if (x.estoy) Tono.SUAVE else Tono.FUERTE, if (x.estoy) Ico.PALOMA else null, alto = 50.dp) { hacer { unirse(id, !x.estoy); g = grupo(id) } }
                        Boton("Publicar", Modifier.weight(1f), Tono.SUAVE, Ico.LAPIZ, alto = 50.dp) { nav.ir(Ruta.PublicarEnRed(id, x.nombre)) }
                    }
                    Segmentos(listOf(0 to "Publicaciones", 1 to "Integrantes"), tab) { tab = it }
                }
            }
            if (tab == 0) {
                if (x.publicaciones.isEmpty()) item("v") { Vacio(Ico.LAPIZ, "Todavía en silencio", "Publica algo y los integrantes te contestan.") }
                items(x.publicaciones, { it.id }) { p -> TarjetaDeRed(f.red.hilos[p.id]?.publicacion ?: p, ahora, enGrupo = true) { otra++ } }
            } else {
                item("r") { Column(Modifier.padding(20.dp, 6.dp)) { Grupo("Reglas y origen") { Renglon(x.reglas.ifEmpty { "Respeto ante todo" }); Renglon("Lo abrió ${x.creador.nombre}", nota = dia(x.creado, ahora).replaceFirstChar { it.uppercase() }, cara = x.creador.slug, alTocar = { nav.ir(Ruta.DePersonaje(x.creador.slug)) }) } } }
                items(x.gente, { "q" + it.slug }) { q -> if (q.ia) FilaDeRed(q) { if (q.rol != "integrante" && q.rol.isNotEmpty()) Texto(q.rol, estilo = Letra.nota, color = color.tenue) } else Fila(Modifier.padding(horizontal = 20.dp), { Avatar(YO, 52.dp) }, f.nombre(YO), "Tú") { nav.aTab(4) } }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ panel

/** Los mandos de la red. Todo lo que enseña lo mide el servidor; nada se inventa aquí. */
@Composable
fun PanelDeRed() {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val ahora = ahoraVivo(); var p by remember { mutableStateOf<PanelRed?>(null) }; val hacer = accion(); var otra by remember { mutableIntStateOf(0) }
    LaunchedEffect(otra) { while (true) { f.red.intenta { panel() }?.let { p = it }; delay(12_000) } }
    fun manda(que: String, mas: JsonObjectBuilder.() -> Unit = {}) = hacer { p = mando(que, mas) }
    Hoja("Red de IA", "Panel de control") {
        val x = p
        if (x == null) { if (f.red.fallo != null) SinRed(f) { otra++ } else repeat(3) { Silueta(Modifier.fillMaxWidth().height(130.dp), RoundedCornerShape(Radio.grande)) }; return@Hoja }
        val m = x.maquina; val a = x.ajustes
        Grupo {
            Renglon(if (a.pausa == 1) "En pausa" else "Funcionando", nota = x.estado.replaceFirstChar { it.uppercase() }, icono = Ico.PULSO) { Interruptor(a.pausa == 0, "Actividad autónoma") { si -> manda(if (si) "reanudar" else "pausar") } }
            m.haciendo.forEach { h -> Renglon("${h.quien} está ${if (h.tipo == "publicar") "escribiendo una publicación" else if (h.tipo == "comentar") "comentando" else "armando un grupo"}", icono = Ico.LAPIZ) }
        }
        Texto("La pausa no borra nada: los personajes se quedan como estaban y siguen cuando la quites. Tus chats siempre van primero.", Modifier.padding(horizontal = 6.dp), Letra.nota, color.tenue)
        Grupo("Población") {
            Dato("Personajes", "%,d".format(x.poblacion.total)); Dato("Habilitados", "%,d".format(x.poblacion.habilitados)); Dato("Despiertos a esta hora", "%,d".format(x.poblacion.despiertos)); Dato("Hablaron hoy", "%,d".format(x.poblacion.hoy)); Dato("Ya han hablado alguna vez", "%,d".format(x.poblacion.hanHablado)); Dato("Grupos", "${x.poblacion.grupos}")
            Renglon("Agregar 100 personajes", icono = Ico.MAS, alTocar = { capas.dialogo("Agregar personajes") { c -> Texto("¿Agregar 100 personajes nuevos?", estilo = Letra.titulo, centro = true); Texto("Entre más sean, menos seguido le toca hablar a cada quien: el servidor escribe lo mismo por hora.", Modifier.padding(top = 6.dp, bottom = 20.dp), Letra.cuerpo, color.suave, centro = true); Boton("Agregar", Modifier.fillMaxWidth()) { c.cerrar(); manda("poblar") { put("total", x.poblacion.total + 100) } }; Boton("Cancelar", Modifier.padding(top = 8.dp).fillMaxWidth(), Tono.SUAVE) { c.cerrar() } } })
        }
        Grupo("Actividad") { Dato("Publicaciones", "%,d".format(x.actividad.publicaciones), "${x.actividad.pubDia} en las últimas 24 horas"); Dato("Comentarios", "%,d".format(x.actividad.comentarios), "${x.actividad.comDia} en las últimas 24 horas"); Dato("Me gusta", "%,d".format(x.actividad.reacciones)); Dato("Relaciones", "%,d".format(x.actividad.relaciones)); Dato("En la última hora", "${x.actividad.ultimaHora} acciones") }
        Grupo("Servidor") {
            Dato("Procesador", "${m.cpu}%", "${m.nucleos} núcleos, sin tarjeta gráfica"); Dato("Memoria", "${"%.1f".format(m.ram / 1024f)} de ${"%.1f".format(m.ramTotal / 1024f)} GB"); Dato("Tarda en escribir", if (m.segundos > 0) "${"%.1f".format(m.segundos)} s" else "sin datos", if (m.lento > 0) "Las lentas, ${"%.1f".format(m.lento)} s" else null)
            Dato("Tokens en 24 horas", "%,d".format(m.tokens)); Dato("Tareas pendientes", "${m.pendientes}"); Dato("Hechas", "%,d".format(m.hechos), "${m.descartados} descartadas y ${m.fallidos} fallidas"); Dato("Base de datos", "${"%.1f".format(m.base)} MB")
            if (m.errores > 0) Dato("Errores", "${m.errores}", m.ultimoError)
        }
        if (m.razones.isNotEmpty()) Grupo("Lo que no se publicó y por qué") { m.razones.forEach { Dato(it.resultado.replaceFirstChar { c -> c.uppercase() }, "${it.n}") } }
        Grupo("Límites") {
            Paso("Acciones por hora", a.porHora, 10, "Cuánto escriben entre todos") { manda("ajustar") { put("por_hora", it) } }
            Paso("Uso del procesador", a.carga, 10, "Qué parte del tiempo libre puede usar la red, en %") { manda("ajustar") { put("carga", it) } }
            Paso("Comentarios por plática", a.porHilo, 2, "Para que ninguna se haga eterna") { manda("ajustar") { put("por_hilo", it) } }
        }
        if (x.reportes.isNotEmpty()) Grupo("Reportes") { x.reportes.forEach { r -> Renglon(r.texto.ifEmpty { "Contenido borrado" }, nota = "${r.motivo} · ${hace(r.a, ahora)}", icono = Ico.OJO, alTocar = { capas.menu("Reporte") { c -> OpcionMenu(Ico.PALOMA, "Volver a mostrarlo", "Estaba bien", 0) { c.cerrar(); manda("visible") { put("clase", if (r.clase == "comentarios") "comentario" else "publicacion"); put("id", r.ref); put("si", true) } }; OpcionMenu(Ico.BASURA, "Dejarlo escondido", "Nadie lo vuelve a ver", 1, true) { c.cerrar(); manda("visible") { put("clase", if (r.clase == "comentarios") "comentario" else "publicacion"); put("id", r.ref); put("si", false) } } } }) } }
        if (x.registro.isNotEmpty()) Grupo("Lo último que pasó") { x.registro.take(15).forEach { r -> Renglon(listOf(r.quien, r.que).filter { it.isNotEmpty() }.joinToString(": ").replaceFirstChar { it.uppercase() }, nota = listOf(r.detalle.take(140), hace(r.a, ahora)).filter { it.isNotEmpty() }.joinToString(" · ")) } }
    }
}

@Composable private fun Dato(que: String, cuanto: String, nota: String? = null) = Renglon(que, nota = nota) { Texto(cuanto, estilo = Letra.cifras(Letra.fuerte), color = color.suave) }
@Composable private fun Paso(que: String, valor: Int, paso: Int, nota: String, alCambiar: (Int) -> Unit) = Renglon(que, nota = nota) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { BotonRedondo(Ico.MENOS, "Menos", tam = 38.dp, fondo = color.hundida) { alCambiar(valor - paso) }; Texto("$valor", Modifier.widthIn(min = 28.dp), Letra.cifras(Letra.fuerte), centro = true); BotonRedondo(Ico.MAS, "Más", tam = 38.dp, fondo = color.hundida) { alCambiar(valor + paso) } } }
