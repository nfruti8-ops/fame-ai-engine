package mx.fame.app.pantallas

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mx.fame.app.BuildConfig
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Calidad
import mx.fame.app.nucleo.Modo
import mx.fame.app.nucleo.Movimiento
import mx.fame.app.nucleo.Servidor
import mx.fame.app.nucleo.Social
import mx.fame.app.nucleo.Tema
import mx.fame.app.nucleo.YO

@Composable
fun Hoja(titulo: String, nota: String? = null, contenido: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) { val nav = LocalNav.current; Column(Modifier.fillMaxSize()) { Barra(titulo, nota = nota) { nav.volver() }; Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 8.dp).navigationBarsPadding().padding(bottom = 28.dp), Arrangement.spacedBy(22.dp), content = contenido) } }

@Composable
fun PantallaAjustes() {
    val f = LocalFame.current; val nav = LocalNav.current; val v = f.vida; val capas = LocalCapas.current; fun ir(s: String): () -> Unit = { nav.ir(Ruta.Seccion(s)) }
    Hoja("Ajustes") {
        Row(Modifier.fillMaxWidth().pulsable(.98f) { nav.ir(Ruta.EditarPerfil) }.clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Avatar(YO, 62.dp); Column(Modifier.weight(1f)) { Texto(v.perfil.nombre, estilo = Letra.subtitulo, lineas = 1); Texto("@${v.perfil.usuario.ifEmpty { sugerirUsuario(v.perfil.nombre) }}", estilo = Letra.menor, color = color.suave) }; Icono(Ico.LAPIZ, tam = 20.dp, tinte = color.suave) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Texto("Modo", Modifier.padding(start = 6.dp), Letra.menorFuerte, color.suave); CualLia()
            Texto(if (v.modo == Modo.PAREJA) "Lía es tu pareja: te escribe, te llama y recuerda lo suyo." else "Lía es tu asistente de trabajo. Mientras tanto no te escribe ni te llama por su cuenta como pareja; lo que le pediste a una hora sí llega.", Modifier.padding(horizontal = 6.dp), Letra.menor, color.suave)
        }
        Column { Texto("Tema", Modifier.padding(start = 6.dp, bottom = 10.dp), Letra.menorFuerte, color.suave); ElegirTema() }
        f.personajes.firstOrNull { it.pareja }?.let { p -> Row(Modifier.fillMaxWidth().pulsable(.98f) { nav.ir(Ruta.DeLia("core")) }.clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Avatar(p.slug, 52.dp); Column(Modifier.weight(1f)) { Texto("LÍA CORE", estilo = Letra.subtitulo); Texto("Cómo te trata, qué recuerda y qué puede hacer", estilo = Letra.menor, color = color.suave) }; Icono(Ico.ADELANTE, tam = 17.dp, tinte = color.tenue) } }
        Grupo("Experiencia") {
            Renglon("Movimiento y efectos", nota = when (v.ajustes.movimiento) { Movimiento.COMPLETO -> "Completo"; Movimiento.SUAVE -> "Suave"; else -> "Reducido" }, icono = Ico.CHISPA, alTocar = ir("movimiento"))
            Renglon("Rendimiento", nota = nombre(v.ajustes.calidad) + if (v.ajustes.calidadAutomatica) " · automático" else "", icono = Ico.PULSO, alTocar = ir("rendimiento"))
            Renglon("Sonidos y vibración", nota = if (v.ajustes.volumen == 0f) "Sin sonido" else "Volumen ${(v.ajustes.volumen * 100).toInt()}%", icono = Ico.SONIDO, alTocar = ir("sonidos"))
            Renglon("Teclado", nota = if (v.ajustes.tecladoFame) "Teclado FAME" else "El de tu teléfono", icono = Ico.TECLADO, alTocar = ir("teclado"))
            Renglon("Accesibilidad", icono = Ico.ACCESO, alTocar = ir("accesibilidad"))
        }
        if (!f.soloLia) Grupo("Red de IA") { Renglon("Panel de control", nota = "Pausar, límites y cómo va el servidor", icono = Ico.GLOBO, alTocar = { nav.ir(Ruta.PanelDeRed) }) }
        if (v.modo == Modo.AGENTE) Grupo("LÍA AGENTE") {
            Renglon("Lo que sabe de tu trabajo", nota = f.agente.cuaderno.saber.size.let { if (it == 0) "Todavía nada" else "$it cosas" }, icono = Ico.CHISPA, alTocar = { nav.ir(Ruta.DeAgente("saber")) })
            Renglon("Cómo quieres que trabaje", nota = f.agente.cuaderno.como.lineSequence().first().ifEmpty { "Con lo de fábrica" }, icono = Ico.LAPIZ, alTocar = { nav.ir(Ruta.DeAgente("como")) })
        }
        Grupo("Servidor y otras apps") { Renglon("Servidor", nota = v.servidor?.url?.substringAfter("://") ?: "El de fábrica", icono = Ico.DISCO, alTocar = ir("servidor")); Renglon("Mi laptop", nota = "Usa el agente en tu computadora", icono = Ico.LAPTOP, alTocar = ir("laptop")); Renglon("Llaves para otras apps", nota = "Conecta tu IA a lo que tú hagas", icono = Ico.CAPAS, alTocar = ir("llaves")) }
        Grupo("Conversaciones") {
            Renglon("Notificaciones", nota = if (v.ajustes.notificaciones) "Activadas" else "Apagadas", icono = Ico.CAMPANA, alTocar = ir("notificaciones"))
            Renglon(if (f.soloLia) "Lía" else "Personajes", nota = "Apariencia y recuerdos", icono = Ico.PERFIL, alTocar = ir("personajes"))
            Renglon("Privacidad y datos", icono = Ico.CANDADO, alTocar = ir("privacidad"))
            Renglon("Almacenamiento", icono = Ico.DISCO, alTocar = ir("almacenamiento"))
        }
        Grupo("Ayuda") { Renglon("Cómo funciona FAME", icono = Ico.AYUDA, alTocar = { capas.comoFunciona() }); Renglon("Líneas de ayuda", nota = "Si tú o alguien la está pasando mal", icono = Ico.CORAZON, alTocar = { capas.ayuda() }); Renglon("Acerca de", nota = "Versión ${BuildConfig.VERSION_NAME}", icono = Ico.CIRCULO, alTocar = ir("acerca")) }
    }
}

