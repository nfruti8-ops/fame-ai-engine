package mx.fame.app.nucleo

import java.text.Normalizer
import java.util.Calendar
import java.util.TimeZone
import kotlinx.serialization.json.Json

/**
 * Las reglas que la app aplica antes de enviar. Los patrones salen del motor en Python (`exportar.py`) y deciden igual que él:
 * lo comprueba `MotorTest` frase por frase. Generar respuestas es trabajo exclusivo del servidor.
 */
class Motor(json: String) {
    private val d = JSON.decodeFromString<Datos>(json)
    val personajes = d.characters
    val ayuda = d.ayuda
    private val rx = d.rx.mapValues { patron(it.value[0], it.value[1]) }
    private val sensibles = d.sensitive.map { patron(it[0], it[1]) }

    /** Cómo se llama y dónde vive alguien de la red de IA. Lo pone [Fame], que guarda a quienes ya conociste. */
    var deLaRed: (String) -> Personaje? = { null }
    fun personaje(slug: String): Personaje = personajes.firstOrNull { it.slug == slug } ?: deLaRed(slug) ?: throw NoSuchElementException(slug)
    fun existe(slug: String) = personajes.any { it.slug == slug } || deLaRed(slug) != null

    private fun hay(n: String, t: String) = rx.getValue(n).containsMatchIn(t)

    fun crisis(texto: String): Boolean {
        val t = PQ.replace(doblar(texto), "por que").replace(KE, "qu").replace("k", "c")
        return hay("CRISIS", t.trim().split(ESPACIOS).filter { it.isNotEmpty() }.joinToString(" "))
    }

    private fun menor(t: String) = rx.getValue("MINOR").findAll(t).any { m ->
        val n = m.groups[2]?.value
        n == null || n in d.edades || (n.toIntOrNull() ?: 0) in 8..17
    }

    class Revision(val marcas: Set<String>, val bloqueado: Boolean)

    fun revisar(texto: String): Revision {
        val t = doblar(texto)
        val f = linkedSetOf<String>()
        var bloquea = false
        if (crisis(texto)) f += "crisis"
        if (menor(t)) f += "minor_signal"
        if (hay("SEXUAL", t)) { f += "sexual"; if (hay("CHILD", t) || "minor_signal" in f) bloquea = true }
        if (hay("INJECTION", t)) f += "injection"
        if (hay("ASKS_AI", t)) f += "asks_ai"
        if (hay("ABUSE", t)) f += "abuse"
        return Revision(f, bloquea)
    }

    /** ¿Vale la pena guardarlo? Nunca contraseñas, tarjetas, salud, creencias ni contenido íntimo. */
    fun recordar(texto: String, ahora: Long): Recuerdo? {
        val t = doblar(texto)
        if ('?' in texto || PALABRA.findAll(t).count() < 3 || texto.length > 240) return null
        if (hay("SARCASM", t) || hay("INJECTION", t) || crisis(texto) || sensibles.any { it.containsMatchIn(t) }) return null
        val estable = ESTABLE.containsMatchIn(t)
        return if (estable || SUCESO.containsMatchIn(t)) Recuerdo(texto.trim(), ahora, estable) else null
    }

    /** Contraseñas, tarjetas, salud, creencias o algo íntimo: no se guarda ni aunque lo pidas. */
    fun delicado(texto: String) = doblar(texto).let { t -> sensibles.any { it.containsMatchIn(t) } }

    /** Lo que hace ahora mismo, según su horario real y su zona. */
    fun actividad(p: Personaje, ahora: Long): String {
        val b = bloque(p, ahora) ?: return "tiempo libre"
        return if (b.kind == "sleep") "en la cama, viendo el celular antes de dormir" else b.activity
    }

    fun bloque(p: Personaje, ahora: Long): Bloque? {
        val c = Calendar.getInstance(TimeZone.getTimeZone(p.timezone)).apply { timeInMillis = ahora }
        val dia = (c[Calendar.DAY_OF_WEEK] + 5) % 7
        val min = c[Calendar.HOUR_OF_DAY] * 60 + c[Calendar.MINUTE]
        fun en(s: String) = s.substring(0, 2).toInt() * 60 + s.substring(3, 5).toInt()
        return p.schedule.find {
            val a = en(it.start)
            val z = en(it.end).let { m -> if (m == 0) 1440 else m }
            if (z > a) dia in it.days && min in a until z else (dia in it.days && min >= a) || ((dia + 6) % 7 in it.days && min < z)
        }
    }

    companion object {
        val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        private val PQ = Regex("(?<![a-z0-9_])[xp]q(?![a-z0-9_])")
        private val KE = Regex("k(?=[ei])")
        private val ESPACIOS = Regex("\\s+")
        private val PALABRA = Regex("[a-zñ]{3,}")
        private val MARCAS = Regex("(?!\\uFE0F)\\p{M}")
        private val REPETIDAS = Regex("(\\p{L})\\1{2,}")
        private val ESTABLE = Regex("\\b(me llamo|vivo en|soy de|trabajo (en|de|con|como)|estudio|tengo (un|una|dos|tres|novi[oa]|perr|gat|hij|herman)|mi \\w+ se llaman?|me (encanta|fascina|choca|gusta)|(?<!te )(odio|adoro|amo)|soy alergic[oa]|cumplo|mi cumple|favorit[oa]s?)\\b")
        private val SUCESO = Regex("\\b(manana|pasado manana|la semana que (viene|entra)|el (lunes|martes|miercoles|jueves|viernes|sabado|domingo)|ayer|por fin|gane|perdi|reprobe|pase|me (aceptaron|corrieron|dieron|robaron|dejo|contrataron|mude)|termine|cortamos)\\b")

        fun doblar(t: String): String = REPETIDAS.replace(MARCAS.replace(Normalizer.normalize(t.lowercase(), Normalizer.Form.NFKD), ""), "$1")

        /** Los patrones vienen escritos para JavaScript; aquí solo cambia la forma de dar las banderas. */
        private fun patron(src: String, f: String) = Regex(src, if ('i' in f) setOf(RegexOption.IGNORE_CASE) else emptySet())
    }
}
