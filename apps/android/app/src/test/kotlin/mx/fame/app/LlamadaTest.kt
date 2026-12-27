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

    // ------------------------------------------------ llamadas para después
    private fun el(dia: Int, h: Int, m: Int) = java.util.Calendar.getInstance().apply { clear(); set(2027, 0, dia, h, m) }.timeInMillis
    private val martes = el(5, 18, 0) // martes 5 de enero de 2027, 6 de la tarde

    @Test fun `entiende a que hora le pides que marque`() {
        mapOf(
            "márcame como a las 10:30 de la noche" to el(5, 22, 30), "Márcame a las 10:30" to el(5, 22, 30), "oye amor, llámame a las 9 pm porfa" to el(5, 21, 0),
            "me marcas mañana a las 8 de la mañana?" to el(6, 8, 0), "¿me puedes llamar el viernes a las 7 de la noche?" to el(8, 19, 0), "llámame en 20 minutos" to el(5, 18, 20),
            "márcame en media hora" to el(5, 18, 30), "márcame a eso de las 11 de la noche" to el(5, 23, 0), "a las 10 y media me marcas" to el(5, 22, 30), "Quiero que me marques a las 9:15 pm" to el(5, 21, 15),
            "márcame tipo 10:30" to el(5, 22, 30), "márcame 10:30 pm" to el(5, 22, 30), "márcame pasado mañana en la noche" to el(7, 20, 0), "llámame el 14 de febrero a las 9 de la noche" to java.util.Calendar.getInstance().apply { clear(); set(2027, 1, 14, 21, 0) }.timeInMillis,
            "llámame a las 6 de la mañana para despertarme" to el(6, 6, 0), "márcame a la 1 de la tarde" to el(6, 13, 0),
        ).forEach { (t, a) -> val p = Llamadas.cita(t, martes); assertEquals(t, Llamadas.dicho(a, martes), p?.a?.let { Llamadas.dicho(it, martes) }) }
        for ((ya, t, a) in listOf(Triple(el(6, 1, 0), "márcame a las 2", el(6, 2, 0)), Triple(el(5, 22, 0), "márcame a las 12", el(6, 0, 0)), Triple(el(5, 23, 0), "márcame a las 12:30", el(6, 0, 30)), Triple(el(5, 23, 30), "llámame a la 1", el(6, 1, 0)),
            Triple(el(5, 11, 0), "márcame a las 2", el(5, 14, 0)), Triple(el(6, 1, 0), "márcame a las 2 de la tarde", el(6, 14, 0)), Triple(el(6, 0, 30), "márcame a las 14:00", el(6, 14, 0)), Triple(el(5, 22, 0), "márcame mañana a las 2", el(6, 14, 0)), Triple(el(5, 22, 0), "márcame en 13 horas", el(6, 11, 0))))
            assertEquals("$t, dicho ${Llamadas.dicho(ya, ya)}", Llamadas.dicho(a, ya), Llamadas.cita(t, ya)?.a?.let { Llamadas.dicho(it, ya) })
        listOf("Márcame al rato", "llámame mañana", "márcame más tarde").forEach { val p = Llamadas.cita(it, martes); assertNotNull(it, p); assertNull(it, p!!.a) }
        listOf("Márcame", "llámame porfa", "no me marques a las 10", "a las 10 ceno", "recuérdame a las 9 que me llames", "mi mamá me habló a las 8", "mañana voy al cine", "me dijo que a las 5 salía").forEach { assertNull(it, Llamadas.cita(it, martes)) }
        listOf("ya no me marques", "Mejor ya no me llames amor", "cancela la llamada").forEach { assertTrue(it, Llamadas.cancela(it)) }
        assertFalse(Llamadas.cancela("márcame a las 9"))
        assertEquals("hoy a las 10:30 de la noche", Llamadas.dicho(el(5, 22, 30), martes)); assertEquals("mañana a la 1 de la tarde", Llamadas.dicho(el(6, 13, 0), martes)); assertEquals("el viernes 8 de enero a las 7 de la noche", Llamadas.dicho(el(8, 19, 0), martes))
        assertEquals(el(5, 21, 0), Llamadas.promete("va, te marco a las 9 de la noche", martes)); assertNull(Llamadas.promete("¿te marco a las 9?", martes)); assertNull(Llamadas.promete("a las 9 ceno", martes))
        assertFalse("con hora no suena luego luego", Llamadas.ofrece("ya te marco a las 11 de la noche"))
    }

    @Test fun `marca a la hora que le pediste y una sola vez`() = runBlocking {
        val hijo = SupervisorJob(coroutineContext[Job]); val a = CoroutineScope(coroutineContext + hijo)
        try {
            val f = Fame(Motor(File("src/main/assets/fame.json").readText()), dir.root, a, "http://127.0.0.1:1/x"); f.cambiar { it.copy(adulto = true) }
            var suena: Entrante? = null; var alarmas = 0; f.alTimbrar = { suena = it }; f.alProgramar = { alarmas++ }
            f.enviar("mia", "márcame en 20 minutos"); assertNull("todavía no", suena)
            val c = f.vida.citas.single(); assertEquals(c.a, f.proximaAlarma()); assertEquals(1, alarmas)
            assertTrue(f.chat("mia").mensajes.any { it.de == AVISO && "te va a marcar hoy" in it.texto || it.de == AVISO && "te va a marcar mañana" in it.texto })
            assertNotNull(f.contexto(f.chat("mia")).cita)
            f.enviar("mia", "márcame en 20 minutos"); assertEquals("no se repite", 1, f.vida.citas.size)
            f.citasDebidas(c.a - 1); assertNull(suena)
            f.citasDebidas(c.a); assertEquals("mia", suena?.personaje); assertTrue(f.vida.citas.isEmpty()); assertNull(f.proximaAlarma())
            val una = suena; f.citasDebidas(c.a + 60_000); assertEquals("no insiste", una, suena); f.resolver(una!!.token, false)

            f.enviar("mia", "márcame al rato"); assertTrue(f.vida.citas.isEmpty()); assertEquals("sin hora", f.contexto(f.chat("mia")).cita)
            f.enviar("mia", "a las 11 de la noche"); assertEquals(1, f.vida.citas.size)
            f.enviar("mia", "mejor márcame mañana a las 9 de la noche"); assertEquals("la cambia", 1, f.vida.citas.size)
            f.enviar("mia", "ya no me marques"); assertTrue(f.vida.citas.isEmpty()); assertEquals("cancelada", f.contexto(f.chat("mia")).cita); assertNull(f.proximaAlarma())

            f.enviar("mia", "márcame mañana a las 10 de la noche"); f.cumplir("mia", listOf("va, te marco a las diez entonces")); assertEquals("repetir la hora no es otra llamada", 1, f.vida.citas.size)
            f.cumplir("mia", listOf("y también te marco pasado mañana a las 4 de la tarde")); assertEquals("cumple lo que ella dice", 2, f.vida.citas.size)
            f.ajustar { it.copy(voz = it.voz.copy(entrantes = false)) }; f.cumplir("mia", listOf("te marco a las 3 de la tarde")); assertEquals("sin permiso para llamar sola, no", 2, f.vida.citas.size)
            f.vida.citas.forEach { f.quitarCita(it.id) }; assertTrue(f.vida.citas.isEmpty())

            suena = null; f.enviar("mia", "márcame en 10 minutos"); f.citasDebidas(f.vida.citas.single().a + 3 * 3_600_000L)
            assertNull("con el teléfono apagado horas, no suena a deshoras", suena); assertTrue(f.chat("mia").mensajes.last { it.de == AVISO }.texto.contains("te iba a marcar"))
        } finally { hijo.cancel() }
    }
}
