package mx.fame.app.diseno

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.staticCompositionLocalOf
import mx.fame.app.R
import mx.fame.app.nucleo.Ajustes

/** Sonidos originales, sintetizados por `herramientas/sonidos.py`. Cada uno pertenece a una categoría que se puede apagar. */
enum class Sonido(val res: Int, val grupo: String, val fuerza: Float = 1f) {
    TOQUE(R.raw.toque, "botones", .5f), CAMBIO(R.raw.cambio, "botones", .6f), TECLA(R.raw.tecla, "teclado", .45f), TECLA_BORRAR(R.raw.tecla_borrar, "teclado", .45f), TECLA_ESPACIO(R.raw.tecla_espacio, "teclado", .5f),
    ENVIAR(R.raw.enviar, "mensajes"), RECIBIR(R.raw.recibir, "mensajes"), REACCION(R.raw.reaccion, "mensajes", .8f),
    ABRIR(R.raw.abrir, "ventanas", .55f), CERRAR(R.raw.cerrar, "ventanas", .5f), BORRAR(R.raw.borrar, "ventanas", .8f),
    EXITO(R.raw.exito, "celebraciones"), LOGRO(R.raw.logro, "celebraciones"), FUEGO(R.raw.fuego, "celebraciones"),
    ERROR(R.raw.error, "avisos"), AVISO(R.raw.aviso, "avisos"), SEGUIDOR(R.raw.seguidor, "avisos", .9f), PUBLICAR(R.raw.publicar, "avisos", .9f),
}
val GruposDeSonido = listOf("botones" to "Botones", "teclado" to "Teclado", "mensajes" to "Mensajes", "ventanas" to "Ventanas", "celebraciones" to "Celebraciones", "avisos" to "Avisos")

enum class Toque { LIGERO, MEDIO, FUERTE, SELECCION, EXITO, ERROR, ALERTA, UMBRAL, TECLA, REACCION }

/** Sonido y vibración. Respeta el modo silencio del teléfono y las preferencias de la app. */
class Taller(ctx: Context, private val ajustes: () -> Ajustes) {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val listos = HashSet<Int>()
    private val ids: Map<Sonido, Int>
    private val vibrador: Vibrator? = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)
    private val fino = vibrador?.hasAmplitudeControl() == true
    private val rico = Build.VERSION.SDK_INT >= 30 && vibrador?.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK) == true

    init {
        pool.setOnLoadCompleteListener { _, id, ok -> if (ok == 0) synchronized(listos) { listos += id } }
        ids = Sonido.entries.associateWith { pool.load(ctx, it.res, 1) }
    }

    fun sonar(s: Sonido) {
        val a = ajustes()
        if (s.grupo !in a.sonidos || a.volumen <= 0f || audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val id = ids.getValue(s)
        if (synchronized(listos) { id !in listos }) return
        val v = a.volumen * s.fuerza
        // Un poco de variación para que escribir no suene a metralleta.
        pool.play(id, v, v, 0, 0, if (s.grupo == "teclado") .96f + Math.random().toFloat() * .08f else 1f)
    }

    fun vibrar(t: Toque) {
        val a = ajustes(); val v = vibrador ?: return
        val f = a.vibracion
        if (f <= 0f || !v.hasVibrator() || (t == Toque.TECLA && !a.vibracionTeclado)) return
        fun golpe(ms: Long, amp: Int) = VibrationEffect.createOneShot(ms, if (fino) (amp * f).toInt().coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE)
        fun serie(vararg p: Pair<Long, Int>) = if (fino) VibrationEffect.createWaveform(p.map { it.first }.toLongArray(), p.map { (it.second * f).toInt().coerceIn(0, 255) }.toIntArray(), -1) else VibrationEffect.createWaveform(longArrayOf(0) + p.map { it.first }.toLongArray(), -1)
        fun tic(prim: Int, fuerza: Float) = if (Build.VERSION.SDK_INT >= 30 && rico) VibrationEffect.startComposition().addPrimitive(prim, (fuerza * f).coerceIn(0f, 1f)).compose() else null
        v.vibrate(
            when (t) {
                Toque.LIGERO -> tic(VibrationEffect.Composition.PRIMITIVE_TICK, .55f) ?: golpe(9, 60)
                Toque.TECLA -> tic(VibrationEffect.Composition.PRIMITIVE_TICK, .4f) ?: golpe(7, 45)
                Toque.SELECCION -> tic(VibrationEffect.Composition.PRIMITIVE_TICK, .7f) ?: golpe(8, 70)
                Toque.MEDIO -> tic(VibrationEffect.Composition.PRIMITIVE_CLICK, .65f) ?: golpe(16, 120)
                Toque.UMBRAL -> tic(VibrationEffect.Composition.PRIMITIVE_CLICK, .85f) ?: golpe(14, 150)
                Toque.FUERTE -> tic(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f) ?: golpe(26, 210)
                Toque.REACCION -> serie(8L to 60, 40L to 0, 14L to 140)
                Toque.EXITO -> serie(12L to 90, 70L to 0, 24L to 190)
                Toque.ERROR -> serie(18L to 170, 60L to 0, 18L to 170, 60L to 0, 18L to 170)
                Toque.ALERTA -> serie(26L to 150, 90L to 0, 14L to 90)
            },
        )
    }
    fun soltar() = pool.release()
}
val LocalTaller = staticCompositionLocalOf<Taller> { error("sin taller") }
