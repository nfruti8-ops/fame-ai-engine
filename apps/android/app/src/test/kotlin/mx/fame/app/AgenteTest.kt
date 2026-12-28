package mx.fame.app

import java.io.File
import java.util.Base64
import kotlinx.coroutines.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import mx.fame.app.nucleo.*
import mx.fame.app.pantallas.Parte
import mx.fame.app.pantallas.conFormato
import mx.fame.app.pantallas.partes
import mx.fame.app.pantallas.sinFormato
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Los dos modos: que LÍA AGENTE trabaje aparte, que LÍA PAREJA quede como estaba y que cambiar de uno a otro no borre ni revuelva nada. */
class AgenteTest {
    @get:Rule val carpeta = TemporaryFolder()
    private val motor = Motor(File("src/main/assets/fame.json").readText())
    private fun con(prueba: suspend CoroutineScope.(() -> Fame) -> Unit) = runBlocking {
        val hijo = SupervisorJob(coroutineContext[Job]); val a = CoroutineScope(coroutineContext + hijo)
        try { prueba { Fame(motor, carpeta.root, a, "http://127.0.0.1:1/x").also { it.reposo = 5; it.mandarAgente = { _, _ -> throw Fallo(Servidor.DESCANSAN) } } } } finally { hijo.cancel() }
    }
    private fun dice(t: String, aviso: String? = null) = buildJsonObject { put("texto", t); aviso?.let { put("aviso", it) } }
    private suspend fun hasta(que: String, si: () -> Boolean) { withTimeoutOrNull(3_000) { while (!si()) delay(5) } ?: fail("no pasó: $que") }
    private fun textos(c: JsonObject) = c.getValue("mensajes").jsonArray.map { it.jsonObject.getValue("text").jsonPrimitive.content }
    private val dia = 1_800_000_000_000L // un día cualquiera a la 1 de la tarde en México
    private fun Fame.conHistoria(t: Long = System.currentTimeMillis()) = apply {
        cambiar { it.copy(adulto = true, perfil = Perfil("Leo", "leo", desde = 1), ajustes = it.ajustes.copy(iniciativa = Iniciativa(0, 0))) }
        cambiarChat(LIA) { it.copy(mensajes = List(6) { i -> Mensaje("m$i", if (i % 2 == 0) YO else LIA, "secreto de pareja $i", t - 9 * 3_600_000L + i * 1_000) } + Mensaje("fin", LIA, "te extraño", t - 5 * 3_600_000L), recuerdos = listOf(Recuerdo("mi color favorito es el azul", 1), Recuerdo("trabajo en una panadería", 2))) }
    }

    @Test fun `empieza como pareja y cambiar de modo no toca nada suyo`() = con { abrir ->
        val f = abrir().conHistoria(); f.almacen.yaMismo(); assertEquals("quien ya usaba FAME sigue igual", Modo.PAREJA, f.vida.modo); assertFalse("sin usarlo, no guarda nada del agente", File(carpeta.root, "vida.json").readText().contains("modo"))
        val chat = File(carpeta.root, "chats/mia.json").readText(); val vida = f.vida
        f.mandarAgente = { _, _ -> dice("listo") }
        f.usar(Modo.AGENTE); f.agente.enviar("ordena mis pendientes"); hasta("contestó") { f.agente.platica.lineas.size == 2 }; f.agente.saber("abro a las 8"); f.agente.como("háblame de usted"); f.usar(Modo.PAREJA); f.almacen.yaMismo()
        assertEquals("su plática y sus recuerdos, iguales", chat, File(carpeta.root, "chats/mia.json").readText()); assertEquals("sus ajustes, iguales", vida, f.vida)
        val g = abrir(); assertEquals(Modo.PAREJA, g.vida.modo); assertEquals("y lo del agente sigue ahí", listOf("ordena mis pendientes", "listo"), g.agente.platica.lineas.map { it.texto }); assertEquals("abro a las 8", g.agente.cuaderno.saber.single().texto); assertEquals("háblame de usted", g.agente.cuaderno.como)
        g.usar(Modo.AGENTE); g.almacen.yaMismo(); assertEquals("se queda en el modo en que la dejaste", Modo.AGENTE, abrir().vida.modo)
    }