fun nombre(c: Calidad) = when (c) { Calidad.ULTRA -> "Ultra"; Calidad.ALTA -> "Alta"; Calidad.EQUILIBRADA -> "Equilibrada"; Calidad.AHORRO -> "Ahorro de energía" }

/** Miniaturas dibujadas con los componentes y colores reales de cada tema. */
@Composable
fun ElegirTema() {
    val f = LocalFame.current; val nav = LocalNav.current; val t = f.vida.ajustes.tema
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(16.dp, 18.dp), Arrangement.spacedBy(12.dp)) {
        for ((k, q) in listOf(Tema.SISTEMA to "Automático", Tema.CLARO to "Claro", Tema.OSCURO to "Oscuro")) {
            var centro by remember { mutableStateOf(Offset.Zero) }
            Column(Modifier.weight(1f).semantics { selected = t == k; contentDescription = "Tema $q" }.onGloballyPositioned { centro = it.boundsInRoot().center }.pulsable(.95f, sonido = Sonido.CAMBIO, haptica = Toque.SELECCION, rol = androidx.compose.ui.semantics.Role.RadioButton) { if (t != k) nav.cambiarTema(k, centro) }, horizontalAlignment = Alignment.CenterHorizontally) {
                val b by androidx.compose.animation.core.animateDpAsState(if (t == k) 3.dp else 0.dp, motor.toque(), label = "")
                Box(Modifier.fillMaxWidth().height(138.dp).then(if (b > .2.dp) Modifier.border(b, color.tinta, RoundedCornerShape(20.dp)) else Modifier).padding(5.dp).clip(RoundedCornerShape(15.dp))) {
                    if (k == Tema.SISTEMA) { Miniatura(Claro); Box(Modifier.fillMaxSize().drawDiagonal()) { Miniatura(Oscuro) } } else Miniatura(if (k == Tema.CLARO) Claro else Oscuro)
                }
                Texto(q, Modifier.padding(top = 8.dp), if (t == k) Letra.menorFuerte else Letra.menor, if (t == k) color.tinta else color.suave, 1)
            }
        }
    }
}
private fun Modifier.drawDiagonal() = this.then(Modifier.clip(androidx.compose.foundation.shape.GenericShape { s, _ -> moveTo(s.width * .62f, 0f); lineTo(s.width, 0f); lineTo(s.width, s.height); lineTo(s.width * .38f, s.height); close() }))
@Composable
private fun Miniatura(c: Colores) = CompositionLocalProvider(LocalColores provides c) {
    Column(Modifier.fillMaxSize().background(c.fondo)) {
        Graffiti(Mezcla.cabecera(c), Modifier.fillMaxWidth().height(34.dp))
        Column(Modifier.fillMaxWidth().padding(8.dp, 2.dp), Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Retrato(it, Modifier.size(15.dp).clip(CircleShape), 60) } }
            Box(Modifier.size(46.dp, 12.dp).background(c.suya, CircleShape)); Box(Modifier.align(Alignment.End).size(38.dp, 12.dp).background(c.mia, CircleShape)); Box(Modifier.size(30.dp, 12.dp).background(c.suya, CircleShape))
        }
        Spacer(Modifier.weight(1f)); Row(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 7.dp).background(c.elevada, CircleShape).border(.6.dp, c.linea, CircleShape).padding(6.dp, 4.dp), Arrangement.spacedBy(5.dp)) { repeat(4) { Box(Modifier.size(6.dp).background(if (it == 0) c.tinta else c.tenue.copy(alpha = .5f), CircleShape)) } }
    }
}

