package mx.fame.app.pantallas

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mx.fame.app.diseno.*
import mx.fame.app.lia.*
import mx.fame.app.nucleo.Fame
import mx.fame.app.nucleo.Iniciativa
import mx.fame.app.nucleo.LIA
import mx.fame.app.nucleo.Recuerdo
import mx.fame.app.nucleo.Servidor
import mx.fame.app.nucleo.Trato

@Composable
fun Lia(cual: String) = when (cual) { "trato" -> PantallaTrato(); "modo" -> PantallaModo(); "animo" -> PantallaAnimo(); "iniciativa" -> PantallaIniciativa(); "voz" -> PantallaVoz(); "tareas" -> PantallaTareas(); "informes" -> PantallaInformes(); else -> Nucleo() }

@Composable private fun quien() = LocalFame.current.personajes.first { it.pareja }
/** Lo que el servidor dice de su voz en este momento; no se da por lista sin preguntarle. */
fun deVoz(e: Servidor.Estado?) = when { e == null -> "El servidor no contestó"; e.voz == true -> "Lista"; e.voz == false -> "Todavía no contesta. Después de reiniciar tarda unos minutos"; Servidor.alDia(e.version) -> "Despertando. Después de reiniciar tarda unos minutos"; else -> "Este servidor todavía no lo dice: reinícialo en Oracle" }
private suspend fun estadoDeVoz(f: Fame) = deVoz(f.estadoDelServidor())
@Composable private fun Caja(contenido: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().background(color.superficie).padding(18.dp, 14.dp), Arrangement.spacedBy(10.dp), content = contenido)
@Composable private fun Nota(t: String) = Texto(t, Modifier.padding(horizontal = 6.dp), Letra.menor, color.suave)

/** Qué hay, cómo está ahora mismo y qué falta. Nada aparece como listo si no se comprobó al abrir. */
@Composable
private fun Nucleo() {
    val f = LocalFame.current; val nav = LocalNav.current; val ctx = LocalContext.current; val p = quien(); val v = f.vida; val t = ahoraVivo(); val c = f.chat(p.slug); val k = v.ajustes.trato; val i = v.ajustes.iniciativa
    val vivo by produceState<Boolean?>(null, f.ajeno) { value = f.servidorVivo() }; val capas = LocalCapas.current
    val voz by produceState("Comprobando") { value = estadoDeVoz(f) + if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) "" else ". Te pedirá el micrófono al hablar" }
    fun ir(s: String): () -> Unit = { nav.ir(Ruta.DeLia(s)) }
    Hoja("LÍA CORE", "El estado de cada parte, en este momento") {
        Grupo("Cómo es contigo") {
            Renglon("Conversación", nota = when { f.ajeno -> "Tu servidor no reconoce esta app. Toca para entrar con tu clave"; vivo == null -> "Comprobando"; vivo == true -> "Encendida, solo para este teléfono"; else -> "El servidor está descansando" }, icono = Ico.CHAT, alTocar = { if (f.ajeno) capas.pedirEntrada() else nav.ir(Ruta.Charla(p.slug)) })
            Renglon("Modo", nota = ModoLia.de(k.modo).let { "${it.titulo}. ${it.nota}" }, icono = Ico.CHISPA, alTocar = ir("modo"))
            Renglon("Cómo te trata", nota = (if (k.complaciente) "Complaciente" else "Celos, coqueteo, límites") + if (v.clave.isNotEmpty()) " · modo íntimo activado" else "", icono = Ico.CORAZON, alTocar = ir("trato"))
            Renglon("Ánimo", nota = if (!k.animoActivo) "Apagado" else Emociones.enPalabras(Emociones.estado(c.animo ?: Animo(), k.celos, t)), icono = Ico.CARA, alTocar = ir("animo"))
            Renglon("Memoria", nota = if (c.recuerdos.size == 1) "1 recuerdo" else "${c.recuerdos.size} recuerdos", icono = Ico.CHISPA, alTocar = { nav.ir(Ruta.Recuerdos(p.slug)) })
            Renglon("Escribe primero", nota = when { !v.ajustes.escribePrimero -> "Apagado"; t < i.pausa -> "En pausa hasta ${horaODia(i.pausa, t).lowercase()}"; else -> "Hasta ${i.alDia} al día, de ${i.desde}:00 a ${i.hasta}:00" }, icono = Ico.CAMPANA, alTocar = ir("iniciativa"))
            Renglon("Voz", nota = voz, icono = Ico.MICROFONO, alTocar = ir("voz"))
        }
        Grupo("Lo que hace por ti") {
            Renglon("Tareas", nota = (v.recordatorios.size + v.citas.size + f.programadas(p.slug).size).let { if (it == 1) "1 pendiente" else "$it pendientes" }, icono = Ico.RELOJ, alTocar = ir("tareas"))
            Renglon("Investigaciones", nota = if (v.informes.isEmpty()) "Ninguna todavía" else if (v.informes.size == 1) "1 guardada" else "${v.informes.size} guardadas", icono = Ico.BUSCAR, alTocar = ir("informes"))
        }
        Grupo("Todavía no") {
            Renglon("Ver tus fotos", nota = "Sabe que mandaste una, pero no la ve", icono = Ico.FOTO); Renglon("Leer archivos", nota = "Solo texto y enlaces públicos", icono = Ico.ARCHIVAR)
            Renglon("Cuentas y copia en la nube", nota = "Todo vive en este teléfono", icono = Ico.PERFIL); Renglon("Actuar en otras apps", nota = "No manda mensajes a nadie más, no paga y no toca tus cuentas", icono = Ico.CANDADO)
        }
        Nota("${p.name} es un personaje de inteligencia artificial. Sus emociones son números del programa que cambian con lo que platican.")
    }
}

