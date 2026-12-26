package mx.fame.app.diseno

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import mx.fame.app.nucleo.Calidad
import mx.fame.app.nucleo.Social

private val PAPEL = listOf(Color(0xFF14B856), Color(0xFF2F7BFF), Color(0xFFFF9F0A), Color(0xFFFF4F7B), Color(0xFFFFD60A), Color(0xFF9A7BE0))

/** Paloma que se traza sola, con onda y papelitos. */
@Composable
fun Paloma(modifier: Modifier = Modifier, tam: Dp = 92.dp, tono: Color = Senal.verde, icono: Ico = Ico.PALOMA) {
    val p = remember { Animatable(0f) }; val m = motor
    LaunchedEffect(Unit) { if (m.quieto) p.snapTo(1f) else p.animateTo(1f, tween(1_300, easing = LinearEasing)) }
    val piezas = remember { val r = Random(3); List(18) { floatArrayOf(r.nextFloat() * 2 * PI.toFloat(), .72f + r.nextFloat() * .5f, r.nextFloat() * 360, r.nextInt(6).toFloat(), 3f + r.nextFloat() * 4) } }
    Canvas(modifier.size(tam * 2f)) {
        val t = p.value; val r = tam.toPx() / 2
        fun tramo(a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
        fun rebote(x: Float) = if (x >= 1f) 1f else 1f - exp(-6f * x) * cos(10f * x)
        val o = tramo(.12f, .62f)
        if (o in .001f..0.999f) drawCircle(tono.copy(alpha = .35f * (1 - o)), r * (1 + o * .85f), style = Stroke(r * .22f * (1 - o)))
        drawCircle(tono, r * rebote(tramo(0f, .42f)))
        val d = tramo(.24f, .5f)
        if (d > 0) {
            val nativo = android.graphics.PathMeasure(icono.trazos.asAndroidPath(), false)
            val salida = android.graphics.Path()
            do { nativo.getSegment(0f, nativo.length * d, salida, true) } while (nativo.nextContour())
            val k = r * (if (icono == Ico.PALOMA) 1.05f else .92f) / 12f
            val mat = android.graphics.Matrix().apply { setScale(k, k); postTranslate(center.x - 12 * k, center.y - 12 * k) }
            salida.transform(mat)
            drawPath(salida.asComposePath(), Color.White, style = Stroke(r * (if (icono == Ico.PALOMA) .19f else .12f), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val f = tramo(.2f, 1f)
        if (f > 0 && !m.quieto) for (x in piezas) {
            val e = 1 - exp(-5f * f); val dist = r * (1.05f + x[1] * .8f * e); val c = Offset(center.x + cos(x[0]) * dist, center.y + sin(x[0]) * dist + r * .3f * f * f)
            val s = x[4].dp.toPx() * (if (f > .7f) 1f - (f - .7f) * .9f else 1f)
            rotate(x[2] + f * 220, c) { if (x[3].toInt() % 2 == 0) drawRect(PAPEL[x[3].toInt()], c - Offset(s / 2, s / 2), Size(s, s * 1.5f)) else drawCircle(PAPEL[x[3].toInt()], s / 2, c) }
        }
    }
}

/** Lluvia de papelitos que se detiene sola. */
@Composable
fun Confeti(clave: Any, modifier: Modifier = Modifier) {
    if (motor.quieto) return
    val n = when (LocalCalidad.current) { Calidad.ULTRA -> 150; Calidad.ALTA -> 100; Calidad.EQUILIBRADA -> 60; Calidad.AHORRO -> 26 }
    val t = remember(clave) { Animatable(0f) }
    LaunchedEffect(clave) { t.animateTo(1f, tween(3_200, easing = LinearEasing)) }
    val p = remember(clave) { val r = Random(clave.hashCode()); List(n) { floatArrayOf(r.nextFloat(), r.nextFloat() * .3f, .6f + r.nextFloat() * .7f, r.nextFloat() * 6.28f, 3 + r.nextFloat() * 5, r.nextInt(8).toFloat()) } }
    if (t.value < 1f) Canvas(modifier.fillMaxSize()) {
        for (x in p) {
            val f = ((t.value - x[1]) / (1 - x[1])).coerceIn(0f, 1f); if (f <= 0) continue
            val c = Offset(size.width * x[0] + sin(f * 9 + x[3]) * 26.dp.toPx(), -20.dp.toPx() + (size.height * 1.05f) * f * x[2]); val s = x[4].dp.toPx()
            val col = if (x[5] < 6) PAPEL[x[5].toInt()] else if (x[5] < 7) Color.White else Color(0xFF9A9AA0)
            rotate(f * 700 * x[2] + x[3] * 57, c) { drawRect(col.copy(alpha = if (f > .8f) (1 - f) * 5 else 1f), c - Offset(s / 2, s * .3f), Size(s, s * 1.6f * kotlin.math.abs(cos(f * 14 + x[3])).coerceAtLeast(.15f))) }
        }
    }
}

/** Fuego: lenguas que se mecen y brasas que suben, se encogen y se enfrían. Color solo para celebrar. */
@Composable
fun Hoguera(modifier: Modifier = Modifier) {
    val calidad = LocalCalidad.current; val quieto = motor.quieto
    val n = when (calidad) { Calidad.ULTRA -> 60; Calidad.ALTA -> 40; Calidad.EQUILIBRADA -> 26; Calidad.AHORRO -> 12 }
    var t by remember { mutableFloatStateOf(if (quieto) 1.2f else 0f) }
    if (!quieto) LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t = (it - t0) / 1e9f } }
    val p = remember(n) { val r = Random(8); List(n) { floatArrayOf(r.nextFloat(), r.nextFloat(), .7f + r.nextFloat() * .8f, r.nextFloat() * 6.28f, .5f + r.nextFloat() * .6f) } }
    val chispas = remember { val r = Random(5); List(20) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat() * 6.28f, .5f + r.nextFloat()) } }
    Canvas(modifier.graphicsLayer { alpha = (t * 1.6f).coerceAtMost(1f) }) {
        val w = size.width; val h = size.height; val base = h * .8f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFF5A1F).copy(alpha = .42f), Color.Transparent), Offset(w / 2, base * .82f), w * .55f), w * .55f, Offset(w / 2, base * .82f))
        // lenguas de fuego: tres capas que se mecen con ondas de distinto ritmo
        fun lengua(cx: Float, ancho: Float, alto: Float, fase: Float) = androidx.compose.ui.graphics.Path().apply {
            val m1 = sin(t * 4.1f + fase) * ancho * .22f; val m2 = sin(t * 6.3f + fase * 1.7f) * ancho * .16f; val a = alto * (1f + .07f * sin(t * 7.7f + fase * 2.3f))
            moveTo(cx, base)
            cubicTo(cx - ancho * .62f, base, cx - ancho * .66f + m2, base - a * .42f, cx - ancho * .22f + m1, base - a * .62f)
            cubicTo(cx - ancho * .02f + m1, base - a * .74f, cx - ancho * .06f + m1, base - a * .88f, cx + ancho * .06f + m1 * 1.6f, base - a)
            cubicTo(cx + ancho * .16f + m1, base - a * .78f, cx + ancho * .66f - m2, base - a * .5f, cx + ancho * .6f, base - a * .22f)
            cubicTo(cx + ancho * .54f, base - a * .06f, cx + ancho * .3f, base, cx, base); close()
        }
        fun arde(cx: Float, an: Float, al: Float, fase: Float, arriba: Color, abajo: Color, alfa: Float) = drawPath(lengua(cx, an, al, fase), Brush.verticalGradient(listOf(arriba, abajo), base - al, base), alpha = alfa)
        arde(w * .36f, w * .25f, h * .44f, 1f, Color(0xFFE8330C), Color(0xFFFF7A1A), .9f); arde(w * .65f, w * .24f, h * .4f, 2.4f, Color(0xFFE8330C), Color(0xFFFF7A1A), .9f)
        arde(w * .5f, w * .44f, h * .72f, 0f, Color(0xFFFF3B0A), Color(0xFFFF8A1F), .95f)
        arde(w * .5f, w * .3f, h * .5f, .8f, Color(0xFFFF8A1F), Color(0xFFFFC53D), 1f)
        arde(w * .505f, w * .17f, h * .29f, 1.9f, Color(0xFFFFD257), Color(0xFFFFFBE8), 1f)
        for (x in p) {
            val f = (t * .62f * x[2] + x[1]) % 1f
            val centro = (x[0] - .5f) * 2
            val alto = h * .72f * (1 - centro * centro * .62f) * x[4].coerceAtLeast(.6f)
            val c = Offset(w / 2 + centro * w * .23f * (1 - f * .72f) + sin(t * 3.2f + x[3] + f * 5) * w * .022f * f, base - alto * f)
            val r = w * .042f * (1 - f) * (.55f + x[4] * .5f) * (f * 7).coerceAtMost(1f)
            if (r < .5f) continue
            val col = if (f < .3f) lerp(Color(0xFFFFF3C4), Color(0xFFFFC53D), f / .3f) else if (f < .62f) lerp(Color(0xFFFFC53D), Color(0xFFFF5A1F), (f - .3f) / .32f) else lerp(Color(0xFFFF5A1F), Color(0xFF8E1F0A), (f - .62f) / .38f)
            drawCircle(Brush.radialGradient(0f to col.copy(alpha = .75f), .5f to col.copy(alpha = .42f), 1f to Color.Transparent, center = c, radius = r * 1.5f), r * 1.5f, c, blendMode = BlendMode.Screen)
        }
        for (x in chispas) { val f = (t * .4f * x[3] + x[1]) % 1f; drawCircle(Color(0xFFFFB347).copy(alpha = (1 - f) * .9f), (1.6f - f).dp.toPx().coerceAtLeast(.6f), Offset(w * (.5f + (x[0] - .5f) * (.5f + f * .5f)) + sin(t * 2 + x[2]) * 8.dp.toPx(), base - h * .82f * f)) }
    }
}

