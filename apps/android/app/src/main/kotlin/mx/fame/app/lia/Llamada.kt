package mx.fame.app.lia

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import mx.fame.app.nucleo.Fallo
import mx.fame.app.nucleo.Motor

/** Las instrucciones afectan solo a la llamada, nunca al volumen del sistema. */
fun volumenLia(texto: String, actual: Float): Float {
    val t = Motor.doblar(texto)
    return when {
        Regex("""\b(habla(me)? (mas |un poco mas )?(baj[oa]|bajit[oa]|suave|despacio y bajito)|baja(le)? (el )?volumen|susurra(me)?)\b""").containsMatchIn(t) -> .38f
        Regex("""\b(habla(me)? (mas )?(fuerte|alto)|sube(le)? (el )?volumen)\b""").containsMatchIn(t) -> 1f
        Regex("""\b(habla(me)? (normal|como antes)|volumen normal)\b""").containsMatchIn(t) -> .8f
        else -> actual
    }
}

fun frasesLia(texto: String): List<String> = buildList {
    var resto = texto.replace(Regex("""https?://\S+"""), "enlace").trim()
    while (resto.isNotEmpty()) {
        val n = if (resto.length <= 140) resto.length else {
            val tramo = resto.take(140)
            val fin = tramo.lastIndexOfAny(charArrayOf('.', '?', '!', ',', '…'))
            if (fin >= 50) fin + 1 else tramo.lastIndexOf(' ').takeIf { it > 0 } ?: 140
        }
        add(resto.take(n).trim())
        resto = resto.drop(n).trimStart()
    }
}

