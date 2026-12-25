package mx.fame.app.nucleo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Estado de toda la app. Vive en el hilo principal; la red y el disco trabajan aparte. */
class Fame(val motor: Motor, dir: File, private val alcance: CoroutineScope, donde: String, primeras: String? = null) {
    val almacen = Almacen(dir, alcance)
    var vida by mutableStateOf(almacen.vida() ?: Vida())
        private set
    val chats = mutableStateMapOf<String, Chat>().apply { almacen.chats().forEach { put(it.id, it) } }
    private val servidor = Servidor(donde, { vida.conexion }, { c -> alcance.launch { if (vida.conexion != c) cambiar { it.copy(conexion = c) } } })

    /** Chat → quién está escribiendo. Solo mientras el servidor genera de verdad. */
    val escribiendo = mutableStateMapOf<String, String>()
    val conectando = mutableStateMapOf<String, Boolean>()
    val fallos = mutableStateMapOf<String, String>()
    val celebraciones = mutableStateListOf<Social.Hito>()
    var ahora by mutableLongStateOf(System.currentTimeMillis())
    var abierto: String? = null
    var alLlegar: (Chat, Mensaje) -> Unit = { _, _ -> }
    /** Cambió lo programado: hay que mover la alarma. */
    var alProgramar: () -> Unit = {}
    var alAbrir: (String) -> Unit = {}
    private val trabajos = HashMap<String, Job>()

    val personajes get() = motor.personajes

    @kotlinx.serialization.Serializable private data class Primera(val de: String, val texto: String)
    init {
        // El feed nace con publicaciones que el mismo motor escribió antes; no llevan hora ni cifras.
        if (primeras != null) runCatching { Motor.JSON.decodeFromString<List<Primera>>(primeras) }.getOrNull()?.let { l ->
            val todas = l.mapIndexed { i, x -> Publicacion("0-$i", x.de, x.texto, 0) }
            vida = vida.copy(publicaciones = if (vida.publicaciones.isEmpty()) todas else vida.publicaciones.map { p -> todas.find { it.id == p.id && it.de == p.de }?.let { p.copy(texto = it.texto) } ?: p })
        }
    }
    private fun nuevoId() = UUID.randomUUID().toString().take(13)

    fun cambiar(f: (Vida) -> Vida) { vida = f(vida); almacen.guardar(vida) }
    fun ajustar(f: (Ajustes) -> Ajustes) = cambiar { it.copy(ajustes = f(it.ajustes)) }

    fun chat(id: String): Chat = chats[id] ?: Chat(id, listOf(id))
    fun cambiarChat(id: String, f: (Chat) -> Chat) { val c = f(chat(id)); chats[id] = c; almacen.guardar(c) }

    fun nombre(de: String) = if (de == YO) vida.perfil.nombre else motor.personaje(de).name
    fun titulo(c: Chat) = c.nombre ?: motor.personaje(c.id).name

    // ---------------------------------------------------------------- conversaciones
    fun abrir(id: String) { abierto = id; alAbrir(id); if (chat(id).sinLeer > 0) cambiarChat(id) { it.copy(sinLeer = 0) }; if (pendientes(chat(id)).isNotEmpty() && fallos[id] == null) contestar(id) }
    fun cerrar(id: String) { if (abierto == id) abierto = null }

    /** Devuelve false si el contenido no está permitido (y no se envía). */
    fun enviar(id: String, texto: String, fotos: List<String> = emptyList(), responde: String? = null): Boolean {
        val t = texto.trim()
        val r = motor.revisar(t)
        val ahora = System.currentTimeMillis()
        if (r.bloqueado) { cambiarChat(id) { it.copy(mensajes = it.mensajes + Mensaje(nuevoId(), AVISO, "Ese contenido no está permitido y no se envió.", ahora)) }; return false }
        cambiarChat(id) { c ->
            val nuevos = buildList {
                add(Mensaje(nuevoId(), YO, t, ahora, fotos, responde, estado = Estado.ENVIANDO))
                if ("crisis" in r.marcas) add(Mensaje(nuevoId(), AYUDA, "", ahora)) // antes que la respuesta: el modelo tarda
            }
            c.copy(mensajes = c.mensajes + nuevos, recuerdos = c.recuerdos + listOfNotNull(motor.recordar(t, ahora)).filter { m -> c.recuerdos.none { it.text == m.text } }, borrador = "", archivado = false)
        }
        fallos.remove(id)
        contestar(id)
        return true
    }

