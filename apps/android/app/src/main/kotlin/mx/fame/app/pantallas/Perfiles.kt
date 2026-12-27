package mx.fame.app.pantallas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Apariencia
import mx.fame.app.nucleo.Publicacion
import mx.fame.app.nucleo.Social
import mx.fame.app.nucleo.YO

@Composable
fun Portada(foto: String?, estilo: Int, semilla: Int, acento: Int, modifier: Modifier = Modifier) {
    if (foto != null) Foto(foto, modifier, 1080) else Graffiti(Mezcla.portada(estilo, semilla, Acentos.getOrElse(acento) { Color.Unspecified }), modifier)
}

/** Cabecera con portada que se estira y se aleja al bajar. */
@Composable
internal fun Cabecera(portada: @Composable (Modifier) -> Unit, de: String, desliza: () -> Float, controles: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Box(Modifier.fillMaxWidth()) {
    portada(Modifier.fillMaxWidth().height(236.dp).graphicsLayer { translationY = desliza() * .45f })
    Box(Modifier.fillMaxWidth().height(236.dp).background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .28f), .4f to Color.Transparent)))
    Box(Modifier.fillMaxWidth().padding(top = 206.dp).height(40.dp).background(color.fondo, RoundedCornerShape(30.dp, 30.dp, 0.dp, 0.dp)))
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(14.dp, 7.dp), Arrangement.spacedBy(9.dp)) { controles() }
    Box(Modifier.align(Alignment.BottomStart).padding(start = 20.dp).offset(y = 26.dp).background(color.fondo, CircleShape).padding(5.dp)) { Avatar(de, 104.dp, compartido = Modifier.viaja("a-$de")) }
}
internal val vidrio @Composable get() = Color.Black.copy(alpha = .38f)