/** Contenido de la ventana de logro. Solo la abre un hito que `Social` acaba de comprobar. */
@Composable
fun ColumnScope.Logro(h: Social.Hito, alCerrar: () -> Unit, alCompartir: () -> Unit) {
    val taller = LocalTaller.current
    LaunchedEffect(h.id) { taller.sonar(if (h.fuego) Sonido.FUEGO else Sonido.LOGRO); taller.vibrar(Toque.EXITO) }
    Box(Modifier.fillMaxWidth().height(if (h.fuego) 210.dp else 190.dp), Alignment.Center) { if (h.fuego) Hoguera(Modifier.size(230.dp, 210.dp)) else Paloma(icono = when (h.id) { "s1", "s100" -> Ico.PERFIL; "amigo" -> Ico.CORAZON; "grupo" -> Ico.GRUPO; "mensaje" -> Ico.CHAT; else -> Ico.PALOMA }) }
    Texto(h.titulo, Modifier.aparece(3), Letra.titulo, centro = true)
    Texto(h.texto, Modifier.padding(top = 6.dp).aparece(4), Letra.cuerpo, color.suave, centro = true)
    if (h.id.startsWith("s") && h.id.drop(1).toIntOrNull() != null || h.id == "viral") Texto("Cifra simulada dentro de FAME", Modifier.padding(top = 8.dp).aparece(5), Letra.nota, color.tenue, centro = true)
    Spacer(Modifier.height(22.dp))
    Boton("Listo", Modifier.fillMaxWidth().aparece(6), alTocar = alCerrar)
    Spacer(Modifier.height(8.dp))
    Boton("Contarlo en FAME", Modifier.fillMaxWidth().aparece(7), Tono.SUAVE, Ico.COMPARTIR, alTocar = alCompartir)
}
