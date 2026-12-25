package mx.fame.app.pantallas

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as Lienzo
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onSizeChanged
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Apariencia
import mx.fame.app.nucleo.Fame

/** FAME Character Studio. Cambia solo cómo se ve: el nombre, la personalidad, los recuerdos y los chats no pasan por aquí. */
@Composable
fun Estudio(slug: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val p = f.motor.personaje(slug)
    val guardada = f.apariencia(slug); var a by remember { mutableStateOf(guardada) }; var tab by remember { mutableIntStateOf(0) }
    fun conPermiso(hacer: () -> Unit) = capas.dialogo("Antes de subir una foto") { c ->
        Icono(Ico.CAMARA, tam = 34.dp); Texto("Usa una foto con permiso", Modifier.padding(top = 14.dp), Letra.titulo, centro = true)
        Texto("Si sale una persona real, tiene que ser tuya o tener su autorización. La foto se queda en este teléfono.", Modifier.padding(top = 6.dp, bottom = 22.dp), Letra.cuerpo, color.suave, centro = true)
        Boton("Tengo permiso", Modifier.fillMaxWidth()) { c.cerrar(); hacer() }; Boton("Cancelar", Modifier.padding(top = 8.dp).fillMaxWidth(), Tono.SUAVE) { c.cerrar() }
    }
    val eligeFoto = elegirFotos(1) { n -> capas.recortar(f, n.first(), true) { r -> a = a.copy(foto = r, retrato = null, galeria = (listOf(r) + a.galeria).distinct().take(30)) } }
    val eligePortada = elegirFotos(1) { n -> capas.recortar(f, n.first(), false) { r -> a = a.copy(portada = r) } }
    val eligeGaleria = elegirFotos(10) { n -> a = a.copy(galeria = (a.galeria + n).distinct().take(30)) }
    Column(Modifier.fillMaxSize()) {
        Barra("Apariencia de ${p.name}", nota = "Su forma de ser no cambia", final = {
            Boton("Aplicar", alto = 44.dp, activo = a != guardada, sonido = null) { f.vestir(slug) { a }; taller.sonar(Sonido.EXITO); taller.vibrar(Toque.EXITO); capas.dialogo("Apariencia lista") { c -> Listo(slug, c::cerrar) { c.cerrar(); nav.volver() } } }
        }) { if (a == guardada) nav.volver() else capas.dialogo("¿Salir sin aplicar?") { c -> Texto("¿Salir sin aplicar?", estilo = Letra.titulo, centro = true); Texto("Se pierden los cambios de esta visita.", Modifier.padding(top = 6.dp, bottom = 20.dp), color = color.suave, centro = true); Boton("Seguir editando", Modifier.fillMaxWidth()) { c.cerrar() }; Boton("Salir", Modifier.padding(top = 8.dp).fillMaxWidth(), Tono.SUAVE) { c.cerrar(); nav.volver() } } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(), Arrangement.spacedBy(16.dp)) {
            Previa(slug, a)
            Segmentos(listOf(0 to "Rostro", 1 to "Portada", 2 to "Color", 3 to "Galería"), tab) { tab = it }
            AnimatedContent(tab, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "") { t ->
                when (t) {
                    0 -> Rejilla(4) {
                        Celda(false, "Subir foto", { conPermiso(eligeFoto) }) { Column(Modifier.fillMaxSize().background(color.hundida), Arrangement.Center, Alignment.CenterHorizontally) { Icono(Ico.CAMARA, tam = 26.dp); Texto("Foto", Modifier.padding(top = 3.dp), Letra.micro) } }
                        a.foto?.let { n -> Celda(true, "Foto actual", {}) { Foto(n, Modifier.fillMaxSize(), 200) } }
                        Retratos.catalogo.indices.sortedBy { if (it == Retratos.de(slug)) -1 else it }.forEach { i -> Celda(a.foto == null && (a.retrato ?: Retratos.de(slug)) == i, "Rostro ${i + 1}", { a = a.copy(foto = null, retrato = i.takeIf { it != Retratos.de(slug) }) }) { Retrato(i, Modifier.fillMaxSize(), 200) } }
                        repeat((4 - (Retratos.catalogo.size + 1 + (if (a.foto != null) 1 else 0)) % 4) % 4) { Spacer(Modifier.weight(1f)) }
                    }
                    1 -> Rejilla(2) {
                        repeat(6) { i -> Celda(a.portada == null && a.estilo == i, "Estilo ${i + 1}", { a = a.copy(portada = null, estilo = i) }, 1.7f) { Portada(null, i, slug.hashCode() and 0xFF, a.acento, Modifier.fillMaxSize()) } }
                        Celda(a.portada != null, "Subir portada", { conPermiso(eligePortada) }, 1.7f) { a.portada?.let { Foto(it, Modifier.fillMaxSize(), 400) } ?: Column(Modifier.fillMaxSize().background(color.hundida), Arrangement.Center, Alignment.CenterHorizontally) { Icono(Ico.FOTO, tam = 26.dp); Texto("Tu foto", Modifier.padding(top = 3.dp), Letra.micro) } }
                        Spacer(Modifier.weight(1f))
                    }
                    2 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Texto("Un toque de color en sus burbujas, portada y publicaciones.", estilo = Letra.menor, color = color.suave)
                        Rejilla(4) { Acentos.forEachIndexed { i, c -> Celda(a.acento == i, if (i == 0) "Sin color" else "Color $i", { a = a.copy(acento = i) }) { if (i == 0) Box(Modifier.fillMaxSize().background(color.hundida), Alignment.Center) { Texto("Sin color", estilo = Letra.micro) } else Graffiti(Aerosol(androidx.compose.ui.graphics.lerp(c, Color.White, .2f), androidx.compose.ui.graphics.lerp(c, Color.Black, .55f), 60f, .1f, .95f, .5f, .22f, i), Modifier.fillMaxSize()) } } }
                    }
                    else -> Rejilla(3) {
                        Celda(false, "Agregar fotos", { conPermiso(eligeGaleria) }) { Box(Modifier.fillMaxSize().background(color.hundida), Alignment.Center) { Icono(Ico.MAS, tam = 28.dp) } }
                        a.galeria.forEach { n -> Celda(false, "Foto de la galería", { capas.menu("Foto") { c -> OpcionMenu(Ico.PERFIL, "Usar como foto de perfil", turno = 0) { c.cerrar(); capas.recortar(f, n, true) { r -> a = a.copy(foto = r, retrato = null) } }; OpcionMenu(Ico.FOTO, "Usar como portada", turno = 1) { c.cerrar(); capas.recortar(f, n, false) { r -> a = a.copy(portada = r) } }; OpcionMenu(Ico.BASURA, "Quitar de la galería", turno = 2, peligro = true) { c.cerrar(); a = a.copy(galeria = a.galeria - n) } } }) { Foto(n, Modifier.fillMaxSize(), 300) } }
                        repeat((3 - (a.galeria.size + 1) % 3) % 3) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if (guardada != Apariencia()) Boton("Restaurar apariencia original", Modifier.fillMaxWidth(), Tono.SUAVE, Ico.RELOJ_ARENA) { a = Apariencia(galeria = a.galeria) }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Rejilla(n: Int, contenido: @Composable androidx.compose.foundation.layout.FlowRowScope.() -> Unit) = FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp), maxItemsInEachRow = n) { contenido() }
@Composable
private fun androidx.compose.foundation.layout.FlowRowScope.Celda(elegida: Boolean, que: String, alTocar: () -> Unit, aspecto: Float = 1f, dentro: @Composable () -> Unit) {
    val b by androidx.compose.animation.core.animateDpAsState(if (elegida) 3.dp else 0.dp, motor.toque(), label = "")
    Box(Modifier.weight(1f).aspectRatio(aspecto).semantics { selected = elegida; contentDescription = que }.pulsable(.92f, sonido = Sonido.CAMBIO, haptica = Toque.SELECCION, alTocar = alTocar).then(if (b > .2.dp) Modifier.border(b, color.tinta, RoundedCornerShape(Radio.medio)) else Modifier).padding(b.coerceAtLeast(0.dp) * 1.7f).clip(RoundedCornerShape(15.dp))) { dentro() }
}

/** Así se verá en su perfil, en el chat y en sus publicaciones, antes de aplicar. */
@Composable
private fun Previa(slug: String, a: Apariencia) {
    val f = LocalFame.current; val ac = Acentos.getOrElse(a.acento) { Color.Unspecified }
    @Composable fun Rostro(t: androidx.compose.ui.unit.Dp) = Box(Modifier.size(t).clip(CircleShape)) { if (a.foto != null) Foto(a.foto, Modifier.fillMaxSize(), 300) else Retrato(a.retrato ?: Retratos.de(slug), Modifier.fillMaxSize(), 300) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.hoja)).background(color.superficie)) {
        Box(Modifier.fillMaxWidth().height(178.dp)) {
            Portada(a.portada, a.estilo, slug.hashCode() and 0xFF, a.acento, Modifier.fillMaxWidth().height(134.dp))
            Box(Modifier.align(Alignment.BottomCenter).background(color.superficie, CircleShape).padding(4.dp)) { Rostro(92.dp) }
        }
        Texto(f.nombre(slug), Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp), Letra.titulo)
        val g = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
        Row(Modifier.padding(16.dp, 14.dp, 16.dp, 0.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) { Rostro(30.dp); Box(Modifier.clip(g).background(color.suya).then(if (ac != Color.Unspecified) Modifier.border(1.dp, ac.copy(alpha = .4f), g) else Modifier).padding(14.dp, 9.dp)) { Texto("Así me verás en el chat") } }
        Box(Modifier.align(Alignment.End).padding(16.dp, 6.dp, 16.dp, 16.dp).clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)).background(color.mia).padding(14.dp, 9.dp)) { Texto("Me gusta", color = color.enMia) }
    }
}

