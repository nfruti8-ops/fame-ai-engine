package mx.fame.app.pantallas

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Fame

/** «hoy a las 18:30», «mañana a las 9:00», «el lunes 29 a las 9:00». */
fun cuando(t: Long, ahora: Long): String {
    val m = Calendar.getInstance().apply { timeInMillis = ahora; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
    val d = when { mismoDia(t, ahora) -> "hoy"; mismoDia(t, m) -> "mañana"; else -> SimpleDateFormat("'el' EEEE d 'de' MMMM", ES).format(Date(t)) }
    return "$d a las ${hora(t)}"
}

/** Medianoche de hoy más `dias`, a esa hora y minuto, en el horario del teléfono. */
fun momento(ahora: Long, dias: Int, h: Int, m: Int): Long = Calendar.getInstance().apply { timeInMillis = ahora; add(Calendar.DAY_OF_YEAR, dias); set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

/** Subes la foto o el video, eliges la hora y se publica solo en el perfil del personaje. */
@Composable
fun Programar(slug: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val ahora = ahoraVivo(); val quien = f.nombre(slug)
    val texto = rememberTextFieldState(); val fotos = remember { mutableStateListOf<String>() }
    // propone la siguiente media hora con margen
    val inicio = remember { Calendar.getInstance().apply { add(Calendar.MINUTE, 40); set(Calendar.MINUTE, get(Calendar.MINUTE) / 30 * 30) } }
    var dias by rememberSaveable { mutableIntStateOf(if (mismoDia(inicio.timeInMillis, System.currentTimeMillis())) 0 else 1) }
    var h by rememberSaveable { mutableIntStateOf(inicio[Calendar.HOUR_OF_DAY]) }; var m by rememberSaveable { mutableIntStateOf(inicio[Calendar.MINUTE]) }
    val t = momento(ahora, dias, h, m); val tarde = t <= ahora
    val elegir = elegirFotos(6, videos = true) { n -> fotos.addAll(n.take(6 - fotos.size)) }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        Barra("Programar", nota = "En el perfil de $quien", final = {
            Boton("Listo", alto = 44.dp, activo = !tarde && fotos.isNotEmpty(), sonido = null) {
                when (f.programar(slug, texto.text.toString(), fotos.toList(), t)) {
                    is Fame.Publicado.Si -> { taller.sonar(Sonido.PUBLICAR); taller.vibrar(Toque.EXITO); nav.volver(); capas.avisar(Ico.RELOJ, "Listo: sale ${cuando(t, System.currentTimeMillis())}") }
                    Fame.Publicado.No -> { taller.sonar(Sonido.ERROR); taller.vibrar(Toque.ERROR); capas.avisar(Ico.CERRAR, "Ese contenido no está permitido en FAME") }
                    Fame.Publicado.Ayuda -> capas.ayuda()
                }
            }
        }) { nav.volver() }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 10.dp), Arrangement.spacedBy(22.dp)) {
            LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(fotos, { it }) { n -> Box(Modifier.animateItem().size(150.dp, 190.dp).clip(RoundedCornerShape(Radio.medio))) { Foto(n, Modifier.fillMaxSize(), 400); BotonRedondo(Ico.CERRAR, "Quitar", Modifier.align(Alignment.TopEnd).padding(7.dp), 32.dp, Color.Black.copy(alpha = .55f), Color.White) { fotos.remove(n) } } }
                if (fotos.size < 6) item("mas") { Column(Modifier.size(150.dp, 190.dp).pulsable(.96f, que = "Elegir foto o video") { if (fotos.isEmpty()) capas.conPermiso(elegir) else elegir() }.clip(RoundedCornerShape(Radio.medio)).background(color.superficie), Arrangement.Center, Alignment.CenterHorizontally) { Icono(Ico.FOTO, tam = 30.dp); Texto(if (fotos.isEmpty()) "Foto o video" else "Agregar otra", Modifier.padding(top = 8.dp), Letra.menorFuerte) } }
            }
            Campo(texto, "Texto de la publicación (opcional)", Modifier.padding(horizontal = 20.dp), lineas = 5, maximo = 500, teclas = KeyboardOptions(KeyboardCapitalization.Sentences))
            Column {
                Texto("Qué día", Modifier.padding(start = 26.dp, bottom = 8.dp), Letra.menorFuerte, color.suave)
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items((0..30).toList()) { d -> Ficha(when (d) { 0 -> "Hoy"; 1 -> "Mañana"; else -> SimpleDateFormat("EEE d", ES).format(Date(momento(ahora, d, 12, 0))).replace(".", "").replaceFirstChar { it.uppercase() } }, dias == d) { dias = d } } }
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Texto("A qué hora", Modifier.padding(start = 6.dp, bottom = 8.dp), Letra.menorFuerte, color.suave)
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.grande)).background(color.superficie), Alignment.Center) {
                    Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(ALTO.dp).background(color.hundida, RoundedCornerShape(16.dp)))
                    Row(verticalAlignment = Alignment.CenterVertically) { Rueda("Hora", (0..23).toList(), h) { h = it }; Texto(":", estilo = Letra.titulo); Rueda("Minutos", (0..59).toList(), m) { m = it } }
                }
                Texto(if (tarde) "Esa hora ya pasó. Elige una más tarde." else "Sale ${cuando(t, ahora)}, hora de tu teléfono.", Modifier.padding(6.dp, 12.dp), Letra.menor, if (tarde) Senal.rojo else color.suave)
            }
        }
    }
}

