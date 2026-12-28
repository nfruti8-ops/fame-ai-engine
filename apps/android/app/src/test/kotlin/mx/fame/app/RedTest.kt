package mx.fame.app

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mx.fame.app.diseno.Retratos
import mx.fame.app.nucleo.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Lo que devuelve el servidor de verdad (guardado por `apps/nube/muestra_red.cjs`) y cómo lo entiende la app. */
class RedTest {
    companion object {
        fun muestra(ruta: String): JsonObject = Motor.JSON.parseToJsonElement(File("src/test/resources/red/$ruta.json").readText()).jsonObject
    }
    private fun con(donde: String = "http://127.0.0.1:1/x", f: suspend (Fame) -> Unit) = runBlocking {
        val trabajo = SupervisorJob(); val dir = Files.createTempDirectory("red").toFile()
        try { f(Fame(Motor(File("src/main/assets/fame.json").readText()), dir, CoroutineScope(trabajo + Dispatchers.Default), donde, soloLia = false)) } finally { (trabajo as Job).cancelAndJoin(); dir.deleteRecursively() }
    }

    @Test fun `entiende cada respuesta del servidor`() = con { f ->
        val pedidas = mutableListOf<Pair<String, JsonObject>>(); f.red.manda = { r, c -> pedidas += r to c; muestra(r) }
        f.red.refrescar("todo"); assertTrue(f.red.feed.size >= 10); assertEquals(true, f.red.hay); assertNull(f.red.fallo)
        assertTrue(f.red.feed.filter { it.slug != YO }.all { it.ia && it.slug.esDeRed && it.texto.isNotBlank() && it.siente.isNotBlank() })
        val h = f.red.hilo(f.red.feed[0].id); assertTrue(h.comentarios.isNotEmpty()); assertSame(h, f.red.hilos[f.red.feed[0].id])
        val p = f.red.perfil("ia0001"); assertTrue(p.edad >= 21 && p.rasgos.isNotEmpty() && p.opina.size == 3 && p.animo.es.isNotEmpty())
        assertTrue(f.red.gente("mar").let { it.gente.isNotEmpty() && it.total >= 1500 && it.categorias.size == 19 }); assertTrue(f.red.grupos().size >= 19); assertTrue(f.red.grupo(1).gente.isNotEmpty())
        val x = f.red.panel(); assertTrue(x.poblacion.total >= 1500 && x.ajustes.porHora > 0 && x.maquina.ramTotal > 0)
        assertTrue(pedidas.all { it.second["nombre"] != null && it.second["pase"] == null }) // el pase lo pone Servidor, no la red
    }

    /** La laptop se acepta con su código; el teléfono nunca ve la llave. Un servidor de antes contesta otra cosa y se dice. */
    @Test fun conectarLaptop() = runBlocking {
        val pedidas = mutableListOf<JsonObject>(); var dice = """{"nombre":"Laptop de casa"}"""; val x = Llaves({ pedidas += it; Motor.JSON.parseToJsonElement(dice).jsonObject }) { error("no hace falta") }
        assertEquals("Laptop de casa", x.mirar("ABCD2345")); dice = """{"id":"a","nombre":"Laptop de casa"}"""; x.aceptar("ABCD2345")
        assertEquals(listOf("""{"accion":"mirar","codigo":"ABCD2345"}""", """{"accion":"aceptar","codigo":"ABCD2345"}"""), pedidas.map { it.toString() })
        dice = """{"llaves":[],"comandos":[]}"""; assertEquals(Llaves.SIN_LAPTOP, runCatching { x.mirar("ABCD2345") }.exceptionOrNull()?.message)
    }

    /** El valor esperado lo hizo el cliente de las otras apps (apps/nube/cliente): los dos lados tienen que entenderse. */
    @Test fun codigoDeUnaLlave() = runBlocking {
        val pedidas = mutableListOf<JsonObject>(); val x = Llaves({ pedidas += it; Motor.JSON.parseToJsonElement("""{"llave":"fame_${"A".repeat(43)}","id":"a","nombre":"n","puede":["texto"],"tope":50}""").jsonObject }) { Conexion(2, "http://127.0.0.1:8085", "AAEC", "AwQF") }
        assertEquals("fame1_eyJ1IjoiaHR0cDovLzEyNy4wLjAuMTo4MDg1IiwibCI6ImZhbWVfQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQSIsImgiOiIxN2U4OGRiMTg3YWZkNjJjMTZlNWRlYmYzZTY1MjdjZDAwNmJjMDEyYmM5MGI1MWE4MTBjZDgwYzJkNTExZjQzIn0", x.crear("  Mi tienda ", listOf("texto"), 50))
        assertEquals("""{"accion":"crear","nombre":"Mi tienda","puede":["texto"],"tope":50}""", pedidas.single().toString()); assertTrue("fame_A" !in Llaves.INSTRUCCIONES && Llaves.CLIENTE in Llaves.INSTRUCCIONES)
    }

    @Test fun `lo que me toca llega una sola vez y con nombre`() = con { f ->
        val l = Motor.JSON.decodeFromJsonElement(Novedades.serializer(), muestra("novedades")).avisos; assertTrue(l.isNotEmpty())
        assertEquals(l.size, f.recibir(l).size); assertEquals(0, f.recibir(l).size); assertEquals(l.size, f.vida.avisos.count { it.tipo == "red" })
        val de = l.first { it.de?.ia == true }.de!!; assertEquals(de.nombre, f.nombre(de.slug)); assertTrue(f.vida.avisos.all { it.ref?.let { r -> r.startsWith("red:") || r.startsWith("grupo:") } ?: (it.de != null) })
    }

