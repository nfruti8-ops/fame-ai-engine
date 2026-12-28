package mx.fame.app.pantallas

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mx.fame.app.diseno.*
import mx.fame.app.lia.Archivos
import mx.fame.app.lia.Mano
import mx.fame.app.lia.Manos
import mx.fame.app.lia.Paso
import mx.fame.app.lia.Tarea
import mx.fame.app.lia.Va
import mx.fame.app.nucleo.Agente
import mx.fame.app.nucleo.Avance
import mx.fame.app.nucleo.Linea
import mx.fame.app.nucleo.Platica

// ------------------------------------------------ cómo se cuenta cada paso
private fun c(t: String) = "«${t.trim().let { if (it.length > 60) it.take(58).trimEnd() + "…" else it }}»"
private fun deDonde(p: Paso) = p.salio.split("\n\n").mapNotNull { Regex("^\\[\\d+] .*\\(([^,()]+)[^()]*\\)").find(it.lineSequence().first())?.groupValues?.get(1) }.distinct().let { l -> if (l.size > 1) l.dropLast(1).joinToString(", ") + " y " + l.last() else l.firstOrNull() }

/** Lo que pensó. Si no le cupo, termina en una palabra completa. */
fun frase(t: String) = t.trim().let { if (it.length < 105 || it.last() in ".!?…»)\"") it else it.substringBeforeLast(' ').trimEnd(',', ';', ':') + "…" }