/** [pestana]: es una de las pestañas de abajo, así que no hay a dónde volver. */
@Composable
fun PerfilDePersonaje(slug: String, pestana: Boolean = false) {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val taller = LocalTaller.current; val ahora = ahoraVivo()
    val p = f.motor.personaje(slug); val a = f.apariencia(slug); val sigo = slug in f.vida.siguiendo; val lista = rememberLazyListState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val pubs = f.vida.publicaciones.filter { it.de == slug && !it.historia }.sortedByDescending { it.a }
    LazyColumn(Modifier.fillMaxSize(), lista, PaddingValues(bottom = if (pestana) AltoBarra + 24.dp else 40.dp)) {
        item("cabeza") {
            Cabecera({ Portada(a.portada, a.estilo, slug.hashCode() and 0xFF, a.acento, it) }, slug, { if (lista.firstVisibleItemIndex == 0) lista.firstVisibleItemScrollOffset.toFloat() else 0f }) {
                if (!pestana) BotonRedondo(Ico.ATRAS, "Volver", fondo = vidrio, tinte = Color.White) { nav.volver() }; Spacer(Modifier.weight(1f))
                BotonRedondo(Ico.LAPIZ, "Personalizar apariencia", fondo = vidrio, tinte = Color.White) { nav.ir(Ruta.Estudio(slug)) }
            }
        }
        item("datos") {
            Column(Modifier.padding(20.dp, 38.dp, 20.dp, 0.dp)) {
                Texto(p.name, Modifier.aparece(), Letra.titular)
                Texto("${p.occupation.replaceFirstChar { it.uppercase() }} · ${p.city}", Modifier.aparece(1), Letra.cuerpo, color.suave)
                Row(Modifier.padding(top = 10.dp).aparece(2), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Box(Modifier.size(8.dp).background(Senal.verde, CircleShape)); Texto("${horaEn(p.timezone, ahora)} allá, ${f.motor.actividad(p, ahora)}", estilo = Letra.menor, color = color.suave) }
                Row(Modifier.fillMaxWidth().padding(vertical = 20.dp).aparece(3), Arrangement.SpaceAround) {
                    ColumnaDatos("${pubs.size}", "publicaciones"); ColumnaDatos(Social.corto(Social.seguidoresDe(slug, f.vida, ahora)), "seguidores*"); ColumnaDatos(Social.corto(Social.seguidosDe(slug)), "seguidos*")
                }
                Row(Modifier.aparece(4), Arrangement.spacedBy(8.dp)) {
                    Boton(if (sigo) "Siguiendo" else "Seguir", Modifier.weight(1f), if (sigo) Tono.SUAVE else Tono.FUERTE, if (sigo) Ico.PALOMA else null, alto = 50.dp, sonido = Sonido.SEGUIDOR) { taller.vibrar(Toque.REACCION); f.cambiar { it.copy(siguiendo = if (sigo) it.siguiendo - slug else it.siguiendo + slug) } }
                    Boton("Mensaje", Modifier.weight(1f), if (sigo) Tono.FUERTE else Tono.SUAVE, Ico.CHAT, alto = 50.dp) { nav.ir(Ruta.Charla(slug)) }
                    BotonRedondo(Ico.TELEFONO, "Llamar", tam = 50.dp, fondo = color.hundida) { nav.ir(Ruta.Llamada(slug)) }
                }
                Segmentos(listOf(0 to "Publicaciones", 1 to "Sobre ${p.name}"), tab, Modifier.padding(top = 22.dp).aparece(5)) { tab = it }
            }
        }
        if (tab == 0) {
            item("programar") { Programadas(slug, ahora) }
            if (pubs.isEmpty()) item("vacio") { Vacio(Ico.LAPIZ, "Aún no publica", "Sus publicaciones aparecen aquí conforme las escribe.") }
            items(pubs, { it.id }) { TarjetaPublicacion(it, ahora, Modifier.animateItem(), true) }
        } else item("sobre") {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(20.dp)) {
                Texto(p.bio)
                Grupo("Su día") { p.schedule.filter { java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone(p.timezone)).get(java.util.Calendar.DAY_OF_WEEK).let { d -> (d + 5) % 7 } in it.days }.sortedBy { it.start }.forEach { b -> val esta = f.motor.bloque(p, ahora) === b; Renglon(b.activity.replaceFirstChar { it.uppercase() }, nota = "${b.start} a ${b.end}") { if (esta) Box(Modifier.background(color.boton, CircleShape).padding(10.dp, 4.dp)) { Texto("Ahora", estilo = Letra.micro, color = color.enBoton) } } } }
                Grupo("Ustedes") {
                    Renglon("Relación", nota = Social.relacion(Social.mensajesCon(slug, f.chats), p.pareja), icono = Ico.CORAZON) {}
                    Renglon("Lo que recuerda de ti", nota = "${f.chat(slug).recuerdos.size} recuerdos", icono = Ico.CHISPA, alTocar = { nav.ir(Ruta.Recuerdos(slug)) })
                    Renglon("Personalizar apariencia", nota = "Foto, portada y color", icono = Ico.CAPAS, alTocar = { nav.ir(Ruta.Estudio(slug)) })
                }
                if (a.galeria.isNotEmpty()) Galeria("Galería", a.galeria, "g-$slug")
                Texto("${p.name} es un personaje ficticio de ${p.age} años escrito por una inteligencia artificial. *Las cifras son simuladas.", estilo = Letra.nota, color = color.tenue)
            }
        }
    }
}

@Composable
fun Galeria(titulo: String, fotos: List<String>, origen: String) { val nav = LocalNav.current; Column { Texto(titulo, Modifier.padding(start = 6.dp, bottom = 8.dp), Letra.menorFuerte, color.suave); FlowRow(Modifier.clip(RoundedCornerShape(Radio.medio)), Arrangement.spacedBy(3.dp), Arrangement.spacedBy(3.dp), maxItemsInEachRow = 3) { fotos.forEachIndexed { i, n -> Foto(n, Modifier.weight(1f).aspectRatio(1f).viaja("$origen-$n", RoundedCornerShape(4.dp)).pulsable(.96f, que = "Ver foto") { nav.ir(Ruta.Visor(fotos, i, origen)) }, 360) }; repeat((3 - fotos.size % 3) % 3) { Spacer(Modifier.weight(1f)) } } } }

