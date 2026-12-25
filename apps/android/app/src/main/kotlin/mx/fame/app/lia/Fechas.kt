package mx.fame.app.lia

import java.util.Calendar
import mx.fame.app.nucleo.Motor

/** Entiende «mañana a las 5», «el lunes en la noche», «en media hora» o «el 3 de mayo». No adivina: si no hay fecha, devuelve null. */
object Fechas {
    class Hallada(val a: Long, val conHora: Boolean, /** El texto sin las palabras de la fecha. */ val resto: String)

    private val NUM = mapOf("un" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12, "quince" to 15, "veinte" to 20, "treinta" to 30)
    private val N = "(\\d{1,3}|${NUM.keys.joinToString("|")})"
    private val DIAS = listOf("domingo", "lunes", "martes", "miercoles", "jueves", "viernes", "sabado")
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private val EN = Regex("\\b(?:en|dentro de) $N (minutos?|mins?|horas?|dias?|semanas?)\\b(?: y media\\b)?")
    private val MEDIA = Regex("\\b(?:en|dentro de) media hora\\b")
    private val HORA = Regex("\\ba las? $N(?:[:.](\\d{2})| y (media|cuarto|$N))?(?: ?(?:hrs|horas))?(?: ?(am|pm|a\\.m\\.|p\\.m\\.)| (?:de|en) la (manana|tarde|noche|madrugada))?(?![\\w])")
    private val PARTE = Regex("\\b(?:en|por) la (manana|tarde|noche)\\b|\\bal? medio ?dia\\b|\\ba medianoche\\b")
    private val RELATIVO = Regex("\\b(pasado manana|manana|hoy)\\b")
    private val SEMANA = Regex("\\b(?:el |este |el proximo )(${DIAS.joinToString("|")})(?: que (?:viene|entra))?\\b")
    private val FECHA = Regex("\\bel (?:dia )?(\\d{1,2})(?: de (${MESES.joinToString("|")}))?\\b")
    private val PROXIMA = Regex("\\bla (?:proxima semana|semana que (?:viene|entra))\\b")

    /** Sin acentos y en minúsculas, pero con las mismas posiciones que el original. */
    fun liso(t: String) = buildString { for (c in t) append(when (val x = c.lowercaseChar()) { 'á' -> 'a'; 'é' -> 'e'; 'í' -> 'i'; 'ó' -> 'o'; 'ú', 'ü' -> 'u'; 'ñ' -> 'n'; else -> x }) }
    private fun num(s: String) = s.toIntOrNull() ?: NUM[s] ?: 0