/** Lo que ya hizo, dicho como lo diría una persona. */
fun dice(p: Paso): String = when (p.usa) {
    "buscar" -> "Buscó ${c(p.dato("consulta"))}"; "leer_pagina" -> "Leyó ${deDonde(p) ?: "una página"}"; "cambio" -> p.salio.substringAfter("] ").substringBefore(", al")
    "calcular" -> p.salio.lines().size.let { n -> if (n > 1) "Hizo $n cuentas" else p.salio.ifEmpty { p.dato("cuenta") } }; "plan" -> "Hizo un plan"; "tareas" -> "Revisó tus tareas"; "tarea_nueva" -> "Apuntó ${c(p.dato("titulo"))}"
    "tarea_cambia" -> if (p.dato("estado") == "borrar") "Borró la tarea ${p.dato("numero")}" else p.salio.substringBefore(" Con esa").trimEnd('.')
    "recordatorio" -> "Puso un recordatorio: ${p.dato("que")}"; "recordar" -> "Guardó en su memoria ${c(p.dato("dato"))}"; "decidir" -> "Guardó la decisión ${c(p.dato("decision"))}"; "buscar_memoria" -> "Buscó en su memoria ${c(p.dato("que"))}"
    "archivos" -> "Revisó los archivos"; "leer_archivo" -> "Leyó ${p.dato("nombre")}"; "guardar_archivo" -> "Escribió ${p.dato("nombre")}"; "agregar_archivo" -> "Agregó a ${p.dato("nombre")}"; "cambiar_archivo" -> "Cambió ${p.dato("nombre")}"; "borrar_archivo" -> "Borró ${p.dato("nombre")}"
    "correr_js" -> "Probó ${p.dato("nombre")}"; else -> p.usa.replace('_', ' ')
}
/** Lo que está haciendo ahora. */
fun haciendo(p: Paso): String = when (p.usa) {
    "buscar" -> "Buscando ${c(p.dato("consulta"))}"; "leer_pagina" -> if (Regex("[\\[\\s]*\\d+\\D+\\d+[\\]\\s]*").matches(p.dato("cual"))) "Leyendo varias páginas" else "Leyendo la página"; "cambio" -> "Viendo a cuánto está ${p.dato("de").uppercase()}"; "calcular" -> if (';' in p.dato("cuenta")) "Haciendo las cuentas" else "Haciendo la cuenta"; "plan" -> "Haciendo un plan"; "tareas", "tarea_nueva", "tarea_cambia" -> "Con tus tareas"
    "recordatorio" -> "Poniendo el recordatorio"; "recordar", "decidir" -> "Guardándolo en su memoria"; "buscar_memoria" -> "Buscando en su memoria"; "archivos" -> "Revisando los archivos"; "leer_archivo" -> "Leyendo ${p.dato("nombre")}"; "guardar_archivo", "agregar_archivo" -> "Escribiendo ${p.dato("nombre")}"
    "cambiar_archivo" -> "Cambiando ${p.dato("nombre")}"; "borrar_archivo" -> "Borrando ${p.dato("nombre")}"; "correr_js" -> "Probando ${p.dato("nombre")}"; else -> "Trabajando"
}
/** Para «Quiere…», «No pudo…» y «No la dejaste…». */
fun quiere(p: Paso): String = when (p.usa) {
    "buscar" -> "buscar ${c(p.dato("consulta"))}"; "leer_pagina" -> "leer una página"; "cambio" -> "ver a cuánto está ${p.dato("de").uppercase()}"; "calcular" -> "hacer la cuenta ${c(p.dato("cuenta"))}"; "plan" -> "hacer un plan"; "tareas" -> "ver tus tareas"; "tarea_nueva" -> "apuntar ${c(p.dato("titulo"))}"
    "tarea_cambia" -> if (p.dato("estado") == "borrar") "borrar la tarea ${p.dato("numero")}" else "cambiar la tarea ${p.dato("numero")}"; "recordatorio" -> "poner el recordatorio ${c(p.dato("que"))}"; "recordar" -> "guardar ${c(p.dato("dato"))}"; "decidir" -> "guardar la decisión ${c(p.dato("decision"))}"
    "buscar_memoria" -> "encontrar ${c(p.dato("que"))} en su memoria"; "archivos" -> "ver los archivos"; "leer_archivo" -> "leer ${c(p.dato("nombre"))}"; "guardar_archivo", "agregar_archivo" -> "escribir ${c(p.dato("nombre"))}"; "cambiar_archivo" -> "cambiar ${c(p.dato("nombre"))}"; "borrar_archivo" -> "borrar el archivo ${c(p.dato("nombre"))}"
    "correr_js" -> "probar ${c(p.dato("nombre"))}"; else -> "usar ${p.usa.replace('_', ' ')}"
}
/** Lo que hizo; o lo que no se pudo; o lo que no permitiste. */
fun paso(p: Paso) = if (!p.mal) dice(p) else if (p.salio == Agente.DIJO_NO) "No la dejaste ${quiere(p)}" else "No pudo ${quiere(p)}"
private fun icono(p: Paso) = when (p.usa) {
    "buscar", "buscar_memoria" -> Ico.BUSCAR; "leer_pagina" -> Ico.GLOBO; "cambio", "calcular" -> Ico.PULSO; "plan", "tareas", "tarea_nueva", "tarea_cambia" -> Ico.PALOMA; "recordatorio" -> Ico.CAMPANA; "recordar", "decidir" -> Ico.CHISPA; "borrar_archivo" -> Ico.BASURA; "correr_js" -> Ico.PLAY; else -> Ico.HOJA
}
private fun tiempo(ms: Long): String { val s = (ms / 1000).coerceAtLeast(1); return if (s < 60) "$s s" else "${s / 60} min${if (s % 60 > 0) " ${s % 60} s" else ""}" }

@Composable
private fun RenglonDePaso(p: Paso) {
    val capas = LocalCapas.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pulsable(.985f, que = "Ver qué salió") { capas.detalle(p) }.padding(vertical = 5.dp), Arrangement.spacedBy(10.dp), Alignment.Top) {
        Icono(if (p.mal) Ico.CERRAR else icono(p), Modifier.padding(top = 1.dp), 17.dp, if (p.mal) color.tenue else color.suave)
        Texto(paso(p), Modifier.weight(1f), Letra.menor, if (p.mal) color.tenue else color.suave, 2)
    }
}
private fun Capas.detalle(p: Paso) = hoja(paso(p), alta = true) { _ ->
    CuerpoHoja(paso(p), frase(p.piensa).ifEmpty { null }) {
        val lineas = if (p.usa == "plan") p.lista("pasos").mapIndexed { i, x -> "${i + 1}. $x" }.joinToString("\n") else (if (p.cuerpo.isEmpty()) "" else p.cuerpo.take(4_000) + "\n\n") + p.salio
        androidx.compose.foundation.text.selection.SelectionContainer { Texto(lineas, estilo = Letra.menor, color = color.suave) }
        Texto("${hora(p.a)}${if (p.tardo > 900) " · tardó ${tiempo(p.tardo)}" else ""}", Modifier.padding(top = 14.dp), Letra.nota, color.tenue)
    }
}

