package mx.fame.app.nucleo

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer

/** Un archivo JSON por conversación y uno para lo demás. Se escribe completo en uno temporal y se cambia de golpe: un corte de luz no deja nada a medias. */
class Almacen(private val dir: File, private val alcance: CoroutineScope) {
    private val pendientes = ConcurrentHashMap<String, Job>()
    private val ultimos = ConcurrentHashMap<String, () -> String>()
    private val chats get() = File(dir, "chats").apply { mkdirs() }
    val fotos get() = File(dir, "fotos").apply { mkdirs() }
    val voz get() = File(dir, "voz").apply { mkdirs() }

    private fun escribir(f: File, t: String) {
        val tmp = File(f.path + ".tmp")
        tmp.outputStream().use { it.write(t.toByteArray()); it.fd.sync() }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    /** Fotos que solo salen en lo que se guardó aparte. Se buscan por nombre, para no borrarlas al limpiar. */
    fun fotosApartadas(abiertos: Set<String>): Set<String> {
        val t = (listOf(File(dir, "vida-con-todos.json")) + chats.listFiles().orEmpty().filter { it.name.endsWith(".json") && it.name.removeSuffix(".json") !in abiertos }).filter { it.exists() }.map { it.readText() }
        return if (t.isEmpty()) emptySet() else fotos.list().orEmpty().filterTo(HashSet()) { n -> t.any { n.removeSuffix(".webp") in it } }
    }

    private fun <T> leer(f: File, s: KSerializer<T>): T? {
        if (!f.exists()) return null
        return try { Motor.JSON.decodeFromString(s, f.readText()) } catch (e: Exception) { f.copyTo(File(f.path + ".roto"), overwrite = true); null }
    }

    fun vida() = leer(File(dir, "vida.json"), Vida.serializer())
    /** Copia completa de antes de dejar solo a Lía, por si un día vuelven los demás. Sus chats se quedan en su carpeta, sin abrirse. */
    fun apartar(v: Vida) { val f = File(dir, "vida-con-todos.json"); if (!f.exists()) escribir(f, Motor.JSON.encodeToString(Vida.serializer(), v)) }
    fun chats(): List<Chat> = chats.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { leer(it, Chat.serializer()) }

    /** Junta los cambios seguidos en una sola escritura. */
    private fun luego(f: File, texto: () -> String) {
        ultimos[f.path] = texto
        pendientes.compute(f.path) { _, j -> if (j?.isActive == true) j else alcance.launch(Dispatchers.IO) { delay(150); pendientes.remove(f.path); volcar(f.path) } }
    }
    // La salida inmediata espera también la escritura que ya está en curso.
    @Synchronized private fun volcar(ruta: String) {
        ultimos.remove(ruta)?.let { escribir(File(ruta), it()) }
    }

    fun guardar(v: Vida) = luego(File(dir, "vida.json")) { Motor.JSON.encodeToString(Vida.serializer(), v) }
    fun guardar(c: Chat) = luego(File(chats, c.id + ".json")) { Motor.JSON.encodeToString(Chat.serializer(), c) }
    fun borrarChat(id: String) { val f = File(chats, "$id.json"); ultimos.remove(f.path); synchronized(this) { f.delete() } }

    // LÍA AGENTE tiene su propia carpeta: lo suyo no se mezcla con los chats.
    private val agente get() = File(dir, "agente").apply { mkdirs() }
    val delAgente = File(dir, "agente")
    private val platicas get() = File(agente, "platicas").apply { mkdirs() }
    fun cuaderno() = leer(File(agente, "agente.json"), Cuaderno.serializer())
    fun platica(id: String) = File(platicas, "$id.json").let { f -> ultimos[f.path]?.let { volcar(f.path) }; leer(f, Platica.serializer()) }
    fun guardar(c: Cuaderno) = luego(File(agente, "agente.json")) { Motor.JSON.encodeToString(Cuaderno.serializer(), c) }
    fun guardar(p: Platica) = luego(File(platicas, p.id + ".json")) { Motor.JSON.encodeToString(Platica.serializer(), p) }
    fun borrarPlatica(id: String) { val f = File(platicas, "$id.json"); ultimos.remove(f.path); synchronized(this) { f.delete() } }

    /** Al salir de la app, asegura los cambios pendientes. */
    @Synchronized fun yaMismo() = ultimos.keys.toList().forEach(::volcar)
    fun ocupado() = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
    fun borrarTodo() { ultimos.clear(); synchronized(this) { File(dir, "chats").deleteRecursively(); File(dir, "fotos").deleteRecursively(); File(dir, "agente").deleteRecursively(); File(dir, "vida.json").delete(); File(dir, "vida-con-todos.json").delete() } }
}
