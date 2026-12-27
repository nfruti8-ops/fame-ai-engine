package mx.fame.app

import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.*
import mx.fame.app.lia.*
import mx.fame.app.nucleo.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Los módulos de LÍA: ánimo, memoria, fechas, tareas, investigación e iniciativa. Sin red. */
class LiaTest {
    @get:Rule val carpeta = TemporaryFolder()
    private val motor = Motor(File("src/main/assets/fame.json").readText())
    private val f0 = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    /** Miércoles. */
    private val hoy = f0.parse("2026-05-06 15:30")!!.time
    private fun con(solo: Boolean = true, prueba: suspend CoroutineScope.(() -> Fame) -> Unit) = runBlocking { val h = SupervisorJob(coroutineContext[Job]); val a = CoroutineScope(coroutineContext + h); try { prueba { Fame(motor, carpeta.root, a, "http://127.0.0.1:1/x", soloLia = solo) } } finally { h.cancel() } }

    @Test fun `entiende fechas`() {
        for ((t, e) in listOf(
            "mañana a las 5" to "2026-05-07 17:00", "mañana a las 9 de la mañana" to "2026-05-07 09:00", "a las 8" to "2026-05-06 20:00", "a las 3" to "2026-05-07 15:00", "hoy a las 8 de la noche" to "2026-05-06 20:00",
            "el viernes en la tarde" to "2026-05-08 16:00", "el miércoles a las 10" to "2026-05-13 10:00", "pasado mañana a las 12" to "2026-05-08 12:00", "en media hora" to "2026-05-06 16:00", "en 20 minutos" to "2026-05-06 15:50",
            "en dos horas" to "2026-05-06 17:30", "en una hora y media" to "2026-05-06 17:00", "en 3 días a las 7 pm" to "2026-05-09 19:00", "el 3 de junio a las 11 am" to "2026-06-03 11:00", "el 2 de enero" to "2027-01-02 09:00", "a las 6 y media" to "2026-05-06 18:30",
            "a las 7:45 am" to "2026-05-07 07:45", "mañana al mediodía" to "2026-05-07 12:00", "a las 16:10" to "2026-05-06 16:10", "la próxima semana" to "2026-05-13 09:00", "mañana en la noche" to "2026-05-07 20:00", "a las 12 de la noche" to "2026-05-07 00:00",
        )) assertEquals(t, e, Fechas.leer(t, hoy)?.let { f0.format(it.a) })
        for (t in listOf("hola", "tengo 5 perros", "a las 45", "el 31 de febrero", "a la casa", "hoy a las 2 de la tarde")) assertNull(t, Fechas.leer(t, hoy))
        assertEquals("llamar a mi mamá", Fechas.leer("mañana a las 5 llamar a mi mamá", hoy)!!.resto)
    }

    @Test fun `propone tareas solo cuando se las piden`() {
        fun d(t: String, r: List<Recuerdo> = emptyList()) = Planeador.detectar(t, hoy, r)
        d("Recuérdame mañana a las 5 llamar a mi mamá")!!.let { assertEquals(Herramienta.RECORDATORIO, it.que); assertEquals("Llamar a mi mamá", it.texto); assertEquals("2026-05-07 17:00", f0.format(it.cuando)) }
        assertEquals("Tomar agua", d("amor, recuérdame tomar agua en 20 minutos")!!.texto); assertEquals("Pagar la luz", d("oye recuérdame pagar la luz el viernes")!!.texto)
        d("investiga qué es un agujero negro")!!.let { assertEquals(Herramienta.INVESTIGAR, it.que); assertEquals("qué es un agujero negro", it.texto) }
        d("programa una publicación hoy a las 8 de la noche que diga: ya es viernes")!!.let { assertEquals(Herramienta.PUBLICAR, it.que); assertEquals("ya es viernes", it.texto); assertEquals("2026-05-06 20:00", f0.format(it.cuando)) }
        assertEquals("No me gusta el picante", d("acuérdate de que no me gusta el picante")!!.texto)
        val r = Recuerdo("No me gusta el picante", hoy); assertEquals(r, d("olvida lo del picante", listOf(r))!!.recuerdo); assertNull(d("olvida lo del coche", listOf(r)))
        for (t in listOf("hola amor", "recuérdame algo", "te acuerdas que fuimos al cine?", "recuerda que te amo?", "mañana a las 5 tengo cita", "me recuerdas a mi mamá", "investiga", "olvida lo que dije", "avísame cuando llegues")) assertNull(t, d(t))
    }

