package mx.fame.app.pantallas

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Agente
import mx.fame.app.nucleo.LIA
import mx.fame.app.nucleo.Linea
import mx.fame.app.nucleo.Modo
import mx.fame.app.nucleo.Nivel
import mx.fame.app.nucleo.Nota
import mx.fame.app.nucleo.Platica

/** Con cuál de las dos estás. Va en el mismo lugar en los dos modos. */
@Composable
fun CualLia(modifier: Modifier = Modifier) { val f = LocalFame.current; Segmentos(listOf(Modo.PAREJA to "LÍA PAREJA", Modo.AGENTE to "LÍA AGENTE"), f.vida.modo, modifier) { f.usar(it) } }

/** El renglón de arriba: la marca y, a la derecha, lo de cada modo. */
@Composable
fun Encabezado(modifier: Modifier = Modifier, final: @Composable () -> Unit) = Row(modifier.statusBarsPadding().padding(start = 20.dp, end = 14.dp, top = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Marca(Modifier.weight(1f).semantics { heading() }, tam = Letra.titular.copy(fontSize = 36.sp, fontWeight = FontWeight(800)), animada = false); final()
}

private val EMPIEZA = listOf(
    Triple("Organizar mi día", Ico.RELOJ, "Ayúdame a organizar mi día. Tengo que hacer: "), Triple("Escribir un mensaje o correo", Ico.LAPIZ, "Escribe un correo formal para "),
    Triple("Explicarme un tema", Ico.AYUDA, "Explícame con un ejemplo sencillo "), Triple("Sacar una cuenta", Ico.PULSO, "Ayúdame con esta cuenta: "),
)

/** LÍA AGENTE: la pantalla de trabajo. */
@Composable
fun PantallaAgente() {
    val f = LocalFame.current; val g = f.agente; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val a = LocalAjustes.current; val m = motor; val s = rememberCoroutineScope()
    val p = g.platica; val texto = rememberTextFieldState(p.borrador); val foco = remember { FocusRequester() }; val enfoque = LocalFocusManager.current; val lista = rememberLazyListState()
    var teclado by remember { mutableStateOf(false) }; var delTelefono by remember { mutableStateOf(!a.tecladoFame) }
    val escribe = g.escribe[p.id]; val fallo = g.fallos[p.id]
    LaunchedEffect(p.id) { g.entrar(); if (texto.text.toString() != g.platica.borrador) texto.setTextAndPlaceCursorAtEnd(g.platica.borrador); lista.scrollToItem(0) }
    LaunchedEffect(Unit) { snapshotFlow { texto.text.toString() }.collectLatest { kotlinx.coroutines.delay(400); g.borrador(it) } }
    LaunchedEffect(p.lineas.size) { if (p.lineas.lastOrNull()?.mio == true || lista.firstVisibleItemIndex < 2) lista.animateScrollToItem(0) }
    BackHandler(teclado) { teclado = false; enfoque.clearFocus() }
    fun mandar() {
        val t = texto.text.toString(); if (t.isBlank()) return
        if (g.enviar(t)) { taller.sonar(Sonido.ENVIAR); taller.vibrar(Toque.MEDIO); texto.clearText() } else { taller.sonar(Sonido.ERROR); taller.vibrar(Toque.ERROR); capas.avisar(Ico.CANDADO, "Ese contenido no está permitido") }
    }
    val dictar = dictado(texto) { taller.vibrar(Toque.LIGERO) }
    val propio = teclado && !delTelefono

    Column(Modifier.fillMaxSize()) {
        AnimatedVisibility(!teclado, enter = expandVertically(m.entra(240)) + fadeIn(), exit = shrinkVertically(tween(200)) + fadeOut()) {
            Encabezado(Modifier.fillMaxWidth()) {
                BotonRedondo(Ico.RELOJ, "Pláticas anteriores") { nav.ir(Ruta.DeAgente("platicas")) }
                BotonRedondo(Ico.MAS, "Plática nueva", habilitado = p.lineas.isNotEmpty()) { g.nueva(); taller.sonar(Sonido.TOQUE) }
            }
        }
        CualLia(Modifier.then(if (teclado) Modifier.statusBarsPadding() else Modifier).padding(16.dp, 8.dp))
        Row(Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 14.dp)) {
            g.enProyecto(p.proyecto)?.let { x -> Dato(Ico.CARPETA, x.nombre, "Cambiar de proyecto", Modifier.weight(1f, false)) { nav.ir(Ruta.DeAgente("proyectos")) } }
            Dato(Ico.PULSO, g.cuaderno.nivel.dice, "Cambiar el nivel") { enfoque.clearFocus(); teclado = false; capas.menuDeNivel() }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (p.lineas.isEmpty()) Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp)) {
                Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp)) {
                    Texto("¿En qué trabajamos?", Modifier.semantics { heading() }, Letra.titulo)
                    Texto("Aquí Lía es tu asistente. No ve lo que platicas con LÍA PAREJA, ni al revés, si tú no se lo pasas.", estilo = Letra.menor, color = color.suave)
                }
                if (!teclado) Grupo { EMPIEZA.forEach { (t, i, dice) -> Renglon(t, icono = i, alTocar = { texto.setTextAndPlaceCursorAtEnd(dice); foco.requestFocus() }) } }
            }
            else LazyColumn(Modifier.fillMaxSize().desvanecer(22.dp).pointerInput(Unit) { detectTapGestures { teclado = false; enfoque.clearFocus() } }, lista, PaddingValues(horizontal = 18.dp, vertical = 14.dp), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.Bottom)) {
                if (escribe != null || p.pasos.isNotEmpty()) item("escribe") { EnVivo(p, g.avance[p.id], escribe, g.cede[p.id] == true) }
                itemsIndexed(p.lineas.asReversed(), { _, x -> x.id }) { _, x -> Renglones(x, p) { taller.vibrar(Toque.MEDIO); teclado = false; enfoque.clearFocus(); capas.menuDeLinea(x) } }
            }
        }
        val parada = escribe == null && fallo == null && p.pendiente && !p.pregunta
        p.falta?.takeIf { p.pregunta }?.let { PideDejar(it) }
        AnimatedVisibility(fallo != null || parada, enter = expandVertically(m.entra(240)) + fadeIn(), exit = shrinkVertically(tween(200)) + fadeOut()) {
            Row(Modifier.padding(14.dp, 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(color.superficie).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp).heightIn(min = 42.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icono(if (fallo != null) Ico.LUNA else Ico.CIRCULO, tam = 19.dp, tinte = color.suave); Texto(fallo?.message ?: "La detuviste", Modifier.weight(1f), Letra.menor, color.suave)
                if (fallo?.codigo == 403) Boton("Entrar", alto = 40.dp) { capas.pedirEntrada { g.seguir() } } else Boton(if (fallo != null) "Reintentar" else "Seguir", alto = 40.dp) { g.seguir() }
            }
        }
        Redactor(texto, foco, a.enterEnvia, delTelefono, false, false, if (propio) Modifier else Modifier.navigationBarsPadding().imePadding(), dictar = dictar, alMas = { enfoque.clearFocus(); teclado = false; capas.menuDeAgente(nav) }, alEnfocar = { teclado = it }, maximo = Agente.LARGO, alDetener = if (escribe != null) ({ g.detener(); taller.vibrar(Toque.MEDIO) }) else null, alEnviar = ::mandar)
        AnimatedVisibility(propio, enter = expandVertically(m.resorte(.92f, 520f), Alignment.Top) + fadeIn(tween(120)), exit = shrinkVertically(tween(200), Alignment.Top) + fadeOut(tween(160))) {
            TecladoFame(texto, emptyList(), Modifier.navigationBarsPadding(), maximo = Agente.LARGO, alSistema = { delTelefono = true; taller.vibrar(Toque.MEDIO); enfoque.clearFocus(); s.launch { kotlinx.coroutines.delay(60); foco.requestFocus() } }, alEnviar = ::mandar)
        }
    }
}

