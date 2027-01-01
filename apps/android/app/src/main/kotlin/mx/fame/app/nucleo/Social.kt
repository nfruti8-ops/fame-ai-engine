package mx.fame.app.nucleo

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Universo social simulado. Todo se calcula a partir de lo que la persona publicó y del tiempo que pasó:
 * no hay contadores que se inflen solos ni cifras que se pierdan al cerrar la app.
 */
object Social {
    private const val HORA = 3_600_000.0
    /** Con este tope, ni 400 publicaciones se salen de lo que cabe en un entero. */
    private const val TOPE = 2_000_000.0

    /** Cuánta gente puede ver una publicación. Se decide una sola vez, al publicar. */
    fun potencial(id: String, seguidores: Int, fotos: Int, texto: String, famoso: Boolean = false): Int {
        val r = Random(id.hashCode())
        val base = 14 + r.nextInt(40) + seguidores * (.25 + r.nextDouble() * .5) + if (famoso) 70_000 + Random(id.hashCode() + 7).nextInt(230_000) else 0
        val calidad = 1.0 + (if (fotos > 0) .45 else 0.0) + (if ('#' in texto) .15 else 0.0) + (if (texto.length in 30..220) .2 else 0.0)
        val viral = if (r.nextInt(100) < 5 && !famoso) 18.0 else 1.0
        return (base * calidad * viral).coerceAtMost(TOPE).roundToInt()
    }

    private fun avance(a: Long, ahora: Long) = 1 - exp(-((ahora - a).coerceAtLeast(0) / HORA) / 5)

    fun vistas(p: Publicacion, ahora: Long) = (p.potencial * avance(p.a, ahora) * 2.6).toInt()
    fun meGusta(p: Publicacion, ahora: Long) = (p.potencial * avance(p.a, ahora) * (.28 + (p.id.hashCode() and 31) / 110.0)).toInt() + if (p.meGusta) 1 else 0
    fun nuevosDe(p: Publicacion, ahora: Long) = (p.potencial * avance(p.a, ahora) * .16).toInt()

    fun seguidores(v: Vida, ahora: Long) = v.publicaciones.filter { it.de == YO }.sumOf { nuevosDe(it, ahora) } + if (v.viralDesde == 0L) 0 else (85_000 * (1 - exp(-((ahora - v.viralDesde).coerceAtLeast(0) / HORA) / 6))).toInt()

    /** Los personajes ya tenían su público antes de que llegaras. */
    fun seguidoresDe(slug: String, v: Vida, ahora: Long): Int {
        val r = Random(slug.hashCode())
        return 1_800 + r.nextInt(46_000) + (if (slug in v.siguiendo) 1 else 0) + v.publicaciones.filter { it.de == slug }.sumOf { nuevosDe(it, ahora) }
    }
    fun seguidosDe(slug: String) = 120 + Random(slug.hashCode() + 1).nextInt(600)

    fun mensajesCon(slug: String, chats: Map<String, Chat>) = chats[slug]?.mensajes?.count { it.mio } ?: 0
    fun amigos(chats: Map<String, Chat>, slugs: List<String>) = slugs.filter { mensajesCon(it, chats) >= 10 }
    fun relacion(n: Int, pareja: Boolean = false) = when { pareja -> "Pareja"; n == 0 -> "Sin conversar"; n < 10 -> "Apenas se conocen"; n < 60 -> "Amistad"; else -> "Amistad cercana" }

    val NIVELES = listOf("Anónimo" to 0, "Conocido" to 10, "Promesa" to 100, "Tendencia" to 1_000, "Influyente" to 10_000, "Estrella" to 100_000, "Leyenda" to 1_000_000)
    fun nivel(seg: Int) = NIVELES.indexOfLast { seg >= it.second }
    /** De 0 a 1 hasta el siguiente nivel, en escala logarítmica. */
    fun progreso(seg: Int): Float {
        val i = nivel(seg)
        if (i == NIVELES.lastIndex) return 1f
        val a = ln(NIVELES[i].second + 1.0); val b = ln(NIVELES[i + 1].second + 1.0)
        return ((ln(seg + 1.0) - a) / (b - a)).toFloat().coerceIn(0f, 1f)
    }

    class Hito(val id: String, val titulo: String, val texto: String, val fuego: Boolean = false, val cumple: (Vida, Map<String, Chat>, Int, List<String>) -> Boolean)

    private fun seg(id: String, n: Int, titulo: String, texto: String, fuego: Boolean = false) = Hito(id, titulo, texto, fuego) { _, _, s, _ -> s >= n }
    val HITOS = listOf(
        Hito("mensaje", "Primera conversación", "Ya rompiste el hielo.") { _, c, _, _ -> c.values.any { x -> x.mensajes.any { it.mio } && x.mensajes.any { !it.mio && !it.esAviso } } },
        Hito("publicacion", "Primera publicación", "FAME ya sabe que existes.") { v, _, _, _ -> v.publicaciones.any { it.de == YO } },
        seg("s1", 1, "Primer seguidor", "Alguien quiere saber más de ti."),
        Hito("amigo", "Primera amistad", "Diez mensajes después, esto ya es amistad.") { _, c, _, s -> amigos(c, s).isNotEmpty() },
        Hito("grupo", "Primer grupo", "Juntaste a la banda.") { _, c, _, _ -> c.values.any { it.esGrupo } },
        Hito("viral", "Publicación viral", "Más de 1,000 vistas en una sola publicación.", true) { v, _, _, _ -> val t = System.currentTimeMillis(); v.publicaciones.any { it.de == YO && vistas(it, t) >= 1_000 } },
        seg("s100", 100, "100 seguidores", "Ya no caben en una sala."),
        seg("s1000", 1_000, "1,000 seguidores", "Eres tendencia.", true),
        seg("s10000", 10_000, "10,000 seguidores", "Un estadio pequeño te lee.", true),
        seg("s100000", 100_000, "100,000 seguidores", "Tu nombre ya suena solo.", true),
        seg("s1000000", 1_000_000, "Un millón", "Leyenda de FAME.", true),
        Hito("racha", "Racha de 7 días", "Siete días seguidos conversando.", true) { _, c, _, _ -> racha(c) >= 7 },
    )

    /** Días seguidos con al menos un mensaje propio, contando hoy o ayer. */
    fun racha(chats: Map<String, Chat>, ahora: Long = System.currentTimeMillis()): Int {
        val tz = java.util.TimeZone.getDefault()
        fun dia(t: Long) = (t + tz.getOffset(t)) / 86_400_000
        val dias = chats.values.flatMapTo(HashSet()) { c -> c.mensajes.filter { it.mio }.map { dia(it.a) } }
        var d = dia(ahora).let { if (it in dias) it else it - 1 }
        var n = 0
        while (d in dias) { n++; d-- }
        return n
    }

    private val ETIQUETA = Regex("#[\\p{L}\\p{N}_]{2,30}")
    fun etiquetas(t: String) = ETIQUETA.findAll(t).map { it.value.lowercase() }.toSet()
    /** Etiquetas y palabras que de verdad se repiten en el feed. */
    fun tendencias(v: Vida) = v.publicaciones.flatMap { etiquetas(it.texto) }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.take(8)

    fun corto(n: Int): String = when {
        n < 1_000 -> "$n"
        n < 10_000 -> "${n / 1000}.${n % 1000 / 100} mil".replace(".0", "")
        n < 1_000_000 -> "${n / 1000} mil"
        else -> "${n / 1_000_000}.${n % 1_000_000 / 100_000} M".replace(".0", "")
    }
}