    fun reintentar(id: String) { fallos.remove(id); contestar(id) }

    private fun pendientes(c: Chat) = c.mensajes.filter { it.mio && it.estado < Estado.LEIDO }

    /** Lo que se manda al servidor. No recibe imágenes, así que se le dice con palabras que hubo fotos. */
    fun turnos(c: Chat, para: String): List<Servidor.Turno> = c.mensajes.filter { !it.esAviso }.sortedBy { it.mio && it.estado < Estado.LEIDO }.map { m -> // lo pendiente, al final
        val cita = m.responde?.let { r -> c.mensajes.find { it.id == r } }?.let { "(sobre «${it.texto.take(80)}») " } ?: ""
        val fotos = when (m.fotos.size) { 0 -> ""; 1 -> "(te mandé una foto, pero no puedes verla) "; else -> "(te mandé ${m.fotos.size} fotos, pero no puedes verlas) " }
        val texto = when { m.de == para -> m.texto; m.mio && !c.esGrupo -> cita + fotos + m.texto; else -> "${nombre(m.de).ifEmpty { "Alguien" }}: $cita$fotos${m.texto}" }
        Servidor.Turno(if (m.de == para) "character" else "user", texto.trim().take(1_200), m.a)
    }

    private fun quienes(c: Chat, mios: List<Mensaje>): List<String> {
        if (!c.esGrupo) return listOf(c.id)
        val t = Motor.doblar(mios.joinToString(" ") { it.texto })
        val citados = mios.mapNotNull { m -> c.mensajes.find { it.id == m.responde }?.de }.filter { it != YO }
        val nombrados = c.miembros.filter { Regex("\\b${Motor.doblar(nombre(it))}\\b").containsMatchIn(t) }
        (nombrados + citados).distinct().ifEmpty { null }?.let { return it }
        if (c.soloSiMenciono) return emptyList()
        // Contesta primero quien lleva más tiempo callado; a veces se suma alguien más.
        val orden = c.miembros.sortedBy { s -> c.mensajes.indexOfLast { it.de == s } }
        return orden.take(if (Random.nextInt(10) < 4) 2 else 1)
    }

    private fun contestar(id: String) {
        if (trabajos[id]?.isActive == true) return
        trabajos[id] = alcance.launch {
            try {
                delay(500) // si manda varios seguidos, se contesta a todo junto
                val mios = pendientes(chat(id))
                if (mios.isEmpty()) return@launch
                val turno = quienes(chat(id), mios)
                conectando[id] = true
                if (turno.isEmpty()) marcar(id, Estado.LEIDO)
                for (slug in turno) {
                    var burbujas: List<String>
                    var vueltas = 0
                    var c: Chat
                    var antes: Int
                    do { // si escribe más mientras el personaje piensa, se contesta a todo junto
                        c = chat(id)
                        antes = c.mensajes.count { it.mio }
                        burbujas = servidor.responder(slug, vida.perfil.nombre, c.recuerdos, turnos(c, slug)) {
                            conectando.remove(id); marcar(id, Estado.ENVIADO); escribiendo[id] = slug
                        }
                    } while (!c.esGrupo && chat(id).mensajes.count { it.mio } != antes && ++vueltas < 3)
                    marcar(id, Estado.LEIDO)
                    for ((i, t) in burbujas.withIndex()) {
                        if (i > 0) { escribiendo[id] = slug; delay(minOf(2_200L, 450L + t.length * 30)) }
                        escribiendo.remove(id)
                        val m = Mensaje(nuevoId(), slug, t, System.currentTimeMillis())
                        val lejos = abierto != id
                        cambiarChat(id) { it.copy(mensajes = it.mensajes + m, sinLeer = if (lejos) it.sinLeer + 1 else 0) }
                        alLlegar(chat(id), m)
                    }
                }
            } catch (e: CancellationException) { throw e } catch (e: Fallo) {
                fallos[id] = e.message!!
            } finally { conectando.remove(id); escribiendo.remove(id) }
            revisarHitos()
        }.also { j -> j.invokeOnCompletion { alcance.launch { if (chats[id] != null && fallos[id] == null && pendientes(chat(id)).isNotEmpty()) contestar(id) } } }
    }

