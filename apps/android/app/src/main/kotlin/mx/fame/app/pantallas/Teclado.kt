package mx.fame.app.pantallas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Motor

/**
 * Teclado de FAME. Escribe directo en el campo de texto que se le da: no pasa por el teclado del sistema, no guarda lo que se
 * escribe y no lo manda a ningún lado. Las sugerencias salen de una lista fija y de palabras de tus propios mensajes en este teléfono.
 */
object Palabras {
    private val ES = "que de no a la el es y en lo un por qué me una te los se con para mi está si bien pero yo eso las sí su tu aquí del al como le más esto ya todo esta vamos muy hay ahora algo estoy tengo nos tú nada cuando ha este sé estás así puedo cómo quiero sólo solo soy tiene gracias o él bueno fue ser hacer son todos era eres vez tienes creo ella he ese voy puede sabes hola sus porque dios quien nunca dónde quieres casa favor esa dos tan señor tiempo verdad estaba mejor están va hombre usted mucho hace entonces siento tenemos puedes ahí ti vida ver alguien sin hasta sido tal vez mañana noche hoy después nadie donde nuevo trabajo amigo amiga amigos cosas algún otra otro gente cosa importa mismo todavía cierto años siempre realmente momento día días buena buenas buenos bonita bonito escuela familia mamá papá hermano hermana novio novia música canción película serie comida café agua perro gato gusta gustaría encanta quieras quiere necesito necesitas pensé pienso piensas creer entiendo entiendes contigo conmigo también tampoco además mientras durante aunque quizá quizás obvio claro perfecto genial increíble padre chido neta órale ándale platícame cuéntame dime dónde cuándo cuánto cuál quién adiós luego temprano tarde noches semana mes año lunes martes miércoles jueves viernes sábado domingo ciudad calle camino viaje playa montaña libro foto fotos video mensaje llamada teléfono computadora juego jugar correr caminar dormir comer cocinar leer escribir escuchar hablar platicar salir llegar regresar pensar sentir reír llorar bailar cantar feliz triste enojado enojada cansado cansada aburrido aburrida emocionado emocionada nervioso nerviosa tranquilo tranquila corazón amor cariño abrazo beso sueño miedo suerte razón problema pregunta respuesta historia secreto fácil difícil rápido lento grande pequeño último primera primero México español inglés".split(' ')
    private val EN = "the you i to a and it that of me what is in this know i'm for no have my don't just not do be your we it's so but all well oh about right you're get here out going like yeah if can up want think that's now go him how got did why see come good really look will okay back can't mean tell i'll hey he's could didn't yes something would been some or because who say take way make little love need gonna never too she's one ever where time thanks thank friend friends please tomorrow today tonight morning night happy sorry better maybe always music movie school work home family weekend everything nothing someone anything beautiful amazing funny great".split(' ')
    fun sugerir(t: String, ingles: Boolean, propias: Collection<String>): List<String> {
        val p = t.takeLastWhile { it.isLetter() || it == '\'' }
        if (p.isEmpty()) return emptyList()
        val d = Motor.doblar(p); val base = if (ingles) EN else ES
        val r = (propias.asSequence() + base.asSequence()).filter { val w = Motor.doblar(it); w.startsWith(d) && !it.equals(p, true) }
            .distinctBy { it.lowercase() }.sortedBy { if (Motor.doblar(it) == d) 0 else 1 }.take(2).toList()
        val may = p.first().isUpperCase()
        return listOf(p) + r.map { if (may) it.replaceFirstChar { c -> c.uppercase() } else it }
    }
}

