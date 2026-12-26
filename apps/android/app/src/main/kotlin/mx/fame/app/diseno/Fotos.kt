package mx.fame.app.diseno

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.collection.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import mx.fame.app.nucleo.Fame
import mx.fame.app.nucleo.Fame.Companion.esVideo
import mx.fame.app.nucleo.Fame.Companion.portada
import mx.fame.app.nucleo.YO

object Fotos {
    private val cache = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 8).toInt().coerceAtMost(64 shl 20)) { override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 }
    fun enCache(f: String, px: Int) = cache["$f@$px"]

    /** Carga la foto ya reducida al tamaño en que se va a ver. */
    fun leer(dir: File, nombre: String, px: Int): ImageBitmap? = cache["$nombre@$px"] ?: run {
        val f = File(dir, nombre)
        if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var m = 1; while (minOf(o.outWidth, o.outHeight) / (m * 2) >= px) m *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = m })?.asImageBitmap()?.also { cache.put("$nombre@$px", it) }
    }

    /** Copia la foto a la app, derecha, reducida y sin los datos de ubicación que traía. */
    fun importar(ctx: Context, dir: File, uri: Uri): String? = runCatching {
        val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = 1600f / maxOf(info.size.width, info.size.height)
            if (k < 1) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
        }
        guardar(dir, b)
    }.getOrNull()

    /** Copia el video a la app y guarda su primera imagen como portada. */
    fun importarVideo(ctx: Context, dir: File, uri: Uri): String? {
        val n = UUID.randomUUID().toString().take(13) + ".mp4"; val f = File(dir, n)
        return runCatching {
            val pesa = ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0
            require(pesa <= MAXIMO_VIDEO && pesa < dir.usableSpace - (100L shl 20))
            ctx.contentResolver.openInputStream(uri)!!.use { e -> f.outputStream().use { e.copyTo(it) } }
            val m = MediaMetadataRetriever()
            val b = try { m.setDataSource(f.path); m.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 1280, 1280) ?: m.getFrameAtTime(0) } finally { m.release() }
            guardar(dir, b!!, n.portada); n
        }.getOrElse { f.delete(); null }
    }
    const val MAXIMO_VIDEO = 300L shl 20

    /** Lo que se le enseña al modelo: la foto reducida, o cuatro momentos repartidos por el video. */
    fun paraVer(dir: File, nombre: String): List<String> = runCatching {
        fun jpeg(b: Bitmap, px: Int): String {
            val k = px.toFloat() / maxOf(b.width, b.height); val r = if (k < 1) Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true) else b
            return java.util.Base64.getEncoder().encodeToString(java.io.ByteArrayOutputStream().also { r.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray())
        }
        if (!nombre.endsWith(".mp4")) return listOfNotNull(leer(dir, nombre, 768)?.asAndroidBitmap()?.let { jpeg(it, 768) })
        val m = MediaMetadataRetriever()
        try {
            m.setDataSource(File(dir, nombre).path); val dura = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            // En un video largo, buscar el momento exacto obliga a descifrar mucho: basta el cuadro completo más cercano.
            val modo = if (dura > 12_000) MediaMetadataRetriever.OPTION_CLOSEST_SYNC else MediaMetadataRetriever.OPTION_CLOSEST
            listOf(.08, .36, .64, .92).mapNotNull { x -> m.getScaledFrameAtTime((dura * 1000 * x).toLong(), modo, 448, 448) }.map { jpeg(it, 448) }
        } finally { m.release() }
    }.getOrDefault(emptyList())

    @Suppress("DEPRECATION")
    fun guardar(dir: File, b: Bitmap, n: String = UUID.randomUUID().toString().take(13) + ".webp"): String {
        File(dir, n).outputStream().use { b.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 86, it) }
        return n
    }
}

val LocalFame = compositionLocalOf<Fame> { error("sin estado") }

/** Foto guardada en la app, con entrada suave. De un video muestra su portada. */
@Composable
fun Foto(archivo: String, modifier: Modifier = Modifier, px: Int = 720, escala: ContentScale = ContentScale.Crop, que: String? = null) {
    val video = archivo.esVideo; val nombre = if (video) archivo.portada else archivo
    val dir = LocalFame.current.almacen.fotos
    var img by remember(nombre, px) { mutableStateOf(Fotos.enCache(nombre, px)) }
    val a = remember(nombre, px) { Animatable(if (img != null) 1f else 0f) }
    val m = motor
    LaunchedEffect(nombre, px) { if (img == null) { img = withContext(Dispatchers.IO) { Fotos.leer(dir, nombre, px) }; a.animateTo(1f, m.entra(300)) } }
    Box(modifier.background(color.hundida)) { img?.let { Image(it, que, Modifier.fillMaxSize().graphicsLayer { alpha = a.value }, contentScale = escala) }; if (video) Box(Modifier.align(Alignment.Center).size(if (px < 400) 30.dp else 62.dp).background(Color.Black.copy(alpha = .5f), CircleShape), Alignment.Center) { Icono(Ico.PLAY, tam = if (px < 400) 15.dp else 28.dp, tinte = Color.White, activo = true, que = "Video") } }
}