    fun sinContestar() = chats.values.filter { pendientes(it).isNotEmpty() }.map { it.id }

    /** Desde segundo plano: intenta otra vez lo que quedó sin respuesta y espera a que termine. */
    suspend fun ponerseAlDia() { sinContestar().forEach { reintentar(it) }; trabajos.values.toList().forEach { it.join() } }

    /** Le toca escribir primero solo si ya platican, es de día, está despierta, hubo un rato de silencio y no dejó ya dos mensajes sin respuesta. */
    fun leTocaEscribir(p: Personaje, t: Long): Boolean {
        val c = chats[p.slug] ?: return false
        val u = c.ultimo ?: return false
        if (!p.pareja || !vida.adulto || !vida.ajustes.escribePrimero || c.silenciado || trabajos[p.slug]?.isActive == true) return false
        if (c.mensajes.none { it.mio } || u.mio || t - u.a < SILENCIO || motor.bloque(p, t)?.kind == "sleep") return false
        if (java.util.Calendar.getInstance().apply { timeInMillis = t }[java.util.Calendar.HOUR_OF_DAY] !in 9..22) return false
        if (c.mensajes.any { it.mio && t - it.a < 86_400_000 && motor.crisis(it.texto) }) return false
        val solos = c.mensajes.takeLastWhile { !it.mio }.filter { !it.esAviso }
        return solos.zipWithNext().count { (a, b) -> b.a - a.a > SILENCIO / 2 } < 2 // su respuesta y dos veces más; después espera
    }

    /** Un mensaje que el modelo escribe de verdad. Si el servidor descansa no llega nada y se intenta más tarde. */
    suspend fun escribirPrimero(t: Long = System.currentTimeMillis()): Boolean {
        val p = personajes.firstOrNull { leTocaEscribir(it, t) } ?: return false
        if (vida.escribeEn == 0L) cambiar { it.copy(escribeEn = t + Random.nextLong(0, 90) * 60_000) }
        if (t < vida.escribeEn) return false
        val antes = chat(p.slug)
        val j = alcance.launch {
            val l = try { servidor.responder(p.slug, vida.perfil.nombre, antes.recuerdos, turnos(antes, p.slug), primero = true) } catch (e: Fallo) { return@launch }
            if (chat(p.slug).mensajes.size != antes.mensajes.size) return@launch // le escribiste mientras tanto: contesta a eso
            cambiar { it.copy(escribeEn = System.currentTimeMillis() + Random.nextLong(150, 330) * 60_000) }
            for (x in l) { val m = Mensaje(nuevoId(), p.slug, x, System.currentTimeMillis()); cambiarChat(p.slug) { it.copy(mensajes = it.mensajes + m, sinLeer = if (abierto != p.slug) it.sinLeer + 1 else 0) }; alLlegar(chat(p.slug), m) }
        }
        trabajos[p.slug] = j; j.join()
        if (pendientes(chat(p.slug)).isNotEmpty()) contestar(p.slug)
        return chat(p.slug).mensajes.size > antes.mensajes.size
    }

    private fun marcar(id: String, e: Estado) = cambiarChat(id) { c -> c.copy(mensajes = c.mensajes.map { if (it.mio && it.estado < e) it.copy(estado = e) else it }) }

    fun editarMensaje(id: String, m: String, f: (Mensaje) -> Mensaje) = cambiarChat(id) { c -> c.copy(mensajes = c.mensajes.map { if (it.id == m) f(it) else it }) }
    fun borrarMensajes(id: String, ids: Set<String>) = cambiarChat(id) { c -> c.copy(mensajes = c.mensajes.filter { it.id !in ids }, mensajeFijado = c.mensajeFijado?.takeIf { it !in ids }) }
    /** Vacía la conversación y lo que recordaba de ella. */
    fun vaciar(id: String) { trabajos[id]?.cancel(); fallos.remove(id); if (chat(id).esGrupo) cambiarChat(id) { it.copy(mensajes = emptyList(), recuerdos = emptyList()) } else { chats.remove(id); almacen.borrarChat(id) } }
    fun borrarGrupo(id: String) { trabajos[id]?.cancel(); chats.remove(id); almacen.borrarChat(id) }

