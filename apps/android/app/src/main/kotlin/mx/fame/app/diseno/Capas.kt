package mx.fame.app.diseno

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class TipoCapa { HOJA, MENU, DIALOGO, PLENA }

@Stable
class Capa internal constructor(val tipo: TipoCapa, val titulo: String, val alta: Boolean, val fija: Boolean, val contenido: @Composable ColumnScope.(Capa) -> Unit) {
    internal val p = Animatable(0f)
    internal val arrastre = Animatable(0f)
    internal var alto = 1
    internal var saliendo by mutableStateOf(false)
    fun cerrar() { saliendo = true }
}

@Stable
class Capas {
    internal val pila = mutableStateListOf<Capa>()
    internal var aviso by mutableStateOf<Triple<Ico, String, (() -> Unit)?>?>(null)
    internal var turnoAviso by mutableStateOf(0)
    val abiertas get() = pila.any { !it.saliendo }

    /** Panel inferior que se arrastra para cerrar. */
    fun hoja(titulo: String, alta: Boolean = false, contenido: @Composable ColumnScope.(Capa) -> Unit) { pila += Capa(TipoCapa.HOJA, titulo, alta, false, contenido) }
    /** Tarjeta flotante sobre el contenido desenfocado, con su cápsula de cancelar. */
    fun menu(titulo: String, contenido: @Composable ColumnScope.(Capa) -> Unit) { pila += Capa(TipoCapa.MENU, titulo, false, false, contenido) }
    fun dialogo(titulo: String, fija: Boolean = false, contenido: @Composable ColumnScope.(Capa) -> Unit) { pila += Capa(TipoCapa.DIALOGO, titulo, false, fija, contenido) }
    fun plena(titulo: String, contenido: @Composable ColumnScope.(Capa) -> Unit) { pila += Capa(TipoCapa.PLENA, titulo, true, false, contenido) }
    fun avisar(i: Ico, t: String, alTocar: (() -> Unit)? = null) { aviso = Triple(i, t, alTocar); turnoAviso++ }
}
val LocalCapas = staticCompositionLocalOf { Capas() }

/** Desenfoque de caja en tres pasadas: casi una gaussiana. Trabaja sobre una copia chica, así que cuesta unos milisegundos una sola vez. */
internal fun desenfocar(px: IntArray, w: Int, h: Int, r: Int) {
    val tmp = IntArray(px.size)
    fun pasada(a: IntArray, b: IntArray, w: Int, h: Int) {
        val n = 2 * r + 1
        for (y in 0 until h) {
            var sr = 0; var sg = 0; var sb = 0
            for (k in -r..r) { val c = a[y * w + k.coerceIn(0, w - 1)]; sr += c shr 16 and 255; sg += c shr 8 and 255; sb += c and 255 }
            for (x in 0 until w) {
                b[x * h + y] = (255 shl 24) or (sr / n shl 16) or (sg / n shl 8) or (sb / n) // sale girada: la segunda pasada la endereza
                val e = a[y * w + (x + r + 1).coerceAtMost(w - 1)]; val s = a[y * w + (x - r).coerceAtLeast(0)]
                sr += (e shr 16 and 255) - (s shr 16 and 255); sg += (e shr 8 and 255) - (s shr 8 and 255); sb += (e and 255) - (s and 255)
            }
        }
    }
    repeat(3) { pasada(px, tmp, w, h); pasada(tmp, px, h, w) }
}

/**
 * Dibuja la app y, encima, sus ventanas. Al abrir una se toma una foto chica de lo que hay detrás, se desenfoca una vez
 * y se funde con lo de abajo: no hay filtros de pantalla completa en cada cuadro.
 */
