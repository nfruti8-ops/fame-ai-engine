package mx.fame.app.pantallas

import android.graphics.Path as NPath
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlinx.coroutines.flow.first
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Calidad
import mx.fame.app.nucleo.Fame
import mx.fame.app.nucleo.LIA
import mx.fame.app.nucleo.Modo
import mx.fame.app.nucleo.Movimiento
import mx.fame.app.nucleo.Tema
import mx.fame.app.nucleo.esDeRed

sealed interface Ruta {
    data object Pestanas : Ruta
    data class Charla(val id: String) : Ruta
    data class DePersonaje(val slug: String) : Ruta
    data class Estudio(val slug: String) : Ruta
    data class Recuerdos(val slug: String) : Ruta
    data class Programar(val slug: String) : Ruta
    data class Historia(val de: String) : Ruta
    data class Visor(val fotos: List<String>, val i: Int, val origen: String) : Ruta
    data class Llamada(val slug: String, val entrante: Boolean = false) : Ruta
    data class DeGrupo(val id: String) : Ruta
    data object CrearGrupo : Ruta
    data class Publicar(val historia: Boolean = false, val texto: String = "") : Ruta
    data object Avisos : Ruta
    data object Ajustes : Ruta
    data class Seccion(val cual: String) : Ruta
    data class DeLia(val cual: String) : Ruta
    data class DeAgente(val cual: String) : Ruta
    data class DeInforme(val id: String) : Ruta
    data object EditarPerfil : Ruta
    data object Estadisticas : Ruta
    data object Logros : Ruta
    data object Componentes : Ruta
    data class HiloDeRed(val id: Long) : Ruta
    data class PublicarEnRed(val grupo: Long? = null, val nombre: String = "") : Ruta
    data object GenteDeRed : Ruta
    data object GruposDeRed : Ruta
    data class GrupoDeRed(val id: Long) : Ruta
    data object PanelDeRed : Ruta
}

@Stable
class Nav(inicial: List<Ruta> = listOf(Ruta.Pestanas), tab: Int = 0) {
    val pila = mutableStateListOf<Ruta>().apply { addAll(inicial) }
    var tab by mutableIntStateOf(tab)
    var atras = false; private set
    val actual get() = pila.last()
    fun ir(r: Ruta) { if (actual != r) { atras = false; pila += r } }
    fun volver() { if (pila.size > 1) { atras = true; pila.removeAt(pila.lastIndex) } }
    fun aTab(i: Int) { atras = true; while (pila.size > 1) pila.removeAt(pila.lastIndex); tab = i }
    /** Abre un chat sin dejar debajo la pantalla desde la que se creó. */
    fun cambiarPor(r: Ruta) { atras = false; if (pila.size > 1) pila[pila.lastIndex] = r else pila += r }
    /** Dónde se tocó para cambiar el tema: de ahí nace el círculo. */
    var origenTema by mutableStateOf<Offset?>(null)
    var barraCompacta by mutableStateOf(false)
    /** En Inicio: 0 tu círculo, 1 la red de IA. */
    var feed by mutableIntStateOf(0)
}
val LocalNav = staticCompositionLocalOf<Nav> { error("sin navegación") }
val LocalCompartido = compositionLocalOf<SharedTransitionScope?> { null }
val LocalPantalla = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** El mismo elemento en dos pantallas viaja de una a otra. */
@Composable
fun Modifier.viaja(clave: Any, forma: Shape = CircleShape): Modifier {
    val s = LocalCompartido.current ?: return this
    val p = LocalPantalla.current ?: return this
    if (motor.quieto) return this
    val m = motor
    return with(s) { this@viaja.sharedElement(rememberSharedContentState(clave), p, boundsTransform = { _, _ -> m.resorte(.82f, 360f) }, clipInOverlayDuringTransition = OverlayClip(forma)) }
}

/** Ajustes → tema, tipografía, motores y calidad para todo lo de abajo. */
@Composable
fun ConTema(f: Fame, taller: Taller, capas: Capas, oscuroSistema: Boolean, calidad: Calidad, reducidoSistema: Boolean = false, contenido: @Composable () -> Unit) {
    val a = f.vida.ajustes
    val oscuro = when (a.tema) { Tema.SISTEMA -> oscuroSistema; Tema.CLARO -> false; Tema.OSCURO -> true }
    val c = remember(oscuro, a.altoContraste) { (if (oscuro) Oscuro else Claro).let { if (a.altoContraste) it.contrastado() else it } }
    val mov = if (reducidoSistema) Movimiento.REDUCIDO else a.movimiento
    val d = androidx.compose.ui.platform.LocalDensity.current
    CompositionLocalProvider(
        LocalFame provides f, LocalTaller provides taller, LocalCapas provides capas, LocalAjustes provides a, LocalColores provides c, LocalMotores provides remember(mov) { Motores(mov) }, LocalCalidad provides calidad,
        androidx.compose.ui.platform.LocalDensity provides Density(d.density, d.fontScale * a.textoGrande), content = contenido,
    )
}

