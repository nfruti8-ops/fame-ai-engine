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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Con cuál de las dos estás. Cada una tiene sus pláticas, su memoria y sus instrucciones; cambiar de modo no borra nada. */
@Serializable
enum class Modo { PAREJA, AGENTE }

@Serializable
data class Linea(val id: String, val mio: Boolean, val texto: String, val a: Long, /** Las líneas de ayuda, no un mensaje. */ val ayuda: Boolean = false, /** La detuviste a la mitad. */ val cortada: Boolean = false)

@Serializable
data class Platica(val id: String, val lineas: List<Linea> = emptyList(), val borrador: String = "", /** La detuviste antes de que contestara: no sigue sola. */ val detenida: Boolean = false) {
    /** Lo último que dijiste no tiene respuesta. */
    val pendiente get() = lineas.lastOrNull { !it.ayuda }?.mio == true
}

@Serializable
data class Indice(val id: String, val titulo: String, val a: Long)

@Serializable
data class Nota(val texto: String, val a: Long, /** La trajiste tú de lo que recuerda LÍA PAREJA. */ val dePareja: Boolean = false)

/** Lo del agente que no son pláticas. */
@Serializable
data class Cuaderno(val platicas: List<Indice> = emptyList(), val abierta: String? = null, val saber: List<Nota> = emptyList(), val como: String = "")

/**
 * LÍA AGENTE, el modo de trabajo. Todo lo suyo vive en su propia carpeta y nada de LÍA PAREJA pasa para acá, ni al revés, si no lo pasa la persona.
 * [pedir] manda la petición y entrega lo que se va escribiendo; el segundo aviso dice que hay que empezar de nuevo.
 */