@Composable
private fun PantallaTrato() {
    val f = LocalFame.current; val capas = LocalCapas.current; val p = quien(); val k = f.vida.ajustes.trato; fun pon(g: (Trato) -> Trato) = f.ajustar { it.copy(trato = g(it.trato)) }
    @Composable fun Nivel(t: String, v: Int, op: List<Pair<Int, String>>, alElegir: (Int) -> Unit) = Caja { Texto(t, estilo = Letra.fuerte); LetraHasta(1.05f) { Segmentos(op, v, alElegir = alElegir) } }
    @Composable fun Nivel2(t: String, v: String, op: List<Pair<String, String>>, alElegir: (String) -> Unit) = Caja { Texto(t, estilo = Letra.fuerte); LetraHasta(1.05f) { Segmentos(op, v, alElegir = alElegir) } }
    val tres = listOf(0 to "Poco", 1 to "Normal", 2 to "Mucho")
    Hoja("Cómo te trata", "Se nota desde el siguiente mensaje") {
        Grupo { RenglonInterruptor("Complaciente", k.complaciente, "Hace lo que le pides, sin decirte que no ni poner pretextos", Ico.CORAZON) { v -> pon { it.copy(complaciente = v) } } }
        Nota("Sigue siendo celosa si así la tienes, pero no te pone peros. No cambia los límites de FAME, y si algo no se puede hacer por aquí te lo dice en vez de fingir.")
        Grupo("Su forma de ser") {
            Nivel("Celos", k.celos, listOf(0 to "Nada", 1 to "Poquitos", 2 to "Normal", 3 to "Muchos")) { v -> pon { it.copy(celos = v) } }
            Nivel("Coqueteo", k.coqueteo, tres) { v -> pon { it.copy(coqueteo = v) } }
            Nivel("Romance", k.romance, tres) { v -> pon { it.copy(romance = v) } }
            Nivel("Groserías", k.lenguaje, listOf(0 to "Ninguna", 1 to "Normal", 2 to "Con confianza")) { v -> pon { it.copy(lenguaje = v) } }
            Nivel2("Apodos de cariño", k.apodos, listOf("el" to "De él", "ella" to "De ella", "neutro" to "Neutros", "no" to "Ninguno")) { v -> pon { it.copy(apodos = v) } }
            RenglonInterruptor("Atrevida", k.sensual == 2, "Más insinuaciones y doble sentido", Ico.CHISPA) { v -> pon { it.copy(sensual = if (v) 2 else 1) } }
        }
        Nota("Sus celos son en juego: nunca te controla, amenaza ni te hace sentir culpa.")
        Grupo("Modo íntimo") {
            val si = f.vida.clave.isNotEmpty()
            RenglonInterruptor("Conversación íntima", si, if (si) "Activado. Tócalo para apagarlo" else "Solo mayores de edad y con tu clave", Ico.CANDADO) { v -> if (v) capas.pedirClave() else { f.apagarIntimo(); capas.avisar(Ico.CANDADO, "Modo íntimo apagado") } }
        }
        Nota("En los chats con cada personaje, a su manera, solo con palabras y sin describir nada gráfico. Si dices que no quieres seguir, para en ese momento. Se apaga si alguien dice ser menor de edad, y nunca acepta menores ni nada a la fuerza. Mientras está activado, la pantalla bloqueada no muestra lo que te escribe.")
        Grupo("Temas que no quieres tocar") {
            k.evitar.forEach { x -> Renglon(x, icono = Ico.CAMPANA_NO) { BotonRedondo(Ico.CERRAR, "Quitar $x", tam = 36.dp, fondo = color.hundida) { pon { it.copy(evitar = it.evitar - x) } } } }
            if (k.evitar.size < 8) { val e = rememberTextFieldState(); fun sumar() { val x = e.text.trim().toString(); if (x.isNotEmpty() && x !in k.evitar) pon { it.copy(evitar = it.evitar + x) }; e.edit { replace(0, length, "") } }
                Caja { Campo(e, "Por ejemplo: mi ex", maximo = 40, fondo = color.hundida, alEnviar = { sumar() }) { if (e.text.isNotBlank()) Icono(Ico.MAS, Modifier.pulsable(que = "Agregar tema", alTocar = ::sumar), 24.dp) } } }
        }
    }
}