    @Test fun `con el agente, Lia no escribe ni llama sola, pero lo que le pediste si llega`() = con { abrir ->
        val t = java.util.Calendar.getInstance().apply { timeInMillis = dia; set(java.util.Calendar.HOUR_OF_DAY, 13) }.timeInMillis; val f = abrir().conHistoria(t); val p = f.personajes.single()
        // un día y hora en que está despierta y sí le tocaría
        val despierta = (0..23).map { t + it * 3_600_000L }.first { x -> f.leTocaEscribir(p, x) }; f.cambiar { it.copy(publicaciones = listOf(Publicacion("yo1", YO, "miren", despierta - 1_000))) }
        val marca = (0..47).map { t + it * 1_800_000L }.firstOrNull { x -> f.leTocaLlamar(p, x) }
        assertTrue(f.leTocaEscribir(p, despierta)); f.usar(Modo.AGENTE)
        assertFalse(f.leTocaEscribir(p, despierta)); assertFalse(f.escribirPrimero(despierta)); assertNull(f.fanQueSigue(despierta)); assertNull(f.atenderPublicaciones(despierta)); assertNull(f.refrescarSiHaceFalta(despierta + 90 * 86_400_000L)); if (marca != null) assertFalse(f.leTocaLlamar(p, marca))
        val ya = System.currentTimeMillis(); f.cambiar { it.copy(citas = listOf(Cita("c", LIA, ya - 1_000))) }; f.citasDebidas(ya); val e = f.vida.entrante; assertNotNull("la llamada que pediste sí suena", e)
        assertEquals(Modo.AGENTE, f.vida.modo); assertEquals(LIA, f.resolver(e!!.token, true)); assertEquals("al contestarle vuelves con ella", Modo.PAREJA, f.vida.modo); assertTrue(f.leTocaEscribir(p, despierta) || f.vida.entrante == null)
    }

    @Test fun `al agente no le llega nada de la pareja, ni al reves`() = con { abrir ->
        val f = abrir().conHistoria(); f.cambiar { it.copy(clave = "una clave") }; val fue = ArrayList<JsonObject>(); f.mandarAgente = { c, _ -> fue += c; dice("**Listo.**") }
        f.usar(Modo.AGENTE); f.agente.saber("abro a las 8"); f.agente.enviar("hola"); hasta("contestó") { f.agente.platica.lineas.size == 2 }; f.agente.enviar("otra cosa"); hasta("contestó") { f.agente.platica.lineas.size == 4 }
        val c = fue.last { "leer" !in it }; assertEquals(setOf("mensajes", "saber", "nombre", "zona", "herramientas"), c.keys); assertEquals(listOf("hola", "**Listo.**", "otra cosa"), textos(c)); assertEquals("Leo", c.getValue("nombre").jsonPrimitive.content)
        assertTrue(fue.none { x -> listOf("secreto", "extraño", "azul", "panadería", "clave", "animo", "recuerdos").any { it in x.toString() } })
        val suyo = f.turnos(f.chat(LIA), LIA).joinToString { it.texto } + f.chat(LIA).recuerdos.joinToString { it.text }; assertFalse(listOf("abro a las 8", "Listo", "otra cosa").any { it in suyo })
        // solo pasa lo que se pasa a mano, uno por uno
        assertTrue(f.agente.saber("trabajo en una panadería", dePareja = true)); assertEquals(listOf(false, true), f.agente.cuaderno.saber.map { it.dePareja }); assertTrue(f.anotarRecuerdo(LIA, "abro a las 8")); assertEquals(3, f.chat(LIA).recuerdos.size)
    }