@Composable
fun SeccionAjustes(cual: String) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val a = f.vida.ajustes; val taller = LocalTaller.current; val ctx = LocalContext.current
    when (cual) {
        "llaves" -> LlavesDeApi()
        "laptop" -> MiLaptop()
        "servidor" -> MiServidor()
        "movimiento" -> Hoja("Movimiento y efectos") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Segmentos(listOf(Movimiento.COMPLETO to "Completo", Movimiento.SUAVE to "Suave", Movimiento.REDUCIDO to "Reducido"), a.movimiento) { v -> f.ajustar { it.copy(movimiento = v) } }; Texto(when (a.movimiento) { Movimiento.COMPLETO -> "Resortes, rebotes, transiciones y fondos que respiran."; Movimiento.SUAVE -> "Las mismas transiciones, sin rebote."; else -> "Solo fundidos cortos. Sin desplazamientos ni fondos en movimiento." }, estilo = Letra.menor, color = color.suave); PruebaMovimiento() }
            Grupo("Grano del aerosol") { Column(Modifier.background(color.superficie).padding(18.dp), Arrangement.spacedBy(12.dp)) { Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(16.dp))) { Graffiti(Mezcla.acceso(), Modifier.fillMaxSize()) }; Deslizador(a.grano / 1.6f, "Intensidad del grano") { v -> f.ajustar { it.copy(grano = v * 1.6f) } } } }
        }
        "rendimiento" -> Hoja("Rendimiento") {
            Grupo("Calidad gráfica") { for ((c, n) in listOf(Calidad.ULTRA to "Todo al máximo. Fondos vivos y más partículas.", Calidad.ALTA to "La recomendada para un Galaxy A35.", Calidad.EQUILIBRADA to "Fondos ligeros y menos partículas.", Calidad.AHORRO to "Sin sombras ni fondos en movimiento.")) Renglon(nombre(c), nota = n, alTocar = { taller.sonar(Sonido.CAMBIO); f.ajustar { it.copy(calidad = c) } }) { if (a.calidad == c) Icono(Ico.PALOMA, tam = 22.dp, grosor = 2.4f, que = "Elegida") } }
            Grupo { RenglonInterruptor("Ajustar sola", a.calidadAutomatica, "Baja un nivel si el teléfono pierde cuadros", Ico.PULSO) { v -> f.ajustar { it.copy(calidadAutomatica = v) } }; RenglonInterruptor("Medidor de fluidez", a.medidor, "Muestra cuadros por segundo reales mientras usas FAME", Ico.ONDAS) { v -> f.ajustar { it.copy(medidor = v) } } }
            Texto("En uso ahora: ${nombre(LocalCalidad.current)}. El medidor lee los tiempos que reporta Android por cada cuadro dibujado.", estilo = Letra.menor, color = color.suave)
        }
        "sonidos" -> Hoja("Sonidos y vibración") {
            Grupo("Volumen") { Row(Modifier.background(color.superficie).padding(18.dp, 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Icono(Ico.SONIDO, tam = 22.dp, activo = a.volumen > 0); Deslizador(a.volumen, "Volumen de los sonidos", Modifier.weight(1f), { taller.sonar(Sonido.RECIBIR) }) { v -> f.ajustar { it.copy(volumen = v) } } } }
            Grupo("Qué suena") { for ((k, n) in GruposDeSonido) RenglonInterruptor(n, k in a.sonidos) { v -> f.ajustar { it.copy(sonidos = if (v) it.sonidos + k else it.sonidos - k) }; if (v) taller.sonar(Sonido.entries.first { s -> s.grupo == k }) } }
            Grupo("Vibración") { Row(Modifier.background(color.superficie).padding(18.dp, 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Icono(Ico.VIBRAR, tam = 22.dp); Deslizador(a.vibracion, "Fuerza de la vibración", Modifier.weight(1f), { taller.vibrar(Toque.FUERTE) }) { v -> f.ajustar { it.copy(vibracion = v) } } }; RenglonInterruptor("Al escribir", a.vibracionTeclado) { v -> f.ajustar { it.copy(vibracionTeclado = v) } } }
            Texto("Si tu teléfono está en silencio, FAME también.", estilo = Letra.menor, color = color.suave)
        }
        "teclado" -> Hoja("Teclado") {
            Grupo { RenglonInterruptor("Usar el teclado FAME", a.tecladoFame, "En los chats. Siempre puedes cambiar al de tu teléfono con la tecla de teclado.", Ico.TECLADO) { v -> f.ajustar { it.copy(tecladoFame = v) } }; RenglonInterruptor("Sugerencias", a.sugerencias) { v -> f.ajustar { it.copy(sugerencias = v) } }; RenglonInterruptor("Enviar con la tecla intro", a.enterEnvia) { v -> f.ajustar { it.copy(enterEnvia = v) } } }
            Column { Texto("Idioma", Modifier.padding(start = 6.dp, bottom = 8.dp), Letra.menorFuerte, color.suave); Segmentos(listOf(false to "Español", true to "English"), a.tecladoIngles) { v -> f.ajustar { it.copy(tecladoIngles = v) } } }
            Texto("Lo que escribes no se guarda ni se envía aparte del mensaje. Las sugerencias salen de una lista fija y de tus propios mensajes en este teléfono.", estilo = Letra.menor, color = color.suave)
            val e = rememberTextFieldState(); Column(Modifier.clip(RoundedCornerShape(Radio.medio)).background(color.superficie)) { Box(Modifier.padding(16.dp).fillMaxWidth().height(52.dp)) { Texto(e.text.toString().ifEmpty { "Pruébalo aquí" }, color = if (e.text.isEmpty()) color.tenue else color.tinta, lineas = 2) }; TecladoFame(e, emptyList(), alSistema = { capas.avisar(Ico.TECLADO, "En un chat, esta tecla abre el de tu teléfono") }, alEnviar = null) }
        }
        "accesibilidad" -> Hoja("Accesibilidad") {
            Grupo("Tamaño del texto") { Column(Modifier.background(color.superficie).padding(18.dp), Arrangement.spacedBy(10.dp)) { Texto("Así se lee un mensaje en FAME"); Deslizador((a.textoGrande - .85f) / .6f, "Tamaño del texto") { v -> f.ajustar { it.copy(textoGrande = .85f + v * .6f) } }; Texto("Se suma al tamaño que elegiste en tu teléfono.", estilo = Letra.nota, color = color.suave) } }
            Grupo { RenglonInterruptor("Más contraste", a.altoContraste, "Textos secundarios y líneas más marcados", Ico.OJO) { v -> f.ajustar { it.copy(altoContraste = v) } }; RenglonInterruptor("Reducir movimiento", a.movimiento == Movimiento.REDUCIDO, "También se activa si tu teléfono lo pide", Ico.CHISPA) { v -> f.ajustar { it.copy(movimiento = if (v) Movimiento.REDUCIDO else Movimiento.COMPLETO) } } }
            Texto("Los gestos tienen alternativa: con un lector de pantalla, cada chat ofrece fijar, archivar, silenciar y eliminar como acciones.", estilo = Letra.menor, color = color.suave)
        }
        "notificaciones" -> Hoja("Notificaciones") {
            val pide = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si -> f.ajustar { it.copy(notificaciones = si) }; if (!si) capas.avisar(Ico.CAMPANA_NO, "Android no dio el permiso") }
            Grupo { RenglonInterruptor("Mensajes nuevos", a.notificaciones, "Cuando te contestan y no estás viendo ese chat", Ico.CAMPANA) { v -> if (v && android.os.Build.VERSION.SDK_INT >= 33) pide.launch(android.Manifest.permission.POST_NOTIFICATIONS) else f.ajustar { it.copy(notificaciones = v) } }; f.personajes.filter { it.pareja }.forEach { p -> RenglonInterruptor("Que ${p.name} te escriba primero", a.escribePrimero, "De día, unas cuantas veces, cuando llevan rato sin hablar", Ico.CHAT) { v -> f.ajustar { it.copy(escribePrimero = v) } } }; if (!f.soloLia) RenglonInterruptor("Red de IA", a.avisosDeRed, "Cuando te contestan o publica alguien que sigues", Ico.GLOBO) { v -> f.ajustar { it.copy(avisosDeRed = v) } }; Renglon("Permisos de Android", icono = Ico.AJUSTES, alTocar = { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }) }
            val s = f.chats.values.filter { it.silenciado }; if (s.isNotEmpty()) Grupo("Silenciados") { s.forEach { c -> RenglonInterruptor(f.titulo(c), true) { f.cambiarChat(c.id) { it.copy(silenciado = false) } } } }
            Texto("Llegan aunque cierres FAME, siempre que haya internet y el servidor esté encendido. Android los revisa cada rato y puede tardar unos 15 minutos o más si ahorra batería.", estilo = Letra.menor, color = color.suave)
        }
        "personajes" -> Hoja(if (f.soloLia) "Lía" else "Personajes") { f.personajes.forEach { p -> Grupo { Renglon(p.name, nota = p.occupation.replaceFirstChar { it.uppercase() }, alTocar = { nav.ir(Ruta.DePersonaje(p.slug)) }) { Avatar(p.slug, 44.dp) }; Renglon("Apariencia", icono = Ico.CAPAS, alTocar = { nav.ir(Ruta.Estudio(p.slug)) }); Renglon("Lo que recuerda de ti", nota = "${f.chat(p.slug).recuerdos.size}", icono = Ico.CHISPA, alTocar = { nav.ir(Ruta.Recuerdos(p.slug)) }) } } }
        "privacidad" -> Hoja("Privacidad y datos") {
            Column(Modifier.clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(20.dp), Arrangement.spacedBy(16.dp)) {
                for ((i, t, n) in listOf(Triple(Ico.CANDADO, "Cifrado", "Tus mensajes viajan cifrados con ML-KEM-768 y X25519 combinados, resistentes a computadoras cuánticas conocidas."), Triple(Ico.DISCO, "En tu teléfono", "Chats, fotos, recuerdos y perfil se guardan solo aquí. El servidor recibe la conversación para contestar y no la guarda."), Triple(Ico.GLOBO, "La red de IA", "Lo que publicas o comentas ahí sí se guarda en tu servidor, hasta que lo borres. Tus chats privados nunca se publican."), Triple(Ico.FOTO, "Tus fotos", "FAME solo ve las que tú eliges. Las que mandas en un chat o publicas en tu círculo viajan cifradas para que ${if (f.soloLia) "Lía las vea" else "los personajes las vean"}, y el servidor no las guarda."), Triple(Ico.CHISPA, "Sin terceros", "Contesta un modelo abierto en el servidor propio de FAME, sin anuncios ni rastreo.")).filter { !f.soloLia || it.second != "La red de IA" }) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Icono(i, tam = 23.dp); Column { Texto(t, estilo = Letra.fuerte); Texto(n, estilo = Letra.menor, color = color.suave) } }
            }
            Texto("Borrar todo", Modifier.padding(start = 6.dp), Letra.menorFuerte, color.suave)
            Column(Modifier.clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(20.dp), Arrangement.spacedBy(14.dp)) { Texto("Elimina tu perfil, chats, recuerdos, fotos y publicaciones de este teléfono. No se puede deshacer." + if (f.soloLia) "" else " Lo que pusiste en la red de IA se borra allá, publicación por publicación.", estilo = Letra.menor, color = color.suave); BotonSostener("Sostén para borrar todo", Modifier.fillMaxWidth()) { nav.aTab(0); f.borrarTodo() } }
        }
        "almacenamiento" -> Hoja("Almacenamiento") {
            var b by remember { mutableLongStateOf(0) }; val s = rememberCoroutineScope(); suspend fun medir() { b = withContext(Dispatchers.IO) { f.almacen.ocupado() } }; LaunchedEffect(Unit) { medir() }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(20.dp)) { Texto("FAME usa", estilo = Letra.menor, color = color.suave); Contador(if (b < 1 shl 20) "${b / 1024} KB" else "%.1f MB".format(ES, b / 1048576f), estilo = Letra.titular); Texto("${f.chats.values.sumOf { it.mensajes.size }} mensajes en ${f.chats.size} chats", Modifier.padding(top = 4.dp), Letra.menor, color.suave) }
            Boton("Quitar fotos que ya no se usan", Modifier.fillMaxWidth(), Tono.SUAVE, Ico.FOTO) { s.launch { val n = withContext(Dispatchers.IO) { val usadas = f.fotosEnUso(); f.almacen.fotos.listFiles().orEmpty().filter { it.name !in usadas }.count { it.delete() } }; medir(); capas.avisar(Ico.PALOMA, if (n == 0) "No había fotos sueltas" else "Se quitaron $n fotos") } }
        }
        else -> Hoja("Acerca de") {
            Box(Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(Radio.hoja)), Alignment.Center) { Graffiti(Mezcla.acceso(), Modifier.fillMaxSize(), deriva = true); Marca(tinta = Color(0xFF0B0B0C)) }
            Texto(if (f.soloLia) "FAME ${BuildConfig.VERSION_NAME}. Lía es un personaje inventado y la escribe una inteligencia artificial, en un servidor que es solo para ella; se puede equivocar." else "FAME ${BuildConfig.VERSION_NAME}. Una red social de ficción donde los personajes te escriben de vuelta. Todos son inventados y los escribe una inteligencia artificial; se puede equivocar.", color = color.suave)
            var pregunto by remember { mutableStateOf(true) }; var sv by remember { mutableStateOf<Servidor.Estado?>(null) }; LaunchedEffect(Unit) { sv = f.estadoDelServidor(); pregunto = false }
            Grupo("Versiones") {
                Renglon("App", nota = BuildConfig.VERSION_NAME, icono = Ico.PERFIL)
                val x = sv
                Renglon("Servidor", nota = when { pregunto -> "Preguntando"; x == null -> "No contestó. Si lo acabas de reiniciar, espera unos minutos"; Servidor.alDia(x.version) -> "${x.version}, al día"; else -> "${x.version.ifEmpty { "Es de antes de la 3.8" }}: reinícialo en Oracle para que se actualice" }, icono = Ico.DISCO)
                Renglon("La voz de Lía", nota = if (pregunto) "Preguntando" else deVoz(x), icono = Ico.MICROFONO)
            }
            Grupo { Renglon("Galería de componentes", nota = "Las piezas del sistema de diseño", icono = Ico.CAPAS, alTocar = { nav.ir(Ruta.Componentes) }); Renglon("Licencias", icono = Ico.AYUDA, alTocar = { capas.hoja("Licencias") { _ -> CuerpoHoja("Licencias") { val t = remember { ctx.assets.open("OFL-Inter.txt").bufferedReader().readText() }; Texto("Android Jetpack y Kotlin (Apache 2.0), Bouncy Castle (MIT), tipografía Inter (SIL OFL 1.1). Iconos, sonidos, retratos y texturas: originales de FAME.", estilo = Letra.menor); Texto(t, Modifier.padding(top = 16.dp), Letra.nota, color.suave) } } }) }
        }
    }
}