/** Un dato chico bajo el selector, que se toca para cambiarlo. */
@Composable
private fun Dato(i: Ico, t: String, que: String, modifier: Modifier = Modifier, alTocar: () -> Unit) = Row(modifier.clip(RoundedCornerShape(50)).pulsable(.97f, que = que, alTocar = alTocar).heightIn(min = 32.dp).padding(12.dp, 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Icono(i, tam = 14.dp, tinte = color.suave); Texto(t, estilo = Letra.nota, color = color.suave, lineas = 1)
}

private fun Capas.menuDeNivel() = menu("Cuánto se esfuerza") { v ->
    val f = LocalFame.current; val g = f.agente; val modelo by androidx.compose.runtime.produceState("") { value = f.estadoDelServidor()?.modelo.orEmpty() }
    Nivel.entries.forEachIndexed { i, n -> OpcionMenu(if (n == g.cuaderno.nivel) Ico.PALOMA else Ico.CIRCULO, n.dice, n.que, i) { v.cerrar(); g.nivel(n); avisar(Ico.PULSO, "Nivel ${n.dice.lowercase()}") } }
    Texto("Los tres usan el mismo modelo${if (modelo.isEmpty()) "" else ", $modelo"}. Cambia cuánto piensa, cuántos pasos da y cuánto escribe.", Modifier.padding(22.dp, 10.dp), Letra.menor, color.suave)
}

/** Lo tuyo va en burbuja; lo del agente, a todo lo ancho, para leer cómodo. */
@Composable
private fun Renglones(x: Linea, p: Platica, alMantener: () -> Unit) {
    if (x.ayuda) { TarjetaDeAyuda(); return }
    val toca = Modifier.pointerInput(x.id) { detectTapGestures(onLongPress = { alMantener() }) }.semantics { contentDescription = (if (x.mio) "Tú: " else "LÍA AGENTE: ") + x.texto }
    if (x.mio) Box(Modifier.fillMaxWidth(), Alignment.CenterEnd) { Texto(x.texto, toca.widthIn(max = 310.dp).clip(RoundedCornerShape(Radio.burbuja)).background(color.mia).padding(15.dp, 10.dp), color = color.enMia) }
    else Column(toca.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { LoQueHizo(x); if (x.texto.isNotEmpty()) { ConFormato(x.texto); LoQueDejo(x, p) }; if (x.cortada) Texto("La detuviste aquí", estilo = Letra.nota, color = color.tenue) }
}

private fun Capas.menuDeLinea(x: Linea) = menu("Mensaje") { v ->
    val f = LocalFame.current; val g = f.agente; val ctx = LocalContext.current
    OpcionMenu(Ico.COPIAR, "Copiar", turno = 0) { v.cerrar(); copiar(ctx, x.texto); avisar(Ico.COPIAR, "Mensaje copiado") }
    OpcionMenu(Ico.COMPARTIR, "Compartir", turno = 1) { v.cerrar(); ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, x.texto), "Compartir")) }
    if (!x.mio) OpcionMenu(Ico.SONIDO, "Escuchar", "Con su voz", 2) { v.cerrar(); leer(f, sinFormato(x.texto)) }
    if (x.mio) OpcionMenu(Ico.CHISPA, "Que lo tenga siempre en cuenta", "Se guarda en lo que sabe de tu trabajo", 3) { v.cerrar(); if (g.saber(x.texto)) avisar(Ico.PALOMA, "Guardado") else avisar(Ico.CANDADO, if (g.cuaderno.saber.size >= Agente.CABEN) "Ya no caben más: borra alguno" else "Eso no se puede guardar") }
}
/** Para leer en voz alta: sin asteriscos, y del código solo se dice que ahí está. */
fun sinFormato(t: String) = partes(t).joinToString("\n") { x -> when (x) { is Parte.Parrafo -> conFormato(x.t, androidx.compose.ui.graphics.Color.Unspecified).text; is Parte.Titulo -> x.t + "."; is Parte.Punto -> conFormato(x.t, androidx.compose.ui.graphics.Color.Unspecified).text; is Parte.Codigo -> "Te dejé el código escrito."; is Parte.Tabla -> "Te dejé una tabla."; Parte.Raya -> "" } }.trim()

