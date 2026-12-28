package mx.fame.app.nucleo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.map
import mx.fame.app.lia.*

const val LIA = "mia"

/**
 * Estado de toda la app. Vive en el hilo principal; la red y el disco trabajan aparte.
 * [soloLia]: los demás personajes, los grupos y la red de IA están apagados. Su código y sus datos se conservan, pero nada de eso se ve ni le pide nada al servidor.
 */
class Fame(val motor: Motor, dir: File, private val alcance: CoroutineScope, donde: String, primeras: String? = null, val soloLia: Boolean = true) {
    val almacen = Almacen(dir, alcance)
    var vida by mutableStateOf(almacen.vida() ?: Vida())
        private set
    val chats = mutableStateMapOf<String, Chat>().apply { almacen.chats().forEach { if (!soloLia || it.id == LIA) put(it.id, it) } }
    private val servidor = Servidor(donde, { vida.conexion }, { c -> alcance.launch { if (vida.conexion != c) cambiar { it.copy(conexion = c) } } }, { vida.pase }, { vida.servidor })
    /** Quien hace el audio de una frase: siempre la voz de Lía, en el servidor. Las pruebas ponen una de mentira. */
    internal var hacerVoz: suspend (String, Int, String, Boolean, String, String, Int) -> ByteArray = servidor::audio
    internal var seguirVoz: suspend (String, Int, String, Boolean, String, Int, (ByteArray) -> Unit) -> Unit = servidor::audioSeguido
    val red = Red(servidor::red, alcance) { vida.perfil.nombre }
    var llaves = Llaves(servidor::llaves, servidor::conexion)
    /** LÍA AGENTE. Va aparte de todo lo de aquí: ni lee ni escribe los chats, los recuerdos o el ánimo de Lía. */
    val agente by lazy { Agente(almacen, alcance, motor, { vida.perfil.nombre }, { investigador }, { correr(it) }) { c, alLlegar -> mandarAgente(c, alLlegar) }.also { it.alProgramar = { alProgramar() } } }
    internal var mandarAgente: suspend (kotlinx.serialization.json.JsonObject, (kotlinx.serialization.json.JsonObject) -> Unit) -> kotlinx.serialization.json.JsonObject = servidor::agente
    /** Corre un programa encerrado y devuelve lo que imprimió. Lo pone la app; en las pruebas no hay. */
    var correr: suspend (String) -> String = { "Error: este teléfono no puede correr programas." }
    /** El servidor es privado y atiende a otro teléfono. Se arregla con la clave. */
    var ajeno by mutableStateOf(false); private set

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
    /** El oído del teléfono. Lo pone la app; en las pruebas no hay. */
    var oido: Oido? = null
    /** Convierte un archivo en lo que se le enseña al modelo: una foto, o cuatro momentos de un video. La pone la app. */
    var ojos: (suspend (String) -> List<String>)? = null
    /** Chat → está viendo lo que mandaste. */
    val mirando = mutableStateMapOf<String, Boolean>()
    /** Está grabando un audio largo. */
    val grabando = mutableStateMapOf<String, Boolean>()
    /** El servidor aún no sabe ver. Se vuelve a intentar a los diez minutos. */
    var sinVista by mutableStateOf(false); private set
    private var sinVistaDesde = 0L
    var investigador = Investigador()
    /** Chat → lo que pediste y falta confirmar. */
    val propuestas = mutableStateMapOf<String, Propuesta>()
    /** Chat → qué está haciendo la app en este momento. */
    val haciendo = mutableStateMapOf<String, String>()

    val personajes = if (soloLia) motor.personajes.filter { it.slug == LIA } else motor.personajes

    @kotlinx.serialization.Serializable private data class Primera(val de: String, val texto: String)
    init {
        motor.deLaRed = { slug -> if (slug.esDeRed) (vida.conocidos[slug] ?: Conocido("Alguien de la red")).let { c -> Personaje(slug, c.nombre, c.edad, c.ciudad, c.oficio.ifEmpty { "personaje de la red" }, c.bio, c.tz, listOf(Bloque((0..6).toList(), hora(c.duerme), hora(c.despierta), "descansando", "sleep"), Bloque((0..6).toList(), hora(c.despierta), hora(c.duerme), "en la red", "free"))) } else null }
        if (soloLia && !vida.soloLia) { if (vida.adulto) almacen.apartar(vida); cambiar { it.soloDeLia() } }
        if (vida.pase.isEmpty()) cambiar { it.copy(pase = nuevoPase()) }
        // Quien venía con los ajustes de fábrica recibe la iniciativa nueva; lo que alguien eligió a mano se respeta.
        if (!vida.masIniciativa) cambiar { v -> val i = v.ajustes.iniciativa; v.copy(masIniciativa = true, ajustes = v.ajustes.copy(iniciativa = if (i.alDia == 4 && i.motivos == setOf("dia", "platica", "planes", "carino")) i.copy(alDia = Iniciativa().alDia, motivos = Iniciativa.MOTIVOS) else i)) }
        // El feed nace con publicaciones que el mismo motor escribió antes; no llevan hora ni cifras.
        if (primeras != null) runCatching { Motor.JSON.decodeFromString<List<Primera>>(primeras) }.getOrNull()?.let { l ->
            val todas = l.mapIndexed { i, x -> Publicacion("0-$i", x.de, x.texto, 0) }.filter { p -> personajes.any { it.slug == p.de } }
            vida = vida.copy(publicaciones = if (vida.publicaciones.isEmpty()) todas else vida.publicaciones.map { p -> todas.find { it.id == p.id && it.de == p.de }?.let { p.copy(texto = it.texto) } ?: p })
        }
    }
    private fun Vida.soloDeLia(): Vida {
        fun va(de: String?) = de == null || de == YO || de == LIA
        return copy(soloLia = true, publicaciones = publicaciones.filter { va(it.de) }.map { p -> p.copy(comentarios = p.comentarios.filter { va(it.de) }) }, programadas = programadas.filter { va(it.de) },
            avisos = avisos.filter { va(it.de) && it.tipo != "red" }, citas = citas.filter { va(it.de) }, entrante = entrante?.takeIf { va(it.personaje) }, siguiendo = siguiendo.filterTo(HashSet()) { va(it) },
            fans = fans.filterKeys { it.endsWith(":$LIA") }, conocidos = emptyMap())
    }
    private fun hora(h: Int) = "%02d:00".format(h % 24)
    private fun nuevoId() = UUID.randomUUID().toString().take(13)

    fun cambiar(f: (Vida) -> Vida) { vida = f(vida); almacen.guardar(vida) }
    fun ajustar(f: (Ajustes) -> Ajustes) = cambiar { it.copy(ajustes = f(it.ajustes)) }

    fun chat(id: String): Chat = chats[id] ?: Chat(id, listOf(id))
    fun cambiarChat(id: String, f: (Chat) -> Chat) { if (soloLia && id != LIA) return; val c = f(chat(id)); chats[id] = c; almacen.guardar(c) }

    fun nombre(de: String) = if (de == YO) vida.perfil.nombre else motor.personaje(de).name
    fun titulo(c: Chat) = c.nombre ?: motor.personaje(c.id).name

    // ---------------------------------------------------------------- los dos modos
    /** Uno a la vez. Con LÍA AGENTE, Lía no te escribe ni te llama por su cuenta; lo que tú le pediste a una hora sí llega. */
    fun usar(m: Modo) {
        if (vida.modo == m) return
        cambiar { it.copy(modo = m) }; callarLectura(); pararNota()
        if (m == Modo.PAREJA) { agente.pausar(); calentar(LIA) }
    }
    private val quieta get() = vida.modo == Modo.AGENTE

    /** Usa otro servidor tuyo, o el de fábrica con null. Los chats y la memoria viven en el teléfono: no se mueven. */
    suspend fun conocerServidor(url: String) = servidor.conocer(url)
    fun cambiarServidor(o: OtroServidor?) { cambiar { it.copy(servidor = o, conexion = null) }; servidor.olvidar(); ajeno = false; red.ajeno = false; fallos.clear(); agente.fallos.clear() }

    // ---------------------------------------------------------------- conversaciones
    private var avisado = 0L
    /** Vas a escribir: el servidor suelta lo que estuviera haciendo la red de IA para contestarte sin esperas. */
    fun preparar() { val t = System.currentTimeMillis(); if (t - avisado < 90_000) return; avisado = t; alcance.launch { runCatching { servidor.vivo() } } }
    fun abrir(id: String) { abierto = id; alAbrir(id); preparar(); calentar(id); if (chat(id).sinLeer > 0) cambiarChat(id) { it.copy(sinLeer = 0) }; if (pendientes(chat(id)).isNotEmpty() && fallos[id] == null) contestar(id) }
    fun cerrar(id: String) { if (abierto == id) abierto = null }

    /** Devuelve false si el contenido no está permitido (y no se envía). */
    fun enviar(id: String, texto: String, fotos: List<String> = emptyList(), responde: String? = null): Boolean {
        val t = texto.trim()
        val r = motor.revisar(t)
        val ahora = System.currentTimeMillis()
        val pareja = esPareja(id)
        if ("minor_signal" in r.marcas && vida.clave.isNotEmpty()) apagarIntimo()
        if (r.bloqueado) { cambiarChat(id) { it.copy(mensajes = it.mensajes + Mensaje(nuevoId(), AVISO, "Ese contenido no está permitido y no se envió.", ahora)) }; return false }
        volvio()
        val citada = if (fotos.isEmpty() && "crisis" !in r.marcas) citar(id, t, ahora) else null
        if (vida.adulto && !chat(id).esGrupo && motor.existe(id) && fotos.isEmpty() && enLlamada == null && t.length <= 300 &&
            r.marcas.isEmpty() && citada == null && Llamadas.pide(t)) {
            cambiarChat(id) { it.copy(mensajes = it.mensajes + Mensaje(nuevoId(), YO, t, ahora, responde = responde),
                borrador = "", archivado = false) }
            timbrar(id, true)
            return true
        }
        val propone = if (pareja && "crisis" !in r.marcas && citada == null) Planeador.detectar(t, ahora, chat(id).recuerdos)?.takeIf { permiso(it.que) != Permiso.NUNCA } else null
        cambiarChat(id) { c ->
            val nuevos = buildList {
                add(Mensaje(nuevoId(), YO, t, ahora, fotos, responde, estado = Estado.ENVIANDO))
                if ("crisis" in r.marcas) add(Mensaje(nuevoId(), AYUDA, "", ahora)) // antes que la respuesta: el modelo tarda
                if (!citada.isNullOrEmpty()) add(Mensaje(nuevoId(), AVISO, citada, ahora))
            }
            val nuevo = if (propone == null) motor.recordar(t, ahora)?.let(Memoria::preparar) else null
            c.copy(mensajes = c.mensajes + nuevos, recuerdos = if (nuevo == null) c.recuerdos else Memoria.sumar(c.recuerdos, nuevo), borrador = "", archivado = false,
                animo = if (pareja) Emociones.sentir(c.animo ?: Animo(), t, r.marcas, vida.ajustes.trato.celos, ahora, c.ultimo?.a ?: 0) else c.animo)
        }
        if (propone != null) { propuestas[id] = propone; if (permiso(propone.que) == Permiso.SOLO) confirmar(id) } else if (haciendo[id] == null) propuestas.remove(id)
        fallos.remove(id)
        contestar(id)
        return true
    }

