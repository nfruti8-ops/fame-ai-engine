package mx.fame.app.diseno

import android.graphics.Bitmap
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.collection.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import mx.fame.app.nucleo.Calidad

/**
 * Monochrome Graffiti Fade: aerosol que se desvanece. Una rampa entre dos tonos, un borde irregular (ruido grande)
 * y grano fino más denso justo en la transición, como pintura rociada.
 */
@Immutable
data class Aerosol(
    val desde: Color, val hacia: Color,
    /** Hacia dónde cae el segundo tono, en grados. 90 = hacia abajo. */
    val angulo: Float = 90f,
    val inicio: Float = .25f, val fin: Float = .85f,
    /** Qué tan irregular es el borde. */
    val mancha: Float = .32f, val grano: Float = .2f, val semilla: Int = 7,
)

private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

/** Pinta el aerosol a mano, píxel por píxel. Se hace una vez por tamaño y se guarda. */
fun rociar(a: Aerosol, w: Int, h: Int, fuerza: Float = 1f): ImageBitmap {
    val clave = "$a/$w/$h/$fuerza"
    cache[clave]?.let { return it }
    val r = Random(a.semilla)
    val n = 9
    val red = Array(2) { FloatArray((n + 1) * (n + 1)) { r.nextFloat() }.also { t -> for (k in 0..n) { t[k * (n + 1) + n] = t[k * (n + 1)] }; for (k in 0..n) t[n * (n + 1) + k] = t[k] } } // se repite sin costura
    fun ruido(k: Int, u: Float, v: Float, f: Float): Float {
        val x = (u * f) % n; val y = (v * f) % n
        val i = x.toInt(); val j = y.toInt()
        val sx = (x - i).let { it * it * (3 - 2 * it) }; val sy = (y - j).let { it * it * (3 - 2 * it) }
        val t = red[k]; val m = n + 1
        val p = t[j * m + i] + (t[j * m + i + 1] - t[j * m + i]) * sx
        val q = t[(j + 1) * m + i] + (t[(j + 1) * m + i + 1] - t[(j + 1) * m + i]) * sx
        return p + (q - p) * sy
    }
    val rad = Math.toRadians(a.angulo.toDouble())
    val dx = cos(rad).toFloat(); val dy = sin(rad).toFloat()
    val largo = kotlin.math.abs(dx) + kotlin.math.abs(dy)
    val c0 = a.desde.toArgb(); val c1 = a.hacia.toArgb()
    val ca = floatArrayOf((c0 shr 16 and 255).toFloat(), (c0 shr 8 and 255).toFloat(), (c0 and 255).toFloat())
    val cb = floatArrayOf((c1 shr 16 and 255).toFloat(), (c1 shr 8 and 255).toFloat(), (c1 and 255).toFloat())
    val px = IntArray(w * h)
    val asp = h.toFloat() / w
    var s = a.semilla * 7919 + 1
    for (y in 0 until h) for (x in 0 until w) {
        val u = x.toFloat() / w; val v = y.toFloat() / h
        val t = (((u - .5f) * dx + (v - .5f) * dy) / largo + .5f)
        val baja = ruido(0, u, v * asp, 2.6f) * .68f + ruido(1, u, v * asp, 5.8f) * .32f - .5f
        var g = ((t + baja * a.mancha - a.inicio) / (a.fin - a.inicio)).coerceIn(0f, 1f)
        g = g * g * (3 - 2 * g)
        s = s xor (s shl 13); s = s xor (s ushr 17); s = s xor (s shl 5)
        val z = (s and 0xFFFF) / 65535f - .5f
        // El grano pesa más en los medios tonos y casi nada en los extremos: así el texto encima queda limpio.
        val gr = z * a.grano * fuerza * (.12f + 4f * g * (1 - g)) * 255f
        val R = (ca[0] + (cb[0] - ca[0]) * g + gr).toInt().coerceIn(0, 255)
        val G = (ca[1] + (cb[1] - ca[1]) * g + gr).toInt().coerceIn(0, 255)
        val B = (ca[2] + (cb[2] - ca[2]) * g + gr).toInt().coerceIn(0, 255)
        px[y * w + x] = (255 shl 24) or (R shl 16) or (G shl 8) or B
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap().also { cache.put(clave, it) }
}

/** Fondo de aerosol. Con `deriva` se mueve muy despacio; se detiene si la app no se ve o si se pidió menos movimiento. */
@Composable
fun Graffiti(a: Aerosol, modifier: Modifier = Modifier, deriva: Boolean = false) {
    val calidad = LocalCalidad.current
    val fuerza = LocalAjustes.current.grano
    val vivo = deriva && !motor.quieto && calidad <= Calidad.EQUILIBRADA
    if (vivo && calidad <= Calidad.ALTA && Build.VERSION.SDK_INT >= 33) { GraffitiVivo(a, fuerza, modifier); return }
    val escala = when (calidad) { Calidad.ULTRA -> .75f; Calidad.ALTA -> .6f; Calidad.EQUILIBRADA -> .5f; Calidad.AHORRO -> .36f }
    var caja by remember { mutableStateOf(IntSize.Zero) }
    val w = (caja.width * escala).roundToInt().coerceAtLeast(2); val h = (caja.height * escala).roundToInt().coerceIn(2, 1800)
    val clave = "$a/$w/$h/$fuerza"
    var img by remember(clave) { mutableStateOf(cache[clave]) }
    val alfa = remember(clave) { Animatable(if (img != null) 1f else 0f) }
    LaunchedEffect(clave) { if (img == null && caja != IntSize.Zero) { img = withContext(Dispatchers.Default) { rociar(a, w, h, fuerza) }; alfa.animateTo(1f) } }
    var fase by remember { mutableFloatStateOf(0f) }
    if (vivo) LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) { withFrameNanos { fase = (it - t0) / 1e9f }; delay(32) } }
    Canvas(modifier.onSizeChanged { caja = it }.graphicsLayer { clip = true }) {
        drawRect(if (a.angulo == 90f) Brush.verticalGradient(0f to a.desde, a.inicio to a.desde, a.fin to a.hacia, 1f to a.hacia) else Brush.linearGradient(listOf(a.desde, lerp(a.desde, a.hacia, .5f), a.hacia)))
        img?.let {
            val m = if (vivo) 1.06f else 1f
            val sx = if (vivo) sin(fase * .11f) * size.width * .025f else 0f; val sy = if (vivo) cos(fase * .08f) * size.height * .02f else 0f
            val ow = (size.width * m).roundToInt(); val oh = (size.height * m).roundToInt()
            drawImage(it, dstOffset = IntOffset(((size.width - ow) / 2 + sx).roundToInt(), ((size.height - oh) / 2 + sy).roundToInt()), dstSize = IntSize(ow, oh), alpha = alfa.value, filterQuality = FilterQuality.Low)
        }
    }
}

