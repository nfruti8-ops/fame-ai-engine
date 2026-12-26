package mx.fame.app.lia

import kotlinx.serialization.Serializable
import mx.fame.app.nucleo.Recuerdo

/** Lo único que la app sabe hacer por ti. Nada de esto manda mensajes a otras personas, paga ni toca otras cuentas. */
enum class Herramienta(val clave: String, val titulo: String, val hace: String, /** Pide permiso siempre, aunque se haya elegido «sin preguntar». */ val delicada: Boolean) {
    RECORDATORIO("recordatorio", "Recordatorios", "Te avisa a la hora que le digas", false),
    INVESTIGAR("investigar", "Investigar", "Busca en Wikipedia y Google Noticias, y abre los enlaces que le des", true),
    PUBLICAR("publicar", "Programar publicaciones", "Deja lista una publicación en su perfil", true),
    RECORDAR("recordar", "Guardar recuerdos", "Anota algo que le pides que no olvide", false),
    OLVIDAR("olvidar", "Olvidar", "Borra un recuerdo", true),
}
enum class Permiso { PREGUNTAR, SOLO, NUNCA }

@Serializable data class Recordatorio(val id: String, val texto: String, val a: Long, val de: String)
@Serializable data class Hecho(val id: String, val herramienta: String, val texto: String, val a: Long, val bien: Boolean, val resultado: String)

/** Lo que se entendió de un mensaje. Todavía no se ha hecho nada. */
data class Propuesta(val que: Herramienta, val texto: String, val cuando: Long = 0, val recuerdo: Recuerdo? = null)

/** Planeador por reglas: entiende unas cuantas formas de pedir cada cosa y, ante la duda, no propone nada. */
object Planeador {
    private const val ANTES = "^(?:(?:oye|amor|lia|porfa|por favor|porfis|me haces un favor|puedes|podrias|me puedes|ey|hey|mi amor)[,: ]+)*"
    private val RECUERDAME = Regex("$ANTES(?:recuerdame|recordarme|acuerdame|avisame|avisarme|hazme acordar|ponme un recordatorio|pon un recordatorio|no me dejes olvidar)\\b(?: (?:que|de que|de|para que|para))?\\s*")
    private val INVESTIGA = Regex("$ANTES(?:investiga(?:me)?|investigar|averigua(?:me)?|busca(?:me)? en (?:internet|la web|google)|busca(?:me)? informacion (?:de|sobre|acerca de))\\b[:,]?(?: (?:sobre|acerca de))?\\s*")
    private val ANOTA = Regex("$ANTES(?:acuerdate|recuerda|anota|apunta|guarda|no olvides|no se te olvide)(?: de)? que\\s+")
    private val OLVIDA = Regex("$ANTES(?:olvida(?:te)?|borra)(?: de)? (?:que|lo de que|lo del|lo de)\\s+")
    private val PUBLICA = Regex("$ANTES(?:programa|publica|sube|pon) (?:una |un )?(?:publicacion|post|estado)\\b(.*?)\\bque diga:?\\s+")

    fun detectar(texto: String, ahora: Long, recuerdos: List<Recuerdo>): Propuesta? {
        val o = texto.trim(); if (o.length > 400) return null; val t = Fechas.liso(o)
        PUBLICA.find(t)?.let { m ->
            val dice = o.substring(m.range.last + 1).trim('«', '»', '"', ' '); val f = Fechas.leer(o.substring(m.groups[1]!!.range), ahora) ?: return null
            return if (dice.length < 2 || !f.conHora) null else Propuesta(Herramienta.PUBLICAR, dice, f.a)
        }
        RECUERDAME.find(t)?.let { m ->
            val f = Fechas.leer(o.substring(m.range.last + 1), ahora) ?: return null
            val q = f.resto.replace(Regex("^(que|de que|de|para)\\s+", RegexOption.IGNORE_CASE), "").trim(); if (q.length < 3 || f.a <= ahora) return null
            return Propuesta(Herramienta.RECORDATORIO, q.replaceFirstChar { it.uppercase() }, f.a)
        }
        INVESTIGA.find(t)?.let { m -> val q = o.substring(m.range.last + 1).trim(' ', '.', ','); return if (q.length < 3) null else Propuesta(Herramienta.INVESTIGAR, q.take(300)) }
        ANOTA.find(t)?.let { m -> val q = o.substring(m.range.last + 1).trim(); return if (q.length < 4 || '?' in q) null else Propuesta(Herramienta.RECORDAR, q.take(240).replaceFirstChar { it.uppercase() }) }
        OLVIDA.find(t)?.let { m -> val r = Memoria.buscar(recuerdos, o.substring(m.range.last + 1)).firstOrNull() ?: return null; return Propuesta(Herramienta.OLVIDAR, r.text, recuerdo = r) }
        return null
    }
}
