package mx.fame.app

import kotlinx.coroutines.*
import mx.fame.app.lia.Corriente
import mx.fame.app.lia.HablaLia
import mx.fame.app.nucleo.Fallo
import mx.fame.app.nucleo.Fame
import mx.fame.app.nucleo.Motor
import mx.fame.app.nucleo.Perfil
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** El sonido de la llamada: una sola pista, sin cortes entre frases, y se calla al instante si la interrumpen. */
@RunWith(RobolectricTestRunner::class)
class CorrienteTest {
    /** Guarda todo lo que sonaría, al ritmo que se le pida. */
    private class Oido(val pausa: Long = 0) : Corriente.Salida {
        val x = java.util.Collections.synchronizedList(mutableListOf<Short>()); @Volatile var cerrada = 0
        override fun escribir(x: ShortArray): Boolean { this.x.addAll(x.toList()); Thread.sleep(pausa); if (pausa == 0L) Thread.yield(); return cerrada == 0 }
        override fun cerrar() { cerrada++ }
        /** Una copia: el hilo de la bocina sigue escribiendo. */
        fun copia(): List<Short> = synchronized(x) { ArrayList(x) }
    }
    private fun frase(v: Int, n: Int) = ByteArray(n * 2) { i -> if (i % 2 == 0) (v and 255).toByte() else (v shr 8).toByte() }
    private suspend fun espera(que: () -> Boolean) = withTimeout(5000) { while (!que()) delay(5) }

    @Test fun lasFrasesVanPegadasYEnOrden() = runBlocking {
        val o = Oido(1); val c = Corriente { o }; c.volumen = 1f; c.fondo = 0f
        val l = listOf(5000, 6000, 7000).map { c.poner(frase(it, 1000)) }
        l.forEach { assertTrue(it.empezo.await()); assertTrue(it.fin.await()) }
        espera { o.x.lastOrNull() == 0.toShort() }; c.apagar()
        val i = o.x.indexOf(5000)
        assertEquals("sin un solo hueco entre una frase y otra", List(1000) { 5000.toShort() } + List(1000) { 6000.toShort() } + List(1000) { 7000.toShort() }, o.x.subList(i, i + 3000).toList())
        espera { o.cerrada == 1 }
    }

    @Test fun elFondoNoSeCortaAunqueLaFraseTarde() = runBlocking {
        val o = Oido(1); val c = Corriente { o }; c.volumen = 1f; c.encender()
        c.poner(frase(8000, 960)).fin.await(); val hasta = o.x.size; espera { o.x.size > hasta + 9600 }
        assertTrue(c.poner(frase(8000, 960)).fin.await()); c.apagar()
        val quieto = o.x.subList(hasta + 960, hasta + 9600).map { it.toInt() }
        assertTrue("suena algo entre frases", quieto.windowed(480, 480).all { w -> w.any { it != 0 } })
        assertTrue("pero muy por debajo de la voz: ${quieto.maxOf { kotlin.math.abs(it) }}", quieto.all { kotlin.math.abs(it) < 900 })
    }

    @Test fun interrumpirCallaDeInmediato() = runBlocking {
        val o = Oido(2); val c = Corriente { o }; c.volumen = 1f; c.fondo = 0f
        val a = c.poner(frase(9000, 48_000)); val b = c.poner(frase(7000, 48_000)); assertTrue(a.empezo.await()); delay(30)
        c.vaciar(); val n = o.x.size
        assertFalse(a.fin.await()); assertFalse(b.empezo.await()); assertFalse(b.fin.await())
        espera { o.x.size > n + 2400 }; assertTrue(o.copia().subList(n + 1440, n + 2400).all { it == 0.toShort() }); assertFalse(o.x.contains(7000))
        assertTrue("después sigue sirviendo", c.poner(frase(4000, 480)).fin.await()); c.apagar()
    }

    @Test fun seApagaYSeVuelveAUsar() = runBlocking {
        val l = java.util.Collections.synchronizedList(mutableListOf<Oido>()); val c = Corriente { Oido(1).also(l::add) }
        c.encender(); c.encender(); espera { l.isNotEmpty() }; val a = c.poner(frase(5000, 480_000)); a.empezo.await(); c.apagar()
        assertFalse("al colgar nada se queda esperando", a.fin.await()); espera { l[0].cerrada == 1 }; assertEquals(1, l.size)
        assertTrue(c.poner(frase(5000, 480)).fin.await()); assertEquals(2, l.size); c.apagar()
    }

    @Test fun sinBocinaNoSeQuedaTrabada() = runBlocking {
        val c = Corriente { null }; val a = c.poner(frase(5000, 480)); assertFalse(withTimeout(6000) { a.fin.await() })
    }

