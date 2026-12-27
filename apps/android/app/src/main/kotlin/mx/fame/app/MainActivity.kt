package mx.fame.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Chat
import mx.fame.app.nucleo.Mensaje
import mx.fame.app.nucleo.Modo
import mx.fame.app.nucleo.Motor
import mx.fame.app.nucleo.Tema
import mx.fame.app.pantallas.AvisoLlamada
import mx.fame.app.pantallas.ConTema
import mx.fame.app.pantallas.Nav
import mx.fame.app.pantallas.Raiz
import mx.fame.app.pantallas.Ruta

class MainActivity : ComponentActivity() {
    private val f get() = (application as App).fame
    private val nav = Nav()
    private lateinit var taller: Taller
    private val campana by lazy { Campana(this) }
    private val pideAvisos = registerForActivityResult(RequestPermission()) { si -> if (!si) f.ajustar { it.copy(notificaciones = false) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        taller = Taller(this) { f.vida.ajustes }
        if (!f.vida.importado) importarAnterior()
        abrirDe(intent)
        val fluidez = Fluidez(window) { f.vida.ajustes }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { (application as App).publicar(); f.reintentarSolo(); f.grabarPendientes(); f.atenderPublicaciones(); f.escribirPrimero(); f.escribirFan(); f.llamarDeLaNada(); delay(20_000) } } }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { if (f.vida.adulto && !f.soloLia) f.red.escuchar({ f.vida.redVisto }) { l -> val n = f.recibir(l); if (n.isNotEmpty() && f.vida.ajustes.avisosDeRed && n.any { it.tipo != "publicó" }) taller.sonar(Sonido.AVISO) } } }
        setContent {
            val sistema = isSystemInDarkTheme(); val a = f.vida.ajustes
            val oscuro = when (a.tema) { Tema.SISTEMA -> sistema; Tema.CLARO -> false; Tema.OSCURO -> true }
            val capas = remember { Capas() }
            val claroArriba = oscuro && f.vida.adulto || nav.actual is Ruta.Historia || nav.actual is Ruta.Visor
            LaunchedEffect(claroArriba, oscuro, f.vida.adulto) { val t = android.graphics.Color.TRANSPARENT; val e = if (claroArriba) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t); enableEdgeToEdge(e, if (oscuro || !f.vida.adulto) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)); if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false }
            val quieto = remember { Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            LaunchedEffect(f.vida.perfil.desde, f.chats.size, f.vida.entrante?.token) { if (Build.VERSION.SDK_INT >= 33 && (f.vida.entrante != null || f.chats.values.any { c -> c.mensajes.any { !it.mio && !it.esAviso } }) && f.vida.ajustes.notificaciones && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) pideAvisos.launch(Manifest.permission.POST_NOTIFICATIONS) }
            ConTema(f, taller, capas, sistema, fluidez.enUso(a.calidad), quieto) {
                val e = f.vida.entrante
                DisposableEffect(e?.token) {
                    val o = LifecycleEventObserver { _, que -> if (que == Lifecycle.Event.ON_RESUME && e != null && !f.chat(e.personaje).silenciado) campana.sonar() else if (que == Lifecycle.Event.ON_PAUSE) campana.callar() }
                    lifecycle.addObserver(o); onDispose { lifecycle.removeObserver(o); campana.callar() }
                }
                Raiz(nav, capas) { AvisoLlamada(nav); if (a.medidor) Texto(fluidez.texto, Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(8.dp).background(Color.Black.copy(alpha = .7f), CircleShape).padding(10.dp, 4.dp), Letra.cifras(Letra.micro), Color.White) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); abrirDe(intent) }
    private fun abrirDe(i: Intent) {
        i.getStringExtra("contestar")?.let { token ->
            i.removeExtra("contestar")
            f.resolver(token, true)?.let { id -> nav.aTab(3); nav.ir(Ruta.Charla(id)); nav.ir(Ruta.Llamada(id, true)) }
            return
        }
        i.getStringExtra("agente")?.let { id -> i.removeExtra("agente"); f.usar(Modo.AGENTE); nav.aTab(0); f.agente.abrir(id); return }
        i.getStringExtra("chat")?.let { id -> i.removeExtra("chat"); if (id in f.chats) { f.usar(Modo.PAREJA); nav.aTab(3); nav.ir(Ruta.Charla(id)) } }; i.getLongExtra("hilo", 0).let { n -> if (n > 0) { i.removeExtra("hilo"); nav.ir(Ruta.HiloDeRed(n)) } }; i.getStringExtra("perfil")?.let { s -> i.removeExtra("perfil"); if (f.personajes.any { it.slug == s }) { f.usar(Modo.PAREJA); nav.ir(Ruta.DePersonaje(s)) } } }
    override fun onStart() { super.onStart(); (application as App).enPantalla = ::llego; Notis.llamada(this, f, null); f.ahora = System.currentTimeMillis(); (nav.actual as? Ruta.Charla)?.let { f.abrir(it.id) } }
    override fun onStop() { super.onStop(); f.pararNota(); (application as App).enPantalla = null; f.vida.entrante?.let { Notis.llamada(this, f, it) }; f.abierto = null; f.almacen.yaMismo(); if (f.sinContestar().isNotEmpty() || f.vida.modo == Modo.AGENTE && f.agente.ocupado) Ronda.pronto(this) }
    override fun onDestroy() { super.onDestroy(); taller.soltar() }

    /** Con la app a la vista basta un sonido; si no, lo cuenta [Notis]. */
    private fun llego(c: Chat, m: Mensaje) { if (!c.silenciado) { val aqui = f.abierto == c.id; taller.sonar(if (aqui) Sonido.RECIBIR else Sonido.AVISO); taller.vibrar(if (aqui) Toque.LIGERO else Toque.ALERTA) } }

    /** La versión 0.4 guardaba los chats en el navegador interno. Se leen una vez, sin red, y se copian. */
    @SuppressLint("SetJavaScriptEnabled")
    private fun importarAnterior() {
        if (!java.io.File(applicationInfo.dataDir, "app_webview").exists()) { f.cambiar { it.copy(importado = true) }; return }
        val w = runCatching { WebView(this) }.getOrNull() ?: return
        w.settings.apply { javaScriptEnabled = true; domStorageEnabled = true; blockNetworkLoads = true; allowFileAccess = true }
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView, url: String) = v.evaluateJavascript("JSON.stringify(Object.fromEntries(Object.entries(localStorage)))") { r ->
                runCatching { val t = Motor.JSON.parseToJsonElement(r).jsonPrimitive.content; f.importar(Motor.JSON.parseToJsonElement(t).jsonObject.mapValues { it.value.jsonPrimitive.content }) }
                v.destroy()
            }
        }
        w.loadUrl("file:///android_asset/anterior/index.html")
    }
}
