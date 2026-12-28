package mx.fame.app.nucleo

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import mx.fame.app.lia.Fuente
import mx.fame.app.lia.Informe

class Fallo(message: String, val codigo: Int = 0) : Exception(message)

/** Cliente del servidor que ya existe (`apps/nube`). Rutas: estado, entrar, charla, responder, escribir, clave, investigar, resumir, llaves y las de la red de IA. */
class Servidor(private val donde: String, private val guardada: () -> Conexion?, private val guardar: (Conexion) -> Unit, private val pase: () -> String = { "" }, private val otro: () -> OtroServidor? = { null }) {
    private var enlace: Pair<String, Sesion>? = null
    private val conectar = Mutex()
    @Volatile private var vuelta = 0

    /** El servidor contesta a cada teléfono de uno en uno. */
    private val turno = Mutex()

    private fun leer(url: String, cuerpo: String? = null, espera: Int = 280_000): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = espera; c.instanceFollowRedirects = false
            if (cuerpo != null) {
                c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "text/plain")
                c.outputStream.use { it.write(cuerpo.toByteArray()) }
            }
            val s = if (c.responseCode < 400) c.inputStream else c.errorStream
            return c.responseCode to (s?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "")
        } finally { c.disconnect() }
    }

    private suspend fun enlace(): Pair<String, Sesion> = conectar.withLock {
        enlace ?: withContext(Dispatchers.IO) {
            val o = otro(); val v = vuelta
            val fresca = if (o != null) runCatching { presentar(o.url) }.getOrNull()?.also { if (huella(it) != o.huella) throw Fallo(NO_ES) } else runCatching {
                val (s, t) = leer("$donde?${System.currentTimeMillis() / 60_000}", espera = 15_000)
                Motor.JSON.decodeFromString<Conexion>(t).takeIf { s == 200 && it.v == 2 }?.let { if (it.url.isEmpty()) it.copy(url = donde.substringBeforeLast('/')) else it }
            }.getOrNull()?.takeIf { PERMITIDA.matches(it.url) }
            if (fresca != null) guardar(fresca)
            val c = fresca ?: guardada()?.takeIf { o == null || huella(it) == o.huella } ?: throw Fallo(DESCANSAN)
            (c.url to Sesion(c)).also { if (v == vuelta) { enlace = it; actual = c } } // si cambiaron de servidor mientras tanto, esto ya no vale
        }
    }

    /** Las llaves públicas de un servidor que no es el de fábrica. La dirección es la que se dio, no la que él diga. Lanza si no contesta como FAME. */
    private fun presentar(url: String): Conexion { val (s, t) = leer("$url/conexion.json", espera = 15_000); return Motor.JSON.decodeFromString<Conexion>(t).also { require(s == 200 && it.v == 2) }.copy(url = url) }
    /** Lo mismo, para enseñar su huella antes de usarlo. */
    suspend fun conocer(url: String): String = withContext(Dispatchers.IO) { try { huella(presentar(url)) } catch (e: Exception) { throw Fallo("Ahí no contesta un servidor de FAME. Revisa la dirección y que esté encendido.") } }
    /** Cambió el servidor: lo siguiente se conecta desde el principio. */
    fun olvidar() { vuelta++; enlace = null; actual = null; sinCharla = false; sinAdelanto = 0 }

    private suspend fun intentar(ruta: String, cuerpo: String): JsonObject? = try {
        val (url, ses) = enlace()
        withContext(Dispatchers.IO) {
            val p = ses.pedir(cuerpo, ruta)
            Motor.JSON.parseToJsonElement(ses.leer(leer(url + ruta, p.datos).second, ruta, p.id)).jsonObject
        }
    } catch (e: IOException) { null } catch (e: java.security.GeneralSecurityException) { null } catch (e: IllegalArgumentException) { null }

    private suspend fun pedir(ruta: String, cuerpo: JsonObject): JsonObject {
        val t = JsonObject(cuerpo + ("pase" to JsonPrimitive(pase()))).toString()
        // Si falla, el servidor pudo cambiar de dirección o de llave: la busca otra vez.
        val j = intentar(ruta, t) ?: run { enlace = null; intentar(ruta, t) } ?: run { enlace = null; throw Fallo(DESCANSAN) }
        return abrir(j)
    }
    private fun abrir(j: JsonObject): JsonObject {
        val estado = j.getValue("estado").jsonPrimitive.int
        if (estado == 200) return j.getValue("cuerpo").jsonObject
        throw Fallo(if (estado == 502) "No pude contestar esta vez." else j["cuerpo"]?.jsonObject?.get("error")?.jsonPrimitive?.content ?: "Algo falló.", estado)
    }

    /**
     * Las rutas de la red de IA contestan sin pasar por el modelo: no hacen fila con los chats ni tocan su enlace.
     * Lanza [Fallo] con [Red.SIN_RUTA] si el servidor todavía es una versión sin red.
     */
    suspend fun red(ruta: String, cuerpo: JsonObject): JsonObject = aparte("/v1/red/$ruta", cuerpo, Red.SIN_RED)
    /** Las llaves para otras apps. Igual que la red, no hacen fila con los chats. */
    suspend fun llaves(cuerpo: JsonObject): JsonObject = aparte("/v1/llaves", cuerpo, Llaves.SIN_LLAVES)
    /** Con quién se está hablando ahora: dirección y llaves públicas. */
    suspend fun conexion(): Conexion { enlace(); return actual ?: throw Fallo("No hay conexión con tu servidor.") }
    private var actual: Conexion? = null
    private suspend fun aparte(r: String, cuerpo: JsonObject, sinRuta: String): JsonObject {
        val t = JsonObject(cuerpo + ("pase" to JsonPrimitive(pase()))).toString(); var falta = false
        suspend fun una(): JsonObject? = try {
            val (url, ses) = enlace()
            withContext(Dispatchers.IO) { val p = ses.pedir(t, r); val (s, x) = leer(url + r, p.datos, 45_000); if (s == 404) { falta = true; null } else Motor.JSON.parseToJsonElement(ses.leer(x, r, p.id)).jsonObject }
        } catch (e: IOException) { null } catch (e: java.security.GeneralSecurityException) { null } catch (e: IllegalArgumentException) { null }
        val j = una() ?: run { if (falta) throw Fallo(sinRuta, Red.SIN_RUTA); enlace = null; una() } ?: throw Fallo(if (falta) sinRuta else "No hay conexión con tu servidor.", if (falta) Red.SIN_RUTA else 0)
        return abrir(j)
    }

    /** Independiente del turno de texto. Mientras llegan más frases se puede escuchar la primera. */
    suspend fun audio(texto: String, voz: Int, siente: String, suave: Boolean, personaje: String = "mia", ambiente: String = "", espera: Int = 20_000): ByteArray {
        val ruta = "/v1/decir"
        val cuerpo = buildJsonObject {
            put("pase", pase()); put("personaje", personaje); put("texto", texto); put("ambiente", ambiente)
            put("voz", voz); put("siente", siente); put("suave", suave)
        }
        val (url, ses) = enlace()
        return withContext(Dispatchers.IO) {
            val p = ses.pedir(cuerpo.toString(), ruta)
            val (codigo, t) = leer(url + ruta, p.datos, espera)
            if (codigo != 200) throw Fallo("Voz no disponible", codigo)
            val datos = abrir(Motor.JSON.parseToJsonElement(ses.leer(t, ruta, p.id)).jsonObject)
            require(datos.getValue("hz").jsonPrimitive.int == 24000)
            java.util.Base64.getDecoder().decode(datos.getValue("pcm").jsonPrimitive.content).also {
                require(it.size in 4800..720000 && it.size % 2 == 0)
            }
        }
    }

    /**
     * La misma voz, por pedazos conforme se hace: se puede empezar a oír sin esperar la frase completa. Cada renglón viene cifrado y atado a su lugar.
     * Un servidor de antes de la 3.8.4 la manda completa, en un solo renglón. Al cancelar se suelta la conexión y el servidor deja de hacerla.
     */
    suspend fun audioSeguido(texto: String, voz: Int, siente: String, suave: Boolean, personaje: String = "mia", espera: Int = 20_000, alPedazo: (ByteArray) -> Unit) {
        val ruta = "/v1/decir"; var n = 0; var total = 0
        val cuerpo = buildJsonObject { put("pase", pase()); put("personaje", personaje); put("texto", texto); put("ambiente", ""); put("voz", voz); put("siente", siente); put("suave", suave); put("seguido", true) }
        val (url, ses) = enlace(); val p = withContext(Dispatchers.IO) { ses.pedir(cuerpo.toString(), ruta) }
        fun pedazo(j: JsonObject) = java.util.Base64.getDecoder().decode(j.getValue("pcm").jsonPrimitive.content).let { total += it.size; require(it.size % 2 == 0 && total <= 720_000); alPedazo(it) }
        val c = withContext(Dispatchers.IO) { mandar(url + ruta, p.datos, espera) }
        try {
            val estado = recibir(c) { c.responseCode }; if (estado != 200) throw Fallo("Voz no disponible", estado)
            val r = c.inputStream.bufferedReader()
            while (true) {
                val l = recibir(c) { r.readLine() } ?: throw IOException("incompleto")
                val j = Motor.JSON.parseToJsonElement(try { ses.leer(l, ruta, "${p.id}|$n") } catch (e: java.security.GeneralSecurityException) { if (n > 0) throw e; ses.leer(l, ruta, p.id) }).jsonObject; n++
                if ("pcm" in j) pedazo(j) else { val fin = abrir(j); if ("pcm" in fin) pedazo(fin); if (total < 4800) throw Fallo("Voz no disponible", 503); return }
            }
        } finally { if (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true) withContext(Dispatchers.IO) { c.disconnect() } }
    }
    private fun mandar(url: String, datos: String, espera: Int) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = espera; instanceFollowRedirects = false; requestMethod = "POST"; doOutput = true; setRequestProperty("Content-Type", "text/plain"); outputStream.use { it.write(datos.toByteArray()) }
    }

    /** Libera el turno aun si el servidor tarda en cerrar una lectura tras interrumpir. */
    private suspend fun <T> recibir(c: HttpURLConnection, leer: () -> T): T = suspendCancellableCoroutine { espera ->
        espera.invokeOnCancellation { Dispatchers.IO.dispatch(espera.context) { c.disconnect() } }
        Dispatchers.IO.dispatch(espera.context) {
            if (espera.isActive) espera.resumeWith(runCatching(leer))
        }
    }

    private var sinCharla = false // el servidor aún no tiene la ruta que entrega mensaje por mensaje
    /**
     * Cada mensaje llega en cuanto está escrito, en su propio renglón cifrado y atado a su lugar: ni se pueden cambiar de orden ni cortar sin que se note.
     * null si la conexión falló antes del primero; si falla después, lanza: no se vuelve a pedir lo que ya se vio.
     */
    private suspend fun charlar(cuerpo: JsonObject, alBurbuja: suspend (String, String?) -> Unit): JsonObject? {
        val ruta = "/v1/charla"; var n = 0
        val t = JsonObject(cuerpo + ("pase" to JsonPrimitive(pase()))).toString()
        try {
            val (url, ses) = enlace(); val p = withContext(Dispatchers.IO) { ses.pedir(t, ruta) }
            val c = withContext(Dispatchers.IO) { mandar(url + ruta, p.datos, 280_000) }
            try {
                val estado = recibir(c) { c.responseCode }
                if (estado == 404) { sinCharla = true; return null }; if (estado != 200) return null
                val r = c.inputStream.bufferedReader()
                while (true) {
                    val l = recibir(c) { r.readLine() } ?: throw IOException("incompleto")
                    val j = Motor.JSON.parseToJsonElement(ses.leer(l, ruta, "${p.id}|$n")).jsonObject; n++
                    j["burbuja"]?.let { alBurbuja(it.jsonPrimitive.content, j["siente"]?.jsonPrimitive?.content) } ?: return j
                }
            } finally { if (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true) withContext(Dispatchers.IO) { c.disconnect() } }
        } catch (e: IOException) { if (n > 0) throw Fallo(DESCANSAN); return null } catch (e: java.security.GeneralSecurityException) { if (n > 0) throw Fallo(DESCANSAN); return null } catch (e: IllegalArgumentException) { if (n > 0) throw Fallo(DESCANSAN); return null }
    }

    /**
     * LÍA AGENTE. No hace fila con Lía pareja: si ella tiene algo que contestar, el servidor le da el turno y aquí se empieza de nuevo ({otra}).
     * Cada renglón viene cifrado y atado a su lugar, como en [charlar].
     */
    suspend fun agente(cuerpo: JsonObject, alLlegar: (JsonObject) -> Unit): JsonObject {
        val ruta = "/v1/agente"; val leer = "leer" in cuerpo; val t = JsonObject(cuerpo + ("pase" to JsonPrimitive(pase()))).toString(); var dio = false
        suspend fun una(): JsonObject? = try {
            val (url, ses) = enlace(); val p = withContext(Dispatchers.IO) { ses.pedir(t, ruta) }; val c = withContext(Dispatchers.IO) { mandar(url + ruta, p.datos, 400_000) }
            try {
                val estado = recibir(c) { c.responseCode }; if (estado == 404) throw Fallo(Agente.SIN_AGENTE, 404)
                if (estado != 200) null else {
                    val r = c.inputStream.bufferedReader(); var n = 0; var fin: JsonObject? = null
                    while (fin == null) {
                        val l = recibir(c) { r.readLine() } ?: throw IOException("incompleto"); val j = Motor.JSON.parseToJsonElement(ses.leer(l, ruta, "${p.id}|$n")).jsonObject; n++
                        if ("fin" in j) fin = j else { dio = true; alLlegar(j) }
                    }
                    fin
                }
            } finally { if (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true) withContext(Dispatchers.IO) { c.disconnect() } }
        } catch (e: IOException) { null } catch (e: java.security.GeneralSecurityException) { null } catch (e: IllegalArgumentException) { null }
        if (!leer) despertar()
        // Si se cortó, el servidor pudo cambiar de dirección o reiniciarse: se busca otra vez y se empieza de nuevo.
        val j = una() ?: run { if (leer) throw Fallo(DESCANSAN); enlace = null; if (dio) alLlegar(JsonObject(mapOf("otra" to JsonPrimitive(true)))); despertar(); una() } ?: run { enlace = null; throw Fallo(DESCANSAN) }
        return abrir(j)
    }

    private suspend fun despertar() {
        repeat(12) {
            if (pedir("/v1/estado", buildJsonObject {}).getValue("fase").jsonPrimitive.content == "listo") return
            delay(1000)
        }
        throw Fallo(DESCANSAN)
    }

    /** Qué versión corre, si ya ensayó la voz y con qué modelo contesta. Sin versión es de antes de la 3.8; sin dato de la voz, de antes de la 3.8.2; sin modelo, de antes de la 3.10. */
    class Estado(val version: String, val voz: Boolean?, val modelo: String = "")
    suspend fun estado(): Estado? = try { pedir("/v1/estado", buildJsonObject {}).let { Estado(it["version"]?.jsonPrimitive?.content ?: "", it["voz"]?.jsonPrimitive?.booleanOrNull, it["modelo"]?.jsonPrimitive?.content.orEmpty()) } } catch (e: Fallo) { null }
    /** La versión del servidor. Vacía si es de antes de que la dijera; null si no contestó. */
    suspend fun version(): String? = estado()?.version
    /** true si el servidor contesta y el modelo está listo. */
    suspend fun vivo() = runCatching { pedir("/v1/estado", buildJsonObject {})["fase"]?.jsonPrimitive?.content == "listo" }.getOrElse { if ((it as? Fallo)?.codigo == 403) throw it; false }

    class Turno(val rol: String, val texto: String, val a: Long, val vio: Mirada? = null)

    /** Cómo anda el personaje y cómo quieres que te trate. El servidor revisa cada valor. */
    class Contexto(val animo: Map<String, Int> = emptyMap(), val trato: Map<String, Int> = emptyMap(), val evitar: List<String> = emptyList(), val clave: String = "", val tarea: String? = null, val motivo: String? = null, val plan: String = "", val siente: Sentir? = null, val pausa: Boolean = false, /** La llamada para después: cuándo, «sin hora» o «cancelada». */ val cita: String? = null, /** Que lo cuente en una nota de voz larga. */ val audio: Boolean = false, /** Le da gusto en lo que le pide. */ val complaciente: Boolean = false)

    /** Lo que dijo y cómo quedó: qué sintió y si lo íntimo está en pausa (null si el servidor todavía es el anterior). */
    class Respuesta(val burbujas: List<String>, val siente: String? = null, val pausa: Boolean? = null)

    /** Despierta al servidor, pregunta y, si justo se estaba encendiendo, espera y vuelve a preguntar. */
    private suspend fun conServidor(ruta: String, cuerpo: JsonObject, alEmpezar: () -> Unit = {}): JsonObject = turno.withLock {
        despertar(); alEmpezar()
        try { pedir(ruta, cuerpo) } catch (e: Fallo) { if (e.codigo != 503) throw e; despertar(); pedir(ruta, cuerpo) }
    }
    /** Hace de este teléfono el dueño del servidor. */
    suspend fun entrar(c: String): Boolean = turno.withLock { pedir("/v1/entrar", buildJsonObject { put("clave", c.trim().take(60)) }) }["valida"]?.jsonPrimitive?.content == "true"

    suspend fun clave(c: String): Boolean = conServidor("/v1/clave", buildJsonObject { put("clave", c.trim().take(60)) })["valida"]?.jsonPrimitive?.content == "true"

    suspend fun investigar(pregunta: String, fuentes: List<Fuente>): Informe = Motor.JSON.decodeFromJsonElement(Informe.serializer(), conServidor("/v1/investigar", buildJsonObject {
        put("pregunta", pregunta.take(300))
        putJsonArray("fuentes") { fuentes.take(6).forEach { addJsonObject { put("titulo", it.titulo.take(300)); put("sitio", it.sitio.take(100)); put("fecha", it.fecha.take(60)); put("texto", it.texto.take(1_500)) } } }
    }))

    /** Qué se ve en una foto (una imagen) o en un video (varios momentos en orden), en JPEG y base64. */
    suspend fun ver(imagenes: List<String>, video: Boolean): Mirada = Motor.JSON.decodeFromJsonElement(Mirada.serializer(), conServidor("/v1/ver", buildJsonObject { putJsonArray("imagenes") { imagenes.take(4).forEach { add(it) } }; put("video", video) }))

    suspend fun resumir(slug: String, mensajes: List<Turno>): List<String> = conServidor("/v1/resumir", buildJsonObject { put("personaje", slug); mensajes(mensajes.takeLast(60)) })["puntos"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()

    private fun kotlinx.serialization.json.JsonObjectBuilder.mensajes(l: List<Turno>) = putJsonArray("mensajes") { l.forEach { addJsonObject { put("role", it.rol); put("text", it.texto); put("at", it.a); it.vio?.let { v -> put("visto", v.seVe.take(1_500)); if (v.menores) put("menores", true); if (v.sexual) put("sexual", true) } } } }

    private fun platica(slug: String, nombre: String, recuerdos: List<Recuerdo>, mensajes: List<Turno>, x: Contexto, llamada: Boolean) = buildJsonObject {
        put("personaje", slug); put("nombre", nombre.take(40)); if (llamada) put("llamada", true)
        putJsonArray("recuerdos") { recuerdos.takeLast(200).forEach { addJsonObject { put("text", it.text); put("at", it.at); put("stable", it.stable); if (it.tipo == "resumen") put("tipo", "resumen") } } }
        mensajes(mensajes.drop(Fame.sobran(mensajes.size, 1000)))
        if (x.animo.isNotEmpty()) putJsonObject("animo") { x.animo.forEach { (k, v) -> put(k, v) } }
        if (x.trato.isNotEmpty()) putJsonObject("trato") { x.trato.forEach { (k, v) -> put(k, v) } }
        if (x.evitar.isNotEmpty()) putJsonArray("evitar") { x.evitar.take(8).forEach { add(it.take(40)) } }
        if (x.clave.isNotEmpty()) put("clave", x.clave)
        x.siente?.let { putJsonObject("siente") { put("e", it.e); put("a", it.a) } }; if (x.pausa) put("pausa", true)
        if (x.audio) put("audio", true); if (x.complaciente) put("complace", true); x.cita?.let { put("cita", it) }; x.tarea?.let { put("tarea", it) }; x.motivo?.let { put("motivo", it); put("plan", x.plan.take(300)) }
    }

    /** Por teléfono: el servidor va leyendo la plática mientras la persona habla. Si falla no pasa nada, solo contesta más tarde. */
    suspend fun adelantar(slug: String, nombre: String, recuerdos: List<Recuerdo>, mensajes: List<Turno>, x: Contexto, llamada: Boolean = true) {
        if (System.currentTimeMillis() < sinAdelanto) return
        val r = "/v1/adelantar"; val t = JsonObject(platica(slug, nombre, recuerdos, mensajes, x, llamada) + ("pase" to JsonPrimitive(pase()))).toString(); val (url, ses) = enlace()
        withContext(Dispatchers.IO) { if (leer(url + r, ses.pedir(t, r).datos, 60_000).first == 404) sinAdelanto = System.currentTimeMillis() + 600_000 } // un servidor anterior no la tiene
    }
    private var sinAdelanto = 0L

    /** Respuesta real del modelo. Lanza [Fallo] si no la hay: la app nunca inventa una. */
    suspend fun responder(slug: String, nombre: String, recuerdos: List<Recuerdo>, mensajes: List<Turno>, primero: Boolean = false, x: Contexto = Contexto(), llamada: Boolean = false, alSentir: (String?) -> Unit = {}, alBurbuja: (suspend (String) -> Unit)? = null, alEmpezar: () -> Unit = {}): Respuesta {
        val cuerpo = platica(slug, nombre, recuerdos, mensajes, x, llamada)
        fun leer(j: JsonObject) = Respuesta(j.getValue("burbujas").jsonArray.map { it.jsonPrimitive.content }, j["siente"]?.jsonPrimitive?.content, j["pausa"]?.jsonPrimitive?.booleanOrNull)
        if (alBurbuja != null && !primero && !sinCharla) {
            val entregar: suspend (String, String?) -> Unit = { texto, emocion -> alSentir(emocion); alBurbuja(texto) }
            val j = turno.withLock {
                // Por teléfono no se pregunta antes si está listo: es una ida y vuelta más. Si se estaba encendiendo, se espera y se repite.
                if (!llamada) despertar(); alEmpezar()
                suspend fun pide() = charlar(cuerpo, entregar) ?: if (sinCharla) null else { enlace = null; charlar(cuerpo, entregar) } ?: if (sinCharla) null else { enlace = null; throw Fallo(DESCANSAN) }
                val j = pide(); if (llamada && j != null && j["estado"]?.jsonPrimitive?.content == "503") { despertar(); pide() } else j
            }
            if (j != null) return leer(abrir(j))
        }
        return leer(conServidor(if (primero) "/v1/escribir" else "/v1/responder", cuerpo, alEmpezar)).also { r -> if (alBurbuja != null) r.burbujas.forEach { alSentir(r.siente); alBurbuja(it) } }
    }

    companion object {
        const val DESCANSAN = "Lía está descansando ahora. Intenta más tarde."
        const val NO_ES = "Ese servidor ya no es el que diste de alta: su huella cambió. No se le mandó nada. Revísalo en Ajustes, Servidor."
        /** SHA-256 de sus llaves públicas. Es la que enseña el instalador. */
        fun huella(c: Conexion): String { val b = java.util.Base64.getDecoder(); return java.security.MessageDigest.getInstance("SHA-256").digest(b.decode(c.kem) + b.decode(c.x)).joinToString("") { "%02x".format(it) } }
        fun corta(h: String) = h.take(12).chunked(4).joinToString("-")
        private val SITIO = Regex("https?://[A-Za-z0-9]([A-Za-z0-9.-]{0,98}[A-Za-z0-9])?(:\\d{2,5})?")
        /**
         * Lo que se pega para usar otro servidor: el código que da el instalador (trae la huella) o solo la dirección (la huella se compara a ojo). null si no es ninguna.
         * A una dirección sin puerto se le pone el de FAME.
         */
        fun leerCodigo(t: String): Pair<String, String?>? {
            val x = t.filter { !it.isWhitespace() }
            if (x.startsWith("fames1_")) return runCatching {
                val j = Motor.JSON.parseToJsonElement(java.util.Base64.getUrlDecoder().decode(x.removePrefix("fames1_")).toString(Charsets.UTF_8)).jsonObject; val u = j.getValue("u").jsonPrimitive.content; val h = j.getValue("h").jsonPrimitive.content
                (u to h).takeIf { SITIO.matches(u) && Regex("[0-9a-f]{64}").matches(h) }
            }.getOrNull()
            val u = (if ("://" in x) x else "http://$x").trimEnd('/').let { if (Regex("https?://[^:/]+").matches(it) && it.startsWith("http:")) "$it:8085" else it }
            return (u to null).takeIf { SITIO.matches(u) && ('.' in u || "localhost" in u) }
        }
        /** El servidor más viejo con el que esta app hace todo. */
        private const val MINIMA = "3.10.0"
        fun alDia(v: String): Boolean {
            fun n(x: String) = x.split('.').map { it.toIntOrNull() ?: 0 }.let { l -> List(3) { l.getOrElse(it) { 0 } } }
            return n(v).zip(n(MINIMA)).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a > b } ?: true
        }
        val PERMITIDA = Regex("https://[a-z0-9-]+-8085\\.app\\.github\\.dev|http://127\\.0\\.0\\.1:\\d+|http://(\\d{1,3}\\.){3}\\d{1,3}:8085")
    }
}
