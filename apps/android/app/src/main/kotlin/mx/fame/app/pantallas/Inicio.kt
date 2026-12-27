package mx.fame.app.pantallas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.AYUDA
import mx.fame.app.nucleo.Fame
import mx.fame.app.nucleo.LIA
import mx.fame.app.nucleo.Publicacion
import mx.fame.app.nucleo.Social
import mx.fame.app.nucleo.YO

/** Etiquetas en negritas; lo demás igual. */
fun conEtiquetas(t: String) = buildAnnotatedString {
    var i = 0
    for (m in Regex("#[\\p{L}\\p{N}_]{2,30}").findAll(t)) { append(t.substring(i, m.range.first)); pushStyle(SpanStyle(fontWeight = FontWeight.Bold)); append(m.value); pop(); i = m.range.last + 1 }
    append(t.substring(i))
}

@Composable
fun Inicio() {
    val f = LocalFame.current; val nav = LocalNav.current; val ahora = ahoraVivo(); val m = motor; val taller = LocalTaller.current
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(40_000); f.refrescarSiHaceFalta() } // si solo ibas de paso a platicar, no le quita el turno a tu mensaje
    LaunchedEffect(ahora) { f.ahora = ahora }
    LaunchedEffect(nav.feed) { if (nav.feed == 1 && f.red.feed.isEmpty()) f.red.refrescar() }
    val feed = remember(f.vida.publicaciones) { f.vida.publicaciones.filter { !it.historia }.sortedByDescending { it.a } }
    val lista = rememberLazyListState()
    // jalar para pedir una publicación nueva
    val jala = remember { Animatable(0f) }; val s = rememberCoroutineScope(); val umbral = with(LocalDensity.current) { 88.dp.toPx() }
    var listo by remember { mutableStateOf(false) }
    val oye = remember { object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { if (jala.value <= 0 || available.y >= 0) return Offset.Zero; val d = maxOf(available.y, -jala.value); s.launch { jala.snapTo(jala.value + d) }; return Offset(0f, d) }
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (available.y <= 0 || source != NestedScrollSource.UserInput) return Offset.Zero
            s.launch { jala.snapTo((jala.value + available.y * .45f * (1 - jala.value / (umbral * 2.4f)).coerceAtLeast(.1f))) }
            val ya = jala.value > umbral; if (ya != listo) { listo = ya; if (ya) taller.vibrar(Toque.UMBRAL) }
            return Offset(0f, available.y)
        }
        override suspend fun onPreFling(available: Velocity): Velocity { if (jala.value <= 0f) return Velocity.Zero; if (jala.value > umbral) { taller.sonar(Sonido.CAMBIO); if (nav.feed == 1) s.launch { f.red.refrescar() } else f.pedirPublicacion() }; listo = false; jala.animateTo(0f, spring(.7f, 320f)); return available }
    } }
    Box(Modifier.fillMaxSize().nestedScroll(oye)) {
        Graffiti(Mezcla.cabecera(color), Modifier.fillMaxWidth().height(270.dp).graphicsLayer { translationY = if (lista.firstVisibleItemIndex == 0) -lista.firstVisibleItemScrollOffset * .55f else -size.height; val e = 1f + jala.value / size.height; scaleY = e; scaleX = e; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 0f) })
        LazyColumn(Modifier.fillMaxSize().graphicsLayer { translationY = jala.value }, lista, PaddingValues(bottom = AltoBarra + 24.dp)) {
            item("cabeza") {
                Row(Modifier.statusBarsPadding().padding(start = 20.dp, end = 14.dp, top = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Marca(Modifier.weight(1f).semantics { heading() }, tam = Letra.titular.copy(fontSize = 36.sp, fontWeight = FontWeight(800)), animada = false)
                    val n = f.vida.avisos.count { !it.visto }
                    Box { BotonRedondo(Ico.CAMPANA, "Notificaciones", fondo = color.fondo.copy(alpha = .55f)) { nav.ir(Ruta.Avisos) }; Insignia(n, Modifier.align(Alignment.TopEnd).offset(3.dp, (-2).dp), Senal.rojo) }
                }
            }
            item("historias") { FilaHistorias(Modifier.padding(top = 16.dp, bottom = 10.dp)) }
            if (!f.soloLia) item("cual") { Segmentos(listOf(0 to "Tu círculo", 1 to "Red de IA"), nav.feed, Modifier.padding(16.dp, 6.dp)) { nav.feed = it } }
            if (nav.feed == 1) { feedDeRed(f, ahora, nav) { m -> s.launch { f.red.refrescar(m) } }; return@LazyColumn }
            f.generando?.let { g -> item("generando") { Escribiendose(g, Modifier.animateItem()) } }
            f.falloFeed?.let { e -> item("fallo") { Row(Modifier.animateItem().padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Icono(Ico.LUNA, tam = 20.dp, tinte = color.suave); Texto(e, Modifier.weight(1f), Letra.menor, color.suave); Boton("Reintentar", tono = Tono.SUAVE, alto = 40.dp) { f.pedirPublicacion() } } } }
            if (feed.isEmpty() && f.generando == null) item("vacio") { Vacio(Ico.LAPIZ, "Todavía no hay nada aquí", if (f.soloLia) "Jala hacia abajo para que Lía publique, o publica tú." else "Jala hacia abajo para que un personaje publique, o publica tú.", boton = "Publicar") { nav.ir(Ruta.Publicar()) } }
            itemsIndexed(feed, { _, p -> p.id }) { i, p -> TarjetaPublicacion(p, ahora, Modifier.animateItem(tween(260), m.resorte(.85f, 360f), tween(160)).then(if (i < 4) Modifier.aparece(i + 1, clave = "feed") else Modifier)) }
        }
        val giro = if (jala.value > 1f) (jala.value / umbral).coerceAtMost(1f) else 0f
        if (giro > 0f) Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 66.dp).size(42.dp).graphicsLayer { alpha = giro; scaleX = .6f + .4f * giro; scaleY = scaleX }.background(color.boton, CircleShape), Alignment.Center) { Icono(if (nav.feed == 1) Ico.GIRAR else Ico.LAPIZ, tam = 20.dp, tinte = color.enBoton, dibujo = giro) }
    }
}

