package mx.fame.app

import java.io.File
import kotlinx.coroutines.*
import mx.fame.app.nucleo.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Lo que no puede fallar aunque el servidor no conteste. No hay red: el servidor apunta a un puerto cerrado. */
class EstadoTest {
    @get:Rule val carpeta = TemporaryFolder()
    private val ficha = File("src/main/assets/fame.json")
    private val motor = Motor(ficha.readText())
    private fun con(prueba: suspend CoroutineScope.(() -> Fame) -> Unit) = runBlocking {
        val hijo = SupervisorJob(coroutineContext[Job]); val a = CoroutineScope(coroutineContext + hijo)
        try { prueba { Fame(motor, carpeta.root, a, "http://127.0.0.1:1/x", soloLia = false) } } finally { hijo.cancel() }
    }

    @Test fun `nada se pierde al reiniciar`() = con { abrir ->
        val f = abrir()
        f.cambiar { it.copy(adulto = true, perfil = Perfil("Leo", "leo")) }
        f.enviar("luna", "Me llamo Leo y toco el bajo"); f.enviar("mia", "hola")
        val g = f.crearGrupo("Viaje", "", null, listOf("mia", "zoe"), true)
        f.publicar("mi primera foto #sol", emptyList(), false); f.vestir("zoe") { it.copy(retrato = 9, acento = 2) }
        f.ajustar { it.copy(tema = Tema.OSCURO) }; f.cambiarChat("luna") { it.copy(fijado = true, borrador = "a medias") }
        f.almacen.yaMismo()
        val d = abrir()
        assertEquals(f.vida, d.vida); assertEquals(f.chats.toMap(), d.chats.toMap())
        assertEquals("Me llamo Leo y toco el bajo", d.chat("luna").mensajes.first { it.mio }.texto)
        assertEquals("Viaje", d.chat(g).nombre)
    }

    @Test fun `un archivo roto se aparta y no tira la app`() = con { abrir ->
        abrir().run { enviar("mia", "hola"); almacen.yaMismo() }
        File(carpeta.root, "vida.json").writeText("{roto"); File(carpeta.root, "chats/luna.json").writeText("")
        val d = abrir()
        assertFalse(d.vida.adulto); assertEquals("hola", d.chat("mia").mensajes.first { it.mio }.texto)
        assertTrue(File(carpeta.root, "vida.json.roto").exists())
    }

    @Test fun `la ayuda sale en el momento, sin esperar al servidor`() = con { abrir ->
        val f = abrir()
        assertTrue(f.enviar("emma", "ya no quiero vivir"))
        assertEquals(listOf(YO, AYUDA), f.chat("emma").mensajes.map { it.de })
        assertEquals(Fame.Publicado.Ayuda, f.publicar("ya no quiero vivir", emptyList(), false))
        assertTrue(f.vida.publicaciones.none { it.de == YO })
    }

    @Test fun `sin servidor el mensaje se queda pendiente y se puede reintentar`() = con { abrir ->
        val f = abrir()
        f.enviar("akira", "hey")
        withTimeout(30_000) { while (f.fallos["akira"] == null) delay(50) }
        assertTrue(f.chat("akira").mensajes.all { it.mio && it.estado < Estado.LEIDO }) // nadie inventó una respuesta
        assertTrue(f.escribiendo.isEmpty())
        f.reintentar("akira"); assertNull(f.fallos["akira"])
    }

    @Test fun `la apariencia no toca al personaje`() = con { abrir ->
        val antes = ficha.readText(); val f = abrir()
        f.enviar("zoe", "Me llamo Leo"); val chat = f.chat("zoe"); val quien = f.motor.personaje("zoe")
        f.vestir("zoe") { it.copy(foto = "x.jpg", portada = "y.jpg", acento = 3) }
        assertEquals(chat, f.chat("zoe")); assertEquals(quien, f.motor.personaje("zoe")); assertEquals(antes, ficha.readText())
        // lo que se manda al servidor es idéntico con y sin cambio de imagen
        fun turnos() = f.turnos(f.chat("zoe"), "zoe").map { Triple(it.rol, it.texto, it.a) }
        val vestida = turnos(); f.restaurar("zoe"); assertEquals(vestida, turnos()); assertEquals(1, vestida.size)
        assertEquals(Apariencia(), f.apariencia("zoe"))
    }

