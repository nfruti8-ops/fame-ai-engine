package mx.fame.app.pantallas

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Fallo
import mx.fame.app.nucleo.LlaveApi
import mx.fame.app.nucleo.Llaves
import mx.fame.app.nucleo.MisLlaves

/** El código es una contraseña: Android no lo enseña en la vista previa del portapapeles. */
private fun copiarSecreto(ctx: Context, t: String) = ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("FAME", t).apply { description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) } })
private fun compartir(ctx: Context, t: String, titulo: String) = ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), titulo))
private fun titulo(c: String) = Llaves.COMANDOS[c]?.first ?: c.replaceFirstChar { it.uppercase() }

/** Llaves para conectar la IA a otras apps: crear, ver cuánto se usan y borrar. */
@Composable
fun LlavesDeApi() {
    val f = LocalFame.current; val capas = LocalCapas.current; val ctx = LocalContext.current; val s = rememberCoroutineScope(); val ahora = ahoraVivo()
    var mias by remember { mutableStateOf<MisLlaves?>(null) }; var fallo by remember { mutableStateOf<String?>(null) }; var otra by remember { mutableIntStateOf(0) }
    LaunchedEffect(otra) { try { mias = f.llaves.ver(); fallo = null } catch (e: CancellationException) { throw e } catch (e: Exception) { fallo = (e as? Fallo)?.message ?: "No se pudieron cargar." } }
    Hoja("Llaves para otras apps", "Usa tu IA fuera de FAME") {
        Texto("Crea una llave por cada app que quieras conectar. La otra app no ve tus chats, tus recuerdos ni tus fotos, y no puede abrir el modo íntimo. Si estás platicando o en una llamada, espera su turno.", Modifier.padding(horizontal = 6.dp), Letra.cuerpo, color.suave)
        val m = mias
        if (m == null) { if (fallo != null) Vacio(Ico.CANDADO, "No se pudo", fallo!!, boton = "Reintentar") { fallo = null; otra++ } else repeat(2) { Silueta(Modifier.fillMaxWidth().height(76.dp), RoundedCornerShape(Radio.grande)) }; return@Hoja }
        val otras = m.llaves.filter { Llaves.LAPTOP !in it.puede }; if (otras.isNotEmpty()) Grupo("Tus llaves") { otras.forEach { k -> Renglon(k.nombre, nota = "${k.hoy} de ${k.tope} hoy · " + if (k.ultima > 0) hace(k.ultima, ahora).let { if (it.first().isDigit()) "último uso hace $it" else "último uso $it" } else "sin usar", icono = Ico.CANDADO, alTocar = { capas.verLlave(k) { s.launch { try { f.llaves.borrar(k.id); capas.avisar(Ico.PALOMA, "Llave borrada") } catch (e: Fallo) { capas.avisar(Ico.CERRAR, e.message ?: "No se pudo") }; otra++ } } }) } }
        Boton("Crear una llave", Modifier.fillMaxWidth(), icono = Ico.MAS) { capas.hoja("Crear una llave", alta = true) { c -> CrearLlave(m, { n, p, t -> f.llaves.crear(n, p, t) }) { codigo -> c.cerrar(); otra++; capas.entregarLlave(codigo, ctx) } } }
        Grupo("Para conectarla") {
            Renglon("Compartir instrucciones", nota = "Dáselas a quien haga la otra app, o a un asistente. No llevan tu llave.", icono = Ico.COMPARTIR, alTocar = { compartir(ctx, Llaves.INSTRUCCIONES, "Instrucciones") })
            Renglon("Copiar instrucciones", icono = Ico.COPIAR, alTocar = { copiar(ctx, Llaves.INSTRUCCIONES); capas.avisar(Ico.COPIAR, "Instrucciones copiadas") })
        }
    }
}

private fun Capas.confirmarLaptop(nombre: String, si: () -> Unit) = dialogo("Conectar laptop") { c ->
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Texto("¿Conectar «$nombre»?", estilo = Letra.titulo)
        Texto("Podrá usar el agente, la voz y la vista de fotos de tu servidor. No ve tus chats con Lía ni tus recuerdos. Acepta solo si tú pediste ese código en tu computadora.", color = color.suave)
        Boton("Conectar", Modifier.fillMaxWidth()) { c.cerrar(); si() }
        Boton("Cancelar", Modifier.fillMaxWidth(), Tono.SUAVE) { c.cerrar() }
    }
}

