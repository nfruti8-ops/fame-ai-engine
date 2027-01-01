package mx.fame.app.pantallas

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Motor
import mx.fame.app.nucleo.Perfil

/** Marca: letras que aparecen rociadas, con su punto final. */
@Composable
fun Marca(modifier: Modifier = Modifier, tinta: Color = color.tinta, tam: androidx.compose.ui.text.TextStyle = Letra.marca, animada: Boolean = true) {
    val m = motor
    Row(modifier.clearAndSetSemantics { contentDescription = "FAME" }, verticalAlignment = Alignment.Bottom) {
        "FAME.".forEachIndexed { i, ch ->
            val v = remember { Animatable(if (animada) 0f else 1f) }
            LaunchedEffect(Unit) { if (animada) v.animateTo(1f, m.entra(700, 120 + i * 80)) }
            Texto(ch.toString(), Modifier.graphicsLayer { alpha = v.value; translationY = (1 - v.value) * 26.dp.toPx(); val s = 1.18f - .18f * v.value; scaleX = s; scaleY = s }, tam, tinta)
        }
    }
}

@Composable
fun Bienvenida() {
    val f = LocalFame.current; val capas = LocalCapas.current; val m = motor; val taller = LocalTaller.current
    var paso by rememberSaveable { mutableIntStateOf(0) }
    val nombre = rememberTextFieldState(f.vida.perfil.nombre); val usuario = rememberTextFieldState(f.vida.perfil.usuario)
    var foto by rememberSaveable { mutableStateOf(f.vida.perfil.foto) }
    var adulto by rememberSaveable { mutableStateOf(false) }
    BackHandler(paso > 0) { paso-- }
    val elegir = elegirFotos(1) { foto = it.first() }
    Box(Modifier.fillMaxSize().background(Color(0xFF050505))) {
        Graffiti(Mezcla.acceso(), Modifier.fillMaxSize(), deriva = true)
        // en el último paso la pintura termina de cubrir
        val noche by androidx.compose.animation.core.animateFloatAsState(if (paso == 3) .88f else 0f, tween(600), label = "")
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = noche }.background(Color(0xFF050505)))
        AnimatedContent(paso, transitionSpec = { val d = if (targetState > initialState) 1 else -1; (fadeIn(tween(300, 90)) + slideInHorizontally(m.entra(420)) { it / 5 * d }) togetherWith (fadeOut(tween(150)) + slideOutHorizontally(tween(220)) { -it / 7 * d }) }, label = "pasos") { p ->
            if (p == 0) Portada({ paso = 1 }) { capas.comoFunciona() }
            else Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BotonRedondo(Ico.ATRAS, "Volver", fondo = (if (p == 3) Color.White else Color.Black).copy(alpha = if (p == 3) .16f else .08f), tinte = if (p == 3) Color.White else Color(0xFF0B0B0C)) { paso-- }
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(3) { i -> Box(Modifier.size(if (i == p - 1) 22.dp else 7.dp, 7.dp).background((if (p == 3) Color.White else Color.Black).copy(alpha = if (i == p - 1) .85f else .25f), CircleShape)) } }
                    Spacer(Modifier.weight(1f)); Spacer(Modifier.size(46.dp))
                }
                Column(Modifier.weight(1f).fillMaxWidth().widthIn(max = 460.dp).verticalScroll(rememberScrollState()), Arrangement.Center, Alignment.CenterHorizontally) {
                    when (p) {
                        1 -> {
                            val foco = remember { FocusRequester() }
                            LaunchedEffect(Unit) { foco.requestFocus() }
                            Texto("¿Cómo te llamas?", Modifier.aparece(), Letra.titular, Color(0xFF0B0B0C), centro = true)
                            Texto(if (f.soloLia) "Así te va a decir Lía." else "Así te van a decir los personajes.", Modifier.padding(top = 6.dp, bottom = 26.dp).aparece(1), Letra.cuerpo, Color(0xFF303034), centro = true)
                            CampoAcceso(nombre, "Tu nombre", 40, KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next), foco) { if (nombre.text.isNotBlank()) paso = 2 }
                        }
                        2 -> {
                            LaunchedEffect(Unit) { if (usuario.text.isEmpty()) usuario.setTextAndPlaceCursorAtEnd(sugerirUsuario(nombre.text.toString())) }
                            Texto("Tu lugar en FAME", Modifier.aparece(), Letra.titular, Color(0xFF0B0B0C), centro = true)
                            Texto("Una foto si quieres, y tu usuario.", Modifier.padding(top = 6.dp, bottom = 24.dp).aparece(1), Letra.cuerpo, Color(0xFF303034), centro = true)
                            Box(Modifier.aparece(2).size(112.dp).pulsable(que = "Elegir foto", alTocar = elegir).clip(CircleShape).background(Color(0xFF0B0B0C)), Alignment.Center) {
                                foto?.let { Foto(it, Modifier.fillMaxSize(), 300) } ?: Icono(Ico.CAMARA, tam = 34.dp, tinte = Color.White, que = "Agregar foto")
                            }
                            Spacer(Modifier.height(22.dp))
                            CampoAcceso(usuario, "usuario", 24, KeyboardOptions(KeyboardCapitalization.None, imeAction = ImeAction.Next)) { if (limpio(usuario.text.toString()).length > 1) paso = 3 }
                        }
                        else -> {
                            Texto("Antes de entrar", Modifier.aparece(), Letra.titular, Color.White, centro = true)
                            Column(Modifier.padding(top = 22.dp, bottom = 20.dp).aparece(1), Arrangement.spacedBy(16.dp)) {
                                if (f.soloLia) Punto(Ico.CHISPA, "Lía es un personaje ficticio", "La escribe una inteligencia artificial. No es una persona real.") else Punto(Ico.CHISPA, "Son personajes ficticios", "Los escribe una inteligencia artificial. Ninguno es una persona real.")
                                Punto(Ico.CANDADO, "Tu perfil vive en este teléfono", "Los chats se guardan aquí. Para responderte viajan cifrados y el servidor no los guarda.")
                                Punto(Ico.PULSO, "La fama es un juego", "Seguidores, vistas y logros son cifras simuladas.")
                            }
                            Row(Modifier.aparece(2).fillMaxWidth().pulsable(.98f, haptica = Toque.SELECCION, rol = androidx.compose.ui.semantics.Role.Checkbox) { adulto = !adulto }.clip(CircleShape).background(Color.White.copy(alpha = .13f)).padding(start = 20.dp, end = 12.dp, top = 11.dp, bottom = 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                                Texto("Tengo 18 años o más", Modifier.weight(1f), Letra.fuerte, Color.White)
                                val c = remember { Animatable(0f) }
                                LaunchedEffect(adulto) { c.animateTo(if (adulto) 1f else 0f, m.resorte(.5f, 600f)) }
                                Box(Modifier.size(30.dp).background(if (adulto) Color.White else Color.White.copy(alpha = .18f), CircleShape), Alignment.Center) { Icono(Ico.PALOMA, Modifier.graphicsLayer { scaleX = c.value; scaleY = c.value }, 19.dp, Color.Black, grosor = 2.6f) }
                            }
                        }
                    }
                }
                val listo = when (p) { 1 -> nombre.text.isNotBlank(); 2 -> limpio(usuario.text.toString()).length > 1; else -> adulto }
                BotonClaro(if (p == 3) "Entrar a FAME" else "Continuar", Modifier.fillMaxWidth().widthIn(max = 460.dp).padding(bottom = 16.dp), listo) {
                    if (p < 3) paso++ else {
                        taller.vibrar(Toque.EXITO); taller.sonar(Sonido.EXITO)
                        f.cambiar { v -> v.copy(adulto = true, perfil = v.perfil.copy(nombre = nombre.text.trim().toString(), usuario = limpio(usuario.text.toString()), foto = foto, desde = v.perfil.desde.takeIf { it > 0 } ?: System.currentTimeMillis())) }
                    }
                }
            }
        }
    }
}