    @Test fun `la respuesta llega por trozos y si Lia le gana el turno empieza de nuevo`() = con { abrir ->
        val f = abrir().conHistoria(); val paso = Channel_(); f.mandarAgente = { c, va -> if ("leer" in c) dice("") else { paso.toma(); va.trozo("Primero "); paso.toma(); va.otra(); paso.toma(); va.trozo("Ahora "); va.trozo("sí"); paso.toma(); dice("Ahora sí.") } }
        f.usar(Modo.AGENTE); val g = f.agente; val id = g.platica.id; g.enviar("ayúdame"); hasta("piensa") { g.escribe[id] == "" }
        paso.da(); hasta("va escribiendo") { g.escribe[id] == "Primero " }; paso.da(); hasta("cede") { g.escribe[id] == "" && g.cede[id] == true }; paso.da(); hasta("sigue") { g.escribe[id] == "Ahora sí" }; assertNull(g.cede[id])
        paso.da(); hasta("termina") { g.escribe[id] == null }; assertEquals(listOf("ayúdame", "Ahora sí."), g.platica.lineas.map { it.texto }); assertFalse(g.ocupado); assertEquals("ayúdame", g.cuaderno.platicas.single().titulo)
    }

    @Test fun `detener, seguir, y escribir mientras contesta`() = con { abrir ->
        val f = abrir().conHistoria(); val vistos = ArrayList<List<String>>(); var largo = ""; f.mandarAgente = { c, va -> if ("leer" in c) dice("") else { vistos += textos(c); if (largo.isNotEmpty()) va.trozo(largo); if (vistos.size < 4) awaitCancellation(); dice("ya") } }
        f.usar(Modo.AGENTE); val g = f.agente; val id = g.platica.id
        g.enviar("uno"); hasta("piensa") { vistos.size == 1 }; g.detener(); assertTrue(g.platica.detenida && g.platica.pendiente); assertNull(g.escribe[id]); g.entrar(); delay(30); assertEquals("detenida no sigue sola", 1, vistos.size)
        g.seguir(); hasta("sigue") { vistos.size == 2 }; assertEquals(listOf("uno"), vistos.last())
        largo = "Esto es lo que llevaba escrito"; g.enviar("dos"); hasta("contesta a todo junto") { vistos.size == 3 }; assertEquals(listOf("uno", "dos"), vistos.last()); hasta("lleva algo") { g.escribe[id] == largo }
        g.detener(); assertEquals(largo, g.platica.lineas.last().texto); assertTrue(g.platica.lineas.last().cortada); assertFalse("lo que llevaba cuenta como respuesta", g.platica.pendiente)
        g.enviar("tres"); hasta("termina") { g.platica.lineas.last().texto == "ya" }; assertEquals(listOf("uno", "dos", largo, "tres"), vistos.last())
    }

    @Test fun `al pasar con la pareja se queda quieto y al volver sigue donde iba`() = con { abrir ->
        val f = abrir().conHistoria(); var veces = 0; f.mandarAgente = { c, _ -> if ("leer" in c) dice("") else { if (++veces == 1) awaitCancellation(); dice("terminado") } }
        f.usar(Modo.AGENTE); f.agente.enviar("algo largo"); hasta("empieza") { veces == 1 }; f.usar(Modo.PAREJA); assertFalse(f.agente.ocupado); assertTrue(f.agente.escribe.isEmpty()); assertTrue(f.agente.platica.pendiente)
        f.usar(Modo.AGENTE); f.agente.entrar(); hasta("sigue") { f.agente.platica.lineas.last().texto == "terminado" }; assertEquals(2, f.agente.platica.lineas.size)
        // y si Android cerró la app a la mitad, lo pendiente se retoma
        f.agente.nueva(); veces = 0; f.agente.enviar("otra"); hasta("empieza") { veces == 1 }; f.almacen.yaMismo(); val g = abrir(); g.mandarAgente = { _, _ -> dice("retomado") }; g.agente.ponerseAlDia(); assertEquals(listOf("otra", "retomado"), g.agente.platica.lineas.map { it.texto })
    }

