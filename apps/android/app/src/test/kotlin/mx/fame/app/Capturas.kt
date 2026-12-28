package mx.fame.app

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.*
import mx.fame.app.pantallas.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pinta cada pantalla de verdad (Skia, tamaño de un Galaxy A35) con conversaciones que hizo el motor real. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class Capturas {
    @get:Rule val regla = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val ctx get() = RuntimeEnvironment.getApplication()
    private lateinit var f: Fame; private lateinit var nav: Nav; private lateinit var capas: Capas

    /** La app se entrega solo con Lía. Lo demás está apagado, no borrado, y se sigue probando para que pueda volver. */
    private var solo = false
    private fun estado(vacio: Boolean = false): Fame {
        val dir = File(ctx.filesDir, "fame").apply { mkdirs() }
        if (!vacio) File("src/test/resources/real").copyRecursively(dir, true)
        return Fame(Motor(File("src/main/assets/fame.json").readText()), dir, CoroutineScope(SupervisorJob() + Dispatchers.Main), "http://127.0.0.1:1/x", File("src/main/assets/primeras.json").readText(), solo).also { x ->
            if (!vacio) { val o = Fame(Motor(File("src/main/assets/fame.json").readText()), File(ctx.cacheDir, "o").apply { mkdirs() }, CoroutineScope(SupervisorJob() + Dispatchers.Main), "", File("src/main/assets/primeras.json").readText(), solo).vida.publicaciones; x.cambiar { v -> v.copy(publicaciones = v.publicaciones + o.mapIndexed { i, p -> if (i > 5) p.copy(a = System.currentTimeMillis() - (i - 5) * 40 * 60_000L, potencial = 400 + i * 230) else p }, logros = v.logros + ("s1" to System.currentTimeMillis()) + ("s100" to System.currentTimeMillis())) } }
        }
    }
    /** Fotos de muestra dibujadas aquí mismo: nadie real, nada de las referencias. */
    private fun foto(i: Int): String { val b = Bitmap.createBitmap(900, 1100, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val p = android.graphics.Paint(1); val h = floatArrayOf(i * 67f % 360, .5f, .85f); p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 1100f, android.graphics.Color.HSVToColor(h), android.graphics.Color.HSVToColor(floatArrayOf((h[0] + 40) % 360, .6f, .3f)), android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 900f, 1100f, p); p.shader = null; p.color = 0xFFFFF3D0.toInt(); c.drawCircle(620f - i * 60, 300f, 110f, p); p.color = 0xCC101018.toInt(); val q = android.graphics.Path().apply { moveTo(0f, 800f); lineTo(260f, 520f + i * 20); lineTo(470f, 760f); lineTo(680f, 560f); lineTo(900f, 780f); lineTo(900f, 1100f); lineTo(0f, 1100f); close() }; c.drawPath(q, p); return Fotos.guardar(f.almacen.fotos, b) }

    private fun abrir(tema: Tema, rutas: List<Ruta> = listOf(Ruta.Pestanas), tab: Int = 0, vacio: Boolean = false, antes: () -> Unit = {}, calidad: Calidad = Calidad.EQUILIBRADA) {
        f = estado(vacio); f.ajustar { it.copy(tema = tema) }; f.celebraciones.clear(); antes(); nav = Nav(rutas, tab); capas = Capas()
        val t = Taller(ctx) { f.vida.ajustes }
        regla.setContent { ConTema(f, t, capas, false, calidad) { Raiz(nav, capas) } }
    }
    private fun foto(n: String, ms: Long = 1_800) { espera(ms); captureScreenRoboImage("build/capturas/$n.png") }
    /** El trabajo de fondo (texturas, retratos) usa tiempo real; las animaciones, tiempo simulado. */
    private fun espera(ms: Long) { repeat(6) { regla.mainClock.advanceTimeBy(ms / 6); Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper() } }
    private fun alTocar(que: String) = SemanticsMatcher("al tocar: $que") { it.config.getOrNull(SemanticsActions.OnClick)?.label == que }
    private fun quieto() { regla.mainClock.autoAdvance = false }

    @Test fun bienvenida() { solo = true; quieto(); abrir(Tema.CLARO, vacio = true); foto("01-bienvenida", 3_000); regla.onNodeWithText("Crear mi perfil").performClick(); foto("02-nombre"); regla.onNodeWithContentDescription("Tu nombre").performTextInput("Leo"); espera(300); regla.onNodeWithText("Continuar").performClick(); foto("03-foto"); regla.onNodeWithText("Continuar").performClick(); espera(900); regla.onNodeWithText("Tengo 18 años o más").performClick(); foto("04-edad") }
    @Test fun inicioClaro() { quieto(); abrir(Tema.CLARO); foto("05-inicio-claro") }
    @Test fun inicioOscuro() { quieto(); abrir(Tema.OSCURO); foto("06-inicio-oscuro"); regla.onAllNodes(hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).onFirst().performScrollToIndex(4); foto("07-inicio-oscuro-abajo") }
    @Test fun descubrir() { quieto(); abrir(Tema.CLARO, tab = 1); foto("08-descubrir-claro") }
    @Test fun descubrirOscuro() { quieto(); abrir(Tema.OSCURO, tab = 1); espera(500); regla.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(3); foto("09-descubrir-oscuro") }
    private fun variados() { f.cambiarChat("luna") { it.copy(fijado = true) }; f.cambiarChat("akira") { it.copy(sinLeer = 2) }; f.cambiarChat("mia") { it.copy(sinLeer = 1, silenciado = true) } }
    @Test fun mensajesClaro() { quieto(); abrir(Tema.CLARO, tab = 3, antes = ::variados); foto("10-mensajes-claro"); regla.onNodeWithContentDescription("Nuevo").performClick(); foto("11-menu-nuevo") }
    @Test fun mensajesOscuro() { quieto(); abrir(Tema.OSCURO, tab = 3, antes = ::variados); foto("12-mensajes-oscuro"); regla.onAllNodesWithText("Akira", substring = true).onLast().performTouchInput { swipeLeft(700f, 200f, 200) }; foto("13-deslizar") }
    private fun conFotos() { val n = List(6) { foto(it) }; f.cambiarChat("luna") { c -> c.copy(mensajes = c.mensajes.mapIndexed { i, m -> if (i == c.mensajes.indexOfLast { it.mio }) m.copy(reaccion = "🔥") else m } + Mensaje("fotos", YO, "", c.mensajes.last().a + 60_000, n)) } }
    @Test fun chatClaro() { quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Charla("luna")), 3, antes = ::conFotos); foto("14-chat-claro") }
    @Test fun chatOscuro() { quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Charla("luna")), 3, antes = ::conFotos); foto("15-chat-oscuro"); f.fallos.remove("luna"); f.escribiendo["luna"] = "luna"; foto("16-chat-escribiendo"); f.escribiendo.clear(); regla.onAllNodesWithText("Me llamo Leo y toco el bajo").onFirst().performTouchInput { longClick() }; foto("17-chat-menu") }
    @Test fun tecladoClaro() { quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Charla("akira")), 3); espera(900); regla.onNodeWithContentDescription("Mensaje").performClick(); espera(900); for (k in listOf("Q", "u", "i", "e")) { regla.onNodeWithContentDescription(k).performClick(); espera(120) }; foto("18-teclado-claro"); check(f.chat("akira").borrador == "Quie") { f.chat("akira").borrador } }
    @Test fun tecladoOscuro() { quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Charla("akira")), 3); espera(900); regla.onNodeWithContentDescription("Mensaje").performClick(); espera(900); regla.onNodeWithContentDescription("Emojis").performClick(); foto("19-emojis"); regla.onNodeWithContentDescription("Letras").performClick(); foto("20-teclado-oscuro") }
    @Test fun grupo() { quieto(); abrir(Tema.OSCURO); val g = f.chats.values.first { it.esGrupo }.id; nav.ir(Ruta.Charla(g)); foto("21-grupo"); nav.ir(Ruta.DeGrupo(g)); foto("22-info-grupo") }
    @Test fun crearGrupo() { quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.CrearGrupo), 3); espera(800); regla.onNodeWithText("Lía").performClick(); regla.onNodeWithText("Zoe").performClick(); foto("23-crear-grupo") }
    @Test fun personaje() { solo = true; quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.DePersonaje("mia"))); foto("24-personaje"); regla.onNodeWithText("Sobre Lía").performClick(); espera(500); regla.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(2); foto("25-personaje-sobre") }
    @Test fun programar() { solo = true;
        quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Programar("mia"))); foto("28-programar"); regla.onNodeWithText("Mañana").performClick(); espera(400)
        val m = momento(System.currentTimeMillis(), 1, 18, 30); val v = "v.mp4"; foto(4).let { File(f.almacen.fotos, it).copyTo(File(f.almacen.fotos, "$v.webp"), true) }
        f.programar("mia", "hoy sí salió el sol", listOf(foto(1), foto(2)), m); f.programar("mia", "", listOf(v), m + 3 * 86_400_000L); nav.ir(Ruta.DePersonaje("mia")); foto("28b-programadas"); regla.onAllNodes(alTocar("Opciones de la publicación programada")).onFirst().performClick(); foto("28c-programada-menu")
        regla.onNodeWithText("Publicar ahora").performClick(); espera(900); check(f.vida.publicaciones.first().let { it.de == "mia" && it.fotos.size == 2 }); regla.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(2); foto("28d-publicada")
    }
    @Test fun programarOscuro() { quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Programar("zoe"))); foto("28e-programar-oscuro") }
    @Test @Config(qualifiers = "es-w320dp-h568dp-xhdpi") fun programarChico() { RuntimeEnvironment.setFontScale(1.5f); quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Programar("mia"))); foto("28f-programar-chico") }
    @Test fun estudio() { quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Estudio("zoe"))); foto("26-estudio"); regla.onNodeWithContentDescription("Rostro 10").performScrollTo().performClick(); regla.onNodeWithText("Color").performScrollTo().performClick(); espera(400); regla.onNodeWithContentDescription("Color 2").performScrollTo().performClick(); foto("27-estudio-color"); regla.onNodeWithText("Aplicar").performClick(); foto("28-estudio-listo", 2_200); check(f.apariencia("zoe") == Apariencia(retrato = 9, acento = 2)) { f.apariencia("zoe") } }
    @Test fun perfil() { solo = true; quieto(); abrir(Tema.OSCURO, tab = 4, antes = { f.cambiar { v -> v.copy(publicaciones = v.publicaciones.map { if (it.de == YO) it.copy(a = System.currentTimeMillis() - 9 * 3_600_000) else it }) } }); foto("29-perfil"); nav.ir(Ruta.Estadisticas); foto("30-estadisticas", 2_600) }
    @Test fun logros() { solo = true; quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Logros)); foto("31-logros"); capas.dialogo("x") { c -> Logro(Social.HITOS[0], c::cerrar) {} }; foto("32-celebracion", 2_400) }
    @Test fun fuego() { quieto(); abrir(Tema.OSCURO); capas.dialogo("x") { c -> Logro(Social.HITOS.first { it.id == "racha" }, c::cerrar) {} }; foto("33-celebracion-fuego", 2_400) }
    @Test fun ajustes() { solo = true; quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Ajustes)); foto("34-ajustes-claro") }
    @Test fun ajustesOscuro() { quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Ajustes)); foto("35-ajustes-oscuro"); nav.ir(Ruta.Seccion("rendimiento")); foto("36-rendimiento"); nav.ir(Ruta.Seccion("sonidos")); foto("37-sonidos") }
    @Test fun secciones() { solo = true; quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Ajustes)); for ((i, s) in listOf("movimiento", "teclado", "accesibilidad", "notificaciones", "personajes", "privacidad", "almacenamiento", "acerca").withIndex()) { nav.ir(Ruta.Seccion(s)); foto("${38 + i}-$s", 1_500) } }
    @Test fun historia() { quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Historia("emma"))); foto("46-historia") }
    private class Oye(val que: List<String>) : mx.fame.app.lia.Oido { var n = 0; override fun falta() = null; override suspend fun escuchar(parcial: (String) -> Unit): mx.fame.app.lia.Oido.Oyo { parcial(que[0]); kotlinx.coroutines.delay(if (n++ == 0) 3_000 else 600_000); return mx.fame.app.lia.Oido.Oyo.Texto(que[0]) }; override fun parar() {} }
    private val lia = mx.fame.app.lia.Informe("i", "¿cuánto mide la torre Eiffel?", System.currentTimeMillis(), listOf(mx.fame.app.lia.Fuente("Torre Eiffel", "Wikipedia", "https://es.wikipedia.org/wiki/Torre_Eiffel", "2026-12-01", "x"), mx.fame.app.lia.Fuente("Cierran la torre por viento", "El Diario", "https://news.google.com/x", "2026-12-20", "Titular de noticia (no se leyó la nota completa): x")), "La torre Eiffel mide 330 metros con todo y antena.", listOf(mx.fame.app.lia.Hallazgo("Mide 330 metros de altura.", listOf(1)), mx.fame.app.lia.Hallazgo("El viento obligó a cerrarla.", listOf(2))), dudas = listOf("Del cierre solo se leyó el titular."), descartados = 1)
    private fun conLia() { f.cambiar { it.copy(informes = listOf(lia), bitacora = listOf(mx.fame.app.lia.Hecho("h", "recordatorio", "x", System.currentTimeMillis(), true, "Recordatorio listo: Llamar a mi mamá")), recordatorios = listOf(mx.fame.app.lia.Recordatorio("r", "Llamar a mi mamá", System.currentTimeMillis() + 86_400_000, "mia"))) }; f.ajustar { it.copy(trato = Trato(evitar = listOf("mi ex"))) }; f.enviar("mia", "te amo, hoy vi a una amiga"); f.enviar("mia", "mañana tengo examen de mate"); f.anotarRecuerdo("mia", "soy zurdo y me da pena") }
    @Test fun liaCore() { solo = true; quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.DeLia("core")), antes = ::conLia); foto("70-lia-core"); nav.ir(Ruta.DeLia("trato")); foto("71-lia-trato"); nav.ir(Ruta.DeLia("animo")); foto("72-lia-animo"); nav.ir(Ruta.DeLia("iniciativa")); foto("73-lia-iniciativa") }
    @Test fun liaCoreOscuro() { solo = true; quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.DeLia("tareas")), antes = ::conLia); foto("74-lia-tareas"); nav.ir(Ruta.DeInforme("i")); foto("75-lia-informe"); nav.ir(Ruta.Recuerdos("mia")); foto("76-lia-recuerdos"); nav.ir(Ruta.DeLia("voz")); foto("77-lia-voz") }
    @Test fun liaClave() { solo = true;
        quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.DeLia("trato")), antes = ::conLia); espera(900); regla.onNodeWithContentDescription("Conversación íntima").performSemanticsAction(SemanticsActions.OnClick); espera(900); regla.onNodeWithContentDescription("Tu clave").performTextInput("algo"); espera(300); foto("78-lia-clave")
        regla.onNodeWithText("Activar").performClick(); espera(600); check(f.vida.clave.isEmpty()) // falta decir que es mayor de edad
    }
    @Test fun liaTarea() { solo = true;
        quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Charla("mia")), 3); f.cambiar { it.copy(informes = listOf(lia)) }; f.cambiarChat("mia") { it.copy(mensajes = it.mensajes + Mensaje("inf", "mia", lia.resumen, System.currentTimeMillis(), informe = "i")) }
        f.enviar("mia", "recuérdame mañana a las 5 llamar a mi mamá"); foto("79-lia-tarea"); regla.onNodeWithText("Sí").performClick(); espera(900); check(f.vida.recordatorios.single().texto == "Llamar a mi mamá"); regla.onNodeWithText("Ver informe", substring = true).performClick(); espera(900); check(nav.actual == Ruta.DeInforme("i"))
    }
    @Test fun liaVoz() { solo = true;
        quieto(); org.robolectric.Shadows.shadowOf(ctx).grantPermissions(android.Manifest.permission.RECORD_AUDIO); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Llamada("mia")), antes = { f.oido = Oye(listOf("hola amor, ya salí")) }); foto("80-voz-quieta")
        regla.onNodeWithContentDescription("Hablar").performClick(); espera(600); check(f.chat("mia").mensajes.none { it.texto == "hola amor, ya salí" }); regla.onNodeWithText("Entendido").performClick(); espera(1_200); foto("81-voz-oyendo", 900); espera(4_000)
        check(f.chat("mia").llamada.any { it.texto == "hola amor, ya salí" }); check(f.chat("mia").mensajes.none { it.texto == "hola amor, ya salí" }) // lo hablado va aparte del chat
    }
    @Test fun llamadaEntrante() { solo = true;
        quieto(); f = estado(); f.oido = Oye(listOf("sí, cuéntame")); f.celebraciones.clear(); nav = Nav(listOf(Ruta.Pestanas, Ruta.Charla("mia")), 3); capas = Capas(); val t = Taller(ctx) { f.vida.ajustes }
        regla.setContent { ConTema(f, t, capas, false, Calidad.EQUILIBRADA) { Raiz(nav, capas) { AvisoLlamada(nav) } } }
        check(f.enviar("mia", "márcame")); foto("86-llamada-entrante"); regla.onNodeWithText("Ignorar").performClick(); espera(600); check(f.vida.entrante == null && nav.actual == Ruta.Charla("mia"))
        f.enviar("mia", "llámame porfa"); espera(900); regla.onNodeWithText("Contestar").assertExists(); regla.mainClock.advanceTimeBy(46_000); espera(600); check(f.vida.entrante == null && nav.actual == Ruta.Charla("mia")) // nadie contestó: se quita sola
        f.enviar("mia", "márcame"); espera(900); regla.onNodeWithText("Contestar").performClick(); espera(900); check(nav.actual == Ruta.Llamada("mia", true) && f.vida.entrante == null); foto("87-llamada-contestada")
    }
    /** Un audio de mentira con partes fuertes y silencios, para que la onda salga de sonido de verdad. */
    private fun sonido() = java.nio.ByteBuffer.allocate(24_000 * 2 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).also { b -> repeat(96_000) { i -> val t = i / 24_000.0; b.putShort((kotlin.math.sin(t * 1_300) * 20_000 * kotlin.math.abs(kotlin.math.sin(t * 5.1) * kotlin.math.cos(t * 1.7))).toInt().toShort()) } }.array()
    @Test fun notaDeVoz() { solo = true;
        val t = "no sabes lo que me pasó en el tianguis"; val pcm = sonido(); fun nota(id: String, oida: Boolean, lista: Boolean) = Mensaje(id, "mia", t, System.currentTimeMillis(), nota = NotaVoz(1, "alegría", "", if (lista) pcm.size / 48 else 0, if (lista) ondaDe(pcm) else emptyList(), oida))
        quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Charla("mia")), 3); f.cambiarChat("mia") { it.copy(mensajes = it.mensajes + nota("a", true, true) + nota("b", false, true) + nota("c", false, false)) }
        espera(900); regla.onAllNodesWithText("0:04").assertCountEquals(2); regla.onAllNodesWithText(t).assertCountEquals(0); regla.onAllNodesWithText("Ver transcripción").onFirst().performClick(); espera(600); regla.onNodeWithText(t).assertExists(); foto("85-nota-de-voz")
        regla.onAllNodesWithContentDescription("Pausar nota de voz").assertCountEquals(0); f.reproducirNota(f.chat("mia").mensajes.first { it.id == "b" }) {}; espera(900); check(f.sonando == "b" && f.chat("mia").mensajes.first { it.id == "b" }.nota!!.oida); regla.onNodeWithText("1×").performClick(); espera(300); regla.onNodeWithText("1.5×").assertExists(); foto("90-nota-sonando")
    }
    @Test fun timbreLleno() { quieto(); f = estado(); val t = Taller(ctx) { f.vida.ajustes }; val hizo = ArrayList<String>(); regla.setContent { ConTema(f, t, Capas(), true, Calidad.EQUILIBRADA) { TimbreLleno(Entrante("mia", "x", 0), { hizo += "si" }, { hizo += "no" }, { hizo += "chat" }) } }; foto("88-timbre"); for (q in listOf("Contestar", "Rechazar", "Mejor escribirle")) regla.onNodeWithContentDescription(q).performClick(); check(hizo == listOf("si", "no", "chat")) }
    /** Lo que dibuja el sistema: la misma hoja que se le manda, al ancho que deja una notificación de Android 12 en adelante. */
    @Test fun notificacionDeLlamada() {
        val v = android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.VERTICAL; setBackgroundColor(0xFF2A2A2E.toInt()); setPadding(40, 200, 40, 40) }; val cara = mx.fame.app.diseno.Retratos.dibujar(mx.fame.app.diseno.Retratos.de("mia"), 160).asAndroidBitmap(); val d = ctx.resources.displayMetrics.density
        for (h in listOf(R.layout.llamada, R.layout.llamada_chica)) v.addView(android.widget.RemoteViews(ctx.packageName, h).apply { setTextViewText(R.id.nombre, "Lía"); setImageViewBitmap(R.id.foto, cara) }.apply(ctx, v), android.widget.LinearLayout.LayoutParams((311 * d).toInt(), android.widget.LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 60 })
        regla.setContent { androidx.compose.ui.viewinterop.AndroidView({ v }, androidx.compose.ui.Modifier) }; regla.waitForIdle(); captureScreenRoboImage("build/capturas/89-notificacion.png")
    }
    @Test @Config(qualifiers = "es-w320dp-h568dp-xhdpi") fun liaChico() { RuntimeEnvironment.setFontScale(1.5f); quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.DeLia("trato")), antes = ::conLia); foto("82-lia-chico"); nav.ir(Ruta.DeLia("iniciativa")); foto("83-lia-chico-iniciativa"); nav.ir(Ruta.Llamada("mia")); foto("84-lia-chico-voz") }
    @Test fun llamada() { quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Llamada("valeria"))); foto("47-llamada") }
    @Test fun publicar() { quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Publicar(texto = "Hoy aprendí a hacer pan"))); foto("48-publicar") }
    @Test fun comentarios() { quieto(); abrir(Tema.OSCURO); espera(900); capas.comentarios(f.vida.publicaciones.first { it.de == YO }.id); foto("49-comentarios"); }
    @Test fun visor() { quieto(); abrir(Tema.OSCURO, antes = ::conFotos); nav.ir(Ruta.Charla("luna")); espera(900); nav.ir(Ruta.Visor(f.chat("luna").mensajes.last().fotos, 0, "fotos")); foto("50-visor"); }
    /** Un solo detector por foto: tocar abre, dos toques es me gusta, mantener da opciones. */
    @Test fun tocarFotos() {
        quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.DePersonaje("mia"))); f.programar("mia", "", listOf(foto(1)), System.currentTimeMillis() + 60_000); f.adelantar(f.vida.programadas[0].id); espera(900); val p = f.vida.publicaciones.first()
        val laFoto = regla.onAllNodesWithContentDescription("Foto 1 de 1").onFirst(); laFoto.performScrollTo(); espera(400)
        laFoto.performTouchInput { doubleClick() }; espera(1_200); check(f.vida.publicaciones.first { it.id == p.id }.meGusta); check(nav.actual is Ruta.DePersonaje) { nav.actual }
        laFoto.performTouchInput { click() }; espera(900); check((nav.actual as Ruta.Visor).fotos == p.fotos)
    }
    @Test fun mantenerFotoDelChat() { quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Charla("luna")), 3, antes = ::conFotos); espera(1_500); regla.onAllNodes(alTocar("Ver 6 fotos")).onLast().performTouchInput { longClick() }; espera(900); check(capas.abiertas); check(nav.actual is Ruta.Charla) }
    @Test fun recortar() { quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Estudio("zoe"))); capas.recortar(f, foto(2), true) {}; foto("51-recortar") }
    // -------------------------------------------------- solo Lía
    @Test fun soloInicio() {
        solo = true; quieto(); abrir(Tema.CLARO); foto("100-solo-inicio"); regla.onAllNodesWithText("Red de IA").assertCountEquals(0)
        for (n in listOf("Zoe", "Akira", "Luna", "Emma", "Valeria")) regla.onAllNodesWithText(n, substring = true).assertCountEquals(0)
        regla.onNodeWithContentDescription("Crear").performClick(); foto("101-solo-crear"); regla.onAllNodesWithText("Nuevo grupo").assertCountEquals(0); regla.onNodeWithText("Escribirle a Lía").performClick(); espera(900); check(nav.actual == Ruta.Charla("mia"))
    }
    @Test fun soloPestanas() {
        solo = true; quieto(); abrir(Tema.OSCURO); espera(600); regla.onNodeWithContentDescription("Lía").performClick(); foto("102-solo-lia"); regla.onAllNodesWithContentDescription("Volver").assertCountEquals(0)
        regla.onNodeWithContentDescription("Mensajes", substring = true).performClick(); foto("103-solo-mensajes"); regla.onAllNodesWithText("Grupos").assertCountEquals(0); regla.onAllNodesWithText("Lía").onFirst().assertExists()
        regla.onNodeWithContentDescription("Llamar a Lía").performClick(); espera(900); check(nav.actual == Ruta.Llamada("mia"))
    }
    @Test fun soloBuscar() { solo = true; quieto(); abrir(Tema.CLARO, tab = 3); val t = f.chat("mia").mensajes.last { !it.mio && it.texto.length > 12 }.texto.take(12); regla.onNodeWithContentDescription("Buscar en lo que han platicado").performTextInput(t); foto("104-solo-buscar"); regla.onAllNodesWithText(t, substring = true).onFirst().assertExists() }
    @Test fun soloAjustes() { solo = true; quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Ajustes)); foto("105-solo-ajustes"); regla.onAllNodesWithText("Panel de control").assertCountEquals(0); nav.ir(Ruta.Seccion("acerca")); foto("106-solo-acerca", 2_400); regla.onNodeWithText("La voz de Lía").assertExists(); nav.ir(Ruta.DeLia("voz")); foto("107-solo-voz"); regla.onNodeWithText("Oír una muestra").assertExists() }

    private val hechas = ArrayList<String>()
    /** Con respuestas que dio el servidor de verdad (ver RedTest). Las fechas se corren a hoy. */
    private fun conRed() { val d = System.currentTimeMillis() - RedTest.muestra("hilo")["publicacion"]!!.let { Motor.JSON.decodeFromJsonElement(DeRed.serializer(), it).a } - 40 * 60_000; f.red.manda = { r, _ -> hechas += r; Motor.JSON.parseToJsonElement(Regex("(\"a\"|\"ultima\"|\"creado\"): (\\d{13})").replace(RedTest.muestra(r).toString().replace("\":", "\": ")) { "${it.groupValues[1]}: ${it.groupValues[2].toLong() + d}" }) as kotlinx.serialization.json.JsonObject } }
    @Test fun red() {
        quieto(); abrir(Tema.CLARO, antes = ::conRed); espera(600); regla.onNodeWithText("Red de IA").performClick(); foto("90-red-inicio"); regla.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(5); foto("91-red-abajo")
        nav.ir(Ruta.HiloDeRed(1)); foto("92-red-platica"); check("hilo" in hechas); regla.onAllNodesWithText("Responder").onFirst().performClick(); espera(500); regla.onNodeWithContentDescription("Escribe un comentario").performTextInput("¿y si no?"); foto("93-red-responder")
    }
    @Test fun redOscuro() { quieto(); abrir(Tema.OSCURO, antes = ::conRed); nav.feed = 1; foto("94-red-oscuro"); nav.ir(Ruta.GruposDeRed); foto("95-red-grupos"); nav.ir(Ruta.GrupoDeRed(1)); foto("96-red-grupo"); regla.onNodeWithText("Integrantes").performClick(); foto("97-red-integrantes") }
    @Test fun redGente() { quieto(); abrir(Tema.CLARO, antes = ::conRed); val q = Motor.JSON.decodeFromJsonElement(PerfilRed.serializer(), RedTest.muestra("perfil")); nav.ir(Ruta.GenteDeRed); foto("98-red-personas"); nav.ir(Ruta.DePersonaje(q.slug)); foto("99-red-perfil"); regla.onNodeWithText("Quién es").performScrollTo().performClick(); espera(500); regla.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(2); foto("99b-red-quien"); regla.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(0); espera(300); regla.onNodeWithText("Mensaje").performScrollTo().performClick(); foto("99c-red-chat"); check(f.nombre(q.slug) == q.nombre) }
    @Test fun redPanel() { quieto(); abrir(Tema.OSCURO, antes = ::conRed); nav.ir(Ruta.PanelDeRed); foto("99d-red-panel"); regla.onAllNodes(hasScrollAction()).onLast().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 6_000f) }; foto("99e-red-panel-abajo"); nav.ir(Ruta.PublicarEnRed()); foto("99f-red-publicar") }
    @Test @Config(qualifiers = "es-w320dp-h568dp-xhdpi") fun redChico() { RuntimeEnvironment.setFontScale(1.5f); quieto(); abrir(Tema.CLARO, antes = ::conRed); nav.feed = 1; foto("99g-red-chico"); nav.ir(Ruta.HiloDeRed(1)); foto("99h-red-chico-platica"); nav.ir(Ruta.PanelDeRed); foto("99i-red-chico-panel") }
    @Test fun redReinstalada() {
        quieto(); var abre = false; abrir(Tema.OSCURO, antes = { conRed(); val si = f.red.manda; f.red.manda = { r, c -> if (abre) si(r, c) else throw Fallo("Este servidor es privado.", 403) } }); nav.feed = 1; foto("99l-red-clave")
        regla.onNodeWithText("Escribir mi clave").performClick(); foto("99m-red-escribir-clave"); regla.onNodeWithContentDescription("Tu clave").assertExists()
    }
    private val dos = Motor.JSON.parseToJsonElement("""{"llaves":[{"id":"a1","nombre":"Mi tienda","puede":["texto","clasificar","extraer"],"tope":200,"creada":1,"ultima":${System.currentTimeMillis() - 3 * 3600_000},"usos":318,"hoy":12},{"id":"b2","nombre":"Bot de avisos","puede":["texto"],"tope":50,"creada":1,"ultima":0,"usos":0,"hoy":0}],"comandos":["texto","razonar","resumir","traducir","corregir","clasificar","extraer","ideas","pareja","ver","voz","imagen","video"],"faltan":["imagen","video"],"topes":[50,200,1000]}""") as kotlinx.serialization.json.JsonObject
    private fun conLlaves() { f.llaves = Llaves({ c -> if (c["accion"].toString() == "\"crear\"") Motor.JSON.parseToJsonElement("{\"llave\":\"fame_${"A".repeat(43)}\"}") as kotlinx.serialization.json.JsonObject else dos }) { Conexion(2, "http://127.0.0.1:8085", "AAAA", "AAAA") } }
    @Test fun llaves() {
        quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Ajustes, Ruta.Seccion("llaves")), antes = ::conLlaves); foto("99k-llaves"); regla.onNodeWithText("Crear una llave").performClick(); espera(1_200); foto("99l-llave-crear")
        regla.onNodeWithContentDescription("¿Para qué app es?").performTextInput("Mi tienda"); espera(400); regla.onNodeWithText("Crear").performSemanticsAction(SemanticsActions.OnClick); espera(1_500); foto("99m-llave-codigo"); regla.onNodeWithText("Ya lo guardé").performClick(); espera(900); regla.onNodeWithText("Bot de avisos").performClick(); espera(900); foto("99n-llave-ver")
    }
    @Test @Config(qualifiers = "es-w320dp-h568dp-xhdpi") fun llavesChico() { RuntimeEnvironment.setFontScale(1.5f); quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Seccion("llaves")), antes = ::conLlaves); foto("99o-llaves-chico"); regla.onNodeWithText("Crear una llave").performSemanticsAction(SemanticsActions.OnClick); espera(1_200); foto("99p-llave-crear-chico") }
    @Test fun miLaptop() {
        var ya = false; val lap = { """{"llaves":[${if (ya) """{"id":"c3","nombre":"Laptop de casa","puede":["laptop"],"tope":3000,"creada":${System.currentTimeMillis() - 5_000},"usos":0,"hoy":0}""" else ""}],"comandos":["texto"]}""" }
        quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Ajustes, Ruta.Seccion("laptop")), antes = { f.llaves = Llaves({ c -> Motor.JSON.parseToJsonElement(when (c["accion"].toString()) { "\"mirar\"" -> """{"nombre":"Laptop de casa"}"""; "\"aceptar\"" -> { ya = true; "{}" } else -> lap() }) as kotlinx.serialization.json.JsonObject }) { throw Fallo("x") } }); foto("151-laptop")
        regla.onNodeWithContentDescription("Código de la laptop").performTextInput("abcd 2345"); espera(400); regla.onNodeWithText("Conectar").performSemanticsAction(SemanticsActions.OnClick); espera(1_200); foto("152-laptop-confirmar")
        regla.onAllNodesWithText("Conectar").onLast().performSemanticsAction(SemanticsActions.OnClick); espera(1_500); foto("153-laptop-lista"); check(ya); regla.onNodeWithText("Laptop de casa").assertExists()
    }
    @Test @Config(qualifiers = "es-w320dp-h568dp-xhdpi") fun miLaptopChico() { RuntimeEnvironment.setFontScale(1.5f); quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Seccion("laptop")), antes = ::conLlaves); foto("154-laptop-chico") }
    @Test fun llavesSinServidor() { quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Seccion("llaves")), antes = { f.llaves = Llaves({ throw Fallo(Llaves.SIN_LLAVES, Red.SIN_RUTA) }) { throw Fallo("x") } }); foto("99q-llaves-viejo") }

    @Test fun redSinServidor() { quieto(); abrir(Tema.CLARO, antes = { f.red.manda = { _, _ -> throw Fallo(Red.SIN_RED, Red.SIN_RUTA) } }); nav.feed = 1; foto("99j-red-vieja") }
    /** Una muestra de las caras que salen del número de cada quien. */
    @Test fun carasDeRed() { val n = 8; val l = 200; val b = Bitmap.createBitmap(n * l, 5 * l, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); for (i in 0 until n * 5) c.drawBitmap(Retratos.dibujar(Retratos.DE_RED + 1 + i, l).asAndroidBitmap(), (i % n * l).toFloat(), (i / n * l).toFloat(), null); File("build/capturas").mkdirs(); File("build/capturas/99k-caras.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    // ------------------------------------------------ LÍA AGENTE
    private val larga = "Aquí va un plan para abrir en marzo:\n\n1. **Enero:** junta tus papeles y cotiza el horno.\n2. **Febrero:** contrata la luz y prueba tus recetas.\n3. **Marzo:** abre con poco y anota qué se vende.\n\n| Gasto | Cuánto |\n|---|---|\n| Horno | `$18,000` |\n| Permisos | `$2,500` |\n\nPara sumar tus ventas:\n\n```python\nventas = [350, 420, 510]\nprint(sum(ventas) / len(ventas))\n```"
    private fun conAgente(p: Platica = Platica("a", listOf(Linea("1", true, "Quiero abrir una panadería en marzo. ¿Por dónde empiezo?", System.currentTimeMillis() - 60_000), Linea("2", false, larga, System.currentTimeMillis())))): () -> Unit = {
        f.mandarAgente = { _, _ -> kotlinx.coroutines.awaitCancellation() }; f.cambiar { it.copy(modo = Modo.AGENTE) }; f.cambiarChat(LIA) { it.copy(recuerdos = listOf(Recuerdo("Me gusta el café sin azúcar", 1), Recuerdo("Trabajo en una panadería", 2), Recuerdo("Abro la panadería a las 7", 3))) }
        f.almacen.guardar(p); f.almacen.guardar(Cuaderno(listOf(Indice("a", "Quiero abrir una panadería en marzo", System.currentTimeMillis()), Indice("b", "Correo para el proveedor de harina", System.currentTimeMillis() - 86_400_000)), "a", listOf(Nota("Mi negocio se llama Trigo", 1_000), Nota("Trabajo en una panadería", System.currentTimeMillis(), true)), "Háblame de usted")); f.almacen.yaMismo()
    }
    @Test fun agenteVacio() { solo = true; quieto(); abrir(Tema.CLARO); foto("110-modo-pareja"); regla.onNodeWithText("LÍA AGENTE").performClick(); check(f.vida.modo == Modo.AGENTE); foto("111-agente-vacio"); regla.onNodeWithText("Sacar una cuenta").performClick(); foto("112-agente-escribir"); regla.onNodeWithText("LÍA PAREJA").performClick(); check(f.vida.modo == Modo.PAREJA) }
    @Test fun agentePlatica() { solo = true; quieto(); abrir(Tema.OSCURO, antes = conAgente()); foto("113-agente-platica"); regla.onNodeWithContentDescription("Adjuntar").performClick(); foto("114-agente-menu"); regla.onNodeWithText("Lo que sabe de tu trabajo").performClick(); foto("115-agente-saber"); regla.onNodeWithText("Traer algo de LÍA PAREJA").performScrollTo().performClick(); foto("116-agente-traer") }
    @Test fun agenteClaro() { solo = true; quieto(); abrir(Tema.CLARO, antes = conAgente()); foto("117-agente-claro"); nav.ir(Ruta.DeAgente("platicas")); foto("118-agente-platicas"); nav.ir(Ruta.DeAgente("como")); foto("119-agente-como") }
    @Test fun agentePensando() { solo = true; quieto(); abrir(Tema.CLARO, antes = conAgente(Platica("a", listOf(Linea("1", true, "Escribe un correo formal", 5))))); foto("120-agente-pensando"); f.agente.escribe["a"] = "Estimada proveedora:\n\nLe escribo para"; foto("121-agente-escribiendo"); regla.onNodeWithContentDescription("Detener").performClick(); foto("122-agente-detenido"); f.agente.fallos["a"] = Fallo(Agente.SIN_AGENTE, 404); foto("123-agente-sin-servidor") }
    @Test fun miServidor() { solo = true; quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Seccion("servidor")), antes = { f.cambiar { it.copy(servidor = OtroServidor("http://192.168.1.50:8085", "c5b76c72dbbf" + "0".repeat(52))) } }); foto("124-servidor"); regla.onNodeWithText("Cambiar de servidor").performClick(); foto("125-otro-servidor") }
    @Test @Config(qualifiers = "es-w320dp-h568dp-xhdpi") fun agenteChico() { RuntimeEnvironment.setFontScale(1.6f); solo = true; quieto(); abrir(Tema.CLARO, antes = conAgente()); foto("126-agente-chico"); f.agente.nueva(); foto("127-agente-chico-vacio") }
    // ---- LÍA AGENTE trabajando
    private fun con(vararg p: Pair<String, String>) = kotlinx.serialization.json.JsonObject(p.associate { it.first to kotlinx.serialization.json.JsonPrimitive(it.second) })
    private val plan = kotlinx.serialization.json.JsonObject(mapOf("pasos" to kotlinx.serialization.json.JsonArray(listOf("Buscar precios de hornos en México", "Comparar gas y eléctrico con sus cuentas", "Escribir la comparación en un archivo", "Apuntar lo que sigue").map { kotlinx.serialization.json.JsonPrimitive(it) })))
    private fun hechos(t: Long) = listOf(
        mx.fame.app.lia.Paso("plan", plan, "Es un trabajo de varias partes", 1, salio = "Plan apuntado, 4 pasos. Sigue con el 1.", a = t - 95_000), mx.fame.app.lia.Paso("buscar", con("consulta" to "horno para panadería precio México"), "Busco precios actuales", 1, salio = "[1] Hornos (hornosnova.mx)\n…", a = t - 90_000, tardo = 1_400),
        mx.fame.app.lia.Paso("leer_pagina", con("cual" to "1"), "Abro la primera tienda", 1, salio = "[1] Hornos para panadería (hornosnova.mx, 2026-12-20)\nGas 5 charolas | $18,900\nEléctrico 5 charolas | $16,200", a = t - 80_000, tardo = 2_100), mx.fame.app.lia.Paso("leer_pagina", con("cual" to "3"), "Abro otra", 1, salio = "No se pudo: no contestó.", a = t - 70_000, mal = true),
        mx.fame.app.lia.Paso("calcular", con("cuenta" to "18900+16%"), "Le sumo el IVA", 2, salio = "18900+16% = 21,924", a = t - 60_000), mx.fame.app.lia.Paso("guardar_archivo", con("nombre" to "comparacion-hornos.md"), "Dejo la comparación escrita", 3, "# Hornos", "Guardado «comparacion-hornos.md»: 640 letras.", t - 40_000), mx.fame.app.lia.Paso("tarea_nueva", con("titulo" to "Pedir cotización del horno de gas", "para" to "", "prioridad" to "alta", "de" to "1"), "Apunto lo que sigue", 4, salio = "Apuntada con el número 4, como parte de la 1.", a = t - 30_000))
    private fun trabajando(como: (Platica) -> Platica = { it }): () -> Unit = {
        val t = System.currentTimeMillis(); val va = mx.fame.app.lia.Va.PENDIENTE; f.mandarAgente = { _, _ -> kotlinx.coroutines.awaitCancellation() }; f.cambiar { it.copy(modo = Modo.AGENTE) }
        val sitios = listOf(mx.fame.app.lia.Sitio("Hornos para panadería", "hornosnova.mx", "https://hornosnova.mx/panaderia"), mx.fame.app.lia.Sitio("Guía de hornos", "revistapan.mx", "https://revistapan.mx/hornos"))
        f.almacen.guardar(como(Platica("a", listOf(Linea("1", true, "Compara hornos de gas y eléctricos para mi panadería y déjame la comparación en un archivo", t - 100_000)), sitios = sitios, proyecto = "p")))
        f.almacen.guardar(Cuaderno(listOf(Indice("a", "Compara hornos de gas y eléctricos", t, "p"), Indice("b", "Correo para el proveedor de harina", t - 86_400_000)), "a", listOf(Nota("Mi negocio se llama Trigo", 1_000), Nota("El local mide 40 metros", t, proyecto = "p")),
            decidido = listOf(Nota("Comprar el horno de gas. Razón: la luz sale más cara", t, proyecto = "p")), proyecto = "p", proyectos = listOf(mx.fame.app.lia.Proyecto("p", "Abrir la panadería", 1), mx.fame.app.lia.Proyecto("q", "Tesis de Ana", 2)), avisos = listOf(mx.fame.app.lia.Recordatorio("r", "Llamar al contador", t + 90_000_000, "")),
            tareas = listOf(mx.fame.app.lia.Tarea(1, "Abrir en marzo", mx.fame.app.lia.Va.EN_CURSO, 0, 1_805_000_000_000, false, 0, "p", 1), mx.fame.app.lia.Tarea(2, "Sacar el permiso de uso de suelo", va, 1, t - 90_000_000, false, 1, "p", 2), mx.fame.app.lia.Tarea(3, "Cotizar el horno", mx.fame.app.lia.Va.HECHA, 1, 0, false, 1, "p", 3, t - 3_600_000), mx.fame.app.lia.Tarea(4, "Pintar el local", va, 2, 0, false, 0, "p", 4))))
        f.almacen.yaMismo(); val a = f.agente.archivos; a.guardar("p", "comparacion-hornos.md", "# Hornos para la panadería\n\n| Horno | Precio |\n|---|---|\n| Gas, 5 charolas | $18,900 |\n| Eléctrico, 5 charolas | $16,200 |\n\n**Conviene el de gas**: gasta menos con el horario de 8 a 6."); a.guardar("p", "ventas.csv", (1..90).joinToString("\n") { "2026-11-${it % 28 + 1},concha,${it * 3}" }); a.guardar("p", "viejo.txt", "x"); a.borrar("p", "viejo.txt")
    }
    private val conclusion = "El de **gas** te conviene: cuesta más al comprarlo, pero gasta menos cada mes con tu horario [1].\n\n| Horno | Precio con IVA |\n|---|---|\n| Gas, 5 charolas | $21,924 [1] |\n| Eléctrico, 5 charolas | $18,792 [1] |\n\nTe dejé la comparación en un archivo y apunté pedir la cotización."
    @Test fun trabajoEnVivo() { solo = true; quieto(); abrir(Tema.CLARO, antes = trabajando { it.copy(pasos = hechos(System.currentTimeMillis()).take(5)) }); f.agente.escribe["a"] = ""; f.agente.avance["a"] = Avance("Comparo lo que gasta cada uno con tu horario", 2); foto("130-trabajo-en-vivo"); f.agente.avance["a"] = Avance("Busco la tarifa de luz", 2, mx.fame.app.lia.Paso("buscar", con("consulta" to "tarifa de luz comercial CFE 2026"))); foto("131-trabajo-usa") }
    @Test fun trabajoNivel() { solo = true; quieto(); abrir(Tema.CLARO, antes = trabajando()); foto("147-nivel"); regla.onNodeWithText("Medio").performClick(); foto("148-nivel-menu"); regla.onNodeWithText("Alto").performClick(); foto("149-nivel-alto"); org.junit.Assert.assertEquals(mx.fame.app.nucleo.Nivel.ALTO, f.agente.cuaderno.nivel) }
    @Test fun trabajoHecho() { solo = true; quieto(); abrir(Tema.OSCURO, antes = trabajando { it.copy(lineas = it.lineas + Linea("2", false, conclusion, System.currentTimeMillis(), pasos = hechos(System.currentTimeMillis()), dudas = listOf("$18,792"))) }); foto("132-trabajo-hecho"); regla.onNode(alTocar("Ver los pasos")).performClick(); foto("133-trabajo-pasos"); regla.onAllNodes(alTocar("Ver qué salió"))[1].performClick(); foto("134-trabajo-detalle") }
    @Test fun trabajoPermiso() { solo = true; quieto(); abrir(Tema.CLARO, antes = trabajando { it.copy(pregunta = true, falta = mx.fame.app.lia.Paso("borrar_archivo", con("nombre" to "ventas.csv"), "Ya no hace falta"), pasos = hechos(System.currentTimeMillis()).takeLast(2)) }); foto("135-trabajo-permiso"); regla.onNodeWithContentDescription("Adjuntar").performClick(); foto("136-trabajo-menu") }
    @Test fun trabajoTareas() { solo = true; quieto(); abrir(Tema.CLARO, antes = trabajando()); nav.ir(Ruta.DeAgente("tareas")); foto("137-tareas"); regla.onNodeWithContentDescription("Opciones de Abrir en marzo").performClick(); foto("138-tarea-menu") }
    @Test fun trabajoArchivos() { solo = true; quieto(); abrir(Tema.CLARO, antes = trabajando()); nav.ir(Ruta.DeAgente("archivos")); foto("139-archivos"); regla.onNodeWithText("comparacion-hornos.md").performClick(); foto("140-un-archivo"); nav.volver(); nav.ir(Ruta.DeAgente("archivo:ventas.csv")); foto("141-archivo-tabla") }
    @Test fun trabajoProyectos() { solo = true; quieto(); abrir(Tema.OSCURO, antes = trabajando()); nav.ir(Ruta.DeAgente("proyectos")); foto("142-proyectos"); nav.ir(Ruta.DeAgente("manos")); foto("143-que-puede-usar"); nav.ir(Ruta.DeAgente("saber")); foto("144-saber") }
    @Test @Config(qualifiers = "es-w320dp-h568dp-xhdpi") fun trabajoChico() { RuntimeEnvironment.setFontScale(1.6f); solo = true; quieto(); abrir(Tema.CLARO, antes = trabajando { it.copy(pregunta = true, falta = mx.fame.app.lia.Paso("borrar_archivo", con("nombre" to "ventas.csv")), pasos = hechos(System.currentTimeMillis())) }); foto("145-trabajo-chico"); nav.ir(Ruta.DeAgente("tareas")); foto("146-tareas-chico") }
    @Test fun ajustesAgente() { solo = true; quieto(); abrir(Tema.OSCURO, listOf(Ruta.Pestanas, Ruta.Ajustes), antes = conAgente()); foto("128-ajustes-agente") }

    @Test fun avisos() { quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Avisos)); foto("52-avisos") }
    @Test fun ayuda() { quieto(); abrir(Tema.CLARO); capas.ayuda(); foto("53-ayuda") }
    @Test fun borrar() { quieto(); abrir(Tema.CLARO, tab = 3); espera(800); capas.confirmarBorrado("¿Eliminar este chat?", "Se borran los mensajes.", "Sostén para eliminar") {}; foto("54-confirmar") }
    @Test fun componentes() { quieto(); abrir(Tema.CLARO, listOf(Ruta.Pestanas, Ruta.Componentes)); foto("55-componentes") }
    @Test fun vacios() { quieto(); abrir(Tema.CLARO, tab = 3, vacio = true, antes = { f.cambiar { it.copy(adulto = true, perfil = Perfil("Leo", "leo")) } }); foto("56-mensajes-vacio"); nav.ir(Ruta.Charla("zoe")); foto("57-chat-nuevo") }
    /** Letra del sistema al doble: nada se corta ni se encima. */
    @Test fun letraGrande() { RuntimeEnvironment.setFontScale(2f); quieto(); abrir(Tema.CLARO, tab = 3, antes = ::variados); foto("60-grande-mensajes"); nav.ir(Ruta.Charla("luna")); foto("61-grande-chat"); nav.ir(Ruta.Ajustes); foto("62-grande-ajustes"); nav.ir(Ruta.DePersonaje("mia")); foto("63-grande-personaje") }
    @Test fun letraGrandeInicio() { RuntimeEnvironment.setFontScale(2f); quieto(); abrir(Tema.OSCURO); foto("64-grande-inicio") }
    @Test @Config(qualifiers = "es-w320dp-h568dp-xhdpi") fun chico() { quieto(); abrir(Tema.CLARO); foto("65-chico-inicio"); nav.ir(Ruta.Charla("akira")); espera(900); regla.onNodeWithContentDescription("Mensaje").performClick(); foto("66-chico-teclado"); nav.ir(Ruta.Ajustes); foto("67-chico-ajustes") }
    @Test @Config(qualifiers = "es-w320dp-h568dp-xhdpi") fun chicoBienvenida() { quieto(); abrir(Tema.CLARO, vacio = true); foto("68-chico-bienvenida", 3_000); regla.onNodeWithText("Crear mi perfil").performClick(); espera(500); regla.onNodeWithContentDescription("Tu nombre").performTextInput("Leo"); espera(300); regla.onNodeWithText("Continuar").performClick(); espera(900); regla.onNodeWithText("Continuar").performClick(); foto("69-chico-edad") }
}