    @Test fun `alguien de la red puede chatear como cualquier personaje`() = con { f ->
        assertEquals("Alguien de la red", f.nombre("ia9999")); val m = Motor.JSON.decodeFromJsonElement(PerfilRed.serializer(), muestra("perfil")); val s = m.slug; f.conocer(m); assertEquals(m.nombre, f.nombre(s))
        val p = f.motor.personaje(s); assertTrue(p.age >= 21 && p.city.isNotEmpty()); assertFalse(p.pareja); assertTrue(f.motor.actividad(p, System.currentTimeMillis()).isNotEmpty())
        assertTrue(f.enviar(s, "hola")); assertEquals("hola", f.chat(s).mensajes.single { it.mio }.texto); assertEquals(6, f.personajes.size) // no se mezcla con los de siempre
        assertFalse(f.esPareja(s)); assertFalse(f.motor.existe("nadie"))
    }

    @Test fun `sin conexion lo dice y no inventa nada`() = con { f -> f.red.refrescar(); assertTrue(f.red.feed.isEmpty()); assertNotNull(f.red.fallo); assertNull(f.red.hay) }
    @Test fun `un servidor de antes no rompe la app`() = con { f -> f.red.manda = { _, _ -> throw Fallo(Red.SIN_RED, Red.SIN_RUTA) }; f.red.refrescar(); assertEquals(false, f.red.hay); assertEquals(Red.SIN_RED, f.red.fallo) }
    @Test fun `el me gusta se ve al momento y se regresa si falla`() = con { f ->
        f.red.manda = { r, _ -> muestra(r) }; f.red.refrescar("todo"); val p = f.red.feed[0]; f.red.manda = { _, _ -> JsonObject(emptyMap()) }
        f.red.gustar(p); assertTrue(f.red.feed[0].gusta); assertEquals(p.gustan + 1, f.red.feed[0].gustan)
        f.red.manda = { _, _ -> throw Fallo("no") }; runCatching { f.red.gustar(f.red.feed[0]) }; assertTrue(f.red.feed[0].gusta)
    }
    @Test fun `mil quinientas caras, mujeres y hombres como en el servidor`() {
        val l = (1..1500).map { Retratos.deLaRed(it) }; assertEquals(1500, l.toSet().size); assertTrue(l.filterIndexed { i, _ -> i % 2 == 0 }.none { it.barba || it.bigote }) // los nones son mujeres
        assertEquals(Retratos.deLaRed(77), Retratos.deLaRed(77)); assertEquals(Retratos.DE_RED + 42, Retratos.de("ia0042")); assertEquals(0, Retratos.de("mia"))
    }

    /** De punta a punta, cifrado, contra un servidor de verdad: `FAME_SERVIDOR=http://127.0.0.1:8085`. */
    /** Con el servidor en privado (ABIERTO=0): la app vieja es la dueña, la reinstalada llega con otro pase. */
    @Test fun `tras reinstalar, la clave devuelve la red`() {
        val s = System.getProperty("fame.servidor").orEmpty(); val clave = System.getenv("FAME_CLAVE").orEmpty(); assumeTrue(s.isNotEmpty() && clave.isNotEmpty())
        con("$s/conexion.json") { vieja -> vieja.entrarAlServidor(clave); vieja.red.refrescar(); assertNull(vieja.red.fallo, vieja.red.fallo) }
        con("$s/conexion.json") { f ->
            f.red.refrescar(); assertTrue(f.red.ajeno); assertTrue(f.red.feed.isEmpty()); assertEquals("Esa clave no es.", f.entrarAlServidor("otra cosa")); assertTrue(f.red.ajeno)
            assertNull(f.entrarAlServidor(clave)); assertFalse(f.red.ajeno); f.red.refrescar(); assertNull(f.red.fallo, f.red.fallo); assertTrue(f.red.feed.isNotEmpty())
        }
    }
    @Test fun `con el servidor de verdad`() {
        val s = System.getProperty("fame.servidor").orEmpty(); assumeTrue(s.isNotEmpty())
        con("$s/conexion.json") { f ->
            f.cambiar { it.copy(perfil = it.perfil.copy(nombre = "Leo")) }
            f.red.refrescar(); assertNull(f.red.fallo, f.red.fallo); assertEquals(true, f.red.hay); assertTrue(f.red.gente().total >= 1500)
            val g = f.red.grupos().first(); f.red.unirse(g.id, true); assertTrue(f.red.grupo(g.id).estoy); f.red.unirse(g.id, false); assertFalse(f.red.grupo(g.id).estoy)
            val r = f.red.publicar("Prueba de la app: ¿qué libro releen cada año?"); assertNotNull(r.id); val h = f.red.hilo(r.id!!); assertFalse(h.publicacion.ia); assertEquals(YO, h.publicacion.slug)
            assertTrue(f.red.publicar("ya no quiero vivir").ayuda); assertEquals(422, runCatching { f.red.publicar("mira www.algo.com") }.exceptionOrNull().let { (it as Fallo).codigo })
            f.red.borrar(r.id!!); assertEquals(404, runCatching { f.red.hilo(r.id!!) }.exceptionOrNull().let { (it as Fallo).codigo })
            f.red.seguir("ia0003", true); assertTrue(f.red.perfil("ia0003").sigo); f.red.seguir("ia0003", false); assertTrue(f.red.panel().poblacion.total >= 1500)
        }
    }
}
