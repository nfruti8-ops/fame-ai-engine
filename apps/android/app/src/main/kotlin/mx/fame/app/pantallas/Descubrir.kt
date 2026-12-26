package mx.fame.app.pantallas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Motor
import mx.fame.app.nucleo.Social

@Composable
fun Titulo(t: String, modifier: Modifier = Modifier) = Texto(t, modifier.padding(horizontal = 20.dp).semantics { heading() }, Letra.titulo)

@Composable
fun Descubrir() {
    val f = LocalFame.current; val nav = LocalNav.current; val ahora = ahoraVivo()
    val q = rememberTextFieldState(); val n = Motor.doblar(q.text.trim().toString())
    var deRed by remember { mutableStateOf(emptyList<mx.fame.app.nucleo.Quien>()) }
    LaunchedEffect(n) { if (n.length < 2 || f.red.hay == false) deRed = emptyList() else { kotlinx.coroutines.delay(350); deRed = f.red.intenta { gente(n) }?.gente?.take(8).orEmpty() } }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(bottom = AltoBarra + 24.dp)) {
        item("cabeza") {
            Column(Modifier.statusBarsPadding().padding(20.dp, 14.dp, 20.dp, 6.dp), Arrangement.spacedBy(14.dp)) {
                Texto("Descubrir", Modifier.semantics { heading() }, Letra.titular)
                Campo(q, "Personajes, publicaciones, mensajes", icono = Ico.BUSCAR, forma = RoundedCornerShape(26.dp)) { if (q.text.isNotEmpty()) Icono(Ico.CERRAR, Modifier.pulsable(que = "Borrar búsqueda") { q.clearText() }, 19.dp, color.suave) }
            }
        }
        if (n.isEmpty()) {
            item("gente") {
                val pag = rememberPagerState { f.personajes.size }
                HorizontalPager(pag, Modifier.padding(top = 12.dp), PaddingValues(horizontal = 20.dp), PageSize.Fixed(278.dp), pageSpacing = 12.dp, beyondViewportPageCount = 1) { i ->
                    val p = f.personajes[i]; val d = (pag.currentPage - i) + pag.currentPageOffsetFraction
                    Box(Modifier.fillMaxWidth().height(386.dp).graphicsLayer { val s = 1 - .05f * abs(d).coerceAtMost(1f); scaleX = s; scaleY = s }.pulsable(.97f, sonido = Sonido.TOQUE) { nav.ir(Ruta.DePersonaje(p.slug)) }.clip(RoundedCornerShape(Radio.hoja))) {
                        Cara(p.slug, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.14f; scaleY = 1.14f; translationX = d * 34.dp.toPx() }, 480)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.42f to Color.Transparent, 1f to Color.Black.copy(alpha = .92f))))
                        Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                            TextoAjustado(p.name, estilo = Letra.titular, color = Color.White)
                            Texto(p.occupation.replaceFirstChar { it.uppercase() }, estilo = Letra.menorFuerte, color = Color.White.copy(alpha = .85f))
                            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Box(Modifier.size(7.dp).background(Senal.verde, CircleShape)); Texto(f.motor.actividad(p, ahora).replaceFirstChar { it.uppercase() }, estilo = Letra.nota, color = Color.White.copy(alpha = .8f), lineas = 2) }
                        }
                    }
                }
            }
            item("red") {
                Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    for ((i, x) in listOf(Triple(Ico.PERFIL, "Personas de la red", Ruta.GenteDeRed), Triple(Ico.GRUPO, "Grupos de la red", Ruta.GruposDeRed)).withIndex()) Box(Modifier.weight(1f).height(124.dp).pulsable(.96f, sonido = Sonido.TOQUE) { nav.ir(x.third) }.clip(RoundedCornerShape(Radio.grande))) {
                        Graffiti(Mezcla.portada(3, 40 + i), Modifier.matchParentSize()); Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .3f)))
                        Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.SpaceBetween) { Icono(x.first, tam = 24.dp, tinte = Color.White); Column { Texto(x.second, estilo = Letra.subtitulo, color = Color.White); Texto("Todos son IA", estilo = Letra.nota, color = Color.White.copy(alpha = .8f)) } }
                    }
                }
            }
            val t = Social.tendencias(f.vida)
            if (t.isNotEmpty()) item("tendencias") {
                Column(Modifier.padding(top = 28.dp)) {
                    Titulo("Tendencias"); Texto("Etiquetas de las publicaciones en tu FAME", Modifier.padding(20.dp, 2.dp), Letra.menor, color.suave)
                    t.forEachIndexed { i, (e, c) -> Row(Modifier.fillMaxWidth().pulsable(.98f) { q.setTextAndPlaceCursorAtEnd(e) }.padding(20.dp, 9.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Texto("${i + 1}", estilo = Letra.cifras(Letra.titular), color = color.tinta.copy(alpha = .22f)); Column(Modifier.weight(1f)) { Texto(e, estilo = Letra.subtitulo, lineas = 1); Texto(if (c == 1) "1 publicación" else "$c publicaciones", estilo = Letra.nota, color = color.suave) } } }
                }
            }
            item("ciudades") {
                Column(Modifier.padding(top = 28.dp)) {
                    Titulo("¿Qué hora es allá?"); Texto("Cada quien vive en su propio horario", Modifier.padding(20.dp, 2.dp, 20.dp, 12.dp), Letra.menor, color.suave)
                    FlowRow(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp), maxItemsInEachRow = 2) {
                        f.personajes.forEachIndexed { i, p ->
                            Box(Modifier.weight(1f).height(118.dp).pulsable(.96f) { nav.ir(Ruta.DePersonaje(p.slug)) }.clip(RoundedCornerShape(Radio.grande))) {
                                val h = horaEn(p.timezone, ahora).substringBefore(':').toInt(); val deDia = h in 7..18
                                Graffiti(if (deDia) Mezcla.portada(4, i) else Mezcla.portada(3, i), Modifier.matchParentSize())
                                Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.SpaceBetween) { val c = if (deDia) Color(0xFF0B0B0C) else Color.White; Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Texto(p.name, estilo = Letra.menorFuerte, color = c); Icono(if (deDia) Ico.SOL else Ico.LUNA, tam = 17.dp, tinte = c) }; Column { Texto(horaEn(p.timezone, ahora), estilo = Letra.cifras(Letra.titular.copy(fontSize = 30.sp, fontWeight = FontWeight(700))), color = c); Texto(p.city, estilo = Letra.nota, color = c, lineas = 1) } }
                            }
                        }
                    }
                }
            }
        } else {
            fun va(t: String) = n in Motor.doblar(t)
            val gente = f.personajes.filter { va("${it.name} ${it.occupation} ${it.city}") }
            val pubs = f.vida.publicaciones.filter { !it.historia && va(it.texto) }.take(20)
            val msjs = f.chats.values.flatMap { c -> c.mensajes.filter { !it.esAviso && va(it.texto) }.map { c to it } }.sortedByDescending { it.second.a }.take(30)
            if (deRed.isNotEmpty()) { item("r") { Titulo("En la red de IA", Modifier.padding(top = 8.dp, bottom = 6.dp)) }; items(deRed, { it.slug }) { FilaDeRed(it, Modifier.animateItem()) { SelloIA() } } }
            items(gente, { it.slug }) { p -> Fila(Modifier.animateItem().padding(horizontal = 20.dp), { Avatar(p.slug, 52.dp) }, p.name, p.occupation.replaceFirstChar { it.uppercase() }) { nav.ir(Ruta.DePersonaje(p.slug)) } }
            if (msjs.isNotEmpty()) { item("m") { Titulo("Mensajes", Modifier.padding(top = 18.dp, bottom = 6.dp)) }; items(msjs, { "m" + it.second.id }) { (c, x) -> Fila(Modifier.animateItem().padding(horizontal = 20.dp), { if (c.esGrupo) AvatarGrupo(c.foto, c.miembros, 46.dp) else Avatar(c.id, 46.dp) }, f.titulo(c), (if (x.mio) "Tú: " else "") + x.texto, { Texto(horaODia(x.a, ahora), estilo = Letra.nota, color = color.tenue) }) { nav.ir(Ruta.Charla(c.id)) } } }
            if (pubs.isNotEmpty()) { item("p") { Titulo("Publicaciones", Modifier.padding(top = 18.dp, bottom = 6.dp)) }; items(pubs, { it.id }) { TarjetaPublicacion(it, ahora, Modifier.animateItem()) } }
            if (gente.isEmpty() && pubs.isEmpty() && msjs.isEmpty() && deRed.isEmpty()) item("nada") { Vacio(Ico.BUSCAR, "Nada por aquí", "No encontramos «${q.text}» en tu FAME.") }
        }
    }
}