private fun limpio(t: String) = Motor.doblar(t.trim()).filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '.' }.take(24)
fun sugerirUsuario(n: String) = limpio(n.replace(' ', '.')).trim('.')

@Composable
private fun CampoAcceso(e: androidx.compose.foundation.text.input.TextFieldState, pista: String, max: Int, teclas: KeyboardOptions, foco: FocusRequester? = null, alEnviar: () -> Unit) =
    Campo(e, pista, Modifier.aparece(3), maximo = max, estilo = Letra.subtitulo, fondo = Color.White.copy(alpha = .9f), tinta = Color(0xFF0B0B0C), tenue = Color(0xFF6A6A70), teclas = teclas, foco = foco, forma = androidx.compose.foundation.shape.RoundedCornerShape(30.dp), alEnviar = { alEnviar() })

@Composable
private fun BotonClaro(t: String, modifier: Modifier = Modifier, activo: Boolean = true, alTocar: () -> Unit) = Box(modifier.pulsable(activo = activo, sonido = Sonido.TOQUE, alTocar = alTocar).height(56.dp).clip(CircleShape).background(Color.White), Alignment.Center) { Texto(t, estilo = Letra.fuerte, color = Color(0xFF0B0B0C)) }

@Composable
private fun Punto(i: Ico, t: String, n: String) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Box(Modifier.size(44.dp).background(Color.White.copy(alpha = .14f), CircleShape), Alignment.Center) { Icono(i, tam = 21.dp, tinte = Color.White) }
    Column { Texto(t, estilo = Letra.fuerte, color = Color.White); Texto(n, Modifier.padding(top = 2.dp), Letra.menor, Color(0xFFC9C9CE)) }
}