    @Test fun `los recuerdos no pasan de un chat a otro`() = con { abrir ->
        val f = abrir(); f.enviar("luna", "Me llamo Leo y vivo en Puebla"); f.enviar("mia", "hola")
        assertTrue(f.chat("luna").recuerdos.isNotEmpty()); assertTrue(f.chat("mia").recuerdos.isEmpty())
    }

    @Test fun `los chats de la version anterior se importan una vez`() = con { abrir ->
        val f = abrir()
        val viejo = mapOf("cfg" to """{"adult":true,"name":"Leo"}""", "chat:luna" to """{"messages":[{"role":"user","text":"hola","at":5},{"role":"character","text":"qué onda","at":6},{"role":"note","kind":"ayuda","at":7}],"memories":[{"text":"Me llamo Leo","at":5,"stable":true}],"sobra":1}""", "chat:nadie" to "{}", "otra" to "x")
        f.importar(viejo); f.importar(viejo)
        assertEquals("Leo", f.vida.perfil.nombre); assertTrue(f.vida.adulto && f.vida.importado)
        assertEquals(listOf(YO, "luna", AYUDA), f.chat("luna").mensajes.map { it.de }); assertEquals("Me llamo Leo", f.chat("luna").recuerdos.single().text)
        assertEquals(setOf("luna"), f.chats.keys.toSet()); assertEquals(Estado.LEIDO, f.chat("luna").mensajes[0].estado)
        f.importar(mapOf("chat:mia" to """{"messages":[{"role":"user","text":"sigues ahí?","at":5}]}"""))
        assertEquals(Estado.ENVIANDO, f.chat("mia").mensajes.single().estado) // quedó sin respuesta: se contesta al abrir
    }

    @Test fun `lo programado sale a su hora y no antes`() = con { abrir ->
        val f = abrir(); val t = System.currentTimeMillis(); var alarmas = 0; f.alProgramar = { alarmas++ }
        f.programar("mia", "tarde de lluvia", listOf("a.webp"), t + 60_000); f.programar("mia", "", listOf("b.mp4"), t + 120_000); f.programar("zoe", "", listOf("c.webp"), t + 3_600_000)
        assertEquals(3, alarmas); assertTrue(f.publicarDebidas(t + 59_000).isEmpty()); assertTrue(f.vida.publicaciones.isEmpty())
        assertTrue(f.fotosEnUso().containsAll(listOf("a.webp", "b.mp4", "b.mp4.webp"))) // limpiar fotos no se lleva lo que falta por salir
        f.almacen.yaMismo()
        val d = abrir(); assertEquals(3, d.vida.programadas.size)
        // el teléfono estuvo apagado: salen las dos, cada una con su hora
        val l = d.publicarDebidas(t + 500_000); assertEquals(listOf(t + 60_000, t + 120_000), l.map { it.a }); assertEquals(listOf("subió una foto", "subió un video"), l.map(d::queSubio))
        assertEquals("zoe", d.vida.programadas.single().de); assertEquals(2, d.vida.avisos.count { it.tipo == "publicacion" }); assertTrue(d.publicarDebidas(t + 500_000).isEmpty())
        d.desprogramar(d.vida.programadas.single().id); assertTrue(d.vida.programadas.isEmpty())
        assertEquals(Fame.Publicado.Ayuda, d.programar("mia", "ya no quiero vivir", listOf("a.webp"), t))
    }