@Composable
fun MiPerfil() {
    val f = LocalFame.current; val nav = LocalNav.current; val ahora = ahoraVivo(); val v = f.vida; val lista = rememberLazyListState()
    LaunchedEffect(ahora) { f.revisarHitos() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val seg = Social.seguidores(v, ahora); val mias = v.publicaciones.filter { it.de == YO && !it.historia }.sortedByDescending { it.a }
    LazyColumn(Modifier.fillMaxSize(), lista, PaddingValues(bottom = AltoBarra + 24.dp)) {
        item("cabeza") {
            Cabecera({ Portada(v.perfil.portada, 0, 5, 0, it) }, YO, { if (lista.firstVisibleItemIndex == 0) lista.firstVisibleItemScrollOffset.toFloat() else 0f }) {
                Spacer(Modifier.weight(1f)); BotonRedondo(Ico.LAPIZ, "Editar perfil", fondo = vidrio, tinte = Color.White) { nav.ir(Ruta.EditarPerfil) }; BotonRedondo(Ico.AJUSTES, "Ajustes", fondo = vidrio, tinte = Color.White) { nav.ir(Ruta.Ajustes) }
            }
        }
        item("datos") {
            Column(Modifier.padding(20.dp, 38.dp, 20.dp, 0.dp)) {
                Texto(v.perfil.nombre, estilo = Letra.titular)
                Texto("@${v.perfil.usuario.ifEmpty { sugerirUsuario(v.perfil.nombre) }}", estilo = Letra.cuerpo, color = color.suave)
                if (v.perfil.bio.isNotBlank()) Texto(v.perfil.bio, Modifier.padding(top = 10.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), Arrangement.SpaceAround) {
                    ColumnaDatos("${mias.size}", "publicaciones"); ColumnaDatos(Social.corto(seg), "seguidores*") { nav.ir(Ruta.Estadisticas) }; ColumnaDatos("${Social.amigos(f.chats, f.personajes.map { it.slug }).size}", "amistades")
                }
                TarjetaFama(seg) { nav.ir(Ruta.Estadisticas) }
                Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
                    Cuadro(Ico.TROFEO, "Logros", "${f.hitos.count { it.id in v.logros }} de ${f.hitos.size}", Modifier.weight(1f)) { nav.ir(Ruta.Logros) }
                    val r = Social.racha(f.chats, ahora); Cuadro(Ico.FUEGO, "Racha", if (r == 1) "1 día" else "$r días", Modifier.weight(1f), r > 0) { nav.ir(Ruta.Logros) }
                }
                Segmentos(listOf(0 to "Publicaciones", 1 to "Guardados"), tab, Modifier.padding(top = 20.dp)) { tab = it }
            }
        }
        val l = if (tab == 0) mias else v.publicaciones.filter { it.guardada }
        if (l.isEmpty()) item("vacio") { if (tab == 0) Vacio(Ico.LAPIZ, "Tu primera publicación", "Cuéntale algo a FAME y mira quién te comenta.", boton = "Publicar") { nav.ir(Ruta.Publicar()) } else Vacio(Ico.GUARDAR, "Nada guardado", "Toca el listón de una publicación para tenerla aquí.") }
        items(l, { it.id }) { TarjetaPublicacion(it, ahora, Modifier.animateItem(), tab == 0) }
    }
}

@Composable
private fun Cuadro(i: Ico, t: String, n: String, modifier: Modifier, vivo: Boolean = false, alTocar: () -> Unit) = Row(modifier.pulsable(.96f, alTocar = alTocar).clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(16.dp, 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Icono(i, tam = 26.dp, tinte = if (vivo) Senal.fuego else color.tinta, activo = vivo); Column { Texto(t, estilo = Letra.menorFuerte); Texto(n, estilo = Letra.cifras(Letra.nota), color = color.suave) } }

/** Nivel de fama: tarjeta de grafito con luz interior; la barra es el avance real hacia el siguiente nivel. */
@Composable
fun TarjetaFama(seg: Int, modifier: Modifier = Modifier, alTocar: (() -> Unit)? = null) {
    val n = Social.nivel(seg); val sig = Social.NIVELES.getOrNull(n + 1); val v = remember { Animatable(0f) }; val m = motor
    LaunchedEffect(seg) { v.animateTo(Social.progreso(seg), m.entra(1_100, 180)) }
    Box(modifier.fillMaxWidth().then(if (alTocar != null) Modifier.pulsable(.98f, alTocar = alTocar) else Modifier).clip(RoundedCornerShape(Radio.grande))) {
        Graffiti(Aerosol(Color(0xFF4A4A4F), Color(0xFF0C0C0D), 70f, 0f, .9f, .8f, .2f, 31), Modifier.matchParentSize())
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Bottom) { Column(Modifier.weight(1f)) { Texto("Nivel de fama", estilo = Letra.nota, color = Color(0xFFB9B9BE)); Texto(Social.NIVELES[n].first, estilo = Letra.titular, color = Color.White) }; Contador(Social.corto(seg), estilo = Letra.titulo, tinta = Color.White) }
            Canvas(Modifier.padding(top = 16.dp).fillMaxWidth().height(12.dp).semantics { contentDescription = "Avance al siguiente nivel: ${(Social.progreso(seg) * 100).toInt()} por ciento" }) {
                drawRoundRect(Color.White.copy(alpha = .14f), cornerRadius = CornerRadius(size.height)); val w = (size.width * v.value).coerceAtLeast(size.height)
                drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8E8E94), Color.White), endX = w), size = Size(w, size.height), cornerRadius = CornerRadius(size.height)); drawCircle(Color.White.copy(alpha = .3f), size.height * 1.15f, Offset(w - size.height / 2, center.y))
            }
            Texto(if (sig == null) "Llegaste a la cima." else "Faltan ${Social.corto(sig.second - seg)} seguidores para ${sig.first}", Modifier.padding(top = 11.dp), Letra.menor, Color(0xFFD5D5D9))
        }
    }
}