    @Test fun `los fallos se dicen y no se pierde el mensaje`() = con { abrir ->
        val f = abrir().conHistoria(); f.usar(Modo.AGENTE); val g = f.agente; val id = g.platica.id; f.mandarAgente = { _, _ -> throw Fallo(Agente.SIN_AGENTE, 404) }
        g.enviar("hola"); hasta("avisa") { g.fallos[id] != null }; assertEquals(404, g.fallos[id]!!.codigo); assertTrue(g.platica.pendiente); assertNull(g.escribe[id]); g.entrar(); delay(20); assertEquals("no insiste solo", 1, g.platica.lineas.size)
        f.mandarAgente = { _, _ -> dice("") }; g.seguir(); hasta("una respuesta vacía es un fallo") { g.fallos[id]?.codigo == 502 }; f.mandarAgente = { _, _ -> dice("aquí estoy") }; g.seguir(); hasta("contesta") { g.platica.lineas.size == 2 }; assertNull(g.fallos[id])
        assertFalse("lo prohibido no se manda", g.enviar("fotos sexuales de una niña de 12 años")); assertEquals(2, g.platica.lineas.size); assertFalse(g.saber("sexo con una niña de 12 años")); assertFalse(g.como("sexo con una niña de 12 años")); assertFalse(g.enviar("   "))
    }

    @Test fun `si esta en peligro salen las lineas de ayuda antes que la respuesta`() = con { abrir ->
        val f = abrir().conHistoria(); f.usar(Modo.AGENTE); val g = f.agente; var fue: JsonObject? = null; f.mandarAgente = { c, _ -> if ("leer" !in c) fue = c; dice("Aquí estoy contigo.", "crisis") }
        g.enviar("ya no quiero vivir"); assertTrue(g.platica.lineas[1].ayuda); hasta("contesta") { g.platica.lineas.size == 3 }; assertEquals("una sola tarjeta", 1, g.platica.lineas.count { it.ayuda }); assertEquals(listOf("ya no quiero vivir"), textos(fue!!))
    }

    @Test fun `platicas, titulos y lo que sabe`() = con { abrir ->
        val f = abrir().conHistoria(); f.usar(Modo.AGENTE); val g = f.agente; f.mandarAgente = { _, _ -> dice("ok") }
        g.enviar("Necesito un plan para abrir mi panadería en marzo, con presupuesto y permisos"); hasta("ok") { g.platica.lineas.size == 2 }; val a = g.platica.id; g.nueva(); g.nueva(); g.enviar("otra"); hasta("ok") { g.platica.lineas.size == 2 }; val b = g.platica.id
        assertEquals(listOf(b, a), g.cuaderno.platicas.map { it.id }); assertEquals("Necesito un plan para abrir mi panadería en…", g.cuaderno.platicas.last().titulo); g.titular(a, "Panadería"); g.abrir(a); assertEquals(a, g.platica.id); assertEquals(2, g.platica.lineas.size); g.borrador("a medias")
        g.enviar("sigamos"); hasta("ok") { g.platica.lineas.size == 4 }; assertEquals("la última usada va primero", listOf(a, b), g.cuaderno.platicas.map { it.id }); assertEquals("Panadería", g.cuaderno.platicas.first().titulo); assertEquals("", g.platica.borrador)
        g.borrar(a); assertEquals(listOf(b), g.cuaderno.platicas.map { it.id }); assertTrue(g.platica.lineas.isEmpty()); f.almacen.yaMismo(); assertFalse(File(carpeta.root, "agente/platicas/$a.json").exists()); assertTrue(File(carpeta.root, "agente/platicas/$b.json").exists())
        repeat(70) { g.saber("dato número $it") }; assertEquals(Agente.CABEN, g.cuaderno.saber.size); val n = g.cuaderno.saber.first(); assertTrue(g.saber(n.texto.uppercase()).not() || g.cuaderno.saber.size == Agente.CABEN); assertTrue(g.corregir(n, "corregido")); assertEquals("corregido", g.cuaderno.saber.first().texto); g.olvidar(g.cuaderno.saber.first()); assertEquals(Agente.CABEN - 1, g.cuaderno.saber.size)
        f.borrarTodo(); f.almacen.yaMismo(); assertTrue(File(carpeta.root, "agente").walkTopDown().none { it.isFile }); assertTrue(f.agente.cuaderno.platicas.isEmpty()); assertEquals(Modo.PAREJA, f.vida.modo)
    }