    /** Mientras suena la primera ya se están haciendo las demás. Una frase que no sale se vuelve a pedir; si de plano no hay, se lee en pantalla y la plática sigue con su misma voz. */
    @Test fun haceLasFrasesPorAdelantado() = runBlocking {
        val dichas = java.util.Collections.synchronizedList(mutableListOf<String>()); val pedidas = java.util.Collections.synchronizedList(mutableListOf<String>())
        val o = Oido(1); val voz = HablaLia({ t, _, _, _ -> pedidas += t; if (t == "tres" || t == "dos" && pedidas.count { it == "dos" } == 1) throw Fallo("sin servicio", 503) else frase(5000, 2400) }, Corriente { o }) { t, sinAudio -> dichas += if (sinAudio) "($t)" else t }
        voz.abrirLlamada(true)
        val s = listOf("uno", "dos", "tres", "cuatro").map { voz.encolar(voz.preparar(it, "calma"), 1f) }
        s.forEach { assertTrue(voz.oir(it, 1f)) }
        assertEquals("la segunda salió al insistir; la tercera se queda por escrito", listOf("uno", "dos", "(tres)", "cuatro"), dichas)
        assertEquals(listOf("uno", "dos", "dos", "tres", "tres", "cuatro"), pedidas)
        voz.soltar(); espera { o.cerrada == 1 }
    }

    /** Una frase que sigue llegando empieza a oírse antes de estar completa, sin perder ni repetir nada. */
    @Test fun seOyeMientrasLlega() = runBlocking {
        val o = Oido(1); val c = Corriente { o }; c.volumen = 1f; c.fondo = 0f; val t = c.poner(c.nuevo(20)); delay(50); assertFalse("sin nada que decir no empieza", t.empezo.isCompleted)
        c.agregar(t, frase(5000, 4000)); delay(60); assertFalse("con muy poquito tampoco: se cortaría", t.empezo.isCompleted)
        c.agregar(t, frase(5000, 20_000)); assertTrue(withTimeout(2000) { t.empezo.await() }); assertFalse(t.fin.isCompleted); val sigue = c.poner(frase(7000, 1000))
        c.agregar(t, frase(6000, 24_000)); c.cerrar(t); c.agregar(t, frase(9999, 480)); assertTrue(t.fin.await()); assertTrue(sigue.fin.await()); c.apagar(); espera { o.cerrada == 1 }
        val i = o.x.indexOf(5000); assertEquals(List(24_000) { 5000.toShort() } + List(24_000) { 6000.toShort() } + List(1000) { 7000.toShort() }, o.x.subList(i, i + 49_000).toList()); assertFalse(o.x.contains(9999))
    }

    /** Si lo que llega se acaba antes de tiempo, baja poco a poco, espera a tener suficiente y sigue donde se quedó. */
    @Test fun siSeAtrasaNoTruena() = runBlocking {
        val o = Oido(0); val c = Corriente { o }; c.volumen = 1f; c.fondo = 0f; val t = c.poner(c.nuevo(4)); c.agregar(t, frase(8000, 9600)); assertTrue(t.empezo.await()); val n = o.x.size; espera { o.x.size > n + 24_000 }; assertFalse(t.fin.isCompleted)
        c.agregar(t, frase(8000, 1000)); val m = o.x.size; espera { o.x.size > m + 4800 }; assertTrue("espera a tener más", o.copia().subList(m + 960, m + 4800).all { it == 0.toShort() })
        c.agregar(t, frase(8000, 9600)); c.cerrar(t); assertTrue(t.fin.await()); c.apagar(); espera { o.cerrada == 1 }; val x = o.x.toList().map { it.toInt() }
        assertTrue("sin brincos", x.zipWithNext { a, b -> kotlin.math.abs(a - b) }.filter { it > 100 }.all { it == 8000 }) // el único salto es el primero y el último de esta frase de prueba, que no trae su propia subida
        assertTrue("se oyó todo", x.count { it != 0 } in 20_195..20_200) // al final de la bajada alguna muestra vale cero
    }

    /** Si la voz se hace más lento de lo que se dice, junta un poco más antes de empezar: mejor tarde que a medias. */
    @Test fun siLlegaDespacioJuntaMas() = runBlocking {
        fun nueva(ms: Long): Boolean { val c = Corriente { null }; val t = c.nuevo(60); c.agregar(t, frase(1, 7680), 0); c.agregar(t, frase(1, 7680), ms); return c.alcanza(t) }
        assertTrue("a buen paso empieza luego luego", nueva(200)); assertFalse("a medio paso todavía no", nueva(640))
        val c = Corriente { null }; val t = c.nuevo(60); for (i in 0..10) c.agregar(t, frase(1, 7680), i * 640L); assertTrue("ya casi completa, sí", c.alcanza(t))
        val d = c.nuevo(60); c.agregar(d, frase(1, 7680), 0); assertFalse("la siguiente ya sabe que va despacio", c.alcanza(d)); c.cerrar(d); assertTrue(c.alcanza(d))
    }

