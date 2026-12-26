package mx.fame.app.pantallas

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mx.fame.app.diseno.*

val ES: Locale = Locale.forLanguageTag("es-MX")
fun hora(t: Long): String = SimpleDateFormat("H:mm", ES).format(Date(t))
fun horaEn(zona: String, t: Long): String = SimpleDateFormat("H:mm", ES).apply { timeZone = TimeZone.getTimeZone(zona) }.format(Date(t))
private fun diaNum(t: Long) = (t + TimeZone.getDefault().getOffset(t)) / 86_400_000
fun mismoDia(a: Long, b: Long) = diaNum(a) == diaNum(b)
fun dia(t: Long, ahora: Long): String = when (diaNum(ahora) - diaNum(t)) {
    0L -> "Hoy"; 1L -> "Ayer"
    in 2..6 -> SimpleDateFormat("EEEE", ES).format(Date(t)).replaceFirstChar { it.uppercase() }
    else -> SimpleDateFormat(if (Calendar.getInstance().get(Calendar.YEAR) == Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.YEAR)) "d 'de' MMMM" else "d MMM yyyy", ES).format(Date(t))
}
/** Las publicaciones con las que nace FAME no tienen hora: son de antes. */
fun hace(t: Long, ahora: Long): String { val s = (ahora - t) / 1000; return when { t == 0L -> "antes de que llegaras"; s < 60 -> "ahora"; s < 3600 -> "${s / 60} min"; s < 86_400 -> "${s / 3600} h"; s < 7 * 86_400 -> "${s / 86_400} d"; else -> dia(t, ahora) } }
fun horaODia(t: Long, ahora: Long) = if (mismoDia(t, ahora)) hora(t) else dia(t, ahora)

/** La hora, refrescada cada medio minuto. */
@Composable
fun ahoraVivo(): Long { val t by produceState(System.currentTimeMillis()) { while (true) { delay(30_000); value = System.currentTimeMillis() } }; return t }

/** Antes de la primera foto de un personaje. */
fun Capas.conPermiso(hacer: () -> Unit) = dialogo("Antes de subir una foto") { c ->
    Icono(Ico.CAMARA, tam = 34.dp); Texto("Usa una foto con permiso", Modifier.padding(top = 14.dp), Letra.titulo, centro = true)
    Texto("Si sale una persona real, tiene que ser tuya o tener su autorización. La foto se queda en este teléfono.", Modifier.padding(top = 6.dp, bottom = 22.dp), Letra.cuerpo, color.suave, centro = true)
    Boton("Tengo permiso", Modifier.fillMaxWidth()) { c.cerrar(); hacer() }; Boton("Cancelar", Modifier.padding(top = 8.dp).fillMaxWidth(), Tono.SUAVE) { c.cerrar() }
}

/** Selector de fotos del sistema: la app solo recibe las que la persona elige, sin permiso de galería. */
@Composable
fun elegirFotos(maximo: Int, videos: Boolean = false, alTener: (List<String>) -> Unit): () -> Unit {
    val ctx = LocalContext.current; val f = LocalFame.current; val s = rememberCoroutineScope(); val capas = LocalCapas.current
    fun traer(l: List<android.net.Uri>) { if (l.isNotEmpty()) s.launch { val r = withContext(Dispatchers.IO) { l.mapNotNull { if (ctx.contentResolver.getType(it)?.startsWith("video") == true) Fotos.importarVideo(ctx, f.almacen.fotos, it) else Fotos.importar(ctx, f.almacen.fotos, it) } }; if (r.size < l.size) capas.avisar(Ico.FOTO, if (videos) "Algo no se pudo abrir. Los videos pueden pesar hasta 300 MB" else "Hubo una foto que no se pudo abrir"); if (r.isNotEmpty()) alTener(r) } }
    val pide = PickVisualMediaRequest(if (videos) PickVisualMedia.ImageAndVideo else PickVisualMedia.ImageOnly)
    if (maximo == 1) { val l = rememberLauncherForActivityResult(PickVisualMedia()) { traer(listOfNotNull(it)) }; return { l.launch(pide) } }
    val l = rememberLauncherForActivityResult(remember(maximo) { PickMultipleVisualMedia(maximo) }) { traer(it.take(maximo)) }
    return { l.launch(pide) }
}

fun Capas.elegirPersonaje(titulo: String, nota: String? = null, grupos: Boolean = false, alElegir: (String) -> Unit) = hoja(titulo) { c ->
    val f = LocalFame.current
    CuerpoHoja(titulo, nota) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (grupos) f.chats.values.filter { it.esGrupo }.forEachIndexed { i, g -> Fila(Modifier.aparece(i), { AvatarGrupo(g.foto, g.miembros, 50.dp) }, g.nombre!!, "${g.miembros.size} personajes") { c.cerrar(); alElegir(g.id) } }
            f.personajes.forEachIndexed { i, p -> Fila(Modifier.aparece(i), { Avatar(p.slug, 50.dp) }, p.name, p.occupation.replaceFirstChar { it.uppercase() }) { c.cerrar(); alElegir(p.slug) } }
        }
    }
}

@Composable
fun Fila(modifier: Modifier, avatar: @Composable () -> Unit, titulo: String, nota: String, final: @Composable () -> Unit = {}, alTocar: () -> Unit) = Row(modifier.fillMaxWidth().pulsable(.975f, sonido = Sonido.TOQUE, alTocar = alTocar).heightIn(min = 66.dp).padding(vertical = 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    avatar()
    Column(Modifier.weight(1f)) { Texto(titulo, estilo = Letra.fuerte, lineas = 1); Texto(nota, estilo = Letra.menor, color = color.suave, lineas = 1) }
    final()
}

@Composable
fun ColumnaDatos(cifra: String, que: String, modifier: Modifier = Modifier, alTocar: (() -> Unit)? = null) = Column(modifier.then(if (alTocar != null) Modifier.pulsable(.95f, alTocar = alTocar) else Modifier), horizontalAlignment = Alignment.CenterHorizontally) { LetraHasta(1.25f) { Contador(cifra, estilo = Letra.titulo); Texto(que, estilo = Letra.nota, color = color.suave, lineas = 1) } }