/** Cambio de tema: la app nueva aparece dentro de un círculo que crece desde el dedo. */
@Composable
fun FundidoDeTema(nav: Nav, contenido: @Composable () -> Unit) {
    val capa = rememberGraphicsLayer(); val m = motor
    var vieja by remember { mutableStateOf<ImageBitmap?>(null) }
    val p = remember { Animatable(1f) }
    val f = LocalFame.current
    LaunchedEffect(Unit) {
        snapshotFlow { nav.origenTema }.collect { o ->
            if (o == null || temaPendiente == null) return@collect
            if (!m.quieto) { vieja = runCatching { capa.toImageBitmap() }.getOrNull(); p.snapTo(0f) }
            val t = temaPendiente!!; temaPendiente = null
            f.ajustar { it.copy(tema = t) }
            if (vieja != null) { withFrame(); withFrame(); p.animateTo(1f, tween(620)) }
            vieja = null; nav.origenTema = null
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().drawWithContent { capa.record { this@drawWithContent.drawContent() }; drawLayer(capa) }) { contenido() }
        val img = vieja
        if (img != null) Canvas(Modifier.fillMaxSize()) {
            val o = nav.origenTema ?: center
            val r = hypot(maxOf(o.x, size.width - o.x), maxOf(o.y, size.height - o.y)) * p.value
            val hueco = NPath().apply { fillType = NPath.FillType.EVEN_ODD; addRect(0f, 0f, size.width, size.height, NPath.Direction.CW); addCircle(o.x, o.y, r, NPath.Direction.CW) }
            clipPath(hueco.asComposePath()) { drawImage(img) }
        }
    }
}
private suspend fun withFrame() = androidx.compose.runtime.withFrameNanos { }
internal var temaPendiente: Tema? = null
fun Nav.cambiarTema(t: Tema, desde: Offset) { temaPendiente = t; origenTema = desde }

@Composable
fun Raiz(nav: Nav, capas: Capas, encima: @Composable BoxScope.() -> Unit = {}) {
    val f = LocalFame.current
    // celebraciones: una a la vez y solo si no hay otra ventana abierta
    LaunchedEffect(Unit) {
        snapshotFlow { f.celebraciones.isNotEmpty() && !capas.abiertas && nav.actual !is Ruta.Historia }.collect { si ->
            if (si) { kotlinx.coroutines.delay(500); val h = f.celebraciones.removeAt(0); capas.dialogo(h.titulo) { c -> Logro(h, c::cerrar) { c.cerrar(); nav.ir(Ruta.Publicar(texto = "${h.titulo}. ${h.texto} #FAME")) } } }
        }
    }
    CompositionLocalProvider(LocalNav provides nav) {
        FundidoDeTema(nav) {
            Escenario(capas, encima = encima) {
                AnimatedContent(f.vida.adulto && f.vida.perfil.nombre.isNotEmpty(), transitionSpec = { fadeIn(tween(420)) + scaleIn(tween(520), .96f) togetherWith fadeOut(tween(260)) + scaleOut(tween(300), 1.04f) }, label = "acceso") { dentro ->
                    if (!dentro) Bienvenida() else Pantallas(nav)
                }
            }
        }
    }
}