    fun crearGrupo(nombre: String, descripcion: String, foto: String?, miembros: List<String>, soloSiMenciono: Boolean): String {
        val id = "g-" + nuevoId()
        cambiarChat(id) { Chat(id, miembros, nombre.trim(), descripcion.trim(), foto, listOf(Mensaje(nuevoId(), AVISO, "Creaste el grupo", System.currentTimeMillis())), soloSiMenciono = soloSiMenciono) }
        revisarHitos()
        return id
    }

    // ---------------------------------------------------------------- feed: lo escriben los personajes con el mismo motor
    var generando by mutableStateOf<String?>(null)
        private set
    var falloFeed by mutableStateOf<String?>(null)

    /** Pide una publicación nueva a quien lleva más tiempo sin publicar. */
    fun pedirPublicacion() {
        if (generando != null) return
        val slug = personajes.map { it.slug }.shuffled().minBy { s -> vida.publicaciones.filter { it.de == s }.maxOfOrNull { it.a } ?: 0 }
        generando = slug; falloFeed = null
        alcance.launch {
            try {
                val previas = vida.publicaciones.filter { it.de == slug }.take(3).joinToString(" ") { "«${it.texto.take(90)}»" }
                val t = servidor.responder(slug, "", emptyList(), listOf(Servidor.Turno("user", PIDE_PUBLICACION + if (previas.isEmpty()) "" else " No repitas lo que ya publicaste: $previas", System.currentTimeMillis())))
                val id = nuevoId()
                val p = Publicacion(id, slug, t.joinToString(" "), System.currentTimeMillis(), potencial = Social.potencial(id, Social.seguidoresDe(slug, vida, ahora) / 9, 0, t.first()))
                cambiar { it.copy(publicaciones = (listOf(p) + it.publicaciones).take(400)) }
            } catch (e: Fallo) { falloFeed = e.message } finally { generando = null }
        }
    }

    /** Si el feed está viejo, pide una publicación. No insiste mientras el servidor descansa. */
    fun refrescarSiHaceFalta() {
        val u = vida.publicaciones.filter { it.de != YO }.maxOfOrNull { it.a } ?: 0
        if (vida.adulto && falloFeed == null && System.currentTimeMillis() - u > 2 * 3_600_000) pedirPublicacion()
    }

    sealed interface Publicado { data class Si(val id: String) : Publicado; data object No : Publicado; data object Ayuda : Publicado }

    fun publicar(texto: String, fotos: List<String>, historia: Boolean): Publicado {
        val r = motor.revisar(texto)
        if (r.bloqueado || "sexual" in r.marcas) return Publicado.No
        if ("crisis" in r.marcas) return Publicado.Ayuda
        val id = nuevoId()
        val t = System.currentTimeMillis()
        cambiar { v -> v.copy(publicaciones = listOf(Publicacion(id, YO, texto.trim(), t, fotos, historia, potencial = if (historia) 0 else Social.potencial(id, Social.seguidores(v, t), fotos.size, texto))) + v.publicaciones) }
        revisarHitos()
        if (!historia) alcance.launch { personajes.map { it.slug }.shuffled().take(2).forEach { comentar(id, it) } }
        return Publicado.Si(id)
    }

    // ---------------------------------------------------------------- publicaciones programadas en el perfil de un personaje
    fun programadas(slug: String) = vida.programadas.filter { it.de == slug }.sortedBy { it.a }

    fun programar(slug: String, texto: String, fotos: List<String>, a: Long): Publicado {
        val r = motor.revisar(texto)
        if (r.bloqueado || "sexual" in r.marcas) return Publicado.No
        if ("crisis" in r.marcas) return Publicado.Ayuda
        val id = nuevoId()
        cambiar { it.copy(programadas = it.programadas + Programada(id, slug, texto.trim(), fotos, a)) }
        alProgramar()
        return Publicado.Si(id)
    }
    fun desprogramar(id: String) { cambiar { v -> v.copy(programadas = v.programadas.filter { it.id != id }) }; alProgramar() }

    fun adelantar(id: String) { val t = System.currentTimeMillis(); cambiar { v -> v.copy(programadas = v.programadas.map { if (it.id == id) it.copy(a = t) else it }) }; publicarDebidas(t) }