    @Test fun `el codigo de otro servidor y su huella`() = con { abrir ->
        val c = Conexion(2, "http://10.0.0.7:8085", Base64.getEncoder().encodeToString(ByteArray(1184) { 3 }), Base64.getEncoder().encodeToString(ByteArray(32) { 9 })); val h = Servidor.huella(c); assertEquals(64, h.length); assertEquals(14, Servidor.corta(h).length)
        fun cod(u: String, x: String = h) = "fames1_" + Base64.getUrlEncoder().withoutPadding().encodeToString("""{"u":"$u","h":"$x"}""".toByteArray())
        assertEquals("http://10.0.0.7:8085" to h, Servidor.leerCodigo(cod("http://10.0.0.7:8085"))); assertEquals("con renglones de más, también", "http://10.0.0.7:8085" to h, Servidor.leerCodigo("  " + cod("http://10.0.0.7:8085").chunked(40).joinToString("\n ") + "\n"))
        assertEquals("http://192.168.1.50:8085" to null, Servidor.leerCodigo("192.168.1.50")); assertEquals("http://192.168.1.50:9000" to null, Servidor.leerCodigo("http://192.168.1.50:9000/")); assertEquals("https://fame.midominio.mx" to null, Servidor.leerCodigo("https://fame.midominio.mx"))
        for (x in listOf("", "hola", "fames1_xx", cod("ftp://x.mx"), cod("http://x.mx", "123"), "http://a b.mx/ruta?x=1", "fame1_algo", "javascript:alert(1)")) assertNull(x, Servidor.leerCodigo(x))
        val f = abrir().conHistoria(); val chat = f.chat(LIA); f.cambiar { it.copy(conexion = c) }; f.cambiarServidor(OtroServidor("http://10.0.0.7:8085", h)); assertNull(f.vida.conexion); f.almacen.yaMismo(); val g = abrir(); assertEquals("http://10.0.0.7:8085", g.vida.servidor!!.url); assertEquals("los chats no se mueven", chat, g.chat(LIA)); g.cambiarServidor(null); assertNull(g.vida.servidor)
    }