/** Un reproductor por llamada. El PCM se queda en memoria y se libera al interrumpir. */
class HablaLia(
    private val pedir: suspend (String, Int, String, Boolean) -> ByteArray,
    /** En una llamada todo sale por una sola pista; las notas de voz usan una cada una. */
    private val corriente: Corriente? = null,
    /** Cuántas veces se pide una frase. Si no sale, se queda por escrito: nunca se cambia por otra voz. */
    private val intentos: Int = 2,
    /** En una llamada: la voz llega por pedazos conforme se hace, y se empieza a oír sin esperar la frase completa. */
    private val seguir: (suspend (String, Int, String, Boolean, (ByteArray) -> Unit) -> Unit)? = null,
    /** La frase que se oye, y si se quedó sin audio. */
    private val alSonar: (String, Boolean) -> Unit
) : Habla {
    var siente = "calma"
    var volumen = .8f
        set(x) { field = x; corriente?.volumen = x }
    var perfil = 1
    /** De 0 a 1, mientras suena. */
    var alAvanzar: (Float) -> Unit = {}
    /** Más rápido o más lento sin cambiar el tono; null usa la velocidad de los ajustes. */
    var ritmo: Float? = null
        set(x) { field = x; if (x != null) runCatching { pista?.let { aCompas(it, x) } } }
    private var enPausa = false
    private var pista: AudioTrack? = null
    private var generacion = 0

    /** [entera]: la oración completa, en su último pedazo; así se guarda lo que de verdad se oyó. */
    internal class Toma(val frase: String, val pcm: ByteArray?, val turno: Int, val entera: String? = frase, val trozo: Corriente.Trozo? = null) {
        val hay get() = pcm != null || trozo != null
        /** «Hola, amor.» se acaba en menos de 1.6 s. Si apenas va llegando, se calcula por sus letras. */
        val cortita get() = if (trozo != null) frase.length < 24 else pcm != null && pcm.size < 76_800
    }
    internal class Suena(val toma: Toma, val trozo: Corriente.Trozo?)

    /** La llamada empieza: el fondo suena desde ahora y hasta colgar. */
    fun abrirLlamada(fondo: Boolean) { corriente?.fondo = if (fondo) 1f else 0f; corriente?.volumen = volumen; corriente?.encender() }
    /** Pega la frase a lo que ya está sonando. */
    internal fun encolar(toma: Toma, velocidad: Float): Suena {
        val c = corriente
        if (c == null || !toma.hay || toma.turno != generacion) return Suena(toma, null)
        c.ritmo = ritmo ?: velocidad.coerceIn(.85f, 1.15f)
        return Suena(toma, toma.trozo?.let(c::poner) ?: c.poner(toma.pcm!!))
    }
    /** Espera a que se oiga completa. Falso si se interrumpió. Una frase que no salió se lee en la pantalla y la plática sigue. */
    internal suspend fun oir(s: Suena, velocidad: Float): Boolean {
        if (!s.toma.hay) { if (s.toma.turno != generacion) return false; alSonar(s.toma.frase, true); delay((s.toma.frase.length * 45L).coerceIn(900L, 4_000L)); return s.toma.turno == generacion }
        val t = s.trozo ?: return s.toma.trozo == null && reproducir(s.toma, velocidad)
        if (!t.empezo.await()) return false
        alSonar(s.toma.frase, false)
        return t.fin.await() && s.toma.turno == generacion
    }
    internal fun callada() = corriente?.callada != false
    /** Lo último que se escribió todavía se está oyendo: si el micrófono se abre antes, la escucha a ella. */
    internal suspend fun colita() { if (corriente != null) delay(Corriente.COLITA) }

    internal suspend fun preparar(frase: String, emocion: String, entera: String? = frase): Toma {
        val turno = generacion
        var pcm: ByteArray? = null; var trozo: Corriente.Trozo? = null
        for (i in 1..intentos) {
            try {
                if (seguir != null && corriente != null) trozo = porPedazos(frase, emocion, corriente, seguir) else pcm = pedir(frase, perfil, emocion, volumen < .5f)
            } catch (e: CancellationException) { throw e }
              catch (e: Fallo) { if (e.codigo in listOf(403, 422)) throw e }
              catch (_: Exception) { }
            currentCoroutineContext().ensureActive()
            if (pcm != null || trozo != null || i == intentos) break
            delay(300L * i)
        }
        return Toma(frase, pcm, turno, entera, trozo)
    }
    /** Vuelve con lo primero que llega; lo demás se le va pegando aunque ya se esté oyendo. Si se corta a medias, se dice hasta ahí. Lanza si no llegó nada. */
    private suspend fun porPedazos(frase: String, emocion: String, c: Corriente, seguir: suspend (String, Int, String, Boolean, (ByteArray) -> Unit) -> Unit): Corriente.Trozo? {
        val t = c.nuevo(frase.length); val llego = CompletableDeferred<Boolean>()
        CoroutineScope(currentCoroutineContext()).launch {
            try { seguir(frase, perfil, emocion, volumen < .5f) { c.agregar(t, it); llego.complete(true) } }
            catch (e: CancellationException) { throw e } catch (e: Exception) { llego.completeExceptionally(e) }
            finally { c.cerrar(t); llego.complete(false) }
        }
        return t.takeIf { llego.await() }
    }

    /** Falso si se interrumpió o si no hay audio que poner. */
    internal suspend fun reproducir(toma: Toma, velocidad: Float): Boolean = if (toma.trozo != null) oir(encolar(toma, velocidad), velocidad) else
        toma.pcm != null && toma.turno == generacion && sonar(toma.pcm, toma.frase, velocidad) && toma.turno == generacion

    /** Un «a ver…» ya hecho, mientras llega la respuesta. */
    internal suspend fun reaccionar(frase: String, pcm: ByteArray, velocidad: Float) { sonar(pcm, frase, velocidad) }

    override suspend fun decir(texto: String, velocidad: Float): Boolean = kotlinx.coroutines.coroutineScope {
        val l = frasesLia(texto).filter { x -> x.any { it.isLetterOrDigit() } }
        var lista: kotlinx.coroutines.Deferred<Toma>? = null // mientras suena una se va haciendo la que sigue
        for ((i, frase) in l.withIndex()) {
            val toma = lista?.await() ?: preparar(frase, siente)
            lista = l.getOrNull(i + 1)?.let { async { preparar(it, siente) } }
            if (!reproducir(toma, velocidad)) { lista?.cancel(); return@coroutineScope false }
        }
        true
    }

    private suspend fun sonar(pcm: ByteArray, frase: String, velocidad: Float): Boolean {
        val c = corriente ?: return sonarSuelta(pcm, frase, velocidad)
        c.ritmo = ritmo ?: velocidad.coerceIn(.85f, 1.15f)
        val t = c.poner(pcm); if (!t.empezo.await()) return false
        alSonar(frase, false); return t.fin.await()
    }
    private suspend fun sonarSuelta(pcm: ByteArray, frase: String, velocidad: Float): Boolean = kotlinx.coroutines.coroutineScope {
        val largo = pcm.size > 720_000 // Android no aparta tanta memoria de un jalón: un audio largo se le va pasando poco a poco
        var pasa: kotlinx.coroutines.Job? = null
        try {
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(if (largo) AudioTrack.MODE_STREAM else AudioTrack.MODE_STATIC).setBufferSizeInBytes(if (largo) 96_000 else pcm.size).build()
            pista = t
            try {
                if (!largo && t.write(pcm, 0, pcm.size) != pcm.size) return@coroutineScope false
                t.setVolume(volumen)
                val v = ritmo ?: velocidad.coerceIn(.85f, 1.15f)
                if (v != 1f) aCompas(t, v)
                enPausa = false
                t.play()
                alSonar(frase, false)
                if (largo) pasa = launch(kotlinx.coroutines.Dispatchers.IO) {
                    var i = 0
                    while (isActive && i < pcm.size) {
                        val n = runCatching { t.write(pcm, i, minOf(9_600, pcm.size - i), AudioTrack.WRITE_NON_BLOCKING) }.getOrDefault(-1); if (n < 0) break
                        i += n; if (n < 9_600) delay(60)
                    }
                }
                val total = pcm.size / 2; var queda = 2000L + pcm.size / 38; var antes = SystemClock.elapsedRealtime()
                while (t.playbackHeadPosition < total && (enPausa || t.playState == AudioTrack.PLAYSTATE_PLAYING)) {
                    delay(30)
                    val ya = SystemClock.elapsedRealtime(); if (!enPausa) queda -= ya - antes; antes = ya
                    alAvanzar((t.playbackHeadPosition.toFloat() / total).coerceIn(0f, 1f))
                    if (queda < 0) return@coroutineScope false
                }
                return@coroutineScope true
            } finally {
                if (pista === t) pista = null
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { pasa?.cancel(); pasa?.join() }
                t.release()
            }
        } catch (e: CancellationException) { throw e }
          catch (_: RuntimeException) { return@coroutineScope false }
    }

    private fun aCompas(t: AudioTrack, v: Float) { t.playbackParams = PlaybackParams().setPitch(1f).setSpeed(v) }
    /** Falso si no hay audio que detener a medias. */
    fun pausar(si: Boolean): Boolean {
        val t = pista ?: return false
        return runCatching { enPausa = si; if (si) t.pause() else { t.play(); ritmo?.let { aCompas(t, it) } } }.isSuccess
    }

    override fun callar() {
        generacion++
        enPausa = false
        runCatching { pista?.pause() }
        corriente?.vaciar()
    }
    override fun soltar() { callar(); corriente?.apagar() }
}