@Composable
fun Escenario(capas: Capas, modifier: Modifier = Modifier, encima: @Composable BoxScope.() -> Unit = {}, contenido: @Composable () -> Unit) {
    val capa = rememberGraphicsLayer(); val mini = rememberGraphicsLayer()
    var detras by remember { mutableStateOf<ImageBitmap?>(null) }
    val abierto = capas.pila.isNotEmpty()
    val m = motor
    LaunchedEffect(abierto) {
        if (abierto) detras = runCatching { capturar(capa, mini) }.getOrNull() else detras = null
    }
    val f = capas.pila.maxOfOrNull { it.p.value } ?: 0f
    Box(modifier.fillMaxSize().background(color.fondo)) {
        Box(
            Modifier.fillMaxSize().then(if (abierto) Modifier.clearAndSetSemantics {} else Modifier)
                .graphicsLayer { if (!m.quieto) { val s = 1f - .035f * f; scaleX = s; scaleY = s } }
                .drawWithContent { capa.record { this@drawWithContent.drawContent() }; drawLayer(capa) },
        ) { contenido() }
        if (abierto) {
            detras?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = f.coerceIn(0f, 1f); val s = 1.04f - .035f * f; scaleX = s; scaleY = s }, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High) }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = f.coerceIn(0f, 1f) }.background(color.velo))
        }
        for (c in capas.pila) key(c) { Ventana(c, capas) }
        encima()
        AvisoFlotante(capas)
    }
}

private suspend fun capturar(capa: GraphicsLayer, mini: GraphicsLayer): ImageBitmap {
    val k = 7f
    val t = IntSize((capa.size.width / k).roundToInt().coerceAtLeast(1), (capa.size.height / k).roundToInt().coerceAtLeast(1))
    mini.record(Density(1f), LayoutDirection.Ltr, t) { scale(1 / k, 1 / k, androidx.compose.ui.geometry.Offset.Zero) { drawLayer(capa) } }
    val b = mini.toImageBitmap().asAndroidBitmap()
    return withContext(Dispatchers.Default) {
        val s = b.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
        val px = IntArray(s.width * s.height); s.getPixels(px, 0, s.width, 0, 0, s.width, s.height)
        desenfocar(px, s.width, s.height, 5)
        s.setPixels(px, 0, s.width, 0, 0, s.width, s.height); s.asImageBitmap()
    }
}

@Composable
private fun BoxScope.Ventana(c: Capa, capas: Capas) {
    val taller = LocalTaller.current; val m = motor; val alcance = rememberCoroutineScope()
    LaunchedEffect(c) {
        taller.sonar(Sonido.ABRIR)
        launch { c.p.animateTo(1f, m.resorte(.82f, 340f)) }
        snapshotFlow { c.saliendo }.first { it }
        taller.sonar(Sonido.CERRAR)
        c.p.animateTo(0f, m.resorte(1f, 520f))
        capas.pila.remove(c)
    }
    BackHandler(!c.saliendo && !c.fija) { c.cerrar() }
    val forma = RoundedCornerShape(Radio.hoja)
    Box(Modifier.fillMaxSize().then(if (c.fija) Modifier.pointerInput(Unit) {} else Modifier.toqueSimple("Cerrar") { c.cerrar() }))
    val abajo = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().widthIn(max = 560.dp).fillMaxWidth()
    val semantica = Modifier.semantics { paneTitle = c.titulo }
    when (c.tipo) {
        TipoCapa.HOJA -> {
            val arrastra = remember(c) { rememberArrastre(c, alcance) { taller.vibrar(Toque.UMBRAL) } }
            Column(
                abajo.statusBarsPadding().padding(8.dp).then(semantica).onSizeChanged { c.alto = it.height }
                    .graphicsLayer { translationY = (1 - c.p.value) * (c.alto + 80) + c.arrastre.value.let { if (it < 0) it * .22f else it } }
                    .flota(forma, 26.dp).clip(forma).background(color.elevada)
                    .draggable(rememberDraggableState { d -> alcance.launch { c.arrastre.snapTo(c.arrastre.value + d) } }, Orientation.Vertical, onDragStopped = { v -> arrastra.soltar(v) })
                    .nestedScroll(arrastra).toqueSimple {}.then(if (c.alta) Modifier.heightIn(max = 760.dp) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.padding(top = 9.dp, bottom = 5.dp).size(38.dp, 5.dp).background(color.hundida, CircleShape))
                c.contenido(this, c)
            }
        }
        TipoCapa.MENU -> Column(abajo.padding(horizontal = 14.dp, vertical = 10.dp).then(semantica), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.fillMaxWidth().graphicsLayer { val v = c.p.value; alpha = v.coerceIn(0f, 1f); val s = .82f + .18f * v; scaleX = s; scaleY = s; translationY = (1 - v) * 90.dp.toPx(); transformOrigin = TransformOrigin(.5f, 1f) }
                    .flota(forma, 26.dp).clip(forma).background(color.elevada).toqueSimple {}.padding(vertical = 10.dp),
            ) { c.contenido(this, c) }
            Spacer(Modifier.height(12.dp))
            Boton("Cancelar", Modifier.width(150.dp).graphicsLayer { val v = c.p.value; alpha = v.coerceIn(0f, 1f); scaleX = .6f + .4f * v; scaleY = .8f + .2f * v }, alto = 50.dp) { c.cerrar() }
        }
        TipoCapa.DIALOGO -> Column(
            Modifier.align(Alignment.Center).padding(28.dp).widthIn(max = 380.dp).fillMaxWidth().then(semantica).graphicsLayer { val v = c.p.value; alpha = v.coerceIn(0f, 1f); val s = .86f + .14f * v; scaleX = s; scaleY = s }
                .flota(forma, 28.dp).clip(forma).background(color.elevada).toqueSimple {}.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { c.contenido(this, c) }
        TipoCapa.PLENA -> Column(Modifier.fillMaxSize().then(semantica).graphicsLayer { alpha = c.p.value.coerceIn(0f, 1f); translationY = (1 - c.p.value) * 60.dp.toPx() + c.arrastre.value }) { c.contenido(this, c) }
    }
}