/** El servidor es privado: solo atiende a un teléfono. Con la clave, pasa a ser este. */
fun Capas.pedirEntrada(alEntrar: () -> Unit = {}) = hoja("Tu servidor") { c ->
    val f = LocalFame.current; val s = rememberCoroutineScope(); val clave = rememberTextFieldState(); var ocupado by remember { mutableStateOf(false) }; var falla by remember { mutableStateOf<String?>(null) }
    CuerpoHoja("Tu servidor", "Es privado y no reconoce esta app: pasa al reinstalarla o cambiar de teléfono. Escribe tu clave una sola vez. Si la usabas en otro teléfono, allá dejará de entrar.") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Campo(clave, "Tu clave", icono = Ico.CANDADO, maximo = 60, fondo = color.hundida, teclas = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false))
            falla?.let { Texto(it, Modifier.padding(horizontal = 6.dp), Letra.menor, Senal.rojo) }
            Boton(if (ocupado) "Comprobando" else "Entrar", Modifier.fillMaxWidth(), activo = clave.text.isNotBlank() && !ocupado, ocupado = ocupado) {
                ocupado = true; falla = null
                s.launch { falla = f.entrarAlServidor(clave.text.toString()); ocupado = false; if (falla == null) { c.cerrar(); alEntrar(); avisar(Ico.PALOMA, "Listo, el servidor es solo de este teléfono") } }
            }
        }
    }
}

/** La clave viaja cifrada y la revisa el servidor; la app no sabe cuál es la buena. */
fun Capas.pedirClave() = hoja("Modo íntimo") { c ->
    val f = LocalFame.current; val s = rememberCoroutineScope(); val clave = rememberTextFieldState(); var mayor by remember { mutableStateOf(false) }; var ocupado by remember { mutableStateOf(false) }; var falla by remember { mutableStateOf<String?>(null) }
    CuerpoHoja("Modo íntimo", "Conversaciones íntimas, solo entre personas adultas.") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Campo(clave, "Tu clave", icono = Ico.CANDADO, maximo = 60, fondo = color.hundida, teclas = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false))
            Grupo { RenglonInterruptor("Tengo 18 años o más", mayor) { mayor = it } }
            falla?.let { Texto(it, Modifier.padding(horizontal = 6.dp), Letra.menor, Senal.rojo) }
            Boton(if (ocupado) "Comprobando" else "Activar", Modifier.fillMaxWidth(), activo = mayor && clave.text.isNotBlank() && !ocupado, ocupado = ocupado) {
                ocupado = true; falla = null
                s.launch { falla = f.activarIntimo(clave.text.toString()); ocupado = false; if (falla == null) { c.cerrar(); avisar(Ico.PALOMA, "Modo íntimo activado") } }
            }
        }
    }
}

/** Un modo a la vez. Lo mismo se logra escribiéndole «ponte coqueta» o «modo seria». */
@Composable
private fun PantallaModo() {
    val f = LocalFame.current; val p = quien(); val k = f.vida.ajustes.trato; val va = ModoLia.de(k.modo)
    Hoja("Modo", "Cómo quieres que ande ${p.name}") {
        Grupo { ModoLia.entries.forEach { m -> Renglon(m.titulo, Modifier.semantics { selected = m == va }, nota = m.nota, alTocar = { f.ajustar { it.copy(trato = it.trato.copy(modo = m.clave)) } }) { if (m == va) Icono(Ico.PALOMA, tam = 20.dp) } } }
        Nota("También se lo puedes escribir o decir en la llamada: «ponte celosa», «modo romántico» o «quita el modo». Si algo te duele o hay una emergencia, el modo se hace a un lado. Lo que tengas apagado en «Cómo te trata» sigue apagado.")
    }
}