/** Video guardado en la app. Se repite; un toque lo pausa y se calla al salir. */
@Composable
fun Video(archivo: String, activo: Boolean, modifier: Modifier = Modifier, tactil: Boolean = true) {
    val dir = LocalFame.current.almacen.fotos; val vida = LocalLifecycleOwner.current.lifecycle
    var prop by remember { mutableFloatStateOf(0f) }; var pausa by remember { mutableStateOf(false) }; var visto by remember { mutableStateOf(false) }; var avance by remember { mutableFloatStateOf(0f) }; var alFrente by remember { mutableStateOf(true) }
    val mp = remember(archivo) { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(vida) { val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) alFrente = false else if (e == Lifecycle.Event.ON_RESUME) alFrente = true }; vida.addObserver(o); onDispose { vida.removeObserver(o) } }
    val corre = activo && !pausa && alFrente
    LaunchedEffect(corre, mp.value) { val p = mp.value ?: return@LaunchedEffect; if (corre) p.start() else if (p.isPlaying) p.pause(); while (corre) { avance = p.currentPosition / p.duration.coerceAtLeast(1).toFloat(); delay(100) } }
    Box(modifier.then(if (tactil) Modifier.semantics { contentDescription = "Video"; onClick(if (pausa) "Reproducir" else "Pausar") { pausa = !pausa; true } }.pointerInput(archivo) { detectTapGestures(onTap = { pausa = !pausa }) } else Modifier), Alignment.Center) {
        if (!visto) Foto(archivo.portada, Modifier.fillMaxSize(), 1280, ContentScale.Fit)
        AndroidView({ c -> TextureView(c).apply { surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { runCatching { MediaPlayer().apply { setDataSource(File(dir, archivo).path); setSurface(Surface(t)); isLooping = true; setOnVideoSizeChangedListener { _, a, b -> if (a > 0 && b > 0) prop = a.toFloat() / b }; setOnInfoListener { _, q, _ -> if (q == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) visto = true; false }; setOnPreparedListener { mp.value = it }; prepareAsync() } } }
            override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureUpdated(t: SurfaceTexture) {}
            override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { mp.value?.release(); mp.value = null; visto = false; return true }
        } } }, if (prop > 0) Modifier.aspectRatio(prop) else Modifier.fillMaxSize())
        if (tactil && pausa) Box(Modifier.size(74.dp).background(Color.Black.copy(alpha = .5f), CircleShape), Alignment.Center) { Icono(Ico.PLAY, tam = 34.dp, tinte = Color.White, activo = true) }
        if (tactil) Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = .3f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(avance.coerceIn(0f, 1f)).background(Color.White)) }
    }
}

@Composable
fun Retrato(i: Int, modifier: Modifier = Modifier, px: Int = 240) {
    var img by remember(i, px) { mutableStateOf(Retratos.enCache(i, px)) }
    LaunchedEffect(i, px) { if (img == null) img = withContext(Dispatchers.Default) { Retratos.dibujar(i, px) } }
    Box(modifier.background(color.hundida)) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

/** La cara de alguien, en cualquier parte de la app. Sale de su apariencia; el nombre y la ficha van aparte. */
@Composable
fun Cara(de: String, modifier: Modifier = Modifier, px: Int = 240) {
    val f = LocalFame.current
    if (de == YO) {
        val foto = f.vida.perfil.foto
        if (foto != null) Foto(foto, modifier, px, que = "Tu foto")
        else Box(modifier, Alignment.Center) {
            Graffiti(Mezcla.portada(0, 5), Modifier.fillMaxSize())
            Texto(f.vida.perfil.nombre.take(1).uppercase().ifEmpty { "·" }, estilo = Letra.titulo.copy(fontSize = 20.sp), color = Color.White)
        }
    } else {
        val a = f.apariencia(de)
        if (a.foto != null) Foto(a.foto, modifier, px, que = f.nombre(de)) else Retrato(a.retrato ?: Retratos.de(de), modifier, px)
    }
}

/** Avatar circular. `historia`: null sin anillo, true sin ver, false ya vista. */
@Composable
fun Avatar(de: String, tam: Dp, modifier: Modifier = Modifier, historia: Boolean? = null, activo: Boolean = false, compartido: Modifier = Modifier) {
    val c = color
    Box(modifier.size(tam), Alignment.Center) {
        val hueco = if (historia != null) 4.dp else 0.dp
        if (historia != null) Box(Modifier.fillMaxSize().drawBehind { drawCircle(if (historia) c.tinta else c.linea.copy(alpha = .25f), size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx())) })
        Cara(de, compartido.size(tam - hueco * 2).clip(CircleShape), if (tam > 120.dp) 480 else 200)
        if (activo) Box(Modifier.align(Alignment.BottomEnd).offset(1.dp, 1.dp).size(tam * .27f).background(c.fondo, CircleShape), Alignment.Center) { Box(Modifier.size(tam * .17f).background(Senal.verde, CircleShape)) }
    }
}

/** Avatar de un grupo: su foto, o dos caras juntas. */
@Composable
fun AvatarGrupo(foto: String?, miembros: List<String>, tam: Dp, modifier: Modifier = Modifier) {
    if (foto != null) { Foto(foto, modifier.size(tam).clip(CircleShape), 200); return }
    Box(modifier.size(tam)) {
        val t = tam * .66f
        miembros.getOrNull(1)?.let { Cara(it, Modifier.align(Alignment.TopEnd).size(t).clip(CircleShape)) }
        miembros.getOrNull(0)?.let { Cara(it, Modifier.align(Alignment.BottomStart).size(t).border(2.dp, color.fondo, CircleShape).clip(CircleShape)) }
    }
}
