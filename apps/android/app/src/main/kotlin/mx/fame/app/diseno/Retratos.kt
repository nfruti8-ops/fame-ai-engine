package mx.fame.app.diseno

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.collection.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.random.Random
import mx.fame.app.nucleo.esDeRed

/** Rasgos de un rostro inventado. No representan a nadie: se dibujan con código, como un esténcil con aerosol. */
data class Rasgos(
    val pelo: Int, val piel: Float, val cabello: Float, val ropa: Float, val cuello: Int = 0, val lentes: Boolean = false, val audifonos: Boolean = false, val aretes: Boolean = false,
    val barba: Boolean = false, val fleco: Int = 0, val luz: Boolean = true, val fondo: Float = .5f, val cara: Float = 1f,
    val bigote: Boolean = false, val pecas: Boolean = false,
)

object Retratos {
    /** Los seis primeros son la apariencia original de cada personaje. */
    val catalogo = listOf(
        Rasgos(0, .80f, .10f, .16f, 1, fleco = 1, aretes = true, fondo = .62f), // Lía
        Rasgos(1, .84f, .20f, .90f, 2, lentes = true, luz = false, fondo = .40f, cara = .96f), // Valeria
        Rasgos(2, .76f, .07f, .10f, 3, audifonos = true, fondo = .28f, cara = 1.03f), // Akira
        Rasgos(3, .66f, .13f, .82f, 0, aretes = true, fondo = .72f), // Luna
        Rasgos(4, .72f, .16f, .30f, 3, luz = false, fondo = .50f, cara = .98f), // Zoe
        Rasgos(5, .88f, .34f, .55f, 2, fleco = 2, fondo = .80f, cara = .95f), // Emma
        Rasgos(6, .52f, .08f, .88f, 1, barba = true, fondo = .66f, cara = 1.06f), Rasgos(7, .60f, .10f, .14f, 0, aretes = true, luz = false, fondo = .34f),
        Rasgos(2, .82f, .55f, .70f, 2, lentes = true, fondo = .24f, cara = 1.04f), Rasgos(5, .70f, .08f, .12f, 1, luz = false, fondo = .70f), Rasgos(1, .56f, .08f, .60f, 0, aretes = true, fondo = .84f),
        Rasgos(6, .78f, .12f, .20f, 3, fondo = .45f, cara = 1.05f), Rasgos(0, .86f, .70f, .92f, 2, luz = false, fleco = 1, fondo = .30f), Rasgos(3, .50f, .05f, .24f, 1, lentes = true, fondo = .58f),
        Rasgos(7, .82f, .28f, .80f, 3, fondo = .20f), Rasgos(4, .58f, .06f, .94f, 1, audifonos = true, fondo = .76f), Rasgos(2, .54f, .06f, .46f, 0, barba = true, luz = false, fondo = .36f, cara = 1.05f), Rasgos(5, .76f, .60f, .16f, 3, lentes = true, fleco = 2, fondo = .52f),
    )
    private val propios = mapOf("mia" to 0, "valeria" to 1, "akira" to 2, "luna" to 3, "zoe" to 4, "emma" to 5)
    fun de(slug: String) = propios[slug] ?: if (slug.esDeRed) DE_RED + slug.drop(2).toInt() else (slug.hashCode() and 0xFF) % catalogo.size