@Composable
private fun PantallaAnimo() {
    val f = LocalFame.current; val p = quien(); val t = ahoraVivo(); val k = f.vida.ajustes.trato; val x = f.chat(p.slug).animo ?: Animo()
    Hoja("Ánimo", "Cambia de a poquito con lo que platican") {
        Grupo { RenglonInterruptor("Que se le note el ánimo", k.animoActivo, "Si lo apagas, siempre está en su estado normal", Ico.CARA) { v -> f.ajustar { it.copy(trato = it.trato.copy(animoActivo = v)) } } }
        if (k.animoActivo) Grupo { Renglon(Emociones.enPalabras(Emociones.estado(x, k.celos, t)), nota = if (k.modo != ModoLia.LIBRE.clave) "Pero manda el modo ${ModoLia.de(k.modo).titulo.lowercase()}" else "Dura un rato, baja poco a poco y se compone platicando", icono = Ico.PULSO) }
        Grupo("Cómo anda ahora") { Rasgo.entries.forEach { r -> Renglon(r.titulo) { Texto(Emociones.palabra(x, r, k.celos, t).replaceFirstChar { it.uppercase() }, estilo = Letra.menor, color = color.suave) } } }
        if (x.sucesos.isNotEmpty()) Grupo("Qué lo movió") { x.sucesos.asReversed().take(20).forEach { s -> Renglon(s.que) { Texto(horaODia(s.a, t), estilo = Letra.cifras(Letra.nota), color = color.tenue) } } }
        if (x.sucesos.isNotEmpty()) Boton("Volver a su estado normal", Modifier.fillMaxWidth(), Tono.SUAVE, Ico.GIRAR) { f.cambiarChat(p.slug) { it.copy(animo = null) } }
        Nota("No son medidas de nada real: es la forma en que el programa decide el tono de sus respuestas. Con las horas vuelve sola a la normalidad.")
    }
}

@Composable
private fun PantallaIniciativa() {
    val f = LocalFame.current; val p = quien(); val a = f.vida.ajustes; val i = a.iniciativa; val t = ahoraVivo(); fun pon(g: (Iniciativa) -> Iniciativa) = f.ajustar { it.copy(iniciativa = g(it.iniciativa)) }
    @Composable fun Hora(t: String, v: Int, alCambiar: (Int) -> Unit) = Renglon(t) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { BotonRedondo(Ico.ATRAS, "$t: una hora antes", tam = 38.dp, fondo = color.hundida) { alCambiar((v + 23) % 24) }; Texto("$v:00", Modifier.widthIn(min = 52.dp), Letra.cifras(Letra.fuerte), centro = true); BotonRedondo(Ico.ADELANTE, "$t: una hora después", tam = 38.dp, fondo = color.hundida) { alCambiar((v + 1) % 24) } } }
    Hoja("Escribe primero") {
        Grupo { RenglonInterruptor("Que ${p.name} te escriba primero", a.escribePrimero, "Cuando llevan rato sin hablar", Ico.CHAT) { v -> f.ajustar { it.copy(escribePrimero = v) } } }
        if (a.escribePrimero) {
            Grupo("De qué te escribe") { for ((k, n) in listOf("dia" to "Lo que está haciendo", "platica" to "Algo que platicaron", "planes" to "Tus planes, para saber cómo te fue", "manana" to "Lo que hará mañana o qué se va a poner", "curiosidad" to "Algo que le da curiosidad de ti", "chisme" to "Un chisme de sus amigas", "recuerdo" to "Algo que le contaste hace días", "propuesta" to "Algo que pueden hacer juntos", "carino" to "Solo por cariño")) RenglonInterruptor(n, k in i.motivos) { v -> pon { it.copy(motivos = if (v) it.motivos + k else it.motivos - k) } } }
            Grupo("Cuándo") { Hora("Desde", i.desde) { h -> pon { it.copy(desde = h) } }; Hora("Hasta", i.hasta) { h -> pon { it.copy(hasta = h) } }; Caja { Texto("Máximo al día", estilo = Letra.fuerte); Segmentos(listOf(2 to "2", 4 to "4", 6 to "6", 8 to "8"), i.alDia) { v -> pon { it.copy(alDia = v) } } } }
            if (t < i.pausa) Boton("Quitar la pausa (hasta ${horaODia(i.pausa, t).lowercase()})", Modifier.fillMaxWidth(), Tono.SUAVE) { pon { it.copy(pausa = 0) } } else Boton("Pausar 24 horas", Modifier.fillMaxWidth(), Tono.SUAVE, Ico.RELOJ) { pon { it.copy(pausa = System.currentTimeMillis() + 86_400_000) } }
            Nota("Después de dos mensajes sin respuesta deja de insistir y espera a que escribas. Lo escribe el modelo en el momento: si el servidor está apagado, no llega nada. A veces lo cuenta en un audio, y también puede llamarte de la nada; las llamadas se apagan en Voz.")
        }
    }
}

