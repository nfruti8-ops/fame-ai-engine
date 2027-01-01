package mx.fame.app.nucleo

import java.util.Calendar
import kotlinx.serialization.Serializable
import mx.fame.app.lia.Fechas

@Serializable
data class Entrante(val personaje: String, val token: String, val vence: Long, /** Lo primero que dice al contestarle; vacío, un saludo cualquiera. */ val dice: List<String> = emptyList())

/** Una llamada para después: quién marca y cuándo. */
@Serializable
data class Cita(val id: String, val de: String, val a: Long)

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
        return '?' !in t && !negativa.containsMatchIn(x) && promesa.containsMatchIn(x) && Fechas.leer(conLas(t), System.currentTimeMillis())?.conHora != true
    }

    /** «Cuéntame algo por audio», «mándame un audio de tu día», «dímelo en nota de voz». */
    private val porAudio = Regex("""\b(?:audio|audios|audito|audiito|nota de voz|notita de voz|mensaje de voz)\b""")
    private val quiereOir = Regex("""\b(?:manda(?:me|melo|s)?|mandar(?:me|melo)?|mandes|envia(?:me|melo|s)?|enviar(?:me)?|envies|graba(?:me|melo|s)?|grabar(?:me)?|grabes|cuenta(?:me|melo)?|contar(?:me)?|cuentes|platica(?:me)?|di|dime(?:lo)?|dilo|digas|decir(?:me|lo)?|haz(?:me|lo)?|pasa(?:me)?|quiero|quisiera|necesito|ocupo|echa(?:me|te)?|contesta(?:me)?|responde(?:me)?|explica(?:me)?|canta(?:me)?|saluda(?:me)?|lee(?:me)?|regala(?:me)?|dedica(?:me)?|otro)\b""")
    private val mioElAudio = Regex("""\b(?:no (?:me )?(?:mandes|manda|envies|quiero|grabes)|te (?:mando|mande|envio|envie|grabo|grabe)|(?:mi|tu|ese|este|el) audio|(?:oiste|escuchaste|oi|escuche))\b""")
    private val directo = Regex("""(?<!no )(?<!no me )\b(?:manda|envia|graba|pasa|echa|haz)(?:me|te)? (?:el|tu|ese|este) (?:audio|audito|nota de voz)\b""")
    private const val TAMANO = """(?:larg[oa]s?|larguit[oa]s?|larguisim[oa]s?|cort[oa]s?|cortit[oa]s?|cortisim[oa]s?|breves?|rapid[oa]|rapidit[oa]|detallado)"""
    private const val DURA = """(?:como |mas de |minimo |solo |nomas )*(?:\d+|un|una|dos|tres|medio) ?(?:segundos?|segs?|s|minutos?|mins?)(?: y medio)?"""
    private val soloAudio = Regex("""(?:(?:un|uno|otro|por|en|ahora|ay|y|con|mejor|pero|si|no|oye|amor) )*(?:audio|audito|nota de voz)(?: (?:porfa|por favor|amor|mi amor|bebe|plis|tuyo|muy|bien|mas|pero|que sea|asi|si|va|$TAMANO|(?:de|que dure) $DURA|de (?:buenas noches|buenos dias|buenas tardes|tu dia|lo que .+|como .+)|(?:contando|cantando|hablando|saludando|felicitando|leyendo)\w* .+))*""")
    /** Lo que quiere que diga no dice si lo pide: «mándame un audio diciendo que te mando un beso». */
    private val loQueDiga = Regex("""\b(?:diciendo\w*|(?:que|donde|en (?:el|la) que) (?:solo |nomas )?(?:me |le |nos )?digas?|y (?:me |le )?di(?:me|le|gas)?)\b.*""")
    private val suVoz = Regex("""\b(?:quiero|quisiera|dejame|necesito|extrano|se me antoja) (?:oir|oirte|escuchar|escucharte)(?: tu voz)?$|\b(?:cuenta|di|platica|explica)(?:me|melo)\b.*\bcon tu voz\b""")
    /** «Lee esto en voz alta: …», «graba esto: …», «repite con tu voz: …». Lo que va después lo dice tal cual (servidor, alma/literal.cjs). */
    private val fiel = Regex("""^(?:(?:oye|amor|lia|ahora|porfa|a ver) )*(?:di|dime|dilo|repite|repiteme|lee|leeme|leelo|graba|grabame) (?:(?:esto|eso|lo siguiente|exactamente|tal cual) )?(?:(?:en voz alta|con (?:tu|una) voz|en audio)(?: \w+)?|(?<=(?:graba|grabame) (?:esto|eso) )(?=\S))""")
    private val conTuVoz = Regex("""^(?:(?:oye|amor|lia|ahora|porfa) )*(?:di|dime|dile|repite|repiteme) .{2,200} con tu voz$""")
    /** Quiere otro, o de otro tamaño: vale en cualquier parte del mensaje. */
    private val pideMas = Regex("""\b(?:(?:mas|muy|tan|bien|demasiado|super) $TAMANO|cortit[oa]s?|larguit[oa]s?|dur[oae]n? (?:muy |bien )?(?:poco|poquito|mas|menos|mucho|$DURA)|(?:solo|nomas|de) $DURA|un minuto|(?:manda|graba|echa|haz)(?:me|te)? (?:otro|uno)|alargalo|acortalo)\b""")
    /** Estas solo si es todo lo que dijo. */
    private val pideMasSolo = Regex("""(?:(?:pero|ahora|mejor|no|si|y|que sea|hazlo|uno|otro|algo|lo quiero|te dije|dije|que) )*$TAMANO(?: porfa| por favor| amor)*|(?:repitelo|repitemelo|dilo otra vez|dilo de nuevo|otra vez|de nuevo|otro)(?: porfa| por favor| amor)*""")
    private val otroQueDiga = Regex("""(?:(?:ahora|y|pero|oye|amor|mejor) )*(?:ahora|y|otro|uno|algo)""")
    private val deOtraCosa = Regex("""\b(?:fotos?|videos?|mensajes?|llamadas?|no (?:me )?(?:mandes|manda|hagas|grabes|envies|quiero|hace falta)|pelo|cabello|dia|noche|semana|falda|vestido|junta|viaje|camino|pelicula|serie)\b""")
    /** [trasAudio]: hace poco le mandó uno, así que «más largo», «corto» o «mándame otro» también hablan de eso. */
    fun pideAudio(t: String, trasAudio: Boolean = false): Boolean {
        val todo = plano(t); if (todo.length > 300) return false
        val x = todo.replace(loQueDiga, "").trim()
        if (directo.containsMatchIn(x) || soloAudio.matches(x) || suVoz.containsMatchIn(todo) || fiel.containsMatchIn(todo) || conTuVoz.containsMatchIn(todo)) return true
        if (porAudio.containsMatchIn(x) && quiereOir.containsMatchIn(x) && !mioElAudio.containsMatchIn(x)) return true
        if (!trasAudio || deOtraCosa.containsMatchIn(x)) return false
        return pideMas.containsMatchIn(x) || pideMasSolo.matches(x) || (x.length < todo.length && otroQueDiga.matches(x))
    }

    /** Un relato en pedazos que la voz puede decir de una vez. Una oración larga respira en una coma, o en un espacio si no hay. */
    fun tomas(t: String): List<String> = t.trim().split(Regex("(?<=[.!?…])\\s+")).flatMap { oracion ->
        val l = ArrayList<String>(); var r = oracion.trim()
        while (r.length > 140) { val k = r.lastIndexOf(", ", 138).takeIf { it >= 40 }?.plus(1) ?: r.lastIndexOf(' ', 139).takeIf { it > 0 } ?: 140; l += r.take(k).trim(); r = r.drop(k).trim() }
        l + r
    }.filter { x -> x.any { it.isLetterOrDigit() } }

    private val pregunta = Regex("""\b(?:que|como|cuando|donde|por que|porque|cual|quien|cuanto|cuantos|crees|puedes|sabes|quieres|te acuerdas)\b""")
    private val duele = Regex("""\b(?:triste|tristeza|llor\w+|murio|fallecio|hospital|enferm\w+|me siento|mal|miedo|solo|sola|preocupad\w+|enojad\w+|molest\w+|perdon|duele|cort(?:e|amos)|terminamos|no quiero|ya no)\b""")
    val REACCIONES = listOf("A ver...", "Mmm, a ver...", "A ver, a ver...", "Ajá...", "Ah, ok...", "Mmm...")
    /** Lo que se le sale mientras piensa. Nada si lo que oyó duele, si pide parar o si apenas saluda. */
    fun reaccion(t: String, antes: String?): String? {
        val x = plano(t); if (duele.containsMatchIn(x) || x.split(" ").size < 2 || Regex("^(?:hola|bueno|que onda|adios|bye)\\b").containsMatchIn(x)) return null
        return (if (pregunta.containsMatchIn(x)) REACCIONES.take(3) else REACCIONES.drop(3)).filter { it != antes }.random()
    }

    // ------------------------------------------------ llamadas para después
    class Pedida(/** null: no dijo la hora. */ val a: Long?, val cambia: Boolean)
    private val verbo = Regex("""\b(?:marcame|llamame|me (?:puedes |podrias )?(?:marcas|llamas|marcar|llamar)|(?:puedes|podrias) (?:marcarme|llamarme)|me (?:marques|llames)|hazme una llamada)\b""")
    private val ajena = Regex("""(?<!por que )\bno me (?:marques|llames|marcas|llamas)\b|\b(?:recuerdame|recordarme|acuerdame|avisame)\b""")
    private val vaga = Regex("""\b(?:al rato|mas tarde|mas al rato|en un rato|luego|despues|otro dia)\b""")
    private val suelta = Regex("""\ba las? (?:1[0-2]|0?[1-9]|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce)\b""")
    private val precisa = Regex("""\d ?(?:am|pm|a\.m|p\.m)\b|\b(?:manana|tarde|noche|madrugada|domingo|lunes|martes|miercoles|jueves|viernes|sabado|semana|dias?|el \d{1,2})\b""")
    private val cancelar = Regex("""\b(?:ya )?no me (?:marques|llames)\b|\b(?:cancela|olvida|quita) (?:la|esa|lo de la) llamada\b""")
    private val suya = Regex("""\b(?:te (?:marco|llamo)|te voy a (?:marcar|llamar)|voy a (?:marcarte|llamarte))\b""")
    /** «como a las 10», «a eso de las 10», «tipo 10:30» y «10:30 pm» son lo mismo que «a las 10:30». */
    private fun conLas(t: String) = Fechas.liso(t)
        .replace(Regex("""\b(?:como a|a eso de|cerca de|sobre) (las?)\b"""), "a $1")
        .replace(Regex("""(?<!\bla )(?<!\blas )(?<![\d:.])(?:\b(?:tipo|como) )?\b(\d{1,2}(?:[:.]\d{2}(?!\d)| ?(?:am|pm)\b))"""), "a las $1")

    /** «Márcame mañana a las 8.» Si no hay duda de que lo pide pero falta la hora, `a` llega null. */
    fun cita(t: String, ahora: Long): Pedida? {
        val x = Fechas.liso(t); if (t.length > 300 || !verbo.containsMatchIn(x) || ajena.containsMatchIn(x)) return null
        val f = Fechas.leer(conLas(t), ahora); val cambia = Regex("""\bmejor\b""").containsMatchIn(x)
        if (f == null) return if (vaga.containsMatchIn(x)) Pedida(null, cambia) else null
        // De noche, «a las 12» o «a las 2» sin decir más es la que está por llegar, no la de la tarde siguiente.
        val doce = 12 * 3_600_000L; val pronto = generateSequence(f.a) { it - doce }.takeWhile { it > ahora }.lastOrNull()?.takeIf { suelta.containsMatchIn(conLas(t)) && !precisa.containsMatchIn(x) && it - ahora <= doce / 3 }
        return Pedida((pronto ?: f.a).takeIf { f.conHora && it > ahora }, cambia)
    }
    /** Contestó solo la hora después de que se le preguntó. */
    fun hora(antes: String, t: String, ahora: Long): Pedida? {
        val f = Fechas.leer(conLas(t), ahora)?.takeIf { it.conHora } ?: return null
        return if (f.resto.split(" ").size > 3) null else cita("$antes $t", ahora)?.takeIf { it.a != null }
    }
    fun cancela(t: String) = cancelar.containsMatchIn(Fechas.liso(t)) && Fechas.leer(conLas(t), 0)?.conHora != true
    /** El personaje dijo a qué hora marca. */
    fun promete(t: String, ahora: Long): Long? {
        val x = Fechas.liso(t); if ('?' in t || !suya.containsMatchIn(x) || Regex("""\b(?:no|nunca|si quieres)\b""").containsMatchIn(x)) return null
        return Fechas.leer(conLas(t), ahora)?.takeIf { it.conHora && it.a > ahora }?.a
    }

    private val DIAS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    /** «hoy a las 10:30 de la noche», «el viernes 8 de mayo a la 1 de la tarde». */
    fun dicho(a: Long, ahora: Long): String {
        fun dia(t: Long, mas: Int = 0) = Calendar.getInstance().run { timeInMillis = t; add(Calendar.DAY_OF_YEAR, mas); get(Calendar.YEAR) * 1000 + get(Calendar.DAY_OF_YEAR) }
        val c = Calendar.getInstance().apply { timeInMillis = a }; val h = c[Calendar.HOUR_OF_DAY]; val m = c[Calendar.MINUTE]; val doce = if (h % 12 == 0) 12 else h % 12
        val cual = when (dia(a)) { dia(ahora) -> "hoy"; dia(ahora, 1) -> "mañana"; else -> "el ${DIAS[c[Calendar.DAY_OF_WEEK] - 1]} ${c[Calendar.DAY_OF_MONTH]} de ${MESES[c[Calendar.MONTH]]}" }
        val parte = when { h < 6 -> "la madrugada"; h < 12 -> "la mañana"; h < 19 -> "la tarde"; else -> "la noche" }
        return "$cual a ${if (doce == 1) "la" else "las"} $doce${if (m == 0) "" else ":" + m.toString().padStart(2, '0')} de $parte"
    }

    fun ambiente(t: String): String =
        if (Regex("""\b(carro|transporte|manejando|calle|taxi|bus|camion|tienda|trafico|metro|coche|auto)\b""").containsMatchIn(plano(t))) "calle" else "movimiento"

    /** Una frase suelta en voz. Nunca una cortita: un audio de dos segundos parece falla. */
    fun nota(c: Chat, texto: String, emocion: String, a: AjustesDeVoz, ahora: Long, iniciativa: Boolean): NotaVoz? {
        if (!a.notas || c.esGrupo || texto.length !in 60..138 || "http" in texto || ofrece(texto)) return null
        if (c.mensajes.takeLast(5).any { it.nota != null && ahora - it.a < 600_000 }) return null
        val historia = Regex("""\b(te (voy a contar|cuento|tengo que contar|mando un audio)|voy a (ir|la tienda)|no sabes lo que|fijate que|mira lo que|me paso algo)\b""").containsMatchIn(plano(texto))
        if (!historia && !iniciativa && texto.hashCode().mod(6) != 0) return null
        return NotaVoz(a.vozLia, emocion, if (a.ambiente) ambiente(texto) else "")
    }
}