@Composable
private fun Pantallas(nav: Nav) {
    val m = motor; val memoria = rememberSaveableStateHolder()
    BackHandler(nav.pila.size > 1 || nav.tab != 0) { if (nav.pila.size > 1) nav.volver() else nav.tab = 0 }
    SharedTransitionLayout {
        CompositionLocalProvider(LocalCompartido provides this) {
            AnimatedContent(
                nav.actual,
                transitionSpec = {
                    val t = if (nav.atras) initialState else targetState
                    if (m.quieto) fadeIn(tween(110)) togetherWith fadeOut(tween(90))
                    else when (t) {
                        is Ruta.Visor, is Ruta.Historia -> fadeIn(tween(220)) togetherWith fadeOut(tween(200))
                        is Ruta.Publicar, is Ruta.PublicarEnRed, is Ruta.Programar, is Ruta.CrearGrupo, is Ruta.Llamada -> if (nav.atras) fadeIn(tween(200)) togetherWith slideOutVertically(m.entra(320)) { it } + fadeOut(tween(260)) else slideInVertically(m.resorte(.9f, 330f)) { it } togetherWith fadeOut(tween(240)) + scaleOut(tween(300), .96f)
                        else -> if (nav.atras) slideInHorizontally(m.resorte(1f, 380f)) { -it / 5 } + fadeIn(tween(180)) togetherWith slideOutHorizontally(m.resorte(1f, 380f)) { it } + fadeOut(tween(260))
                        else slideInHorizontally(m.resorte(.95f, 380f)) { it } + fadeIn(tween(160)) togetherWith slideOutHorizontally(m.resorte(1f, 380f)) { -it / 5 } + fadeOut(tween(220))
                    }.apply { targetContentZIndex = if (nav.atras) -nav.pila.size.toFloat() else nav.pila.size.toFloat() }
                },
                label = "pantallas",
            ) { r ->
                CompositionLocalProvider(LocalPantalla provides this) {
                    memoria.SaveableStateProvider(r.toString()) { Box(Modifier.fillMaxSize().background(color.fondo)) { Pantalla(r) } }
                }
            }
        }
    }
}

@Composable
private fun Pantalla(r: Ruta) = when (r) {
    Ruta.Pestanas -> AnimatedContent(LocalFame.current.vida.modo, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "modo") { if (it == Modo.AGENTE) PantallaAgente() else Pestanas() }
    is Ruta.Charla -> Conversacion(r.id)
    is Ruta.DePersonaje -> if (r.slug.esDeRed) PerfilDeRed(r.slug) else PerfilDePersonaje(r.slug)
    is Ruta.Estudio -> Estudio(r.slug)
    is Ruta.Recuerdos -> Recuerdos(r.slug)
    is Ruta.Programar -> Programar(r.slug)
    is Ruta.Historia -> Historias(r.de)
    is Ruta.Visor -> Visor(r)
    is Ruta.Llamada -> Llamada(r.slug, r.entrante)
    is Ruta.DeGrupo -> InfoDeGrupo(r.id)
    Ruta.CrearGrupo -> CrearGrupo()
    is Ruta.Publicar -> Publicar(r.historia, r.texto)
    Ruta.Avisos -> Avisos()
    Ruta.Ajustes -> PantallaAjustes()
    is Ruta.Seccion -> SeccionAjustes(r.cual)
    is Ruta.DeLia -> Lia(r.cual)
    is Ruta.DeAgente -> DeAgente(r.cual)
    is Ruta.DeInforme -> PantallaInforme(r.id)
    Ruta.EditarPerfil -> EditarPerfil()
    Ruta.Estadisticas -> Estadisticas()
    Ruta.Logros -> Logros()
    Ruta.Componentes -> Componentes()
    is Ruta.HiloDeRed -> HiloDeRed(r.id)
    is Ruta.PublicarEnRed -> PublicarEnRed(r.grupo, r.nombre)
    Ruta.GenteDeRed -> GenteDeRed()
    Ruta.GruposDeRed -> GruposDeRed()
    is Ruta.GrupoDeRed -> GrupoDeRed(r.id)
    Ruta.PanelDeRed -> PanelDeRed()
}

/** Espacio que las listas dejan abajo para que la barra flotante no tape nada. */
val AltoBarra = 104.dp

@Composable
private fun Pestanas() {
    val nav = LocalNav.current; val m = motor; val memoria = rememberSaveableStateHolder()
    val oye = remember { object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { if (available.y < -6) nav.barraCompacta = true else if (available.y > 6) nav.barraCompacta = false; return Offset.Zero }
    } }
    Box(Modifier.fillMaxSize().nestedScroll(oye)) {
        AnimatedContent(
            nav.tab,
            transitionSpec = { val d = if (targetState > initialState) 1 else -1; if (m.quieto) fadeIn(tween(100)) togetherWith fadeOut(tween(80)) else (fadeIn(tween(240, 40)) + slideInHorizontally(m.entra(340)) { it / 14 * d }) togetherWith (fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { -it / 20 * d }) },
            label = "pestañas",
        ) { t -> memoria.SaveableStateProvider(t) { when (t) { 0 -> Inicio(); 1 -> if (LocalFame.current.soloLia) PerfilDePersonaje(LIA, pestana = true) else Descubrir(); 3 -> Mensajes(); else -> MiPerfil() } } }
        BarraInferior(Modifier.align(Alignment.BottomCenter))
    }
}