@Composable
private fun ColumnScope.Listo(slug: String, cerrar: () -> Unit, salir: () -> Unit) {
    Box(contentAlignment = Alignment.Center) { Paloma(tam = 64.dp) }
    Texto("${LocalFame.current.nombre(slug)} estrena apariencia", Modifier.aparece(3), Letra.titulo, centro = true)
    Texto("Ya se ve en su perfil, sus chats, historias y publicaciones.", Modifier.padding(top = 6.dp, bottom = 20.dp).aparece(4), color = color.suave, centro = true)
    Boton("Listo", Modifier.fillMaxWidth().aparece(5), alTocar = salir)
}

/** Editor de foto: mover, acercar y girar con los dedos. Guarda el recorte ya hecho. */
fun Capas.recortar(f: Fame, nombre: String, redonda: Boolean, alGuardar: (String) -> Unit) = plena("Ajustar foto") { c ->
    var img by remember { mutableStateOf<Bitmap?>(null) }; val s = rememberCoroutineScope(); var guarda by remember { mutableStateOf(false) }
    LaunchedEffect(nombre) { img = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(File(f.almacen.fotos, nombre).path) } }
    var x by remember { mutableFloatStateOf(0f) }; var y by remember { mutableFloatStateOf(0f) }; var zoom by remember { mutableFloatStateOf(1f) }; var giro by remember { mutableFloatStateOf(0f) }
    var caja by remember { mutableStateOf(IntSize(1, 1)) }
    fun marco(w: Float, h: Float): Rect { val a = w * .88f; val b = if (redonda) a else a * .56f; return Rect(Offset((w - a) / 2, (h - b) / 2), Size(a, b)) }
    fun matriz(b: Bitmap, r: Rect, k: Float, dx: Float, dy: Float) = Matrix().apply { val e = maxOf(r.width / b.width, r.height / b.height) * zoom * k; postTranslate(-b.width / 2f, -b.height / 2f); postScale(e, e); postRotate(giro); postTranslate(dx + x * k, dy + y * k) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Canvas(Modifier.fillMaxSize().onSizeChanged { caja = it }.semantics { contentDescription = "Foto. Muévela, acércala o gírala con los dedos" }.pointerInput(Unit) { detectTransformGestures { _, p, z, g -> x += p.x; y += p.y; zoom = (zoom * z).coerceIn(.6f, 6f); giro += g } }) {
            val r = marco(size.width, size.height); val b = img
            if (b != null) drawIntoCanvas { it.nativeCanvas.drawBitmap(b, matriz(b, r, 1f, center.x, center.y), Paint(Paint.FILTER_BITMAP_FLAG)) }
            drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); if (redonda) addOval(r) else addRoundRect(RoundRect(r, CornerRadius(28.dp.toPx()))) }, Color.Black.copy(alpha = .62f))
            if (redonda) drawOval(Color.White, r.topLeft, r.size, style = Stroke(2.dp.toPx())) else drawRoundRect(Color.White, r.topLeft, r.size, CornerRadius(28.dp.toPx()), style = Stroke(2.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(14.dp, 7.dp), Arrangement.SpaceBetween) { BotonRedondo(Ico.CERRAR, "Cancelar", fondo = Color.White.copy(alpha = .16f), tinte = Color.White) { c.cerrar() }; BotonRedondo(Ico.GIRAR, "Girar 90 grados", fondo = Color.White.copy(alpha = .16f), tinte = Color.White) { giro += 90f } }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp).widthIn(max = 460.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Texto("Mueve, acerca y gira con dos dedos", estilo = Letra.menor, color = Color.White.copy(alpha = .75f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Boton("Centrar", Modifier.weight(1f), Tono.VIDRIO) { x = 0f; y = 0f; zoom = 1f; giro = 0f }
                Box(Modifier.weight(1f)) { CompositionLocalProvider(LocalColores provides Oscuro) { Boton("Usar foto", Modifier.fillMaxWidth(), activo = img != null, ocupado = guarda) {
                    guarda = true
                    s.launch { val b = img!!; val r = marco(caja.width.toFloat(), caja.height.toFloat()); val w = if (redonda) 900 else 1400; val h = if (redonda) 900 else 784
                        val n = withContext(Dispatchers.IO) { val o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Lienzo(o).apply { drawColor(android.graphics.Color.BLACK); drawBitmap(b, matriz(b, r, w / r.width, w / 2f, h / 2f), Paint(Paint.FILTER_BITMAP_FLAG)) }; Fotos.guardar(f.almacen.fotos, o) }
                        c.cerrar(); alGuardar(n) }
                } } }
            }
        }
    }
}