    /** Publica lo que ya llegó a su hora, con esa hora, aunque el teléfono estuviera apagado. */
    fun publicarDebidas(t: Long = System.currentTimeMillis()): List<Publicacion> {
        val listas = vida.programadas.filter { it.a <= t }.sortedBy { it.a }
        if (listas.isEmpty()) return emptyList()
        val nuevas = listas.map { Publicacion(it.id, it.de, it.texto, it.a, it.fotos, potencial = Social.potencial(it.id, Social.seguidoresDe(it.de, vida, t) / 9, it.fotos.size, it.texto)) }
        cambiar { v -> v.copy(programadas = v.programadas - listas.toSet(), publicaciones = (nuevas.reversed() + v.publicaciones).take(400)) }
        nuevas.forEach { avisar("publicacion", "${nombre(it.de)} ${queSubio(it)}", it.de, it.id) }
        ahora = t
        alProgramar()
        return nuevas
    }
    fun queSubio(p: Publicacion) = when { p.fotos.isEmpty() -> "publicó algo nuevo"; p.fotos.all { it.esVideo } -> if (p.fotos.size == 1) "subió un video" else "subió ${p.fotos.size} videos"; p.fotos.none { it.esVideo } -> if (p.fotos.size == 1) "subió una foto" else "subió ${p.fotos.size} fotos"; else -> "subió fotos y videos" }

    /** Comentario real del personaje. Si el servidor descansa, simplemente no comenta nadie. */
    private suspend fun comentar(id: String, slug: String) {
        val p = vida.publicaciones.find { it.id == id } ?: return
        val foto = if (p.fotos.isEmpty()) "" else " (lleva ${if (p.fotos.size == 1) "una foto" else "${p.fotos.size} fotos"} que no puedes ver)"
        val que = if (p.texto.isEmpty()) "una foto que no puedes ver" else "«${p.texto.take(400)}»$foto"
        val t = try { servidor.responder(slug, vida.perfil.nombre, emptyList(), listOf(Servidor.Turno("user", "${vida.perfil.nombre} publicó en FAME: $que. Escribe tu comentario público en su publicación: una sola frase corta.", System.currentTimeMillis()))) } catch (e: Fallo) { return }
        anotar(id, slug, t.joinToString(" "))
    }

    private fun anotar(id: String, de: String, texto: String) {
        val t = System.currentTimeMillis()
        cambiar { v -> v.copy(publicaciones = v.publicaciones.map { if (it.id == id) it.copy(comentarios = it.comentarios + Comentario(de, texto, t)) else it }) }
        if (de != YO) avisar("comentario", "${nombre(de)} comentó: $texto", de, id)
    }

    /** Un comentario tuyo; si la publicación es de un personaje, te contesta. */
    var contestando by mutableStateOf<String?>(null)
        private set
    fun comentarYo(id: String, texto: String): Boolean {
        val r = motor.revisar(texto)
        if (r.bloqueado || "crisis" in r.marcas) return false
        anotar(id, YO, texto.trim())
        val p = vida.publicaciones.find { it.id == id } ?: return true
        if (p.de != YO) alcance.launch {
            contestando = id
            val hilo = listOf(Servidor.Turno("character", p.texto.ifEmpty { "(${queSubio(p)} a mi perfil)".replace("subió", "subí") }, p.a)) + vida.publicaciones.first { it.id == id }.comentarios.map { Servidor.Turno(if (it.de == p.de) "character" else "user", it.texto, it.a) }
            try { anotar(id, p.de, servidor.responder(p.de, vida.perfil.nombre, emptyList(), hilo).joinToString(" ")) } catch (_: Fallo) {} finally { contestando = null }
        }
        return true
    }

    fun publicacion(id: String, f: (Publicacion) -> Publicacion?) = cambiar { v -> v.copy(publicaciones = v.publicaciones.mapNotNull { if (it.id == id) f(it) else it }) }

    // ---------------------------------------------------------------- avisos e hitos
    fun avisar(tipo: String, texto: String, de: String? = null, ref: String? = null) = cambiar { it.copy(avisos = (listOf(Aviso(nuevoId(), tipo, texto, System.currentTimeMillis(), de, ref)) + it.avisos).take(200)) }

