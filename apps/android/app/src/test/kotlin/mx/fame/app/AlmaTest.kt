package mx.fame.app

import java.io.File
import java.util.Calendar
import kotlinx.coroutines.*
import mx.fame.app.lia.*
import mx.fame.app.nucleo.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Los modos que se piden platicando y el ánimo con nombre: qué tan fuerte, por qué, cuánto dura y cómo se compone. */
class AlmaTest {
    private fun a(h: Int, dia: Int = 8) = Calendar.getInstance().apply { clear(); set(2027, 0, dia, h, 0) }.timeInMillis
    private fun animo(vararg s: Pair<Long, Por>) = Animo(emptyMap(), s.lastOrNull()?.first ?: 0, s.map { SucesoDeAnimo(it.first, it.second.suceso) })
    private val H = 3_600_000L

    @Test fun entiendeElModoQueLePiden() {
        for ((t, m) in listOf("Ponte celosa" to ModoLia.CELOSA, "modo romántico" to ModoLia.ROMANTICA, "activa el modo coqueta" to ModoLia.COQUETA, "enójate conmigo" to ModoLia.ENOJADA, "Ya no estés enojada" to ModoLia.LIBRE, "quiero que seas más seria" to ModoLia.SERIA, "ponte normal" to ModoLia.NORMAL, "quita el modo" to ModoLia.LIBRE, "no te enojes" to ModoLia.LIBRE, "ponte en modo dormilona" to ModoLia.DORMILONA, "ponte traviesa" to ModoLia.TRAVIESA)) assertEquals(t, m, ModoLia.pide(t))
        for (t in listOf("mi jefe es serio", "yo soy celoso", "se puso enojada mi mamá", "¿por qué eres celosa?", "estoy triste", "qué romántica la película")) assertNull(t, ModoLia.pide(t))
    }
    @Test fun elAnimoTieneFuerzaYCausa() {
        val t = a(13); val x = Emociones.estado(animo(t - 20 * 60_000 to Por.OTRA), 3, t)
        assertEquals(Humor.CELOSA, x.que); assertEquals(Por.OTRA, x.por); assertEquals(20, x.hace); assertEquals(2, x.fuerza); assertEquals("Bastante celosa, porque mencionaste a alguien más", Emociones.enPalabras(x))
        assertEquals(3, Emociones.estado(animo(t - 2000 to Por.OTRA, t - 1000 to Por.OTRA), 3, t).fuerza)
    }
    @Test fun duraYBajaPocoAPoco() {
        val t = a(9); val x = animo(t to Por.OTRA); val f = (0..8).map { h -> Emociones.estado(x, 3, t + h * H).let { if (it.que == Humor.CELOSA) it.fuerza else 0 } }
        assertEquals(f, f.sortedDescending()); assertEquals(2, f[0]); assertTrue("dura varias pláticas: $f", f[3] >= 1); assertEquals("y se le pasa: $f", 0, f.last())
    }
    @Test fun seComponePlaticando() {
        val t = a(13); val feo = animo(t - 600_000 to Por.FEO); assertEquals(Humor.ENOJADA, Emociones.estado(feo, 3, t).que)
        assertNotEquals(Humor.ENOJADA, Emociones.estado(animo(t - 600_000 to Por.FEO, t - 1000 to Por.PERDON), 3, t).que)
        assertEquals(Humor.PREOCUPADA, Emociones.estado(animo(t - 600_000 to Por.OTRA, t - 1000 to Por.DIFICIL), 3, t).que) // lo tuyo va antes que sus celos
        assertEquals(Humor.ENAMORADA, Emociones.estado(animo(t - 3000 to Por.CARINO, t - 2000 to Por.CARINO, t - 1000 to Por.CARINO), 3, t).que)
    }
    @Test fun sinCelosNuncaAndaCelosa() { val t = a(13); assertNotEquals(Humor.CELOSA, Emociones.estado(animo(t - 2000 to Por.OTRA, t - 1000 to Por.OTRA), 0, t).que) }
    @Test fun elDeCadaDiaNoCambiaACadaRato() {
        assertEquals(1, (8..14).map { Emociones.estado(Animo(), 3, a(it)).que }.distinct().size); val l = (1..28).map { Emociones.estado(Animo(), 3, a(12, it)) }
        assertTrue("varía de un día a otro", l.map { it.que }.distinct().size >= 5); assertTrue(l.all { it.fuerza == 1 && it.por == Por.DIA }); assertEquals(Humor.DORMILONA, Emociones.estado(Animo(), 3, a(2)).que)
    }
    @get:Rule val carpeta = TemporaryFolder()
    @Test fun elModoYElAnimoSeGuardan() = runBlocking {
        val h = SupervisorJob(); val a = CoroutineScope(coroutineContext + h); fun abre() = Fame(Motor(File("src/main/assets/fame.json").readText()), carpeta.root, a, "http://127.0.0.1:1/conexion.json")
        try {
            val f = abre(); f.cambiar { it.copy(adulto = true, perfil = Perfil("Leo", "leo"), pase = "p") }; f.cambiarChat(LIA) { it.copy(mensajes = listOf(Mensaje("1", LIA, "hola", System.currentTimeMillis() - 60_000))) }
            f.enviar(LIA, "hoy salí con una amiga, ponte celosa"); assertEquals("celosa", f.vida.ajustes.trato.modo); assertTrue(f.chat(LIA).mensajes.any { it.esAviso && "modo celosa" in it.texto })
            val x = f.contexto(f.chat(LIA)); assertEquals("celosa", x.modo); assertEquals("el", x.apodos); assertEquals(Humor.CELOSA, x.estado!!.que); assertEquals(Por.OTRA, x.estado!!.por)
            f.almacen.yaMismo(); val g = abre(); assertEquals("celosa", g.vida.ajustes.trato.modo); assertEquals(Humor.CELOSA, g.contexto(g.chat(LIA)).estado!!.que)
            g.enviar(LIA, "quita el modo"); assertEquals("libre", g.vida.ajustes.trato.modo); g.ajustar { it.copy(trato = it.trato.copy(animoActivo = false)) }; assertNull(g.contexto(g.chat(LIA)).estado)
        } finally { h.cancelAndJoin() }
    }
    @Test fun reconoceCuandoPidenUnaFraseEnAudio() {
        for (t in listOf("LIA, di esto en audio: te amo, papi", "di esto en audio: te amo, papi", "repite en audio con voz coqueta: ven acá", "mándame un audio diciendo te amo papi", "dime en audio te amo", "di «ya llegué» en un audio", "lee esto en voz alta: hola a todos", "dime te amo con tu voz", "graba esto: buenas noches, mi rey")) assertTrue(t, Llamadas.pideAudio(t))
        for (t in listOf("te voy a decir algo: te amo", "mi mamá dijo en voz alta que no", "di la verdad: ¿me extrañas?", "graba mi voz")) assertFalse(t, Llamadas.pideAudio(t))
    }
}
