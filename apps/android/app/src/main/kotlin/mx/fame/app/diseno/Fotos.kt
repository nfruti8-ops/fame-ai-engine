package mx.fame.app.diseno

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.collection.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mx.fame.app.nucleo.Fame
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

    @Suppress("DEPRECATION")
    fun guardar(dir: File, b: Bitmap): String {
        val n = UUID.randomUUID().toString().take(13) + ".webp"
        File(dir, n).outputStream().use { b.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 86, it) }
        return n
    }
}

val LocalFame = compositionLocalOf<Fame> { error("sin estado") }

/** Foto guardada en la app, con entrada suave. */
@Composable
fun Foto(nombre: String, modifier: Modifier = Modifier, px: Int = 720, escala: ContentScale = ContentScale.Crop, que: String? = null) {
    val dir = LocalFame.current.almacen.fotos
    var img by remember(nombre, px) { mutableStateOf(Fotos.enCache(nombre, px)) }
    val a = remember(nombre, px) { Animatable(if (img != null) 1f else 0f) }
    val m = motor
    LaunchedEffect(nombre, px) { if (img == null) { img = withContext(Dispatchers.IO) { Fotos.leer(dir, nombre, px) }; a.animateTo(1f, m.entra(300)) } }
    Box(modifier.background(color.hundida)) { img?.let { Image(it, que, Modifier.fillMaxSize().graphicsLayer { alpha = a.value }, contentScale = escala) } }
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