/** El plan con lo que ya va hecho. */
@Composable
private fun PlanALaVista(l: List<String>, va: Int, listo: Boolean) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(16.dp, 13.dp), Arrangement.spacedBy(9.dp)) {
    l.forEachIndexed { i, x ->
        val hecho = listo || i + 1 < va; val ahora = !listo && i + 1 == va.coerceAtLeast(1)
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Paso ${i + 1}, ${if (hecho) "hecho" else if (ahora) "en este va" else "falta"}: $x" }, Arrangement.spacedBy(11.dp), Alignment.Top) {
            Box(Modifier.padding(top = 1.dp).size(18.dp).clip(CircleShape).background(if (hecho) color.boton else if (ahora) color.suave else color.hundida), Alignment.Center) { if (hecho) Icono(Ico.PALOMA, tam = 12.dp, tinte = color.enBoton) }
            Texto(x, Modifier.weight(1f), if (ahora) Letra.menorFuerte else Letra.menor, if (ahora) color.tinta else color.suave)
        }
    }
}
private fun planDe(l: List<Paso>) = l.lastOrNull { it.usa == "plan" && !it.mal }?.lista("pasos").orEmpty()

/** Lo que está pasando: el plan, lo que ya hizo, lo que piensa y lo que va escribiendo. */
@Composable
fun EnVivo(p: Platica, v: Avance?, escribe: String?, cede: Boolean) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    val plan = planDe(p.pasos); if (plan.isNotEmpty()) PlanALaVista(plan, maxOf(v?.paso ?: 0, p.pasos.maxOfOrNull { it.paso } ?: 0), false)
    val hechos = p.pasos.filter { it.usa != "plan" }; if (hechos.isNotEmpty()) Column { if (hechos.size > 4) Texto("y ${hechos.size - 4} antes", Modifier.padding(start = 27.dp, bottom = 3.dp), Letra.nota, color.tenue); hechos.takeLast(4).forEach { RenglonDePaso(it) } }
    if (!escribe.isNullOrBlank()) ConFormato(escribe)
    else if (escribe != null) Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Puntos(); Texto(if (cede) "LÍA PAREJA contestó algo primero. Ya sigo" else if (v?.hace != null) haciendo(v.hace) else if (v?.revisa == true) "Comprobando unas cifras" else v?.piensa?.let(::frase)?.ifEmpty { null } ?: "Pensando", Modifier.weight(1f), Letra.menor, color.suave, 3)
    }
}

/** Antes de la respuesta: cuántos pasos fueron, y si lo tocas, cuáles. */
@Composable
fun LoQueHizo(x: Linea) {
    if (x.pasos.isEmpty()) return
    var abierto by remember(x.id) { mutableStateOf(false) }; val plan = planDe(x.pasos); val n = x.pasos.size; val dura = x.a - x.pasos.first().a
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        Row(Modifier.clip(CircleShape).pulsable(.97f, que = if (abierto) "Ocultar los pasos" else "Ver los pasos") { abierto = !abierto }.background(color.superficie).padding(14.dp, 7.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icono(if (x.cortada && x.texto.isEmpty()) Ico.CIRCULO else Ico.PALOMA, tam = 15.dp, tinte = color.suave); Texto((if (n == 1) paso(x.pasos[0]) else "$n pasos") + if (dura > 1_500) " · ${tiempo(dura)}" else "", Modifier.weight(1f, false), Letra.menor, color.suave, 1); Icono(if (abierto) Ico.MENOS else Ico.ABAJO, tam = 13.dp, tinte = color.tenue)
        }
        if (abierto) { if (plan.isNotEmpty()) PlanALaVista(plan, x.pasos.maxOf { it.paso }, x.texto.isNotEmpty()); Column(Modifier.padding(start = 6.dp)) { x.pasos.filter { it.usa != "plan" }.forEach { RenglonDePaso(it) } } }
    }
}

