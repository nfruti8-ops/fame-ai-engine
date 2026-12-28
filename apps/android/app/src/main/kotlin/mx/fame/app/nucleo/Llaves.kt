package mx.fame.app.nucleo

import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Una llave para que otra app use la IA. El servidor nunca vuelve a mostrar la llave completa. */
@Serializable
data class LlaveApi(val id: String, val nombre: String, val puede: List<String>, val tope: Int, val creada: Long = 0, val ultima: Long = 0, val usos: Int = 0, val hoy: Int = 0)
@Serializable
data class MisLlaves(val llaves: List<LlaveApi>, val comandos: List<String>, val faltan: List<String> = emptyList(), val topes: List<Int> = listOf(50, 200, 1000))
@Serializable
private data class Nueva(val llave: String)

/** Lo que se pega en la otra app: dirección, llave y huella del servidor. No se guarda en el teléfono. */
class Llaves(private val pedir: suspend (JsonObject) -> JsonObject, private val conexion: suspend () -> Conexion) {
    suspend fun ver(): MisLlaves = Motor.JSON.decodeFromJsonElement(MisLlaves.serializer(), pedir(buildJsonObject { put("accion", "ver") }))
    /** Devuelve el código de conexión. Es la única vez que existe completo. */
    suspend fun crear(nombre: String, puede: List<String>, tope: Int): String {
        val c = conexion()
        val n = Motor.JSON.decodeFromJsonElement(Nueva.serializer(), pedir(buildJsonObject { put("accion", "crear"); put("nombre", nombre.trim().take(40)); putJsonArray("puede") { puede.forEach { add(it) } }; put("tope", tope) }))
        return codigo(c, n.llave)
    }
    /** De qué computadora es el código que enseña la laptop. La llave nunca pasa por el teléfono: el servidor se la da directo a ella. */
    suspend fun mirar(codigo: String): String = pedir(buildJsonObject { put("accion", "mirar"); put("codigo", codigo) })["nombre"]?.let { (it as? JsonPrimitive)?.contentOrNull } ?: throw Fallo(SIN_LAPTOP)
    suspend fun aceptar(codigo: String) { pedir(buildJsonObject { put("accion", "aceptar"); put("codigo", codigo) }) }
    suspend fun borrar(id: String) { pedir(buildJsonObject { put("accion", "borrar"); put("id", id) }) }

    companion object {
        const val SIN_LLAVES = "Tu servidor todavía no trae las llaves. Se actualiza solo en la madrugada, o reinícialo."
        const val SIN_LAPTOP = "Tu servidor todavía no puede conectar laptops. Se actualiza solo en la madrugada, o reinícialo."
        const val LAPTOP = "laptop"; const val LARGO_LAPTOP = 8
        /** La huella deja que la otra app compruebe que habla con tu servidor y no con alguien que se puso en medio. */
        fun codigo(c: Conexion, llave: String): String {
            val b = Base64.getDecoder(); val h = MessageDigest.getInstance("SHA-256").digest(b.decode(c.kem) + b.decode(c.x)).joinToString("") { "%02x".format(it) }
            return "fame1_" + Base64.getUrlEncoder().withoutPadding().encodeToString(buildJsonObject { put("u", c.url); put("l", llave); put("h", h) }.toString().toByteArray())
        }
        /** Nombre y explicación de cada comando. Uno que el servidor agregue después sale con su nombre tal cual. */
        val COMANDOS = mapOf(
            "texto" to ("Texto" to "Contestar, escribir y explicar"), "razonar" to ("Razonamiento" to "Cuentas y problemas, paso a paso"), "pareja" to ("Pareja" to "Platicar con Lía u otro personaje"),
            "resumir" to ("Resumir" to "Textos largos"), "traducir" to ("Traducir" to "A otro idioma"), "corregir" to ("Corregir" to "Ortografía y acentos"), "clasificar" to ("Clasificar" to "Elegir entre tus opciones"),
            "extraer" to ("Sacar datos" to "Nombre, fecha, cantidad…"), "ideas" to ("Ideas" to "Listas de propuestas"), "ver" to ("Ver fotos" to "Describir una imagen"), "voz" to ("Voz" to "Decir frases con la voz de Lía"),
            LAPTOP to ("Laptop" to "El agente, la voz y la cámara en tu computadora"), "imagen" to ("Crear imágenes" to "Falta instalar el motor"), "video" to ("Crear videos" to "Falta instalar el motor"),
        )
        const val CLIENTE = "https://raw.githubusercontent.com/nfruti8-ops/fame-ai-engine/claude/app-sin-configurar/apps/nube/cliente/fame-api.cjs"
        /** Para dárselas a quien haga la otra app, o a un asistente. No llevan la llave. */
        val INSTRUCCIONES = """
            Conecta mi app a mi IA (FAME). Todo pasa por un archivo de Node 20 o más reciente que no instala nada:
            $CLIENTE

            Mi código de conexión empieza con fame1_ y es una contraseña: va en la variable de entorno FAME_CODIGO del servidor de mi app. Nunca en el navegador, en una app de teléfono ni en el repositorio. No me lo pidas por chat: dime dónde ponerlo.

            const { Fame, aWav } = require("./fame-api.cjs");
            const ia = new Fame(process.env.FAME_CODIGO);

            await ia.comandos();                                  // qué puede hacer mi llave
            (await ia.texto("Escribe un aviso", { instrucciones: "Sé breve" })).texto;
            await ia.razonar("Vendo a 35 y me cuesta 22…");        // { pasos, respuesta }
            await ia.pareja([{ role: "user", text: "hola" }], { personaje: "mia", nombre: "Leo" }); // { burbujas, siente }
            await ia.resumir(texto, "puntos");  await ia.traducir(texto, "inglés");  await ia.corregir(texto);
            await ia.clasificar(texto, ["queja", "duda"]);  await ia.extraer(texto, ["nombre", "fecha"]);  await ia.ideas("tema", 5);
            await ia.ver(jpegEnBase64);                            // { descripcion }
            const v = await ia.voz("Hola"); aWav(Buffer.from(v.pcm, "base64"), v.hz); // archivo WAV

            Si mi app está en otro lenguaje: «FAME_CODIGO=… node fame-api.cjs puente» abre http://127.0.0.1:8787/v1 en el mismo equipo, con el formato de chat de OpenAI. El modelo se llama texto, razonar o pareja.

            Ten en cuenta: contesta en segundos o hasta un par de minutos, una petición a la vez y 15 por minuto. Si estoy usando FAME, espera; con error 503 o 429 hay que reintentar después. Si llega aviso: "crisis", muestra una línea de ayuda. La app debe decir que contesta una inteligencia artificial.
        """.trimIndent()
    }
}
