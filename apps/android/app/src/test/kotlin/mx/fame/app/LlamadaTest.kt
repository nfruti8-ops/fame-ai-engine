package mx.fame.app

import java.io.File
import kotlinx.coroutines.*
import mx.fame.app.lia.*
import mx.fame.app.nucleo.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LlamadaTest {
    @get:Rule val dir = TemporaryFolder()
    private val motor = Motor(File("src/main/assets/fame.json").readText())

    @Test fun instrucciones() {
        assertEquals(.38f, volumenLia("Oye, habla más bajito", .8f))
        assertEquals(.38f, volumenLia("¿Cómo estás?", .38f))
        assertEquals(.8f, volumenLia("habla normal", .38f))
        assertEquals(1f, volumenLia("habla más fuerte", .38f))
        val largo = "Una frase con varias palabras. ".repeat(16).trim()
        val partes = frasesLia(largo)
        assertEquals(largo, partes.joinToString(" "))
        assertTrue(partes.all { it.length <= 140 })
    }

    @Test fun ondaDelAudio() {
        val b = java.nio.ByteBuffer.allocate(48_000).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        repeat(24_000) { b.putShort(if (it < 12_000) 0 else if (it < 18_000) 8_000 else 16_000) }
        val o = ondaDe(b.array(), 4)
        assertEquals(listOf(0, 0, 50, 100), o)
        assertTrue(ondaDe(ByteArray(4_800)).isEmpty()) // silencio: sin ondas inventadas
        assertEquals("0:07", minutos(7_900)); assertEquals("12:05", minutos(725_000))
        val vieja = Motor.JSON.decodeFromString(NotaVoz.serializer(), """{"perfil":1,"siente":"calma","ambiente":""}""")
        assertEquals(0, vieja.dura); assertFalse(vieja.oida)
    }

    @Test fun contextoSeparado() = runBlocking {
        val hijo = SupervisorJob()
        val scope = CoroutineScope(coroutineContext + hijo)
        fun abrir() = Fame(motor, dir.root, scope, "http://127.0.0.1:1/conexion.json")
        try {
            val f = abrir()
            val m = Mensaje("1", YO, "El tren sale a las cinco", 1)
            f.cambiarChat("mia") { it.copy(mensajes = listOf(m), borrador = "sin enviar") }
            f.ajustar { it.copy(voz = it.voz.copy(vozLia = 2)) }
            val voz = f.vozEnVivo { _, _ -> fail() }
            try {
                f.llamarLia("Habla más bajito", voz, { fail() }, {})
                fail("El puerto está cerrado")
            } catch (_: Fallo) { }
            assertEquals(.38f, voz.volumen)
            f.almacen.yaMismo()
            val g = abrir()
            val c = g.chat("mia")
            assertEquals(2, g.vida.ajustes.voz.vozLia)
            assertEquals(listOf(m), c.mensajes)
            assertEquals("sin enviar", c.borrador)
            assertEquals(listOf(m.texto, "Habla más bajito"), g.historialLia(c).map { it.texto })
            assertTrue(g.sinContestar().isEmpty())
            g.olvidarLlamada()
            assertTrue(g.chat("mia").llamada.isEmpty())
            assertEquals(listOf(m), g.chat("mia").mensajes)
        } finally { hijo.cancelAndJoin() }
    }

    @Test fun respaldoEInterrupcion() = runBlocking {
        val dichas = mutableListOf<String>()
        val local = object : Habla {
            override suspend fun falta() = null
            override suspend fun voces() = emptyList<Habla.Opcion>()
            override suspend fun decir(texto: String, voz: String?, velocidad: Float): Boolean {
                dichas += texto
                return true
            }
            override fun callar() {}
            override fun soltar() {}
        }
        val voz = HablaLia(local, { _, _, _, _ -> throw Fallo("sin servicio", 503) }) { _, respaldo -> assertTrue(respaldo) }
        assertTrue(voz.decir("Hola", null, 1f))
        val espera = CompletableDeferred<ByteArray>()
        val otra = HablaLia(local, { _, _, _, _ -> espera.await() }) { _, _ -> fail() }
        val trabajo = async(start = CoroutineStart.UNDISPATCHED) { otra.decir("tarde", null, 1f) }
        otra.callar()
        espera.completeExceptionally(Fallo("sin servicio", 503))
        assertFalse(trabajo.await())
        assertEquals(listOf("Hola"), dichas)
    }

    @Test fun intenciones() {
        listOf("¡Márcame!", "Oye, llámame porfa", "¿me puedes marcar?", "¿Me llamas ahora?", "Márcame que quiero contarte algo").forEach { assertTrue(it, Llamadas.pide(it)) }
        listOf("No me llames", "No me marques", "Me dijo márcame", "Llámame mañana", "Márcame después", "si quieres llámame").forEach { assertFalse(it, Llamadas.pide(it)) }
        assertTrue(Llamadas.ofrece("Te voy a marcar porque te quiero contar algo."))
        assertFalse(Llamadas.ofrece("¿Te marco ahora?"))
        assertFalse(Llamadas.ofrece("No te voy a llamar"))
        val c = Chat("mia", listOf("mia"))
        val t = "Voy a la tienda a comprar algo"
        val a = AjustesDeVoz(vozLia = 2)
        val n = Llamadas.nota(c, t, "alegría", a, 500, false)!!
        assertEquals("calle", n.ambiente)
        assertEquals(2, n.perfil)
        assertNull(Llamadas.nota(c, t, "alegría", a.copy(notas = false), 500, false))
        assertNull(Llamadas.nota(c.copy(nombre = "Grupo"), t, "alegría", a, 500, true))
        assertNull(Llamadas.nota(c.copy(mensajes = listOf(Mensaje("x", "mia", t, 1, nota = n))), t, "calma", a, 10, true))
    }

    @Test fun llamadaDeOtroPersonaje() = runBlocking {
        val hijo = SupervisorJob()
        val scope = CoroutineScope(coroutineContext + hijo)
        try {
            val f = Fame(motor, dir.root, scope, "http://127.0.0.1:1/conexion.json")
            f.cambiar { it.copy(adulto = true) }
            assertTrue(f.enviar("luna", "márcame"))
            val e = f.vida.entrante!!
            assertEquals("luna", e.personaje)
            assertNull(f.resolver("incorrecto", true))
            assertEquals("luna", f.resolver(e.token, true))
            assertNull(f.resolver(e.token, true))
            assertTrue(f.sinContestar().isEmpty())
            f.cambiarChat("luna") { it.copy(llamada = listOf(Mensaje("v", "luna", "Hola, ¿estás ahí?", System.currentTimeMillis()))) }
            assertEquals(1, f.chat("luna").mensajes.size)
            assertEquals(2, f.historialLia(f.chat("luna")).size)
            assertTrue(f.historialLia(f.chat("mia")).isEmpty())
            f.enviar("mia", "llámame")
            assertNull(f.resolver(f.vida.entrante!!.token, false))
            assertNull(f.vida.entrante)
            f.cambiar { it.copy(entrante = Entrante("mia", "caducada", 5L)) }
            assertNull(f.resolver("caducada", true))
        } finally { hijo.cancelAndJoin() }
    }
}