    @Test fun `la memoria junta, corrige y clasifica`() {
        fun r(t: String, a: Long = hoy) = Memoria.preparar(Recuerdo(t, a, true))
        var l = emptyList<Recuerdo>()
        for (t in listOf("vivo en Puebla", "me encanta el café con leche", "me encanta muchísimo el café con leche", "mi perro se llama Rocky", "ahora vivo en Mérida")) l = Memoria.sumar(l, r(t))
        assertEquals(listOf("me encanta muchísimo el café con leche", "mi perro se llama Rocky", "ahora vivo en Mérida"), l.map { it.text })
        assertEquals(listOf(Clase.GUSTO, Clase.RELACION, Clase.DATO), l.map(Clase::de))
        val plan = r("mañana tengo examen de mate"); assertEquals(Clase.PLAN, Clase.de(plan)); assertEquals("2026-05-07 09:00", f0.format(plan.para)); assertEquals(Clase.SUCESO, Clase.de(r("ayer fui al cine por fin")))
        assertNull(Memoria.porSeguir(listOf(plan), hoy)); assertEquals(plan, Memoria.porSeguir(listOf(plan), hoy + 24 * 3_600_000L)); assertNull(Memoria.porSeguir(listOf(plan.copy(seguido = true)), hoy + 24 * 3_600_000L)); assertNull(Memoria.porSeguir(listOf(plan), hoy + 5 * 86_400_000L))
        assertEquals("mi perro se llama Rocky", Memoria.buscar(l, "perros").first().text); assertTrue(Memoria.buscar(l, "helicóptero").isEmpty())
        val muchos = (1..350).fold(emptyList<Recuerdo>()) { a, i -> Memoria.sumar(a, Recuerdo("a${i}b c${i}d", i.toLong())) }; assertEquals(Memoria.TOPE, muchos.size); assertEquals(350L, muchos.last().at)
    }

    @Test fun `el animo cambia poco, tiene topes y vuelve solo`() {
        fun s(x: Animo, t: String, m: Set<String> = emptySet(), a: Long = hoy) = Emociones.sentir(x, t, m, 2, a, a)
        val n = Animo(); assertSame(n, s(n, "hoy comí tacos de pastor")) // sin motivo no se mueve nada
        val uno = s(n, "te amo mi amor"); Rasgo.entries.forEach { r -> assertTrue(r.name, kotlin.math.abs(Emociones.valor(uno, r, 2, hoy) - Emociones.valor(n, r, 2, hoy)) <= Emociones.PASO + .001f) }
        var c = n; repeat(60) { c = s(c, "una amiga del trabajo me abrazó, y mi ex también") }
        assertEquals(Rasgo.CELOS.max, Emociones.valor(c, Rasgo.CELOS, 2, hoy), .001f); assertEquals(2, Emociones.nivel(c, Rasgo.CELOS, 2, hoy)); assertEquals(60, c.sucesos.size)
        assertEquals(1, Emociones.nivel(c, Rasgo.CELOS, 2, hoy + 48 * 3_600_000L)) // con las horas se le pasa
        assertEquals(0, Emociones.nivel(c, Rasgo.CELOS, 0, hoy)); assertEquals(2, Emociones.nivel(n, Rasgo.CELOS, 3, hoy))
        var m = n; repeat(10) { m = s(m, "eres una pendeja", setOf("abuse")) }; assertEquals(2, Emociones.nivel(m, Rasgo.FRUSTRACION, 2, hoy)); repeat(4) { m = s(m, "perdóname, lo siento") }; assertTrue(Emociones.nivel(m, Rasgo.FRUSTRACION, 2, hoy) < 2)
        assertFalse(Emociones.enPalabras(m, 2, hoy).any { it.isDigit() || it == '%' })
    }

