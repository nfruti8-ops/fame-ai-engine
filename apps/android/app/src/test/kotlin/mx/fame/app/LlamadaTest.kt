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

    /** Nunca suena otra voz: si la suya no contesta, no se oye nada y se avisa. */
    @Test fun sinSuVozNoHablaNadieMas() = runBlocking {
        var veces = 0
        val voz = HablaLia({ _, _, _, _ -> veces++; throw Fallo("sin servicio", 503) }, intentos = 3) { _, _ -> fail() }
        assertFalse(voz.decir("Hola", 1f)); assertEquals(3, veces)
        val espera = CompletableDeferred<ByteArray>()
        val otra = HablaLia({ _, _, _, _ -> espera.await() }) { _, _ -> fail() }
        val trabajo = async(start = CoroutineStart.UNDISPATCHED) { otra.decir("tarde", 1f) }
        otra.callar()
        espera.completeExceptionally(Fallo("sin servicio", 503))
        assertFalse(trabajo.await())
    }

    @Test fun intenciones() {
        listOf("¡Márcame!", "Oye, llámame porfa", "¿me puedes marcar?", "¿Me llamas ahora?", "Márcame que quiero contarte algo").forEach { assertTrue(it, Llamadas.pide(it)) }
        listOf("No me llames", "No me marques", "Me dijo márcame", "Llámame mañana", "Márcame después", "si quieres llámame").forEach { assertFalse(it, Llamadas.pide(it)) }
        assertTrue(Llamadas.ofrece("Te voy a marcar porque te quiero contar algo."))
        assertFalse(Llamadas.ofrece("¿Te marco ahora?"))
        assertFalse(Llamadas.ofrece("No te voy a llamar"))
        val c = Chat("mia", listOf("mia"))
        val t = "Voy a la tienda a comprar algo de cenar porque en la casa ya no hay nada de nada"
        val a = AjustesDeVoz(vozLia = 2)
        val n = Llamadas.nota(c, t, "alegría", a, 500, false)!!
        assertEquals("calle", n.ambiente)
        assertEquals(2, n.perfil)
        assertNull(Llamadas.nota(c, t, "alegría", a.copy(notas = false), 500, false))
        listOf("te cuento algo", "voy a la tienda por pan", "no sabes lo que me pasó hoy").forEach { assertNull("nunca un audio de dos segundos: $it", Llamadas.nota(c, it, "alegría", a, 500, true)) }
        assertNull(Llamadas.nota(c.copy(nombre = "Grupo"), t, "alegría", a, 500, true))
        assertNull(Llamadas.nota(c.copy(mensajes = listOf(Mensaje("x", "mia", t, 1, nota = n))), t, "calma", a, 10, true))
    }

    @Test fun llamadaDeOtroPersonaje() = runBlocking {
        val hijo = SupervisorJob()
        val scope = CoroutineScope(coroutineContext + hijo)
        try {
            val f = Fame(motor, dir.root, scope, "http://127.0.0.1:1/conexion.json", soloLia = false)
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
            assertTrue("lo que va a decir al contestar ya se lee", f.porLeer("mia", true).last().let { it.rol == "character" && it.texto.startsWith("Hola") } && f.porLeer("mia", false).none { it.rol == "character" })
            assertNull(f.resolver(f.vida.entrante!!.token, false))
            assertTrue("si no contesta, no cuenta como dicho", f.porLeer("mia", true).none { it.rol == "character" })
            assertNull(f.vida.entrante)
            assertEquals(1, f.vida.sinContestar) // rechazarla cuenta como no contestada
            f.enviar("mia", "márcame"); assertEquals(0, f.vida.sinContestar); assertEquals("mia", f.resolver(f.vida.entrante!!.token, true)); assertEquals(0, f.vida.sinContestar)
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

    @Test fun audiosLargos() {
        listOf("cuéntame algo por audio", "Mándame un audio de tu día", "dímelo en nota de voz", "quiero un audio tuyo", "Grábame un audio contándome qué te vas a poner mañana", "¿me mandas un audio?",
            "Mandame un audio cuéntame que hiciste hoy", "mandame audio", "Mándame el audio de lo que hiciste", "un audio porfa", "audio amor", "quiero escuchar tu voz", "déjame oírte", "cuéntame tu día con tu voz").forEach { assertTrue(it, Llamadas.pideAudio(it)) }
        listOf("más largo", "ese estuvo muy corto", "mándame otro", "uno de un minuto", "duró muy poco").forEach { assertTrue(it, Llamadas.pideAudio(it, true)); assertFalse("sin audio antes: $it", Llamadas.pideAudio(it)) }
        listOf("no, así está bien", "mándame otro mensaje", "jajaja qué risa").forEach { assertFalse(it, Llamadas.pideAudio(it, true)) }
        listOf("te mando un audio al rato", "no me mandes audios", "¿escuchaste mi audio?", "se me descompuso el audio del coche", "cuéntame algo", "ya oí el audio, quiero dormir", "no me mandes el audio", "¿oíste mi voz?").forEach { assertFalse(it, Llamadas.pideAudio(it)) }
    }

    @Test fun audiosDelTamanoYConLoQueLePides() {
        listOf("mándame un audio diciendo que me amas", "mándame un audio diciendo te mando un beso", "mándame un audio diciendo que ya escuchaste mi audio", "mándame un audio corto", "mándame un audio largo contándome tu día", "un audio corto", "audio largo porfa", "un audio cortito",
            "audio diciendo que me extrañas", "un audio de 30 segundos", "un audio de un minuto", "un audio que dure 20 segundos", "un audio de buenas noches", "un audio de lo que hiciste hoy", "di mi nombre en un audio", "dime te amo en un audio", "¿puedes decirme buenas noches en un audio?", "grábame un audio y di mi nombre",
            "quiero un audio tuyo más largo", "saluda a mi mamá en un audio", "mándame un audio donde me digas por qué me quieres, corto").forEach { assertTrue(it, Llamadas.pideAudio(it)) }
        listOf("corto", "más corto", "ahora uno corto", "largo porfa", "pero más larguito", "no tan largo", "no, más largo", "estuvo muy largo", "ahora uno diciendo que me extrañas", "otro diciendo buenas noches", "y otro que diga te amo", "otra vez", "repítelo", "otro", "acórtalo", "te dije largo", "duró 2 segundos")
            .forEach { assertTrue(it, Llamadas.pideAudio(it, true)); assertFalse("sin audio antes: $it", Llamadas.pideAudio(it)) }
        listOf("qué día tan largo", "traigo el pelo muy corto", "no me mandes otro", "ya no", "ahora", "otra vez llegué tarde", "dime qué haces", "qué bonito", "mándame una foto más larga", "la junta estuvo bien larga").forEach { assertFalse(it, Llamadas.pideAudio(it, true)) }
        listOf("mi jefe me mandó un audio diciendo que llegara temprano", "te mandé un audio diciendo que te amo", "ya oí tu audio", "no me mandes audios tan largos", "tengo un audio de mi mamá").forEach { assertFalse(it, Llamadas.pideAudio(it)) }
    }

    @Test fun unRelatoRespiraEnLasComas() {
        val t = "Hoy un cliente me pidió un café helado pero sin nada de leche, y me sentí súper mal porque ya se me había olvidado que eso era justo lo que quería desde el principio. ¿Tú crees? Ya mañana será otro día."
        val l = Llamadas.tomas(t); assertEquals(t, l.joinToString(" ")); assertTrue(l.all { it.length <= 140 }); assertEquals(4, l.size); assertTrue(l[0].endsWith("leche,"))
        val sin = "palabra ".repeat(60).trim(); assertEquals(sin, Llamadas.tomas(sin).joinToString(" ")); assertTrue(Llamadas.tomas("x".repeat(400)).all { it.length <= 140 }); assertTrue(Llamadas.tomas("... ").isEmpty())
    }

    @Test fun reaccionaMientrasPiensa() {
        listOf("me siento mal", "se murió mi perro, estoy triste", "ya no quiero", "hola", "ya no, para").forEach { assertNull(it, Llamadas.reaccion(it, null)) }
        repeat(30) {
            val r = Llamadas.reaccion("oye, ¿qué vas a hacer mañana?", "A ver...")!!; assertTrue(r in Llamadas.REACCIONES); assertNotEquals("A ver...", r)
            assertTrue(Llamadas.reaccion("me fue bien en la bodega", null) in Llamadas.REACCIONES)
        }
    }

    /** El principio de la plática no debe moverse en cada mensaje: si se mueve, el modelo lee todo otra vez. */
    @Test fun platicaRecortadaParejo() {
        assertEquals(0, Fame.sobran(100, 100)); assertEquals(14, Fame.sobran(101, 100)); assertEquals(14, Fame.sobran(114, 100)); assertEquals(28, Fame.sobran(115, 100))
        for (n in 1..3_000) { val s = Fame.sobran(n, 1000); assertEquals(0, s % 14); assertTrue(n - s <= 1000); assertTrue(n <= 1000 || n - s > 1000 - 14) }
    }

    @Test fun llamaDeLaNada() = runBlocking {
        val hijo = SupervisorJob(); val scope = CoroutineScope(coroutineContext + hijo)
        try {
            val f = Fame(motor, dir.root, scope, "http://127.0.0.1:1/conexion.json"); f.cambiar { it.copy(adulto = true) }; val p = motor.personaje("mia"); val hora = 3_600_000L
            fun a(h: Int) = java.util.Calendar.getInstance().apply { set(2026, 11, 22, h, 0, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
            val t = a(18)
            fun platica(hace: Long, cuantos: Int = 6, texto: String = "hola") = f.cambiarChat("mia") { it.copy(mensajes = List(cuantos) { n -> listOf(Mensaje("u$n", YO, texto, t - hace - 60_000L * (cuantos - n), estado = Estado.LEIDO), Mensaje("m$n", "mia", "va", t - hace - 60_000L * (cuantos - n) + 9)) }.flatten()) }
            assertFalse(f.leTocaLlamar(p, t)); platica(2 * hora, 2); assertFalse(f.leTocaLlamar(p, t)) // apenas se conocen
            platica(2 * hora); assertTrue(f.leTocaLlamar(p, t))
            assertFalse(f.leTocaLlamar(p, a(27))); assertFalse(f.leTocaLlamar(p, a(23))) // de noche no suena
            platica(10 * 60_000L); assertFalse(f.leTocaLlamar(p, t)) // acaban de hablar
            platica(2 * hora, texto = "ya no quiero vivir"); assertFalse(f.leTocaLlamar(p, t))
            platica(2 * hora); f.cambiar { it.copy(sinContestar = 2) }; assertFalse(f.leTocaLlamar(p, t)); f.cambiar { it.copy(sinContestar = 0) } // no insiste
            f.cambiar { it.copy(llamoSola = listOf(t - 20 * hora, t - 6 * hora)) }; assertFalse(f.leTocaLlamar(p, t)) // dos al día
            f.cambiar { it.copy(llamoSola = listOf(t - 2 * hora)) }; assertFalse(f.leTocaLlamar(p, t)); f.cambiar { it.copy(llamoSola = emptyList()) }
            f.cambiarChat("mia") { it.copy(silenciado = true) }; assertFalse(f.leTocaLlamar(p, t)); f.cambiarChat("mia") { it.copy(silenciado = false) }
            f.ajustar { it.copy(voz = it.voz.copy(entrantes = false)) }; assertFalse(f.leTocaLlamar(p, t)); f.ajustar { it.copy(voz = it.voz.copy(entrantes = true)) }
            f.ajustar { it.copy(iniciativa = it.iniciativa.copy(pausa = t + hora)) }; assertFalse(f.leTocaLlamar(p, t)); f.ajustar { it.copy(iniciativa = it.iniciativa.copy(pausa = 0)) }
            assertTrue(f.leTocaLlamar(p, t)); f.cambiar { it.copy(llamaEn = 1) }; assertFalse(f.llamarDeLaNada(t)); assertNull(f.vida.entrante) // sin servidor no marca
        } finally { hijo.cancelAndJoin() }
    }

    @Test fun masIniciativaSinPisarLoElegido() = runBlocking {
        val hijo = SupervisorJob(); val scope = CoroutineScope(coroutineContext + hijo); val vieja = setOf("dia", "platica", "planes", "carino")
        suspend fun abre(i: Iniciativa): Iniciativa { val d = dir.newFolder(); val f = Fame(motor, d, scope, "http://127.0.0.1:1/conexion.json"); f.cambiar { it.copy(masIniciativa = false, ajustes = it.ajustes.copy(iniciativa = i)) }; f.almacen.yaMismo(); return Fame(motor, d, scope, "http://127.0.0.1:1/conexion.json").vida.ajustes.iniciativa }
        try {
            assertEquals(Iniciativa(), abre(Iniciativa(alDia = 4, motivos = vieja)))
            assertEquals(2, abre(Iniciativa(alDia = 2, motivos = vieja)).alDia); assertEquals(setOf("dia"), abre(Iniciativa(alDia = 4, motivos = setOf("dia"))).motivos)
        } finally { hijo.cancelAndJoin() }
    }

    /** Lo que no se puede deshacer nunca se adelanta: una hora para llamar, una tarea, el volumen o una emergencia. */
    @Test fun loDelicadoNoSeAdivina() = runBlocking {
        val hijo = SupervisorJob(); val scope = CoroutineScope(coroutineContext + hijo)
        try {
            val f = Fame(motor, dir.root, scope, "http://127.0.0.1:1/conexion.json"); f.cambiar { it.copy(adulto = true) }; val voz = f.vozEnVivo { _, _ -> fail() }
            for (x in listOf("márcame a las 10 de la noche", "habla más bajito", "ya no quiero vivir", "recuérdame mañana a las 5 llamar a mi mamá", "  ")) { f.adivinar("mia", x, voz); assertFalse(x, f.adivinando) }
            f.adivinar("mia", "¿y luego qué pasó?", voz); assertTrue(f.adivinando); assertTrue(f.chat("mia").llamada.isEmpty()); assertTrue(f.chat("mia").mensajes.isEmpty()) // no deja rastro
            f.soltarAdivinada(); assertFalse(f.adivinando)
        } finally { hijo.cancelAndJoin() }
    }

    /** De punta a punta con el modelo y la voz de verdad: FAME_SERVIDOR=http://127.0.0.1:8085. */
    @Test fun audioLargoDeVerdad() = runBlocking<Unit> {
        val url = System.getProperty("fame.servidor").orEmpty(); org.junit.Assume.assumeTrue(url.isNotEmpty())
        val hijo = SupervisorJob(); val scope = CoroutineScope(coroutineContext + hijo)
        try {
            val f = Fame(motor, dir.root, scope, "$url/conexion.json"); f.cambiar { it.copy(adulto = true) }; val a = System.currentTimeMillis()
            assertTrue(f.enviar("mia", "cuéntame algo por audio, de tu día y qué te vas a poner mañana")); withTimeout(170_000) { while (f.chat("mia").mensajes.none { !it.mio && !it.esAviso }) delay(200) }
            val m = f.chat("mia").mensajes.single { !it.mio && !it.esAviso }; println("AUDIO ${m.nota?.dura} ms, listo en ${System.currentTimeMillis() - a} ms: ${m.texto}")
            assertTrue("dura ${m.nota?.dura}", m.nota!!.dura in 24_000..95_000); assertTrue(m.nota!!.onda.isNotEmpty())
            val pcm = File(f.almacen.voz, "${m.id}.pcm"); assertEquals(m.nota!!.dura, (pcm.length() / 48).toInt()); System.getenv("FAME_AUDIO")?.let { pcm.copyTo(File(it), overwrite = true) }
        } finally { hijo.cancelAndJoin() }
    }

    /** Con el servidor de verdad: «corto» sale corto, dice lo que le pidieron, y «de un minuto» dura más o menos un minuto. */
    @Test fun audiosDelTamanoPedidoDeVerdad() = runBlocking<Unit> {
        val url = System.getProperty("fame.servidor").orEmpty(); org.junit.Assume.assumeTrue(url.isNotEmpty())
        val hijo = SupervisorJob(); val scope = CoroutineScope(coroutineContext + hijo)
        try {
            val f = Fame(motor, dir.root, scope, "$url/conexion.json"); f.cambiar { it.copy(adulto = true) }
            for ((pide, dura) in listOf("mándame un audio corto diciendo buenas noches" to 1_500..14_000, "mándame un audio de un minuto diciendo por qué me quieres" to 35_000..95_000)) {
                val a = System.currentTimeMillis(); val van = f.chat("mia").mensajes.count { !it.mio && !it.esAviso }
                assertTrue(f.enviar("mia", pide)); withTimeout(170_000) { while (f.chat("mia").mensajes.count { !it.mio && !it.esAviso } == van) delay(200) }
                val m = f.chat("mia").mensajes.last { !it.mio && !it.esAviso }; println("AUDIO «$pide» ${m.nota?.dura} ms, listo en ${System.currentTimeMillis() - a} ms: ${m.texto}")
                assertTrue("dura ${m.nota?.dura}", m.nota!!.dura in dura); if (dura.first < 2_000) assertTrue(m.texto, "buenas noches" in Motor.doblar(m.texto))
            }
            assertTrue("no dice que el servidor sea viejo", f.chat("mia").mensajes.none { it.esAviso })
        } finally { hijo.cancelAndJoin() }
    }
}