/** Debajo de la respuesta: los archivos que dejó y de dónde salió lo que dice. */
@Composable
fun LoQueDejo(x: Linea, p: Platica) {
    val nav = LocalNav.current; val ctx = LocalContext.current; val capas = LocalCapas.current; val g = LocalFame.current.agente
    val archivos = remember(x.id) { x.pasos.filter { !it.mal && it.usa in setOf("guardar_archivo", "agregar_archivo", "cambiar_archivo") }.map { it.dato("nombre") }.distinct().mapNotNull { g.archivos.hallar(p.proyecto, Archivos.limpio(it) ?: it)?.name }.distinct() }
    val sitios = remember(x.id, p.sitios.size) { Regex("\\[(\\d{1,3})]").findAll(x.texto).mapNotNull { m -> m.groupValues[1].toInt().let { n -> p.sitios.getOrNull(n - 1)?.let { n to it } } }.distinct().toList() }
    if (archivos.isNotEmpty() || sitios.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        archivos.forEach { n -> Chapa(Ico.HOJA, n, "Abrir $n") { nav.ir(Ruta.DeAgente("archivo:$n")) } }
        sitios.forEach { (n, s) -> Chapa(Ico.GLOBO, "[$n] ${s.sitio}", "Abrir ${s.sitio} en el navegador") { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.url))) }.onFailure { capas.avisar(Ico.GLOBO, "No hay un navegador para abrirla") } } }
    }
    if (x.dudas.isNotEmpty()) Texto("No encontré de dónde sale: ${x.dudas.joinToString(", ")}. Compruébalo antes de usarlo.", Modifier.padding(top = 2.dp), Letra.nota, color.tenue)
}
@Composable
private fun Chapa(i: Ico, t: String, que: String, alTocar: () -> Unit) = Row(Modifier.clip(CircleShape).pulsable(.96f, que = que, sonido = Sonido.TOQUE, alTocar = alTocar).background(color.superficie).padding(13.dp, 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Icono(i, tam = 15.dp, tinte = color.suave); Texto(t, estilo = Letra.menor, lineas = 1) }

/** Lo que nunca hace sin preguntar. */
@Composable
fun PideDejar(p: Paso) {
    val g = LocalFame.current.agente
    Column(Modifier.padding(14.dp, 4.dp).fillMaxWidth().clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Texto("Quiere ${quiere(p)}", estilo = Letra.fuerte); if (p.usa == "borrar_archivo") Texto("Se va a la papelera de archivos; ahí lo puedes recuperar.", estilo = Letra.menor, color = color.suave)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Boton("No", Modifier.weight(1f), Tono.SUAVE, alto = 44.dp) { g.responder(false) }; Boton("Sí", Modifier.weight(1f), alto = 44.dp) { g.responder(true) } }
    }
}