@Composable
fun FilaHistorias(modifier: Modifier = Modifier) {
    val f = LocalFame.current; val nav = LocalNav.current; val c = color
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        item("yo") {
            val hay = f.historias(YO).isNotEmpty()
            Column(Modifier.width(70.dp).pulsable(.92f, que = if (hay) "Ver tu historia" else "Crear historia") { nav.ir(if (hay) Ruta.Historia(YO) else Ruta.Publicar(historia = true)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (hay) Avatar(YO, 68.dp, historia = (f.vida.vistas["h:$YO"] ?: 0) < f.historias(YO).maxOf { it.a })
                else Box(Modifier.size(68.dp).drawBehind { drawCircle(c.suave, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())))) }, Alignment.Center) { Icono(Ico.MAS, tam = 24.dp) }
                LetraHasta(1.25f) { TextoAjustado("Tu historia", Modifier.padding(top = 6.dp), Letra.nota, minimo = 9.sp) }
            }
        }
        items(f.personajes, { it.slug }) { p ->
            val vista = f.vida.vistas["h:${p.slug}"] ?: 0; val ult = f.historias(p.slug).maxOfOrNull { it.a } ?: 0
            Column(Modifier.width(70.dp).pulsable(.92f, que = "Ver la historia de ${p.name}") { nav.ir(Ruta.Historia(p.slug)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(p.slug, 68.dp, historia = vista < ult || f.ahora - vista > 3 * 3_600_000, compartido = Modifier.viaja("h-${p.slug}"))
                Texto(p.name, Modifier.padding(top = 6.dp), Letra.nota, lineas = 1)
            }
        }
    }
}

/** Silueta de la publicación que el personaje está escribiendo en este momento en el servidor. */
@Composable
private fun Escribiendose(slug: String, modifier: Modifier) = Column(modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Avatar(slug, 42.dp); Texto("${LocalFame.current.nombre(slug)} está escribiendo una publicación", Modifier.weight(1f), Letra.menorFuerte, color.suave); Puntos() }
    Silueta(Modifier.padding(top = 12.dp).fillMaxWidth().height(150.dp), RoundedCornerShape(Radio.grande))
}

