package mx.fame.app.diseno

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// ------------------------------------------------------------------------------------------------ botones

enum class Tono { FUERTE, SUAVE, VIDRIO, PELIGRO }

/** Cápsula principal. Negra en claro, blanca en oscuro. Mientras `ocupado`, los puntos sustituyen al texto sin cambiar de tamaño. */
@Composable
fun Boton(texto: String, modifier: Modifier = Modifier, tono: Tono = Tono.FUERTE, icono: Ico? = null, activo: Boolean = true, ocupado: Boolean = false, alto: Dp = 54.dp, sonido: Sonido? = Sonido.TOQUE, alTocar: () -> Unit) {
    val c = color
    val fondo by animateColorAsState(when (tono) { Tono.FUERTE -> c.boton; Tono.SUAVE -> c.hundida; Tono.VIDRIO -> Color.White.copy(alpha = .16f); Tono.PELIGRO -> Senal.rojo }, motor.entra(200), label = "")
    val tinta = when (tono) { Tono.FUERTE -> c.enBoton; Tono.SUAVE -> c.tinta; else -> Color.White }
    Box(modifier.heightIn(min = alto).pulsable(activo = activo && !ocupado, sonido = sonido, alTocar = alTocar).clip(CircleShape).background(fondo).padding(horizontal = 22.dp, vertical = 8.dp), Alignment.Center) {
        AnimatedContent(ocupado, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) }, label = "") { o ->
            if (o) Puntos(tinta) else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icono != null) Icono(icono, tam = 20.dp, tinte = tinta)
                TextoAjustado(texto, estilo = Letra.fuerte, color = tinta, minimo = 10.sp)
            }
        }
    }
}

/** Tope a la letra del sistema donde el espacio es fijo: globitos, cifras y nombres bajo una foto. */
@Composable
fun LetraHasta(tope: Float, que: @Composable () -> Unit) { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale.coerceAtMost(tope)), content = que) }

@Composable
fun BotonRedondo(i: Ico, que: String, modifier: Modifier = Modifier, tam: Dp = 46.dp, fondo: Color = color.superficie, tinte: Color = color.tinta, activo: Boolean = false, habilitado: Boolean = true, elevado: Boolean = false, alMantener: (() -> Unit)? = null, alTocar: () -> Unit) =
    Box(modifier.size(tam).pulsable(.88f, habilitado, Sonido.TOQUE, que = que, alMantener = alMantener, alTocar = alTocar).then(if (elevado) Modifier.flota(CircleShape, 12.dp) else Modifier).background(fondo, CircleShape), Alignment.Center) { Icono(i, tam = tam * .47f, tinte = tinte, activo = activo, que = que) }

/** Tres puntos con ola. Se usa solo cuando de verdad se está esperando algo. */
@Composable
fun Puntos(tinta: Color = color.suave, tam: Dp = 6.dp) {
    if (motor.quieto) { Texto("…", estilo = Letra.fuerte, color = tinta); return }
    val t by rememberInfiniteTransition(label = "").animateFloat(0f, 1f, infiniteRepeatable(tween(1_050, easing = LinearEasing)), label = "")
    Row(Modifier.semantics { contentDescription = "Esperando" }, Arrangement.spacedBy(tam * .7f), Alignment.CenterVertically) {
        repeat(3) { i -> Box(Modifier.size(tam).graphicsLayer { val f = onda((t - i * .16f + 1f) % 1f); translationY = -f * tam.toPx() * .8f; alpha = .4f + .6f * f }.background(tinta, CircleShape)) }
    }
}
private fun onda(x: Float) = if (x < .5f) kotlin.math.sin(x * 2 * Math.PI).toFloat().coerceAtLeast(0f) else 0f