@Composable
private fun PantallaVoz() {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val p = quien(); val a = f.vida.ajustes.voz; val s = rememberCoroutineScope(); val ctx = LocalContext.current
    val falta by produceState<String?>(null) { value = f.oido.let { if (it == null) "La voz no está disponible aquí." else it.falta() } }; val estado by produceState("Comprobando") { value = estadoDeVoz(f) }
    DisposableEffect(Unit) { onDispose { f.callarLectura() } }
    Hoja("Voz", "Siempre la de Lía, hecha en tu servidor") {
        Grupo("Voz para llamadas y audios") {
            Caja {
                Segmentos(listOf(1 to "Lia voz 1", 2 to "Lia voz 2"), a.vozLia) { v ->
                    f.ajustar { it.copy(voz = it.voz.copy(vozLia = v)) }
                }
            }
            Renglon("Cómo está ahora", nota = estado, icono = Ico.PULSO)
            Renglon("Oír una muestra", nota = "Voz 1 natural · Voz 2 más animada", icono = Ico.PLAY, alTocar = { capas.leer(f, "Hola, soy ${p.name}. ¿Así te gusta mi voz?") })
            Renglon("Llamar a Lía", nota = "A manos libres", icono = Ico.TELEFONO, alTocar = { nav.ir(Ruta.Llamada(LIA)) })
            RenglonInterruptor("Notas de voz espontáneas", a.notas, "${p.name} puede enviarte audios") { v -> f.ajustar { it.copy(voz = it.voz.copy(notas = v)) } }
            RenglonInterruptor("Ambiente suave", a.ambiente, "Movimiento del teléfono o calle en nuevos audios y llamadas") { v -> f.ajustar { it.copy(voz = it.voz.copy(ambiente = v)) } }
            RenglonInterruptor("Que me llame por su cuenta", a.entrantes, "De 10 de la mañana a 10 de la noche, hasta dos veces al día. Siempre puedes escribir «márcame» o «márcame a las 10»") { v -> f.ajustar { it.copy(voz = it.voz.copy(entrantes = v)) } }
            RenglonInterruptor("Reaccionar mientras piensa", a.reacciona, "Un «a ver…» con su misma voz si la respuesta tarda") { v -> f.ajustar { it.copy(voz = it.voz.copy(reacciona = v)) } }
            f.tiempos?.let { t -> val seg = { v: Long -> String.format(java.util.Locale.US, "%.1f s", v / 1000f) }; Renglon("Tu última llamada", nota = "Empezó a contestar en ${seg(t.total)} · pensarlo ${seg(t.pensar)}, voz ${seg(t.voz)}", icono = Ico.RELOJ) }
            for (chat in f.chats.values.filter { it.llamada.isNotEmpty() }) Renglon("Borrar memoria de llamadas de ${f.nombre(chat.id)}", alTocar = {
                capas.confirmarBorrado("¿Borrar memoria de llamadas?", "Se olvidan los turnos de voz. Tu chat se conserva.", "Borrar") { f.olvidarLlamada(chat.id) }
            })
        }
        Nota("Se guardan hasta 300 intervenciones en este teléfono, separadas del chat. Si una frase no sale se vuelve a pedir: nunca se usa la voz del teléfono.")
        falta?.let { Nota(it) }
        Grupo { RenglonInterruptor("Leer lo que me escribe", a.leerSolo, "En voz alta, con el chat abierto", Ico.SONIDO) { v -> f.ajustar { it.copy(voz = it.voz.copy(leerSolo = v)) } } }
        Grupo("Velocidad") { Caja { Segmentos(listOf(.8f to "Lenta", 1f to "Normal", 1.2f to "Rápida"), a.velocidad) { v -> f.ajustar { it.copy(voz = it.voz.copy(velocidad = v)) } } } }
    }
}