@Composable
fun TarjetaPublicacion(p: Publicacion, ahora: Long, modifier: Modifier = Modifier, enPerfil: Boolean = false) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val ctx = LocalContext.current; val m = motor
    val ap = if (p.de == YO) null else f.apariencia(p.de)
    val estallido = remember { Animatable(0f) }; val s = rememberCoroutineScope()
    fun gustar(si: Boolean) { if (si) { taller.vibrar(Toque.REACCION); taller.sonar(Sonido.REACCION); s.launch { estallido.snapTo(0f); estallido.animateTo(1f, tween(if (m.quieto) 1 else 780)) } } else taller.vibrar(Toque.LIGERO); f.publicacion(p.id) { it.copy(meGusta = si) } }
    val doble = Modifier.pointerInput(p.id) { detectTapGestures(onDoubleTap = { gustar(true) }) }
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 13.dp)) {
        if (!enPerfil) Row(Modifier.padding(bottom = 11.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f).pulsable(.98f) { if (p.de == YO) nav.aTab(4) else nav.ir(Ruta.DePersonaje(p.de)) }, Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                Avatar(p.de, 42.dp)
                Column { Texto(f.nombre(p.de), estilo = Letra.fuerte, lineas = 1); Texto(hace(p.a, ahora), estilo = Letra.nota, color = color.suave) }
            }
            BotonRedondo(Ico.PUNTOS, "Opciones", tam = 40.dp, fondo = Color.Transparent) { capas.menuPublicacion(f, p, ctx) }
        }
        Box {
            if (p.fotos.isNotEmpty()) FotosDePublicacion(p) { gustar(true) }
            else if (p.texto.length <= 240) {
                // el texto es la imagen
                val e = (p.id.hashCode() and 0xFFFF) % 6; val claro = Mezcla.clara(e)
                val acento = Acentos.getOrElse(ap?.acento ?: 0) { Color.Unspecified }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.grande)).then(if (color.oscuro) Modifier.border(1.dp, color.linea, RoundedCornerShape(Radio.grande)) else Modifier).then(doble).heightIn(min = 190.dp), Alignment.CenterStart) {
                    Graffiti(Mezcla.portada(e, p.id.hashCode() and 0xFF, acento), Modifier.matchParentSize())
                    Box(Modifier.matchParentSize().background(if (claro) Color.White.copy(alpha = .28f) else Color.Black.copy(alpha = .38f)))
                    val tam = when { p.texto.length < 60 -> 30; p.texto.length < 130 -> 24; else -> 20 }
                    Texto(conEtiquetas(p.texto), Modifier.padding(24.dp), Letra.titulo.copy(fontSize = tam.sp, lineHeight = (tam * 1.24f).sp, fontWeight = FontWeight(650)), if (claro) Color(0xFF0B0B0C) else Color.White)
                }
            } else Texto(conEtiquetas(p.texto), Modifier.then(doble))
            if (estallido.value > 0f && estallido.value < 1f) EstallidoCorazon(estallido.value, Modifier.matchParentSize())
        }
        if (p.fotos.isNotEmpty() && p.texto.isNotEmpty()) Texto(conEtiquetas(p.texto), Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 6.dp).offset((-10).dp), verticalAlignment = Alignment.CenterVertically) {
            Accion(Ico.CORAZON, if (p.meGusta) "Quitar me gusta" else "Me gusta", if (p.a == 0L) null else Social.corto(Social.meGusta(p, ahora)).takeIf { it != "0" }, p.meGusta, Senal.rojo) { gustar(!p.meGusta) }
            Accion(Ico.COMENTARIO, "Comentarios", p.comentarios.size.takeIf { it > 0 }?.toString()) { capas.comentarios(p.id) }
            Accion(Ico.COMPARTIR, "Compartir", null) { capas.compartir(f, ctx, nav, p) }
            Box(Modifier.weight(1f).padding(end = 6.dp), Alignment.CenterEnd) { if (p.a > 0) TextoAjustado(Social.vistas(p, ahora).let { if (it == 1) "1 vista" else "${Social.corto(it)} vistas" } + " en FAME", estilo = Letra.cifras(Letra.nota), color = color.suave, minimo = 9.sp) }
            Accion(Ico.GUARDAR, if (p.guardada) "Quitar de guardados" else "Guardar", null, p.guardada, color.tinta, Modifier.offset(20.dp)) { f.publicacion(p.id) { it.copy(guardada = !it.guardada) } }
        }
    }
}