private val VARIAS = mapOf('a' to "áàâä", 'e' to "éèêë", 'i' to "íìîï", 'o' to "óòôö", 'u' to "úüùû", 'n' to "ñ", 'c' to "ç", '?' to "¿", '!' to "¡", '$' to "€£¢", '-' to "–—", '.' to "…", '"' to "«»")
val EMOJIS = "😀 😂 🤣 😊 😍 🥰 😘 😎 🤔 😅 😭 😢 😡 😱 🙄 😴 🤗 🤭 😏 😬 🥺 😇 🤩 🥳 😌 🙃 😜 🤪 😳 🤯 😤 😔 👍 👎 👏 🙌 🙏 💪 🤝 👋 ✌️ 🤞 🤙 👀 ❤️ 🖤 🤍 💔 💕 ✨ 🔥 ⭐ 🌙 ☀️ 🌧️ 🌈 🌊 🌵 🌸 🌮 🍕 ☕ 🍺 🎂 🎉 🎁 🎶 🎧 🎤 🎸 🎬 📷 📚 ✏️ 💻 📱 🎮 ⚽ 🏀 🚲 🚗 ✈️ 🏠 🐶 🐱 🐢 🦋 🐸 👻 💀 🤖 👑 💎 ⚡ 💯 ✅ ❌ ❓ ❗ 💤 💬".split(' ')

private fun TextFieldState.poner(s: String) = edit { val a = selection.min; replace(a, selection.max, s); selection = TextRange(a + s.length) }
private fun TextFieldState.borrar(palabra: Boolean = false): Boolean {
    if (text.isEmpty() || selection.max == 0) return false
    edit {
        if (!selection.collapsed) { val a = selection.min; delete(a, selection.max); selection = TextRange(a) } else {
            val a = selection.min; val t = toString()
            // un emoji puede ocupar varios caracteres: se borra completo
            val desde = if (palabra) t.take(a).trimEnd().dropLastWhile { !it.isWhitespace() }.length else java.text.BreakIterator.getCharacterInstance().let { it.setText(t); it.preceding(a) }.coerceAtLeast(0)
            delete(desde, a); selection = TextRange(desde)
        }
    }
    return true
}