    /** De aquí en adelante, las caras de la red de IA: salen del número de cada quien, siempre la misma. */
    const val DE_RED = 1_000
    /** Los nones son mujeres y los pares hombres, igual que en `poblacion.cjs`. */
    fun deLaRed(n: Int): Rasgos {
        val g = Random(n * 48_271 + 11); val mujer = n % 2 == 1; fun f(a: Float, b: Float): Float = a + g.nextFloat() * (b - a)
        fun si(p: Float): Boolean = g.nextFloat() < p
        val pelo = if (mujer) listOf(0, 1, 3, 4, 5, 7, 12, 13).random(g) else listOf(2, 6, 8, 9, 10, 11).random(g)
        return Rasgos(
            pelo, f(.46f, .9f), if (si(.68f)) f(.05f, .2f) else if (si(.6f)) f(.25f, .5f) else f(.55f, .82f), f(.08f, .94f), g.nextInt(4), lentes = si(.24f), audifonos = si(.07f), aretes = si(if (mujer) .5f else .08f),
            barba = !mujer && si(.42f), fleco = if (mujer && pelo in listOf(0, 5, 12)) g.nextInt(3) else 0, luz = si(.5f), fondo = f(.2f, .86f), cara = if (mujer) f(.93f, 1.01f) else f(.99f, 1.08f), bigote = !mujer && si(.16f), pecas = si(.12f),
        )
    }
    private fun rasgos(i: Int) = if (i >= DE_RED) deLaRed(i - DE_RED) else catalogo[i.coerceIn(catalogo.indices)]

    private val cache = object : LruCache<Int, ImageBitmap>(12 * 1024 * 1024) { override fun sizeOf(key: Int, value: ImageBitmap) = value.width * value.height * 4 }
    fun enCache(i: Int, px: Int) = cache[i * 10_000 + px]
    fun dibujar(i: Int, px: Int): ImageBitmap = cache[i * 10_000 + px] ?: pintar(rasgos(i), px, i).asImageBitmap().also { cache.put(i * 10_000 + px, it) }

    private fun gris(v: Float, a: Int = 255): Int { val c = (v.coerceIn(0f, 1f) * 255).toInt(); return (a shl 24) or (c shl 16) or (c shl 8) or c }

    private fun pintar(r: Rasgos, px: Int, semilla: Int): Bitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(px / 200f, px / 200f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun lleno(col: Int, blur: Float = 0f) = p.apply { reset(); isAntiAlias = true; style = Paint.Style.FILL; color = col; maskFilter = if (blur > 0) BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) else null }
        fun ruta(f: Path.() -> Unit) = Path().apply(f)
        val lado = if (r.luz) 1f else -1f
        fun x(v: Float) = 100f + (v - 100f) * lado // la luz decide de qué lado cae todo

