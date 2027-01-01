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

/** Su ánimo con nombre: qué tan fuerte (1 a 3), por qué y hace cuántos minutos. Las claves son las del servidor (alma/animo.cjs). */
data class EstadoDeAnimo(val que: Humor, val fuerza: Int, val por: Por, val hace: Int)
enum class Humor(val clave: String, val palabra: String) {
    FELIZ("feliz", "feliz"), ENAMORADA("enamorada", "enamorada"), CARINOSA("carinosa", "cariñosa"), COQUETA("coqueta", "coqueta"), CELOSA("celosa", "celosa"), ENOJADA("enojada", "enojada"), TRISTE("triste", "triste"), MELANCOLICA("melancolica", "melancólica"),
    TIMIDA("timida", "tímida"), TRAVIESA("traviesa", "traviesa"), JUGUETONA("juguetona", "juguetona"), ABURRIDA("aburrida", "aburrida"), EMOCIONADA("emocionada", "emocionada"), PREOCUPADA("preocupada", "preocupada"), DORMILONA("dormilona", "con sueño"),
}
enum class Por(val clave: String, /** Como se guarda en [SucesoDeAnimo]; vacío si no viene de algo que dijiste. */ val suceso: String, val dicho: String) {
    CARINO("carino", "Le diste cariño", "porque le diste cariño"), OTRA("otra", "Mencionaste a alguien más", "porque mencionaste a alguien más"), PERDON("perdon", "Le pediste perdón", "porque le pediste perdón"), BUENO("bueno", "Le contaste algo bueno", "por lo bueno que le contaste"),
    DIFICIL("dificil", "Le contaste algo difícil", "por lo difícil que le contaste"), ELLA("ella", "Le preguntaste por ella", "porque te interesaste por ella"), FEO("feo", "Le hablaste feo", "porque le hablaste feo"), VOLVIO("volvio", "Volviste después de unos días", "porque volviste"),
    NOCHE("noche", "", "porque ya es tarde"), DIA("dia", "", "así amaneció hoy"),
}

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

    /** Cuántas horas tarda cada estado en bajar a la mitad. */
    private val DURA = mapOf(Humor.CELOSA to 3f, Humor.ENOJADA to 3f, Humor.TRISTE to 6f, Humor.PREOCUPADA to 8f, Humor.EMOCIONADA to 4f, Humor.CARINOSA to 4f, Humor.FELIZ to 4f)
    /**
     * El estado que manda ahora. Se repasa lo que pasó en el último día, en orden: cada cosa sube un estado y puede bajar otros (un perdón baja el enojo), y entre una y otra todos se van calmando.
     * Así dura varias pláticas, cambia poco a poco y se compone hablando. Si nada pesa, queda el ánimo con que amaneció, que es el mismo toda la mañana o toda la tarde.
     */
    fun estado(x: Animo, celos: Int, t: Long): EstadoDeAnimo {
        val f = HashMap<Humor, Float>(); val porque = HashMap<Humor, Pair<Por, Long>>(); var antes = 0L
        fun pasan(hasta: Long) { if (antes > 0) f.keys.toList().forEach { f[it] = f.getValue(it) * .5f.pow((hasta - antes).coerceAtLeast(0) / 3_600_000f / (DURA[it] ?: 4f)) }; antes = hasta }
        for (s in x.sucesos) {
            if (t - s.a !in 0..86_400_000L) continue; val p = Por.entries.find { it.suceso == s.que && it.suceso.isNotEmpty() } ?: continue; pasan(s.a)
            fun sube(e: Humor, k: Float) { if (k > 0) { f[e] = ((f[e] ?: 0f) + k).coerceAtMost(3f); porque[e] = p to s.a } }; fun baja(k: Float, vararg e: Humor) = e.forEach { f[it] = ((f[it] ?: 0f) - k).coerceAtLeast(0f) }
            when (p) {
                Por.CARINO -> { baja(.7f, Humor.CELOSA, Humor.ENOJADA, Humor.TRISTE); sube(Humor.CARINOSA, .8f) }
                Por.OTRA -> sube(Humor.CELOSA, floatArrayOf(0f, .6f, 1f, 1.3f)[celos.coerceIn(0, 3)])
                Por.PERDON -> baja(1.4f, Humor.ENOJADA, Humor.CELOSA, Humor.TRISTE)
                Por.BUENO -> sube(Humor.EMOCIONADA, 1.2f)
                Por.DIFICIL -> { baja(1f, Humor.CELOSA, Humor.ENOJADA); sube(Humor.PREOCUPADA, 1.3f) }
                Por.ELLA -> sube(Humor.FELIZ, .6f)
                Por.FEO -> { sube(Humor.ENOJADA, 1.2f); sube(Humor.TRISTE, .5f) }
                Por.VOLVIO -> sube(Humor.CARINOSA, .8f)
                else -> {}
            }
        }
        pasan(t); val (e, v) = f.maxByOrNull { it.value }?.toPair() ?: (Humor.FELIZ to 0f); val c = Calendar.getInstance().apply { timeInMillis = t }; val h = c[Calendar.HOUR_OF_DAY]
        if (v >= .35f) { val (p, a) = porque.getValue(e); return EstadoDeAnimo(if (e == Humor.CARINOSA && v >= 1.8f) Humor.ENAMORADA else e, if (v < .9f) 1 else if (v < 1.9f) 2 else 3, p, ((t - a) / 60_000).toInt()) }
        if (h >= 23 || h < 7) return EstadoDeAnimo(Humor.DORMILONA, if (h in 1..5) 2 else 1, Por.NOCHE, 0)
        if (valor(x, Rasgo.INTERES, celos, t) < .4f) return EstadoDeAnimo(Humor.ABURRIDA, 1, Por.DIA, 0)
        val dia = (c[Calendar.YEAR] * 400 + c[Calendar.DAY_OF_YEAR]) * 2 + if (h >= 15) 1 else 0
        return EstadoDeAnimo(DIARIO[(dia * 7919 + dia / 3).mod(DIARIO.size)], 1, Por.DIA, 0)
    }
    private val DIARIO = listOf(Humor.JUGUETONA, Humor.COQUETA, Humor.FELIZ, Humor.TRAVIESA, Humor.CARINOSA, Humor.ENAMORADA, Humor.JUGUETONA, Humor.TIMIDA, Humor.FELIZ, Humor.MELANCOLICA, Humor.TRAVIESA)
    /** «Bastante celosa, porque mencionaste a alguien más». */
    fun enPalabras(e: EstadoDeAnimo) = "${listOf("", "un poquito ", "bastante ", "muy ")[e.fuerza]}${e.que.palabra}, ${e.por.dicho}".replaceFirstChar { it.uppercase() }

    /** Lo que más se le nota ahorita, en palabras. */
    fun enPalabras(x: Animo, celos: Int, t: Long): String = Rasgo.entries.filter { it != Rasgo.CELOS || celos > 0 }.filter { nivel(x, it, celos, t) != 1 && !(it == Rasgo.FRUSTRACION && nivel(x, it, celos, t) == 0) }.sortedByDescending { kotlin.math.abs(valor(x, it, celos, t) - .5f) }.take(3).joinToString(", ") { palabra(x, it, celos, t) }.ifEmpty { "tranquila y cariñosa" }
}