@Composable
internal fun Accion(i: Ico, que: String, n: String?, activo: Boolean = false, tono: Color = color.tinta, modifier: Modifier = Modifier, alTocar: () -> Unit) = Row(modifier.heightIn(min = 46.dp).pulsable(.82f, haptica = null, que = que, alTocar = alTocar).padding(horizontal = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Icono(i, tam = 24.dp, tinte = if (activo) tono else color.tinta, activo = activo, que = que)
    if (n != null) Contador(n, estilo = Letra.menorFuerte)
}

/** Corazón con burbujas y onda, donde se tocó dos veces. */
@Composable
private fun EstallidoCorazon(t: Float, modifier: Modifier) = Box(modifier, Alignment.Center) {
    val e = 1 - (1 - t) * (1 - t)
    androidx.compose.foundation.Canvas(Modifier.size(190.dp)) {
        drawCircle(Color.White.copy(alpha = .5f * (1 - t)), size.minDimension / 2 * e, style = Stroke(10.dp.toPx() * (1 - t)))
        repeat(9) { i -> val a = i / 9f * 2 * PI.toFloat() + .3f; val r = size.minDimension / 2 * (.35f + .62f * e); drawCircle(if (i % 2 == 0) Senal.rojo else Color.White, (5.5f - i % 3).dp.toPx() * (1 - t), center + Offset(cos(a) * r, sin(a) * r)) }
    }
    val k = if (t < .3f) t / .3f * 1.2f else if (t < .45f) 1.2f - (t - .3f) / .15f * .2f else 1f
    Icono(Ico.CORAZON, Modifier.graphicsLayer { scaleX = k; scaleY = k; alpha = if (t > .7f) (1 - t) / .3f else 1f }, 84.dp, Color.White, true)
}

@Composable
private fun FotosDePublicacion(p: Publicacion, alDoble: () -> Unit) {
    val nav = LocalNav.current; val pag = rememberPagerState { p.fotos.size }
    Box(Modifier.fillMaxWidth().aspectRatio(.92f).clip(RoundedCornerShape(Radio.grande))) {
        HorizontalPager(pag, Modifier.fillMaxSize()) { i ->
            Foto(p.fotos[i], Modifier.viaja("${p.id}-${p.fotos[i]}", RoundedCornerShape(Radio.grande)).fillMaxSize().semantics { onClick("Abrir") { nav.ir(Ruta.Visor(p.fotos, i, p.id)); true } }.pointerInput(p.id) { detectTapGestures(onDoubleTap = { alDoble() }, onTap = { nav.ir(Ruta.Visor(p.fotos, i, p.id)) }) }.graphicsLayer { val d = (pag.currentPage - i) + pag.currentPageOffsetFraction; val s = 1f + .08f * kotlin.math.abs(d); scaleX = s; scaleY = s }, 900, que = "Foto ${i + 1} de ${p.fotos.size}")
        }
        if (p.fotos.size > 1) Row(Modifier.align(Alignment.BottomCenter).padding(12.dp).background(Color.Black.copy(alpha = .4f), CircleShape).padding(8.dp, 6.dp), Arrangement.spacedBy(5.dp)) { repeat(p.fotos.size) { i -> Box(Modifier.size(if (i == pag.currentPage) 16.dp else 6.dp, 6.dp).background(Color.White.copy(alpha = if (i == pag.currentPage) 1f else .5f), CircleShape)) } }
    }
}

fun Capas.menuPublicacion(f: Fame, p: Publicacion, ctx: android.content.Context) = menu("Opciones") { c ->
    OpcionMenu(Ico.COPIAR, "Copiar texto", turno = 0) { c.cerrar(); copiar(ctx, p.texto); avisar(Ico.COPIAR, "Texto copiado") }
    OpcionMenu(Ico.GUARDAR, if (p.guardada) "Quitar de guardados" else "Guardar", "Lo encuentras en tu perfil", 1) { c.cerrar(); f.publicacion(p.id) { it.copy(guardada = !it.guardada) } }
    if (p.de == YO) OpcionMenu(Ico.BASURA, "Eliminar", "También se van sus comentarios", 2, true) { c.cerrar(); confirmarBorrado("¿Eliminar esta publicación?", "No se puede recuperar.", "Sostén para eliminar") { f.publicacion(p.id) { null } } }
    else OpcionMenu(Ico.OJO, "No me interesa", "Se quita de tu inicio", 2) { c.cerrar(); f.publicacion(p.id) { null } }
}

fun copiar(ctx: android.content.Context, t: String) { ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("FAME", t)) }