/** Para lo que no se deshace: hay que sostener. Se cancela al soltar. Con lector de pantalla basta activarlo. */
@Composable
fun BotonSostener(texto: String, modifier: Modifier = Modifier, alCumplir: () -> Unit) {
    val p = remember { Animatable(0f) }; val alcance = rememberCoroutineScope(); val taller = LocalTaller.current
    val hacer by rememberUpdatedState(alCumplir)
    val rojo = Senal.rojo
    Box(
        modifier.heightIn(min = 54.dp).graphicsLayer { val s = 1f - .03f * p.value; scaleX = s; scaleY = s }.clip(CircleShape).background(rojo.copy(alpha = .13f))
            .semantics { role = Role.Button; contentDescription = texto; onClick("Confirmar") { hacer(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val j = alcance.launch {
                        taller.vibrar(Toque.LIGERO)
                        p.animateTo(.5f, tween(600, easing = LinearEasing)); taller.vibrar(Toque.MEDIO)
                        p.animateTo(1f, tween(600, easing = LinearEasing)); taller.vibrar(Toque.FUERTE); taller.sonar(Sonido.BORRAR); hacer()
                    }
                    waitForUpOrCancellation()
                    if (p.value < 1f) { j.cancel(); alcance.launch { p.animateTo(0f, tween(260)) } }
                }
            },
        Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) { drawRect(rojo, size = Size(size.width * p.value, size.height)) }
        Row(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { val t = if (p.value > .5f) Color.White else rojo; Icono(Ico.BASURA, tam = 19.dp, tinte = t); Texto(texto, estilo = Letra.fuerte, color = t) }
    }
}

// ------------------------------------------------------------------------------------------------ controles

/** Interruptor físico: la perilla se estira al cruzar. */
@Composable
fun Interruptor(encendido: Boolean, que: String, modifier: Modifier = Modifier, alCambiar: (Boolean) -> Unit) {
    val c = color
    val x by animateFloatAsState(if (encendido) 1f else 0f, motor.resorte(.68f, 520f), label = "")
    val fondo by animateColorAsState(if (encendido) c.boton else c.hundida, motor.entra(220), label = "")
    Canvas(
        modifier.size(52.dp, 31.dp).semantics { toggleableState = if (encendido) ToggleableState.On else ToggleableState.Off; contentDescription = que }
            .pulsable(.94f, sonido = Sonido.CAMBIO, haptica = Toque.SELECCION, rol = Role.Switch) { alCambiar(!encendido) },
    ) {
        drawRoundRect(fondo, cornerRadius = CornerRadius(size.height))
        val m = 3.dp.toPx(); val d = size.height - 2 * m
        val estira = d * .32f * (1 - kotlin.math.abs(x.coerceIn(0f, 1f) * 2 - 1))
        val izq = m + (size.width - 2 * m - d) * x - estira / 2
        drawRoundRect(if (encendido) c.enBoton else if (c.oscuro) Color(0xFFD4D4D8) else Color.White, Offset(izq.coerceAtLeast(m * .6f), m), Size(d + estira, d), CornerRadius(d))
    }
}

/** Control segmentado: la pastilla viaja entre opciones. */
@Composable
fun <T> Segmentos(opciones: List<Pair<T, String>>, elegido: T, modifier: Modifier = Modifier, alElegir: (T) -> Unit) {
    val i = opciones.indexOfFirst { it.first == elegido }.coerceAtLeast(0)
    BoxWithConstraints(modifier.fillMaxWidth().height(44.dp).background(color.hundida, CircleShape).padding(4.dp)) {
        val w = maxWidth / opciones.size
        val x by animateDpAsState(w * i, motor.resorte(.75f, 420f), label = "")
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToPx(), 0) }.width(w).fillMaxHeight().background(if (color.oscuro) color.boton else color.elevada, CircleShape))
        Row(Modifier.fillMaxSize()) {
            opciones.forEachIndexed { k, (v, t) ->
                Box(Modifier.weight(1f).fillMaxHeight().semantics { selected = k == i }.pulsable(.95f, sonido = Sonido.CAMBIO, haptica = Toque.SELECCION, rol = Role.Tab) { alElegir(v) }, Alignment.Center) {
                    Texto(t, Modifier.padding(horizontal = 3.dp), Letra.menorFuerte, if (k == i) (if (color.oscuro) color.enBoton else color.tinta) else color.suave, 1)
                }
            }
        }
    }
}

@Composable
fun Deslizador(valor: Float, que: String, modifier: Modifier = Modifier, alSoltar: () -> Unit = {}, alCambiar: (Float) -> Unit) {
    val c = color; val taller = LocalTaller.current
    val cambiar by rememberUpdatedState(alCambiar); val soltar by rememberUpdatedState(alSoltar)
    var ultimo by remember { mutableFloatStateOf(valor) }
    fun poner(x: Float, w: Int) { val v = ((x / w).coerceIn(0f, 1f) * 20).roundToInt() / 20f; if (v != ultimo) { ultimo = v; taller.vibrar(Toque.SELECCION); cambiar(v) } }
    Canvas(
        modifier.fillMaxWidth().height(36.dp).semantics { contentDescription = que; progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(valor, 0f..1f, 19); setProgress { cambiar(it.coerceIn(0f, 1f)); soltar(); true } }
            .pointerInput(Unit) { detectTapGestures { poner(it.x, size.width); soltar() } }
            .pointerInput(Unit) { detectHorizontalDragGestures(onDragEnd = { soltar() }) { e, _ -> e.consume(); poner(e.position.x, size.width) } },
    ) {
        val h = 8.dp.toPx(); val y = (size.height - h) / 2; val r = 13.dp.toPx(); val x = r + (size.width - 2 * r) * valor
        drawRoundRect(c.hundida, Offset(0f, y), Size(size.width, h), CornerRadius(h)); drawRoundRect(c.tinta, Offset(0f, y), Size(x, h), CornerRadius(h))
        drawCircle(c.sombra, r + 1.5.dp.toPx(), Offset(x, center.y + 1.dp.toPx())); drawCircle(Color.White, r, Offset(x, center.y))
    }
}