private fun Capas.menuDeAgente(nav: Nav) = menu("LÍA AGENTE") { v ->
    val g = LocalFame.current.agente; val c = g.cuaderno; fun ir(q: String) { v.cerrar(); nav.ir(Ruta.DeAgente(q)) }
    val n = c.tareas.count { it.proyecto == c.proyecto && it.va != mx.fame.app.lia.Va.HECHA }; val a = remember { g.archivos.lista(c.proyecto).size }; val s = c.saber.size + c.decidido.size
    OpcionMenu(Ico.CARPETA, "Proyecto", g.enProyecto(c.proyecto)?.nombre ?: "General", 0) { ir("proyectos") }
    OpcionMenu(Ico.PALOMA, "Tareas", if (n == 1) "1 pendiente" else "$n pendientes", 1) { ir("tareas") }
    OpcionMenu(Ico.HOJA, "Archivos", if (a == 1) "1 archivo" else "$a archivos", 2) { ir("archivos") }
    OpcionMenu(Ico.CHISPA, "Lo que sabe de tu trabajo", if (s == 0) "Todavía nada" else if (s == 1) "1 cosa" else "$s cosas", 3) { ir("saber") }
    OpcionMenu(Ico.CANDADO, "Qué puede usar", mx.fame.app.lia.Mano.entries.size.let { t -> (t - c.apagadas.size).let { if (it == t) "Todo encendido" else "$it de $t" } }, 4) { ir("manos") }
    OpcionMenu(Ico.LAPIZ, "Cómo quieres que trabaje", if (c.como.isEmpty()) "Con lo de fábrica" else c.como.lineSequence().first(), 5) { ir("como") }
    OpcionMenu(Ico.AJUSTES, "Ajustes", turno = 6) { v.cerrar(); nav.ir(Ruta.Ajustes) }
}