/** Conectar la laptop: ella enseña un código y aquí se escribe. Así no hay que copiar ninguna llave. */
@Composable
fun MiLaptop() {
    val f = LocalFame.current; val capas = LocalCapas.current; val ctx = LocalContext.current; val s = rememberCoroutineScope(); val ahora = ahoraVivo(); val codigo = rememberTextFieldState()
    var mias by remember { mutableStateOf<List<LlaveApi>?>(null) }; var fallo by remember { mutableStateOf<String?>(null) }; var error by remember { mutableStateOf<String?>(null) }; var otra by remember { mutableIntStateOf(0) }; var ocupado by remember { mutableStateOf(false) }
    LaunchedEffect(otra) { try { mias = f.llaves.ver().llaves.filter { Llaves.LAPTOP in it.puede }; fallo = null } catch (e: CancellationException) { throw e } catch (e: Exception) { fallo = (e as? Fallo)?.message ?: "No se pudo cargar." } }
    fun conectar() {
        val c = codigo.text.filter { it.isLetterOrDigit() }.toString().uppercase(); if (ocupado || c.length != Llaves.LARGO_LAPTOP) return; ocupado = true; error = null
        s.launch {
            try { val nombre = f.llaves.mirar(c); capas.confirmarLaptop(nombre) {
                s.launch { try { f.llaves.aceptar(c); codigo.edit { replace(0, length, "") }; otra++; capas.avisar(Ico.PALOMA, "Listo, tu laptop ya puede entrar") } catch (e: Fallo) { error = e.message } }
            } } catch (e: Fallo) { error = e.message } finally { ocupado = false }
        }
    }
    Hoja("Mi laptop", "Usa el agente en tu computadora") {
        Texto("Abre ORIGEN en tu laptop. Te va a enseñar un código de 8 letras y números: escríbelo aquí.", Modifier.padding(horizontal = 6.dp), Letra.cuerpo, color.suave)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Campo(codigo, "Código de la laptop", icono = Ico.LAPTOP, maximo = 12, teclas = KeyboardOptions(KeyboardCapitalization.Characters, false, KeyboardType.Ascii, ImeAction.Done), alEnviar = { conectar() })
            error?.let { Texto(it, Modifier.padding(horizontal = 6.dp), color = Senal.rojo) }
            Boton("Conectar", Modifier.fillMaxWidth(), activo = codigo.text.count { it.isLetterOrDigit() } == Llaves.LARGO_LAPTOP, ocupado = ocupado) { conectar() }
        }
        val m = mias
        Grupo { Renglon("Conectarla con un código largo", nota = "Si tu servidor no es el de fábrica o el código corto no sirve", icono = Ico.COPIAR, alTocar = { if (!ocupado) { ocupado = true; error = null; s.launch { try { capas.entregarLlave(f.llaves.crear("Mi laptop", listOf(Llaves.LAPTOP), 50), ctx); otra++ } catch (e: Fallo) { error = e.message } finally { ocupado = false } } } }) }
        if (m == null) { if (fallo != null) Vacio(Ico.CANDADO, "No se pudo", fallo!!, boton = "Reintentar") { fallo = null; otra++ } }
        else if (m.isNotEmpty()) Grupo("Computadoras conectadas") { m.forEach { k -> Renglon(k.nombre, nota = "Conectada " + hace(k.creada, ahora).let { if (it.first().isDigit()) "hace $it" else it }, icono = Ico.LAPTOP, alTocar = { capas.verLlave(k) { s.launch { try { f.llaves.borrar(k.id); otra++; capas.avisar(Ico.BASURA, "Esa computadora ya no entra") } catch (e: Fallo) { capas.avisar(Ico.AYUDA, e.message ?: "No se pudo") } } } }) } }
    }
}

private fun Capas.verLlave(k: LlaveApi, alBorrar: () -> Unit) = hoja(k.nombre) { c ->
    CuerpoHoja(k.nombre, "${k.usos} usos en total, hasta ${k.tope} al día") { Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Texto("Puede: " + k.puede.joinToString(", ") { titulo(it).lowercase() } + ".", color = color.suave)
        Texto(if (Llaves.LAPTOP in k.puede) "Si la borras, esa computadora deja de entrar al momento. Lo que tenga guardado se queda en ella." else "Si la borras, la app que la usa deja de funcionar al momento.", estilo = Letra.menor, color = color.suave)
        BotonSostener("Sostén para borrar", Modifier.fillMaxWidth()) { c.cerrar(); alBorrar() }
    } }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.CrearLlave(m: MisLlaves, crear: suspend (String, List<String>, Int) -> String, alCrear: (String) -> Unit) = CuerpoHoja("Crear una llave", "Elige solo lo que esa app necesita") { Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
    val nombre = rememberTextFieldState(); val s = rememberCoroutineScope(); var puede by remember { mutableStateOf(m.comandos.filter { it !in m.faltan }.toSet()) }; var tope by remember { mutableIntStateOf(m.topes.getOrElse(1) { m.topes.first() }) }
    var ocupado by remember { mutableStateOf(false) }; var error by remember { mutableStateOf<String?>(null) }
    Campo(nombre, "¿Para qué app es?", maximo = 40)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Texto("Límite al día", estilo = Letra.menorFuerte, color = color.suave); Segmentos(m.topes.map { it to "$it" }, tope) { tope = it } }
    Grupo("Qué puede hacer") { m.comandos.forEach { k -> RenglonInterruptor(titulo(k), k in puede, if (k in m.faltan) "Falta instalar el motor" else Llaves.COMANDOS[k]?.second) { si -> puede = if (si) puede + k else puede - k } } }
    error?.let { Texto(it, color = Senal.rojo) }
    val n = nombre.text.toString().trim()
    Boton("Crear", Modifier.fillMaxWidth(), activo = n.isNotEmpty() && puede.isNotEmpty(), ocupado = ocupado) { if (!ocupado) { ocupado = true; error = null; s.launch { try { alCrear(crear(n, m.comandos.filter { it in puede }, tope)) } catch (e: Fallo) { error = e.message } finally { ocupado = false } } } }
} }

/** El código completo se ve solo aquí. */
fun Capas.entregarLlave(codigo: String, ctx: Context) = dialogo("Tu código de conexión", fija = true) { c ->
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Texto("Tu código de conexión", estilo = Letra.titulo)
        Texto("Cópialo ahora: no se vuelve a mostrar. Es una contraseña, así que no lo mandes por chat ni lo pongas en una página. Quien lo tenga puede usar tu IA.", color = color.suave)
        Texto(codigo, Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.medio)).background(color.hundida).padding(14.dp), Letra.nota, color.suave, 3)
        Boton("Copiar código", Modifier.fillMaxWidth(), icono = Ico.COPIAR) { copiarSecreto(ctx, codigo); avisar(Ico.COPIAR, "Código copiado") }
        Boton("Ya lo guardé", Modifier.fillMaxWidth(), Tono.SUAVE) { c.cerrar() }
    }
}