/** Ficha pequeña seleccionable. */
@Composable
fun Ficha(texto: String, elegida: Boolean, modifier: Modifier = Modifier, alTocar: () -> Unit) {
    val f by animateColorAsState(if (elegida) color.boton else color.superficie, motor.entra(200), label = "")
    val t by animateColorAsState(if (elegida) color.enBoton else color.suave, motor.entra(200), label = "")
    Box(modifier.heightIn(min = 38.dp).semantics { selected = elegida }.pulsable(.93f, sonido = Sonido.CAMBIO, haptica = Toque.SELECCION, alTocar = alTocar).clip(CircleShape).background(f).padding(horizontal = 16.dp, vertical = 8.dp), Alignment.Center) { Texto(texto, estilo = Letra.menorFuerte, color = t, lineas = 1) }
}

// ------------------------------------------------------------------------------------------------ campos

@Composable
fun Campo(
    estado: TextFieldState, pista: String, modifier: Modifier = Modifier, icono: Ico? = null, lineas: Int = 1, maximo: Int = 200, estilo: TextStyle = Letra.cuerpo, fondo: Color = color.superficie, tinta: Color = color.tinta, tenue: Color = color.tenue,
    teclas: KeyboardOptions = KeyboardOptions.Default, foco: FocusRequester? = null, forma: RoundedCornerShape = RoundedCornerShape(Radio.medio), alEnviar: KeyboardActionHandler? = null, final: @Composable RowScope.() -> Unit = {},
) {
    var enfocado by remember { mutableStateOf(false) }
    val borde by animateColorAsState(if (enfocado) tinta.copy(alpha = .55f) else Color.Transparent, motor.entra(180), label = "")
    BasicTextField(
        estado, modifier.fillMaxWidth().onFocusChanged { enfocado = it.isFocused }.then(if (foco != null) Modifier.focusRequester(foco) else Modifier).semantics { contentDescription = pista },
        inputTransformation = InputTransformation.maxLength(maximo), textStyle = estilo.copy(color = tinta), keyboardOptions = teclas, onKeyboardAction = alEnviar,
        lineLimits = if (lineas == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(1, lineas), cursorBrush = SolidColor(tinta),
        decorator = { campo ->
            Row(Modifier.clip(forma).background(fondo).border(1.5.dp, borde, forma).defaultMinSize(minHeight = 52.dp).padding(horizontal = 16.dp, vertical = 13.dp), Arrangement.spacedBy(10.dp), if (lineas == 1) Alignment.CenterVertically else Alignment.Top) {
                if (icono != null) Icono(icono, tam = 20.dp, tinte = tenue)
                Box(Modifier.weight(1f)) { if (estado.text.isEmpty()) Texto(pista, estilo = estilo, color = tenue, lineas = 1); campo() }
                final()
            }
        },
    )
}

// ------------------------------------------------------------------------------------------------ listas y tarjetas

/** Renglones agrupados con una rendija entre ellos, como piezas de una misma tarjeta. */
@Composable
fun Grupo(titulo: String? = null, modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth()) {
    if (titulo != null) Texto(titulo, Modifier.padding(start = 6.dp, bottom = 8.dp).semantics { heading() }, Letra.menorFuerte, color.suave)
    Column(Modifier.clip(RoundedCornerShape(Radio.medio)), Arrangement.spacedBy(2.dp), content = contenido)
}

@Composable
fun Renglon(titulo: String, modifier: Modifier = Modifier, nota: String? = null, icono: Ico? = null, peligro: Boolean = false, alTocar: (() -> Unit)? = null, cara: String? = null, final: @Composable RowScope.() -> Unit = { if (alTocar != null) Icono(Ico.ADELANTE, tam = 17.dp, tinte = color.tenue) }) = Row(
    modifier.fillMaxWidth().then(if (alTocar != null) Modifier.pulsable(.985f, sonido = Sonido.TOQUE, alTocar = alTocar) else Modifier).background(color.superficie).heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 11.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    val t = if (peligro) Senal.rojo else color.tinta
    if (cara != null) Avatar(cara, 42.dp)
    if (icono != null) Icono(icono, tam = 22.dp, tinte = t)
    Column(Modifier.weight(1f)) { Texto(titulo, estilo = Letra.fuerte, color = t); if (nota != null) Texto(nota, Modifier.padding(top = 1.dp), Letra.menor, color.suave) }
    final()
}

@Composable
fun RenglonInterruptor(titulo: String, encendido: Boolean, nota: String? = null, icono: Ico? = null, alCambiar: (Boolean) -> Unit) = Renglon(titulo, nota = nota, icono = icono) { Interruptor(encendido, titulo, alCambiar = alCambiar) }

/** Opción de los menús flotantes: icono, título y explicación. */
@Composable
fun OpcionMenu(i: Ico, titulo: String, nota: String? = null, turno: Int = 0, peligro: Boolean = false, alTocar: () -> Unit) = Row(
    Modifier.aparece(turno + 1, 10.dp, borroso = 0.dp).fillMaxWidth().pulsable(.97f, alTocar = alTocar).heightIn(min = 60.dp).padding(horizontal = 22.dp, vertical = 11.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically,
) {
    val t = if (peligro) Senal.rojo else color.tinta
    Icono(i, tam = 25.dp, tinte = t)
    Column { Texto(titulo, estilo = Letra.subtitulo, color = t); if (nota != null) Texto(nota, estilo = Letra.menor, color = color.suave) }
}

/** Barra superior de las pantallas interiores. */
@Composable
fun Barra(titulo: String, modifier: Modifier = Modifier, nota: String? = null, final: @Composable RowScope.() -> Unit = {}, alVolver: () -> Unit) = Row(
    modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    BotonRedondo(Ico.ATRAS, "Volver", alTocar = alVolver)
    Column(Modifier.weight(1f)) { Texto(titulo, Modifier.semantics { heading() }, Letra.subtitulo, lineas = 1); if (nota != null) Texto(nota, estilo = Letra.nota, color = color.suave, lineas = 1) }
    final()
}

/** Número que rueda solo cuando cambia. */
@Composable
fun Contador(texto: String, modifier: Modifier = Modifier, estilo: TextStyle = Letra.titulo, tinta: Color = color.tinta) {
    val q = motor.quieto
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = texto }) {
        texto.forEachIndexed { i, ch ->
            AnimatedContent(ch, transitionSpec = { if (q) fadeIn(tween(90)) togetherWith fadeOut(tween(60)) else (slideInVertically(tween(320)) { it } + fadeIn(tween(220))) togetherWith (slideOutVertically(tween(280)) { -it } + fadeOut(tween(160))) }, label = "$i") { Texto(it.toString(), estilo = Letra.cifras(estilo), color = tinta) }
        }
    }
}