    private var intentoSolo = 0L
    /** Con la app abierta, vuelve a pedir cada 30 segundos lo que no salió porque el servidor no contestaba. */
    fun reintentarSolo(t: Long = System.currentTimeMillis()) { if (ajeno || t - intentoSolo < 30_000) return; intentoSolo = t; sinContestar().filter { fallos[it] == Servidor.DESCANSAN }.forEach(::reintentar) }
    fun reintentar(id: String) { fallos.remove(id); contestar(id) }

    private fun pendientes(c: Chat) = c.mensajes.filter { it.mio && it.estado < Estado.LEIDO }

    /** Mira lo que falte, una sola vez por archivo. Si el servidor no puede ver, se sigue sin eso. */
    private suspend fun mirar(archivos: List<String>) {
        val o = ojos ?: return
        for (a in archivos.take(MIRA)) {
            if (sinVista && System.currentTimeMillis() - sinVistaDesde < 600_000) return; if (a in vida.miradas) continue
            val l = o(a); if (l.isEmpty()) continue
            val m = try { servidor.ver(l, a.esVideo).let { it.copy(seVe = it.seVe.take(330)) } } catch (e: Fallo) { when (e.codigo) { 422 -> Mirada(prohibida = true); 404, 501 -> { sinVista = true; sinVistaDesde = System.currentTimeMillis(); return }; 400, 502 -> continue; else -> throw e } }
            sinVista = false; cambiar { it.copy(miradas = it.miradas + (a to m)) }
        }
    }
    /** Lo que ya vio de estos archivos, junto; null si no ha visto ninguno. */
    fun visto(archivos: List<String>): Mirada? {
        val l = archivos.take(MIRA).mapNotNull { a -> vida.miradas[a]?.takeIf { !it.prohibida }?.let { a to it } }; if (l.isEmpty()) return null
        val videos = archivos.count { it.esVideo }; val fotos = archivos.size - videos
        val que = listOfNotNull(when (fotos) { 0 -> null; 1 -> "una foto"; else -> "$fotos fotos" }, when (videos) { 0 -> null; 1 -> "un video, del que viste unos momentos sin sonido"; else -> "$videos videos, de los que viste unos momentos sin sonido" }).joinToString(" y ")
        val dice = if (l.size == 1) l[0].second.seVe else l.withIndex().joinToString(" ") { (i, x) -> "${i + 1}) ${x.second.seVe}" }
        return Mirada("$que. $dice" + if (archivos.size > l.size) " (Lo demás no lo viste.)" else "", l.any { it.second.menores }, l.any { it.second.sexual })
    }

