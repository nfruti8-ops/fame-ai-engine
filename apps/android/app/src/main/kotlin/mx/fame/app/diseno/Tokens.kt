package mx.fame.app.diseno

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import mx.fame.app.R
import mx.fame.app.nucleo.Ajustes
import mx.fame.app.nucleo.Calidad
import mx.fame.app.nucleo.Movimiento

/** Cada tema está dibujado aparte: ninguno es el otro invertido. */
@Immutable
class Colores(
    val oscuro: Boolean, val fondo: Color, val superficie: Color, val elevada: Color, val hundida: Color, val linea: Color,
    val tinta: Color, val suave: Color, val tenue: Color, val boton: Color, val enBoton: Color,
    val mia: Color, val enMia: Color, val suya: Color, val sombra: Color, val velo: Color,
)

val Claro = Colores(
    false, Color(0xFFFFFFFF), Color(0xFFF4F4F6), Color(0xFFFFFFFF), Color(0xFFEAEAED), Color(0x14000000),
    Color(0xFF0B0B0C), Color(0xFF66666C), Color(0xFF77777D), Color(0xFF0B0B0C), Color.White,
    Color(0xFF0B0B0C), Color.White, Color(0xFFF0F0F2), Color(0x26000000), Color(0x59DADADD),
)
val Oscuro = Colores(
    true, Color(0xFF000000), Color(0xFF141416), Color(0xFF1C1C1F), Color(0xFF26262A), Color(0x1FFFFFFF),
    Color(0xFFFFFFFF), Color(0xFFA3A3AA), Color(0xFF85858C), Color.White, Color(0xFF0B0B0C),
    Color.White, Color(0xFF0B0B0C), Color(0xFF1D1D20), Color(0x99000000), Color(0x99000000),
)
fun Colores.contrastado() = Colores(oscuro, fondo, superficie, elevada, hundida, if (oscuro) Color(0x73FFFFFF) else Color(0x73000000), tinta, if (oscuro) Color(0xFFDADADF) else Color(0xFF3A3A3E), if (oscuro) Color(0xFFC4C4CA) else Color(0xFF4A4A4F), boton, enBoton, mia, enMia, suya, sombra, velo)

/** El color solo aparece cuando significa algo. */
object Senal {
    val azul = Color(0xFF2F7BFF); val rojo = Color(0xFFFF453A); val verde = Color(0xFF14B856); val ambar = Color(0xFFFF9F0A); val fuego = Color(0xFFFF4A1C)
}
/** Color secundario de cada perfil. El 0 es sin color. */
val Acentos = listOf(Color.Unspecified, Color(0xFF5B8DEF), Color(0xFFE8557A), Color(0xFFF08A3C), Color(0xFF3DAA78), Color(0xFF9A7BE0), Color(0xFFD9A72B), Color(0xFF38A9B8))

object Radio { val chico = 12.dp; val medio = 20.dp; val grande = 28.dp; val hoja = 34.dp; val burbuja = 20.dp }
object Aire { val borde = 20.dp; val s = 8.dp; val m = 12.dp; val l = 20.dp; val xl = 32.dp }

val LocalColores = staticCompositionLocalOf { Claro }
val LocalAjustes = staticCompositionLocalOf { Ajustes() }
/** Calidad en uso: la elegida, o una menor si el teléfono pierde cuadros. */
val LocalCalidad = staticCompositionLocalOf { Calidad.ALTA }

/** Duraciones y curvas. Todo se puede interrumpir: los resortes heredan la velocidad del dedo. */
@Immutable
class Motores(val m: Movimiento) {
    val quieto get() = m == Movimiento.REDUCIDO
    private val organica = CubicBezierEasing(.22f, 1f, .36f, 1f)
    fun <T> resorte(rebote: Float = .78f, rigidez: Float = 420f): FiniteAnimationSpec<T> = when (m) {
        Movimiento.COMPLETO -> spring(rebote, rigidez)
        Movimiento.SUAVE -> spring(1f, rigidez)
        Movimiento.REDUCIDO -> tween(120)
    }
    fun <T> toque(): FiniteAnimationSpec<T> = resorte(.62f, 900f)
    fun <T> entra(ms: Int = 320, espera: Int = 0): FiniteAnimationSpec<T> = if (quieto) tween(90) else tween(ms, espera, organica)
    fun <T> sale(ms: Int = 180): FiniteAnimationSpec<T> = if (quieto) snap() else tween(ms)
}
val LocalMotores = staticCompositionLocalOf { Motores(Movimiento.COMPLETO) }

val color: Colores @Composable @ReadOnlyComposable get() = LocalColores.current
val motor: Motores @Composable @ReadOnlyComposable get() = LocalMotores.current

private fun inter(peso: Int, optico: Float) = FontFamily(Font(R.font.inter, FontWeight(peso), variationSettings = FontVariation.Settings(FontVariation.weight(peso), FontVariation.Setting("opsz", optico))))
private fun estilo(tam: Int, alto: Int, peso: Int, junto: Float) = TextStyle(
    fontFamily = inter(peso, tam.coerceIn(14, 32).toFloat()), fontWeight = FontWeight(peso), fontSize = tam.sp, lineHeight = alto.sp, letterSpacing = junto.em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** Inter (OFL): variable, con corte óptico propio para títulos y para texto chico. */
object Letra {
    val marca = estilo(64, 64, 800, -.055f)
    val titular = estilo(34, 38, 700, -.035f)
    val titulo = estilo(24, 29, 700, -.028f)
    val subtitulo = estilo(17, 22, 600, -.018f)
    val cuerpo = estilo(16, 22, 400, -.011f)
    val fuerte = estilo(16, 22, 600, -.014f)
    val menor = estilo(14, 19, 400, -.006f)
    val menorFuerte = estilo(14, 19, 600, -.008f)
    val nota = estilo(12, 16, 500, 0f)
    val micro = estilo(11, 14, 600, .005f)
    /** Números que no brincan al cambiar. */
    fun cifras(t: TextStyle) = t.copy(fontFeatureSettings = "tnum")
}

@Composable
fun Texto(t: String, modifier: Modifier = Modifier, estilo: TextStyle = Letra.cuerpo, color: Color = mx.fame.app.diseno.color.tinta, lineas: Int = Int.MAX_VALUE, centro: Boolean = false) =
    BasicText(t, modifier, estilo.copy(color = color, textAlign = if (centro) TextAlign.Center else TextAlign.Unspecified), overflow = TextOverflow.Ellipsis, maxLines = lineas)

@Composable
fun Texto(t: AnnotatedString, modifier: Modifier = Modifier, estilo: TextStyle = Letra.cuerpo, color: Color = mx.fame.app.diseno.color.tinta, lineas: Int = Int.MAX_VALUE) =
    BasicText(t, modifier, estilo.copy(color = color), overflow = TextOverflow.Ellipsis, maxLines = lineas)

/** Una sola línea que se encoge antes que cortarse (nombres y cifras grandes). */
@Composable
fun TextoAjustado(t: String, modifier: Modifier = Modifier, estilo: TextStyle, color: Color = mx.fame.app.diseno.color.tinta, minimo: TextUnit = 14.sp) =
    BasicText(t, modifier, estilo.copy(color = color), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(minimo, estilo.fontSize, 1.sp))