private const val AEROSOL = """
uniform float2 r; uniform float t; uniform float2 d; uniform float4 k; uniform float g0; uniform float s;
layout(color) uniform half4 a; layout(color) uniform half4 b;
float h(float2 p) { float3 q = fract(float3(p.xyx) * .1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float n(float2 p) { float2 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f);
  return mix(mix(h(i), h(i + float2(1, 0)), f.x), mix(h(i + float2(0, 1)), h(i + float2(1, 1)), f.x), f.y); }
half4 main(float2 c) {
  float2 u = c / r; float2 q = float2(u.x, u.y * r.y / r.x) + s;
  float l = dot(u - .5, d) / (abs(d.x) + abs(d.y)) + .5;
  float m = n(q * 2.6 + float2(t * .05, t * .032)) * .68 + n(q * 5.8 - float2(t * .04, 0.)) * .32 - .5;
  float v = smoothstep(k.x, k.y, l + m * k.z);
  float z = h(floor(c * .62) + s * 91.) - .5;
  half3 o = mix(a.rgb, b.rgb, half(v)) + half(z * k.w * g0 * (.12 + 4. * v * (1. - v)));
  return half4(clamp(o, half3(0.), half3(1.)), 1.);
}"""

/** El mismo aerosol calculado por la GPU (Android 13 o posterior): el borde respira y el grano se queda quieto. */
@RequiresApi(33)
@Composable
private fun GraffitiVivo(a: Aerosol, fuerza: Float, modifier: Modifier) {
    val sh = remember { RuntimeShader(AEROSOL) }
    val pincel = remember(sh) { ShaderBrush(sh) }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) { withFrameNanos { t = (it - t0) / 1e9f }; delay(24) } }
    Canvas(modifier) {
        val rad = Math.toRadians(a.angulo.toDouble())
        sh.setFloatUniform("r", size.width, size.height); sh.setFloatUniform("t", t); sh.setFloatUniform("d", cos(rad).toFloat(), sin(rad).toFloat())
        sh.setFloatUniform("k", a.inicio, a.fin, a.mancha, a.grano); sh.setFloatUniform("g0", fuerza); sh.setFloatUniform("s", a.semilla * 1.37f)
        sh.setColorUniform("a", a.desde.toArgb()); sh.setColorUniform("b", a.hacia.toArgb())
        drawRect(pincel)
    }
}

/** Mezclas de la casa. */
object Mezcla {
    fun acceso() = Aerosol(Color(0xFFF7F7F5), Color(0xFF050505), inicio = .3f, fin = .86f, mancha = .42f, grano = .24f, semilla = 11)
    fun cabecera(c: Colores, semilla: Int = 3) = if (c.oscuro) Aerosol(Color(0xFF55555A), Color.Black, inicio = .02f, fin = .92f, mancha = .5f, grano = .22f, semilla = semilla) else Aerosol(Color(0xFFB9B9BE), Color.White, inicio = 0f, fin = .9f, mancha = .5f, grano = .2f, semilla = semilla)
    /** Tarjetas y portadas. `estilo` 0..5. */
    fun portada(estilo: Int, semilla: Int, acento: Color = Color.Unspecified): Aerosol {
        val claro = if (acento == Color.Unspecified) Color(0xFFD5D5D8) else lerp(acento, Color.White, .25f)
        return when (estilo % 6) {
            0 -> Aerosol(claro, Color(0xFF0A0A0B), 90f, .1f, .95f, .55f, .24f, semilla)
            1 -> Aerosol(Color(0xFF0A0A0B), claro, 60f, .2f, 1f, .6f, .24f, semilla + 1)
            2 -> Aerosol(claro, Color(0xFF1A1A1C), 20f, .2f, .8f, .8f, .26f, semilla + 2)
            3 -> Aerosol(Color(0xFF26262A), Color(0xFF050505), 90f, 0f, 1f, .9f, .3f, semilla + 3)
            4 -> Aerosol(Color(0xFFF2F2F0), claro.copy(alpha = 1f).let { lerp(it, Color(0xFF6A6A6E), .5f) }, 120f, .15f, 1f, .7f, .22f, semilla + 4)
            else -> Aerosol(Color(0xFF050505), claro, 90f, .45f, 1.05f, .5f, .28f, semilla + 5)
        }
    }
    /** Si el texto encima debe ser oscuro. */
    fun clara(estilo: Int) = estilo % 6 == 4
    fun llamada() = Aerosol(Color(0xFF3A3A3E), Color(0xFF030303), 90f, .05f, .8f, .7f, .26f, 23)
}
