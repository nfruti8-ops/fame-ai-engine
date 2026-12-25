package mx.fame.app.lia

import java.util.Calendar
import kotlin.math.pow
import kotlinx.serialization.Serializable
import mx.fame.app.nucleo.Motor

/** Lo que puede sentir un personaje que es tu pareja. Son números del programa, no mediciones: a la persona solo se le muestran palabras. */
enum class Rasgo(val clave: String, val titulo: String, val base: Float, val min: Float, val max: Float, /** Horas para volver a la mitad de su estado normal. */ val horas: Float, val bajo: String, val normal: String, val alto: String) {
    CARINO("carino", "Cariño", .6f, .2f, 1f, 72f, "algo distante", "cariñosa", "muy cariñosa"),
    CELOS("celos", "Celos", .5f, .0f, .9f, 10f, "sin celos", "tranquila", "celosa"),
    ALEGRIA("alegria", "Alegría", .6f, .15f, 1f, 14f, "bajoneada", "contenta", "de muy buen humor"),
    CURIOSIDAD("curiosidad", "Curiosidad", .5f, .2f, 1f, 24f, "en lo suyo", "atenta", "con ganas de saber más de ti"),
    CONFIANZA("confianza", "Confianza", .5f, .2f, 1f, 24f * 14, "reservada", "en confianza", "abierta contigo"),
    FRUSTRACION("frustracion", "Molestia", .1f, 0f, .85f, 6f, "sin molestias", "un poco molesta", "molesta"),
    EMOCION("emocion", "Emoción", .35f, .1f, 1f, 6f, "calmada", "animada", "emocionada"),
    ENERGIA("energia", "Energía", .6f, .1f, 1f, 2f, "cansada", "con energía", "con muchísima energía"),
    INTERES("interes", "Interés en la plática", .55f, .15f, 1f, 8f, "distraída", "interesada", "muy metida en la plática"),
}

@Serializable data class SucesoDeAnimo(val a: Long, val que: String)
@Serializable data class Animo(val v: Map<String, Float> = emptyMap(), val a: Long = 0, val sucesos: List<SucesoDeAnimo> = emptyList())

/** Cambia poquito con cada cosa que pasa, tiene topes y con las horas vuelve a su estado normal. */
object Emociones {
    /** Lo más que un solo mensaje puede mover un rasgo. */
    const val PASO = .08f
    private const val BAJO = .3f
    private const val ALTO = .7f

    private class Causa(val que: String, patron: String, vararg val mueve: Pair<Rasgo, Float>) { val rx = Regex(patron) }
    private val CAUSAS = listOf(
        Causa("Le diste cariño", "\\b(te (amo|quiero|adoro|extrano|extrane|pienso)|besos?|besitos?|abrazos?|me gustas|eres (hermosa|preciosa|bonita|lo mejor|mi vida)|mi amor)\\b", Rasgo.CARINO to .05f, Rasgo.ALEGRIA to .04f, Rasgo.CONFIANZA to .02f, Rasgo.FRUSTRACION to -.05f, Rasgo.CELOS to -.03f),
        Causa("Mencionaste a alguien más", "\\b(amigas?|mi ex|chavas?|morras?|companeras?|vecina|muchachas?|ligue|crush|coquete\\w*|tinder|una (mujer|tipa|vieja)|un (tipo|vato))\\b", Rasgo.CELOS to .08f, Rasgo.CURIOSIDAD to .03f),
        Causa("Le pediste perdón", "\\b(perdon(ame)?|disculpa(me)?|lo siento|me pase)\\b", Rasgo.FRUSTRACION to -.08f, Rasgo.CELOS to -.05f, Rasgo.CARINO to .02f),
        Causa("Le contaste algo bueno", "\\b(por fin|gane|pase el|me (aceptaron|contrataron|ascendieron|felicitaron)|lo logre|me fue (super |muy )?bien|estoy (feliz|contento|contenta|emocionad[oa]))\\b", Rasgo.EMOCION to .08f, Rasgo.ALEGRIA to .06f, Rasgo.INTERES to .04f),
        Causa("Le contaste algo difícil", "\\b(me fue (super |muy )?mal|estoy (triste|mal|cansad[oa]|estresad[oa])|me siento (mal|sol[oa]|triste)|murio|fallecio|cortamos|me corrieron|reprobe)\\b", Rasgo.ALEGRIA to -.05f, Rasgo.CARINO to .04f, Rasgo.INTERES to .04f, Rasgo.CELOS to -.05f),
        Causa("Le preguntaste por ella", "\\b(y tu\\b|como estas|como te fue|que haces|q haces|como amaneciste|que tal tu|ya comiste)", Rasgo.CONFIANZA to .02f, Rasgo.INTERES to .04f, Rasgo.ALEGRIA to .02f),
    )