@Composable
private fun PantallaTareas() {
    val f = LocalFame.current; val capas = LocalCapas.current; val nav = LocalNav.current; val p = quien(); val v = f.vida; val t = ahoraVivo(); val prog = f.programadas(p.slug)
    Hoja("Tareas", "Te propone y tú confirmas") {
        Grupo("Pídeselo en el chat") { for ((h, e) in listOf(Herramienta.RECORDATORIO to "recuérdame mañana a las 5 llamar a mi mamá", Herramienta.INVESTIGAR to "investiga qué celular dura más con pila", Herramienta.PUBLICAR to "programa una publicación hoy a las 8 de la noche que diga: ya es viernes", Herramienta.RECORDAR to "acuérdate de que no me gusta el picante", Herramienta.OLVIDAR to "olvida lo del picante")) {
            val m = f.permiso(h); Renglon(h.titulo, nota = "«$e»", alTocar = { capas.menu(h.titulo) { c -> OpcionMenu(Ico.AYUDA, "Preguntar antes", h.hace, 0) { c.cerrar(); f.permitir(h, Permiso.PREGUNTAR) }; if (!h.delicada) OpcionMenu(Ico.PALOMA, "Hacerlo sin preguntar", turno = 1) { c.cerrar(); f.permitir(h, Permiso.SOLO) }; OpcionMenu(Ico.CERRAR, "No usar", turno = 2, peligro = true) { c.cerrar(); f.permitir(h, Permiso.NUNCA) } } }) { Texto(when (m) { Permiso.PREGUNTAR -> "Pregunta"; Permiso.SOLO -> "Sola"; Permiso.NUNCA -> "Apagada" }, estilo = Letra.menor, color = color.suave) }
        } }
        Grupo("Llamadas") { Renglon("Que te marque a cierta hora", nota = "«márcame a las 10:30 de la noche», «mañana a las 8». Para quitarla: «ya no me marques»", icono = Ico.TELEFONO) }
        if (v.recordatorios.isNotEmpty() || v.citas.isNotEmpty() || prog.isNotEmpty()) Grupo("Pendientes") {
            v.citas.sortedBy { it.a }.forEach { r -> Renglon("Llamada de ${f.nombre(r.de)}", nota = cuando(r.a, t).replaceFirstChar { it.uppercase() }, icono = Ico.TELEFONO) { BotonRedondo(Ico.CERRAR, "Quitar llamada", tam = 36.dp, fondo = color.hundida) { f.quitarCita(r.id) } } }
            v.recordatorios.sortedBy { it.a }.forEach { r -> Renglon(r.texto, nota = cuando(r.a, t).replaceFirstChar { it.uppercase() }, icono = Ico.RELOJ) { BotonRedondo(Ico.CERRAR, "Quitar recordatorio", tam = 36.dp, fondo = color.hundida) { f.quitarRecordatorio(r.id) } } }
            prog.forEach { r -> Renglon(r.texto.ifEmpty { "Foto o video" }, nota = "Publicación: ${cuando(r.a, t)}", icono = Ico.ENVIAR, alTocar = { nav.ir(Ruta.DePersonaje(p.slug)) }) }
        }
        if (v.bitacora.isNotEmpty()) Grupo("Lo que ha hecho") { v.bitacora.take(30).forEach { h -> Renglon(h.resultado, nota = "${Herramienta.entries.find { it.clave == h.herramienta }?.titulo ?: h.herramienta} · ${horaODia(h.a, t)}", icono = if (h.bien) Ico.PALOMA else Ico.CERRAR) } }
        Nota("Entiende estas formas de pedirlo y algunas parecidas. Los recordatorios y las llamadas suenan a su hora con el teléfono prendido. Si a FAME le limitas la batería, Android puede retrasarlos.")
    }
}

@Composable
private fun PantallaInformes() {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val p = quien(); val t = ahoraVivo(); val l = f.vida.informes
    Hoja("Investigaciones") {
        Boton("Investigar algo", Modifier.fillMaxWidth(), icono = Ico.BUSCAR) { capas.pedirInvestigar(p.slug) }
        if (l.isEmpty()) Vacio(Ico.BUSCAR, "Nada por aquí", "Pregúntale algo y busca en Wikipedia, titulares de noticias o en los enlaces que le des.") else Grupo { l.forEach { x -> Renglon(x.pregunta, nota = "${dia(x.a, t)} · ${if (x.fuentes.size == 1) "1 fuente" else "${x.fuentes.size} fuentes"}", alTocar = { nav.ir(Ruta.DeInforme(x.id)) }) } }
        Nota("Lo que buscas se manda a Wikipedia y Google Noticias, sin tu nombre ni tus chats.")
    }
}

