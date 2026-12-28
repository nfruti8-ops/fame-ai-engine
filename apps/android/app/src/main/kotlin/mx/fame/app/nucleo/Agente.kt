package mx.fame.app.nucleo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import mx.fame.app.lia.Archivos
import mx.fame.app.lia.Investigador
import mx.fame.app.lia.Mano
import mx.fame.app.lia.Manos
import mx.fame.app.lia.Paso
import mx.fame.app.lia.Proyecto
import mx.fame.app.lia.Recordatorio
import mx.fame.app.lia.Salio
import mx.fame.app.lia.Sitio
import mx.fame.app.lia.Tarea

/** Con cuál de las dos estás. Cada una tiene sus pláticas, su memoria y sus instrucciones; cambiar de modo no borra nada. */
@Serializable
enum class Modo { PAREJA, AGENTE }

@Serializable
data class Linea(val id: String, val mio: Boolean, val texto: String, val a: Long, /** Las líneas de ayuda, no un mensaje. */ val ayuda: Boolean = false, /** La detuviste a la mitad. */ val cortada: Boolean = false, /** Lo que hizo para llegar a esta respuesta. */ val pasos: List<Paso> = emptyList(), val piensa: String = "", val paso: Int = 0, /** Cifras que dio y que no están en nada de lo que leyó. */ val dudas: List<String> = emptyList())

@Serializable
data class Platica(val id: String, val lineas: List<Linea> = emptyList(), val borrador: String = "", /** La detuviste antes de que contestara: no sigue sola. */ val detenida: Boolean = false, /** Lo que lleva hecho de lo último que pediste. Se guarda paso por paso: si la app se cierra, sigue desde ahí. */ val pasos: List<Paso> = emptyList(), /** El paso que falta hacer. */ val falta: Paso? = null, /** Ese paso espera tu permiso. */ val pregunta: Boolean = false, val sitios: List<Sitio> = emptyList(), val proyecto: String = "") {
    /** Lo último que dijiste no tiene respuesta. */
    val pendiente get() = lineas.lastOrNull { !it.ayuda }?.mio == true
}

@Serializable
data class Indice(val id: String, val titulo: String, val a: Long, val proyecto: String = "")

@Serializable
data class Nota(val texto: String, val a: Long, /** La trajiste tú de lo que recuerda LÍA PAREJA. */ val dePareja: Boolean = false, /** Vacío: vale para todo. */ val proyecto: String = "")

/** Cuánto se esfuerza LÍA AGENTE. Contesta el mismo modelo en los tres: cambia cuántos pasos da, cuánto piensa y cuánto escribe. */
@Serializable
enum class Nivel(val dice: String, val que: String) {
    INSTANTANEO("Instantáneo", "Al grano, en pocas frases"), MEDIO("Medio", "Corto y claro. Para casi todo"), ALTO("Alto", "A fondo, como especialista: más pasos y textos largos. Puede tardar varios minutos");
    val clave get() = name.lowercase()
}

/** Lo del agente que no son pláticas. */
@Serializable
data class Cuaderno(val platicas: List<Indice> = emptyList(), val abierta: String? = null, val saber: List<Nota> = emptyList(), val como: String = "", val decidido: List<Nota> = emptyList(), val tareas: List<Tarea> = emptyList(), val proyectos: List<Proyecto> = emptyList(), /** En cuál estás. Vacío: en ninguno. */ val proyecto: String = "", val avisos: List<Recordatorio> = emptyList(), /** Las [Mano] que apagaste. */ val apagadas: Set<String> = emptySet(), val nivel: Nivel = Nivel.MEDIO) {
    /** Los nombres de las herramientas que puede usar. */
    fun puede() = Mano.entries.filter { it.name !in apagadas }.flatMap { it.usa }
}

/** Lo que está haciendo en este momento. */
data class Avance(val piensa: String = "", val paso: Int = 0, val hace: Paso? = null, /** Encontró cifras sin respaldo y las está comprobando. */ val revisa: Boolean = false)

