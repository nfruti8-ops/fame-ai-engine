package mx.fame.app.lia

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Process
import kotlinx.coroutines.CompletableDeferred
import kotlin.random.Random

/**
 * El sonido de una llamada: una sola pista que no se detiene hasta colgar. Lo que ella dice se pega una frase tras otra, y entre frases
 * sigue el mismo fondo suave de su cuarto. Así no se oye que cada frase llega por separado, ni un corte si la siguiente tarda.
 */
class Corriente(private val abrir: () -> Salida? = { Bocina.abrir() }) {
    /** Por donde sale el sonido. [escribir] espera a que haya lugar: eso marca el paso. */
    interface Salida { fun escribir(x: ShortArray): Boolean; fun ritmo(v: Float) {}; fun cerrar() }
    /** Una frase en la fila; puede seguir llegando mientras se oye. [empezo] y [fin] dan falso si se interrumpió antes. */
    class Trozo internal constructor(internal var pcm: ShortArray, internal var hay: Int = pcm.size, internal var completo: Boolean = true, internal val largo: Int = hay) {
        val empezo = CompletableDeferred<Boolean>(); val fin = CompletableDeferred<Boolean>()
        internal var va = 0
        /** Esperando a tener suficiente para no quedarse a medias. */
        internal var espera = !completo
        /** Cuándo llegó lo primero y cuánto era: de ahí sale qué tan rápido viene. */
        internal var desde = 0L; internal var primero = 0
    }

    @Volatile var volumen = .8f
    /** Qué tan fuerte es el fondo, de 0 a 1. */
    @Volatile var fondo = 1f
    @Volatile var ritmo = 1f
    private val cola = ArrayDeque<Trozo>()
    /** Segundos de voz que llegan por segundo. Se mide con cada frase; al principio no se sabe y se va a lo seguro. */
    private var llega = .9f
    private var rampa = 1f
    /** El hilo que está sonando. Si deja de ser el de aquí, se termina solo. */
    @Volatile private var hilo: Thread? = null

    @Synchronized fun encender() { if (hilo == null) hilo = Thread({ correr() }, "llamada").also { it.isDaemon = true; hilo = it; it.start() } }
    /** Se oye en cuanto termine lo que ya está en la fila. */
    fun poner(pcm: ByteArray) = poner(Trozo(ShortArray(pcm.size / 2) { i -> muestra(pcm, i) }))
    fun poner(t: Trozo): Trozo { synchronized(cola) { cola.addLast(t) }; encender(); return t }
    /** Una frase que apenas se está haciendo. Se mete a la fila con [poner] y se le pega lo que va llegando. [letras] da una idea de cuánto dura. */
    fun nuevo(letras: Int) = Trozo(ShortArray(SEGUNDO * 3), 0, false, letras * POR_LETRA)
    fun agregar(t: Trozo, pcm: ByteArray, ahora: Long = System.nanoTime() / 1_000_000) = synchronized(cola) {
        val n = pcm.size / 2; if (t.completo || n == 0) return@synchronized
        if (t.hay + n > t.pcm.size) t.pcm = t.pcm.copyOf(maxOf(t.pcm.size * 2, t.hay + n))
        for (i in 0 until n) t.pcm[t.hay + i] = muestra(pcm, i)
        t.hay += n
        if (t.primero == 0) { t.primero = n; t.desde = ahora } else if (ahora - t.desde >= 120) llega = ((t.hay - t.primero) / 24f / (ahora - t.desde)).coerceIn(.2f, 5f)
    }
    /** Ya no llega más: se dice lo que haya. */
    fun cerrar(t: Trozo) = synchronized(cola) { t.completo = true }
    private fun muestra(b: ByteArray, i: Int) = ((b[2 * i + 1].toInt() shl 8) or (b[2 * i].toInt() and 255)).toShort()
    /** ¿Alcanza lo que hay para que lo demás llegue a tiempo? Si llega más lento de lo que ella habla, se junta un poco más antes de empezar. */
    internal fun alcanza(t: Trozo): Boolean {
        val falta = (t.largo - t.hay).coerceAtLeast(0)
        return t.completo || t.hay - t.va >= COLCHON + (falta * (ritmo / llega - 1)).coerceAtLeast(0f)
    }
    /** Interrumpir: se calla de inmediato, con una bajada cortita para que no truene. El fondo sigue. */
    fun vaciar() = synchronized(cola) {
        val suena = cola.firstOrNull()?.takeIf { it.va > 0 }
        cola.forEach { if (it !== suena) soltar(it) }; cola.clear()
        if (suena != null) { cola.addLast(Trozo(ShortArray(minOf(CUADRO, suena.hay - suena.va)) { i -> (suena.pcm[suena.va + i] * (1f - i / CUADRO.toFloat())).toInt().toShort() })); soltar(suena) }
    }
    val callada get() = synchronized(cola) { cola.isEmpty() }
    @Synchronized fun apagar() { hilo = null; olvidar() }
    private fun olvidar() = synchronized(cola) { cola.forEach(::soltar); cola.clear() }
    private fun soltar(t: Trozo) { t.empezo.complete(false); t.fin.complete(false) }