    /** Lo que se manda al servidor: el texto y, si hay fotos o videos, lo que el modelo vio en ellos. */
    fun turnos(c: Chat, para: String): List<Servidor.Turno> = c.mensajes.filter { !it.esAviso }.sortedBy { it.mio && it.estado < Estado.LEIDO }.map { m -> // lo pendiente, al final
        val cita = m.responde?.let { r -> c.mensajes.find { it.id == r } }?.let { "(sobre «${it.texto.take(80)}») " } ?: ""
        val vio = if (m.de == para) null else visto(m.fotos)
        val fotos = if (m.fotos.isEmpty() || vio != null) "" else if (m.fotos.size == 1) "(te mandé ${if (m.fotos[0].esVideo) "un video, pero no puedes verlo" else "una foto, pero no puedes verla"}) " else "(te mandé ${m.fotos.size} fotos o videos, pero no puedes verlos) "
        val texto = when { m.de == para -> m.texto; m.mio && !c.esGrupo -> cita + fotos + m.texto; else -> "${nombre(m.de).ifEmpty { "Alguien" }}: $cita$fotos${m.texto}" }
        Servidor.Turno(if (m.de == para) "character" else "user", texto.trim().take(1_200), m.a, vio)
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
                else mios.flatMap { it.fotos }.let { l -> if (l.any { it !in vida.miradas }) { mirando[id] = true; try { mios.forEach { mirar(it.fotos) } } finally { mirando.remove(id) } } }
                for (slug in turno) {
                    var vueltas = 0
                    do { // si escribe más antes de que llegue el primer mensaje, se contesta a todo junto
                        val c = chat(id)
                        val van = pendientes(c).map { it.id }.toSet()
                        val antes = c.mensajes.count { it.mio }
                        var salieron = 0; var ultima = 0L
                        fun cambio() = !c.esGrupo && salieron == 0 && vueltas < 2 && chat(id).mensajes.count { it.mio } != antes
                        if (vueltas > 0) pendientes(c).forEach { mirar(it.fotos) }
                        var tono = c.siente?.e ?: "calma"
                        val cinta = if (pideAudio(c)) Cinta(id) else null
                        val contextoChat = if (c.esGrupo || c.llamada.isEmpty()) turnos(c, slug) else historialLia(c, van)
                        val r = servidor.responder(slug, vida.perfil.nombre, c.recuerdos, contextoChat, x = contexto(c, audio = cinta != null),
                            alSentir = { if (it != null) tono = it }, alBurbuja = { t ->
                            if (cinta != null) {
                                if (!cambio()) { if (salieron++ == 0) marcar(id, Estado.LEIDO, van); escribiendo.remove(id); grabando[id] = true; cinta.graba(t, tono) }
                            } else if (!cambio()) {
                                if (salieron++ == 0) marcar(id, Estado.LEIDO, van)
                                else { escribiendo[id] = slug; delay((minOf(2_200L, 450L + t.length * 30) - (System.currentTimeMillis() - ultima)).coerceAtLeast(0)) }
                                ultima = System.currentTimeMillis(); escribiendo.remove(id)
                                val m = recibido(id, slug, t, tono)
                                val lejos = abierto != id
                                cambiarChat(id) { it.copy(mensajes = it.mensajes + m, sinLeer = if (lejos) it.sinLeer + 1 else 0) }
                                alLlegar(chat(id), m); escribiendo[id] = slug // puede venir otro
                            }
                        }) { conectando.remove(id); marcar(id, Estado.ENVIADO); escribiendo[id] = slug }
                        escribiendo.remove(id)
                        val otraVez = cambio()
                        if (cinta != null) { if (otraVez) cinta.tirar() else { entregarAudio(id, slug, cinta, tono); if (cinta.frases.sumOf { it.length } < 220) avisarViejo(id) } }
                        if (!otraVez && !c.esGrupo) {
                            val pidio = id in citaDicha
                            quedar(id, r)
                            if (!pidio && mios.none { motor.crisis(it.texto) }) cumplir(id, r.burbujas)
                            if (!pidio && r.burbujas.any(Llamadas::ofrece) && mios.none { motor.crisis(it.texto) } &&
                                !Motor.doblar(mios.last().texto).contains(Regex("""\b(no|nunca|luego|despues)\b""")))
                                timbrar(id, false)
                        }
                        vueltas++
                    } while (otraVez)
                }
            } catch (e: CancellationException) { throw e } catch (e: Fallo) {
                fallos[id] = e.message!!; if (e.codigo == 403) ajeno = true
            } finally { conectando.remove(id); escribiendo.remove(id); mirando.remove(id); grabando.remove(id) }
            revisarHitos()
            resumirSiHaceFalta(id)
        }.also { j -> j.invokeOnCompletion { alcance.launch { if (chats[id] != null && fallos[id] == null && pendientes(chat(id)).isNotEmpty()) contestar(id) } } }
    }

    /** Se lee de lo que falta por contestar, no de una marca aparte: así no se pierde si Android cierra la app a la mitad. Si algo anda mal, se contesta por escrito. */
    private fun pideAudio(c: Chat): Boolean {
        if (c.esGrupo || !motor.existe(c.id) || c.id in citaDicha) return false
        val ahora = System.currentTimeMillis(); val van = pendientes(c); val otros = c.mensajes.filter { !it.esAviso }.dropLast(van.size)
        if (c.mensajes.takeLast(30).any { it.mio && ahora - it.a < 6 * 3_600_000L && motor.crisis(it.texto) }) return false
        val tras = otros.takeLast(8).any { it.nota != null && ahora - it.a < 3_600_000 }
        return van.any { Llamadas.pideAudio(it.texto, tras) }
    }
    suspend fun estadoDelServidor() = servidor.estado()
    private var dijeViejo = false
    /** Pidió un audio largo y salió corto porque el servidor es de antes: se dice qué hacer, una sola vez. */
    private suspend fun avisarViejo(id: String) {
        if (dijeViejo || servidor.version() != "") return; dijeViejo = true
        cambiarChat(id) { it.copy(mensajes = it.mensajes + Mensaje(nuevoId(), AVISO, "Tu servidor no se ha actualizado y todavía no hace audios largos. Reinícialo en Oracle y espera unos minutos.", System.currentTimeMillis())) }
    }

    /** Un audio largo que se va haciendo por frases mientras el modelo sigue contando. */
    private inner class Cinta(val de: String) {
        val frases = ArrayList<String>(); private val tomas = ArrayList<kotlinx.coroutines.Deferred<ByteArray?>>(); private val va = Grabacion()
        fun graba(t: String, emocion: String) { val fin = if (t.trim().lastOrNull()?.isLetterOrDigit() == true) "${t.trim()}." else t; for (x in Llamadas.tomas(fin)) { frases += x; tomas += alcance.async { unaToma(x, vida.ajustes.voz.vozLia, emocion, de, ambienteDe(frases.first()), va) } } }
        fun tirar() { tomas.forEach { it.cancel() } }
        /** null si alguna frase no salió ni insistiendo: se vuelve a grabar después. */
        suspend fun pcm(): ByteArray? = tomas.map { it.await() }.let { l -> if (l.isEmpty() || l.any { it == null }) null else unir(l.filterNotNull()) }
    }
    private fun ambienteDe(t: String) = if (vida.ajustes.voz.ambiente) Llamadas.ambiente(t) else ""
    /** Cómo va una grabación: si su voz de plano no contesta, no tiene caso esperar frase por frase. */
    private class Grabacion { var tardanzas = 0; var rota = false }
    internal var reposo = 2_000L
    /** Hay una llamada, o está sonando: la voz es para eso. */
    private val alTelefono get() = enLlamada != null || vida.entrante?.let { System.currentTimeMillis() < it.vence } == true
    /** Una frase con su voz. Si no sale se vuelve a pedir, con más calma cada vez: nunca se cambia por otra voz. Si estás en una llamada espera a que termine. */
    private suspend fun unaToma(t: String, perfil: Int, siente: String, de: String, ambiente: String, va: Grabacion = Grabacion()): ByteArray? {
        for (i in 1..TOMAS) {
            while (alTelefono) delay(500)
            sintetizarNota.withLock {
                if (va.rota) return null
                val a = System.currentTimeMillis(); intentar { hacerVoz(t, perfil, siente, false, de, ambiente, 45_000) }.also { if (it == null && System.currentTimeMillis() - a > 20_000 && ++va.tardanzas >= 2) va.rota = true }
            }?.let { return it }
            if (va.rota) return null
            if (i < TOMAS) delay(reposo * i)
        }
        va.rota = true
        return null
    }
    private fun unir(l: List<ByteArray>): ByteArray { val o = java.io.ByteArrayOutputStream(l.sumOf { it.size } + l.size * SILENCITO); l.forEachIndexed { i, x -> if (i > 0) o.write(ByteArray(SILENCITO)); o.write(x) }; return o.toByteArray() }

    private suspend fun entregarAudio(id: String, slug: String, cinta: Cinta, emocion: String) {
        if (cinta.frases.isEmpty()) return
        grabando[id] = true
        val pcm = try { cinta.pcm() } finally { grabando.remove(id) }
        val m = Mensaje(nuevoId(), slug, cinta.frases.joinToString(" "), System.currentTimeMillis(), nota = NotaVoz(vida.ajustes.voz.vozLia, emocion, ambienteDe(cinta.frases.first()),
            dura = (pcm?.size ?: 0) / 48, onda = pcm?.let { ondaDe(it) }.orEmpty()))
        if (pcm != null) guardarCinta(m.id, pcm)
        val lejos = abierto != id
        cambiarChat(id) { it.copy(mensajes = it.mensajes + m, sinLeer = if (lejos) it.sinLeer + 1 else 0) }
        alLlegar(chat(id), m)
    }
    /** Los audios largos se guardan en el teléfono, para no pedirlos otra vez. Quedan los 30 más recientes; uno más viejo se vuelve a hacer. */
    private fun cinta(id: String) = java.io.File(almacen.voz, "$id.pcm")
    private suspend fun guardarCinta(id: String, pcm: ByteArray) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching { cinta(id).writeBytes(pcm); almacen.voz.listFiles { x -> x.name.endsWith(".pcm") }.orEmpty().sortedByDescending { it.lastModified() }.drop(30).forEach { it.delete() } }
    }

    /** Lo que sintió y si lo íntimo quedó en pausa, para el siguiente mensaje. */
    private fun quedar(id: String, r: Servidor.Respuesta) { citaDicha.remove(id); cambiarChat(id) { it.copy(siente = r.siente?.let { e -> Sentir(e, System.currentTimeMillis()) } ?: it.siente, pausa = r.pausa ?: it.pausa) } }

    // ------------------------------------------------ llamadas para después
    private val citaDicha = HashMap<String, String>()
    private val faltaHora = HashMap<String, Pair<String, Long>>()
    /** Si pide que le marque a cierta hora, o que ya no, lo apunta. Devuelve el aviso para el chat («» si solo falta la hora) o null si no se trataba de eso. */
    private fun citar(id: String, t: String, ahora: Long): String? {
        citaDicha.remove(id); val antes = faltaHora.remove(id)?.takeIf { ahora - it.second < 600_000 }?.first
        if (!vida.adulto || chat(id).esGrupo || !motor.existe(id)) return null
        if (vida.citas.any { it.de == id } && Llamadas.cancela(t)) { cambiar { v -> v.copy(citas = v.citas.filter { it.de != id }) }; alProgramar(); citaDicha[id] = "cancelada"; return "Llamada cancelada" }
        val p = Llamadas.cita(t, ahora) ?: antes?.let { Llamadas.hora(it, t, ahora) } ?: return null
        if (p.a == null) { faltaHora[id] = t to ahora; citaDicha[id] = "sin hora"; return "" }
        if (p.cambia) vida.citas.lastOrNull { it.de == id }?.let { u -> cambiar { it.copy(citas = it.citas - u) } }
        return apuntar(id, p.a, ahora).also { citaDicha[id] = Llamadas.dicho(p.a, ahora) }
    }
    private fun apuntar(id: String, a: Long, ahora: Long): String {
        if (vida.citas.none { it.de == id && kotlin.math.abs(it.a - a) < 60_000 }) { cambiar { it.copy(citas = (it.citas + Cita(nuevoId(), id, a)).takeLast(30)) }; alProgramar() }
        return "${nombre(id)} te va a marcar ${Llamadas.dicho(a, ahora)}"
    }
    /** Si dijo «te marco a las 9», a las 9 marca. */
    internal fun cumplir(id: String, dijo: List<String>) {
        val t = System.currentTimeMillis(); if (!vida.adulto || !vida.ajustes.voz.entrantes || chat(id).esGrupo) return
        val a = dijo.firstNotNullOfOrNull { Llamadas.promete(it, t) } ?: return
        if (vida.citas.any { it.de == id && (it.a - a).mod(12 * 3_600_000L).let { d -> d < 60_000 || d > 12 * 3_600_000L - 60_000 } }) return // repite la que ya quedó, sin decir el día
        val aviso = apuntar(id, a, t); cambiarChat(id) { it.copy(mensajes = it.mensajes + Mensaje(nuevoId(), AVISO, aviso, t)) }
    }
    fun quitarCita(id: String) { cambiar { v -> v.copy(citas = v.citas.filter { it.id != id }) }; alProgramar() }
    /** Marca lo que ya llegó a su hora. Si el teléfono estuvo apagado y ya pasó mucho, solo lo cuenta. */
    fun citasDebidas(t: Long = System.currentTimeMillis()) {
        val l = vida.citas.filter { it.a <= t }; if (l.isEmpty()) return
        cambiar { it.copy(citas = it.citas - l.toSet()) }; alProgramar()
        for (c in l) if (c.de in chats) {
            val tarde = t - c.a > 20 * 60_000
            if (tarde || !timbrar(c.de, true, listOf(listOf("Hola, aquí estoy, como quedamos.", "Hola, ya te marqué, como me dijiste.", "Hola, te marco como quedamos.").random()))) cambiarChat(c.de) { it.copy(mensajes = it.mensajes + Mensaje(nuevoId(), AVISO, "${nombre(c.de)} te iba a marcar ${Llamadas.dicho(c.a, t)}, pero ${if (tarde) "el teléfono no estaba disponible" else "estabas en otra llamada"}", t)) }
        }
    }

    var alTimbrar: (Entrante?) -> Unit = {}
    var enLlamada: String? = null
    private var espera: Job? = null
    private val notas = LinkedHashMap<String, kotlinx.coroutines.Deferred<ByteArray?>>()
    private val sintetizarNota = kotlinx.coroutines.sync.Mutex()
    var sonando by mutableStateOf<String?>(null)
        private set
    var notaEnPausa by mutableStateOf(false)
        private set
    /** De 0 a 1 en la nota que suena. */
    var avanceNota by mutableFloatStateOf(0f)
        private set
    var ritmoNota by mutableFloatStateOf(1f)
        private set
    private var audioActual: Job? = null
    private var salidaActual: HablaLia? = null

    private fun timbrar(id: String, solicitada: Boolean, dice: List<String> = emptyList()): Boolean {
        vida.entrante?.takeIf { it.vence <= System.currentTimeMillis() }?.let { resolver(it.token, false) }
        if (enLlamada != null || !vida.adulto || chat(id).esGrupo || !motor.existe(id)) return false
        if (!solicitada && (!vida.ajustes.voz.entrantes || chat(id).silenciado || vida.entrante != null)) return false
        val entrada = Entrante(id, UUID.randomUUID().toString(), System.currentTimeMillis() + 45_000, dice)
        cambiar { it.copy(entrante = entrada) }
        espera?.cancel()
        espera = alcance.launch { delay(45_000); if (vida.entrante?.token == entrada.token) perdida(entrada); resolver(entrada.token, false) }
        pararNota()
        saludo = prepararSaludo(id, dice)
        leerAntes(id)
        alTimbrar(entrada)
        return true
    }

    fun resolver(token: String, contestar: Boolean): String? {
        val e = vida.entrante?.takeIf { it.token == token } ?: return null
        cambiar { it.copy(entrante = null) }
        espera?.cancel()
        if (!contestar) { saludo?.audios?.values?.forEach { it.cancel() }; saludo = null }
        else if (saludo?.de != e.personaje && e.dice.isNotEmpty()) saludo = prepararSaludo(e.personaje, e.dice) // la app se había cerrado mientras sonaba
        cambiar { it.copy(sinContestar = if (contestar) 0 else it.sinContestar + 1) }
        if (contestar) usar(Modo.PAREJA)
        alTimbrar(null)
        return e.personaje.takeIf { contestar && vida.adulto && System.currentTimeMillis() < e.vence &&
            motor.existe(it) && it in chats && enLlamada == null }
    }

    /** Mientras suena el timbre queda listo lo primero que dice al contestar. */
    private class Saludo(val de: String, val textos: List<String>, val perfil: Int, val audios: Map<String, kotlinx.coroutines.Deferred<ByteArray?>>)
    private fun prepararSaludo(id: String, dice: List<String>): Saludo {
        val l = dice.flatMap(::frasesLia).filter { x -> x.any { it.isLetterOrDigit() } }.ifEmpty { listOf(saludoPara(id)) }; val v = vida.ajustes.voz.vozLia
        return Saludo(id, l, v, l.associateWith { t -> alcance.async { intentar { hacerVoz(t, v, "calma", false, id, "", EN_LLAMADA) } } })
    }
    private fun perdida(e: Entrante) { if (e.personaje in chats) cambiarChat(e.personaje) { it.copy(mensajes = it.mensajes + Mensaje(nuevoId(), AVISO, "Llamada perdida de ${nombre(e.personaje)}", System.currentTimeMillis())) } }
    private var saludo: Saludo? = null
    private fun saludoPara(id: String): String {
        val opciones = listOf("Hola, ¿estás ahí?", "Hola, ¿me escuchas bien?", "Hola, ¿cómo estás?")
        return opciones.filterNot { x -> chat(id).llamada.takeLast(4).any { it.texto == x } }.ifEmpty { opciones }.random()
    }
    private suspend fun <T> intentar(hacer: suspend () -> T): T? = try { hacer() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    private var leyendo: Job? = null
    /** El servidor lee la plática por adelantado, para que al terminar de hablar ya casi solo falte contestar. */
    fun leerAntes(id: String, llamada: Boolean = true) {
        if (leyendo?.isActive == true && leyendoLlamada == llamada || !motor.existe(id) || chat(id).esGrupo) return
        leyendoLlamada = llamada
        leyendo = alcance.launch { val c = chat(id); intentar { servidor.adelantar(id, vida.perfil.nombre, c.recuerdos, porLeer(id, llamada), contexto(c), llamada) } }
    }
    /** Si ella marcó, lo primero que va a decir ya cuenta: si faltara, al contestarle habría que leer otra vez todo lo que sigue. */
    internal fun porLeer(id: String, llamada: Boolean): List<Servidor.Turno> {
        val c = chat(id); if (!llamada) return if (c.llamada.isEmpty()) turnos(c, id) else historialLia(c)
        return historialLia(c) + saludo?.takeIf { it.de == id }?.textos.orEmpty().map { Servidor.Turno("character", it, System.currentTimeMillis()) }
    }
    private var leyendoLlamada = false
    private val leido = HashMap<String, Long>()
    /** Al abrir el chat de Lía el modelo va leyendo su ficha y la plática: así el primer mensaje o la primera llamada no esperan a eso. */
    private fun calentar(id: String, t: Long = System.currentTimeMillis()) {
        if (!esPareja(id) || !vida.adulto || enLlamada != null || chat(id).mensajes.isEmpty() || t - (leido[id] ?: 0L) < 600_000 || pendientes(chat(id)).isNotEmpty()) return
        leido[id] = t; leerAntes(id, false)
    }

    fun vozEnVivo(id: String = "mia", alSonar: (String, Boolean) -> Unit) = enVivo(id, Corriente(), alSonar)
    internal fun enVivo(id: String, corriente: Corriente, alSonar: (String, Boolean) -> Unit): HablaLia {
        suspend fun saludada(t: String, v: Int) = saludo?.takeIf { it.de == id && it.perfil == v }?.audios?.get(t)?.await()
        return HablaLia({ t, v, e, bajo -> saludada(t, v) ?: hacerVoz(t, v, e, bajo, id, "", EN_LLAMADA) }, corriente, // el fondo lo pone la llamada, parejo de principio a fin
            seguir = { t, v, e, bajo, alPedazo -> saludada(t, v)?.let(alPedazo) ?: seguirVoz(t, v, e, bajo, id, EN_LLAMADA, alPedazo) }, alSonar = alSonar)
    }

    private var lectura: Pair<Job, HablaLia>? = null
    /** Lee en voz alta, con la voz de Lía. Si ya estaba leyendo, empieza con lo nuevo. */
    fun leer(textos: List<String>, alFallar: () -> Unit) {
        callarLectura(); if (enLlamada != null) return
        val voz = HablaLia({ t, v, e, bajo -> hacerVoz(t, v, e, bajo, LIA, "", 30_000) }, intentos = 3) { _, _ -> }; val a = vida.ajustes.voz; voz.perfil = a.vozLia
        lectura = alcance.launch { try { for (t in textos) if (!voz.decir(t, a.velocidad)) { alFallar(); break } } catch (e: CancellationException) { throw e } catch (_: Exception) { alFallar() } finally { voz.callar() } } to voz
    }
    fun callarLectura() { lectura?.let { (j, v) -> j.cancel(); v.callar() }; lectura = null }

    suspend fun saludar(id: String, voz: HablaLia) {
        val a = vida.ajustes.voz
        voz.perfil = a.vozLia
        val l = saludo?.takeIf { it.de == id }?.textos ?: listOf(saludoPara(id))
        val listas = kotlinx.coroutines.channels.Channel<HablaLia.Toma>(8)
        kotlinx.coroutines.coroutineScope {
            launch { try { for (t in l) for (x in pedazos(t)) listas.send(voz.preparar(x.first, "calma", x.second)) } finally { listas.close() } }
            hablarSeguido(id, listas, voz, a) { throw Fallo(SIN_VOZ) }
        }
        voz.colita(); saludo = null
    }

    /** Se prepara al recibir la nota. Solo se mantienen las 24 tomas más recientes en memoria. */
    private fun precargar(m: Mensaje): kotlinx.coroutines.Deferred<ByteArray?> {
        val n = requireNotNull(m.nota)
        notas[m.id]?.let { return it }
        if (m.texto.length > 145) return alcance.async { // uno largo no se queda en memoria: solo mientras se graba, para no grabarlo dos veces
            intentar { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { cinta(m.id).takeIf { it.exists() }?.readBytes() } } ?: run {
                val l = ArrayList<ByteArray>(); val va = Grabacion()
                for (x in Llamadas.tomas(m.texto)) l += unaToma(x, n.perfil, n.siente, m.de, n.ambiente, va) ?: return@async null
                unir(l).also { pcm -> guardarCinta(m.id, pcm); if (n.dura == 0) editarMensaje(m.de, m.id) { x -> x.copy(nota = x.nota?.copy(dura = pcm.size / 48, onda = ondaDe(pcm))) } }
            }
        }.also { j -> notas[m.id] = j; j.invokeOnCompletion { alcance.launch { if (notas[m.id] === j) notas.remove(m.id) } } }
        if (notas.size >= 24) notas.entries.firstOrNull { it.value.isCompleted }?.let { notas.remove(it.key) }
        val audio = alcance.async {
            unaToma(m.texto, n.perfil, n.siente, m.de, n.ambiente)?.also { pcm -> if (n.dura == 0) editarMensaje(m.de, m.id) { x -> x.copy(nota = x.nota?.copy(dura = pcm.size / 48, onda = ondaDe(pcm))) } }
        }
        notas[m.id] = audio
        return audio
    }

    private var regrabando: Job? = null
    private val vueltas = HashMap<String, Int>()
    /** Un audio que no se pudo grabar porque su voz no contestaba se vuelve a intentar solo, hasta seis veces. Uno a la vez, y nunca durante una llamada. */
    fun grabarPendientes(): Job? {
        if (regrabando?.isActive == true) return regrabando
        if (alTelefono || grabando.isNotEmpty() || trabajos.values.any { it.isActive }) return null
        val m = personajes.firstNotNullOfOrNull { p -> chats[p.slug]?.mensajes?.takeLast(12)?.lastOrNull { it.nota?.dura == 0 && notas[it.id]?.isActive != true && (vueltas[it.id] ?: 0) < 6 } } ?: return null
        vueltas[m.id] = (vueltas[m.id] ?: 0) + 1; notas.remove(m.id); return alcance.launch { precargar(m).join() }.also { regrabando = it }
    }

    fun pararNota() {
        audioActual?.cancel()
        salidaActual?.callar()
        audioActual = null
        salidaActual = null
        sonando = null
        notaEnPausa = false
        avanceNota = 0f
    }
    /** 1×, 1.5× y 2×, como en cualquier mensajero. */
    fun otroRitmo() { ritmoNota = when (ritmoNota) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }; salidaActual?.ritmo = ritmoNota }

    fun reproducirNota(m: Mensaje, error: () -> Unit) {
        val n = m.nota ?: return
        if (sonando == m.id) { val si = !notaEnPausa; if (salidaActual?.pausar(si) == true) notaEnPausa = si else pararNota(); return }
        pararNota()
        if (enLlamada != null) return
        sonando = m.id
        if (!n.oida) editarMensaje(m.de, m.id) { x -> x.copy(nota = x.nota?.copy(oida = true)) }
        val salida = HablaLia({ _, _, _, _ ->
            val pcm = precargar(m).await()
            if (pcm == null) { notas.remove(m.id); throw Fallo("Sin voz disponible") }
            pcm
        }, intentos = 1) { _, _ -> }
        salidaActual = salida
        salida.ritmo = ritmoNota
        salida.alAvanzar = { avanceNota = it }
        audioActual = alcance.launch {
            try {
                val a = vida.ajustes.voz
                salida.perfil = n.perfil
                val toma = salida.preparar(m.texto, n.siente)
                if (!salida.reproducir(toma, a.velocidad) && salidaActual === salida) error()
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { error() }
              finally { if (salidaActual === salida) { sonando = null; salidaActual = null; notaEnPausa = false; avanceNota = 0f } }
        }
    }

    private fun recibido(id: String, slug: String, texto: String, emocion: String, iniciativa: Boolean = false): Mensaje {
        val c = chat(id)
        val ahora = System.currentTimeMillis()
        val seguro = enLlamada == null && !c.esGrupo && !motor.crisis(texto) && c.mensajes.takeLast(10).none { it.de == AYUDA || it.mio && motor.crisis(it.texto) }
        val nota = if (seguro) Llamadas.nota(c, texto, emocion, vida.ajustes.voz, ahora, iniciativa) else null
        val m = Mensaje(nuevoId(), slug, texto, ahora, nota = nota)
        if (nota != null) precargar(m)
        return m
    }

    /** La llamada lee la conversación, pero solo escribe en su propia lista acotada. */
    internal fun historialLia(c: Chat, alFinal: Set<String> = emptySet()): List<Servidor.Turno> {
        val (pendientes, leidos) = c.mensajes.partition { it.id in alFinal }
        // Se recorta de catorce en catorce, igual que el servidor: si el principio cambiara en cada turno, el modelo tendría que leer todo de nuevo.
        val escritos = turnos(c.copy(mensajes = leidos), c.id).let { it.drop(sobran(it.size, 100)) }
        val hablados = c.llamada.map { Servidor.Turno(if (it.mio) "user" else "character", it.texto, it.a) }
        return (escritos + hablados).sortedBy { it.a } + turnos(c.copy(mensajes = pendientes), c.id)
    }

    fun olvidarLlamada(id: String = "mia") {
        if (chat(id).llamada.isNotEmpty()) cambiarChat(id) { it.copy(llamada = emptyList()) }
    }

    /** Una respuesta en curso. La siguiente burbuja puede llegar mientras se oye la primera. */
    suspend fun llamarLia(texto: String, voz: HablaLia, ayuda: () -> Unit, pensando: () -> Unit, id: String = "mia"): Boolean {
        if (chat(id).esGrupo || !motor.existe(id)) throw Fallo("Personaje no disponible.")
        val t = texto.trim()
        val revision = motor.revisar(t)
        if ("minor_signal" in revision.marcas && vida.clave.isNotEmpty()) apagarIntimo()
        val crisis = "crisis" in revision.marcas
        if (crisis) ayuda()
        if (revision.bloqueado || t.isBlank() || t.length > 1200) throw Fallo("Eso no se puede enviar.")
        val ahora = System.currentTimeMillis()
        val c = chat(id)
        if (!crisis && esPareja(id) && propuestas[id] == null && haciendo[id] == null) {
            Planeador.detectar(t, ahora, c.recuerdos)?.takeIf { permiso(it.que) != Permiso.NUNCA }?.let {
                propuestas[id] = it
                if (permiso(it.que) == Permiso.SOLO) confirmar(id)
            }
        }
        val citada = if (crisis) null else citar(id, t, ahora)
        if (!citada.isNullOrEmpty()) cambiarChat(id) { it.copy(mensajes = it.mensajes + Mensaje(nuevoId(), AVISO, citada, ahora)) }
        val lista = adivinada?.takeIf { it.id == id && citada == null && mismo(it.texto, t) && !(it.fin.isCompleted && it.fin.fallo()) }
        if (lista == null) soltarAdivinada() else adivinada = null
        val animo = animoTras(c, t, revision.marcas, ahora)
        val peticion = Mensaje(nuevoId(), YO, t, ahora)
        val contexto = contexto(c.copy(animo = animo))
        // Si se corta antes de la confirmación final, lo íntimo queda en pausa por precaución.
        cambiarChat(id) { it.copy(llamada = (it.llamada + peticion).takeLast(LARGA), animo = animo,
            pausa = it.pausa || contexto.clave.isNotEmpty()) }
        volvio()
        voz.volumen = volumenLia(t, voz.volumen)
        val ajustes = vida.ajustes.voz
        voz.perfil = ajustes.vozLia
        val turno = lista ?: pensarTurno(id, t, c, contexto, voz, ahora)
        try {
            kotlinx.coroutines.coroutineScope {
                var sono = false; var contesta = false
                val reaccion = launch { // si la respuesta ya casi está, no hace falta
                    delay(350); val r = Llamadas.reaccion(t, ultimaReaccion)?.takeIf { ajustes.reacciona && !crisis } ?: return@launch; val pcm = reacciones[clave(r)] ?: return@launch
                    ultimaReaccion = r; sono = true; voz.reaccionar(r, pcm, ajustes.velocidad); if (!contesta) pensando()
                }
                val salida = launch {
                    hablarSeguido(id, turno.tomas, voz, ajustes, alEmpezar = {
                        contesta = true
                        tiempos = Tiempos(System.currentTimeMillis() - ahora, turno.pensado - turno.desde, turno.hablado - turno.pensado)
                        if (!sono) reaccion.cancel() // si el «a ver…» ya está sonando, la respuesta va pegada a él
                    }) { throw Fallo(SIN_VOZ) }
                }
                try {
                    val r = turno.fin.await()
                    quedar(id, r)
                    if (citada == null && !crisis) cumplir(id, r.burbujas)
                } catch (e: Fallo) {
                    if (e.codigo == 403) ajeno = true
                    throw e
                }
                salida.join(); voz.colita()
            }
        } finally { turno.todo.cancel() }
        return !crisis
    }

    /** Una oración en pedazos que la voz puede decir de una vez; el último trae la oración completa. El servidor 3.8.2 a veces numera su respuesta: ese «1.» no se dice. */
    internal fun pedazos(t: String): List<Pair<String, String?>> { val d = t.replace(NUMERADA, ""); return frasesLia(d).filter { x -> x.any { it.isLetterOrDigit() } }.let { l -> l.mapIndexed { i, x -> x to d.takeIf { i == l.lastIndex } } } }
    /** Cada frase entra a la fila en cuanto está lista, aunque todavía suene la anterior: así van pegadas. Se guarda solo lo que se alcanzó a oír. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private suspend fun hablarSeguido(id: String, listas: kotlinx.coroutines.channels.ReceiveChannel<HablaLia.Toma>, voz: HablaLia, a: AjustesDeVoz, alEmpezar: () -> Unit = {}, alFallar: () -> Nothing) = kotlinx.coroutines.coroutineScope {
        val fila = kotlinx.coroutines.channels.Channel<HablaLia.Suena>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        launch {
            try {
                val primera = listas.receiveCatching().also { it.exceptionOrNull()?.let { e -> throw e } }.getOrNull()
                if (primera != null) {
                    // «Hola, amor.» se acaba en un segundo: si la que sigue ya casi está, salen juntas y no queda un hueco justo al empezar.
                    val segunda = if (primera.cortita) kotlinx.coroutines.selects.select<kotlinx.coroutines.channels.ChannelResult<HablaLia.Toma>?> { listas.onReceiveCatching { it }; onTimeout(900) { null } } else null
                    alEmpezar(); fila.send(voz.encolar(primera, a.velocidad))
                    segunda?.also { it.exceptionOrNull()?.let { e -> throw e } }?.getOrNull()?.let { fila.send(voz.encolar(it, a.velocidad)) }
                    for (t in listas) fila.send(voz.encolar(t, a.velocidad))
                }
                fila.close()
            } catch (e: CancellationException) { fila.cancel(); throw e } catch (e: Exception) { fila.close(e) }
        }
        var oyo = false; var mudas = 0
        for (s in fila) {
            if (!voz.oir(s, a.velocidad)) alFallar()
            if (s.toma.hay) oyo = true else if (++mudas >= 2 && !oyo) alFallar() // no es una frase suelta: su voz no contesta
            val dicho = s.toma.entera ?: continue
            cambiarChat(id) { it.copy(llamada = (it.llamada + Mensaje(nuevoId(), id, dicho, System.currentTimeMillis())).takeLast(LARGA)) }
        }
        if (mudas > 0 && !oyo) alFallar()
    }

    /** Su misma voz diciendo «a ver…», hecha una vez y guardada en el teléfono. */
    private val reacciones = HashMap<String, ByteArray>()
    private var ultimaReaccion: String? = null
    private fun clave(t: String) = "r${vida.ajustes.voz.vozLia}-${t.filter { it.isLetter() }}-${Llamadas.REACCIONES.indexOf(t)}"
    suspend fun prepararReacciones() {
        if (!vida.ajustes.voz.reacciona) return
        for (t in Llamadas.REACCIONES) { val k = clave(t); if (k in reacciones) continue
            val f = java.io.File(almacen.voz, "$k.voz")
            val pcm = intentar { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { f.takeIf { it.exists() }?.readBytes() } } ?: intentar { hacerVoz(t, vida.ajustes.voz.vozLia, "calma", false, LIA, "", EN_LLAMADA) }?.also { b -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { f.writeBytes(b) } } } ?: continue
            reacciones[k] = pcm }
    }

    /** Le escribió o le habló: vuelve a poder llamar por su cuenta. */
    private fun volvio() { if (vida.sinContestar != 0) cambiar { it.copy(sinContestar = 0) } }

    private fun animoTras(c: Chat, t: String, marcas: Set<String>, ahora: Long) = if (!esPareja(c.id)) c.animo else Emociones.sentir(c.animo ?: Animo(), t, marcas, vida.ajustes.trato.celos, ahora,
        maxOf(c.ultimo?.a ?: 0L, c.llamada.lastOrNull()?.a ?: 0L))

    /** Cuánto tardó en empezar a contestar la última vez, en milisegundos: en total, en pensarlo y en hacer la voz. */
    data class Tiempos(val total: Long, val pensar: Long, val voz: Long)
    var tiempos by mutableStateOf<Tiempos?>(null)
        private set

    /** Una respuesta de llamada en camino. Se le va haciendo voz por adelantado; nada suena ni se guarda hasta que [llamarLia] la toma. */
    private class EnCamino(val id: String, val texto: String, val desde: Long, val todo: Job) {
        /** Mientras suena una frase se van haciendo las que siguen, para que no haya hueco entre ellas. */
        val tomas = kotlinx.coroutines.channels.Channel<HablaLia.Toma>(8)
        lateinit var fin: kotlinx.coroutines.Deferred<Servidor.Respuesta>
        var pensado = 0L
        var hablado = 0L
    }
    private var adivinada: EnCamino? = null
    internal val adivinando get() = adivinada != null
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun kotlinx.coroutines.Deferred<*>.fallo() = getCompletionExceptionOrNull() != null
    private fun letras(t: String) = Motor.doblar(t).filter { it.isLetterOrDigit() }
    private fun mismo(a: String, b: String) = letras(a) == letras(b)

    private fun pensarTurno(id: String, t: String, c: Chat, x: Servidor.Contexto, voz: HablaLia, ahora: Long): EnCamino {
        val e = EnCamino(id, t, System.currentTimeMillis(), kotlinx.coroutines.SupervisorJob(alcance.coroutineContext[Job]))
        val s = CoroutineScope(alcance.coroutineContext + e.todo)
        val frases = kotlinx.coroutines.channels.Channel<Triple<String, String, String?>>(32)
        val historial = historialLia(c) + Servidor.Turno("user", t, ahora)
        s.launch {
            try {
                for ((frase, emocion, entera) in frases) { val toma = voz.preparar(frase, emocion, entera); if (e.hablado == 0L) e.hablado = System.currentTimeMillis(); e.tomas.send(toma) }
                e.tomas.close()
            } catch (x: CancellationException) { e.tomas.cancel(); throw x } catch (x: Exception) { e.tomas.close(x) }
        }
        e.fin = s.async {
            var siente = c.siente?.e ?: "calma"
            try {
                servidor.responder(id, vida.perfil.nombre, c.recuerdos, historial, x = x, llamada = true,
                    alSentir = { if (it != null) siente = it }, alBurbuja = { listo ->
                        if (e.pensado == 0L) e.pensado = System.currentTimeMillis()
                        for ((frase, entera) in pedazos(listo)) frases.send(Triple(frase, siente, entera))
                    })
            } finally { frases.close() }
        }
        return e
    }

    /**
     * En cuanto la persona se queda callada se empieza a pensar la respuesta, sin esperar a que el teléfono confirme que terminó.
     * Si siguió hablando, se tira y se empieza de nuevo. Lo que cambia algo (una hora para llamar, una tarea, el volumen, una emergencia) sí espera.
     */
    fun adivinar(id: String, texto: String, voz: HablaLia) {
        val t = texto.trim(); if (t.isEmpty() || adivinada?.let { it.id == id && mismo(it.texto, t) } == true) return
        soltarAdivinada()
        val r = motor.revisar(t); val ahora = System.currentTimeMillis(); val c = chat(id)
        if (c.esGrupo || !motor.existe(id) || r.bloqueado || "crisis" in r.marcas || "minor_signal" in r.marcas || t.length > 1200 || volumenLia(t, voz.volumen) != voz.volumen) return
        if (id in faltaHora || Llamadas.cita(t, ahora) != null || Llamadas.cancela(t) || esPareja(id) && Planeador.detectar(t, ahora, c.recuerdos) != null) return
        voz.perfil = vida.ajustes.voz.vozLia
        adivinada = pensarTurno(id, t, c, contexto(c.copy(animo = animoTras(c, t, r.marcas, ahora))), voz, ahora)
    }
    fun soltarAdivinada() { adivinada?.todo?.cancel(); adivinada = null }

    /** Para la conversación por voz: espera a que termine de contestar y devuelve lo nuevo. */
    suspend fun esperarRespuesta(id: String, desde: Int): List<Mensaje> { trabajos[id]?.join(); return chat(id).mensajes.drop(desde).filter { !it.mio } }

    fun sinContestar() = chats.values.filter { pendientes(it).isNotEmpty() }.map { it.id }

    /** Desde segundo plano: intenta otra vez lo que quedó sin respuesta y espera a que termine. */
    suspend fun ponerseAlDia() { sinContestar().forEach { reintentar(it) }; trabajos.values.toList().forEach { it.join() } }

    /** Le toca escribir primero solo si ya platican, es de día, está despierta, hubo un rato de silencio y no dejó ya dos mensajes sin respuesta. */
    fun leTocaEscribir(p: Personaje, t: Long): Boolean {
        val c = chats[p.slug] ?: return false
        val u = c.ultimo ?: return false
        if (quieta) return false
        if (enLlamada != null || vida.entrante != null || !p.pareja || !vida.adulto || !vida.ajustes.escribePrimero || c.silenciado || trabajos[p.slug]?.isActive == true) return false
        if (c.mensajes.none { it.mio } || u.mio || t - u.a < SILENCIO || motor.bloque(p, t)?.kind == "sleep") return false
        val i = vida.ajustes.iniciativa
        if (t < i.pausa || i.motivos.isEmpty() || !enHorario(i, java.util.Calendar.getInstance().apply { timeInMillis = t }[java.util.Calendar.HOUR_OF_DAY])) return false
        if (vida.iniciativas.count { t - it < 86_400_000 } >= i.alDia) return false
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
        val (motivo, plan) = motivoPara(antes, t) ?: return false
        val audio = vida.ajustes.voz.notas && motivo in listOf("dia", "manana", "platica") && antes.mensajes.takeLast(12).none { it.nota != null } && Random.nextInt(3) == 0
        val j = alcance.launch {
            val l = try { servidor.responder(p.slug, vida.perfil.nombre, antes.recuerdos, if (antes.llamada.isEmpty()) turnos(antes, p.slug) else historialLia(antes), primero = true, x = contexto(antes, motivo, plan?.text.orEmpty(), audio = audio)) } catch (e: Fallo) { return@launch }
            if (chat(p.slug).mensajes.size != antes.mensajes.size) return@launch // le escribiste mientras tanto: contesta a eso
            cambiar { it.copy(escribeEn = System.currentTimeMillis() + Random.nextLong(60, 170) * 60_000, iniciativas = (it.iniciativas + System.currentTimeMillis()).takeLast(40)) }
            if (plan != null) cambiarChat(p.slug) { c -> c.copy(recuerdos = c.recuerdos.map { if (it.text == plan.text && it.at == plan.at) it.copy(seguido = true) else it }) }
            quedar(p.slug, l)
            if (audio) { val cinta = Cinta(p.slug); l.burbujas.forEach { cinta.graba(it, l.siente ?: "calma") }; entregarAudio(p.slug, p.slug, cinta, l.siente ?: "calma"); return@launch }
            for (x in l.burbujas) { val m = recibido(p.slug, p.slug, x, l.siente ?: "calma", true); cambiarChat(p.slug) { it.copy(mensajes = it.mensajes + m, sinLeer = if (abierto != p.slug) it.sinLeer + 1 else 0) }; alLlegar(chat(p.slug), m) }
            if (l.burbujas.any(Llamadas::ofrece)) timbrar(p.slug, false)
        }
        trabajos[p.slug] = j; j.join()
        if (pendientes(chat(p.slug)).isNotEmpty()) contestar(p.slug)
        return chat(p.slug).mensajes.size > antes.mensajes.size
    }

    /** Marca por su cuenta: ya platican, es de día, hubo un rato de silencio, no más de dos al día y con horas de por medio. Si no le contestas dos seguidas, espera a que la busques. */
    fun leTocaLlamar(p: Personaje, t: Long): Boolean {
        val c = chats[p.slug] ?: return false; val u = c.ultimo ?: return false; val i = vida.ajustes.iniciativa
        if (quieta) return false
        if (enLlamada != null || vida.entrante != null || !p.pareja || !vida.adulto || !vida.ajustes.voz.entrantes || c.silenciado || trabajos[p.slug]?.isActive == true) return false
        if (c.mensajes.count { it.mio } < 5 || u.mio || t - u.a < 40 * 60_000 || motor.bloque(p, t)?.kind == "sleep" || t < i.pausa) return false
        val h = java.util.Calendar.getInstance().apply { timeInMillis = t }[java.util.Calendar.HOUR_OF_DAY]; if (h !in 10..21 || !enHorario(i, h)) return false
        if (vida.sinContestar >= 2 || vida.llamoSola.count { t - it < 86_400_000 } >= 2 || vida.llamoSola.any { t - it < 4 * 3_600_000L } || vida.citas.any { it.a - t in 0..3_600_000L }) return false
        return c.mensajes.none { it.mio && t - it.a < 86_400_000 && motor.crisis(it.texto) } && (c.mensajes + c.llamada).any { it.mio && t - it.a < 3 * 86_400_000L }
    }
    /** El modelo decide para qué marca y eso es lo primero que dice. Si el servidor descansa, no marca. */
    suspend fun llamarDeLaNada(t: Long = System.currentTimeMillis()): Boolean {
        val p = personajes.firstOrNull { leTocaLlamar(it, t) } ?: return false
        if (vida.llamaEn == 0L) cambiar { it.copy(llamaEn = t + Random.nextLong(0, 150) * 60_000) }
        if (t < vida.llamaEn) return false
        val antes = chat(p.slug)
        val r = try { servidor.responder(p.slug, vida.perfil.nombre, antes.recuerdos, if (antes.llamada.isEmpty()) turnos(antes, p.slug) else historialLia(antes), primero = true, x = contexto(antes, "llamar")) } catch (e: Fallo) { return false }
        if (chat(p.slug).mensajes.size != antes.mensajes.size || r.burbujas.isEmpty()) return false
        if (!timbrar(p.slug, false, r.burbujas.take(3))) return false
        cambiar { it.copy(llamaEn = t + Random.nextLong(5 * 60, 11 * 60) * 60_000, llamoSola = (it.llamoSola + t).takeLast(10)) }
        return true
    }

    // ---------------------------------------------------------------- LÍA: ánimo, trato e iniciativa
    fun esPareja(id: String) = !chat(id).esGrupo && motor.existe(id) && motor.personaje(id).pareja
    fun enHorario(i: Iniciativa, hora: Int) = if (i.desde == i.hasta) true else if (i.desde < i.hasta) hora in i.desde until i.hasta else hora >= i.desde || hora < i.hasta

    /** Lo que el servidor necesita saber para que conteste con su ánimo y a tu gusto. En grupos solo van los temas a evitar. */
    fun contexto(c: Chat, motivo: String? = null, plan: String = "", t: Long = System.currentTimeMillis(), audio: Boolean = false): Servidor.Contexto {
        val k = vida.ajustes.trato
        val clave = if (vida.adulto && !c.esGrupo) vida.clave else ""
        if (!esPareja(c.id)) return Servidor.Contexto(evitar = k.evitar, clave = clave, motivo = motivo, plan = plan, siente = if (c.esGrupo) null else c.siente, pausa = c.pausa, cita = citaDicha[c.id].takeIf { motivo == null }, audio = audio)
        val animo = Rasgo.entries.associate { it.clave to if (k.animoActivo || it == Rasgo.CELOS && k.celos == 0) Emociones.nivel(c.animo ?: Animo(), it, k.celos, t) else 1 }.filterValues { it != 1 }
        return Servidor.Contexto(animo, mapOf("coqueteo" to k.coqueteo, "romance" to k.romance, "sensual" to k.sensual, "lenguaje" to k.lenguaje).filterValues { it != 1 }, k.evitar, clave, propuestas[c.id]?.que?.clave, motivo, plan, c.siente, c.pausa, citaDicha[c.id].takeIf { motivo == null }, audio, k.complaciente)
    }

    /** De qué te va a escribir. Un plan tuyo que ya llegó va antes que todo lo demás. */
    private fun motivoPara(c: Chat, t: Long): Pair<String, Recuerdo?>? {
        val m = vida.ajustes.iniciativa.motivos
        if ("planes" in m) Memoria.porSeguir(c.recuerdos, t)?.let { return "planes" to it }
        return (m - "planes").filter { it != "platica" || c.mensajes.count { x -> !x.esAviso } >= 8 }.randomOrNull()?.let { it to null }
    }

    /** null si quedó activado; si no, por qué. La clave la revisa el servidor: la app no la conoce. */
    suspend fun activarIntimo(clave: String): String? = try {
        if (servidor.clave(clave)) { cambiar { it.copy(clave = clave.trim()) }; null } else "Esa clave no es."
    } catch (e: Fallo) { if (e.message == Servidor.DESCANSAN) "No pude comprobarla: el servidor está apagado o le falta actualizarse. Reinícialo e intenta otra vez." else e.message }
    fun apagarIntimo() = cambiar { it.copy(clave = "") }

    /** Cada 40 mensajes guarda un resumen de lo que ya no cabe en la conversación que lee el modelo. */
    private suspend fun resumirSiHaceFalta(id: String) {
        if (!esPareja(id) || fallos[id] != null) return
        val c = chat(id); val l = c.mensajes.filter { !it.esAviso && it.a > c.resumidoHasta }.dropLast(16); if (l.size < 40) return
        val puntos = try { servidor.resumir(id, turnos(c.copy(mensajes = l.takeLast(60)), id)) } catch (e: Fallo) { return }
        cambiarChat(id) { x -> x.copy(resumidoHasta = l.last().a, recuerdos = if (puntos.isEmpty()) x.recuerdos else Memoria.sumar(x.recuerdos, Recuerdo(puntos.joinToString(" ").take(300), l.last().a, true, Clase.RESUMEN.clave))) }
    }

    fun corregirRecuerdo(id: String, viejo: Recuerdo, texto: String): Boolean {
        val r = motor.revisar(texto); if (texto.isBlank() || r.bloqueado || "injection" in r.marcas) return false
        val n = Memoria.preparar(viejo.copy(text = texto.trim().take(240), at = System.currentTimeMillis(), corregido = true)).let { if (viejo.tipo == Clase.RESUMEN.clave || viejo.tipo == Clase.NOTA.clave) it.copy(tipo = viejo.tipo) else it }
        cambiarChat(id) { c -> c.copy(recuerdos = Memoria.sumar(c.recuerdos - viejo, n)) }; return true
    }
    fun anotarRecuerdo(id: String, texto: String): Boolean {
        val r = motor.revisar(texto); if (texto.isBlank() || r.bloqueado || "injection" in r.marcas || motor.delicado(texto)) return false
        cambiarChat(id) { c -> c.copy(recuerdos = Memoria.sumar(c.recuerdos, Memoria.preparar(Recuerdo(texto.trim().take(240), System.currentTimeMillis(), true)).let { if (it.tipo == Clase.PLAN.clave) it else it.copy(tipo = Clase.NOTA.clave) })) }; return true
    }

    // ---------------------------------------------------------------- tareas: se proponen, se confirman, se hacen, se comprueban y se anotan
    fun permiso(h: Herramienta) = vida.permisos[h.clave].let { if (it == null || it == Permiso.SOLO && h.delicada) Permiso.PREGUNTAR else it }
    fun permitir(h: Herramienta, p: Permiso) = cambiar { it.copy(permisos = it.permisos + (h.clave to p)) }
    fun descartar(id: String) { propuestas.remove(id) }

    fun confirmar(id: String) {
        val p = propuestas[id] ?: return
        if (haciendo[id] != null) return
        haciendo[id] = "Un momento"
        alcance.launch {
            val (bien, que) = try { ejecutar(id, p) } catch (e: Fallo) { false to e.message!! } finally { haciendo.remove(id) }
            propuestas.remove(id)
            cambiar { it.copy(bitacora = (listOf(Hecho(nuevoId(), p.que.clave, p.texto, System.currentTimeMillis(), bien, que)) + it.bitacora).take(200)) }
            if (!bien || p.que != Herramienta.INVESTIGAR) cambiarChat(id) { it.copy(mensajes = it.mensajes + Mensaje(nuevoId(), AVISO, que, System.currentTimeMillis())) }
        }
    }

    /** Hace una sola cosa y comprueba que de verdad quedó. */
    private suspend fun ejecutar(id: String, p: Propuesta): Pair<Boolean, String> {
        val t = System.currentTimeMillis()
        if (permiso(p.que) == Permiso.NUNCA) return false to "Esa tarea está apagada en LÍA CORE."
        return when (p.que) {
            Herramienta.RECORDATORIO -> {
                if (p.cuando <= t) return false to "Esa hora ya pasó. No se creó el recordatorio."
                val r = Recordatorio(nuevoId(), p.texto, p.cuando, id); cambiar { it.copy(recordatorios = it.recordatorios + r) }; alProgramar()
                (vida.recordatorios.any { it.id == r.id }).let { it to if (it) "Recordatorio listo: ${p.texto}" else "No se pudo guardar el recordatorio." }
            }
            Herramienta.PUBLICAR -> when (val r = programar(id, p.texto, emptyList(), p.cuando)) { is Publicado.Si -> vida.programadas.any { it.id == r.id }.let { it to if (it) "Publicación programada" else "No se pudo programar." }; else -> false to "Ese texto no se puede publicar." }
            Herramienta.RECORDAR -> anotarRecuerdo(id, p.texto).let { it to if (it) "${nombre(id)} lo va a recordar" else "Eso no se puede guardar: parece un dato delicado, como una contraseña o algo de salud." }
            Herramienta.OLVIDAR -> { cambiarChat(id) { c -> c.copy(recuerdos = c.recuerdos.filter { it != p.recuerdo }) }; chat(id).recuerdos.none { it == p.recuerdo }.let { it to if (it) "${nombre(id)} ya lo olvidó" else "No se pudo borrar." } }
            Herramienta.INVESTIGAR -> investigar(id, p.texto)
        }
    }

    private suspend fun investigar(id: String, pregunta: String): Pair<Boolean, String> {
        val r = motor.revisar(pregunta); if (r.bloqueado || "sexual" in r.marcas) return false to "Ese tema no se puede investigar aquí."
        haciendo[id] = "Buscando fuentes"
        val fuentes = investigador.buscar(pregunta); if (fuentes.isEmpty()) return false to "No encontré páginas públicas sobre eso, o no hay internet. No se hizo ningún informe."
        haciendo[id] = if (fuentes.size == 1) "Leyendo 1 fuente" else "Leyendo ${fuentes.size} fuentes"
        val x = servidor.investigar(pregunta, fuentes).let { if (fuentes.any { f -> !f.soloTitular }) it else it.copy(dudas = listOf("Solo encontré titulares de noticias; no leí ninguna nota completa.") + it.dudas) }.copy(id = nuevoId(), pregunta = pregunta, a = System.currentTimeMillis(), fuentes = fuentes)
        cambiar { it.copy(informes = (listOf(x) + it.informes).take(60)) }
        val m = Mensaje(nuevoId(), id, x.resumen, x.a, informe = x.id); cambiarChat(id) { it.copy(mensajes = it.mensajes + m, sinLeer = if (abierto != id) it.sinLeer + 1 else 0) }; alLlegar(chat(id), m)
        return true to "Informe de «${pregunta.take(60)}», con ${if (fuentes.size == 1) "1 fuente" else "${fuentes.size} fuentes"}"
    }

    /** Los que ya llegaron a su hora. Se quitan de la lista y quedan escritos en el chat. */
    fun recordatoriosDebidos(t: Long = System.currentTimeMillis()): List<Recordatorio> {
        val l = vida.recordatorios.filter { it.a <= t }; if (l.isEmpty()) return l
        cambiar { it.copy(recordatorios = it.recordatorios - l.toSet()) }
        l.forEach { r -> cambiarChat(r.de) { it.copy(mensajes = it.mensajes + Mensaje(nuevoId(), AVISO, "Recordatorio: ${r.texto}", t)) }; avisar("recordatorio", "Recordatorio: ${r.texto}", r.de) }
        alProgramar(); return l
    }
    fun quitarRecordatorio(id: String) { cambiar { v -> v.copy(recordatorios = v.recordatorios.filter { it.id != id }) }; alProgramar() }
    fun proximaAlarma() = (vida.programadas.map { it.a } + vida.recordatorios.map { it.a } + vida.citas.map { it.a } + agente.cuaderno.avisos.map { it.a }).minOrNull()

    private fun marcar(id: String, e: Estado, solo: Set<String>? = null) = cambiarChat(id) { c -> c.copy(mensajes = c.mensajes.map { if (it.mio && it.estado < e && (solo == null || it.id in solo)) it.copy(estado = e) else it }) }

    fun editarMensaje(id: String, m: String, f: (Mensaje) -> Mensaje) = cambiarChat(id) { c -> c.copy(mensajes = c.mensajes.map { if (it.id == m) f(it) else it }) }
    fun borrarMensajes(id: String, ids: Set<String>) = cambiarChat(id) { c -> ids.forEach { notas.remove(it)?.cancel() }; if (sonando in ids) pararNota(); c.copy(mensajes = c.mensajes.filter { it.id !in ids }, mensajeFijado = c.mensajeFijado?.takeIf { it !in ids }) }
    /** Vacía la conversación y lo que recordaba de ella. */
    fun vaciar(id: String) { vida.entrante?.takeIf { it.personaje == id }?.let { resolver(it.token, false) }; chat(id).mensajes.forEach { notas.remove(it.id)?.cancel() }; pararNota(); trabajos[id]?.cancel(); fallos.remove(id); if (chat(id).esGrupo) cambiarChat(id) { it.copy(mensajes = emptyList(), recuerdos = emptyList()) } else { chats.remove(id); almacen.borrarChat(id) } }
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

    private var feedEn = 0L
    /** Pide una publicación nueva a quien lleva más tiempo sin publicar. [sola]: nadie la pidió, así que si no sale no se dice nada y se intenta más tarde. */
    fun pedirPublicacion(sola: Boolean = false): Job? {
        if (generando != null) return null
        val slug = personajes.map { it.slug }.shuffled().minBy { s -> vida.publicaciones.filter { it.de == s }.maxOfOrNull { it.a } ?: 0 }
        generando = slug; falloFeed = null
        return alcance.launch {
            try {
                val previas = vida.publicaciones.filter { it.de == slug }.take(3).joinToString(" ") { "«${it.texto.take(90)}»" }
                val t = servidor.responder(slug, "", emptyList(), listOf(Servidor.Turno("user", PIDE_PUBLICACION + if (previas.isEmpty()) "" else " No repitas lo que ya publicaste: $previas", System.currentTimeMillis()))).burbujas
                val id = nuevoId()
                val p = Publicacion(id, slug, t.joinToString(" "), System.currentTimeMillis(), potencial = Social.potencial(id, Social.seguidoresDe(slug, vida, ahora) / 9, 0, t.first()))
                cambiar { it.copy(publicaciones = (listOf(p) + it.publicaciones).take(400)) }
            } catch (e: Fallo) { if (sola) feedEn = System.currentTimeMillis() + 30 * 60_000 else falloFeed = e.message } finally { generando = null }
        }
    }

    /** Si el feed está viejo, pide una publicación. Nunca a media plática: el servidor primero te contesta a ti. */
    fun refrescarSiHaceFalta(t: Long = System.currentTimeMillis()): Job? {
        val u = vida.publicaciones.filter { it.de != YO }.maxOfOrNull { it.a } ?: 0
        if (!vida.adulto || ajeno || quieta || t < feedEn || t - u < (if (soloLia) 5 else 2) * 3_600_000L) return null
        if (alTelefono || grabando.isNotEmpty() || trabajos.values.any { it.isActive } || chats.values.any { c -> pendientes(c).isNotEmpty() || t - (c.ultimo?.a ?: 0L) < 10 * 60_000 }) return null
        return pedirPublicacion(true)
    }

    sealed interface Publicado { data class Si(val id: String) : Publicado; data object No : Publicado; data object Ayuda : Publicado }

    fun publicar(texto: String, fotos: List<String>, historia: Boolean): Publicado {
        val r = motor.revisar(texto)
        if (r.bloqueado || "sexual" in r.marcas) return Publicado.No
        if ("crisis" in r.marcas) return Publicado.Ayuda
        val id = nuevoId()
        val t = System.currentTimeMillis()
        cambiar { v -> v.copy(publicaciones = listOf(Publicacion(id, YO, texto.trim(), t, fotos, historia, potencial = if (historia) 0 else Social.potencial(id, Social.seguidores(v, t), fotos.size, texto, v.ajustes.viral))) + v.publicaciones, fanEn = if (historia) v.fanEn else t + 60_000) }
        if (vida.ajustes.viral) hacerseViral(t)
        revisarHitos()
        if (!historia) { if (vida.ajustes.viral) atenderPublicaciones(t) else alcance.launch { personajes.map { it.slug }.shuffled().take(2).forEach { comentar(id, it) } } }
        return Publicado.Si(id)
    }

    // ---------------------------------------------------------------- modo viral: cifras simuladas; los comentarios y mensajes los escribe el modelo
    fun ponerViral(si: Boolean) { ajustar { it.copy(viral = si) }; if (si) hacerseViral() }
    fun hacerseViral(t: Long = System.currentTimeMillis()) {
        if (!vida.adulto || !vida.ajustes.viral || vida.viralDesde != 0L) return
        cambiar { v -> v.copy(viralDesde = t, publicaciones = v.publicaciones.map { if (it.de == YO && !it.historia) it.copy(potencial = maxOf(it.potencial, Social.potencial(it.id, 0, it.fotos.size, it.texto, true))) else it }) }
    }
    private fun reciente(t: Long) = vida.publicaciones.filter { it.de == YO && !it.historia && t - it.a < 2 * 86_400_000L && visto(it.fotos)?.sexual != true && it.fotos.none { f -> vida.miradas[f]?.prohibida == true } }

    private var atencion: Job? = null
    private var intentoAtender = 0L
    private val noPudo = HashSet<String>()
    /** Cada personaje comenta tus publicaciones de estos dos días. Lo que no salió porque el servidor descansaba se intenta después. */
    fun atenderPublicaciones(t: Long = System.currentTimeMillis()): Job? {
        if (!vida.ajustes.viral || !vida.adulto || ajeno || quieta) return null
        if (atencion?.isActive == true) return atencion
        if (t - intentoAtender < 60_000 && vida.publicaciones.none { it.de == YO && it.a > intentoAtender }) return null
        intentoAtender = t
        fun faltan() = reciente(t).flatMap { p -> personajes.map { it.slug }.filter { s -> p.comentarios.none { it.de == s } && "${p.id}:$s" !in noPudo }.shuffled().map { p.id to it } }
        if (faltan().isEmpty()) return null
        return alcance.launch {
            while (true) { val (id, s) = faltan().firstOrNull() ?: break; if (!comentar(id, s)) break; if (vida.publicaciones.none { it.id == id && it.comentarios.any { c -> c.de == s } }) noPudo += "$id:$s" }
        }.also { atencion = it }
    }

    /** A quién le toca escribirte por tu última publicación: una vez cada quien, despierto y sin dejarte dos mensajes seguidos. */
    fun fanQueSigue(t: Long): Pair<Personaje, Publicacion>? {
        val i = vida.ajustes.iniciativa
        if (!vida.ajustes.viral || !vida.adulto || ajeno || quieta || t < vida.fanEn || t < i.pausa || vida.fans.values.count { t - it < 86_400_000 } >= FANS_AL_DIA) return null
        if (!enHorario(i, java.util.Calendar.getInstance().apply { timeInMillis = t }[java.util.Calendar.HOUR_OF_DAY])) return null
        if (chats.values.any { c -> c.mensajes.any { it.mio && t - it.a < 86_400_000 && motor.crisis(it.texto) } }) return null
        val p = reciente(t).maxByOrNull { it.a } ?: return null
        return personajes.filter { x -> val c = chat(x.slug); val u = c.ultimo
            "${p.id}:${x.slug}" !in vida.fans && !c.silenciado && trabajos[x.slug]?.isActive != true && motor.bloque(x, t)?.kind != "sleep" && (u == null || !u.mio && u.a < p.a && c.mensajes.any { it.mio && it.a > (vida.fans.filterKeys { k -> k.endsWith(":${x.slug}") }.values.maxOrNull() ?: 0) })
        }.randomOrNull()?.let { it to p }
    }
    suspend fun escribirFan(t: Long = System.currentTimeMillis()): Boolean {
        val (x, p) = fanQueSigue(t) ?: return false; val antes = chat(x.slug)
        val j = alcance.launch {
            val l = try { mirar(p.fotos); servidor.responder(x.slug, vida.perfil.nombre, antes.recuerdos, turnos(antes, x.slug), primero = true, x = contexto(antes, "viral", (p.texto.take(140) + (visto(p.fotos)?.let { " (se ve ${it.seVe})" } ?: "")).trim())) } catch (e: Fallo) { cambiar { it.copy(fanEn = System.currentTimeMillis() + 5 * 60_000) }; return@launch }
            if (chat(x.slug).mensajes.size != antes.mensajes.size) return@launch
            val a = System.currentTimeMillis(); cambiar { v -> v.copy(fanEn = a + Random.nextLong(3, 13) * 60_000, fans = (v.fans + ("${p.id}:${x.slug}" to a)).entries.sortedByDescending { it.value }.take(200).associate { it.key to it.value }) }
            quedar(x.slug, l)
            for (b in l.burbujas) { val m = Mensaje(nuevoId(), x.slug, b, System.currentTimeMillis()); cambiarChat(x.slug) { it.copy(mensajes = it.mensajes + m, sinLeer = if (abierto != x.slug) it.sinLeer + 1 else 0) }; alLlegar(chat(x.slug), m) }
        }
        trabajos[x.slug] = j; j.join()
        if (pendientes(chat(x.slug)).isNotEmpty()) contestar(x.slug)
        return chat(x.slug).mensajes.size > antes.mensajes.size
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

    /** Comentario real del personaje. Devuelve false si el servidor descansa: entonces no comenta nadie. */
    private suspend fun comentar(id: String, slug: String): Boolean {
        try {
            mirar(vida.publicaciones.find { it.id == id }?.fotos ?: return true)
            val p = vida.publicaciones.find { it.id == id } ?: return true; val vio = visto(p.fotos)
            if (vio?.sexual == true || p.fotos.any { vida.miradas[it]?.prohibida == true }) return true
            val sin = if (p.fotos.isEmpty() || vio != null) "" else " (${queSubio(p).removePrefix("subió ")}, sin que puedas ver qué hay)"
            val que = (if (p.texto.isEmpty()) "" else ": «${p.texto.take(400)}»") + sin
            val otros = p.comentarios.filter { it.de != YO }.takeLast(3).joinToString(" ") { "«${it.texto.take(70)}»" }
            val t = servidor.responder(slug, vida.perfil.nombre, emptyList(), listOf(Servidor.Turno("user", "${vida.perfil.nombre} publicó en FAME$que. ${if (vida.ajustes.viral) "La publicación se hizo viral. " else ""}Escribe tu comentario público en su publicación: una sola frase corta.${if (otros.isEmpty()) "" else " Ya le comentaron $otros: di algo distinto."}", System.currentTimeMillis(), vio))).burbujas
            anotar(id, slug, t.joinToString(" ")); return true
        } catch (e: Fallo) { return e.codigo in setOf(400, 404, 409, 422, 502) }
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
            try { mirar(p.fotos) } catch (_: Fallo) {}
            val hilo = listOf(Servidor.Turno("character", (p.texto + if (p.fotos.isEmpty()) "" else " (${queSubio(p)} a mi perfil${visto(p.fotos)?.let { v -> "; se ve " + v.seVe } ?: ""})".replace("subió", "subí")).trim().take(700), p.a)) + vida.publicaciones.first { it.id == id }.comentarios.map { Servidor.Turno(if (it.de == p.de) "character" else "user", it.texto, it.a) }
            try { anotar(id, p.de, servidor.responder(p.de, vida.perfil.nombre, emptyList(), hilo).burbujas.joinToString(" ")) } catch (_: Fallo) {} finally { contestando = null }
        }
        return true
    }

    fun publicacion(id: String, f: (Publicacion) -> Publicacion?) = cambiar { v -> v.copy(publicaciones = v.publicaciones.mapNotNull { if (it.id == id) f(it) else it }) }

    // ---------------------------------------------------------------- la red de IA
    /** Guarda lo mínimo de alguien de la red, para que su chat y sus avisos tengan nombre sin conexión. */
    fun conocer(slug: String, c: Conocido) { if (!slug.esDeRed || vida.conocidos[slug] == c) return; cambiar { v -> v.copy(conocidos = v.conocidos + (slug to c)) } }
    fun conocer(p: PerfilRed) = conocer(p.slug, Conocido(p.nombre, p.usuario, p.oficio, p.ciudad, p.bio, p.edad, p.tz, p.despierta, p.duerme))

    /** Pasa a tus notificaciones lo que te tocó en la red y devuelve lo nuevo. */
    fun recibir(l: List<AvisoRed>): List<AvisoRed> {
        val n = l.filter { it.id > vida.redVisto }.sortedBy { it.id }; if (n.isEmpty()) return n
        n.forEach { x -> x.de?.let { q -> if (q.ia && q.slug !in vida.conocidos) conocer(q.slug, Conocido(q.nombre, q.usuario)) } }
        cambiar { v -> v.copy(redVisto = n.last().id, avisos = (n.reversed().map { Aviso(nuevoId(), "red", deRed(it), it.a, it.de?.slug, it.pub?.let { p -> "red:$p" } ?: it.grupo?.let { g -> "grupo:$g" }) } + v.avisos).take(200)) }
        return n
    }
    fun deRed(x: AvisoRed): String { val q = x.de?.nombre ?: "Alguien"; return when (x.tipo) { "sigue", "me gusta" -> "$q ${x.texto}"; "respondió" -> "$q te respondió: «${x.texto}»"; "comentó" -> "$q comentó: «${x.texto}»"; "publicó" -> "$q publicó: «${x.texto}»"; "grupo" -> "$q en un grupo tuyo: «${x.texto}»"; else -> "$q: ${x.texto}" } }

    // ---------------------------------------------------------------- avisos e hitos
    /** Los logros que se pueden alcanzar: sin los demás personajes no hay grupos. */
    val hitos = if (soloLia) Social.HITOS.filter { it.id != "grupo" } else Social.HITOS
    fun avisar(tipo: String, texto: String, de: String? = null, ref: String? = null) = cambiar { it.copy(avisos = (listOf(Aviso(nuevoId(), tipo, texto, System.currentTimeMillis(), de, ref)) + it.avisos).take(200)) }

    /** Celebra solo lo que acaba de pasar de verdad. */
    fun revisarHitos() {
        val t = System.currentTimeMillis()
        ahora = t
        val seg = Social.seguidores(vida, t)
        val nuevos = hitos.filter { it.id !in vida.logros && it.cumple(vida, chats, seg, personajes.map { p -> p.slug }) }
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

    fun fotosEnUso(): Set<String> = enUso().flatMapTo(HashSet()) { if (it.esVideo) listOf(it, it.portada) else listOf(it) } + almacen.fotosApartadas(chats.keys)
    private fun enUso(): Set<String> = buildSet {
        vida.programadas.forEach { addAll(it.fotos) }
        chats.values.forEach { c -> c.foto?.let(::add); c.mensajes.forEach { addAll(it.fotos) } }
        vida.publicaciones.forEach { addAll(it.fotos) }; vida.apariencias.values.forEach { a -> a.foto?.let(::add); a.portada?.let(::add); addAll(a.galeria) }
        vida.perfil.foto?.let(::add); vida.perfil.portada?.let(::add)
    }

    suspend fun servidorVivo() = try { servidor.vivo().also { if (it) ajeno = false } } catch (e: Fallo) { ajeno = true; false }

    /** Con la clave, este teléfono pasa a ser el único que el servidor atiende. null si quedó; si no, por qué. */
    suspend fun entrarAlServidor(clave: String): String? = try {
        if (servidor.entrar(clave)) { ajeno = false; red.ajeno = false; sinContestar().forEach { reintentar(it) }; null } else "Esa clave no es."
    } catch (e: Fallo) { if (e.codigo == 0) "El servidor está apagado o le falta actualizarse. Reinícialo e intenta otra vez." else e.message }
    private fun nuevoPase() = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also { java.security.SecureRandom().nextBytes(it) })

    fun borrarTodo() { vida.entrante?.let { resolver(it.token, false) }; pararNota(); notas.values.forEach { it.cancel() }; notas.clear(); trabajos.values.forEach { it.cancel() }; chats.clear(); fallos.clear(); agente.borrarTodo(); almacen.borrarTodo(); vida = Vida(importado = true, pase = vida.pase, servidor = vida.servidor) }

    /** Chats de la versión anterior (0.4), que vivían en el navegador interno. */
    fun importar(viejo: Map<String, String>) {
        val j = Motor.JSON
        viejo["cfg"]?.let { t -> runCatching { j.decodeFromString<CfgVieja>(t) }.getOrNull()?.let { c -> if (vida.perfil.nombre.isEmpty()) cambiar { v -> v.copy(adulto = c.adult && !c.name.isNullOrBlank(), perfil = v.perfil.copy(nombre = c.name.orEmpty(), desde = System.currentTimeMillis())) } } }
        for ((k, t) in viejo) {
            val slug = k.removePrefix("chat:")
            if (k == slug || !motor.existe(slug) || chats[slug] != null || soloLia && slug != LIA) continue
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
        /** Lo más que se guarda de una llamada. */
        private const val LARGA = 300
        /** Cuántos mensajes viejos se quedan fuera para mandar como mucho [tope]. */
        fun sobran(n: Int, tope: Int) = if (n <= tope) 0 else (n - tope + 13) / 14 * 14
        const val SILENCIO = 60 * 60_000L
        private const val SILENCITO = 24_000 * 2 / 4 // un cuarto de segundo entre frases
        private val NUMERADA = Regex("""^\s*1[.)](\s+|$)""")
        /** Cuántas veces seguidas se pide una frase de un audio. */
        private const val TOMAS = 4
        /** Lo que se espera una frase en una llamada antes de volver a pedirla, en milisegundos. */
        private const val EN_LLAMADA = 20_000
        const val SIN_VOZ = "La voz de Lía no contesta. Si el servidor acaba de reiniciar, espera unos minutos y toca para volver a intentar."
        /** Cuántas fotos de un mismo mensaje se miran, y cuántos te escriben al día por lo que publicas. */
        const val MIRA = 4
        const val FANS_AL_DIA = 10
        val String.esVideo get() = endsWith(".mp4")
        val String.portada get() = "$this.webp"
        const val PIDE_PUBLICACION = "Escribe el texto de tu próxima publicación en FAME: una o dos frases sobre algo concreto de tu día de hoy, para todos tus seguidores. Solo el texto, sin saludarme ni preguntarme nada."
    }
}
