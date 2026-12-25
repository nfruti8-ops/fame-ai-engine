package mx.fame.app

import android.app.Application
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import mx.fame.app.nucleo.Fame
import mx.fame.app.nucleo.Motor

class App : Application() {
    /** Vive con el proceso: una respuesta que viene en camino llega aunque se cierre la pantalla. */
    val fame by lazy { Fame(Motor(assets.open("fame.json").bufferedReader().readText()), File(filesDir, "fame"), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), BuildConfig.CONEXION, runCatching { assets.open("primeras.json").bufferedReader().readText() }.getOrNull()) }
}