        // fondo rociado
        p.shader = LinearGradient(x(30f), 0f, x(170f), 200f, gris(r.fondo + .2f), gris(r.fondo - .24f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 200f, 200f, p)
        c.drawCircle(x(58f), 62f, 46f, lleno(gris(r.fondo + .34f, 120), 26f))
        c.drawCircle(x(158f), 150f, 54f, lleno(gris(r.fondo - .36f, 130), 28f))

        val an = 33f * r.cara
        val pelo = r.cabello; val brillo = pelo + .2f
        fun tinta(path: Path, v: Float, x0: Float = 60f, x1: Float = 145f) { lleno(-1); p.shader = LinearGradient(x(x0), 40f, x(x1), 160f, gris(v + .16f), gris(v - .05f), Shader.TileMode.CLAMP); c.drawPath(path, p) }

        // pelo de atrás
        when (r.pelo) {
            0 -> tinta(ruta { moveTo(100f, 32f); cubicTo(146f, 30f, 150f, 70f, 147f, 112f); cubicTo(146f, 128f, 128f, 130f, 122f, 126f); lineTo(78f, 126f); cubicTo(70f, 130f, 54f, 128f, 53f, 112f); cubicTo(50f, 70f, 54f, 30f, 100f, 32f); close() }, pelo)
            1 -> { c.drawPath(ruta { addCircle(100f, 26f, 19f, Path.Direction.CW) }, lleno(gris(pelo + .05f))); c.drawCircle(x(94f), 21f, 9f, lleno(gris(brillo + .1f, 130), 5f)) }
            3 -> { val g = Random(semilla + 5); tinta(ruta { addOval(48f, 28f, 152f, 128f, Path.Direction.CW); for (k in 0 until 26) { val a = Math.PI * (1.02 + k / 25.0 * -2.06 + 1.0) + Math.PI / 2; val rx = 50 + g.nextInt(8); addCircle((100 + rx * Math.cos(a)).toFloat(), (84 + (56 + g.nextInt(10)) * Math.sin(a)).toFloat(), 14f + g.nextInt(7), Path.Direction.CW) } }, pelo) }
            4 -> tinta(ruta { moveTo(118f, 44f); cubicTo(168f, 36f, 172f, 92f, 160f, 150f); cubicTo(152f, 160f, 146f, 150f, 147f, 138f); cubicTo(152f, 96f, 140f, 70f, 118f, 66f); close() }, pelo)
            5 -> tinta(ruta { moveTo(100f, 33f); cubicTo(142f, 32f, 148f, 66f, 148f, 100f); cubicTo(149f, 134f, 156f, 158f, 150f, 178f); lineTo(50f, 178f); cubicTo(44f, 158f, 51f, 134f, 52f, 100f); cubicTo(52f, 66f, 58f, 32f, 100f, 33f); close() }, pelo)
            11 -> tinta(ruta { moveTo(100f, 33f); cubicTo(142f, 32f, 148f, 66f, 146f, 96f); cubicTo(147f, 118f, 150f, 130f, 142f, 138f); lineTo(58f, 138f); cubicTo(50f, 130f, 53f, 118f, 54f, 96f); cubicTo(52f, 66f, 58f, 32f, 100f, 33f); close() }, pelo)
            12 -> tinta(ruta { moveTo(100f, 31f); cubicTo(148f, 30f, 152f, 70f, 150f, 104f); cubicTo(150f, 122f, 140f, 138f, 130f, 136f); lineTo(70f, 136f); cubicTo(60f, 138f, 50f, 122f, 50f, 104f); cubicTo(48f, 70f, 52f, 30f, 100f, 31f); close() }, pelo)
            13 -> { val g = Random(semilla + 9); tinta(ruta { for (k in 0 until 22) { val a = Math.PI * (.78 + k / 21.0 * 1.44); val rr = 56 + g.nextInt(9); addCircle((100 + rr * Math.cos(a)).toFloat(), (78 + rr * Math.sin(a) * .98).toFloat(), 15f + g.nextInt(6), Path.Direction.CW) }; addOval(50f, 26f, 150f, 120f, Path.Direction.CW) }, pelo) }
            7 -> { val g = Random(semilla); tinta(ruta { for (k in 0 until 11) { val u = k / 10f; val xx = 52f + 96f * u; val lz = 128f + g.nextInt(34) - 26f * (1 - kotlin.math.abs(u - .5f) * 2); addRoundRect(xx - 6.5f, 50f, xx + 6.5f, lz, 6f, 6f, Path.Direction.CW) }; addOval(50f, 32f, 150f, 110f, Path.Direction.CW) }, pelo) }
        }

        // cuello, hombros y ropa
        lleno(-1); p.shader = LinearGradient(x(80f), 0f, x(122f), 0f, gris(r.piel - .06f), gris(r.piel - .34f), Shader.TileMode.CLAMP)
        c.drawPath(ruta { moveTo(84f, 112f); lineTo(84f, 146f); cubicTo(90f, 160f, 110f, 160f, 116f, 146f); lineTo(116f, 112f); close() }, p)
        c.drawOval(82f, 116f, 118f, 138f, lleno(gris(.05f, 95), 7f))
        val hombros = ruta { moveTo(22f, 204f); cubicTo(24f, 164f, 52f, 156f, 82f, 146f); cubicTo(90f, 158f, 110f, 158f, 118f, 146f); cubicTo(148f, 156f, 176f, 164f, 178f, 204f); close() }
        lleno(-1); p.shader = LinearGradient(x(30f), 150f, x(170f), 200f, gris(r.ropa + .1f), gris(r.ropa - .16f), Shader.TileMode.CLAMP); c.drawPath(hombros, p)
        when (r.cuello) {
            1 -> { p.shader = null; c.drawPath(ruta { moveTo(80f, 145f); cubicTo(86f, 168f, 114f, 168f, 120f, 145f); lineTo(124f, 150f); cubicTo(116f, 178f, 84f, 178f, 76f, 150f); close() }, lleno(gris(r.ropa + .16f))) }
            2 -> c.drawPath(ruta { moveTo(80f, 144f); lineTo(100f, 180f); lineTo(120f, 144f); lineTo(132f, 152f); lineTo(106f, 196f); lineTo(94f, 196f); lineTo(68f, 152f); close() }, lleno(gris(r.ropa + if (r.ropa > .6f) -.2f else .2f)))
            3 -> { c.drawPath(ruta { moveTo(74f, 148f); cubicTo(66f, 134f, 80f, 130f, 84f, 138f); cubicTo(90f, 158f, 110f, 158f, 116f, 138f); cubicTo(120f, 130f, 134f, 134f, 126f, 148f); cubicTo(118f, 174f, 82f, 174f, 74f, 148f); close() }, lleno(gris(r.ropa + .1f))); c.drawRoundRect(90f, 164f, 92.5f, 190f, 2f, 2f, lleno(gris(r.ropa + .5f))); c.drawRoundRect(108f, 164f, 110.5f, 184f, 2f, 2f, lleno(gris(r.ropa + .5f))) }
        }

        // orejas y cara
        c.drawOval(100f - an - 5, 82f, 100f - an + 6, 102f, lleno(gris(r.piel - if (r.luz) .1f else .3f))); c.drawOval(100f + an - 6, 82f, 100f + an + 5, 102f, lleno(gris(r.piel - if (r.luz) .3f else .1f)))
        val cara = ruta { moveTo(100f, 46f); cubicTo(100f + an * 1.12f, 46f, 100f + an * 1.08f, 80f, 100f + an * 1.0f, 98f); cubicTo(100f + an * .92f, 118f, 100f + an * .5f, 135f, 100f, 135f); cubicTo(100f - an * .5f, 135f, 100f - an * .92f, 118f, 100f - an * 1.0f, 98f); cubicTo(100f - an * 1.08f, 80f, 100f - an * 1.12f, 46f, 100f, 46f); close() }
        lleno(-1); p.shader = RadialGradient(x(84f), 78f, 78f, intArrayOf(gris(r.piel + .12f), gris(r.piel), gris(r.piel - .34f)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP); c.drawPath(cara, p)
        c.save(); c.clipPath(cara)
        c.drawOval(x(134f) - 20, 58f, x(134f) + 20, 140f, lleno(gris(.02f, 120), 13f)) // sombra del lado oscuro
        c.drawOval(76f, 124f, 124f, 146f, lleno(gris(.02f, 60), 7f))
        if (r.barba) c.drawPath(ruta { moveTo(62f, 98f); cubicTo(70f, 116f, 80f, 107f, 100f, 107f); cubicTo(120f, 107f, 130f, 116f, 138f, 98f); lineTo(140f, 142f); lineTo(60f, 142f); close() }, lleno(gris(pelo, 185), 3.5f))
        if (r.pelo == 10) c.drawOval(70f, 38f, 130f, 72f, lleno(gris(pelo, 70), 9f)) // rapado: solo la sombra
        if (r.pecas) { val g = Random(semilla + 21); repeat(16) { val s = if (it % 2 == 0) -1 else 1; c.drawCircle(100f + s * (9f + g.nextInt(17)), 97f + g.nextInt(11), .9f, lleno(gris(r.piel - .3f, 150))) } }
        // facciones: párpados, nariz y boca con pocas manchas
        val osc = (r.piel - .52f).coerceAtLeast(.03f)
        for (s in intArrayOf(-1, 1)) {
            val ex = 100f + s * 14.5f * r.cara
            c.drawOval(ex - 10, 79f, ex + 10, 92f, lleno(gris(.05f, 46), 4f))
            c.drawPath(ruta { moveTo(ex - 8.2f, 88f); quadTo(ex, 82.2f, ex + 8.2f, 88f); quadTo(ex, 91.6f, ex - 8.2f, 88f); close() }, lleno(gris(.95f, 225)))
            c.drawCircle(ex + .6f * lado, 87f, 3.2f, lleno(gris(.06f))); c.drawCircle(ex - 1f, 85.7f, .95f, lleno(gris(1f)))
            p.apply { reset(); isAntiAlias = true; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 2f; color = gris(osc * .5f) }
            c.drawPath(ruta { moveTo(ex - 8.6f, 88f); quadTo(ex, 81.4f, ex + 8.6f, 87.6f) }, p)
            p.strokeWidth = 2.7f; p.color = gris(pelo * .8f, 225)
            c.drawPath(ruta { moveTo(ex - s * 7.5f, 77f); quadTo(ex + s * 2f, 72.4f, ex + s * 9.5f, 76.4f) }, p)
        }
        c.drawPath(ruta { moveTo(x(102f), 84f); lineTo(x(107.5f), 104f); quadTo(x(103f), 108.5f, x(98f), 106f); close() }, lleno(gris(osc, 105), 2.6f))
        c.drawOval(x(99f) - 2.2f, 88f, x(99f) + 2.2f, 104f, lleno(gris(1f, 95), 2.4f))
        c.drawPath(ruta { moveTo(89f, 116.6f); quadTo(95f, 112.8f, 100f, 114.8f); quadTo(105f, 112.8f, 111f, 116.6f); quadTo(100f, 123.6f, 89f, 116.6f); close() }, lleno(gris(osc + .1f, 215)))
        p.apply { reset(); isAntiAlias = true; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 1.2f; color = gris(.04f, 170) }
        c.drawPath(ruta { moveTo(89.5f, 116.7f); quadTo(100f, 118.6f, 110.5f, 116.7f) }, p)
        c.drawOval(94f, 118.6f, 104f, 121.2f, lleno(gris(1f, 60), 1.4f))
        if (r.bigote) c.drawPath(ruta { moveTo(84f, 114.5f); quadTo(92f, 107f, 100f, 109.4f); quadTo(108f, 107f, 116f, 114.5f); quadTo(108f, 113.6f, 100f, 113.4f); quadTo(92f, 113.6f, 84f, 114.5f); close() }, lleno(gris(pelo, 225), 1.2f))
        c.drawOval(x(78f) - 9, 95f, x(78f) + 9, 110f, lleno(gris(1f, 46), 6f)) // luz en el pómulo
        c.restore()

        // pelo de enfrente
        val frente: Path? = when (r.pelo) {
            0 -> ruta { moveTo(60f, 92f); cubicTo(56f, 50f, 78f, 36f, 100f, 36f); cubicTo(126f, 36f, 146f, 52f, 140f, 94f); cubicTo(138f, 78f, 134f, 68f, 128f, 64f); cubicTo(110f, 72f, 88f, 74f, 68f, 66f); cubicTo(63f, 74f, 61f, 84f, 60f, 92f); close() }
            1 -> ruta { moveTo(63f, 82f); cubicTo(60f, 50f, 80f, 38f, 100f, 38f); cubicTo(122f, 38f, 140f, 50f, 137f, 82f); cubicTo(132f, 62f, 118f, 53f, 100f, 53f); cubicTo(82f, 53f, 68f, 62f, 63f, 82f); close() }
            2 -> ruta { moveTo(61f, 84f); cubicTo(52f, 60f, 60f, 40f, 78f, 36f); lineTo(84f, 28f); lineTo(94f, 34f); lineTo(106f, 25f); lineTo(114f, 33f); lineTo(130f, 31f); cubicTo(146f, 42f, 146f, 62f, 139f, 86f); cubicTo(137f, 74f, 133f, 68f, 130f, 64f); lineTo(120f, 70f); lineTo(114f, 60f); lineTo(100f, 71f); lineTo(94f, 60f); lineTo(80f, 72f); lineTo(76f, 62f); cubicTo(68f, 68f, 63f, 76f, 61f, 84f); close() }
            3 -> ruta { moveTo(58f, 96f); cubicTo(54f, 56f, 74f, 40f, 98f, 40f); cubicTo(128f, 38f, 146f, 60f, 142f, 98f); cubicTo(134f, 82f, 128f, 66f, 112f, 57f); cubicTo(94f, 74f, 70f, 74f, 58f, 96f); close() }
            4 -> ruta { moveTo(62f, 84f); cubicTo(58f, 48f, 80f, 37f, 102f, 37f); cubicTo(124f, 37f, 142f, 50f, 138f, 84f); cubicTo(134f, 66f, 122f, 55f, 104f, 53f); cubicTo(86f, 53f, 70f, 62f, 62f, 84f); close() }
            5 -> ruta { moveTo(58f, 118f); cubicTo(54f, 60f, 72f, 38f, 100f, 38f); cubicTo(128f, 38f, 146f, 60f, 142f, 118f); cubicTo(140f, 90f, 124f, 66f, 101f, 49f); cubicTo(78f, 66f, 60f, 90f, 58f, 118f); close() }
            6 -> ruta { moveTo(63f, 82f); cubicTo(60f, 52f, 78f, 41f, 100f, 41f); cubicTo(122f, 41f, 140f, 52f, 137f, 82f); cubicTo(135f, 70f, 131f, 62f, 124f, 59f); lineTo(76f, 59f); cubicTo(69f, 62f, 65f, 70f, 63f, 82f); close() }
            8 -> { val g = Random(semilla + 3); ruta { for (k in 0 until 13) { val u = k / 12f; addCircle(63f + 74f * u, 60f - 19f * kotlin.math.sin(u * Math.PI).toFloat() + g.nextInt(5), 9.5f + g.nextInt(4), Path.Direction.CW) }; addOval(64f, 36f, 136f, 66f, Path.Direction.CW) } }
            9 -> ruta { moveTo(62f, 82f); cubicTo(58f, 58f, 62f, 42f, 82f, 36f); cubicTo(104f, 22f, 138f, 28f, 143f, 48f); cubicTo(146f, 62f, 141f, 74f, 138f, 84f); cubicTo(136f, 72f, 134f, 64f, 126f, 60f); cubicTo(106f, 62f, 88f, 58f, 76f, 52f); cubicTo(69f, 60f, 64f, 70f, 62f, 82f); close() }
            10 -> null
            11 -> ruta { moveTo(60f, 104f); cubicTo(54f, 58f, 74f, 38f, 100f, 38f); cubicTo(126f, 38f, 146f, 58f, 140f, 104f); cubicTo(138f, 84f, 130f, 66f, 108f, 52f); cubicTo(84f, 60f, 64f, 78f, 60f, 104f); close() }
            12 -> ruta { moveTo(59f, 112f); cubicTo(54f, 60f, 70f, 37f, 100f, 37f); cubicTo(130f, 37f, 147f, 60f, 141f, 112f); cubicTo(139f, 88f, 132f, 66f, 84f, 50f); cubicTo(70f, 66f, 60f, 88f, 59f, 112f); close() }
            13 -> { val g = Random(semilla + 4); ruta { for (k in 0 until 12) { val u = k / 11f; addCircle(60f + 80f * u, 62f - 20f * kotlin.math.sin(u * Math.PI).toFloat() + g.nextInt(6), 11f + g.nextInt(4), Path.Direction.CW) } } }
            else -> ruta { moveTo(58f, 100f); cubicTo(52f, 54f, 76f, 38f, 100f, 38f); cubicTo(126f, 38f, 148f, 56f, 142f, 100f); cubicTo(138f, 78f, 130f, 60f, 100f, 55f); cubicTo(74f, 58f, 62f, 78f, 58f, 100f); close() }
        }
        frente?.let { f ->
            tinta(f, pelo + .03f)
            c.save(); c.clipPath(f); c.drawOval(x(80f) - 24, 36f, x(80f) + 24, 58f, lleno(gris(brillo + .24f, 120), 8f))
            p.apply { reset(); isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = .9f; color = gris(pelo - .12f, 110) }
            for (k in 0..12) c.drawPath(ruta { val q = 58f + k * 7f; moveTo(100f + (q - 100f) * .35f, 34f); quadTo(q, 50f, q + (q - 100f) * .22f, 98f) }, p)
            c.restore()
        }
        if (r.fleco == 1) tinta(ruta { moveTo(66f, 60f); cubicTo(84f, 46f, 116f, 46f, 134f, 60f); lineTo(131f, 77f); cubicTo(112f, 70f, 88f, 71f, 69f, 78f); close() }, pelo + .02f)
        if (r.fleco == 2) for (s in intArrayOf(-1, 1)) tinta(ruta { moveTo(100f + s * 2, 46f); cubicTo(100f + s * 22, 54f, 100f + s * 32, 74f, 100f + s * 37, 108f); cubicTo(100f + s * 28, 92f, 100f + s * 16, 72f, 100f + s * 2, 62f); close() }, pelo + .06f)
        if (r.pelo == 7) c.drawRoundRect(60f, 50f, 140f, 60f, 6f, 6f, lleno(gris(r.ropa + .1f)))
        if (r.lentes) {
            p.apply { reset(); isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = 2.4f; color = gris(.05f) }
            for (s in intArrayOf(-1, 1)) { val ex = 100f + s * 15f * r.cara; c.drawRoundRect(ex - 12.5f, 77f, ex + 12.5f, 97f, 9f, 9f, p) }
            c.drawLine(97.5f, 85f, 102.5f, 85f, p); c.drawLine(100f - 27.5f * r.cara, 84f, 100f - an, 82f, p); c.drawLine(100f + 27.5f * r.cara, 84f, 100f + an, 82f, p)
            for (s in intArrayOf(-1, 1)) { val ex = 100f + s * 15f * r.cara; c.drawPath(ruta { moveTo(ex - 7, 79f); lineTo(ex - 1, 79f); lineTo(ex - 8, 94f); lineTo(ex - 11, 90f); close() }, lleno(gris(1f, 70))) }
        }
        if (r.audifonos) {
            p.apply { reset(); isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = 6f; color = gris(.93f); strokeCap = Paint.Cap.ROUND }
            c.drawPath(ruta { moveTo(58f, 84f); cubicTo(50f, 14f, 150f, 14f, 142f, 84f) }, p)
            for (s in intArrayOf(-1, 1)) { val ex = 100f + s * 42f; c.drawRoundRect(ex - 8, 76f, ex + 8, 108f, 8f, 8f, lleno(gris(if (s * lado < 0) .96f else .62f))); c.drawRoundRect(ex - 4 - s * 3, 80f, ex + 4 - s * 3, 104f, 5f, 5f, lleno(gris(.12f, 160))) }
        }
        if (r.aretes) for (s in intArrayOf(-1, 1)) { p.apply { reset(); isAntiAlias = true; style = Paint.Style.STROKE; strokeWidth = 1.8f; color = gris(.97f) }; c.drawCircle(100f + s * (an + 1), 109f, 5.4f, p) }

        // grano final: une todo como una sola pintura
        val m = IntArray(px * px); b.getPixels(m, 0, px, 0, 0, px, px)
        var s = semilla * 7907 + 13
        for (i in m.indices) {
            s = s xor (s shl 13); s = s xor (s ushr 17); s = s xor (s shl 5)
            val g = m[i] and 255
            val v = (g + ((s and 255) - 128) * (.05f + .2f * (1 - kotlin.math.abs(g - 128) / 128f))).toInt().coerceIn(0, 255)
            m[i] = (255 shl 24) or (v shl 16) or (v shl 8) or v
        }
        b.setPixels(m, 0, px, 0, 0, px, px)
        return b
    }
}