@Composable
fun DeAgente(cual: String) {
    val f = LocalFame.current; val g = f.agente; val nav = LocalNav.current; val capas = LocalCapas.current; val c = g.cuaderno; val ahora = ahoraVivo()
    when (cual) {
        "tareas" -> TareasDeAgente(); "archivos" -> ArchivosDeAgente(); "proyectos" -> ProyectosDeAgente(); "manos" -> ManosDeAgente()
        "platicas" -> Column(Modifier.fillMaxSize()) {
            Barra("Pláticas de trabajo", nota = "Guardadas solo en este teléfono", final = { BotonRedondo(Ico.MAS, "Plática nueva") { g.nueva(); nav.volver() } }) { nav.volver() }
            if (c.platicas.isEmpty()) Vacio(Ico.CHAT, "Todavía no hay ninguna", "Lo que platiques con LÍA AGENTE queda aquí para seguirlo cuando quieras.")
            LazyColumn(contentPadding = PaddingValues(20.dp, 6.dp, 20.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(c.platicas, { it.id }) { x ->
                    Row(Modifier.animateItem().fillMaxWidth().pulsable(.985f, que = "Abrir ${x.titulo}") { g.abrir(x.id); nav.volver() }.clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Texto(x.titulo, estilo = Letra.fuerte, lineas = 1); Texto((if (g.escribe[x.id] != null) "Trabajando" else horaODia(x.a, ahora)) + (g.enProyecto(x.proyecto)?.let { " · ${it.nombre}" } ?: ""), Modifier.padding(top = 2.dp), Letra.nota, color.tenue) }
                        BotonRedondo(Ico.PUNTOS, "Opciones de ${x.titulo}", tam = 36.dp, fondo = color.hundida) { capas.menu("Plática") { v -> OpcionMenu(Ico.LAPIZ, "Cambiar el nombre", turno = 0) { v.cerrar(); capas.escribir("Nombre de la plática", x.titulo, 60) { g.titular(x.id, it); null } }; OpcionMenu(Ico.BASURA, "Borrar", turno = 1, peligro = true) { v.cerrar(); capas.confirmarBorrado("¿Borrar esta plática?", "Se borra de este teléfono. Lo que sabe de tu trabajo se queda.", "Sostén para borrar") { g.borrar(x.id) } } } }
                    }
                }
            }
        }
        "saber" -> Column(Modifier.fillMaxSize()) {
            val lleno = "Eso no se puede guardar"
            Barra("Lo que sabe de tu trabajo", nota = "Solo lo ve LÍA AGENTE", final = { BotonRedondo(Ico.MAS, "Agregar") { capas.escribir("Que lo tenga en cuenta", "", 300, "Por ejemplo: mi negocio se llama Trigo y abre de 8 a 6") { if (g.saber(it)) null else lleno } } }) { nav.volver() }
            LazyColumn(contentPadding = PaddingValues(20.dp, 6.dp, 20.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (c.saber.isEmpty() && c.decidido.isEmpty()) item { Vacio(Ico.CHISPA, "Todavía no sabe nada", "Agrega aquí lo que no quieras repetirle: a qué te dedicas, tus horarios, cómo se llaman tus clientes.") }
                val del = c.saber.filter { it.proyecto.isEmpty() || it.proyecto == c.proyecto }; val dec = c.decidido.filter { it.proyecto == c.proyecto }
                if (dec.isNotEmpty()) item("dec") { Grupo("Decisiones", Modifier.padding(bottom = 10.dp)) { dec.asReversed().forEach { x -> Renglon(x.texto, nota = dia(x.a, ahora)) { BotonRedondo(Ico.CERRAR, "Quitar esta decisión", tam = 36.dp, fondo = color.hundida) { g.olvidar(x) } } } } }
                items(del.asReversed(), { "${it.a}${it.texto}" }) { x ->
                    Row(Modifier.animateItem().fillMaxWidth().pulsable(.985f, que = "Corregir") { capas.escribir("Corregir", x.texto, 300) { if (g.corregir(x, it)) null else lleno } }.clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Texto(x.texto); Texto(dia(x.a, ahora) + (if (x.dePareja) " · se lo pasaste de LÍA PAREJA" else "") + if (x.proyecto.isEmpty()) "" else " · solo de este proyecto", Modifier.padding(top = 2.dp), Letra.nota, color.tenue) }
                        BotonRedondo(Ico.CERRAR, "Olvidar esto", tam = 36.dp, fondo = color.hundida) { g.olvidar(x) }
                    }
                }
                item("entre") {
                    Grupo("Entre los dos modos", Modifier.padding(top = 18.dp)) {
                        Renglon("Traer algo de LÍA PAREJA", nota = "Tú eliges qué recuerdos pasan para acá", icono = Ico.REENVIAR, alTocar = { capas.pasar("Traer de LÍA PAREJA", "Lo que elijas lo sabrá LÍA AGENTE", f.chat(LIA).recuerdos.asReversed().map { it.text }, "Todavía no tiene recuerdos tuyos.") { l -> l.count { g.saber(it, true) } } })
                        Renglon("Pasarle algo a LÍA PAREJA", nota = "Tú eliges qué cosas del trabajo sabrá", icono = Ico.RESPONDER, alTocar = { capas.pasar("Pasar a LÍA PAREJA", "Lo que elijas quedará en sus recuerdos", c.saber.asReversed().map { it.texto }, "Todavía no hay nada que pasar.") { l -> l.count { f.anotarRecuerdo(LIA, it) } } })
                    }
                }
            }
        }
        else -> if (cual.startsWith("archivo:")) UnArchivo(cual.removePrefix("archivo:")) else Hoja("Cómo quieres que trabaje", "Solo para LÍA AGENTE") {
            val t = rememberTextFieldState(c.como); val dicho = t.text.toString().trim()
            Campo(t, "Por ejemplo: háblame de usted y dame primero la respuesta corta", lineas = 10, maximo = 1_000)
            Boton(if (dicho == c.como) "Guardado" else "Guardar", Modifier.fillMaxWidth(), activo = dicho != c.como) { if (g.como(dicho)) capas.avisar(Ico.PALOMA, "Listo") else capas.avisar(Ico.CANDADO, "Eso no se puede guardar") }
            Grupo("Lo que no cambia") { for ((i, x) in listOf(Ico.PALOMA to "Si no sabe algo, lo dice. No inventa.", Ico.OJO to "No dice que hizo algo que no hizo.", Ico.CANDADO to "No mezcla el trabajo con LÍA PAREJA.")) Renglon(x, icono = i) }
        }
    }
}