@Composable
fun PantallaInforme(id: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val ctx = LocalContext.current; val x = f.vida.informes.find { it.id == id } ?: return
    fun abrir(u: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }.onFailure { capas.avisar(Ico.GLOBO, "No hay con qué abrir el enlace") } }
    @Composable fun Lista(t: String, l: List<String>) { if (l.isNotEmpty()) Grupo(t) { l.forEach { Caja { Texto(it) } } } }
    Hoja("Informe", "Consultado ${dia(x.a, ahoraVivo()).lowercase()}, ${hora(x.a)}") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Texto(x.pregunta, estilo = Letra.titulo); Texto(x.resumen) }
        Grupo("Hallazgos") { x.hallazgos.forEach { h -> Caja { Texto(h.texto); Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { h.fuentes.forEach { n -> x.fuentes.getOrNull(n - 1)?.let { s -> Texto("$n · ${s.sitio}".take(26), Modifier.pulsable(que = "Abrir la fuente $n") { abrir(s.url) }.clip(CircleShape).background(color.hundida).padding(13.dp, 7.dp), Letra.menorFuerte) } } } } } }
        Lista("Comparación", x.comparaciones); Lista("A favor", x.ventajas); Lista("En contra", x.desventajas); Lista("Qué te conviene", x.recomendaciones); Lista("Lo que no queda claro", x.dudas)
        Grupo("Fuentes") { x.fuentes.forEachIndexed { i, s -> Renglon("${i + 1}. ${s.titulo}", nota = listOf(s.sitio, s.fecha, if (s.soloTitular) "solo el titular" else "").filter { it.isNotEmpty() }.joinToString(" · "), alTocar = { abrir(s.url) }) } }
        Nota((if (x.descartados > 0) (if (x.descartados == 1) "Se quitó 1 dato porque las fuentes no lo respaldaban. " else "Se quitaron ${x.descartados} datos porque las fuentes no los respaldaban. ") else "") + "Lo escribió una inteligencia artificial con extractos de esas páginas. Se puede equivocar: abre las fuentes antes de decidir algo importante.")
        Boton("Eliminar informe", Modifier.fillMaxWidth(), Tono.PELIGRO, Ico.BASURA) { nav.volver(); f.cambiar { v -> v.copy(informes = v.informes.filter { it.id != id }) } }
    }
}

// ---------------------------------------------------------------- dentro del chat

/** Lo que entendió que le pediste, antes de hacerlo. */
@Composable
fun TarjetaDeTarea(id: String) {
    val f = LocalFame.current; val p = f.propuestas[id]; val hace = f.haciendo[id]; val t = ahoraVivo(); var ultima by remember { mutableStateOf(p) }; if (p != null) ultima = p
    AnimatedVisibility(p != null) {
        val x = ultima ?: return@AnimatedVisibility
        Column(Modifier.padding(14.dp, 4.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(color.superficie).padding(16.dp, 13.dp), Arrangement.spacedBy(11.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icono(when (x.que) { Herramienta.RECORDATORIO -> Ico.RELOJ; Herramienta.INVESTIGAR -> Ico.BUSCAR; Herramienta.PUBLICAR -> Ico.ENVIAR; Herramienta.RECORDAR -> Ico.CHISPA; Herramienta.OLVIDAR -> Ico.BASURA }, tam = 22.dp)
                Column(Modifier.weight(1f)) {
                    Texto(when (x.que) { Herramienta.RECORDATORIO -> "¿Creo este recordatorio?"; Herramienta.INVESTIGAR -> "¿Busco esto en internet?"; Herramienta.PUBLICAR -> "¿Programo esta publicación?"; Herramienta.RECORDAR -> "¿Guardo esto?"; Herramienta.OLVIDAR -> "¿Olvido esto?" }, estilo = Letra.nota, color = color.suave)
                    Texto(x.texto, estilo = Letra.fuerte, lineas = 3); if (x.cuando > 0) Texto(cuando(x.cuando, t).replaceFirstChar { it.uppercase() }, estilo = Letra.menor, color = color.suave)
                }
            }
            if (hace != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Puntos(); Texto(hace, estilo = Letra.menor, color = color.suave) }
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Boton("No", Modifier.weight(1f), Tono.SUAVE, alto = 44.dp) { f.descartar(id) }; Boton("Sí", Modifier.weight(1f), alto = 44.dp) { f.confirmar(id) } }
        }
    }
}

fun Capas.pedirInvestigar(id: String) = hoja("Investigar") { c ->
    val f = LocalFame.current; val nav = LocalNav.current; val q = rememberTextFieldState()
    CuerpoHoja("Investigar", "Busca en Wikipedia y titulares de noticias. Si pegas un enlace, lee esa página.") {
        Campo(q, "¿Qué quieres saber?", lineas = 4, maximo = 300, fondo = color.hundida, teclas = KeyboardOptions(KeyboardCapitalization.Sentences))
        Boton("Investigar", Modifier.padding(top = 14.dp).fillMaxWidth(), icono = Ico.BUSCAR, activo = q.text.trim().length > 2 && f.haciendo[id] == null) { c.cerrar(); f.propuestas[id] = Propuesta(Herramienta.INVESTIGAR, q.text.trim().toString()); f.confirmar(id); nav.ir(Ruta.Charla(id)) }
    }
}
fun Capas.pedirRecordatorio(id: String) = hoja("Recordatorio") { c ->
    val f = LocalFame.current; val q = rememberTextFieldState(); val t = ahoraVivo(); val h = remember(q.text.toString(), t / 60_000) { Planeador.detectar("recuérdame ${q.text}", System.currentTimeMillis(), emptyList()) }
    CuerpoHoja("Recordatorio", "Escribe qué y cuándo.") {
        Campo(q, "Mañana a las 5 llamar a mi mamá", lineas = 3, maximo = 200, fondo = color.hundida, teclas = KeyboardOptions(KeyboardCapitalization.Sentences))
        Texto(if (h == null) "Falta qué recordar o cuándo" else "${h.texto} · ${cuando(h.cuando, t)}", Modifier.padding(6.dp, 10.dp), Letra.menor, if (h == null) color.tenue else color.tinta)
        Boton("Crear", Modifier.fillMaxWidth(), activo = h != null) { c.cerrar(); f.propuestas[id] = h!!; f.confirmar(id) }
    }
}