    private fun base(r: Rasgo, celos: Int, t: Long): Float = when (r) {
        Rasgo.CELOS -> floatArrayOf(0f, .35f, .5f, .74f)[celos.coerceIn(0, 3)]
        Rasgo.ENERGIA -> if (Calendar.getInstance().apply { timeInMillis = t }[Calendar.HOUR_OF_DAY] in 7..22) r.base else .22f
        else -> r.base
    }

    fun valor(x: Animo, r: Rasgo, celos: Int, t: Long): Float {
        val b = base(r, celos, t); val v = x.v[r.clave] ?: return b
        val h = ((t - x.a) / 3_600_000f).coerceAtLeast(0f)
        return (b + (v - b) * .5f.pow(h / r.horas)).coerceIn(r.min, r.max)
    }

    /** 0 bajo, 1 normal, 2 alto. Con los celos apagados siempre es 0. */
    fun nivel(x: Animo, r: Rasgo, celos: Int, t: Long): Int {
        if (r == Rasgo.CELOS && celos == 0) return 0
        val v = valor(x, r, celos, t)
        return if (v > ALTO) 2 else if (v < BAJO && r != Rasgo.CELOS) 0 else 1
    }

    /** Un mensaje tuyo. Si no pasó nada que importe, no se mueve nada. */
    fun sentir(x: Animo, texto: String, marcas: Set<String>, celos: Int, t: Long, antes: Long): Animo {
        val d = Motor.doblar(texto); val palabras = d.split(' ').count { it.isNotBlank() }
        val pasó = CAUSAS.filter { it.rx.containsMatchIn(d) }.toMutableList()
        val suma = HashMap<Rasgo, Float>(); fun mas(r: Rasgo, k: Float) { suma[r] = (suma[r] ?: 0f) + k }
        pasó.forEach { c -> c.mueve.forEach { (r, k) -> mas(r, k) } }
        val dichos = pasó.map { it.que }.toMutableList()
        if ("abuse" in marcas) { mas(Rasgo.FRUSTRACION, .08f); mas(Rasgo.CARINO, -.04f); mas(Rasgo.ALEGRIA, -.06f); dichos += "Le hablaste feo" }
        if (antes > 0 && t - antes > 48 * 3_600_000L) { mas(Rasgo.CURIOSIDAD, .06f); dichos += "Volviste después de unos días" }
        if (palabras >= 12) mas(Rasgo.INTERES, .03f) else if (palabras in 1..2 && dichos.isEmpty()) mas(Rasgo.INTERES, -.02f)
        if (suma.isEmpty()) return x
        val v = Rasgo.entries.associate { r -> r.clave to (valor(x, r, celos, t) + (suma[r] ?: 0f).coerceIn(-PASO, PASO)).coerceIn(r.min, r.max) }
        return Animo(v, t, (x.sucesos + dichos.map { SucesoDeAnimo(t, it) }).takeLast(60))
    }

    fun palabra(x: Animo, r: Rasgo, celos: Int, t: Long) = when (nivel(x, r, celos, t)) { 0 -> r.bajo; 2 -> r.alto; else -> if (r == Rasgo.FRUSTRACION) r.bajo else r.normal }.let { if (r == Rasgo.FRUSTRACION && valor(x, r, celos, t) in BAJO..ALTO) r.normal else it }

    /** Lo que más se le nota ahorita, en palabras. */
    fun enPalabras(x: Animo, celos: Int, t: Long): String = Rasgo.entries.filter { it != Rasgo.CELOS || celos > 0 }.filter { nivel(x, it, celos, t) != 1 && !(it == Rasgo.FRUSTRACION && nivel(x, it, celos, t) == 0) }.sortedByDescending { kotlin.math.abs(valor(x, it, celos, t) - .5f) }.take(3).joinToString(", ") { palabra(x, it, celos, t) }.ifEmpty { "tranquila y cariñosa" }
}