@Composable
fun TecladoFame(estado: TextFieldState, propias: Collection<String>, modifier: Modifier = Modifier, maximo: Int = 1_200, alSistema: () -> Unit, alEnviar: (() -> Unit)?) {
    val f = LocalFame.current; val a = LocalAjustes.current; val taller = LocalTaller.current
    var hoja by remember { mutableIntStateOf(0) } // 0 letras, 1 números, 2 símbolos, 3 emojis
    var mayus by remember { mutableIntStateOf(0) } // 1 una letra, 2 fijas
    val texto = estado.text.toString(); val antes = texto.take(estado.selection.min)
    val inicio = antes.isBlank() || antes.trimEnd().lastOrNull()?.let { it in ".?!\n" && antes.last().isWhitespace() } == true
    val alto = mayus > 0 || inicio && hoja == 0
    fun escribe(s: String, son: Sonido = Sonido.TECLA) { taller.vibrar(Toque.TECLA); taller.sonar(son); if (estado.text.length + s.length <= maximo) estado.poner(s); if (mayus == 1) mayus = 0 }
    val letra: (Char) -> Unit = { ch -> escribe(if (alto) ch.uppercase() else ch.toString()) }
    Column(modifier.fillMaxWidth().background(if (color.oscuro) color.superficie else androidx.compose.ui.graphics.Color(0xFFE6E6EA)).padding(horizontal = 3.dp).padding(top = 4.dp, bottom = 6.dp)) {
        // sugerencias
        Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
            val s = if (a.sugerencias && hoja == 0) remember(antes, a.tecladoIngles) { Palabras.sugerir(antes, a.tecladoIngles, propias) } else emptyList()
            repeat(3) { i ->
                Box(Modifier.weight(1f).fillMaxHeight().then(s.getOrNull(i)?.let { w -> Modifier.pulsable(.95f, haptica = Toque.TECLA, que = "Usar $w") { taller.sonar(Sonido.TECLA_ESPACIO); val n = antes.takeLastWhile { it.isLetter() || it == '\'' }.length; estado.edit { val p = selection.min; replace(p - n, p, "$w "); selection = TextRange(p - n + w.length + 1) } } } ?: Modifier), Alignment.Center) {
                    s.getOrNull(i)?.let { Texto(it, estilo = if (i == 0) Letra.cuerpo else Letra.fuerte, color = if (i == 0) color.suave else color.tinta, lineas = 1) }
                }
                if (i < 2 && s.isNotEmpty()) Box(Modifier.size(1.dp, 20.dp).background(color.linea))
            }
        }
        AnimatedContent(hoja, transitionSpec = { fadeIn(tween(110)) togetherWith fadeOut(tween(70)) }, label = "") { h ->
            if (h == 3) Emojis({ escribe(it) }, { if (estado.borrar(it)) { taller.vibrar(Toque.TECLA); taller.sonar(Sonido.TECLA_BORRAR) } }) { hoja = 0 }
            else Column {
                val filas = when (h) { 0 -> if (a.tecladoIngles) listOf("qwertyuiop", "asdfghjkl", "zxcvbnm") else listOf("qwertyuiop", "asdfghjklñ", "zxcvbnm"); 1 -> listOf("1234567890", "-/:;()$&@\"", ".,?!'¿¡"); else -> listOf("[]{}#%^*+=", "_\\|~<>€£¥•", ".,?!'«»") }
                filas.forEachIndexed { i, fila ->
                    Row(Modifier.fillMaxWidth().height(53.dp)) {
                        if (i == 1 && fila.length == 9) Spacer(Modifier.weight(.5f))
                        if (i == 2) { if (h == 0) TeclaIcono(Ico.MAYUS, if (mayus == 2) "Mayúsculas fijas" else "Mayúsculas", 1.4f, alto) { taller.vibrar(Toque.TECLA); taller.sonar(Sonido.TECLA); mayus = when { mayus == 1 -> 2; mayus == 2 -> 0; else -> 1 } } else TeclaTexto(if (h == 1) "#+=" else "123", "Más símbolos", 1.4f) { taller.vibrar(Toque.TECLA); taller.sonar(Sonido.TECLA); hoja = if (h == 1) 2 else 1 } }
                        fila.forEach { ch -> Tecla(ch, alto && h == 0) { c -> if (c.isLetter()) letra(c) else escribe(c.toString()) } }
                        if (i == 2) TeclaBorrar(1.4f) { if (estado.borrar(it)) { taller.vibrar(Toque.TECLA); taller.sonar(Sonido.TECLA_BORRAR) } }
                        if (i == 1 && fila.length == 9) Spacer(Modifier.weight(.5f))
                    }
                }
                Row(Modifier.fillMaxWidth().height(53.dp)) {
                    TeclaTexto(if (h == 0) "123" else "ABC", if (h == 0) "Números" else "Letras", 1.35f) { taller.vibrar(Toque.TECLA); taller.sonar(Sonido.TECLA); hoja = if (h == 0) 1 else 0 }
                    TeclaIcono(Ico.TECLADO, "Usar el teclado del teléfono", 1.1f) { alSistema() }
                    TeclaIcono(Ico.CARA, "Emojis", 1.1f) { taller.vibrar(Toque.TECLA); hoja = 3 }
                    Espacio(estado, if (a.tecladoIngles) "English" else "español", 4.1f, alMantener = { f.ajustar { it.copy(tecladoIngles = !it.tecladoIngles) } }) {
                        // dos espacios seguidos: punto
                        if (antes.length > 1 && antes.last() == ' ' && antes[antes.length - 2].isLetterOrDigit()) { estado.borrar(); escribe(". ", Sonido.TECLA_ESPACIO) } else escribe(" ", Sonido.TECLA_ESPACIO)
                    }
                    if (alEnviar != null && a.enterEnvia) TeclaIcono(Ico.ENVIAR, "Enviar", 1.6f, true) { taller.vibrar(Toque.TECLA); alEnviar() } else TeclaIcono(Ico.INTRO, "Nueva línea", 1.6f) { escribe("\n") }
                }
            }
        }
    }
}

@Composable
private fun fondoTecla(suave: Boolean) = if (color.oscuro) (if (suave) androidx.compose.ui.graphics.Color(0xFF2C2C30) else androidx.compose.ui.graphics.Color(0xFF424247)) else (if (suave) androidx.compose.ui.graphics.Color(0xFFCBCBD1) else androidx.compose.ui.graphics.Color.White)