    /** Contesta por HTTP lo que un servidor de FAME enseña de sí mismo. */
    private suspend fun conSitio(json: () -> String, prueba: suspend (String) -> Unit) {
        val s = java.net.ServerSocket(0, 9, java.net.InetAddress.getByName("127.0.0.1"))
        val hilo = kotlin.concurrent.thread { try { while (true) s.accept().use { c -> val r = c.getInputStream().bufferedReader(); while (!r.readLine().isNullOrEmpty()) Unit; val b = json().toByteArray(); c.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() } } } catch (_: java.io.IOException) { } }
        try { prueba("http://127.0.0.1:${s.localPort}") } finally { s.close(); hilo.join() }
    }
    @Test fun `si la huella cambia no se le manda nada`() = con { abrir ->
        fun de(n: Int, u: String = "http://otro.sitio:8085") = """{"v":2,"url":"$u","kem":"${Base64.getEncoder().encodeToString(ByteArray(1184) { n.toByte() })}","x":"${Base64.getEncoder().encodeToString(ByteArray(32) { n.toByte() })}"}"""
        var cual = de(1); conSitio({ cual }) { u ->
            val f = abrir().conHistoria(); val h = f.conocerServidor(u); assertEquals(Servidor.huella(Motor.JSON.decodeFromString(Conexion.serializer(), cual)), h)
            val s = Servidor("http://127.0.0.1:1/x", { null }, {}, { "p" }, { OtroServidor(u, h) }); assertEquals("se usa la dirección que dio la persona, no la que él diga", u, s.conexion().url)
            cual = de(2); s.olvidar(); try { s.conexion(); fail("no debía conectarse") } catch (e: Fallo) { assertEquals(Servidor.NO_ES, e.message) }
            cual = "<html>"; try { f.conocerServidor(u); fail("eso no es FAME") } catch (e: Fallo) { assertTrue(e.message!!.startsWith("Ahí no contesta")) }
        }
        val s = Servidor("http://127.0.0.1:1/x", { Motor.JSON.decodeFromString(Conexion.serializer(), de(5)) }, {}, { "p" }, { OtroServidor("http://127.0.0.1:2", "0".repeat(64)) }); try { s.conexion(); fail("lo guardado de otro no sirve") } catch (e: Fallo) { assertEquals(Servidor.DESCANSAN, e.message) }
    }

    @Test fun `titulos, listas, codigo y tablas`() {
        val l = partes("## Plan\nEsto va **así**:\n\n1. Uno\n2) Dos\n   sigue aquí\n- a\n  - b\n\n```js\nconst x = 1;\n\nlet y;\n```\n| Día | Hora |\n|---|:-:|\n| lunes | 8 |\n---\nFin\nde verdad.")
        assertEquals(listOf(Parte.Titulo("Plan"), Parte.Parrafo("Esto va **así**:"), Parte.Punto("1.", 0, "Uno"), Parte.Punto("2.", 0, "Dos\nsigue aquí"), Parte.Punto("•", 0, "a"), Parte.Punto("•", 1, "b"), Parte.Codigo("js", "const x = 1;\n\nlet y;"), Parte.Tabla(listOf(listOf("Día", "Hora"), listOf("lunes", "8"))), Parte.Raya, Parte.Parrafo("Fin\nde verdad.")), l)
        assertEquals("un bloque sin cerrar, mientras llega", listOf(Parte.Codigo("", "a = 1")), partes("```\na = 1")); assertEquals(listOf(Parte.Parrafo("5 * 3 = 15 y -2 es negativo")), partes("5 * 3 = 15 y -2 es negativo")); assertTrue(partes("").isEmpty())
        val c = androidx.compose.ui.graphics.Color.Black; val x = conFormato("Usa `npm i`, **ya *mero***, _eso_ y mi_variable_larga; mira [esto](https://a.mx/b) o https://c.mx/d.", c); assertEquals("Usa npm i, ya mero, eso y mi_variable_larga; mira esto o https://c.mx/d.", x.text); assertEquals(listOf("https://a.mx/b", "https://c.mx/d"), x.getLinkAnnotations(0, x.length).map { (it.item as androidx.compose.ui.text.LinkAnnotation.Url).url })
        assertEquals("2 * 3 * 4", conFormato("2 * 3 * 4", c).text); assertEquals("Plan.\nEsto va así:\nUno\nTe dejé el código escrito.", sinFormato("# Plan\nEsto va **así**:\n1. Uno\n```\nx\n```"))
    }

    /** Contra un servidor encendido: -Dfame.servidor=http://… */
    @Test fun `platica con el servidor`() = con { abrir ->
        val u = System.getProperty("fame.servidor").orEmpty(); assumeTrue(u.isNotEmpty())
        val s = Servidor("$u/conexion.json", { null }, {}, { "A".repeat(43) }); val l = ArrayList<String>(); val r = s.agente(buildJsonObject { put("mensajes", Motor.JSON.parseToJsonElement("""[{"role":"user","text":"ayúdame con un plan de tres pasos para ordenar mi escritorio"}]""")); put("zona", "America/Mexico_City") }, { e -> e["trozo"]?.let { l += it.jsonPrimitive.content }; if ("otra" in e) l.clear() })
        val t = r.getValue("texto").jsonPrimitive.content; println("AGENTE: ${l.size} trozos: $t"); assertTrue(l.size > 1); assertTrue(t.length > 20)
        assertTrue(s.agente(buildJsonObject { put("mensajes", JsonArray_()); put("leer", true) }, {}).isEmpty())
        try { s.agente(buildJsonObject { put("mensajes", JsonArray_()) }, {}); fail() } catch (e: Fallo) { assertEquals(400, e.codigo) }
        try { Servidor("$u/conexion.json", { null }, {}, { "B".repeat(43) }).agente(buildJsonObject { put("mensajes", JsonArray_()) }, {}); fail() } catch (e: Fallo) { assertTrue("otro teléfono no entra, salvo con ABIERTO=1", e.codigo == 403 || e.codigo == 400) }
    }
    private fun ((JsonObject) -> Unit).trozo(t: String) = this(buildJsonObject { put("trozo", t) })
    private fun ((JsonObject) -> Unit).otra() = this(buildJsonObject { put("otra", true) })
    private fun JsonArray_() = kotlinx.serialization.json.JsonArray(emptyList<JsonPrimitive>())
    /** Suelta los pasos de uno en uno. */
    private class Channel_ { private val c = kotlinx.coroutines.channels.Channel<Unit>(9); suspend fun da() = c.send(Unit); suspend fun toma() = c.receive() }
}