@Composable
fun EditarPerfil() {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val p = f.vida.perfil
    val nombre = rememberTextFieldState(p.nombre); val usuario = rememberTextFieldState(p.usuario); val bio = rememberTextFieldState(p.bio)
    var foto by rememberSaveable { mutableStateOf(p.foto) }; var portada by rememberSaveable { mutableStateOf(p.portada) }
    val eligeFoto = elegirFotos(1) { n -> capas.recortar(f, n.first(), true) { foto = it } }; val eligePortada = elegirFotos(1) { n -> capas.recortar(f, n.first(), false) { portada = it } }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        Barra("Editar perfil", final = { Boton("Guardar", alto = 44.dp, activo = nombre.text.isNotBlank(), sonido = Sonido.EXITO) { f.cambiar { it.copy(perfil = it.perfil.copy(nombre = nombre.text.trim().toString(), usuario = sugerirUsuario(usuario.text.toString()), bio = bio.text.trim().toString(), foto = foto, portada = portada)) }; nav.volver(); capas.avisar(Ico.PALOMA, "Perfil actualizado") } }) { nav.volver() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp)) {
            Box(Modifier.fillMaxWidth().height(204.dp)) {
                Box(Modifier.fillMaxWidth().height(156.dp).pulsable(.98f, que = "Cambiar portada", alTocar = eligePortada).clip(RoundedCornerShape(Radio.grande))) { Portada(portada, 0, 5, 0, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(38.dp).background(Color.Black.copy(alpha = .45f), CircleShape), Alignment.Center) { Icono(Ico.CAMARA, tam = 19.dp, tinte = Color.White) } }
                Box(Modifier.align(Alignment.BottomCenter).pulsable(que = "Cambiar foto", alTocar = eligeFoto).background(color.fondo, CircleShape).padding(5.dp).size(100.dp).clip(CircleShape), Alignment.Center) { if (foto != null) Foto(foto!!, Modifier.fillMaxSize(), 300) else Cara(YO, Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .28f))); Icono(Ico.CAMARA, tam = 28.dp, tinte = Color.White) }
            }
            if (foto != null || portada != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) { if (foto != null) Ficha("Quitar foto", false) { foto = null }; if (portada != null) Ficha("Quitar portada", false) { portada = null } }
            Etiqueta("Nombre") { Campo(nombre, "Tu nombre", maximo = 40, teclas = KeyboardOptions(KeyboardCapitalization.Words)) }
            Etiqueta("Usuario") { Campo(usuario, "usuario", maximo = 24) }
            Etiqueta("Sobre ti") { Campo(bio, "Una línea que te describa", lineas = 4, maximo = 160, teclas = KeyboardOptions(KeyboardCapitalization.Sentences)) }
        }
    }
}
@Composable
fun Etiqueta(t: String, contenido: @Composable () -> Unit) = Column { Texto(t, Modifier.padding(start = 6.dp, bottom = 7.dp), Letra.menorFuerte, color.suave); contenido() }