private abstract class Arrastre : NestedScrollConnection { abstract suspend fun soltar(v: Float) }
private fun rememberArrastre(c: Capa, alcance: CoroutineScope, umbral: () -> Unit) = object : Arrastre() {
    override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: NestedScrollSource): androidx.compose.ui.geometry.Offset {
        if (c.arrastre.value <= 0f || available.y >= 0) return androidx.compose.ui.geometry.Offset.Zero
        val d = max(available.y, -c.arrastre.value)
        alcance.launch { c.arrastre.snapTo(c.arrastre.value + d) }
        return androidx.compose.ui.geometry.Offset(0f, d)
    }
    override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: NestedScrollSource): androidx.compose.ui.geometry.Offset {
        if (available.y <= 0 || source != NestedScrollSource.UserInput) return androidx.compose.ui.geometry.Offset.Zero
        alcance.launch { c.arrastre.snapTo(c.arrastre.value + available.y) }
        return available
    }
    override suspend fun onPreFling(available: Velocity): Velocity = if (c.arrastre.value > 0) { soltar(available.y); available } else Velocity.Zero
    override suspend fun soltar(v: Float) {
        if (c.arrastre.value > c.alto * .28f || v > 1400) { umbral(); c.cerrar() } else c.arrastre.animateTo(0f, spring(.72f, 400f), v)
    }
}

/** Aviso corto arriba. Se puede tocar si lleva a algún lado. */
@Composable
private fun BoxScope.AvisoFlotante(capas: Capas) {
    val a = capas.aviso ?: return
    val v = remember { Animatable(0f) }; val m = motor
    LaunchedEffect(capas.turnoAviso) { v.animateTo(1f, m.resorte(.7f, 380f)); delay(2_600); v.animateTo(0f, m.sale(220)); capas.aviso = null }
    val forma = RoundedCornerShape(26.dp)
    Row(
        Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp, start = 24.dp, end = 24.dp).graphicsLayer { val f = v.value; alpha = f.coerceIn(0f, 1f); translationY = (f - 1) * 70.dp.toPx(); scaleX = .7f + .3f * f; scaleY = .85f + .15f * f }
            .flota(forma).clip(forma).background(color.boton).pulsable { a.third?.invoke(); capas.aviso = null }.semantics { liveRegion = LiveRegionMode.Polite }.padding(start = 14.dp, end = 18.dp, top = 12.dp, bottom = 12.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) { Icono(a.first, tam = 19.dp, tinte = color.enBoton); Texto(a.second, estilo = Letra.menorFuerte, color = color.enBoton, lineas = 2) }
}

/** Contenido estándar de una hoja con título y desplazamiento. */
@Composable
fun ColumnScope.CuerpoHoja(titulo: String, nota: String? = null, contenido: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp)) {
        Texto(titulo, estilo = Letra.titulo)
        if (nota != null) Texto(nota, Modifier.padding(top = 4.dp), Letra.menor, color.suave)
        Spacer(Modifier.height(16.dp))
        contenido()
    }
}
