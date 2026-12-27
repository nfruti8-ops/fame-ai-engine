package mx.fame.app.pantallas

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import mx.fame.app.diseno.*

/** Las respuestas de trabajo traen títulos, listas, tablas y código. Se entiende lo común de Markdown; lo que no, se enseña como texto. */
sealed interface Parte {
    data class Parrafo(val t: String) : Parte
    data class Titulo(val t: String) : Parte
    data class Punto(val marca: String, val nivel: Int, val t: String) : Parte
    data class Codigo(val lengua: String, val t: String) : Parte
    data class Tabla(val filas: List<List<String>>) : Parte
    data object Raya : Parte
}
private val PUNTO = Regex("^(\\s*)([-*•]|\\d{1,3}[.)])\\s+(.*)$")
private val TITULO = Regex("^#{1,6}\\s+(.*)$")
private val RAYA = Regex("^([-*_])\\1{2,}$")
private val BAJO_TITULOS = Regex("^\\|?[\\s:|-]+\\|?$")

fun partes(t: String): List<Parte> {
    val r = ArrayList<Parte>(); val l = t.replace("\r", "").split("\n"); val p = StringBuilder(); var i = 0
    fun cierra() { if (p.isNotBlank()) r += Parte.Parrafo(p.toString().trim()); p.clear() }
    while (i < l.size) {
        val x = l[i]; val s = x.trim(); val punto = PUNTO.matchEntire(x)
        when {
            s.startsWith("```") -> { cierra(); val c = ArrayList<String>(); i++; while (i < l.size && !l[i].trim().startsWith("```")) c += l[i++]; r += Parte.Codigo(s.drop(3).trim(), c.joinToString("\n").trimEnd()) }
            s.isEmpty() -> cierra()
            TITULO.matches(s) -> { cierra(); r += Parte.Titulo(TITULO.matchEntire(s)!!.groupValues[1].trim().trimEnd('#', ' ').removeSurrounding("**")) }
            RAYA.matches(s) -> { cierra(); r += Parte.Raya }
            punto != null -> { cierra(); val (sangria, m, dice) = punto.destructured; r += Parte.Punto(if (m[0].isDigit()) m.dropLast(1) + "." else "•", (sangria.replace("\t", "  ").length / 2).coerceAtMost(3), dice.trim()) }
            s.startsWith("|") && s.count { it == '|' } > 1 -> {
                cierra(); val f = ArrayList<List<String>>()
                while (i < l.size && l[i].trim().startsWith("|")) { val y = l[i].trim(); if (!BAJO_TITULOS.matches(y)) f += y.trim('|').split("|").map { it.trim() }; i++ }
                i--; if (f.isNotEmpty()) r += Parte.Tabla(f)
            }
            // el renglón que sigue a un punto, con sangría, es de ese punto
            p.isEmpty() && x.startsWith("  ") && r.lastOrNull() is Parte.Punto && l.getOrNull(i - 1)?.isNotBlank() == true -> { val u = r.removeAt(r.lastIndex) as Parte.Punto; r += u.copy(t = u.t + "\n" + s) }
            else -> { if (p.isNotEmpty()) p.append('\n'); p.append(x.trimEnd()) }
        }
        i++
    }
    cierra(); return r
}

private val DENTRO = Regex("`([^`\n]+)`|\\*\\*(.+?)\\*\\*(?!\\*)|\\[([^\\]\n]{1,200})]\\((https?://[^\\s)]+)\\)|(https?://[^\\s<>«»\"')\\]]+)|(?<![\\p{L}\\p{N}*])\\*(?=\\S)([^*\n]+)(?<=\\S)\\*(?![\\p{L}\\p{N}*])|(?<![\\p{L}\\p{N}_])_([^_\n]+)_(?![\\p{L}\\p{N}_])")
/** Negritas, cursivas, código y enlaces dentro de un renglón. */
fun conFormato(t: String, fondo: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    fun enlace(url: String, dice: String) { pushLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)))); append(dice); pop() }
    var i = 0
    for (m in DENTRO.findAll(t)) {
        append(t.substring(i, m.range.first)); val g = m.groupValues
        when {
            g[1].isNotEmpty() -> { pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = fondo)); append(g[1]); pop() }
            g[2].isNotEmpty() -> { pushStyle(SpanStyle(fontWeight = FontWeight(650))); append(conFormato(g[2], fondo)); pop() }
            g[4].isNotEmpty() -> enlace(g[4], g[3])
            g[5].isNotEmpty() -> { val u = g[5].trimEnd('.', ',', ';', ':'); enlace(u, u); append(g[5].drop(u.length)) }
            else -> { pushStyle(SpanStyle(fontStyle = FontStyle.Italic)); append(g[6].ifEmpty { g[7] }); pop() }
        }
        i = m.range.last + 1
    }
    append(t.substring(i))
}

@Composable
fun ConFormato(t: String, modifier: Modifier = Modifier) {
    val l = remember(t) { partes(t) }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) {
        for (x in l) when (x) {
            is Parte.Parrafo -> Texto(conFormato(x.t, color.hundida))
            is Parte.Titulo -> Texto(conFormato(x.t, color.hundida), Modifier.padding(top = 5.dp), Letra.subtitulo)
            is Parte.Punto -> Row(Modifier.padding(start = (x.nivel * 16).dp), Arrangement.spacedBy(8.dp)) { Texto(x.marca, Modifier.width(if (x.marca.length > 2) 26.dp else 18.dp), Letra.cifras(Letra.cuerpo), color.suave, 1); Texto(conFormato(x.t, color.hundida), Modifier.weight(1f)) }
            is Parte.Codigo -> Codigo(x)
            is Parte.Tabla -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.chico)).background(color.superficie)) {
                val n = x.filas.maxOf { it.size }
                x.filas.forEachIndexed { i, f -> Row(Modifier.fillMaxWidth().then(if (i == 0) Modifier.background(color.hundida) else Modifier).padding(12.dp, 8.dp), Arrangement.spacedBy(10.dp)) { for (k in 0 until n) Texto(conFormato(f.getOrElse(k) { "" }, color.hundida), Modifier.weight(1f), if (i == 0) Letra.menorFuerte else Letra.menor) } }
            }
            Parte.Raya -> Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(1.dp).background(color.linea))
        }
    }
}

@Composable
private fun Codigo(x: Parte.Codigo) {
    val ctx = LocalContext.current; val capas = LocalCapas.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.chico)).background(color.superficie)) {
        Row(Modifier.fillMaxWidth().background(color.hundida).padding(start = 14.dp, end = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Texto(x.lengua.ifEmpty { "código" }, estilo = Letra.nota, color = color.suave, lineas = 1)
            Row(Modifier.pulsable(que = "Copiar código") { copiar(ctx, x.t); capas.avisar(Ico.COPIAR, "Código copiado") }.padding(10.dp, 11.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Icono(Ico.COPIAR, tam = 15.dp, tinte = color.suave); Texto("Copiar", estilo = Letra.nota, color = color.suave) }
        }
        BasicText(x.t, Modifier.horizontalScroll(rememberScrollState()).padding(14.dp, 12.dp), Letra.menor.copy(color = color.tinta, fontFamily = FontFamily.Monospace), softWrap = false)
    }
}