@Composable
fun Estadisticas() {
    val f = LocalFame.current; val nav = LocalNav.current; val ahora = ahoraVivo(); val v = f.vida; var dias by rememberSaveable { mutableIntStateOf(7) }
    val seg = Social.seguidores(v, ahora); val mias = v.publicaciones.filter { it.de == YO && !it.historia }
    val puntos = remember(v.publicaciones, dias, ahora / 60_000) { List(29) { i -> Social.seguidores(v, ahora - dias * 86_400_000L * (28 - i) / 28) } }
    Column(Modifier.fillMaxSize()) {
        Barra("Tu fama", nota = "Universo FAME · cifras simuladas") { nav.volver() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp).navigationBarsPadding(), Arrangement.spacedBy(18.dp)) {
            TarjetaFama(seg, Modifier.aparece())
            Column(Modifier.aparece(1).fillMaxWidth().clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(20.dp)) {
                Texto("Seguidores", estilo = Letra.menorFuerte, color = color.suave)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Contador(Social.corto(seg), estilo = Letra.titular); val g = seg - puntos.first(); if (g > 0) Texto("+${Social.corto(g)}", Modifier.padding(bottom = 5.dp), Letra.cifras(Letra.menorFuerte), Senal.verde) }
                Linea(puntos, Modifier.padding(top = 14.dp).fillMaxWidth().height(150.dp))
                Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp), Arrangement.SpaceBetween) { Texto(dia(ahora - dias * 86_400_000L, ahora), estilo = Letra.nota, color = color.tenue); Texto("Ahora", estilo = Letra.nota, color = color.tenue) }
                Segmentos(listOf(1 to "Hoy", 7 to "7 días", 30 to "30 días"), dias) { dias = it }
            }
            Row(Modifier.aparece(2), Arrangement.spacedBy(10.dp)) { Dato("Vistas", Social.corto(mias.sumOf { Social.vistas(it, ahora) }), Modifier.weight(1f)); Dato("Me gusta", Social.corto(mias.sumOf { Social.meGusta(it, ahora) }), Modifier.weight(1f)) }
            Row(Modifier.aparece(3), Arrangement.spacedBy(10.dp)) { Dato("Comentarios", "${mias.sumOf { p -> p.comentarios.count { it.de != YO } }}", Modifier.weight(1f)); Dato("Mensajes enviados", Social.corto(f.chats.values.sumOf { c -> c.mensajes.count { it.mio } }), Modifier.weight(1f)) }
            val top = mias.sortedByDescending { Social.vistas(it, ahora) }.take(5); val mx = top.maxOfOrNull { Social.vistas(it, ahora) }?.coerceAtLeast(1) ?: 1
            if (top.isNotEmpty()) Column(Modifier.aparece(4).fillMaxWidth().clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(20.dp), Arrangement.spacedBy(14.dp)) {
                Texto("Lo más visto", estilo = Letra.menorFuerte, color = color.suave)
                top.forEach { p -> val n = Social.vistas(p, ahora); val b = remember(p.id) { Animatable(0f) }; val m = motor; LaunchedEffect(n) { b.animateTo(n.toFloat() / mx, m.entra(800, 200)) }; val t = color.tinta; val h = color.hundida
                    Column { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { Texto(p.texto.ifEmpty { "Foto" }, Modifier.weight(1f), Letra.menor, lineas = 1); Texto(Social.corto(n), estilo = Letra.cifras(Letra.menorFuerte)) }; Canvas(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp)) { drawRoundRect(h, cornerRadius = CornerRadius(9f)); drawRoundRect(t, size = Size(size.width * b.value, size.height), cornerRadius = CornerRadius(9f)) } } }
            }
            Grupo { RenglonInterruptor("Modo viral", v.ajustes.viral, if (f.soloLia) "Lo que publicas se vuelve viral, y Lía lo comenta y te escribe" else "Lo que publicas se vuelve viral, y todos los personajes lo comentan y te escriben", Ico.FUEGO) { f.ponerViral(it) } }
            Texto("FAME simula cuánta gente vería lo que publicas. Las cifras dependen solo de tus publicaciones y del tiempo; no son personas reales.", estilo = Letra.nota, color = color.tenue)
        }
    }
}
@Composable
private fun Dato(t: String, n: String, modifier: Modifier) = Column(modifier.clip(RoundedCornerShape(Radio.medio)).background(color.superficie).padding(16.dp)) { Contador(n, estilo = Letra.titulo); Texto(t, estilo = Letra.nota, color = color.suave) }

