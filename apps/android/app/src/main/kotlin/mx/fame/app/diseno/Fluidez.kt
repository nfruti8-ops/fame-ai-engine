package mx.fame.app.diseno

import android.os.Handler
import android.os.HandlerThread
import android.os.Build
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import mx.fame.app.nucleo.Ajustes
import mx.fame.app.nucleo.Calidad

/** Lee de Android cuánto tardó cada cuadro que sí se dibujó. No estima nada. */
class Fluidez(private val w: Window, private val ajustes: () -> Ajustes) {
    var texto by mutableStateOf("midiendo"); private set
    private var baja by mutableIntStateOf(0)
    private val t = ArrayList<Long>(256); private var malas = 0; private var elegida: Calidad? = null

    init {
        val h = HandlerThread("fluidez").apply { start() }
        w.addOnFrameMetricsAvailableListener({ _, m, _ ->
            if (m.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L) { t += m.getMetric(FrameMetrics.TOTAL_DURATION); if (t.size >= 120) { val l = t.sorted(); t.clear(); cerrar(l) } }
        }, Handler(h.looper))
    }
    private fun cerrar(l: List<Long>) {
        val hz = (if (Build.VERSION.SDK_INT >= 30) w.context.display?.refreshRate else null) ?: 60f
        val plazo = 1e9 / hz; val tarde = l.count { it > plazo * 1.5 } * 100 / l.size
        fun ms(n: Long) = "%.1f".format(java.util.Locale.US, n / 1e6)
        w.decorView.post {
            texto = "${hz.toInt()} Hz · mediana ${ms(l[l.size / 2])} ms · p95 ${ms(l[l.size * 95 / 100])} ms · tarde $tarde%"
            // tres ventanas malas seguidas (unos 6 s de movimiento) bajan un nivel
            if (tarde > 22) malas++ else malas = 0
            if (malas >= 3 && ajustes().calidadAutomatica && baja < 3) { baja++; malas = 0 }
        }
    }
    fun enUso(c: Calidad): Calidad { if (c != elegida) { elegida = c; baja = 0 }; return if (ajustes().calidadAutomatica) Calidad.entries[(c.ordinal + baja).coerceAtMost(Calidad.entries.lastIndex)] else c }
}
