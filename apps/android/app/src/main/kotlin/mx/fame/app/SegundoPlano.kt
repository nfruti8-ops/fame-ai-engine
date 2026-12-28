package mx.fame.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import mx.fame.app.diseno.Fotos
import mx.fame.app.diseno.Retratos
import mx.fame.app.nucleo.Chat
import mx.fame.app.nucleo.Fame
import mx.fame.app.nucleo.Fame.Companion.esVideo
import mx.fame.app.nucleo.Fame.Companion.portada
import mx.fame.app.nucleo.Publicacion
import mx.fame.app.nucleo.YO

/** Notificaciones del sistema, para cuando la app no está a la vista. */
object Notis {
    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun canales(c: Context) = nm(c).run {
        deleteNotificationChannel("mensajes") // salía en silencio; Android no deja subirle la importancia a un canal ya creado
        createNotificationChannel(NotificationChannel("llamadas", "Llamadas de FAME", NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE),
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())
        })
        createNotificationChannel(NotificationChannel("chats", "Mensajes", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        createNotificationChannel(NotificationChannel("recordatorios", "Recordatorios", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        createNotificationChannel(NotificationChannel("agente", "LÍA AGENTE", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        createNotificationChannel(NotificationChannel("publicaciones", "Publicaciones", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun tocar(c: Context, que: String, valor: String) = PendingIntent.getActivity(c, "$que$valor".hashCode(), Intent(c, MainActivity::class.java).putExtra(que, valor).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun cara(f: Fame, de: String): Icon? = runCatching {
        val a = f.apariencia(de); val b = (a.foto?.let { Fotos.leer(f.almacen.fotos, it, 160) } ?: Retratos.dibujar(a.retrato ?: Retratos.de(de), 160)).asAndroidBitmap()
        val n = 160; val o = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val k = n.toFloat() / minOf(b.width, b.height)
        val s = BitmapShader(b.copy(Bitmap.Config.ARGB_8888, false), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate((n - b.width * k) / 2, (n - b.height * k) / 2) }) }
        Canvas(o).drawCircle(n / 2f, n / 2f, n / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = s })
        Icon.createWithBitmap(o)
    }.getOrNull()

    /** Una por chat, con todo lo que no se ha leído. */
    fun mensaje(c: Context, f: Fame, chat: Chat) {
        if (chat.silenciado || !f.vida.ajustes.notificaciones) return
        val yo = Person.Builder().setName(f.vida.perfil.nombre.ifEmpty { "Tú" }).build(); val gente = HashMap<String, Person>()
        val estilo = Notification.MessagingStyle(yo).setGroupConversation(chat.esGrupo).setConversationTitle(chat.nombre)
        chat.mensajes.filter { it.de != YO && !it.esAviso }.takeLast(chat.sinLeer.coerceIn(1, 6)).forEach { m -> estilo.addMessage(if (m.nota == null) m.texto else "Nota de voz", m.a, gente.getOrPut(m.de) { Person.Builder().setName(f.nombre(m.de)).setIcon(cara(f, m.de)).build() }) }
        // Con el modo íntimo activado, la pantalla bloqueada no enseña lo que dice.
        val fuera = if (f.vida.clave.isEmpty()) null else Notification.Builder(c, "chats").setSmallIcon(R.drawable.icono_frente).setContentTitle("FAME").setContentText("Tienes un mensaje nuevo").build()
        nm(c).notify("chat", chat.id.hashCode(), Notification.Builder(c, "chats").setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(fuera).setSmallIcon(R.drawable.icono_frente).setStyle(estilo).setCategory(Notification.CATEGORY_MESSAGE).setAutoCancel(true).setContentIntent(tocar(c, "chat", chat.id)).setShowWhen(true).build())
    }
    fun llamada(c: Context, f: Fame, e: mx.fame.app.nucleo.Entrante?) {
        nm(c).cancel("llamada", 1)
        if (e == null || !f.vida.ajustes.notificaciones || f.chat(e.personaje).silenciado || !nm(c).areNotificationsEnabled()) return
        val aceptar = tocar(c, "contestar", e.token)
        val rechazar = PendingIntent.getBroadcast(c, e.token.hashCode(),
            Intent(c, Rechazar::class.java).putExtra("rechazar", e.token),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun vista(hoja: Int) = android.widget.RemoteViews(c.packageName, hoja).apply {
            setTextViewText(R.id.nombre, f.nombre(e.personaje)); cara(f, e.personaje)?.let { setImageViewIcon(R.id.foto, it) }
            setOnClickPendingIntent(R.id.ignorar, rechazar); setOnClickPendingIntent(R.id.contestar, aceptar)
        }
        // Sale aunque el teléfono esté en uso; bloqueado, el sistema abre [Timbre].
        val lleno = PendingIntent.getActivity(c, 7, Intent(c, Timbre::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = Notification.Builder(c, "llamadas")
            .setCategory(Notification.CATEGORY_CALL).setSmallIcon(R.drawable.icono_frente)
            .setContentTitle("${f.nombre(e.personaje)} te está llamando")
            .setContentText("Llamada de voz en FAME").setLargeIcon(cara(f, e.personaje))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setTimeoutAfter((e.vence - System.currentTimeMillis()).coerceAtLeast(1))
            .setContentIntent(tocar(c, "chat", e.personaje)).setDeleteIntent(rechazar)
            .setPublicVersion(Notification.Builder(c, "llamadas").setSmallIcon(R.drawable.icono_frente).setContentTitle("FAME").setContentText("Llamada de voz").build())
            .setCustomContentView(vista(R.layout.llamada_chica)).setCustomHeadsUpContentView(vista(R.layout.llamada)).setCustomBigContentView(vista(R.layout.llamada))
            .setFullScreenIntent(lleno, true).setOngoing(true)
        runCatching { nm(c).notify("llamada", 1, b.build()) }
    }

    fun recordatorio(c: Context, r: mx.fame.app.lia.Recordatorio) = nm(c).notify("recordatorio", r.id.hashCode(), Notification.Builder(c, "recordatorios").setSmallIcon(R.drawable.icono_frente).setContentTitle("Recordatorio").setContentText(r.texto).setStyle(Notification.BigTextStyle().bigText(r.texto)).setCategory(Notification.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(if (r.de.isEmpty()) tocar(c, "agente", "") else tocar(c, "chat", r.de)).setWhen(r.a).setShowWhen(true).build())
    /** LÍA AGENTE terminó lo que le pediste y no estabas viendo la app. */
    fun agente(c: Context, f: Fame, id: String, t: String) {
        if (!f.vida.ajustes.notificaciones) return
        val x = mx.fame.app.pantallas.sinFormato(t)
        nm(c).notify("agente", id.hashCode(), Notification.Builder(c, "agente").setSmallIcon(R.drawable.icono_frente).setContentTitle("LÍA AGENTE").setContentText(x.lineSequence().first()).setStyle(Notification.BigTextStyle().bigText(x.take(600))).setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(tocar(c, "agente", id)).setShowWhen(true).build())
    }
    fun quitar(c: Context, chat: String) = nm(c).cancel("chat", chat.hashCode())

    /** Lo que te tocó en la red de IA: si es mucho, en una sola. */
    fun red(c: Context, f: Fame, l: List<mx.fame.app.nucleo.AvisoRed>) {
        if (l.isEmpty() || !f.vida.ajustes.notificaciones || !f.vida.ajustes.avisosDeRed) return
        val x = l.last(); val b = Notification.Builder(c, "publicaciones").setSmallIcon(R.drawable.icono_frente).setAutoCancel(true).setContentTitle(if (l.size == 1) "Red de IA" else "Red de IA: ${l.size} novedades").setContentText(f.deRed(x))
        x.de?.let { b.setLargeIcon(cara(f, it.slug)) }
        b.setStyle(if (l.size == 1) Notification.BigTextStyle().bigText(f.deRed(x)) else Notification.InboxStyle().also { s -> l.takeLast(5).reversed().forEach { s.addLine(f.deRed(it)) } })
        b.setContentIntent(PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java).putExtra("hilo", x.pub ?: 0L).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        nm(c).notify("red", 1, b.build())
    }

    fun publicacion(c: Context, f: Fame, p: Publicacion) {
        if (!f.vida.ajustes.notificaciones) return
        val b = Notification.Builder(c, "publicaciones").setSmallIcon(R.drawable.icono_frente).setLargeIcon(cara(f, p.de)).setContentTitle("${f.nombre(p.de)} ${f.queSubio(p)}").setContentText(p.texto.ifEmpty { if (p.fotos.firstOrNull()?.esVideo == true) "Toca para verlo en su perfil" else "Toca para verla en su perfil" }).setAutoCancel(true).setContentIntent(tocar(c, "perfil", p.de)).setWhen(p.a).setShowWhen(true)
        p.fotos.firstOrNull()?.let { Fotos.leer(f.almacen.fotos, if (it.esVideo) it.portada else it, 512) }?.let { b.setStyle(Notification.BigPictureStyle().bigPicture(it.asAndroidBitmap())) }
        nm(c).notify("publicacion", p.id.hashCode(), b.build())
    }
}

/** Android la llama cada rato: pide respuestas que quedaron pendientes y deja que tu pareja escriba primero. Solo hay mensajes si el servidor está encendido. */
class Ronda : JobService() {
    private var vuelta: Job? = null
    override fun onStartJob(p: JobParameters): Boolean {
        val app = application as App
        vuelta = app.alcance.launch { try { app.publicar(); app.fame.ponerseAlDia(); if (app.fame.vida.modo == mx.fame.app.nucleo.Modo.AGENTE) app.fame.agente.ponerseAlDia(); app.fame.grabarPendientes()?.join(); app.fame.atenderPublicaciones()?.join(); app.verRed(); if (app.enPantalla == null) { app.fame.escribirPrimero(); app.fame.escribirFan(); app.fame.llamarDeLaNada(); app.fame.refrescarSiHaceFalta()?.join() }; app.fame.almacen.yaMismo() } finally { jobFinished(p, false) } }
        return true
    }
    override fun onStopJob(p: JobParameters): Boolean { vuelta?.cancel(); return false }

    companion object {
        private fun js(c: Context) = c.getSystemService(JobScheduler::class.java)
        private fun nueva(c: Context, id: Int) = JobInfo.Builder(id, ComponentName(c, Ronda::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        /** 15 minutos es lo mínimo que permite Android. */
        fun cadaRato(c: Context) { if (js(c).getPendingJob(1) == null) js(c).schedule(nueva(c, 1).setPeriodic(15 * 60_000L).setPersisted(true).build()) }
        /** Saliste con un mensaje en camino: mantiene viva la app hasta que contesten. */
        fun pronto(c: Context) { js(c).schedule(nueva(c, 2).apply { if (Build.VERSION.SDK_INT >= 31) setExpedited(true) else setOverrideDeadline(1_000) }.build()) }
    }
}

/** Suena a la hora de la próxima publicación programada, recordatorio o llamada, y vuelve a ponerse al reiniciar el teléfono. */
class Despertador : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val app = c.applicationContext as App; app.publicar(); poner(app, app.fame); app.fame.almacen.yaMismo() }
    companion object {
        fun poner(c: Context, f: Fame) {
            val am = c.getSystemService(AlarmManager::class.java); val p = PendingIntent.getBroadcast(c, 0, Intent(c, Despertador::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val t = f.proximaAlarma()
            if (t == null) am.cancel(p)
            else if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
        }
    }
}

class Rechazar : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val f = (c.applicationContext as App).fame
        f.resolver(i.getStringExtra("rechazar") ?: return, false)
        f.almacen.yaMismo()
    }
}