fun Capas.confirmarBorrado(titulo: String, nota: String, boton: String, hacer: () -> Unit) = dialogo(titulo) { c ->
    Box(Modifier.size(64.dp).background(Senal.rojo.copy(alpha = .13f), CircleShape), Alignment.Center) { Icono(Ico.BASURA, tam = 28.dp, tinte = Senal.rojo) }
    Texto(titulo, Modifier.padding(top = 16.dp), Letra.titulo, centro = true)
    Texto(nota, Modifier.padding(top = 6.dp, bottom = 22.dp), Letra.cuerpo, color.suave, centro = true)
    BotonSostener(boton, Modifier.fillMaxWidth()) { c.cerrar(); hacer() }
    Boton("Cancelar", Modifier.padding(top = 8.dp).fillMaxWidth(), Tono.SUAVE) { c.cerrar() }
}

fun Capas.compartir(f: Fame, ctx: android.content.Context, nav: Nav, p: Publicacion) = menu("Compartir") { c ->
    fun manda(id: String) { if (f.enviar(id, "Mira esta publicación de ${f.nombre(p.de)}: «${p.texto}»", p.fotos)) nav.ir(Ruta.Charla(id)) }
    if (f.soloLia) OpcionMenu(Ico.ENVIAR, "Mandársela a Lía", "Se la enseñas en su chat", 0) { c.cerrar(); manda(LIA) }
    else OpcionMenu(Ico.ENVIAR, "Mandar a un personaje", "Se la enseñas en su chat", 0) { c.cerrar(); elegirPersonaje("¿A quién?", grupos = true, alElegir = ::manda) }
    OpcionMenu(Ico.COMPARTIR, "Compartir fuera de FAME", "Con otra app de tu teléfono", 1) { c.cerrar(); ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${f.nombre(p.de)} en FAME (personaje ficticio): ${p.texto}".let { if (p.de == YO) p.texto else it }), null)) }
}

fun Capas.comentarios(id: String) = hoja("Comentarios", alta = true) { _ ->
    val f = LocalFame.current; val nav = LocalNav.current; val p = f.vida.publicaciones.find { it.id == id } ?: return@hoja
    val texto = rememberTextFieldState(); val taller = LocalTaller.current; val ahora = ahoraVivo(); val capas = LocalCapas.current
    Texto(if (p.comentarios.isEmpty()) "Comentarios" else "${p.comentarios.size} comentarios", Modifier.padding(vertical = 8.dp).semantics { heading() }, Letra.subtitulo)
    val lista = rememberLazyListState()
    LaunchedEffect(p.comentarios.size) { if (p.comentarios.isNotEmpty()) lista.animateScrollToItem(p.comentarios.lastIndex) }
    LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(min = 180.dp).desvanecer(10.dp, 14.dp), lista, PaddingValues(20.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        if (p.comentarios.isEmpty() && f.contestando != id) item { Vacio(Ico.COMENTARIO, "Nadie ha comentado", if (p.de == YO) (if (f.soloLia) "Lía comenta cuando el servidor está despierto." else "Los personajes comentan cuando el servidor está despierto.") else "Escribe algo: ${f.nombre(p.de)} te contesta.") }
        itemsIndexed(p.comentarios, { i, _ -> i }) { i, x ->
            Row(Modifier.animateItem().aparece(i, clave = i), Arrangement.spacedBy(12.dp)) {
                Avatar(x.de, 38.dp)
                Column { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Texto(f.nombre(x.de), estilo = Letra.menorFuerte); Texto(hace(x.a, ahora), estilo = Letra.nota, color = color.tenue) }; Texto(x.texto, Modifier.padding(top = 2.dp)) }
            }
        }
        if (f.contestando == id) item("escribe") { Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Avatar(p.de, 38.dp); Puntos() } }
    }
    Row(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        fun mandar() { val t = texto.text.toString(); if (t.isBlank()) return; if (f.comentarYo(id, t)) { taller.sonar(Sonido.ENVIAR); taller.vibrar(Toque.LIGERO); texto.clearText() } else { taller.vibrar(Toque.ERROR); if ("crisis" in f.motor.revisar(t).marcas) capas.ayuda() else capas.avisar(Ico.CERRAR, "Ese contenido no está permitido") } }
        Campo(texto, "Escribe un comentario", Modifier.weight(1f), lineas = 4, maximo = 400, fondo = color.hundida, teclas = KeyboardOptions(KeyboardCapitalization.Sentences), forma = RoundedCornerShape(26.dp))
        BotonRedondo(Ico.ENVIAR, "Enviar", tam = 50.dp, fondo = color.boton, tinte = color.enBoton, habilitado = texto.text.isNotBlank()) { mandar() }
    }
}