/** Letra: responde al bajar el dedo. Sostenida, ofrece sus acentos; se elige deslizando. */
@Composable
private fun RowScope.Tecla(ch: Char, alto: Boolean, alEscribir: (Char) -> Unit) {
    var baja by remember { mutableStateOf(false) }; var otras by remember { mutableStateOf<String?>(null) }; var cual by remember { mutableIntStateOf(0) }
    val escribe by rememberUpdatedState(alEscribir); val taller = LocalTaller.current; val s = rememberCoroutineScope()
    val fondo = fondoTecla(false); val sombra = color.sombra; val hundida = color.boton; val t = if (alto) ch.uppercase() else ch.toString()
    Box(
        Modifier.weight(1f).fillMaxHeight().semantics { role = Role.Button; contentDescription = t; onClick { escribe(ch); true } }.pointerInput(ch) {
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); baja = true; var usada = false
                val larga = VARIAS[ch]?.let { v -> s.launch { delay(330); otras = v; cual = 0; usada = true; taller.vibrar(Toque.UMBRAL) } }
                if (larga == null) escribe(ch)
                while (true) {
                    val e = awaitPointerEvent(); val p = e.changes.firstOrNull { it.id == d.id } ?: break
                    if (otras != null) { val n = ((p.position.x - d.position.x) / 40.dp.toPx()).toInt().coerceIn(0, otras!!.length - 1); if (n != cual) { cual = n; taller.vibrar(Toque.SELECCION) } }
                    p.consume(); if (!p.pressed) break
                }
                larga?.cancel(); if (larga != null) escribe(if (usada && otras != null) otras!![cual] else ch)
                baja = false; otras = null
            }
        }.padding(3.dp, 4.dp).drawBehind { drawRoundRect(sombra, Offset(0f, 1.5.dp.toPx()), size, CornerRadius(9.dp.toPx())); drawRoundRect(fondo, cornerRadius = CornerRadius(9.dp.toPx())) },
        Alignment.Center,
    ) {
        Texto(t, estilo = Letra.titulo.copy(fontSize = 23.sp, fontWeight = androidx.compose.ui.text.font.FontWeight(400), letterSpacing = 0.sp))
        if (baja) {
            val alza = with(androidx.compose.ui.platform.LocalDensity.current) { 58.dp.roundToPx() }
            Popup(Alignment.TopCenter, IntOffset(0, -alza), properties = PopupProperties(focusable = false, clippingEnabled = true)) {
                Row(Modifier.flota(RoundedCornerShape(14.dp), 10.dp).clip(RoundedCornerShape(14.dp)).background(if (color.oscuro) androidx.compose.ui.graphics.Color(0xFF55555B) else androidx.compose.ui.graphics.Color.White).padding(4.dp)) {
                    val o = otras
                    if (o == null) Box(Modifier.size(42.dp, 48.dp), Alignment.Center) { Texto(t, estilo = Letra.titular) }
                    else o.forEachIndexed { i, x -> Box(Modifier.size(40.dp, 48.dp).background(if (i == cual) hundida else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(11.dp)), Alignment.Center) { Texto(if (alto) x.uppercase() else x.toString(), estilo = Letra.titulo, color = if (i == cual) color.enBoton else color.tinta) } }
                }
            }
        }
    }
}

@Composable
private fun RowScope.TeclaBase(que: String, peso: Float, activa: Boolean, modifier: Modifier, dentro: @Composable () -> Unit) {
    val fondo = if (activa) color.boton else fondoTecla(true); val sombra = color.sombra
    Box(Modifier.weight(peso).fillMaxHeight().semantics { contentDescription = que }.then(modifier).padding(3.dp, 4.dp).drawBehind { drawRoundRect(sombra, Offset(0f, 1.5.dp.toPx()), size, CornerRadius(9.dp.toPx())); drawRoundRect(fondo, cornerRadius = CornerRadius(9.dp.toPx())) }, Alignment.Center) { dentro() }
}
@Composable
private fun RowScope.TeclaIcono(i: Ico, que: String, peso: Float, activa: Boolean = false, alTocar: () -> Unit) = TeclaBase(que, peso, activa, Modifier.pulsable(.94f, haptica = null, alTocar = alTocar)) { Icono(i, tam = 22.dp, tinte = if (activa) color.enBoton else color.tinta, activo = activa) }
@Composable
private fun RowScope.TeclaTexto(t: String, que: String, peso: Float, alTocar: () -> Unit) = TeclaBase(que, peso, false, Modifier.pulsable(.94f, haptica = null, alTocar = alTocar)) { Texto(t, estilo = Letra.fuerte) }