    @Test fun `solo se conecta a direcciones del servidor`() {
        for (u in listOf("https://obscure-succotash-5v9-8085.app.github.dev", "http://140.84.10.7:8085", "http://127.0.0.1:8085")) assertTrue(u, Servidor.PERMITIDA.matches(u))
        for (u in listOf("http://ejemplo.com:8085", "http://140.84.10.7:80", "http://140.84.10.7:8085/x", "http://yo@140.84.10.7:8085", "https://ejemplo.com", "")) assertFalse(u, Servidor.PERMITIDA.matches(u))
    }

    @Test fun `solo abre paginas publicas`() {
        for (u in listOf("https://es.wikipedia.org/wiki/Luna", "https://ejemplo.com:443/a?b=c")) assertTrue(u, Investigador.segura(u))
        for (u in listOf("http://ejemplo.com", "https://127.0.0.1/x", "https://192.168.1.1", "https://localhost/", "https://router.local/", "https://[::1]/", "https://ejemplo.com:8085/", "file:///etc/hosts", "https://yo:clave@ejemplo.com/", "https://casa/", "javascript:alert(1)", "")) assertFalse(u, Investigador.segura(u))
    }

    @Test fun `lee fuentes y no inventa si no hay`() = runBlocking {
        val pedidas = ArrayList<String>()
        val i = Investigador { u -> pedidas += u; when {
            "generator=search" in u -> """{"query":{"pages":[{"pageid":9,"title":"Torre Eiffel","index":1,"fullurl":"https://es.wikipedia.org/wiki/Torre_Eiffel","touched":"2026-05-01T00:00:00Z"}]}}"""
            "prop=extracts" in u -> """{"query":{"pages":[{"pageid":9,"extract":"La torre Eiffel es una torre de hierro de París.\n\n== Historia ==\n${"Texto que no viene al caso para nada aquí. ".repeat(60)}\nLa torre mide 330 metros de altura con todo y antena."}]}}"""
            "news.google" in u -> """<rss><channel><item><title><![CDATA[Cierran la torre Eiffel &amp; hay fila - El Diario]]></title><link>https://news.google.com/x</link><pubDate>Tue, 05 May 2026 10:00:00 GMT</pubDate><source url="a">El Diario</source></item><item><title>Otra cosa sin nada que ver</title><link>https://news.google.com/y</link></item></channel></rss>"""
            else -> """<html><head><title>Una nota</title><script>var x="malo"</script><meta property="article:published_time" content="2026-04-02T10:00"></head><nav>menú de la página que no importa</nav><p>La nota dice que el boleto cuesta 30 euros por persona adulta.</p></html>""" } }
        val f = i.buscar("¿cuánto mide la torre Eiffel?"); assertEquals(listOf("Wikipedia", "El Diario"), f.map { it.sitio }); assertTrue("330 metros" in f[0].texto && f[0].texto.length <= 880); assertEquals("Cierran la torre Eiffel & hay fila", f[1].titulo); assertEquals("2026-05-05", f[1].fecha); assertTrue(f[1].texto.startsWith("Titular"))
        val p = i.buscar("cuánto cuesta el boleto https://www.ejemplo.com/nota").single(); assertEquals("ejemplo.com", p.sitio); assertEquals("2026-04-02", p.fecha); assertTrue("30 euros" in p.texto && "malo" !in p.texto && "menú" !in p.texto)
        val solo = Investigador { u -> if ("wikipedia" in u) throw java.io.IOException("429") else "<item><title>La torre Eiffel cierra</title><link>https://a.mx/x</link></item>" }; assertTrue(solo.buscar("cuánto mide la torre Eiffel").isEmpty()); assertTrue(solo.buscar("últimas noticias de la torre Eiffel").single().soloTitular)
        assertTrue(pedidas.none { "Leo" in it }); assertTrue(Investigador { throw java.io.IOException() }.buscar("la luna").isEmpty()); assertTrue(i.buscar("https://192.168.0.1/admin").isEmpty())
    }

