package mx.fame.app

import java.io.File
import kotlinx.coroutines.*
import mx.fame.app.lia.HablaLia
import mx.fame.app.nucleo.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** La app es solo para Lía: los demás se apagan sin perder nada, y su voz es siempre la suya. No hay red: el servidor apunta a un puerto cerrado. */
class SoloLiaTest {
    @get:Rule val carpeta = TemporaryFolder()
    private val motor = Motor(File("src/main/assets/fame.json").readText())
    private fun con(prueba: suspend CoroutineScope.((Boolean) -> Fame) -> Unit) = runBlocking {
        val hijo = SupervisorJob(coroutineContext[Job]); val a = CoroutineScope(coroutineContext + hijo)
        try { prueba { solo -> Fame(motor, carpeta.root, a, "http://127.0.0.1:1/x", soloLia = solo).also { it.reposo = 5 } } } finally { hijo.cancel() }
    }
    private val pcm = ByteArray(48_000) { (it % 90).toByte() }

    @Test fun `al actualizar queda solo Lia y no se pierde nada`() = con { abrir ->
        val v = abrir(false); v.cambiar { it.copy(adulto = true, perfil = Perfil("Leo", "leo")) }
        for (n in listOf("de-luna.webp", "de-lia.webp", "zoe-programada.webp", "suelta.webp")) File(v.almacen.fotos, n).writeText("x")
        v.enviar("mia", "hola Lía", listOf("de-lia.webp")); v.enviar("luna", "hola Luna", listOf("de-luna.webp")); val g = v.crearGrupo("Viaje", "", null, listOf("mia", "zoe"), false)
        v.publicar("mi foto", emptyList(), false); v.cambiar { x -> x.copy(publicaciones = listOf(Publicacion("z", "zoe", "de Zoe", 5), Publicacion("l", "mia", "de Lía", 6)) + x.publicaciones, siguiendo = setOf("zoe", "mia"), fans = mapOf("p:zoe" to 1L, "p:mia" to 2L)) }
        val hora = System.currentTimeMillis() + 3_600_000; v.programar("zoe", "", listOf("zoe-programada.webp"), hora); v.programar("mia", "tarde", emptyList(), hora); v.almacen.yaMismo()
        val antes = v.vida; val deLia = v.chat("mia"); val luna = File(carpeta.root, "chats/luna.json").readText(); val grupo = File(carpeta.root, "chats/$g.json").readText()

        val d = abrir(true)
        assertEquals(listOf("mia"), d.personajes.map { it.slug }); assertEquals(setOf("mia"), d.chats.keys.toSet()); assertEquals("su plática sigue igual", deLia, d.chat("mia"))
        assertEquals("Leo", d.vida.perfil.nombre); assertTrue(d.vida.adulto)
        assertTrue(d.vida.publicaciones.all { it.de == YO || it.de == "mia" }); assertEquals(antes.publicaciones.count { it.de != "zoe" }, d.vida.publicaciones.size); assertEquals(listOf("mia"), d.vida.programadas.map { it.de })
        assertEquals(setOf("mia"), d.vida.siguiendo); assertEquals(mapOf("p:mia" to 2L), d.vida.fans)
        // lo de los demás sigue en el teléfono, sin tocar
        d.cambiarChat("luna") { it.copy(sinLeer = 9) }; assertFalse("luna" in d.chats); d.almacen.yaMismo()
        assertEquals(luna, File(carpeta.root, "chats/luna.json").readText()); assertEquals(grupo, File(carpeta.root, "chats/$g.json").readText())
        assertEquals("la copia completa", antes, Motor.JSON.decodeFromString(Vida.serializer(), File(carpeta.root, "vida-con-todos.json").readText()))
        assertTrue("limpiar fotos no se lleva las suyas", d.fotosEnUso().containsAll(listOf("de-luna.webp", "de-lia.webp", "zoe-programada.webp"))); assertFalse("suelta.webp" in d.fotosEnUso())

        // al abrir otra vez no se vuelve a apartar encima de la copia
        d.publicar("otra", emptyList(), false); d.almacen.yaMismo(); val e = abrir(true); assertEquals(d.vida, e.vida)
        assertEquals(antes, Motor.JSON.decodeFromString(Vida.serializer(), File(carpeta.root, "vida-con-todos.json").readText()))
        // y si un día vuelven, ahí están sus chats
        e.almacen.yaMismo(); val t = abrir(false); assertEquals("hola Luna", t.chat("luna").mensajes.first { it.mio }.texto); assertEquals("Viaje", t.chat(g).nombre)
        t.borrarTodo(); assertFalse(File(carpeta.root, "vida-con-todos.json").exists()); assertTrue(File(carpeta.root, "chats").list().orEmpty().isEmpty())
    }