/** Un solo campo. [alGuardar] devuelve qué salió mal, o null si quedó. */
fun Capas.escribir(titulo: String, antes: String, maximo: Int, pista: String = "Escribe aquí", alGuardar: (String) -> String?) = hoja(titulo) { v ->
    val t = rememberTextFieldState(antes); var error by remember { mutableStateOf<String?>(null) }
    CuerpoHoja(titulo) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Campo(t, pista, lineas = if (maximo > 100) 6 else 1, maximo = maximo); error?.let { Texto(it, estilo = Letra.menor, color = Senal.rojo) }
        Boton("Guardar", Modifier.fillMaxWidth(), activo = t.text.isNotBlank()) { error = alGuardar(t.text.toString()); if (error == null) v.cerrar() }
    } }
}

/** Nada pasa de un modo al otro si no se marca aquí, cosa por cosa. */
private fun Capas.pasar(titulo: String, nota: String, cosas: List<String>, vacio: String, hacer: (List<String>) -> Int) = hoja(titulo, alta = true) { v ->
    var van by remember { mutableStateOf(emptySet<Int>()) }
    CuerpoHoja(titulo, nota) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (cosas.isEmpty()) { Texto(vacio, color = color.suave); return@Column }
        Boton(if (van.isEmpty()) "Elige qué pasar" else if (van.size == 1) "Pasar 1" else "Pasar ${van.size}", Modifier.fillMaxWidth(), activo = van.isNotEmpty()) { val n = hacer(van.sorted().map { cosas[it] }); v.cerrar(); avisar(Ico.PALOMA, if (n == van.size) "Listo" else "Pasaron $n de ${van.size}") }
        Grupo { cosas.take(100).forEachIndexed { i, x -> RenglonInterruptor(x, i in van) { si -> van = if (si) van + i else van - i } } }
    } }
}