@Composable
private fun Portada(alEmpezar: () -> Unit, comoFunciona: () -> Unit) = Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
    Spacer(Modifier.weight(1.1f))
    Marca(tinta = Color(0xFF0B0B0C))
    Spacer(Modifier.weight(1f))
    // la pintura cubre el fondo del texto sin importar el alto del teléfono
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, .28f to Color(0xA6050505), .6f to Color(0xF2050505))).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp, top = 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    TextoAjustado("Un mundo que", Modifier.aparece(9, 22.dp), Letra.titular, Color.White); TextoAjustado("te escribe de vuelta", Modifier.aparece(9, 22.dp), Letra.titular, Color.White)
    Texto(if (LocalFame.current.soloLia) "Lía tiene su propia vida, y tú estás en ella." else "Personajes con su propia vida, y tú en el centro de la historia.", Modifier.padding(top = 10.dp, bottom = 30.dp).widthIn(max = 320.dp).aparece(10), Letra.cuerpo, Color(0xFFC9C9CE), centro = true)
    BotonClaro("Crear mi perfil", Modifier.fillMaxWidth().widthIn(max = 460.dp).aparece(11), alTocar = alEmpezar)
    Spacer(Modifier.height(10.dp))
    Boton("Cómo funciona", Modifier.fillMaxWidth().widthIn(max = 460.dp).aparece(12), Tono.VIDRIO, alto = 56.dp, alTocar = comoFunciona)
    }
}

fun Capas.comoFunciona() = hoja("Cómo funciona FAME") { c ->
    val solo = LocalFame.current.soloLia
    CuerpoHoja("Cómo funciona FAME") {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            for ((i, t, n) in listOf(
                if (solo) Triple(Ico.CHAT, "Conversa", "Lía tiene su trabajo, su ciudad y sus horarios. Recuerda lo que le cuentas, te manda audios y puedes llamarla.") else Triple(Ico.CHAT, "Conversa", "Cada personaje tiene su trabajo, su ciudad y sus horarios. Recuerda lo que le cuentas."),
                Triple(Ico.LAPIZ, "Publica", (if (solo) "Lía te comenta." else "Los personajes te comentan.") + " Tu alcance crece con lo que publicas."),
                Triple(Ico.CHISPA, "Es ficción", "Todo lo escribe una inteligencia artificial propia de FAME. No hay personas reales del otro lado."),
                Triple(Ico.CANDADO, "Es tuyo", "Sin anuncios, sin monedas, sin pagos. Tus chats se quedan en tu teléfono y puedes borrarlos cuando quieras."),
            )) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(44.dp).background(color.hundida, CircleShape), Alignment.Center) { Icono(i, tam = 21.dp) }
                Column { Texto(t, estilo = Letra.fuerte); Texto(n, Modifier.padding(top = 2.dp), Letra.menor, color.suave) }
            }
        }
        Boton("Entendido", Modifier.fillMaxWidth().padding(top = 24.dp)) { c.cerrar() }
    }
}