    fun leer(texto: String, ahora: Long): Hallada? {
        val t = liso(texto); val usados = ArrayList<IntRange>(); fun toma(m: MatchResult): MatchResult { usados += m.range; return m }
        val c = Calendar.getInstance().apply { timeInMillis = ahora; set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        fun fin(conHora: Boolean): Hallada { val s = StringBuilder(texto); usados.sortedByDescending { it.first }.forEach { s.delete(it.first, it.last + 1) }; return Hallada(c.timeInMillis, conHora, s.replace(Regex("\\s+"), " ").trim(' ', ',', '.')) }

        MEDIA.find(t)?.let { toma(it); c.add(Calendar.MINUTE, 30); return fin(true) }
        EN.find(t)?.let { m ->
            toma(m); val n = num(m.groupValues[1]); val u = m.groupValues[2]; val media = m.value.endsWith("y media")
            when { u.startsWith("min") -> c.add(Calendar.MINUTE, n); u.startsWith("hora") -> c.add(Calendar.MINUTE, n * 60 + if (media) 30 else 0); u.startsWith("dia") -> c.add(Calendar.DAY_OF_YEAR, n); else -> c.add(Calendar.DAY_OF_YEAR, 7 * n) }
            if (u.startsWith("min") || u.startsWith("hora")) return fin(true)
        }
        val h = HORA.find(t)?.let(::toma)
        val libre = StringBuilder(t).also { s -> usados.forEach { r -> r.forEach { i -> s.setCharAt(i, '·') } } }.toString() // «9 de la mañana» no es el día de mañana
        val parte = if (h == null) PARTE.find(libre)?.let(::toma)?.value else null
        val sinParte = if (parte == null) libre else StringBuilder(libre).also { s -> usados.last().forEach { i -> s.setCharAt(i, '·') } }.toString()
        var dia = usados.any { EN.matches(t.substring(it)) }
        RELATIVO.find(sinParte)?.let { toma(it); dia = true; c.add(Calendar.DAY_OF_YEAR, when (it.value) { "hoy" -> 0; "manana" -> 1; else -> 2 }) }
            ?: SEMANA.find(sinParte)?.let { toma(it); dia = true; val q = DIAS.indexOf(it.groupValues[1]) + 1; val f = (q - c[Calendar.DAY_OF_WEEK] + 7) % 7; c.add(Calendar.DAY_OF_YEAR, if (f == 0) 7 else f) }
            ?: PROXIMA.find(sinParte)?.let { toma(it); dia = true; c.add(Calendar.DAY_OF_YEAR, 7) }
            ?: FECHA.find(sinParte)?.let { m ->
                val d = m.groupValues[1].toInt(); val mes = MESES.indexOf(m.groupValues[2]); if (d !in 1..31) return@let
                val x = c.clone() as Calendar; x.isLenient = false; if (mes >= 0) { x[Calendar.DAY_OF_MONTH] = 1; x[Calendar.MONTH] = mes }; x[Calendar.DAY_OF_MONTH] = d
                val bien = runCatching { x.timeInMillis }.getOrNull() ?: return@let
                if (diaDe(bien) < diaDe(ahora)) { if (mes >= 0) x.add(Calendar.YEAR, 1) else x.add(Calendar.MONTH, 1) }
                toma(m); dia = true; c.timeInMillis = x.timeInMillis
            }
        if (!dia && h == null && parte == null) return null
        if (h != null) {
            var hr = num(h.groupValues[1]); if (hr > 23) return null
            val min = h.groupValues[2].toIntOrNull() ?: when (h.groupValues[3]) { "" -> 0; "media" -> 30; "cuarto" -> 15; else -> num(h.groupValues[3]) }; if (min > 59) return null
            val suf = h.groupValues[5].take(1); val q = h.groupValues[6]
            val claro = suf.isNotEmpty() || q.isNotEmpty() || hr > 12 || hr == 0
            if (suf == "p" || q == "tarde" || q == "noche") { if (hr < 12) hr += 12 else if (hr == 12 && q == "noche") { hr = 0; c.add(Calendar.DAY_OF_YEAR, 1) } } else if (suf == "a" || q == "manana" || q == "madrugada") { if (hr == 12) hr = 0 } else if (!claro && hr in 1..6) hr += 12
            c[Calendar.HOUR_OF_DAY] = hr; c[Calendar.MINUTE] = min
            if (c.timeInMillis <= ahora) { if (!claro && hr < 12 && diaDe(c.timeInMillis) == diaDe(ahora)) c.add(Calendar.HOUR_OF_DAY, 12); if (c.timeInMillis <= ahora && !(dia && diaDe(c.timeInMillis) == diaDe(ahora))) c.add(Calendar.DAY_OF_YEAR, 1) }
            return if (c.timeInMillis > ahora) fin(true) else null
        }
        c[Calendar.MINUTE] = 0
        c[Calendar.HOUR_OF_DAY] = when { parte == null -> 9; "tarde" in parte -> 16; "noche" in parte && "media" !in parte -> 20; "medianoche" in parte -> { c.add(Calendar.DAY_OF_YEAR, 1); 0 }; "manana" in parte -> 9; else -> 12 }
        if (c.timeInMillis <= ahora) { if (parte != null && !dia) c.add(Calendar.DAY_OF_YEAR, 1) else return if (dia) Hallada(ahora, false, fin(false).resto) else null }
        return fin(parte != null)
    }
    private fun diaDe(t: Long) = Calendar.getInstance().run { timeInMillis = t; get(Calendar.YEAR) * 1000 + get(Calendar.DAY_OF_YEAR) }
}