    /** Celebra solo lo que acaba de pasar de verdad. */
    fun revisarHitos() {
        val t = System.currentTimeMillis()
        ahora = t
        val seg = Social.seguidores(vida, t)
        val nuevos = Social.HITOS.filter { it.id !in vida.logros && it.cumple(vida, chats, seg, personajes.map { p -> p.slug }) }
        if (nuevos.isEmpty()) return
        cambiar { v -> v.copy(logros = v.logros + nuevos.associate { it.id to t }) }
        nuevos.forEach { avisar("logro", it.titulo, ref = it.id) }
        celebraciones += nuevos
    }

    fun historias(de: String): List<Publicacion> = vida.publicaciones.filter { it.de == de && (it.historia || de != YO) && ahora - it.a < 86_400_000 }

    // ---------------------------------------------------------------- apariencia: nunca toca la ficha ni los recuerdos
    fun apariencia(slug: String) = vida.apariencias[slug] ?: Apariencia()
    fun vestir(slug: String, f: (Apariencia) -> Apariencia) = cambiar { it.copy(apariencias = it.apariencias + (slug to f(it.apariencias[slug] ?: Apariencia()))) }
    fun restaurar(slug: String) = cambiar { it.copy(apariencias = it.apariencias - slug) }

    fun fotosEnUso(): Set<String> = enUso().flatMapTo(HashSet()) { if (it.esVideo) listOf(it, it.portada) else listOf(it) }
    private fun enUso(): Set<String> = buildSet {
        vida.programadas.forEach { addAll(it.fotos) }
        chats.values.forEach { c -> c.foto?.let(::add); c.mensajes.forEach { addAll(it.fotos) } }
        vida.publicaciones.forEach { addAll(it.fotos) }; vida.apariencias.values.forEach { a -> a.foto?.let(::add); a.portada?.let(::add); addAll(a.galeria) }
        vida.perfil.foto?.let(::add); vida.perfil.portada?.let(::add)
    }

    suspend fun servidorVivo() = servidor.vivo()

    fun borrarTodo() { trabajos.values.forEach { it.cancel() }; chats.clear(); fallos.clear(); almacen.borrarTodo(); vida = Vida(importado = true) }

    /** Chats de la versión anterior (0.4), que vivían en el navegador interno. */
    fun importar(viejo: Map<String, String>) {
        val j = Motor.JSON
        viejo["cfg"]?.let { t -> runCatching { j.decodeFromString<CfgVieja>(t) }.getOrNull()?.let { c -> if (vida.perfil.nombre.isEmpty()) cambiar { v -> v.copy(adulto = c.adult && !c.name.isNullOrBlank(), perfil = v.perfil.copy(nombre = c.name.orEmpty(), desde = System.currentTimeMillis())) } } }
        for ((k, t) in viejo) {
            val slug = k.removePrefix("chat:")
            if (k == slug || !motor.existe(slug) || chats[slug] != null) continue
            val c = runCatching { j.decodeFromString<ChatViejo>(t) }.getOrNull() ?: continue
            val contestados = c.messages.indexOfLast { it.role == "character" } // lo que quedó sin respuesta se contesta al abrir el chat
            cambiarChat(slug) { x -> x.copy(recuerdos = c.memories, mensajes = c.messages.mapIndexed { i, m -> Mensaje(nuevoId(), when { m.role == "user" -> YO; m.role == "character" -> slug; m.kind == "ayuda" -> AYUDA; else -> AVISO }, m.text, m.at, estado = if (m.role == "user" && i > contestados) Estado.ENVIANDO else Estado.LEIDO) }) }
        }
        cambiar { it.copy(importado = true) }
    }

    @kotlinx.serialization.Serializable private data class CfgVieja(val adult: Boolean = false, val name: String? = null)
    @kotlinx.serialization.Serializable private data class MensajeViejo(val role: String, val text: String = "", val at: Long = 0, val kind: String? = null)
    @kotlinx.serialization.Serializable private data class ChatViejo(val messages: List<MensajeViejo> = emptyList(), val memories: List<Recuerdo> = emptyList())

    companion object {
        const val SILENCIO = 90 * 60_000L
        val String.esVideo get() = endsWith(".mp4")
        val String.portada get() = "$this.webp"
        const val PIDE_PUBLICACION = "Escribe el texto de tu próxima publicación en FAME: una o dos frases sobre algo concreto de tu día de hoy, para todos tus seguidores. Solo el texto, sin saludarme ni preguntarme nada."
    }
}