    @Test fun `una tarea se confirma, se comprueba y se anota`() = con { abrir ->
        val f = abrir(); f.cambiar { it.copy(adulto = true) }; var alarmas = 0; f.alProgramar = { alarmas++ }
        f.enviar("mia", "recuérdame mañana a las 5 llamar a mi mamá"); val p = f.propuestas["mia"]!!
        assertTrue(f.vida.recordatorios.isEmpty() && f.vida.bitacora.isEmpty()); assertEquals("recordatorio", f.contexto(f.chat("mia")).tarea); assertTrue(f.chat("mia").recuerdos.isEmpty())
        f.confirmar("mia"); withTimeout(5_000) { while (f.vida.bitacora.isEmpty()) delay(20) }
        assertEquals(p.cuando, f.vida.recordatorios.single().a); assertTrue(f.vida.bitacora.single().bien); assertEquals(1, alarmas); assertEquals(p.cuando, f.proximaAlarma()); assertNull(f.propuestas["mia"])
        assertTrue(f.recordatoriosDebidos(p.cuando - 1).isEmpty()); assertEquals("Llamar a mi mamá", f.recordatoriosDebidos(p.cuando).single().texto); assertTrue(f.vida.recordatorios.isEmpty()); assertEquals("Recordatorio: Llamar a mi mamá", f.chat("mia").mensajes.last().texto)
        // sin fuentes no hay informe
        f.investigador = Investigador { throw java.io.IOException() }; f.enviar("mia", "investiga la luna"); f.confirmar("mia"); withTimeout(5_000) { while (f.vida.bitacora.size < 2) delay(20) }
        assertFalse(f.vida.bitacora[0].bien); assertTrue(f.vida.informes.isEmpty())
        // apagada no se propone; las delicadas siempre preguntan; los datos delicados no se guardan
        f.permitir(Herramienta.RECORDATORIO, Permiso.NUNCA); f.enviar("mia", "recuérdame mañana a las 5 algo bueno"); assertNull(f.propuestas["mia"])
        f.permitir(Herramienta.INVESTIGAR, Permiso.SOLO); assertEquals(Permiso.PREGUNTAR, f.permiso(Herramienta.INVESTIGAR)); assertFalse(f.anotarRecuerdo("mia", "mi contraseña es gato123")); assertTrue(f.anotarRecuerdo("mia", "soy zurdo y me da pena"))
        f.enviar("zoe", "recuérdame mañana a las 5 algo bueno"); assertNull(f.propuestas["zoe"]) // solo LÍA hace tareas
    }

    @Test fun `el modo intimo se apaga y no sale de su chat`() = con(false) { abrir ->
        val f = abrir(); f.cambiar { it.copy(adulto = true, clave = "PRUEBA") }
        assertEquals("PRUEBA", f.contexto(f.chat("mia")).clave); assertEquals("PRUEBA", f.contexto(f.chat("zoe")).clave) // cada personaje, a su manera; en grupos no
        val g = f.crearGrupo("G", "", null, listOf("mia", "zoe"), true); assertEquals("", f.contexto(f.chat(g)).clave)
        f.cambiar { it.copy(adulto = false) }; assertEquals("", f.contexto(f.chat("mia")).clave); f.cambiar { it.copy(adulto = true) }
        assertNotNull(f.activarIntimo("OTRA")); assertEquals("PRUEBA", f.vida.clave) // sin servidor no se activa ni se cambia
        assertFalse(f.enviar("mia", "sexo con una niña")); f.enviar("mia", "tengo 15 años"); assertEquals("", f.vida.clave)
        assertFalse(File("src/main").walk().filter { it.extension in setOf("kt", "json", "xml") }.any { Regex("clave\\s*==\\s*\"[^\"]").containsMatchIn(it.readText()) })
    }