// ------------------------------------------------------------------------------------------------ publicar

@Composable
fun Publicar(historia: Boolean, inicial: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current
    val texto = rememberTextFieldState(inicial); val fotos = remember { mutableStateListOf<String>() }
    var esHistoria by rememberSaveable { mutableStateOf(historia) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    val elegir = elegirFotos(6, videos = true) { n -> fotos.addAll(n.take(6 - fotos.size)) }
    val listo = texto.text.isNotBlank() || fotos.isNotEmpty()
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(14.dp, 7.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonRedondo(Ico.CERRAR, "Descartar") { nav.volver() }
            Spacer(Modifier.weight(1f))
            Boton("Publicar", alto = 46.dp, activo = listo, sonido = null) {
                when (val r = f.publicar(texto.text.toString(), fotos.toList(), esHistoria)) {
                    is Fame.Publicado.Si -> { taller.sonar(Sonido.PUBLICAR); taller.vibrar(Toque.EXITO); nav.aTab(0); capas.avisar(Ico.PALOMA, if (esHistoria) "Tu historia está lista" else "Publicado en FAME") { if (esHistoria) nav.ir(Ruta.Historia(YO)) else capas.comentarios(r.id) } }
                    Fame.Publicado.No -> { taller.sonar(Sonido.ERROR); taller.vibrar(Toque.ERROR); capas.avisar(Ico.CERRAR, "Ese contenido no está permitido en FAME") }
                    Fame.Publicado.Ayuda -> capas.ayuda()
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Avatar(YO, 44.dp); Column { Texto(f.vida.perfil.nombre, estilo = Letra.fuerte); Texto(if (esHistoria) "Historia · 24 horas" else "Publicación", estilo = Letra.nota, color = color.suave) } }
            Campo(texto, "¿Qué está pasando?", lineas = 12, maximo = 500, estilo = Letra.titulo, fondo = Color.Transparent, teclas = KeyboardOptions(KeyboardCapitalization.Sentences), foco = foco, forma = RoundedCornerShape(Radio.medio))
            if (fotos.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(fotos, { it }) { n -> Box(Modifier.animateItem().size(130.dp, 164.dp).clip(RoundedCornerShape(Radio.medio))) { Foto(n, Modifier.fillMaxSize(), 400); BotonRedondo(Ico.CERRAR, "Quitar foto", Modifier.align(Alignment.TopEnd).padding(7.dp), 32.dp, Color.Black.copy(alpha = .55f), Color.White) { fotos.remove(n) } } }
            }
        }
        Row(Modifier.padding(14.dp, 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            BotonRedondo(Ico.FOTO, "Agregar fotos o videos", tam = 50.dp, habilitado = fotos.size < 6, alTocar = elegir)
            Segmentos(listOf(false to "Publicación", true to "Historia"), esHistoria, Modifier.weight(1f)) { esHistoria = it }
        }
    }
}
