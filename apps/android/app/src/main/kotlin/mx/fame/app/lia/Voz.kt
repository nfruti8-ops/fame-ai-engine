package mx.fame.app.lia

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** La voz del teléfono o la de la llamada. */
interface Habla {
    data class Opcion(val id: String, val titulo: String, val enLinea: Boolean)
    /** null si se puede usar; si no, qué falta. */
    suspend fun falta(): String?
    suspend fun voces(): List<Opcion>
    /** Termina cuando acaba de decirlo o cuando la callan. */
    suspend fun decir(texto: String, voz: String?, velocidad: Float): Boolean
    suspend fun decirConVolumen(texto: String, voz: String?, velocidad: Float, volumen: Float) = decir(texto, voz, velocidad)
    fun callar()
    fun soltar()
}

/** Quien escucha. */
interface Oido {
    fun falta(): String?
    sealed interface Oyo { data class Texto(val t: String) : Oyo; data object Nada : Oyo; data class Fallo(val por: String) : Oyo }
    suspend fun escuchar(parcial: (String) -> Unit): Oyo
    fun parar()
}

class HablaDelTelefono(private val ctx: Context) : Habla {
    private var tts: TextToSpeech? = null
    private var listo: CompletableDeferred<Boolean>? = null
    private val esperas = java.util.concurrent.ConcurrentHashMap<String, (Boolean) -> Unit>()
    private var n = 0

    private suspend fun motor(): TextToSpeech? {
        val d = listo ?: CompletableDeferred<Boolean>().also { l ->
            listo = l
            tts = TextToSpeech(ctx.applicationContext) { l.complete(it == TextToSpeech.SUCCESS) }.apply {
                setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String) {}
                    override fun onDone(id: String) { esperas.remove(id)?.invoke(true) }
                    @Deprecated("") override fun onError(id: String) { esperas.remove(id)?.invoke(false) }
                    override fun onStop(id: String, i: Boolean) { esperas.remove(id)?.invoke(false) }
                })
            }
        }
        if (withTimeoutOrNull(8_000) { d.await() } != true) { soltar(); return null }
        return tts
    }

    override suspend fun falta(): String? {
        val t = motor() ?: return "Este teléfono no tiene un motor de voz. Instala «Servicios de voz de Google»."
        return if (t.isLanguageAvailable(Locale.forLanguageTag("es")) < TextToSpeech.LANG_AVAILABLE) "Falta descargar la voz en español en los ajustes de tu teléfono." else null
    }

    override suspend fun voces(): List<Habla.Opcion> = runCatching { motor()?.voices }.getOrNull().orEmpty().filter { it.locale.language == "es" && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
        .sortedWith(compareBy({ ORDEN.indexOf(it.locale.country).let { i -> if (i < 0) 9 else i } }, { it.isNetworkConnectionRequired }, { -it.quality }, { it.name }))
        .groupBy { it.locale.country }.flatMap { (p, l) -> l.mapIndexed { i, v -> Habla.Opcion(v.name, "${Locale("es", p).displayCountry.ifEmpty { "Español" }} ${i + 1}", v.isNetworkConnectionRequired) } }

    override suspend fun decir(texto: String, voz: String?, velocidad: Float) = decirConVolumen(texto, voz, velocidad, 1f)
    override suspend fun decirConVolumen(texto: String, voz: String?, velocidad: Float, volumen: Float): Boolean {
        val t = motor() ?: return false; val limpio = texto.replace(Regex("https?://\\S+"), "enlace").trim(); if (limpio.isEmpty()) return true
        val v = runCatching { t.voices }.getOrNull().orEmpty(); val elegida = v.find { it.name == voz } ?: voces().firstOrNull()?.let { o -> v.find { it.name == o.id } }
        if (elegida != null) t.voice = elegida else t.language = Locale("es", "MX")
        t.setSpeechRate(velocidad.coerceIn(.6f, 1.6f))
        return suspendCancellableCoroutine { c ->
            val id = "v${n++}"; esperas[id] = { if (c.isActive) c.resume(it) }
            c.invokeOnCancellation { esperas.remove(id); t.stop() }
            if (t.speak(limpio.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volumen) }, id) != TextToSpeech.SUCCESS) esperas.remove(id)?.invoke(false)
        }
    }
    override fun callar() { tts?.stop(); esperas.keys.toList().forEach { esperas.remove(it)?.invoke(false) } }
    override fun soltar() { callar(); tts?.shutdown(); tts = null; listo = null }
    private companion object { val ORDEN = listOf("MX", "US", "419") }
}

/** El reconocedor del teléfono, casi siempre el de Google: puede mandarle el audio a su empresa. Hay que usarlo desde el hilo principal. */
class OidoDelTelefono(private val ctx: Context) : Oido {
    private var r: SpeechRecognizer? = null
    override fun falta(): String? = if (SpeechRecognizer.isRecognitionAvailable(ctx)) null else "Este teléfono no tiene reconocimiento de voz. Instala la app de Google o «Servicios de voz de Google»."

    override suspend fun escuchar(parcial: (String) -> Unit): Oido.Oyo {
        falta()?.let { return Oido.Oyo.Fallo(it) }
        return suspendCancellableCoroutine { c ->
            val x = SpeechRecognizer.createSpeechRecognizer(ctx); r = x
            fun fin(o: Oido.Oyo) { if (r === x) r = null; x.destroy(); if (c.isActive) c.resume(o) }
            fun Bundle?.texto() = this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            x.setRecognitionListener(object : RecognitionListener {
                override fun onPartialResults(b: Bundle?) { if (c.isActive) b.texto().takeIf { it.isNotEmpty() }?.let(parcial) }
                override fun onResults(b: Bundle?) = fin(b.texto().let { if (it.isBlank()) Oido.Oyo.Nada else Oido.Oyo.Texto(it) })
                override fun onError(e: Int) = fin(when (e) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_CLIENT -> Oido.Oyo.Nada
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> Oido.Oyo.Fallo("El reconocimiento de voz necesita internet y no contestó.")
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Oido.Oyo.Fallo("Falta el permiso del micrófono.")
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> Oido.Oyo.Fallo("Otra app está usando el micrófono.")
                    else -> Oido.Oyo.Fallo("No se pudo escuchar esta vez.")
                })
                override fun onReadyForSpeech(b: Bundle?) {}; override fun onBeginningOfSpeech() {}; override fun onRmsChanged(v: Float) {}; override fun onBufferReceived(b: ByteArray?) {}; override fun onEndOfSpeech() {}; override fun onEvent(t: Int, b: Bundle?) {}
            })
            c.invokeOnCancellation { if (r === x) r = null; x.destroy() }
            x.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX").putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName))
        }
    }
    override fun parar() { r?.stopListening() }
}