    @Test fun interrumpirSueltaLoQueVieneEnCamino() = runBlocking {
        val o = Oido(2); val c = Corriente { o }; c.fondo = 0f; var soltada = false
        val voz = HablaLia({ _, _, _, _ -> fail(); ByteArray(0) }, c, seguir = { _, _, _, _, da -> try { da(frase(5000, 24_000)); awaitCancellation() } finally { soltada = true } }) { _, _ -> }
        val trabajo = launch { val s = voz.encolar(voz.preparar("una frase larga que sigue llegando", "calma"), 1f); assertFalse(voz.oir(s, 1f)) }
        espera { o.x.size > 4800 }; voz.callar(); espera { voz.callada() }; trabajo.cancelAndJoin(); assertTrue("el servidor deja de hacerla", soltada); voz.soltar()
    }

    /** Lo que falla antes de sonar se vuelve a pedir. Lo que se corta a medias se dice hasta ahí, sin repetirlo. */
    @Test fun porPedazosTambienInsiste() = runBlocking {
        val dichas = java.util.Collections.synchronizedList(mutableListOf<String>()); val pedidas = java.util.Collections.synchronizedList(mutableListOf<String>()); val o = Oido(1)
        val voz = HablaLia({ _, _, _, _ -> fail(); ByteArray(0) }, Corriente { o }, seguir = { t, _, _, _, da ->
            pedidas += t; if (t == "tres" || t == "dos" && pedidas.count { it == "dos" } == 1) throw Fallo("sin servicio", 503)
            da(frase(5000, 9600)); if (t == "cuatro") throw java.io.IOException("se fue la señal"); da(frase(5000, 2400))
        }) { t, sinAudio -> dichas += if (sinAudio) "($t)" else t }
        val s = listOf("uno", "dos", "tres", "cuatro").map { voz.encolar(voz.preparar(it, "calma"), 1f) }; s.forEach { assertTrue(voz.oir(it, 1f)) }
        assertEquals(listOf("uno", "dos", "(tres)", "cuatro"), dichas); assertEquals(listOf("uno", "dos", "dos", "tres", "tres", "cuatro"), pedidas); voz.soltar(); espera { o.cerrada == 1 }; assertEquals(12_000 * 2 + 9600, o.x.count { it > 2000 })
    }

    /** De punta a punta con el modelo y la voz de verdad, al paso de una bocina: FAME_SERVIDOR=http://127.0.0.1:8085. */
    @Test fun llamadaDeVerdad() = runBlocking<Unit> {
        val url = System.getProperty("fame.servidor").orEmpty(); org.junit.Assume.assumeTrue(url.isNotEmpty())
        val dir = java.nio.file.Files.createTempDirectory("llamada").toFile(); val hijo = SupervisorJob(); val a = CoroutineScope(coroutineContext + hijo)
        val suena = java.util.Collections.synchronizedList(ArrayList<Long>())
        val bocina = object : Corriente.Salida { override fun escribir(x: ShortArray): Boolean { if (x.any { kotlin.math.abs(it.toInt()) > 900 }) suena += System.currentTimeMillis(); Thread.sleep(x.size / 24L); return true }; override fun cerrar() {} }
        try {
            val f = Fame(Motor(java.io.File("src/main/assets/fame.json").readText()), dir, a, "$url/conexion.json"); f.cambiar { it.copy(adulto = true, perfil = Perfil("Leo", "leo")) }
            val dichas = ArrayList<Pair<String, Boolean>>(); val voz = f.enVivo("mia", Corriente { bocina }) { t, sinAudio -> dichas += t to sinAudio }
            f.enviar("mia", "márcame"); val e = f.vida.entrante!!; delay(8_000); assertEquals("mia", f.resolver(e.token, true)) // suena, y contesta
            f.enLlamada = "mia"; f.leerAntes("mia"); voz.abrirLlamada(true); withTimeout(60_000) { f.saludar("mia", voz) } // como al abrir la pantalla de la llamada
            for (t in listOf("hola amor, qué haces", "cuéntame cómo te fue hoy", "y mañana qué vas a hacer")) {
                f.leerAntes("mia"); delay(2_500); dichas.clear(); suena.clear(); val desde = System.currentTimeMillis() // lo que tarda la persona en decirlo
                assertTrue(withTimeout(90_000) { f.llamarLia(t, voz, { fail() }, {}) }); val l = suena.toList()
                println("LLAMADA «$t»: empieza a los ${l.first() - desde} ms, hueco más largo ${l.zipWithNext { x, y -> y - x }.max()} ms: ${dichas.joinToString(" | ") { it.first }}")
                assertTrue("todas con su voz: $dichas", dichas.isNotEmpty() && dichas.none { it.second }); assertFalse("palabras pegadas: $dichas", dichas.any { Regex("[a-záéíóúñ][A-ZÁÉÍÓÚÑ]").containsMatchIn(it.first) })
            }
            voz.soltar()
        } finally { hijo.cancelAndJoin(); dir.deleteRecursively() }
    }
}