private const val ALTO = 48

/** Rueda que se detiene en cada número. */
@Composable
private fun Rueda(que: String, valores: List<Int>, valor: Int, alCambiar: (Int) -> Unit) {
    val lista = rememberLazyListState(valores.indexOf(valor)); val taller = LocalTaller.current; val s = rememberCoroutineScope()
    val centro by remember { derivedStateOf { (lista.firstVisibleItemIndex + if (lista.firstVisibleItemScrollOffset > (lista.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1) / 2) 1 else 0).coerceIn(valores.indices) } }
    LaunchedEffect(Unit) { snapshotFlow { centro }.drop(1).collect { taller.vibrar(Toque.SELECCION); alCambiar(valores[it]) } }
    LazyColumn(
        Modifier.width(92.dp).height((ALTO * 3).dp).desvanecer(34.dp).clearAndSetSemantics { contentDescription = que; stateDescription = "${valores[centro]}"; progressBarRangeInfo = ProgressBarRangeInfo(centro.toFloat(), 0f..valores.lastIndex.toFloat(), valores.size - 2); setProgress { p -> s.launch { lista.scrollToItem(p.toInt().coerceIn(valores.indices)) }; true } },
        lista, PaddingValues(vertical = ALTO.dp), flingBehavior = rememberSnapFlingBehavior(lista),
    ) { items(valores) { v -> Box(Modifier.fillMaxWidth().height(ALTO.dp).pulsable(.95f, haptica = null) { s.launch { lista.animateScrollToItem(valores.indexOf(v)) } }, Alignment.Center) { Texto("%02d".format(v), estilo = Letra.cifras(Letra.titulo), color = if (valores[centro] == v) color.tinta else color.tenue) } } }
}

/** En el perfil: el botón para programar y lo que está por salir. */
@Composable
fun Programadas(slug: String, ahora: Long) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val l = f.programadas(slug)
    Column(Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), Arrangement.spacedBy(12.dp)) {
        Boton("Programar foto o video", Modifier.fillMaxWidth(), Tono.SUAVE, Ico.RELOJ, alto = 50.dp) { nav.ir(Ruta.Programar(slug)) }
        if (l.isNotEmpty()) Grupo("Por salir") {
            l.forEach { p ->
                Row(Modifier.fillMaxWidth().pulsable(.985f, que = "Opciones de la publicación programada") {
                    capas.menu("Publicación programada") { c ->
                        if (p.fotos.isNotEmpty()) OpcionMenu(Ico.OJO, "Ver", turno = 0) { c.cerrar(); nav.ir(Ruta.Visor(p.fotos, 0, p.id)) }
                        OpcionMenu(Ico.ENVIAR, "Publicar ahora", turno = 1) { c.cerrar(); f.adelantar(p.id) }
                        OpcionMenu(Ico.BASURA, "Quitar", "Ya no se publicará", 2, true) { c.cerrar(); f.desprogramar(p.id) }
                    }
                }.background(color.superficie).padding(12.dp, 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Box { if (p.fotos.isEmpty()) Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(color.hundida), Alignment.Center) { Icono(Ico.LAPIZ, tam = 22.dp, tinte = color.suave) } else Foto(p.fotos[0], Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)), 200); if (p.fotos.size > 1) Box(Modifier.align(Alignment.BottomEnd).padding(3.dp).background(Color.Black.copy(alpha = .6f), CircleShape).padding(6.dp, 1.dp)) { Texto("${p.fotos.size}", estilo = Letra.micro, color = Color.White) } }
                    Column(Modifier.weight(1f)) { Texto(cuando(p.a, ahora).replaceFirstChar { it.uppercase() }, estilo = Letra.fuerte); if (p.texto.isNotEmpty()) Texto(p.texto, estilo = Letra.menor, color = color.suave, lineas = 1) }
                    Icono(Ico.PUNTOS, tam = 20.dp, tinte = color.tenue)
                }
            }
        }
    }
}
