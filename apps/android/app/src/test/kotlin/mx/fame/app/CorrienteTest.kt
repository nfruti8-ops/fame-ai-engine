package mx.fame.app

import kotlinx.coroutines.*
import mx.fame.app.lia.Corriente
import mx.fame.app.lia.HablaLia
import mx.fame.app.lia.Habla
import mx.fame.app.nucleo.Fallo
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
        espera { o.x.size > n + 2400 }; assertTrue(o.x.subList(n + 1440, n + 2400).all { it == 0.toShort() }); assertFalse(o.x.contains(7000))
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

    /** Mientras suena la primera ya se están haciendo las demás, y si la voz del servidor falla a la mitad, el teléfono sigue en orden. */
    @Test fun haceLasFrasesPorAdelantado() = runBlocking {
        val dichas = java.util.Collections.synchronizedList(mutableListOf<String>())
        val local = object : Habla {
            override suspend fun falta() = null
            override suspend fun voces() = emptyList<Habla.Opcion>()
            override suspend fun decir(texto: String, voz: String?, velocidad: Float): Boolean { dichas += "tel:$texto"; return true }
            override fun callar() {}
            override fun soltar() {}
        }
        val o = Oido(1); val voz = HablaLia(local, { t, _, _, _ -> if (t == "tres") throw Fallo("sin servicio", 503) else frase(5000, 2400) }, Corriente { o }) { t, _ -> dichas += t }
        voz.abrirLlamada(true); voz.turnoNuevo()
        val s = listOf("uno", "dos", "tres", "cuatro").map { voz.encolar(voz.preparar(it, "calma"), 1f) }
        s.forEach { assertTrue(voz.oir(it, null, 1f)) }
        assertEquals(listOf("uno", "dos", "tel:tres"), dichas.filter { it != "tres" && it != "cuatro" && it != "tel:cuatro" })
        assertTrue(dichas.indexOf("tel:tres") < dichas.indexOfFirst { it.endsWith("cuatro") })
        voz.soltar(); espera { o.cerrada == 1 }
    }
}