    @Test fun `solo tu pareja escribe primero y sin insistir`() = con { abrir ->
        val f = abrir(); val p = f.motor.personaje("mia"); assertEquals("Lía", p.name); assertEquals(listOf("mia"), f.personajes.filter { it.pareja }.map { it.slug })
        val zona = java.util.TimeZone.getTimeZone(p.timezone); val antes = java.util.TimeZone.getDefault(); java.util.TimeZone.setDefault(zona)
        try {
            fun a(h: Int) = java.util.Calendar.getInstance(zona).apply { set(2026, 11, 22, h, 0, 0) }.timeInMillis // martes
            val hora = 3_600_000L; val t = a(16); f.cambiar { it.copy(adulto = true) }
            fun con(vararg m: Pair<String, Long>, texto: String = "hola") = f.cambiarChat("mia") { it.copy(mensajes = m.mapIndexed { i, (de, x) -> Mensaje("$i", de, texto, x) }) }
            assertFalse(f.leTocaEscribir(p, t)) // nunca han hablado
            con(YO to t - 3 * hora, "mia" to t - 3 * hora + 9); assertTrue(f.leTocaEscribir(p, t))
            assertFalse(f.leTocaEscribir(p, t - 2 * hora)); assertFalse(f.leTocaEscribir(p, a(27))) // hace poco; de madrugada
            con("mia" to t - 4 * hora, YO to t - 3 * hora); assertFalse(f.leTocaEscribir(p, t)) // le toca contestar, no empezar
            con(YO to t - 9 * hora, "mia" to t - 9 * hora, "mia" to t - 6 * hora); assertTrue(f.leTocaEscribir(p, t))
            con(YO to t - 9 * hora, "mia" to t - 9 * hora, "mia" to t - 6 * hora, "mia" to t - 3 * hora); assertFalse(f.leTocaEscribir(p, t)) // ya van dos sin respuesta
            con(YO to t - 3 * hora, "mia" to t - 3 * hora, texto = "ya no quiero vivir"); assertFalse(f.leTocaEscribir(p, t))
            con(YO to t - 3 * hora, "mia" to t - 3 * hora); f.ajustar { it.copy(escribePrimero = false) }; assertFalse(f.leTocaEscribir(p, t)); f.ajustar { it.copy(escribePrimero = true) }
            f.cambiarChat("mia") { it.copy(silenciado = true) }; assertFalse(f.leTocaEscribir(p, t)); f.cambiarChat("mia") { it.copy(silenciado = false) }
            f.cambiar { it.copy(escribeEn = 1) }; assertFalse(f.escribirPrimero(t)); assertEquals(2, f.chat("mia").mensajes.size) // sin servidor no se inventa nada
        } finally { java.util.TimeZone.setDefault(antes) }
    }

    @Test fun `lo que se vio en una foto va con el mensaje`() = con { abrir ->
        val f = abrir(); f.enviar("luna", "mira", listOf("a.webp")); fun ultimo(de: String = "luna") = f.turnos(f.chat(de), de).last()
        assertTrue("no puedes verla" in ultimo().texto); assertNull(ultimo().vio)
        f.cambiar { it.copy(miradas = mapOf("a.webp" to Mirada("Un gato."), "b.mp4" to Mirada("Una calle.", menores = true), "c.webp" to Mirada(prohibida = true))) }
        assertEquals("mira", ultimo().texto); assertEquals("una foto. Un gato.", ultimo().vio!!.seVe); assertFalse(ultimo().vio!!.menores)
        f.enviar("zoe", "", listOf("a.webp", "b.mp4", "x.webp")); val v = ultimo("zoe").vio!!
        assertTrue(v.seVe, v.menores && "sin sonido" in v.seVe && "1) Un gato. 2) Una calle." in v.seVe && "no lo viste" in v.seVe); assertNull(f.visto(listOf("c.webp")))
        f.almacen.yaMismo(); assertEquals(f.vida.miradas, abrir().vida.miradas)
    }