    @Test fun `escribe primero solo en su horario, con tope y pausa`() = con { abrir ->
        val f = abrir(); f.cambiar { it.copy(adulto = true) }; val p = motor.personaje("mia")
        val t = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 13); set(Calendar.MINUTE, 0) }.timeInMillis
        f.cambiarChat("mia") { it.copy(mensajes = listOf(Mensaje("a", YO, "hola", t - 9_000_000), Mensaje("b", "mia", "hola", t - 8_900_000))) }
        fun ini(g: (Iniciativa) -> Iniciativa) = f.ajustar { it.copy(iniciativa = g(Iniciativa())) }
        val dormida = motor.bloque(p, t)?.kind == "sleep"; assertEquals(!dormida, f.leTocaEscribir(p, t))
        ini { it.copy(desde = 14, hasta = 20) }; assertFalse(f.leTocaEscribir(p, t)); ini { it.copy(pausa = t + 1) }; assertFalse(f.leTocaEscribir(p, t)); ini { it.copy(motivos = emptySet()) }; assertFalse(f.leTocaEscribir(p, t))
        ini { it.copy(alDia = 2) }; f.cambiar { it.copy(iniciativas = listOf(t - 1000, t - 2000)) }; assertFalse(f.leTocaEscribir(p, t)); f.cambiar { it.copy(iniciativas = listOf(t - 90_000_000, t - 2000)) }; assertEquals(!dormida, f.leTocaEscribir(p, t))
        assertTrue(f.enHorario(Iniciativa(desde = 22, hasta = 3), 23) && f.enHorario(Iniciativa(desde = 22, hasta = 3), 1) && !f.enHorario(Iniciativa(desde = 22, hasta = 3), 12))
    }

    @Test fun `el pase del telefono no cambia ni se borra`() = con { abrir ->
        val f = abrir(); val p = f.vida.pase; assertTrue(p, Regex("[A-Za-z0-9_-]{43}").matches(p)); f.almacen.yaMismo(); assertEquals(p, abrir().vida.pase)
        f.borrarTodo(); assertEquals(p, f.vida.pase); assertNotNull(f.entrarAlServidor("x")); assertFalse(f.ajeno)
    }

    @Test fun `todo lo nuevo sobrevive a reiniciar`() = con { abrir ->
        val f = abrir(); f.cambiar { it.copy(adulto = true, informes = listOf(Informe("i", "p", 1, listOf(Fuente("t", "s", "u", "", "x")), "r", listOf(Hallazgo("h", listOf(1))))), permisos = mapOf("recordar" to Permiso.SOLO)) }
        f.ajustar { it.copy(trato = Trato(celos = 3, evitar = listOf("mi ex")), voz = AjustesDeVoz("v", 1.2f)) }; f.enviar("mia", "te amo, mañana tengo examen de mate"); f.anotarRecuerdo("mia", "soy zurdo y me da pena"); f.almacen.yaMismo()
        val d = abrir(); assertEquals(f.vida, d.vida); assertEquals(f.chat("mia"), d.chat("mia")); assertNotNull(d.chat("mia").animo); assertNull(motor.recordar("te amo muchisimo mi vida", 1)); assertTrue(d.chat("mia").recuerdos.any { it.para > 0 })
    }

    /** Con internet y el modelo de verdad: FAME_SERVIDOR y FAME_INTERNET=1. Las páginas se bajan con curl, que ya conoce el proxy de esta computadora. */
    @Test fun `investiga de verdad`() = runBlocking {
        val url = System.getProperty("fame.servidor").orEmpty(); org.junit.Assume.assumeTrue(url.isNotEmpty() && System.getenv("FAME_INTERNET") == "1")
        val i = Investigador { u -> ProcessBuilder("curl", "-sfL", "-m", "40", "--retry", "3", "-A", "FAME/3.0 (Android)", u).start().let { p -> p.inputStream.readBytes().toString(Charsets.UTF_8).also { if (p.waitFor() != 0) throw java.io.IOException("curl $u") } } }
        val s = Servidor("$url/conexion.json", { null }, {}); assertFalse(s.clave("no es esta"))
        for (q in listOf("cuánto mide la torre Eiffel y cuándo se construyó", "últimas noticias de energía solar en México")) {
            val f = i.buscar(q); println("LUNA fuentes: ${f.map { "${it.sitio}: ${it.titulo}" }}"); if (f.isEmpty()) continue; val x = s.investigar(q, f)
            println("LUNA ${x.resumen} | ${x.hallazgos} | a favor ${x.ventajas} | en contra ${x.desventajas} | conviene ${x.recomendaciones} | dudas ${x.dudas} | quitados ${x.descartados}")
            assertTrue(x.hallazgos.isNotEmpty() && x.hallazgos.all { h -> h.fuentes.all { it in 1..f.size } })
        }
    }
}
