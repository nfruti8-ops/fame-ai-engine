package mx.fame.app.nucleo

import kotlinx.serialization.Serializable

@Serializable
data class Entrante(val personaje: String, val token: String, val vence: Long)

@Serializable
data class NotaVoz(
    val perfil: Int, val siente: String, val ambiente: String,
    /** Milisegundos y alturas (0..100) del audio ya hecho. Vacías hasta que llega: no se inventan ondas. */
    val dura: Int = 0, val onda: List<Int> = emptyList(),
    val oida: Boolean = false,
)

/** Qué tan fuerte suena cada tramo de un audio de 16 bits, de 0 a 100. */
fun ondaDe(pcm: ByteArray, barras: Int = 40): List<Int> {
    val n = pcm.size / 2; if (n < barras) return emptyList()
    val b = java.nio.ByteBuffer.wrap(pcm).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
    val alto = List(barras) { i -> val de = (n.toLong() * i / barras).toInt(); val a = (n.toLong() * (i + 1) / barras).toInt(); var s = 0.0; for (k in de until a) { val v = b.get(k) / 32768.0; s += v * v }; kotlin.math.sqrt(s / (a - de)) }
    val max = alto.max(); return if (max <= 0) emptyList() else alto.map { (it / max * 100).toInt() }
}
fun minutos(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }

object Llamadas {
    private fun plano(t: String) = Motor.doblar(t).replace(Regex("[^a-z0-9 ]"), " ").trim().replace(Regex(" +"), " ")

    private val peticion = Regex("""(?:(?:oye|amor|porfa|por favor|hola|si|mejor|ya|ahora) )*(?:marcame|llamame|me marcas|me llamas|puedes (?:marcarme|llamarme)|me puedes (?:marcar|llamar)|hazme una llamada)(?: (?:porfa|por favor|ahora|ahorita|ya|amor|un momento|al celular|un rato|cuando puedas))*(?: (?:para que|que|porque|para|quiero) .+)?""")
    private val promesa = Regex("""\b(?:te voy a (?:marcar|llamar)|voy a (?:marcarte|llamarte)|(?:ya|ahorita|ahora) te (?:marco|llamo)|te (?:marco|llamo) (?:ya|ahora|ahorita))\b""")
    private val negativa = Regex("""\b(no|nunca|despues|luego|manana|tarde|si quieres|otro dia|al rato|mas tarde|en un rato)\b""")
    fun pide(t: String) = peticion.matches(plano(t))
    fun ofrece(t: String): Boolean {
        val x = plano(t)
        return '?' !in t && !negativa.containsMatchIn(x) && promesa.containsMatchIn(x)
    }

    fun ambiente(t: String): String =
        if (Regex("""\b(carro|transporte|manejando|calle|taxi|bus|camion|tienda|trafico|metro|coche|auto)\b""").containsMatchIn(plano(t))) "calle" else "movimiento"

    fun nota(c: Chat, texto: String, emocion: String, a: AjustesDeVoz, ahora: Long, iniciativa: Boolean): NotaVoz? {
        if (!a.notas || c.esGrupo || texto.length !in 15..138 || "http" in texto || ofrece(texto)) return null
        if (c.mensajes.takeLast(5).any { it.nota != null && ahora - it.a < 600_000 }) return null
        val historia = Regex("""\b(te (voy a contar|cuento|tengo que contar|mando un audio)|voy a (ir|la tienda)|no sabes lo que|fijate que|mira lo que|me paso algo)\b""").containsMatchIn(plano(texto))
        if (!historia && !iniciativa && texto.hashCode().mod(6) != 0) return null
        return NotaVoz(a.vozLia, emocion, if (a.ambiente) ambiente(texto) else "")
    }
}
