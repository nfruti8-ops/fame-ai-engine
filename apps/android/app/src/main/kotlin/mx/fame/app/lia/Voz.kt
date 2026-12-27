package mx.fame.app.lia

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Quien habla: siempre la voz de Lía, hecha en su servidor. La voz del teléfono no se usa para nada. */
interface Habla {
    /** Termina cuando acaba de decirlo o cuando la callan. Falso si no se pudo. */
    suspend fun decir(texto: String, velocidad: Float): Boolean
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