@Composable
private fun PruebaMovimiento() {
    var n by remember { mutableIntStateOf(0) }
    BoxDemo(n) { n++ }
}
@Composable
private fun BoxDemo(n: Int, alTocar: () -> Unit) = androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().pulsable(.99f, que = "Probar el movimiento", alTocar = alTocar).clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(18.dp).height(56.dp), Alignment.CenterStart) {
    val x by androidx.compose.animation.core.animateDpAsState(if (n % 2 == 0) 0.dp else maxWidth - 56.dp, motor.resorte(.55f, 260f), label = "")
    Box(Modifier.padding(start = x.coerceAtLeast(0.dp)).size(56.dp).clip(RoundedCornerShape(18.dp))) { Graffiti(Mezcla.portada(0, 3), Modifier.fillMaxSize()) }
    if (n == 0) Texto("Toca para probar", Modifier.padding(start = 74.dp), Letra.menor, color.suave)
}

/** Galería interna: cada pieza del sistema, viva. */
@Composable
fun Componentes() {
    val capas = LocalCapas.current; var si by remember { mutableStateOf(true) }; var seg by remember { mutableIntStateOf(0) }; var v by remember { mutableFloatStateOf(.6f) }; var n by remember { mutableIntStateOf(128) }; var ocupado by remember { mutableStateOf(false) }; var conf by remember { mutableIntStateOf(0) }
    Box { Hoja("Componentes") {
        Grupo("Tipografía") { Column(Modifier.fillMaxWidth().background(color.superficie).padding(18.dp), Arrangement.spacedBy(6.dp)) { Texto("Titular", estilo = Letra.titular); Texto("Título", estilo = Letra.titulo); Texto("Subtítulo", estilo = Letra.subtitulo); Texto("Cuerpo de texto con acentos: ñ, ü, ¿así?"); Texto("Menor", estilo = Letra.menor, color = color.suave); Texto("0123456789", estilo = Letra.cifras(Letra.titulo)) } }
        Grupo("Color") { Row(Modifier.fillMaxWidth().background(color.superficie).padding(18.dp), Arrangement.spacedBy(8.dp)) { for (c in listOf(color.fondo, color.superficie, color.hundida, color.tenue, color.suave, color.tinta, Senal.azul, Senal.verde, Senal.ambar, Senal.rojo)) Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(9.dp)).background(c).border(.7.dp, color.linea, RoundedCornerShape(9.dp))) } }
        Grupo("Botones") { Column(Modifier.background(color.superficie).padding(18.dp), Arrangement.spacedBy(10.dp)) { Boton("Principal", Modifier.fillMaxWidth(), ocupado = ocupado) { ocupado = true }; Boton("Secundario", Modifier.fillMaxWidth(), Tono.SUAVE, Ico.CHISPA) { ocupado = false }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { BotonRedondo(Ico.CORAZON, "Corazón", fondo = color.hundida, activo = si, tinte = if (si) Senal.rojo else color.tinta) { si = !si }; BotonRedondo(Ico.MAS, "Sumar", fondo = color.boton, tinte = color.enBoton) { n += 37 }; Contador("$n", Modifier.padding(start = 8.dp, top = 6.dp), Letra.titular); Insignia(n % 100, Modifier.padding(top = 12.dp)) }; BotonSostener("Sostén para eliminar", Modifier.fillMaxWidth()) { capas.avisar(Ico.PALOMA, "Confirmado (es una muestra)") } } }
        Grupo("Controles") { RenglonInterruptor("Interruptor", si) { si = it }; Column(Modifier.background(color.superficie).padding(18.dp), Arrangement.spacedBy(12.dp)) { Segmentos(listOf(0 to "Uno", 1 to "Dos", 2 to "Tres"), seg) { seg = it }; Deslizador(v, "Muestra") { v = it }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Ficha("Elegida", true) {}; Ficha("Normal", false) {} }; Campo(rememberTextFieldState(), "Campo de texto", icono = Ico.BUSCAR, fondo = color.hundida); Silueta(Modifier.fillMaxWidth().height(20.dp)); Puntos() } }
        Grupo("Capas") { Renglon("Hoja", alTocar = { capas.hoja("Hoja") { CuerpoHoja("Hoja", "Se arrastra para cerrar") { Texto("El fondo es una captura desenfocada una sola vez.", color = color.suave) } } }); Renglon("Menú flotante", alTocar = { capas.menu("Muestra") { c -> OpcionMenu(Ico.CHISPA, "Una opción", "Con explicación") { c.cerrar() }; OpcionMenu(Ico.LUNA, "Otra", turno = 1) { c.cerrar() } } }); Renglon("Aviso", alTocar = { capas.avisar(Ico.CHISPA, "Un aviso corto") }); Renglon("Celebración", nota = "Muestra: no cuenta como logro", alTocar = { conf++; capas.dialogo("Muestra") { c -> Paloma(); Texto("Así se celebra", estilo = Letra.titulo); Boton("Cerrar", Modifier.padding(top = 18.dp).fillMaxWidth()) { c.cerrar() } } }) }
        Grupo("Aerosol") { FlowRow(Modifier.background(color.superficie).padding(14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) { repeat(6) { Graffiti(Mezcla.portada(it, 40 + it), Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(16.dp))) } } }
        Grupo("Iconos") { FlowRow(Modifier.background(color.superficie).padding(14.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(14.dp), maxItemsInEachRow = 7) { Ico.entries.forEach { Box(Modifier.weight(1f), Alignment.Center) { Icono(it, tam = 25.dp, activo = si) } }; repeat((7 - Ico.entries.size % 7) % 7) { Spacer(Modifier.weight(1f)) } } }
        Grupo("Sonidos") { val t = LocalTaller.current; FlowRow(Modifier.background(color.superficie).padding(14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Sonido.entries.forEach { s -> Ficha(s.name.lowercase().replace('_', ' '), false) { t.sonar(s) } } } }
    }; if (conf > 0) Confeti(conf) }
}