@Composable
fun Insignia(n: Int, modifier: Modifier = Modifier, fondo: Color = Senal.azul) {
    val v = remember { Animatable(0f) }; val m = motor
    LaunchedEffect(n > 0) { v.animateTo(if (n > 0) 1f else 0f, m.resorte(.5f, 520f)) }
    if (n > 0 || v.value > .01f) Box(modifier.graphicsLayer { scaleX = v.value; scaleY = v.value }.defaultMinSize(20.dp, 20.dp).background(fondo, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp).semantics { stateDescription = "$n sin leer" }, Alignment.Center) { LetraHasta(1.15f) { Texto(if (n > 99) "99+" else "$n", estilo = Letra.cifras(Letra.micro), color = Color.White) } }
}

/** Silueta de carga con un brillo que la recorre. */
@Composable
fun Silueta(modifier: Modifier, forma: androidx.compose.ui.graphics.Shape = RoundedCornerShape(10.dp)) {
    val c = color
    if (motor.quieto) { Box(modifier.background(c.hundida, forma)); return }
    val t by rememberInfiniteTransition(label = "").animateFloat(-1f, 2f, infiniteRepeatable(tween(1_500, easing = LinearEasing), RepeatMode.Restart), label = "")
    Canvas(modifier.clip(forma)) { drawRect(c.hundida); drawRect(Brush.linearGradient(listOf(Color.Transparent, c.tinta.copy(alpha = .09f), Color.Transparent), Offset(size.width * t, 0f), Offset(size.width * (t + .7f), size.height))) }
}

/** Vacío con intención: qué falta y qué hacer. */
@Composable
fun Vacio(i: Ico, titulo: String, nota: String, modifier: Modifier = Modifier, boton: String? = null, alTocar: () -> Unit = {}) = Column(modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 40.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    val d = remember { Animatable(0f) }; val m = motor
    LaunchedEffect(Unit) { d.animateTo(1f, m.entra(900)) }
    Box(Modifier.size(84.dp).clip(CircleShape), Alignment.Center) { Graffiti(Mezcla.portada(0, 9), Modifier.fillMaxSize()); Icono(i, tam = 32.dp, tinte = Color.White, dibujo = d.value) }
    Spacer(Modifier.height(6.dp))
    Texto(titulo, Modifier.aparece(1), Letra.subtitulo, centro = true)
    Texto(nota, Modifier.aparece(2), Letra.menor, color.suave, centro = true)
    if (boton != null) Boton(boton, Modifier.padding(top = 10.dp).aparece(3), alto = 48.dp, alTocar = alTocar)
}