    @Test fun `el modo viral sube las cifras sin desbordarse`() = con { abrir ->
        val f = abrir(); f.cambiar { it.copy(adulto = true) }; f.publicar("hola a todos", emptyList(), false); val p = f.vida.publicaciones.first { it.de == YO }; val hora = 3_600_000L
        assertTrue(p.potencial > 70_000); assertTrue(Social.seguidores(f.vida, p.a + 24 * hora) > 50_000); assertTrue(Social.seguidores(f.vida, p.a) < 100)
        val lleno = Vida(viralDesde = 1, publicaciones = List(400) { Publicacion("$it", YO, "x", 1, potencial = Social.potencial("$it", 900_000_000, 3, "#uno " + "a".repeat(60), true)) })
        assertTrue(Social.seguidores(lleno, Long.MAX_VALUE / 4) > 0); assertTrue(lleno.publicaciones.sumOf { Social.vistas(it, Long.MAX_VALUE / 4) } > 0)
        f.ponerViral(false); f.publicar("ya no", emptyList(), false); assertTrue(f.vida.publicaciones.first { it.de == YO }.potencial < 2_000_000 && f.fanQueSigue(p.a + hora) == null)
    }

    @Test fun `por lo que publicas te escriben una vez cada quien`() = con { abrir ->
        val f = abrir(); f.cambiar { it.copy(adulto = true) }; f.ajustar { it.copy(iniciativa = Iniciativa(0, 0)) }; assertNull(f.fanQueSigue(System.currentTimeMillis()))
        val zona = java.util.TimeZone.getTimeZone("America/Mexico_City"); val t = java.util.Calendar.getInstance(zona).apply { set(2026, 11, 22, 17, 0, 0) }.timeInMillis
        val p = Publicacion("p", YO, "mi guitarra", t - 600_000, potencial = 9); f.cambiar { it.copy(publicaciones = listOf(p), fanEn = 0) }
        for (x in f.personajes) f.contexto(f.chat(x.slug), "viral", "mi guitarra").let { assertEquals("viral", it.motivo); assertEquals("mi guitarra", it.plan) } // cada quien sabe de qué escribe
        val vistos = HashSet<String>(); while (true) { val (x, q) = f.fanQueSigue(t) ?: break; assertEquals("p", q.id); assertTrue(vistos.add(x.slug)); f.cambiar { it.copy(fans = it.fans + ("p:${x.slug}" to t)) }; f.cambiarChat(x.slug) { it.copy(mensajes = listOf(Mensaje("1", x.slug, "qué padre", t))) } }
        assertTrue("$vistos", vistos.size >= 4)
        val s = vistos.first(); f.cambiar { it.copy(publicaciones = listOf(p.copy(id = "q", a = t + 60_000)) + it.publicaciones) }
        repeat(20) { assertNotEquals(s, f.fanQueSigue(t + 120_000)?.first?.slug) } // no le contestaste: no insiste
        f.cambiarChat("luna") { it.copy(mensajes = listOf(Mensaje("2", YO, "ya no quiero vivir", t))) }; assertNull(f.fanQueSigue(t + 120_000))
        f.cambiarChat("luna") { it.copy(mensajes = emptyList()) }; f.cambiar { it.copy(fanEn = t + 999_999) }; assertNull(f.fanQueSigue(t + 120_000)); f.cambiar { it.copy(fanEn = 0) }
        val antes = f.chats.toMap(); assertFalse(f.escribirFan(t + 120_000)); assertEquals(antes, f.chats.toMap()) // sin servidor no se inventa nada
    }

    @Test fun `borrar todo no deja rastro`() = con { abrir ->
        val f = abrir(); f.enviar("mia", "hola"); f.publicar("algo", emptyList(), false); File(f.almacen.fotos, "a.jpg").writeText("x"); f.almacen.yaMismo()
        f.borrarTodo(); f.almacen.yaMismo()
        val d = abrir(); assertTrue(d.chats.isEmpty() && d.vida.publicaciones.isEmpty() && d.vida.perfil.nombre.isEmpty()); assertFalse(File(carpeta.root, "fotos/a.jpg").exists())
    }
}
