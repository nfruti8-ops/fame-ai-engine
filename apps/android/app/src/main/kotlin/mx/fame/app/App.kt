package mx.fame.app

import android.app.Application
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import mx.fame.app.nucleo.Chat
import mx.fame.app.nucleo.Fame
import mx.fame.app.nucleo.Mensaje
import mx.fame.app.nucleo.Motor

class App : Application() {
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** La pantalla, mientras se ve. Si no hay, los mensajes se cuentan con una notificación. */
    var enPantalla: ((Chat, Mensaje) -> Unit)? = null

    /** Vive con el proceso: una respuesta que viene en camino llega aunque se cierre la pantalla. */
    val fame by lazy {
        Fame(Motor(assets.open("fame.json").bufferedReader().readText()), File(filesDir, "fame"), alcance, BuildConfig.CONEXION, runCatching { assets.open("primeras.json").bufferedReader().readText() }.getOrNull()).also { f ->
            f.alLlegar = { c, m -> enPantalla?.invoke(c, m) ?: Notis.mensaje(this, f, c) }
            f.alTimbrar = { e -> Notis.llamada(this, f, e.takeIf { enPantalla == null }) } // con la app a la vista suena y se ve adentro
            f.vida.entrante?.let { if (it.vence <= System.currentTimeMillis()) f.resolver(it.token, false) }
            f.alAbrir = { Notis.quitar(this, it) }
            f.agente.alTerminar = { id, t -> if (enPantalla == null) Notis.agente(this, f, id, t) }
            f.agente.alPreguntar = { id, p -> if (enPantalla == null) Notis.agente(this, f, id, "Necesito tu permiso para seguir: ${mx.fame.app.pantallas.quiere(p)}") }
            f.alProgramar = { Despertador.poner(this, f) }
            f.hacerseViral()
            f.ojos = { n -> kotlinx.coroutines.withContext(Dispatchers.IO) { mx.fame.app.diseno.Fotos.paraVer(f.almacen.fotos, n) } }
            f.oido = mx.fame.app.lia.OidoDelTelefono(this)
            f.correr = { mx.fame.app.lia.Programas(this).correr(it) }
        }
    }

    override fun onCreate() { super.onCreate(); Notis.canales(this); Ronda.cadaRato(this) }

    /** Con la app cerrada: pregunta qué te tocó en la red de IA y lo avisa. */
    suspend fun verRed() { if (fame.vida.adulto && !fame.soloLia) fame.red.intenta { novedades(fame.vida.redVisto) }?.let { n -> val l = fame.recibir(n.avisos); if (enPantalla == null) Notis.red(this, fame, l) } }

    /** Lo que llegó a su hora se publica; si nadie está viendo la app, se avisa. */
    fun publicar() { fame.publicarDebidas().forEach { if (enPantalla == null) Notis.publicacion(this, fame, it) }; fame.recordatoriosDebidos().forEach { Notis.recordatorio(this, it) }; fame.agente.avisosDebidos().forEach { Notis.recordatorio(this, it) }; fame.citasDebidas() }
}