/** Sostener borra seguido; después de un segundo, palabra por palabra. */
private fun Modifier.borraSeguido(s: kotlinx.coroutines.CoroutineScope, borra: () -> ((Boolean) -> Unit)) = semantics { role = Role.Button; onClick { borra()(false); true } }.pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown().consume()
        val j = s.launch { borra()(false); delay(380); repeat(14) { borra()(false); delay(58) }; while (true) { borra()(true); delay(170) } }
        do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed })
        j.cancel()
    }
}
@Composable
private fun RowScope.TeclaBorrar(peso: Float, alBorrar: (Boolean) -> Unit) { val b by rememberUpdatedState(alBorrar); val s = rememberCoroutineScope(); TeclaBase("Borrar", peso, false, Modifier.borraSeguido(s) { b }) { Icono(Ico.BORRAR, tam = 23.dp) } }

/** Barra espaciadora: deslizar mueve el cursor, sostener cambia de idioma. */
@Composable
private fun RowScope.Espacio(estado: TextFieldState, idioma: String, peso: Float, alMantener: () -> Unit, alTocar: () -> Unit) {
    val toca by rememberUpdatedState(alTocar); val taller = LocalTaller.current; val s = rememberCoroutineScope()
    val fondo = fondoTecla(false); val sombra = color.sombra; var mueve by remember { mutableStateOf(false) }
    Box(
        Modifier.weight(peso).fillMaxHeight().semantics { role = Role.Button; contentDescription = "Espacio"; onClick { toca(); true } }.pointerInput(Unit) {
            awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); var x = 0f; var usado = false
                val larga = s.launch { delay(620); if (!mueve) { usado = true; taller.vibrar(Toque.MEDIO); alMantener() } }
                while (true) {
                    val e = awaitPointerEvent(); val p = e.changes.firstOrNull { it.id == d.id } ?: break
                    x += p.positionChange().x; val paso = 9.dp.toPx()
                    if (mueve || kotlin.math.abs(x) > 14.dp.toPx() && !usado) { mueve = true; val n = (x / paso).toInt(); if (n != 0) { x -= n * paso; taller.vibrar(Toque.SELECCION); estado.edit { selection = TextRange((selection.min + n).coerceIn(0, length)) } } }
                    p.consume(); if (!p.pressed) break
                }
                larga.cancel(); if (!mueve && !usado) toca(); mueve = false
            }
        }.padding(3.dp, 4.dp).drawBehind { drawRoundRect(sombra, Offset(0f, 1.5.dp.toPx()), size, CornerRadius(9.dp.toPx())); drawRoundRect(fondo, cornerRadius = CornerRadius(9.dp.toPx())) },
        Alignment.Center,
    ) { Texto(if (mueve) "‹  mover  ›" else idioma, Modifier.graphicsLayer { alpha = .75f }, Letra.nota) }
}

@Composable
private fun Emojis(alEscribir: (String) -> Unit, alBorrar: (Boolean) -> Unit, alVolver: () -> Unit) = Column(Modifier.height(212.dp)) {
    LazyVerticalGrid(GridCells.Fixed(8), Modifier.weight(1f).desvanecer(6.dp, 10.dp), contentPadding = PaddingValues(6.dp)) { items(EMOJIS) { e -> Box(Modifier.height(46.dp).pulsable(.8f, haptica = null, que = e) { alEscribir(e) }, Alignment.Center) { Texto(e, estilo = Letra.titular.copy(fontSize = 27.sp)) } } }
    Row(Modifier.height(50.dp), Arrangement.spacedBy(0.dp)) { TeclaTexto("ABC", "Letras", 1f, alVolver); Spacer(Modifier.weight(3f)); TeclaBorrar(1f, alBorrar) }
}
