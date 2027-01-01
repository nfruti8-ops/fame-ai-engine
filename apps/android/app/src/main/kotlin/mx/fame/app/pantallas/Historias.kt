package mx.fame.app.pantallas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Fame.Companion.esVideo
import mx.fame.app.nucleo.Publicacion
import mx.fame.app.nucleo.YO

/** Cada historia empieza con lo que el personaje está haciendo según su propio horario; luego, lo que publicó en 24 horas. */
@Composable
fun Historias(inicial: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val m = motor
    val gente = remember { (if (f.historias(YO).isNotEmpty()) listOf(YO) else emptyList()) + f.personajes.map { it.slug } }
    var quien by remember { mutableIntStateOf(gente.indexOf(inicial).coerceAtLeast(0)) }
    val de = gente[quien]
    val partes: List<Publicacion?> = remember(de, f.vida.publicaciones.size) { (if (de == YO) emptyList() else listOf<Publicacion?>(null)) + f.historias(de).sortedBy { it.a } }
    if (partes.isEmpty()) { LaunchedEffect(Unit) { nav.volver() }; return }
    var parte by remember(de) { mutableIntStateOf(0) }
    val p = remember(de, parte) { Animatable(0f) }
    var pausa by remember { mutableStateOf(false) }; var escribe by remember { mutableStateOf(false) }
    val baja = remember { Animatable(0f) }; val s = rememberCoroutineScope()
    fun avanzar(d: Int) { val n = parte + d; when { n in partes.indices -> parte = n; d > 0 && quien < gente.lastIndex -> quien++; d < 0 && quien > 0 -> quien--; d > 0 -> nav.volver() } }
    LaunchedEffect(de) { f.cambiar { it.copy(vistas = it.vistas + ("h:$de" to System.currentTimeMillis())) } }
    LaunchedEffect(de, parte, pausa, escribe, capas.abiertas) { if (!pausa && !escribe && !capas.abiertas) { p.animateTo(1f, tween(((1 - p.value) * 5_500).toInt(), easing = LinearEasing)); avanzar(1) } }
    val x = partes[parte.coerceIn(partes.indices)]
    Box(Modifier.fillMaxSize().background(Color.Black).graphicsLayer { val k = (baja.value / size.height).coerceIn(0f, 1f); translationY = baja.value; val e = 1 - k * .3f; scaleX = e; scaleY = e; shape = RoundedCornerShape(34.dp * (k * 6).coerceAtMost(1f)); clip = true }) {
        Box(
            Modifier.fillMaxSize().semantics { contentDescription = "Historia de ${f.nombre(de)}"; onClick("Siguiente") { avanzar(1); true } }
                .pointerInput(de, partes.size) { detectTapGestures(onPress = { pausa = true; tryAwaitRelease(); pausa = false }, onLongPress = {}, onTap = { taller.vibrar(Toque.LIGERO); avanzar(if (it.x < size.width * .3f) -1 else 1) }) }
                .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (baja.value > size.height * .17f) nav.volver() else s.launch { baja.animateTo(0f, spring(.75f, 400f)) } }) { _, d -> s.launch { baja.snapTo((baja.value + d).coerceAtLeast(0f)) } } },
        ) {
            if (x != null && x.fotos.firstOrNull()?.esVideo == true) Video(x.fotos[0], !pausa && !capas.abiertas, Modifier.fillMaxSize(), tactil = false)
            else if (x != null && x.fotos.isNotEmpty()) Foto(x.fotos[0], Modifier.fillMaxSize(), 1080)
            else if (x == null) { Cara(de, Modifier.fillMaxSize().graphicsLayer { val e = 1.05f + p.value * .07f; scaleX = e; scaleY = e }, 720); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .3f), .45f to Color.Transparent, 1f to Color.Black))) }
            else { val h = x.id.hashCode() and 0xFF; Graffiti(Mezcla.portada(listOf(0, 1, 5, 3)[h % 4], h, Acentos.getOrElse(if (de == YO) 0 else f.apariencia(de).acento) { Color.Unspecified }), Modifier.fillMaxSize(), deriva = true); Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .3f))) }
        }
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .5f), Color.Transparent))).statusBarsPadding().padding(14.dp, 10.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { partes.indices.forEach { i -> Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = .32f))) { Box(Modifier.fillMaxHeight().fillMaxWidth().graphicsLayer { transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, .5f); scaleX = if (i < parte) 1f else if (i == parte) p.value else 0f }.background(Color.White)) } } }
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                Row(Modifier.weight(1f).pulsable(.97f) { if (de == YO) nav.aTab(4) else nav.ir(Ruta.DePersonaje(de)) }, Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                    Avatar(de, 40.dp, compartido = Modifier.viaja("h-$de"))
                    Column { Texto(f.nombre(de), estilo = Letra.fuerte, color = Color.White); Texto(if (x == null) "Ahora en ${f.motor.personaje(de).city}" else hace(x.a, System.currentTimeMillis()), estilo = Letra.nota, color = Color.White.copy(alpha = .75f)) }
                }
                if (de == YO && x != null) BotonRedondo(Ico.BASURA, "Eliminar historia", tam = 42.dp, fondo = Color.White.copy(alpha = .16f), tinte = Color.White) { capas.confirmarBorrado("¿Eliminar esta historia?", "No se puede recuperar.", "Sostén para eliminar") { f.publicacion(x.id) { null } } }
                BotonRedondo(Ico.CERRAR, "Cerrar", tam = 42.dp, fondo = Color.White.copy(alpha = .16f), tinte = Color.White) { nav.volver() }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding().padding(18.dp), Arrangement.spacedBy(20.dp)) {
            if (x == null) Column(Modifier.aparece(clave = de)) { val pj = f.motor.personaje(de); Texto(horaEn(pj.timezone, System.currentTimeMillis()), estilo = Letra.cifras(Letra.marca), color = Color.White); Texto(f.motor.actividad(pj, System.currentTimeMillis()).replaceFirstChar { it.uppercase() }, estilo = Letra.titulo, color = Color.White) }
            else if (x.texto.isNotEmpty()) Texto(conEtiquetas(x.texto), Modifier.aparece(clave = x.id).padding(bottom = if (x.fotos.isEmpty()) 90.dp else 0.dp), if (x.texto.length < 120) Letra.titular else Letra.titulo, Color.White)
            if (de != YO) {
                val t = rememberTextFieldState()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Campo(t, "Responder a ${f.nombre(de)}", Modifier.weight(1f).onFocusChanged { escribe = it.hasFocus }, lineas = 3, maximo = 400, fondo = Color.White.copy(alpha = .17f), tinta = Color.White, tenue = Color.White.copy(alpha = .72f), teclas = KeyboardOptions(KeyboardCapitalization.Sentences), forma = RoundedCornerShape(26.dp))
                    if (t.text.isNotBlank()) BotonRedondo(Ico.ENVIAR, "Enviar", tam = 50.dp, fondo = Color.White, tinte = Color.Black) {
                        val que = if (x == null) "Vi en tu historia que andas en: ${f.motor.actividad(f.motor.personaje(de), System.currentTimeMillis())}. " else "Vi tu historia, «${x.texto.take(120)}». "
                        taller.sonar(Sonido.ENVIAR); f.enviar(de, que + t.text); nav.cambiarPor(Ruta.Charla(de))
                    }
                }
            }
        }
    }
}
