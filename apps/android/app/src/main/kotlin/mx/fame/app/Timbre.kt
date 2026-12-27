package mx.fame.app

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import mx.fame.app.diseno.Capas
import mx.fame.app.diseno.Taller
import mx.fame.app.nucleo.Calidad
import mx.fame.app.pantallas.ConTema
import mx.fame.app.pantallas.TimbreLleno

/** La llamada entrante a pantalla completa, sobre el bloqueo. Solo enseña quién llama; para contestar hay que desbloquear. */
class Timbre : ComponentActivity() {
    private val f get() = (application as App).fame
    private var saliendo = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val negro = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT); enableEdgeToEdge(negro, negro)
        val taller = Taller(this) { f.vida.ajustes }
        setContent {
            val e = f.vida.entrante; val ultima = remember { e }
            LaunchedEffect(e?.token) { if (e != null) delay((e.vence - System.currentTimeMillis()).coerceAtLeast(0L)); e?.let { f.resolver(it.token, false) }; if (!saliendo) finish() }
            ConTema(f, taller, remember { Capas() }, true, Calidad.EQUILIBRADA) { (e ?: ultima)?.let { x -> TimbreLleno(x, { abrir("contestar", x.token) }, { f.resolver(x.token, false); f.almacen.yaMismo() }, { saliendo = true; f.resolver(x.token, false); abrir("chat", x.personaje) }) } }
        }
    }

    private fun abrir(que: String, valor: String) {
        val ir = { startActivity(Intent(this, MainActivity::class.java).putExtra(que, valor).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }
        val k = getSystemService(KeyguardManager::class.java)
        if (!k.isKeyguardLocked) return ir()
        k.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() { override fun onDismissSucceeded() { ir() }; override fun onDismissCancelled() { if (saliendo) finish() } })
    }
}

/** El tono y la vibración del teléfono mientras la app está a la vista. Respeta el modo silencio. */
class Campana(private val c: Context) {
    private var tono: Ringtone? = null
    private val vibrador get() = c.getSystemService(Vibrator::class.java)
    fun sonar() {
        if (tono != null) return
        val a = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(); val modo = c.getSystemService(AudioManager::class.java).ringerMode
        tono = runCatching { RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply { audioAttributes = a; isLooping = true; if (modo == AudioManager.RINGER_MODE_NORMAL) play() } }.getOrNull()
        if (modo != AudioManager.RINGER_MODE_SILENT) runCatching { vibrador?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 900), 0), a) }
    }
    fun callar() { runCatching { tono?.stop() }; tono = null; runCatching { vibrador?.cancel() } }
}