// ------------------------------------------------ tareas
@Composable
fun TareasDeAgente() {
    val f = LocalFame.current; val g = f.agente; val nav = LocalNav.current; val capas = LocalCapas.current; val libro = g.cuaderno; val t = ahoraVivo(); val pr = libro.proyecto
    val todas = libro.tareas.filter { it.proyecto == pr }; val vivas = Manos.ordenar(todas.filter { it.va != Va.HECHA }); val hechas = todas.filter { it.va == Va.HECHA }.sortedByDescending { it.hecha }
    fun nueva() = capas.escribir("Nueva tarea", "", 120, "Llamar al contador el lunes") { x -> val h = mx.fame.app.lia.Fechas.leer(x, System.currentTimeMillis()); val titulo = (h?.resto ?: x).trim(); if (titulo.length < 2) "Falta qué hay que hacer" else { g.agregarTarea(titulo, h?.a ?: 0, h?.conHora == true, pr); null } }
    @Composable fun una(x: Tarea, parte: Boolean) {
        val partes = todas.filter { it.de == x.n }; val hecha = x.va == Va.HECHA
        val nota = listOfNotNull(if (x.va == Va.EN_CURSO) "En curso" else null, if (x.prioridad == 0) "Prioridad alta" else if (x.prioridad == 2) "Prioridad baja" else null, if (x.para > 0) (if (x.para < t && !hecha) "Se pasó: " else "Para el ") + Manos.dia(x.para, x.conHora) else null, if (partes.isEmpty()) null else "${partes.count { it.va == Va.HECHA }} de ${partes.size} partes hechas", if (hecha) "Hecha ${dia(x.hecha, t).lowercase()}" else null).joinToString(" · ")
        Row(Modifier.fillMaxWidth().background(color.superficie).heightIn(min = 58.dp).padding(start = if (parte) 34.dp else 8.dp, end = 8.dp, top = 7.dp, bottom = 7.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            BotonRedondo(if (hecha) Ico.PALOMA else Ico.CIRCULO, if (hecha) "Marcar como pendiente: ${x.titulo}" else "Marcar como hecha: ${x.titulo}", tam = 40.dp, fondo = if (hecha) color.boton else color.superficie, tinte = if (hecha) color.enBoton else color.suave) { g.manos.marcar(x.n, if (hecha) Va.PENDIENTE else Va.HECHA) }
            Column(Modifier.weight(1f)) { Texto(x.titulo, estilo = if (parte) Letra.cuerpo else Letra.fuerte, color = if (hecha) color.suave else color.tinta); if (nota.isNotEmpty()) Texto(nota, Modifier.padding(top = 1.dp), Letra.nota, color.tenue) }
            BotonRedondo(Ico.PUNTOS, "Opciones de ${x.titulo}", tam = 36.dp, fondo = color.hundida) { capas.menu("Tarea ${x.n}") { v ->
                if (!hecha) OpcionMenu(if (x.va == Va.EN_CURSO) Ico.CIRCULO else Ico.PLAY, if (x.va == Va.EN_CURSO) "Dejarla pendiente" else "Ponerla en curso", turno = 0) { v.cerrar(); g.manos.marcar(x.n, if (x.va == Va.EN_CURSO) Va.PENDIENTE else Va.EN_CURSO) }
                OpcionMenu(Ico.CHAT, "Que la haga LÍA AGENTE", "Abre una plática con esta tarea", 1) { v.cerrar(); g.nueva(); g.borrador("Ayúdame con la tarea ${x.n}: ${x.titulo}"); nav.volver() }
                OpcionMenu(Ico.BASURA, "Borrar", if (partes.isEmpty()) null else "Con sus ${partes.size} partes", 2, peligro = true) { v.cerrar(); g.manos.quitar(x.n) }
            } }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Barra("Tareas", nota = g.enProyecto(pr)?.nombre ?: "Generales", final = { BotonRedondo(Ico.MAS, "Nueva tarea", alTocar = ::nueva) }) { nav.volver() }
        LazyColumn(contentPadding = PaddingValues(20.dp, 6.dp, 20.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (todas.isEmpty() && libro.avisos.isEmpty()) item { Vacio(Ico.PALOMA, "No hay tareas", "Agrégalas aquí o dile a LÍA AGENTE «apúntame que tengo que…».", boton = "Agregar una", alTocar = ::nueva) }
            if (vivas.isNotEmpty()) item("vivas") { Grupo("Pendientes") { vivas.filter { x -> x.de == 0 || vivas.none { it.n == x.de } }.forEach { x -> una(x, false); vivas.filter { it.de == x.n }.forEach { una(it, true) } } } }
            if (libro.avisos.isNotEmpty()) item("avisos") { Grupo("Recordatorios") { libro.avisos.sortedBy { it.a }.forEach { r -> Renglon(r.texto, nota = Manos.dia(r.a, true).replaceFirstChar { it.uppercase() }, icono = Ico.CAMPANA) { BotonRedondo(Ico.CERRAR, "Quitar el recordatorio", tam = 36.dp, fondo = color.hundida) { g.quitarAviso(r.id) } } } } }
            if (hechas.isNotEmpty()) item("hechas") { Grupo("Hechas") { hechas.take(40).forEach { una(it, false) } } }
        }
    }
}

// ------------------------------------------------ archivos
@Composable
fun ArchivosDeAgente() {
    val f = LocalFame.current; val g = f.agente; val nav = LocalNav.current; val capas = LocalCapas.current; val ctx = LocalContext.current; val alcance = rememberCoroutineScope(); val pr = g.cuaderno.proyecto; val t = ahoraVivo()
    var vuelta by remember { mutableIntStateOf(0) }; val l = remember(vuelta, pr, g.platica.pasos.size) { g.archivos.lista(pr) }; val tirados = remember(vuelta, pr) { g.archivos.tirados(pr) }
    val traer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) alcance.launch {
        val r = withContext(Dispatchers.IO) { runCatching {
            val n = ctx.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "archivo.txt"
            val b = ctx.contentResolver.openInputStream(u)!!.use { it.readNBytes2(Archivos.TOPE * 2 + 1) }; if (b.size > Archivos.TOPE * 2) throw java.io.IOException("es muy grande"); if (b.any { it == 0.toByte() }) throw java.io.IOException("no es de texto"); g.archivos.guardar(pr, n, String(b, Charsets.UTF_8).removePrefix("\uFEFF")).name
        } }
        vuelta++; r.onSuccess { capas.avisar(Ico.PALOMA, "Listo: $it") }.onFailure { capas.avisar(Ico.HOJA, "No se pudo traer: ${it.message ?: "falló"}") }
    } }
    Column(Modifier.fillMaxSize()) {
        Barra("Archivos", nota = g.enProyecto(pr)?.nombre ?: "Generales", final = { BotonRedondo(Ico.MAS, "Agregar") { capas.menu("Agregar un archivo") { v ->
            OpcionMenu(Ico.ARCHIVAR, "Traer del teléfono", "De texto: .txt, .csv, .md, código…", 0) { v.cerrar(); traer.launch(arrayOf("text/*", "application/json", "application/javascript", "application/xml", "application/octet-stream", "application/csv")) }
            OpcionMenu(Ico.LAPIZ, "Escribir uno", turno = 1) { v.cerrar(); capas.escribir("Nombre del archivo", "", 80, "notas.txt") { n -> runCatching { g.archivos.guardar(pr, n, "") }.fold({ vuelta++; nav.ir(Ruta.DeAgente("archivo:${it.name}")); null }, { it.message?.replaceFirstChar { x -> x.uppercase() } ?: "No se pudo" }) } }
        } } }) { nav.volver() }
        LazyColumn(contentPadding = PaddingValues(20.dp, 6.dp, 20.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (l.isEmpty()) item { Vacio(Ico.HOJA, "No hay archivos", "Trae uno de tu teléfono para que lo lea, o pídele que te haga un documento.") }
            else item("archivos") { Grupo { l.forEach { x -> Renglon(x.name, nota = "${peso(x.length())} · ${horaODia(x.lastModified(), t)}", icono = Ico.HOJA, alTocar = { nav.ir(Ruta.DeAgente("archivo:${x.name}")) }) } } }
            if (tirados.isNotEmpty()) item("papelera") { Grupo("Papelera") { tirados.take(20).forEach { x -> Renglon(x.nombre, nota = "De ${if (mismoDia(x.a, t)) "hoy a las ${hora(x.a)}" else dia(x.a, t).lowercase()}", icono = Ico.BASURA) { Boton("Recuperar", alto = 38.dp, tono = Tono.SUAVE) { runCatching { g.archivos.recuperar(pr, x) }.onSuccess { capas.avisar(Ico.PALOMA, "Recuperado") }.onFailure { capas.avisar(Ico.HOJA, "No se pudo recuperar") }; vuelta++ } } } } }
        }
    }
}
private fun peso(n: Long) = if (n < 1_000) "$n B" else "%.1f KB".format(java.util.Locale.US, n / 1000.0)
private fun java.io.InputStream.readNBytes2(n: Int): ByteArray { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(16_384); while (o.size() < n) { val k = read(b, 0, minOf(b.size, n - o.size())); if (k < 0) break; o.write(b, 0, k) }; return o.toByteArray() }

@Composable
fun UnArchivo(nombre: String) {
    val f = LocalFame.current; val g = f.agente; val nav = LocalNav.current; val capas = LocalCapas.current; val ctx = LocalContext.current; val alcance = rememberCoroutineScope(); val pr = g.cuaderno.proyecto
    var vuelta by remember { mutableIntStateOf(0) }; val t = remember(vuelta, nombre, g.platica.pasos.size) { g.archivos.leer(pr, nombre) }; var edita by remember { mutableStateOf(false) }
    val sacar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u -> if (u != null && t != null) alcance.launch { val si = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(u, "wt")!!.use { it.write(t.toByteArray()) } }.isSuccess }; capas.avisar(if (si) Ico.PALOMA else Ico.HOJA, if (si) "Guardado en tu teléfono" else "No se pudo guardar") } }
    Column(Modifier.fillMaxSize()) {
        Barra(nombre, nota = t?.let { peso(it.toByteArray().size.toLong()) }, final = { if (t != null) BotonRedondo(Ico.PUNTOS, "Opciones") { capas.menu(nombre) { v ->
            OpcionMenu(Ico.LAPIZ, "Editar", turno = 0) { v.cerrar(); edita = true }
            OpcionMenu(Ico.COPIAR, "Copiar todo", turno = 1) { v.cerrar(); copiar(ctx, t); capas.avisar(Ico.COPIAR, "Copiado") }
            OpcionMenu(Ico.COMPARTIR, "Compartir", "Como texto", 2) { v.cerrar(); ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, nombre).putExtra(Intent.EXTRA_TEXT, t.take(90_000)), "Compartir")) }
            OpcionMenu(Ico.ARCHIVAR, "Guardar en mi teléfono", "Eliges la carpeta", 3) { v.cerrar(); sacar.launch(nombre) }
            OpcionMenu(Ico.BASURA, "Borrar", "Se va a la papelera", 4, peligro = true) { v.cerrar(); if (g.archivos.borrar(pr, nombre)) { nav.volver(); capas.avisar(Ico.BASURA, "En la papelera") } }
        } } }) { nav.volver() }
        if (t == null) { Vacio(Ico.HOJA, "Ese archivo ya no está", "Quizá se borró o es de otro proyecto."); return@Column }
        if (edita || t.isEmpty()) {
            val x = rememberTextFieldState(t); Column(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp)) {
                Campo(x, "Escribe aquí", Modifier.weight(1f, false), lineas = 30, maximo = Archivos.TOPE, estilo = Letra.menor)
                Boton("Guardar", Modifier.fillMaxWidth(), activo = x.text.toString() != t) { runCatching { g.archivos.guardar(pr, nombre, x.text.toString()) }.onSuccess { edita = false; vuelta++; capas.avisar(Ico.PALOMA, "Guardado") }.onFailure { capas.avisar(Ico.HOJA, "No se pudo guardar") } }
            }
        } else LazyColumn(contentPadding = PaddingValues(20.dp, 8.dp, 20.dp, 60.dp)) {
            val md = nombre.endsWith(".md") || nombre.endsWith(".txt")
            if (md && t.length < 40_000) item { androidx.compose.foundation.text.selection.SelectionContainer { ConFormato(t) } }
            else items(t.lines().chunked(60)) { x -> BasicText(x.joinToString("\n"), Modifier.horizontalScroll(rememberScrollState()), Letra.menor.copy(color = color.tinta, fontFamily = FontFamily.Monospace), softWrap = false) }
        }
    }
}

