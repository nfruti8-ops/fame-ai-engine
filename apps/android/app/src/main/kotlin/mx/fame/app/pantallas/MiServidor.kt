package mx.fame.app.pantallas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Fallo
import mx.fame.app.nucleo.OtroServidor
import mx.fame.app.nucleo.Servidor

/** Dónde corre tu IA. El de fábrica se encuentra solo; este apartado es para mudarse a otro sin instalar otra app. */
@Composable
fun MiServidor() {
    val f = LocalFame.current; val capas = LocalCapas.current; val o = f.vida.servidor; val s = rememberCoroutineScope()
    var pregunto by remember(o) { mutableStateOf(true) }; var e by remember(o) { mutableStateOf<Servidor.Estado?>(null) }
    LaunchedEffect(o) { e = f.estadoDelServidor(); if (e == null) f.servidorVivo(); pregunto = false }
    Hoja("Servidor", "Donde corre tu IA") {
        Grupo {
            Renglon(if (o == null) "El de fábrica" else "El tuyo", nota = o?.url?.substringAfter("://") ?: "La app lo encuentra sola", icono = Ico.GLOBO)
            Renglon("Estado", nota = when { pregunto -> "Preguntando"; e != null -> if (Servidor.alDia(e!!.version)) "${e!!.version}, al día" else "${e!!.version.ifEmpty { "Es de antes de la 3.8" }}: reinícialo para que se actualice"; f.ajeno -> "Atiende a otro teléfono"; else -> "No contesta" }, icono = Ico.DISCO)
            if (o != null) Renglon("Huella", nota = Servidor.corta(o.huella), icono = Ico.CANDADO)
        }
        if (f.ajeno && !pregunto) Boton("Entrar con tu clave", Modifier.fillMaxWidth(), icono = Ico.CANDADO) { capas.pedirEntrada { s.launch { e = f.estadoDelServidor() } } }
        Boton("Cambiar de servidor", Modifier.fillMaxWidth(), Tono.SUAVE, Ico.GIRAR) { capas.otroServidor() }
        if (o != null) Boton("Volver al de fábrica", Modifier.fillMaxWidth(), Tono.SUAVE) { capas.volverAlDeFabrica() }
        Texto("Tus chats, tus recuerdos y tus fotos viven en este teléfono: al cambiar de servidor no se borra ni se pierde nada.", Modifier.padding(horizontal = 6.dp), Letra.menor, color.suave)
    }
}

private fun Capas.volverAlDeFabrica() = dialogo("Volver al de fábrica") { c ->
    val f = LocalFame.current
    Texto("¿Volver al servidor de fábrica?", estilo = Letra.titulo, centro = true)
    Texto("El tuyo no se borra: puedes volver a él cuando quieras con el mismo código.", Modifier.padding(top = 6.dp, bottom = 20.dp), color = color.suave, centro = true)
    Boton("Volver", Modifier.fillMaxWidth()) { c.cerrar(); f.cambiarServidor(null); avisar(Ico.PALOMA, "Listo") }; Boton("Cancelar", Modifier.padding(top = 8.dp).fillMaxWidth(), Tono.SUAVE) { c.cerrar() }
}

private fun Capas.otroServidor() = hoja("Cambiar de servidor", alta = true) { c ->
    val f = LocalFame.current; val s = rememberCoroutineScope(); val t = rememberTextFieldState()
    var ocupado by remember { mutableStateOf(false) }; var error by remember { mutableStateOf<String?>(null) }; var hallado by remember { mutableStateOf<OtroServidor?>(null) }; var conCodigo by remember { mutableStateOf(false) }
    CuerpoHoja("Cambiar de servidor", "Pega el código que te dio el instalador, o escribe la dirección") { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val h = hallado
        if (h == null) {
            Campo(t, "fames1_… o 192.168.1.50", lineas = 4, maximo = 400); error?.let { Texto(it, estilo = Letra.menor, color = Senal.rojo) }
            Boton("Buscar", Modifier.fillMaxWidth(), activo = t.text.isNotBlank(), ocupado = ocupado) {
                val x = Servidor.leerCodigo(t.text.toString()); if (ocupado) return@Boton
                if (x == null) { error = "Eso no es un código ni una dirección. El código empieza con fames1_."; return@Boton }
                ocupado = true; error = null
                s.launch { try { val vio = f.conocerServidor(x.first); if (x.second != null && x.second != vio) error = "Ahí contesta un servidor distinto al de tu código. No se cambió nada." else { conCodigo = x.second != null; hallado = OtroServidor(x.first, vio) } } catch (e: Fallo) { error = e.message } finally { ocupado = false } }
            }
        } else {
            Grupo { Renglon("Dirección", nota = h.url.substringAfter("://"), icono = Ico.GLOBO); Renglon("Huella", nota = Servidor.corta(h.huella), icono = Ico.CANDADO) }
            Texto(if (conCodigo) "La huella coincide con la de tu código: es el tuyo." else "Compara esta huella con la que enseñó el instalador en tu servidor. Si no es igual, no lo uses: alguien podría estar en medio.", estilo = Letra.menor, color = color.suave)
            Boton(if (conCodigo) "Usar este servidor" else "Es la misma, usarlo", Modifier.fillMaxWidth()) { f.cambiarServidor(h); c.cerrar(); avisar(Ico.PALOMA, "Ahora usas ese servidor") }
            Boton("Cancelar", Modifier.fillMaxWidth(), Tono.SUAVE) { hallado = null }
        }
    } }
}