// ---------------------------------------------------------------- memoria

@Composable
fun Recuerdos(slug: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val ahora = ahoraVivo(); val todos = f.chat(slug).recuerdos
    val q = rememberTextFieldState(); var clase by remember { mutableStateOf<Clase?>(null) }; val hay = remember(todos) { Clase.entries.filter { k -> todos.any { Clase.de(it) == k } } }; if (clase != null && clase !in hay) clase = null
    val l = remember(todos, q.text.toString(), clase) { Memoria.buscar(todos.asReversed(), q.text.toString()).filter { clase == null || Clase.de(it) == clase } }
    Column(Modifier.fillMaxSize()) {
        Barra("Lo que ${f.nombre(slug)} recuerda", nota = "Guardado solo en este teléfono", final = { BotonRedondo(Ico.MAS, "Agregar un recuerdo") { capas.editarRecuerdo(slug, null) }; if (todos.isNotEmpty()) BotonRedondo(Ico.BASURA, "Olvidar todo") { capas.confirmarBorrado("¿Que olvide todo?", "${f.nombre(slug)} dejará de saber esto de ti. El chat no se borra.", "Sostén para olvidar") { f.cambiarChat(slug) { it.copy(recuerdos = emptyList()) } } } }) { nav.volver() }
        if (todos.isEmpty()) Vacio(Ico.CHISPA, "Aún no sabe mucho de ti", "Cuéntale algo tuyo y lo recordará en la próxima plática.")
        else {
            Campo(q, "Buscar en sus recuerdos", Modifier.padding(horizontal = 20.dp), Ico.BUSCAR)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(20.dp, 10.dp), Arrangement.spacedBy(8.dp)) { Ficha("Todo", clase == null) { clase = null }; hay.forEach { k -> Ficha(k.titulo, clase == k) { clase = k } } }
        }
        LazyColumn(contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(l, { "${it.at}${it.text}" }) { x ->
                Row(Modifier.animateItem().fillMaxWidth().pulsable(.985f, que = "Corregir este recuerdo") { capas.editarRecuerdo(slug, x) }.clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Texto(if (Clase.de(x) in setOf(Clase.RESUMEN, Clase.NOTA) || x.corregido) x.text else "«${x.text}»"); Texto(listOfNotNull(Clase.de(x).titulo, if (x.para > ahora) "para ${cuando(x.para, ahora)}" else dia(x.at, ahora), if (x.corregido) "corregido" else null).joinToString(" · "), Modifier.padding(top = 2.dp), Letra.nota, color.tenue) }
                    BotonRedondo(Ico.CERRAR, "Olvidar esto", tam = 36.dp, fondo = color.hundida) { f.cambiarChat(slug) { c -> c.copy(recuerdos = c.recuerdos - x) } }
                }
            }
        }
    }
}

private fun Capas.editarRecuerdo(slug: String, x: Recuerdo?) = hoja("Recuerdo") { c ->
    val f = LocalFame.current; val e = rememberTextFieldState(x?.text.orEmpty())
    CuerpoHoja(if (x == null) "Nuevo recuerdo" else "Corregir recuerdo", if (x == null) "Algo que quieres que ${f.nombre(slug)} sepa de ti." else "Desde ahora sabrá solo lo que dejes aquí.") {
        Campo(e, "Escríbelo como se lo contarías", lineas = 5, maximo = 240, fondo = color.hundida, teclas = KeyboardOptions(KeyboardCapitalization.Sentences))
        Boton("Guardar", Modifier.padding(top = 14.dp).fillMaxWidth(), activo = e.text.isNotBlank() && e.text.toString() != x?.text) {
            val bien = if (x == null) f.anotarRecuerdo(slug, e.text.toString()) else f.corregirRecuerdo(slug, x, e.text.toString())
            c.cerrar(); avisar(if (bien) Ico.PALOMA else Ico.CERRAR, if (bien) "Guardado" else "Eso no se puede guardar")
        }
    }
}