// ------------------------------------------------ proyectos y permisos
@Composable
fun ProyectosDeAgente() {
    val g = LocalFame.current.agente; val nav = LocalNav.current; val capas = LocalCapas.current; val libro = g.cuaderno
    fun nuevo() = capas.escribir("Nuevo proyecto", "", 60, "Abrir la panadería") { if (g.crearProyecto(it) != null) { nav.volver(); null } else "Ese nombre no se puede usar" }
    Column(Modifier.fillMaxSize()) {
        Barra("Proyectos", nota = "Cada uno con sus archivos, tareas y memoria", final = { BotonRedondo(Ico.MAS, "Nuevo proyecto", alTocar = ::nuevo) }) { nav.volver() }
        LazyColumn(contentPadding = PaddingValues(20.dp, 6.dp, 20.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item("general") { Grupo {
                @Composable fun marca(id: String) { if (libro.proyecto == id) Icono(Ico.PALOMA, tam = 20.dp, que = "En este estás") }
                Renglon("General", nota = "Lo que no es de ningún proyecto", icono = Ico.INICIO, alTocar = { g.usar(""); nav.volver() }) { marca("") }
                libro.proyectos.forEach { p ->
                    val n = libro.tareas.count { it.proyecto == p.id && it.va != Va.HECHA }; val a = remember(p.id) { g.archivos.lista(p.id).size }
                    Renglon(p.nombre, nota = "${if (n == 1) "1 tarea pendiente" else "$n tareas pendientes"} · ${if (a == 1) "1 archivo" else "$a archivos"}", icono = Ico.CARPETA, alTocar = { g.usar(p.id); nav.volver() }) {
                        marca(p.id); BotonRedondo(Ico.PUNTOS, "Opciones de ${p.nombre}", tam = 36.dp, fondo = color.hundida) { capas.menu(p.nombre) { v ->
                            OpcionMenu(Ico.LAPIZ, "Cambiar el nombre", turno = 0) { v.cerrar(); capas.escribir("Nombre del proyecto", p.nombre, 60) { if (g.nombrar(p, it)) null else "Ese nombre no se puede usar" } }
                            OpcionMenu(Ico.BASURA, "Borrar el proyecto", turno = 1, peligro = true) { v.cerrar(); capas.confirmarBorrado("¿Borrar «${p.nombre}»?", "Se van sus archivos, sus tareas y lo que sabe de él. Las pláticas se quedan. No se puede deshacer.", "Sostén para borrar") { g.borrarProyecto(p) } }
                        } }
                    }
                }
            } }
            if (libro.proyectos.isEmpty()) item { Texto("Un proyecto junta en un solo lugar lo de un trabajo largo: así no se revuelve con lo demás y LÍA AGENTE retoma donde se quedaron.", Modifier.padding(horizontal = 6.dp), Letra.menor, color.suave) }
        }
    }
}

/** Qué puede usar. Cada cosa por separado. */
@Composable
fun ManosDeAgente() {
    val g = LocalFame.current.agente
    Hoja("Qué puede usar", "Apaga lo que no quieras") {
        Grupo { Mano.entries.forEach { m -> RenglonInterruptor(m.titulo, m.name !in g.cuaderno.apagadas, m.hace) { si -> g.apagar(m, !si) } } }
        Grupo("Lo que no hace nunca") { for ((i, x) in listOf(Ico.ENVIAR to "Mandar mensajes o correos por ti", Ico.CANDADO to "Pagar, comprar o entrar a tus cuentas", Ico.FOTO to "Ver tus fotos o archivos fuera de sus carpetas", Ico.BASURA to "Borrar algo sin preguntarte")) Renglon(x, icono = i) }
    }
}