/** La línea se dibuja de izquierda a derecha y termina en un punto vivo. */
@Composable
private fun Linea(p: List<Int>, modifier: Modifier) {
    val v = remember(p.size) { Animatable(0f) }; val m = motor; LaunchedEffect(Unit) { v.animateTo(1f, m.entra(1_200, 250)) }
    val t = color.tinta; val h = color.linea
    Canvas(modifier.semantics { contentDescription = "Seguidores: de ${p.first()} a ${p.last()}" }) {
        repeat(4) { i -> val y = size.height * i / 3f; drawLine(h, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()) }
        val a = p.min(); val b = p.max().coerceAtLeast(a + 1); fun xy(i: Int) = Offset(size.width * i / (p.size - 1), size.height * (1 - (p[i] - a).toFloat() / (b - a) * .92f) - 2.dp.toPx())
        val ruta = Path().apply { moveTo(0f, xy(0).y); for (i in 1 until p.size) { val q = xy(i - 1); val r = xy(i); cubicTo((q.x + r.x) / 2, q.y, (q.x + r.x) / 2, r.y, r.x, r.y) } }
        clipRect(right = size.width * v.value + 1) { drawPath(Path().apply { addPath(ruta); lineTo(size.width, size.height); lineTo(0f, size.height); close() }, Brush.verticalGradient(listOf(t.copy(alpha = .22f), Color.Transparent))); drawPath(ruta, t, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round)) }
        if (v.value > .97f) { val u = xy(p.lastIndex) - Offset(5.dp.toPx(), 0f); drawCircle(t.copy(alpha = .2f), 9.dp.toPx(), u); drawCircle(t, 4.5.dp.toPx(), u) }
    }
}

@Composable
fun Logros() {
    val f = LocalFame.current; val nav = LocalNav.current; val capas = LocalCapas.current; val r = Social.racha(f.chats)
    Column(Modifier.fillMaxSize()) {
        Barra("Logros", nota = "${f.hitos.count { it.id in f.vida.logros }} de ${f.hitos.size}") { nav.volver() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 6.dp).navigationBarsPadding(), Arrangement.spacedBy(12.dp)) {
            if (r > 0) Box(Modifier.aparece().fillMaxWidth().clip(RoundedCornerShape(Radio.hoja)).background(Color(0xFF0B0B0C)).padding(20.dp), Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Hoguera(Modifier.size(190.dp, 150.dp)); Contador("$r", estilo = Letra.marca, tinta = Color.White); Texto(if (r == 1) "día conversando" else "días seguidos conversando", estilo = Letra.fuerte, color = Color(0xFFD5D5D9)) } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 2) {
                f.hitos.forEachIndexed { i, h -> val cuando = f.vida.logros[h.id]
                    Column(Modifier.weight(1f).height(176.dp).aparece(i + 1).pulsable(.96f, activo = true) { if (cuando != null) capas.dialogo(h.titulo) { c -> Logro(h, c::cerrar) { c.cerrar(); nav.ir(Ruta.Publicar(texto = "${h.titulo}. ${h.texto} #FAME")) } } }.clip(RoundedCornerShape(Radio.grande)).background(color.superficie).padding(16.dp), Arrangement.SpaceBetween) {
                        Box(Modifier.size(54.dp).clip(CircleShape).background(color.hundida), Alignment.Center) { if (cuando != null) Graffiti(Mezcla.portada(if (h.fuego) 1 else 0, i), Modifier.fillMaxSize()); Icono(if (cuando == null) Ico.CANDADO else if (h.fuego) Ico.FUEGO else when (h.id) { "mensaje" -> Ico.CHAT; "publicacion" -> Ico.LAPIZ; "amigo" -> Ico.CORAZON; "grupo" -> Ico.GRUPO; else -> Ico.PERFIL }, tam = 25.dp, tinte = if (cuando != null) Color.White else color.tenue, activo = cuando != null) }
                        Column { Texto(h.titulo, estilo = Letra.menorFuerte, color = if (cuando != null) color.tinta else color.suave, lineas = 2); Texto(if (cuando != null) dia(cuando, System.currentTimeMillis()) else "Por lograr", estilo = Letra.nota, color = color.tenue) }
                    }
                }
                if (f.hitos.size % 2 == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