    private fun correr() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
        val x = ShortArray(CUADRO); val cuarto = Cuarto(); var salida: Salida? = null; var fallas = 0; var v = 1f; val yo = Thread.currentThread()
        try {
            while (hilo === yo) {
                val s = salida ?: abrir()?.also { salida = it; v = 1f }
                if (s == null) { if (++fallas > 5) break; Thread.sleep(200); continue } // sin bocina (otra app, unos audífonos que se fueron): se intenta de nuevo
                if (ritmo != v) { v = ritmo; s.ritmo(v) }
                llenar(x, cuarto)
                if (s.escribir(x)) fallas = 0 else { runCatching { s.cerrar() }; salida = null; if (++fallas > 5) break }
            }
        } finally { runCatching { salida?.cerrar() }; synchronized(this) { if (hilo === yo) apagar() } }
    }
    private fun llenar(x: ShortArray, cuarto: Cuarto) {
        val g = volumen; val f = fondo
        synchronized(cola) {
            for (i in x.indices) {
                var voz = 0f; val t = cola.firstOrNull()
                if (t != null && t.espera && alcanza(t)) { t.espera = false; rampa = if (t.va == 0) 1f else 0f }
                if (t != null && !t.espera) {
                    if (t.va == 0) { t.empezo.complete(true); rampa = 1f }
                    // Si se está acabando lo que ha llegado, baja poco a poco en vez de cortarse, y vuelve igual.
                    rampa += ((if (t.completo || t.hay - t.va > ORILLA) 1f else 0f) - rampa).coerceIn(-1f / ORILLA, 1f / ORILLA)
                    if (t.va < t.hay) voz = t.pcm[t.va++] * rampa
                    if (t.va >= t.hay) { if (t.completo) { cola.removeFirst(); t.empezo.complete(true); t.fin.complete(true) } else t.espera = true }
                }
                x[i] = ((voz + cuarto.sigue() * f) * g).coerceIn(-32_000f, 32_000f).toInt().toShort()
            }
        }
    }

    /** El aire de un cuarto: ruido grave y parejo, unos 30 dB por debajo de la voz, con un vaivén muy lento. Se calcula, no es una grabación. */
    internal class Cuarto(private val azar: Random = Random(7)) {
        private var grave = 0f; private var medio = 0f; private var fase = 0f
        fun sigue(): Float {
            val r = azar.nextFloat() * 2 - 1
            grave += (r - grave) * .06f; medio += (r - medio) * .25f
            fase += 1f / (24_000 * 9); if (fase >= 1) fase -= 1f
            return (grave * 900f + medio * 300f) * (1f + .22f * kotlin.math.sin(fase * 6.2831855f))
        }
    }

    private class Bocina private constructor(private val t: AudioTrack) : Salida {
        override fun escribir(x: ShortArray) = runCatching { t.write(x, 0, x.size, AudioTrack.WRITE_BLOCKING) == x.size }.getOrDefault(false)
        override fun ritmo(v: Float) { runCatching { t.playbackParams = PlaybackParams().setPitch(1f).setSpeed(v) } }
        override fun cerrar() { runCatching { t.pause(); t.flush() }; t.release() }
        companion object {
            fun abrir(): Salida? = runCatching {
                val forma = AudioFormat.Builder().setSampleRate(24_000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
                val cabe = maxOf(AudioTrack.getMinBufferSize(24_000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT) * 2, CUADRO * 2 * 6)
                val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).setUsage(AudioAttributes.USAGE_MEDIA).build())
                    .setAudioFormat(forma).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(cabe).build()
                t.play(); Bocina(t)
            }.getOrNull()
        }
    }
    companion object {
        /** 20 ms a 24 kHz. */
        const val CUADRO = 480
        private const val SEGUNDO = 24_000
        /** Lo que tarda en decir una letra, tirándole a despacio: dice unas 16 por segundo. */
        private const val POR_LETRA = SEGUNDO / 13
        /** Con esto se empieza una frase que sigue llegando: un cuarto de segundo. */
        private const val COLCHON = SEGUNDO / 4
        private const val ORILLA = 240
        /** Lo que tarda en oírse lo último que se escribió. */
        const val COLITA = 140L
    }
}