class Agente(
    private val almacen: Almacen, private val alcance: CoroutineScope, private val motor: Motor, private val nombre: () -> String,
    private val pedir: suspend (JsonObject, (String) -> Unit, () -> Unit) -> JsonObject,
) {
    var cuaderno by mutableStateOf(almacen.cuaderno() ?: Cuaderno()); private set
    var platica by mutableStateOf(cuaderno.abierta?.let(almacen::platica) ?: Platica(nuevoId())); private set
    /** Plática → lo que lleva escrito. Vacío: está pensando. */
    val escribe = mutableStateMapOf<String, String>()
    val fallos = mutableStateMapOf<String, Fallo>()
    /** Plática → Lía pareja le ganó el turno. */
    val cede = mutableStateMapOf<String, Boolean>()
    /** Terminó de contestar: (plática, texto). */
    var alTerminar: (String, String) -> Unit = { _, _ -> }
    private val trabajos = HashMap<String, Job>()
    private val turno = Mutex()
    private var leyendo: Job? = null

    private fun nuevoId() = UUID.randomUUID().toString().take(13)
    private fun anotar(f: (Cuaderno) -> Cuaderno) { cuaderno = f(cuaderno); almacen.guardar(cuaderno) }
    private fun de(id: String) = if (platica.id == id) platica else almacen.platica(id) ?: Platica(id)
    private fun cambiar(id: String, f: (Platica) -> Platica) { val p = f(de(id)); if (platica.id == id) platica = p; almacen.guardar(p) }
    val ocupado get() = trabajos.values.any { it.isActive }

    // ------------------------------------------------ pláticas
    fun nueva() { if (platica.lineas.isEmpty()) return; platica = Platica(nuevoId()); anotar { it.copy(abierta = null) } }
    fun abrir(id: String) { if (platica.id != id) { platica = almacen.platica(id) ?: return; anotar { it.copy(abierta = id) } }; entrar() }
    fun borrar(id: String) {
        trabajos.remove(id)?.cancel(); escribe.remove(id); fallos.remove(id); cede.remove(id); almacen.borrarPlatica(id)
        anotar { c -> c.copy(platicas = c.platicas.filter { it.id != id }, abierta = c.abierta.takeIf { it != id }) }
        if (platica.id == id) platica = Platica(nuevoId())
    }
    fun titular(id: String, t: String) { val x = t.trim().take(60); if (x.isNotEmpty()) anotar { c -> c.copy(platicas = c.platicas.map { if (it.id == id) it.copy(titulo = x) else it }) } }
    fun borrador(t: String) { if (platica.borrador != t && (platica.lineas.isNotEmpty() || t.isNotEmpty())) cambiar(platica.id) { it.copy(borrador = t) } }

    /** Devuelve false si el contenido no está permitido (y no se envía). Si estaba contestando, deja eso y contesta a todo junto. */
    fun enviar(texto: String): Boolean {
        val t = texto.trim().take(LARGO); if (t.isEmpty()) return false
        val r = motor.revisar(t); if (r.bloqueado) return false
        val id = platica.id; val ahora = System.currentTimeMillis()
        trabajos.remove(id)?.cancel(); escribe.remove(id); fallos.remove(id)
        cambiar(id) { p -> p.copy(lineas = p.lineas + Linea(nuevoId(), true, t, ahora) + if ("crisis" in r.marcas) listOf(Linea(nuevoId(), false, "", ahora, ayuda = true)) else emptyList(), borrador = "", detenida = false) }
        val i = cuaderno.platicas.find { it.id == id }
        anotar { c -> c.copy(abierta = id, platicas = listOf(i?.copy(a = ahora) ?: Indice(id, titulo(t), ahora)) + c.platicas.filter { it.id != id }) }
        contestar(id)
        return true
    }

    /** Al ver la pantalla: sigue con lo que quedó a medias, o va leyendo la plática para contestar antes. */
    fun entrar() {
        val p = platica
        if (p.pendiente) { if (!p.detenida && fallos[p.id] == null) contestar(p.id) }
        else if (leyendo?.isActive != true && !ocupado) leyendo = alcance.launch { try { pedir(cuerpo(p, leer = true), {}, {}) } catch (e: CancellationException) { throw e } catch (_: Exception) { } }
    }
    fun seguir(id: String = platica.id) { fallos.remove(id); cambiar(id) { it.copy(detenida = false) }; contestar(id) }
    /** Lo que ya había escrito se queda; si no llevaba nada, tu mensaje espera a que digas «seguir». */
    fun detener(id: String = platica.id) {
        val iba = escribe[id].orEmpty().trim(); trabajos.remove(id)?.cancel(); escribe.remove(id); cede.remove(id)
        cambiar(id) { p -> if (iba.length > 20) p.copy(lineas = p.lineas + Linea(nuevoId(), false, iba, System.currentTimeMillis(), cortada = true)) else p.copy(detenida = true) }
    }
    /** Pasaste al otro modo: este se queda quieto. Lo pendiente sigue cuando vuelvas. */
    fun pausar() { leyendo?.cancel(); trabajos.values.forEach { it.cancel() }; trabajos.clear(); escribe.clear(); cede.clear() }
    /** Con la app cerrada: termina lo que quedó pendiente en la plática abierta. */
    suspend fun ponerseAlDia() { if (platica.pendiente && !platica.detenida) { fallos.remove(platica.id); contestar(platica.id) }; trabajos.values.toList().forEach { it.join() } }

    private fun cuerpo(p: Platica, leer: Boolean = false) = buildJsonObject {
        val l = p.lineas.filter { !it.ayuda }
        putJsonArray("mensajes") { l.drop(Fame.sobran(l.size, 120)).forEach { addJsonObject { put("role", if (it.mio) "user" else "assistant"); put("text", it.texto.take(LARGO)) } } }
        putJsonArray("saber") { cuaderno.saber.takeLast(CABEN).forEach { add(it.texto.take(300)) } }
        if (cuaderno.como.isNotEmpty()) put("como", cuaderno.como.take(1_000))
        nombre().trim().take(40).let { if (it.isNotEmpty()) put("nombre", it) }
        put("zona", TimeZone.getDefault().id); if (leer) put("leer", true)
    }

    private fun contestar(id: String) {
        if (trabajos[id]?.isActive == true || !de(id).pendiente) return
        leyendo?.cancel(); escribe[id] = ""
        val j = alcance.launch(start = CoroutineStart.LAZY) {
            val este = coroutineContext[Job]
            fun mio() = trabajos[id] === este // si ya hay otro en su lugar, lo de este no cuenta
            try {
                val r = turno.withLock { pedir(cuerpo(de(id)), { x -> if (mio()) { cede.remove(id); escribe[id] = escribe[id].orEmpty() + x } }, { if (mio()) { escribe[id] = ""; cede[id] = true } }) }
                val t = r["texto"]?.jsonPrimitive?.content.orEmpty(); if (t.isEmpty()) throw Fallo("No pude contestar esta vez.", 502)
                val a = System.currentTimeMillis()
                cambiar(id) { p -> p.copy(lineas = p.lineas + Linea(nuevoId(), false, t, a) + if (r["aviso"]?.jsonPrimitive?.content == "crisis" && p.lineas.lastOrNull()?.ayuda != true) listOf(Linea(nuevoId(), false, "", a, ayuda = true)) else emptyList()) }
                alTerminar(id, t)
            } catch (e: CancellationException) { throw e } catch (e: Fallo) { fallos[id] = e
            } finally { if (mio()) { escribe.remove(id); cede.remove(id); trabajos.remove(id) } }
        }
        trabajos[id] = j; j.start()
    }

    // ------------------------------------------------ lo que sabe y cómo trabaja
    /** false si no se puede guardar. */
    fun saber(t: String, dePareja: Boolean = false): Boolean {
        val x = t.trim().replace(Regex("\\s+"), " ").take(300); if (x.length < 3 || motor.revisar(x).bloqueado || cuaderno.saber.size >= CABEN) return false
        if (cuaderno.saber.none { Motor.doblar(it.texto) == Motor.doblar(x) }) anotar { it.copy(saber = it.saber + Nota(x, System.currentTimeMillis(), dePareja)) }
        return true
    }
    fun corregir(n: Nota, t: String): Boolean { val x = t.trim().take(300); if (x.length < 3 || motor.revisar(x).bloqueado) return false; anotar { c -> c.copy(saber = c.saber.map { if (it == n) it.copy(texto = x) else it }) }; return true }
    fun olvidar(n: Nota) = anotar { it.copy(saber = it.saber - n) }
    fun como(t: String): Boolean { val x = t.trim().take(1_000); if (motor.revisar(x).bloqueado) return false; anotar { it.copy(como = x) }; return true }

    fun borrarTodo() { pausar(); cuaderno = Cuaderno(); platica = Platica(nuevoId()); fallos.clear() }

    companion object {
        /** Letras por mensaje. Es lo que acepta el servidor. */
        const val LARGO = 6_000
        const val CABEN = 60
        const val SIN_AGENTE = "Tu servidor todavía no trae el modo agente. Se actualiza solo en la madrugada, o reinícialo."
        /** El primer renglón, cortado en palabra. */
        fun titulo(t: String): String { val x = t.lineSequence().first { it.isNotBlank() }.trim(); return if (x.length <= 44) x else x.take(44).substringBeforeLast(' ').trimEnd(',', '.', ':', ';', '¿', '¡') + "…" }
    }
}