    @Test fun `una app nueva empieza solo con Lia`() = con { abrir ->
        val f = abrir(true); assertFalse(File(carpeta.root, "vida-con-todos.json").exists()); assertTrue(f.hitos.none { it.id == "grupo" })
        f.importar(mapOf("cfg" to """{"adult":true,"name":"Leo"}""", "chat:luna" to """{"messages":[{"role":"user","text":"hola","at":5}]}""", "chat:mia" to """{"messages":[{"role":"user","text":"hola","at":5},{"role":"character","text":"qué onda","at":6}]}"""))
        assertEquals(setOf("mia"), f.chats.keys.toSet())
    }

    /** Pide el audio, su voz no contesta, se entrega sin sonido y se vuelve a grabar solo en cuanto ya contesta. */
    @Test fun `un audio que no salio se vuelve a grabar solo`() = con { abrir ->
        val f = abrir(true); f.cambiar { it.copy(adulto = true) }; var sirve = false; var veces = 0
        f.hacerVoz = { _, _, _, _, _, _, _ -> veces++; if (sirve) pcm else throw Fallo("Voz no disponible", 503) }
        val corto = "Voy saliendo de la chamba, ahorita te marco."; val largo = "Hoy estuvo pesado el día. Primero fui al súper porque no había nada en la casa. Luego me encontré a mi prima y nos quedamos platicando horas. Ya en la tarde hice de comer y me quedé dormida un ratito."; assertTrue(largo.length > 145)
        for ((id, t) in listOf("c" to corto, "l" to largo)) {
            f.cambiarChat("mia") { it.copy(mensajes = listOf(Mensaje(id, "mia", t, 1, nota = NotaVoz(1, "calma", "")))) }; sirve = false; veces = 0
            f.grabarPendientes()!!.join(); assertEquals("insistió cuatro veces: $id", 4, veces); assertEquals(0, f.chat("mia").mensajes.single().nota!!.dura)
            sirve = true; f.grabarPendientes()!!.join(); val n = f.chat("mia").mensajes.single().nota!!; assertTrue("quedó grabado: ${n.dura}", n.dura >= 1000); assertTrue(n.onda.isNotEmpty())
            assertNull("ya no hay nada pendiente", f.grabarPendientes())
        }
        assertTrue(File(f.almacen.voz, "l.pcm").exists())
    }

    @Test fun `no insiste para siempre`() = con { abrir ->
        val f = abrir(true); f.cambiar { it.copy(adulto = true) }; f.hacerVoz = { _, _, _, _, _, _, _ -> throw Fallo("Voz no disponible", 503) }
        f.cambiarChat("mia") { it.copy(mensajes = listOf(Mensaje("c", "mia", "Ya voy para allá, espérame tantito.", 1, nota = NotaVoz(1, "calma", "")))) }
        repeat(6) { f.grabarPendientes()!!.join() }; assertNull(f.grabarPendientes())
    }

    /** La voz es una sola: mientras hay llamada los audios esperan, y siguen al colgar. */
    @Test fun `la llamada va primero que un audio`() = con { abrir ->
        val f = abrir(true); f.cambiar { it.copy(adulto = true) }; var veces = 0; f.hacerVoz = { _, _, _, _, _, _, _ -> veces++; pcm }
        f.cambiarChat("mia") { it.copy(mensajes = listOf(Mensaje("c", "mia", "Ya voy para allá, espérame tantito.", 1, nota = NotaVoz(1, "calma", "")))) }
        val j = f.grabarPendientes()!!; f.enLlamada = "mia"; delay(700); assertEquals(0, veces); assertTrue(j.isActive)
        f.enLlamada = null; withTimeout(3_000) { j.join() }; assertEquals(1, veces); assertTrue(f.chat("mia").mensajes.single().nota!!.dura > 0)
        f.enLlamada = "mia"; assertNull(f.grabarPendientes()); f.enLlamada = null
    }