/**
 * LÍA AGENTE, el modo de trabajo. Todo lo suyo vive en su propia carpeta y nada de LÍA PAREJA pasa para acá, ni al revés, si no lo pasa la persona.
 *
 * Trabaja por pasos: el servidor piensa y dice qué toca; este teléfono lo hace con [manos], le devuelve lo que salió y así hasta que contesta.
 * [pedir] manda la petición y entrega lo que va pasando: {trozo}, {piensa}, {usa}, y {otra} cuando hay que borrar lo escrito y empezar de nuevo.
 */
class Agente(
    private val almacen: Almacen, private val alcance: CoroutineScope, private val motor: Motor, private val nombre: () -> String, private val red: () -> Investigador, private val correr: suspend (String) -> String,
    private val pedir: suspend (JsonObject, (JsonObject) -> Unit) -> JsonObject,
) {
    var cuaderno by mutableStateOf(almacen.cuaderno() ?: Cuaderno()); private set
    var platica by mutableStateOf(cuaderno.abierta?.let(almacen::platica) ?: Platica(nuevoId(), proyecto = cuaderno.proyecto)); private set
    val archivos = Archivos(almacen.delAgente)
    val manos = Manos(archivos, red, { cuaderno }, ::anotar, { cuaderno.platicas.asSequence().mapNotNull { almacen.platica(it.id) } }, { saber(it, proyecto = cuaderno.proyecto) }, ::apuntarAviso, correr)
    /** Plática → lo que lleva escrito. Vacío: está pensando. */
    val escribe = mutableStateMapOf<String, String>()
    val fallos = mutableStateMapOf<String, Fallo>()
    /** Plática → Lía pareja le ganó el turno. */
    val cede = mutableStateMapOf<String, Boolean>()
    val avance = mutableStateMapOf<String, Avance>()
    /** Terminó de contestar: (plática, texto). */
    var alTerminar: (String, String) -> Unit = { _, _ -> }
    /** Necesita tu permiso para seguir. */
    var alPreguntar: (String, Paso) -> Unit = { _, _ -> }
    /** Cambiaron los recordatorios: hay que mover la alarma. */
    var alProgramar: () -> Unit = {}
    private val trabajos = HashMap<String, Job>()
    private val turno = Mutex()
    private var leyendo: Job? = null

    private fun nuevoId() = UUID.randomUUID().toString().take(13)
    private fun anotar(f: (Cuaderno) -> Cuaderno) { cuaderno = f(cuaderno); almacen.guardar(cuaderno) }
    private fun de(id: String) = if (platica.id == id) platica else almacen.platica(id) ?: Platica(id)
    private fun cambiar(id: String, f: (Platica) -> Platica) { val p = f(de(id)); if (platica.id == id) platica = p; almacen.guardar(p) }
    val ocupado get() = trabajos.values.any { it.isActive }

    // ------------------------------------------------ pláticas
    fun nueva() { if (platica.lineas.isEmpty()) return; platica = Platica(nuevoId(), proyecto = cuaderno.proyecto); anotar { it.copy(abierta = null) } }
    fun abrir(id: String) { if (platica.id != id) { val p = almacen.platica(id) ?: return; platica = p; anotar { it.copy(abierta = id, proyecto = p.proyecto) } }; entrar() }
    fun borrar(id: String) {
        parar(id); fallos.remove(id); almacen.borrarPlatica(id)
        anotar { c -> c.copy(platicas = c.platicas.filter { it.id != id }, abierta = c.abierta.takeIf { it != id }) }
        if (platica.id == id) platica = Platica(nuevoId(), proyecto = cuaderno.proyecto)
    }
    private fun parar(id: String) { trabajos.remove(id)?.cancel(); escribe.remove(id); cede.remove(id); avance.remove(id) }
    fun titular(id: String, t: String) { val x = t.trim().take(60); if (x.isNotEmpty()) anotar { c -> c.copy(platicas = c.platicas.map { if (it.id == id) it.copy(titulo = x) else it }) } }
    fun borrador(t: String) { if (platica.borrador != t && (platica.lineas.isNotEmpty() || t.isNotEmpty())) cambiar(platica.id) { it.copy(borrador = t) } }

    /** Devuelve false si el contenido no está permitido (y no se envía). Si estaba contestando, deja eso y contesta a todo junto. */
    fun enviar(texto: String): Boolean {
        val t = texto.trim().take(LARGO); if (t.isEmpty()) return false
        val r = motor.revisar(t); if (r.bloqueado) return false
        val id = platica.id; val ahora = System.currentTimeMillis()
        parar(id); fallos.remove(id)
        cambiar(id) { p ->
            val iba = p.pasos + listOfNotNull(p.falta?.copy(salio = if (p.pregunta) DIJO_NO else "No se alcanzó a hacer.", mal = true)) // lo que ya había hecho de lo anterior se queda a la vista, y también lo ve el modelo
            p.copy(lineas = p.lineas + (if (iba.isEmpty()) emptyList() else listOf(Linea(nuevoId(), false, "", ahora, cortada = true, pasos = iba))) + Linea(nuevoId(), true, t, ahora) + if ("crisis" in r.marcas) listOf(Linea(nuevoId(), false, "", ahora, ayuda = true)) else emptyList(), borrador = "", detenida = false, pasos = emptyList(), falta = null, pregunta = false)
        }
        val i = cuaderno.platicas.find { it.id == id }
        anotar { c -> c.copy(abierta = id, platicas = listOf(i?.copy(a = ahora) ?: Indice(id, titulo(t), ahora, platica.proyecto)) + c.platicas.filter { it.id != id }) }
        contestar(id)
        return true
    }

    /** Al ver la pantalla: sigue con lo que quedó a medias, o va leyendo la plática para contestar antes. */
    fun entrar() {
        val p = platica
        if (p.pendiente) { if (!p.detenida && !p.pregunta && fallos[p.id] == null) contestar(p.id) }
        else if (leyendo?.isActive != true && !ocupado) leyendo = alcance.launch { try { pedir(cuerpo(p, leer = true)) {} } catch (e: CancellationException) { throw e } catch (_: Exception) { } }
    }
    fun seguir(id: String = platica.id) { fallos.remove(id); cambiar(id) { it.copy(detenida = false) }; contestar(id) }
    /** Tu respuesta a lo que pidió permiso para hacer. */
    fun responder(si: Boolean, id: String = platica.id) {
        val f = de(id).falta ?: return; if (!de(id).pregunta) return
        cambiar(id) { if (si) it.copy(falta = f.copy(permitido = true), pregunta = false) else it.copy(pasos = it.pasos + f.copy(salio = DIJO_NO, mal = true, a = System.currentTimeMillis()), falta = null, pregunta = false) }
        contestar(id)
    }
    /** Lo que ya había escrito se queda; si no llevaba nada, tu mensaje espera a que digas «seguir». */
    fun detener(id: String = platica.id) {
        val iba = escribe[id].orEmpty().trim(); parar(id)
        cambiar(id) { p -> if (iba.length > 20) p.copy(lineas = p.lineas + Linea(nuevoId(), false, iba, System.currentTimeMillis(), cortada = true, pasos = p.pasos), pasos = emptyList(), falta = null, pregunta = false) else p.copy(detenida = true) }
    }
    /** Pasaste al otro modo: este se queda quieto. Lo pendiente sigue cuando vuelvas. */
    fun pausar() { leyendo?.cancel(); trabajos.values.forEach { it.cancel() }; trabajos.clear(); escribe.clear(); cede.clear(); avance.clear() }
    /** Con la app cerrada: termina lo que quedó pendiente en la plática abierta. */
    suspend fun ponerseAlDia() { if (platica.pendiente && !platica.detenida && !platica.pregunta) { fallos.remove(platica.id); contestar(platica.id) }; trabajos.values.toList().forEach { it.join() } }

    private fun cuerpo(p: Platica, leer: Boolean = false) = buildJsonObject {
        val l = p.lineas.filter { !it.ayuda }
        fun JsonArrayBuilder.pasos(x: List<Paso>) = x.forEach { addJsonObject { put("usa", it.usa); put("con", it.con); put("piensa", it.piensa.take(450)); if (it.paso > 0) put("paso", it.paso); if (it.cuerpo.isNotEmpty()) put("cuerpo", it.cuerpo.take(40_000)); put("salio", it.salio.take(2_600)); if (it.mal) put("mal", true) } }
        val usa = cuaderno.puede(); var caben = 60_000 // los pasos de hace mucho ya no los lee: no viajan
        val van = l.drop(Fame.sobran(l.size, 120)); val con = van.indices.reversed().takeWhile { i -> caben -= van[i].pasos.sumOf { it.salio.length + it.cuerpo.length + 200 }; caben > 0 }.toSet()
        putJsonArray("mensajes") { van.forEachIndexed { i, x -> addJsonObject { put("role", if (x.mio) "user" else "assistant"); put("text", x.texto.take(LARGO)); if (!x.mio && usa.isNotEmpty() && (x.piensa.isNotEmpty() || x.pasos.isNotEmpty())) { put("piensa", x.piensa.take(450)); if (x.paso > 0) put("paso", x.paso); if (i in con) putJsonArray("pasos") { pasos(x.pasos) } } } } }
        if (usa.isNotEmpty()) { putJsonArray("herramientas") { usa.forEach { add(it) } }; if (p.pasos.isNotEmpty()) putJsonArray("pasos") { pasos(p.pasos) } }
        putJsonArray("saber") { (cuaderno.saber.filter { p.proyecto.isNotEmpty() && it.proyecto == p.proyecto } + cuaderno.saber.filter { it.proyecto.isEmpty() }).take(CABEN).forEach { add(it.texto.take(300)) } }
        cuaderno.decidido.filter { it.proyecto == p.proyecto }.takeLast(30).let { d -> if (d.isNotEmpty()) putJsonArray("decidido") { d.forEach { add("${Manos.dia(it.a, false)}: ${it.texto}".take(460)) } } }
        cuaderno.proyectos.find { it.id == p.proyecto }?.let { put("proyecto", it.nombre.take(60)) }
        if (cuaderno.como.isNotEmpty()) put("como", cuaderno.como.take(1_000)); if (cuaderno.nivel != Nivel.MEDIO) put("nivel", cuaderno.nivel.clave)
        nombre().trim().take(40).let { if (it.isNotEmpty()) put("nombre", it) }
        put("zona", TimeZone.getDefault().id); if (leer) put("leer", true)
    }

    private fun contestar(id: String) {
        if (trabajos[id]?.isActive == true || !de(id).pendiente) return
        leyendo?.cancel(); escribe[id] = ""; avance[id] = Avance()
        val j = alcance.launch(start = CoroutineStart.LAZY) {
            val este = coroutineContext[Job]
            fun mio() = trabajos[id] === este // si ya hay otro en su lugar, lo de este no cuenta
            try {
                while (true) {
                    val f = de(id).falta ?: run {
                        val r = turno.withLock { pedir(cuerpo(de(id))) { x -> if (mio()) llega(id, x) } }
                        if ("usa" !in r) { termina(id, r); return@launch }
                        if (de(id).pasos.size >= DEMASIADOS) throw Fallo("Se me hizo muy largo y no llegué a nada. Pídemelo por partes.", 508)
                        paso(r).also { x -> cambiar(id) { it.copy(falta = x) } }
                    }
                    if (f.delicado && !f.permitido) { cambiar(id) { it.copy(pregunta = true) }; alPreguntar(id, f); return@launch }
                    if (mio()) { avance[id] = Avance(f.piensa, f.paso, f); escribe[id] = "" }; val t = System.currentTimeMillis()
                    val r = if (f.salio.isNotEmpty()) Salio(f.salio, !f.mal) else if (f.usa !in cuaderno.puede()) Salio("Esa herramienta está apagada.", false) else manos.hacer(f, de(id), de(id).lineas.lastOrNull { it.mio }?.texto.orEmpty()) { s -> sitio(id, s) }
                    cambiar(id) { it.copy(pasos = it.pasos + f.copy(salio = r.texto, mal = !r.bien, a = t, tardo = System.currentTimeMillis() - t), falta = null) }
                    if (mio()) avance[id] = Avance()
                }
            } catch (e: CancellationException) { throw e } catch (e: Fallo) { fallos[id] = e
            } finally { if (mio()) parar(id) }
        }
        trabajos[id] = j; j.start()
    }

    /** Lo que el servidor va contando mientras piensa. */
    private fun llega(id: String, x: JsonObject) {
        x["trozo"]?.let { cede.remove(id); escribe[id] = escribe[id].orEmpty() + it.jsonPrimitive.content; return }
        if ("otra" in x) { escribe[id] = ""; if ("revisa" in x) avance[id] = (avance[id] ?: Avance()).copy(revisa = true) else { cede[id] = true; avance[id] = Avance() }; return }
        x["piensa"]?.let { cede.remove(id); avance[id] = Avance(it.jsonPrimitive.content, x["paso"]?.jsonPrimitive?.intOrNull ?: 0, revisa = avance[id]?.revisa == true) }
        if ("usa" in x) avance[id] = (avance[id] ?: Avance()).copy(hace = paso(x))
    }
    private fun paso(r: JsonObject) = Paso(r.getValue("usa").jsonPrimitive.content, r["con"]?.jsonObject ?: JsonObject(emptyMap()), r["piensa"]?.jsonPrimitive?.content.orEmpty(), r["paso"]?.jsonPrimitive?.intOrNull ?: 0, r["cuerpo"]?.jsonPrimitive?.content.orEmpty(), r["salio"]?.jsonPrimitive?.content.orEmpty(), mal = r["mal"]?.jsonPrimitive?.content == "true", cortado = r["cortado"]?.jsonPrimitive?.content == "true")
    private fun termina(id: String, r: JsonObject) {
        val t = r["texto"]?.jsonPrimitive?.content.orEmpty(); if (t.isEmpty()) throw Fallo("No pude contestar esta vez.", 502); val a = System.currentTimeMillis()
        val x = Linea(nuevoId(), false, t, a, piensa = r["piensa"]?.jsonPrimitive?.content.orEmpty(), paso = r["paso"]?.jsonPrimitive?.intOrNull ?: 0, dudas = r["sin_fuente"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content })
        cambiar(id) { p -> p.copy(lineas = p.lineas + x.copy(pasos = p.pasos) + if (r["aviso"]?.jsonPrimitive?.content == "crisis" && p.lineas.lastOrNull()?.ayuda != true) listOf(Linea(nuevoId(), false, "", a, ayuda = true)) else emptyList(), pasos = emptyList(), falta = null) }
        alTerminar(id, t)
    }
    private fun sitio(id: String, s: Sitio): Int { val i = de(id).sitios.indexOfFirst { it.url == s.url }; if (i >= 0) return i + 1; cambiar(id) { it.copy(sitios = it.sitios + s) }; return de(id).sitios.size }

    // ------------------------------------------------ proyectos, tareas y recordatorios
    fun enProyecto(id: String) = cuaderno.proyectos.find { it.id == id }
    /** null si ese nombre no se puede usar. */
    fun crearProyecto(nombre: String): Proyecto? {
        val n = nombre.trim().replace(Regex("[\\s<>«»]+"), " ").trim().take(60); if (n.length < 2 || motor.revisar(n).bloqueado || cuaderno.proyectos.size >= 50) return null
        val p = cuaderno.proyectos.find { Motor.doblar(it.nombre) == Motor.doblar(n) } ?: Proyecto(nuevoId(), n, System.currentTimeMillis()).also { x -> anotar { it.copy(proyectos = listOf(x) + it.proyectos) } }; usar(p.id); return p
    }
    /** Lo que platiques desde ahora va ahí. Lo anterior se queda donde estaba. */
    fun usar(proyecto: String) { if (proyecto == platica.proyecto && proyecto == cuaderno.proyecto) return; anotar { it.copy(proyecto = proyecto) }; if (platica.lineas.isEmpty()) platica = platica.copy(proyecto = proyecto) else nueva() }
    fun nombrar(p: Proyecto, nombre: String): Boolean { val n = nombre.trim().replace(Regex("[\\s<>«»]+"), " ").trim().take(60); if (n.length < 2 || motor.revisar(n).bloqueado) return false; anotar { c -> c.copy(proyectos = c.proyectos.map { if (it.id == p.id) it.copy(nombre = n) else it }) }; return true }
    /** Se van sus archivos, tareas, datos y decisiones. Las pláticas se quedan, fuera de proyecto. */
    fun borrarProyecto(p: Proyecto) {
        if (platica.proyecto == p.id) cambiar(platica.id) { it.copy(proyecto = "") }
        cuaderno.platicas.filter { it.proyecto == p.id && it.id != platica.id }.forEach { i -> cambiar(i.id) { it.copy(proyecto = "") } }
        anotar { c -> c.copy(proyectos = c.proyectos - p, proyecto = if (c.proyecto == p.id) "" else c.proyecto, saber = c.saber.filter { it.proyecto != p.id }, decidido = c.decidido.filter { it.proyecto != p.id }, tareas = c.tareas.filter { it.proyecto != p.id }, platicas = c.platicas.map { if (it.proyecto == p.id) it.copy(proyecto = "") else it }) }; archivos.borrarProyecto(p.id)
    }
    fun agregarTarea(t: String, para: Long, conHora: Boolean, proyecto: String) = anotar { it.copy(tareas = it.tareas + Tarea((it.tareas.maxOfOrNull { x -> x.n } ?: 0) + 1, t.trim().take(120).replaceFirstChar { x -> x.uppercase() }, para = para, conHora = conHora, proyecto = proyecto, a = System.currentTimeMillis())) }
    fun nivel(n: Nivel) { if (cuaderno.nivel != n) anotar { it.copy(nivel = n) } }
    fun apagar(m: Mano, si: Boolean) = anotar { it.copy(apagadas = if (si) it.apagadas + m.name else it.apagadas - m.name) }

    private fun apuntarAviso(t: String, a: Long): Boolean {
        if (motor.revisar(t).bloqueado) return false; if (cuaderno.avisos.none { it.a == a && it.texto == t }) anotar { it.copy(avisos = it.avisos + Recordatorio(nuevoId(), t, a, "")) }; alProgramar(); return true
    }
    fun quitarAviso(id: String) { anotar { c -> c.copy(avisos = c.avisos.filter { it.id != id }) }; alProgramar() }
    /** Los que ya llegaron a su hora. */
    fun avisosDebidos(t: Long = System.currentTimeMillis()): List<Recordatorio> { val l = cuaderno.avisos.filter { it.a <= t }; if (l.isNotEmpty()) { anotar { it.copy(avisos = it.avisos - l.toSet()) }; alProgramar() }; return l }

    // ------------------------------------------------ lo que sabe y cómo trabaja
    /** false si no se puede guardar. */
    fun saber(t: String, dePareja: Boolean = false, proyecto: String = ""): Boolean {
        val x = t.trim().replace(Regex("\\s+"), " ").take(300); val l = cuaderno.saber.filter { it.proyecto == proyecto }; if (x.length < 3 || motor.revisar(x).bloqueado || l.size >= CABEN) return false
        if (l.none { Motor.doblar(it.texto) == Motor.doblar(x) }) anotar { it.copy(saber = it.saber + Nota(x, System.currentTimeMillis(), dePareja, proyecto)) }
        return true
    }
    fun corregir(n: Nota, t: String): Boolean { val x = t.trim().take(300); if (x.length < 3 || motor.revisar(x).bloqueado) return false; anotar { c -> c.copy(saber = c.saber.map { if (it == n) it.copy(texto = x) else it }) }; return true }
    fun olvidar(n: Nota) = anotar { it.copy(saber = it.saber - n, decidido = it.decidido - n) }
    fun como(t: String): Boolean { val x = t.trim().take(1_000); if (motor.revisar(x).bloqueado) return false; anotar { it.copy(como = x) }; return true }

    fun borrarTodo() { pausar(); cuaderno = Cuaderno(); platica = Platica(nuevoId()); fallos.clear() }

    companion object {
        /** Letras por mensaje. Es lo que acepta el servidor. */
        const val LARGO = 6_000
        const val CABEN = 60
        /** Pasos seguidos sin llegar a una respuesta. El servidor corta antes; esto es por si no lo hace. */
        const val DEMASIADOS = 24
        const val DIJO_NO = "La persona dijo que no. No lo intentes otra vez."
        const val SIN_AGENTE = "Tu servidor todavía no trae el modo agente. Se actualiza solo en la madrugada, o reinícialo."
        /** El primer renglón, cortado en palabra. */
        fun titulo(t: String): String { val x = t.lineSequence().first { it.isNotBlank() }.trim(); return if (x.length <= 44) x else x.take(44).substringBeforeLast(' ').trimEnd(',', '.', ':', ';', '¿', '¡') + "…" }
    }
}
