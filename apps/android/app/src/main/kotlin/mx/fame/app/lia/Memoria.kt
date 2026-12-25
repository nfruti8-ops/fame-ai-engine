package mx.fame.app.lia

import mx.fame.app.nucleo.Motor
import mx.fame.app.nucleo.Recuerdo

/** Qué clase de recuerdo es. Lo de corto plazo es la propia conversación; esto es lo que dura. */
enum class Clase(val clave: String, val titulo: String) {
    DATO("dato", "Sobre ti"), GUSTO("gusto", "Gustos"), RELACION("relacion", "Ustedes y tu gente"), SUCESO("suceso", "Cosas que pasaron"), PLAN("plan", "Planes"), RESUMEN("resumen", "Resúmenes"), NOTA("nota", "Lo que pediste recordar");
    companion object { fun de(r: Recuerdo) = entries.find { it.clave == r.tipo } ?: Memoria.clasificar(r) }
}

/** Ordena, junta y corrige recuerdos con reglas. Busca por palabras y raíces, no por significado: este servidor no tiene un modelo de vectores. */
object Memoria {
    const val TOPE = 300
    private val GUSTO = Regex("\\b(me (encanta|fascina|choca|gusta|gustan|encantan)|(?<!te )(odio|adoro|amo)|favorit[oa]s?|prefiero)\\b")
    private val GENTE = Regex("\\b(mi (mama|papa|herman[oa]|hij[oa]|abuel[oa]|ti[oa]|prim[oa]|amig[oa]|jef[ea]|ex|perr[oa]|gat[oa]|novi[oa])|nuestro|nuestra|nos conocimos|aniversario|tengo (un|una|dos|tres) (perr|gat|hij|herman))")
    private val FUTURO = Regex("\\b(manana|pasado manana|la semana que (viene|entra)|la proxima semana|voy a|tengo (que|examen|cita|junta|entrevista|vuelo|partido)|el (lunes|martes|miercoles|jueves|viernes|sabado|domingo)|el \\d{1,2} de)\\b")
    private val PASADO = Regex("\\b(ayer|fui|fue|gane|perdi|pase|reprobe|termine|cortamos|me (aceptaron|corrieron|dieron|robaron|dejo|contrataron|mude))\\b")
    /** Datos que solo pueden tener un valor: el nuevo corrige al anterior. */
    private val UNICOS = listOf("me llamo", "mi nombre es", "vivo en", "trabajo (?:en|de|como)", "estudio", "mi cumple(?:anos)?", "mi \\w+ favorit[oa]", "mi \\w+ se llaman?", "tengo \\d+ anos").map { Regex("\\b$it\\b") }

    fun clasificar(r: Recuerdo): Clase {
        val t = Motor.doblar(r.text)
        return when { FUTURO.containsMatchIn(t) && !PASADO.containsMatchIn(t) -> Clase.PLAN; GENTE.containsMatchIn(t) -> Clase.RELACION; GUSTO.containsMatchIn(t) -> Clase.GUSTO; PASADO.containsMatchIn(t) -> Clase.SUCESO; else -> Clase.DATO }
    }

    /** Le pone clase y, si es un plan con fecha, para cuándo es. */
    fun preparar(r: Recuerdo): Recuerdo { val c = clasificar(r); return r.copy(tipo = c.clave, para = if (c == Clase.PLAN) Fechas.leer(r.text, r.at)?.a ?: 0 else 0) }

    private fun raices(t: String) = Regex("[a-z0-9ñ]{3,}").findAll(Motor.doblar(t)).map { it.value.take(6) }.toSet()
    fun parecido(a: String, b: String): Float { val x = raices(a); val y = raices(b); return if (x.isEmpty() || y.isEmpty()) 0f else x.intersect(y).size.toFloat() / x.union(y).size }
    private fun unico(t: String): String? { val d = Motor.doblar(t); return UNICOS.firstNotNullOfOrNull { r -> r.find(d)?.value } }

    /** Agrega sin repetir. Si dice casi lo mismo o corrige un dato, se queda el nuevo. */
    fun sumar(l: List<Recuerdo>, n: Recuerdo): List<Recuerdo> {
        val u = if (n.tipo == Clase.RESUMEN.clave) null else unico(n.text)
        val quedan = l.filterNot { v -> v.tipo != Clase.RESUMEN.clave && n.tipo != Clase.RESUMEN.clave && (parecido(v.text, n.text) >= .75f || (u != null && unico(v.text) == u)) || v.text == n.text }
        val t = quedan + n
        return if (t.size <= TOPE) t else (t.filter { !it.stable }.minByOrNull { it.at } ?: t.first()).let { t - it }
    }

    fun buscar(l: List<Recuerdo>, q: String): List<Recuerdo> { val r = raices(q); val d = Motor.doblar(q.trim()); return if (d.isEmpty()) l else l.map { it to (raices(it.text).count { w -> r.any { w.startsWith(it) || it.startsWith(w) } } + if (d in Motor.doblar(it.text)) 2 else 0) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first } }

    /** Un plan suyo que ya llegó y por el que todavía no se le ha preguntado. */
    fun porSeguir(l: List<Recuerdo>, t: Long) = l.lastOrNull { it.tipo == Clase.PLAN.clave && !it.seguido && it.para in 1..t && t - it.para < 36 * 3_600_000L }
}