/** Cápsula flotante: el indicador se estira hacia la pestaña nueva. Se encoge al bajar por una lista. */
@Composable
private fun BarraInferior(modifier: Modifier) {
    val nav = LocalNav.current; val f = LocalFame.current; val m = motor; val c = color
    val k by animateFloatAsState(if (nav.barraCompacta) 1f else 0f, m.resorte(.85f, 300f), label = "")
    val paso = ((androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 46) / 5f).coerceAtMost(62f).dp
    val a by animateDpAsState(paso * nav.tab, m.resorte(.72f, 520f), label = ""); val b by animateDpAsState(paso * nav.tab, m.resorte(.86f, 230f), label = "")
    val capas = LocalCapas.current
    val sinLeer = f.chats.values.filter { !it.silenciado && !it.archivado }.sumOf { it.sinLeer }
    val forma = RoundedCornerShape(36.dp)
    Box(modifier.navigationBarsPadding().padding(bottom = 12.dp).graphicsLayer { val s = 1f - .12f * k; scaleX = s; scaleY = s; translationY = 8.dp.toPx() * k }.flota(forma, 22.dp).clip(forma).background(c.elevada.copy(alpha = .97f)).padding(7.dp)) {
        Box(Modifier.offset { IntOffset(minOf(a, b).roundToPx(), 0) }.width(paso + (if (a > b) a - b else b - a)).height(54.dp).clip(CircleShape).background(c.hundida))
        Row(horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
            for ((i, q) in listOf(Ico.INICIO to "Inicio", Ico.BUSCAR to if (f.soloLia) f.nombre(LIA) else "Descubrir", Ico.MAS to "Crear", Ico.CHAT to "Mensajes", Ico.PERFIL to "Perfil").withIndex()) {
                val activa = i == nav.tab && i != 2
                Box(Modifier.width(paso).height(54.dp).semantics { contentDescription = q.second + if (i == 3 && sinLeer > 0) ", $sinLeer sin leer" else ""; selected = activa }.pulsable(.84f, sonido = Sonido.TOQUE, haptica = Toque.SELECCION) { if (i == 2) capas.menuCrear(nav) else { nav.barraCompacta = false; nav.tab = i } }, Alignment.Center) {
                    if (i == 2) Box(Modifier.size(46.dp).background(c.boton, CircleShape), Alignment.Center) { Icono(q.first, tam = 22.dp, tinte = c.enBoton, grosor = 2.2f) }
                    else if (i == 1 && f.soloLia) Avatar(LIA, if (activa) 30.dp else 27.dp)
                    else { val t by animateColorAsState(if (activa) c.tinta else c.suave, m.entra(200), label = ""); Icono(q.first, tam = 25.dp, tinte = t, activo = activa) }
                    if (i == 3) Insignia(sinLeer, Modifier.align(Alignment.TopEnd).offset((-6).dp, 5.dp))
                }
            }
        }
    }
}

/** Menú flotante sobre el contenido desenfocado. */
fun Capas.menuCrear(nav: Nav) = menu("Crear") { c ->
    fun ir(r: Ruta) { c.cerrar(); nav.ir(r) }
    if (LocalFame.current.soloLia) {
        OpcionMenu(Ico.CHAT, "Escribirle a Lía", "Te contesta a su manera", 0) { ir(Ruta.Charla(LIA)) }
        OpcionMenu(Ico.TELEFONO, "Llamarla", "Platican de corrido, con su voz", 1) { ir(Ruta.Llamada(LIA)) }
        OpcionMenu(Ico.LAPIZ, "Nueva publicación", "Lía la ve y te comenta", 2) { ir(Ruta.Publicar()) }
        OpcionMenu(Ico.CIRCULO, "Nueva historia", "Dura 24 horas", 3) { ir(Ruta.Publicar(historia = true)) }
        OpcionMenu(Ico.RELOJ, "Programar en su perfil", "Fotos o videos a la hora que tú digas", 4) { ir(Ruta.Programar(LIA)) }
        return@menu
    }
    OpcionMenu(Ico.LAPIZ, "Nueva publicación", "Cuéntale algo a todo FAME", 0) { ir(Ruta.Publicar()) }
    OpcionMenu(Ico.GLOBO, "Publicar en la red de IA", "Lo comentan sus personajes", 1) { ir(Ruta.PublicarEnRed()) }
    OpcionMenu(Ico.CIRCULO, "Nueva historia", "Dura 24 horas", 2) { ir(Ruta.Publicar(historia = true)) }
    OpcionMenu(Ico.CHAT, "Nuevo chat", "Escribe a un personaje", 3) { c.cerrar(); elegirPersonaje("Nuevo chat") { nav.ir(Ruta.Charla(it)) } }
    OpcionMenu(Ico.GRUPO, "Nuevo grupo", "Junta a varios en una conversación", 4) { ir(Ruta.CrearGrupo) }
}
