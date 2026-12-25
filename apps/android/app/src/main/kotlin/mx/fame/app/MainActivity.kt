package mx.fame.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mx.fame.app.diseno.*
import mx.fame.app.nucleo.Chat
import mx.fame.app.nucleo.Mensaje
import mx.fame.app.nucleo.Motor
import mx.fame.app.nucleo.Tema
import mx.fame.app.pantallas.Nav
import mx.fame.app.pantallas.Raiz
import mx.fame.app.pantallas.ConTema
import mx.fame.app.pantallas.Ruta

class MainActivity : ComponentActivity() {
    private val f get() = (application as App).fame
    private val nav = Nav()
    private lateinit var taller: Taller
    private var visible = false
    private val pideAvisos = registerForActivityResult(RequestPermission()) { si -> if (!si) f.ajustar { it.copy(notificaciones = false) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        taller = Taller(this) { f.vida.ajustes }
        if (!f.vida.importado) importarAnterior()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("mensajes", "Mensajes", NotificationManager.IMPORTANCE_DEFAULT))
        f.alLlegar = ::llego
        abrirDe(intent)
        val fluidez = Fluidez(window) { f.vida.ajustes }
        setContent {
            val sistema = isSystemInDarkTheme(); val a = f.vida.ajustes
            val oscuro = when (a.tema) { Tema.SISTEMA -> sistema; Tema.CLARO -> false; Tema.OSCURO -> true }
            val capas = remember { Capas() }
            val claroArriba = oscuro && f.vida.adulto || nav.actual is Ruta.Historia || nav.actual is Ruta.Visor || nav.actual is Ruta.Llamada
            LaunchedEffect(claroArriba, oscuro, f.vida.adulto) { val t = android.graphics.Color.TRANSPARENT; val e = if (claroArriba) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t); enableEdgeToEdge(e, if (oscuro || !f.vida.adulto) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)); if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false }
            val quieto = remember { Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            LaunchedEffect(f.vida.perfil.desde, f.chats.size) { if (Build.VERSION.SDK_INT >= 33 && f.chats.values.any { c -> c.mensajes.any { !it.mio && !it.esAviso } } && f.vida.ajustes.notificaciones && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) pideAvisos.launch(Manifest.permission.POST_NOTIFICATIONS) }
            ConTema(f, taller, capas, sistema, fluidez.enUso(a.calidad), quieto) {
                Raiz(nav, capas) { if (a.medidor) Texto(fluidez.texto, Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(8.dp).background(Color.Black.copy(alpha = .7f), CircleShape).padding(10.dp, 4.dp), Letra.cifras(Letra.micro), Color.White) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); abrirDe(intent) }
    private fun abrirDe(i: Intent) { i.getStringExtra("chat")?.let { id -> i.removeExtra("chat"); if (id in f.chats) { nav.aTab(3); nav.ir(Ruta.Charla(id)) } } }
    override fun onStart() { super.onStart(); visible = true; f.ahora = System.currentTimeMillis(); (nav.actual as? Ruta.Charla)?.let { f.abrir(it.id) } }
    override fun onStop() { super.onStop(); visible = false; f.abierto = null; f.almacen.yaMismo() }
    override fun onDestroy() { super.onDestroy(); taller.soltar() }

    private fun llego(c: Chat, m: Mensaje) {
        if (visible) { if (!c.silenciado) { taller.sonar(if (f.abierto == c.id) Sonido.RECIBIR else Sonido.AVISO); taller.vibrar(if (f.abierto == c.id) Toque.LIGERO else Toque.ALERTA) }; return }
        if (c.silenciado || !f.vida.ajustes.notificaciones) return
        val nm = getSystemService(NotificationManager::class.java)
        val p = PendingIntent.getActivity(this, c.id.hashCode(), Intent(this, MainActivity::class.java).putExtra("chat", c.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(c.id.hashCode(), android.app.Notification.Builder(this, "mensajes").setSmallIcon(R.drawable.icono_frente).setContentTitle(if (c.esGrupo) "${f.nombre(m.de)} en ${c.nombre}" else f.nombre(m.de)).setContentText(m.texto).setAutoCancel(true).setContentIntent(p).setWhen(m.a).setShowWhen(true).build())
    }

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
