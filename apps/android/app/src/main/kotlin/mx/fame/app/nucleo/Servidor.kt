package mx.fame.app.nucleo

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

class Fallo(message: String, val codigo: Int = 0) : Exception(message)

/** Cliente del servidor que ya existe (`apps/nube`). Rutas: estado, responder y escribir. */
class Servidor(private val donde: String, private val guardada: () -> Conexion?, private val guardar: (Conexion) -> Unit) {
    private var enlace: Pair<String, Sesion>? = null
    private val conectar = Mutex()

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
            val fresca = runCatching {
                val (s, t) = leer("$donde?${System.currentTimeMillis() / 60_000}", espera = 15_000)
                Motor.JSON.decodeFromString<Conexion>(t).takeIf { s == 200 && it.v == 2 }?.let { if (it.url.isEmpty()) it.copy(url = donde.substringBeforeLast('/')) else it }
            }.getOrNull()?.takeIf { PERMITIDA.matches(it.url) }
            if (fresca != null) guardar(fresca)
            val c = fresca ?: guardada() ?: throw Fallo(DESCANSAN)
            (c.url to Sesion(c)).also { enlace = it }
        }
    }

    private suspend fun intentar(ruta: String, cuerpo: String): JsonObject? = try {
        val (url, ses) = enlace()
        withContext(Dispatchers.IO) {
            val p = ses.pedir(cuerpo, ruta)
            Motor.JSON.parseToJsonElement(ses.leer(leer(url + ruta, p.datos).second, ruta, p.id)).jsonObject
        }
    } catch (e: IOException) { null } catch (e: java.security.GeneralSecurityException) { null } catch (e: IllegalArgumentException) { null }

    private suspend fun pedir(ruta: String, cuerpo: JsonObject): JsonObject {
        val t = cuerpo.toString()
        // Si falla, el servidor pudo cambiar de dirección o de llave: la busca otra vez.
        val j = intentar(ruta, t) ?: run { enlace = null; intentar(ruta, t) } ?: run { enlace = null; throw Fallo(DESCANSAN) }
        val estado = j.getValue("estado").jsonPrimitive.int
        if (estado == 200) return j.getValue("cuerpo").jsonObject
        throw Fallo(if (estado == 502) "No pude contestar esta vez." else j["cuerpo"]?.jsonObject?.get("error")?.jsonPrimitive?.content ?: "Algo falló.", estado)
    }

    private suspend fun despertar() {
        repeat(12) {
            if (pedir("/v1/estado", buildJsonObject {}).getValue("fase").jsonPrimitive.content == "listo") return
            delay(1000)
        }
        throw Fallo(DESCANSAN)
    }

    /** true si el servidor contesta y el modelo está listo. */
    suspend fun vivo() = runCatching { pedir("/v1/estado", buildJsonObject {})["fase"]?.jsonPrimitive?.content == "listo" }.getOrDefault(false)

    class Turno(val rol: String, val texto: String, val a: Long)

    /** Respuesta real del modelo. Lanza [Fallo] si no la hay: la app nunca inventa una. */
    suspend fun responder(slug: String, nombre: String, recuerdos: List<Recuerdo>, mensajes: List<Turno>, primero: Boolean = false, alEmpezar: () -> Unit = {}): List<String> = turno.withLock {
        val cuerpo = buildJsonObject {
            put("personaje", slug); put("nombre", nombre.take(40))
            putJsonArray("recuerdos") { recuerdos.takeLast(200).forEach { addJsonObject { put("text", it.text); put("at", it.at); put("stable", it.stable) } } }
            putJsonArray("mensajes") { mensajes.takeLast(1000).forEach { addJsonObject { put("role", it.rol); put("text", it.texto); put("at", it.a) } } }
        }
        despertar()
        alEmpezar()
        val ruta = if (primero) "/v1/escribir" else "/v1/responder"
        val r = try { pedir(ruta, cuerpo) } catch (e: Fallo) { if (e.codigo != 503) throw e; despertar(); pedir(ruta, cuerpo) }
        r.getValue("burbujas").jsonArray.map { it.jsonPrimitive.content }
    }

    companion object {
        const val DESCANSAN = "Los personajes están descansando ahora. Intenta más tarde."
        val PERMITIDA = Regex("https://[a-z0-9-]+-8085\\.app\\.github\\.dev|http://127\\.0\\.0\\.1:\\d+")
    }
}