    /** Si su voz no contesta en toda la respuesta se dice; no habla nadie más. */
    @Test fun `sin su voz la llamada avisa`() = con { abrir ->
        val f = abrir(true); f.cambiar { it.copy(adulto = true) }; var pidio = 0; f.hacerVoz = { _, _, _, _, _, _, _ -> pidio++; throw Fallo("Voz no disponible", 503) }
        val visto = ArrayList<Pair<String, Boolean>>(); val voz = HablaLia({ t, v, e, b -> f.hacerVoz(t, v, e, b, "mia", "", 1) }) { t, sinAudio -> visto += t to sinAudio }
        val e = runCatching { withTimeout(9_000) { f.saludar("mia", voz) } }.exceptionOrNull()
        assertEquals(Fame.SIN_VOZ, (e as Fallo).message); assertEquals("la pidió dos veces", 2, pidio); assertTrue(visto.isNotEmpty() && visto.all { it.second })
    }

    /** Su publicación del día se pide cuando no están platicando. */
    @Test fun `publicar no le quita el turno a la platica`() = con { abrir ->
        val f = abrir(true); val t = System.currentTimeMillis(); f.cambiar { it.copy(adulto = true, publicaciones = listOf(Publicacion("l", "mia", "x", t - 9 * 3_600_000L))) }
        fun ultimo(hace: Long, mio: Boolean) = f.cambiarChat("mia") { it.copy(mensajes = listOf(Mensaje("u", if (mio) YO else "mia", "hola", t - hace, estado = if (mio) Estado.ENVIANDO else Estado.LEIDO))) }
        ultimo(60_000, false); assertNull("acaban de hablar", f.refrescarSiHaceFalta(t)); ultimo(3_600_000, true); assertNull("falta contestarte", f.refrescarSiHaceFalta(t))
        ultimo(3_600_000, false); f.enLlamada = "mia"; assertNull(f.refrescarSiHaceFalta(t)); f.enLlamada = null
        f.cambiar { it.copy(publicaciones = listOf(Publicacion("l", "mia", "x", t - 3_600_000L))) }; assertNull("hace poco publicó", f.refrescarSiHaceFalta(t))
        f.cambiar { it.copy(publicaciones = listOf(Publicacion("l", "mia", "x", t - 9 * 3_600_000L))) }; val j = f.refrescarSiHaceFalta(t); assertNotNull(j); assertEquals("mia", f.generando)
        withTimeout(40_000) { j!!.join() }; assertNull("nadie la pidió: no se queja", f.falloFeed); assertNull("y espera para volver a intentar", f.refrescarSiHaceFalta(t)); assertEquals(1, f.vida.publicaciones.size)
    }

    @Test fun `en la llamada no numera lo que dice`() = con { abrir ->
        val f = abrir(true); assertTrue(f.pedazos("1.").isEmpty()); assertEquals(listOf("Pues hoy estuve tranquila." to "Pues hoy estuve tranquila."), f.pedazos("1. Pues hoy estuve tranquila."))
        assertEquals("1.5 litros de agua.", f.pedazos("1.5 litros de agua.").single().first); assertEquals("A las 10.", f.pedazos("A las 10.").single().first); assertEquals("20.", f.pedazos("20.").single().first)
    }

    @Test fun `sabe si el servidor esta al dia`() {
        for (v in listOf("3.12.0", "3.12", "3.12.1", "3.13", "4")) assertTrue(v, Servidor.alDia(v)); for (v in listOf("", "3.8", "3.9", "3.10.0", "3.8.5", "2.9")) assertFalse(v, Servidor.alDia(v))
    }
}
