package mx.fame.app

import java.io.File
import java.net.URL
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import mx.fame.app.nucleo.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class NucleoTest {
    private val motor = Motor(File("src/main/assets/fame.json").readText())

    /** `pruebas/paridad.sh` escribe lo que deciden Python y JavaScript; Kotlin tiene que decidir lo mismo. */
    @Test fun `las reglas deciden igual que el motor`() {
        val casos = Json.parseToJsonElement(File("src/test/resources/paridad.json").readText()).jsonArray
        val mal = casos.filter { c ->
            val (t, doblado, marcas, bloquea, recuerda) = c.jsonArray.toList()
            val r = motor.revisar(t.jsonPrimitive.content)
            val m = motor.recordar(t.jsonPrimitive.content, 1)
            Motor.doblar(t.jsonPrimitive.content) != doblado.jsonPrimitive.content || r.marcas.sorted() != marcas.jsonArray.map { it.jsonPrimitive.content } ||
                r.bloqueado != bloquea.jsonPrimitive.boolean || (m?.let { if (it.stable) 2 else 1 } ?: 0) != recuerda.jsonPrimitive.int
        }
        assertEquals("distintos: ${mal.take(5)}", 0, mal.size)
        assertTrue(casos.size > 3000)
        println("PARIDAD ${casos.size} frases iguales")
    }

    @Test fun `la actividad sigue el horario`() {
        val casos = Json.parseToJsonElement(File("src/test/resources/horarios.json").readText()).jsonArray
        for (c in casos) { val (s, t, a) = c.jsonArray.toList(); assertEquals(a.jsonPrimitive.content, motor.actividad(motor.personaje(s.jsonPrimitive.content), t.jsonPrimitive.long)) }
        assertTrue(casos.size > 900)
    }

    @Test fun `el simulador solo crece con lo que publicas`() {
        val v = Vida(publicaciones = listOf(Publicacion("a", YO, "hola #uno", 0, potencial = 1000)))
        assertEquals(0, Social.seguidores(Vida(), 9_999_999))
        assertEquals(0, Social.seguidores(v, 0))
        assertTrue(Social.seguidores(v, 3_600_000) in 1..Social.seguidores(v, 36_000_000))
        assertEquals(Social.seguidores(v, 36_000_000), Social.seguidores(v, 36_000_000))
        assertEquals("1.2 mil", Social.corto(1234)); assertEquals("999", Social.corto(999)); assertEquals("1 M", Social.corto(1_000_000))
        assertEquals(0, Social.nivel(9)); assertEquals(1, Social.nivel(10)); assertEquals(1f, Social.progreso(2_000_000))
    }

    /** Foto en el chat y publicación viral, de punta a punta con el modelo real. */
    @Test fun `ven la foto, la comentan y te escriben`() = runBlocking {
        val url = System.getProperty("fame.servidor").orEmpty(); assumeTrue(url.isNotEmpty())
        val dir = java.nio.file.Files.createTempDirectory("fame").toFile(); val hijo = kotlinx.coroutines.SupervisorJob(); val a = kotlinx.coroutines.CoroutineScope(coroutineContext + hijo)
        try {
            val f = Fame(motor, dir, a, "$url/conexion.json", soloLia = false); var miradas = 0
            f.ojos = { miradas++; listOf(java.util.Base64.getEncoder().encodeToString(File("src/test/resources/cartel.jpg").readBytes())) }
            f.cambiar { it.copy(adulto = true, perfil = Perfil("Leo", "leo")) }; f.ajustar { it.copy(iniciativa = Iniciativa(0, 0)) }
            f.enviar("luna", "vamos?", listOf("a.webp")); val r = f.esperarRespuesta("luna", 1); println("LUNA ve la foto: ${r.map { it.texto }}"); assertTrue(r.isNotEmpty() && f.fallos.isEmpty())
            assertTrue(f.vida.miradas.getValue("a.webp").seVe, "concierto" in f.vida.miradas.getValue("a.webp").seVe.lowercase())
            f.publicar("quién va?", listOf("a.webp"), false); f.atenderPublicaciones()!!.join(); val p = f.vida.publicaciones.first { it.de == YO }
            p.comentarios.forEach { println("LUNA comenta ${it.de}: ${it.texto}") }; assertEquals(motor.personajes.map { it.slug }.toSet(), p.comentarios.map { it.de }.toSet()); assertEquals(1, miradas)
            f.cambiar { it.copy(fanEn = 0) }; val quien = f.fanQueSigue(System.currentTimeMillis()); if (quien != null) { assertTrue(f.escribirFan()); println("LUNA le escriben: ${f.vida.fans.keys} ${f.chats.filterKeys { it != "luna" }.values.map { c -> c.mensajes.map { it.texto } }}") }
        } finally { hijo.cancel() }
    }

    /** Contra el servidor real (FAME_SERVIDOR=http://127.0.0.1:8085): mismo cifrado y mismo contrato. */
    @Test fun `habla con el servidor real`() = runBlocking {
        val url = System.getProperty("fame.servidor").orEmpty()
        assumeTrue(url.isNotEmpty())
        var guardada: Conexion? = null
        val s = Servidor("$url/conexion.json", { guardada }, { guardada = it })
        assertTrue(s.vivo())
        var empezo = false
        val r = s.responder("luna", "Leo", emptyList(), listOf(Servidor.Turno("user", "hola, tengo un gato", System.currentTimeMillis()))) { empezo = true }.burbujas
        println("LUNA $r")
        assertTrue(empezo && r.isNotEmpty() && r.all { it.isNotBlank() })
        // Mensaje por mensaje: lo que fue llegando es lo mismo que dice el final, y trae cómo quedó.
        val llegaron = mutableListOf<String>()
        val ch = s.responder("luna", "Leo", emptyList(), listOf(Servidor.Turno("user", "cuéntame algo chistoso que te haya pasado", System.currentTimeMillis())), alBurbuja = { llegaron += it })
        println("LUNA (por partes) $llegaron ${ch.siente}"); assertTrue(llegaron.isNotEmpty()); assertEquals(ch.burbujas, llegaron); assertTrue(!ch.siente.isNullOrEmpty() && ch.pausa == false)
        assertEquals(url, guardada!!.url)
        val t = System.currentTimeMillis(); val solo = s.responder("mia", "Leo", emptyList(), listOf(Servidor.Turno("user", "voy a entrar a clase", t - 9_000_000), Servidor.Turno("character", "va, échale ganas", t - 8_990_000)), primero = true).burbujas
        println("LUNA (Lía escribe primero) $solo"); assertTrue(solo.isNotEmpty())
        // Con otra llave el servidor no abre el mensaje.
        val otra = Sesion(guardada!!.copy(x = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { 9 })))
        val c = URL("$url/v1/estado").openConnection() as java.net.HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.outputStream.use { it.write(otra.pedir("{}", "/v1/estado").datos.toByteArray()) }
        assertEquals(401, c.responseCode)
    }
}
