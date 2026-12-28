package mx.fame.app.lia

import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import mx.fame.app.nucleo.Cuaderno
import mx.fame.app.nucleo.Motor
import mx.fame.app.nucleo.Platica

/** Lo que LÍA AGENTE puede usar en este teléfono. Cada una se apaga y se prende por separado; apagada, ni siquiera sabe que existe. */
enum class Mano(val titulo: String, val hace: String, val usa: List<String>) {
    INTERNET("Internet", "Busca en DuckDuckGo y Google Noticias y lee páginas públicas. Solo sale lo que busca, sin tu nombre", listOf("buscar", "leer_pagina", "cambio")),
    CUENTAS("Cuentas exactas", "Las hace con calculadora, no de memoria", listOf("calcular")),
    TAREAS("Planes y tareas", "Divide un trabajo en pasos y lleva tus pendientes", listOf("plan", "tareas", "tarea_nueva", "tarea_cambia")),
    AVISOS("Recordatorios", "Tu teléfono te avisa a la hora que le digas", listOf("recordatorio")),
    MEMORIA("Memoria del trabajo", "Guarda datos y decisiones, y busca en lo que ya platicaron", listOf("recordar", "decidir", "buscar_memoria")),
    ARCHIVOS("Archivos", "Lee y escribe solo en la carpeta de cada proyecto, dentro de FAME", listOf("archivos", "leer_archivo", "guardar_archivo", "agregar_archivo", "cambiar_archivo", "borrar_archivo")),
    PROGRAMAS("Probar programas", "Corre JavaScript encerrado: sin internet, sin tus archivos y por pocos segundos", listOf("correr_js")),
}

/** Un paso de un trabajo: qué pensó, qué usó, con qué y qué salió. */
@Serializable
data class Paso(val usa: String, val con: JsonObject = JsonObject(emptyMap()), val piensa: String = "", /** En qué parte del plan va. */ val paso: Int = 0, /** Lo que escribió para un archivo. */ val cuerpo: String = "", val salio: String = "", val a: Long = 0, val tardo: Long = 0, val mal: Boolean = false, /** Dijiste que sí a este paso. */ val permitido: Boolean = false, /** El archivo no cupo completo en un paso. */ val cortado: Boolean = false) {
    fun dato(k: String) = (con[k] as? JsonPrimitive)?.content.orEmpty()
    fun lista(k: String) = (con[k] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }
    /** Borrar siempre se pregunta, sin importar qué más esté permitido. */
    val delicado get() = usa == "borrar_archivo" || usa == "tarea_cambia" && dato("estado") == "borrar"
}

/** De dónde salió algo. Su número es su lugar en la plática, así «[2]» siempre es la misma página. */
@Serializable data class Sitio(val titulo: String, val sitio: String, val url: String)

@Serializable enum class Va(val dice: String) { PENDIENTE("pendiente"), EN_CURSO("en curso"), HECHA("hecha") }
@Serializable data class Tarea(val n: Int, val titulo: String, val va: Va = Va.PENDIENTE, /** 0 alta, 1 normal, 2 baja. */ val prioridad: Int = 1, val para: Long = 0, val conHora: Boolean = false, /** El número de la tarea grande de la que es parte. */ val de: Int = 0, val proyecto: String = "", val a: Long = 0, val hecha: Long = 0)
@Serializable data class Proyecto(val id: String, val nombre: String, val a: Long)

/** Los archivos de cada proyecto, en la carpeta privada de la app. Lo que se borra o se reemplaza pasa a la papelera. */
class Archivos(private val raiz: File) {
    private fun carpeta(p: String) = File(raiz, "archivos/" + p.ifEmpty { "general" }).apply { mkdirs() }
    private val papelera get() = File(raiz, "papelera").apply { mkdirs() }

    fun lista(p: String): List<File> = File(raiz, "archivos/" + p.ifEmpty { "general" }).listFiles().orEmpty().filter { it.isFile }.sortedByDescending { it.lastModified() }
    /** Sin importar mayúsculas ni acentos: «Ventas.csv» y «ventas.csv» son el mismo. */
    fun hallar(p: String, nombre: String): File? = lista(p).let { l -> l.find { it.name == nombre.trim() } ?: l.find { Motor.doblar(it.name) == Motor.doblar(nombre.trim()) } }
    fun leer(p: String, nombre: String): String? = hallar(p, nombre)?.readText()
    /** Devuelve el archivo, o lanza si el nombre o el tamaño no se valen. */
    fun guardar(p: String, nombre: String, texto: String): File {
        val n = limpio(nombre) ?: throw IOException("ese nombre no se puede usar; usa letras, números y puntos, como lista.txt"); if (texto.length > TOPE) throw IOException("es muy largo: el máximo son ${TOPE / 1000} mil letras")
        val f = hallar(p, n) ?: File(carpeta(p), n).also { if (lista(p).size >= MUCHOS) throw IOException("ya hay $MUCHOS archivos en este proyecto") }
        if (f.exists()) { if (f.readText() == texto) return f; tirar(p, f, false) }
        val t = File(f.parentFile, "." + f.name + ".tmp"); t.writeText(texto); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }
        if (f.readText() != texto) throw IOException("no se pudo escribir"); return f
    }
    fun borrar(p: String, nombre: String): Boolean { val f = hallar(p, nombre) ?: return false; tirar(p, f, true); return !f.exists() }

    private fun tirar(p: String, f: File, quitar: Boolean) {
        var t = System.currentTimeMillis(); while (File(papelera, "$t~${p.ifEmpty { "general" }}~${f.name}").exists()) t++
        val d = File(papelera, "$t~${p.ifEmpty { "general" }}~${f.name}"); f.copyTo(d); if (quitar) f.delete()
        papelera.listFiles().orEmpty().sortedByDescending { it.name }.drop(EN_PAPELERA).forEach { it.delete() }
    }
    class Tirado(val f: File, val a: Long, val nombre: String)
    fun tirados(p: String) = File(raiz, "papelera").listFiles().orEmpty().mapNotNull { f -> f.name.split('~', limit = 3).takeIf { it.size == 3 && it[1] == p.ifEmpty { "general" } }?.let { Tirado(f, it[0].toLongOrNull() ?: 0, it[2]) } }.sortedByDescending { it.a }
    /** Vuelve a su lugar. Lo que hubiera con ese nombre pasa a la papelera. */
    fun recuperar(p: String, x: Tirado) { val t = x.f.readText(); guardar(p, x.nombre, t); x.f.delete() }
    fun borrarProyecto(p: String) { if (p.isNotEmpty()) File(raiz, "archivos/$p").deleteRecursively() }

    companion object {
        const val TOPE = 200_000; const val MUCHOS = 200; const val EN_PAPELERA = 60
        val DE_TEXTO = setOf("txt", "md", "csv", "json", "js", "mjs", "ts", "html", "css", "xml", "svg", "py", "lua", "luau", "java", "kt", "sql", "sh", "yml", "yaml", "ini", "log", "tsv", "srt")
        /** Un nombre sin carpetas ni rarezas. Sin terminación conocida queda como .txt. null si no sirve. */
        fun limpio(n: String): String? {
            val x = n.trim().trim('«', '»', '"', '\'').replace('\\', '/').substringAfterLast('/').replace(Regex("[^\\p{L}\\p{N}._ -]"), "").replace(Regex("\\s+"), " ").trim(' ', '.').take(80); if (x.isEmpty() || x.none { it.isLetterOrDigit() }) return null
            return if (x.substringAfterLast('.', "").lowercase() in DE_TEXTO) x else "$x.txt".takeLast(80)
        }
    }
}

/** Qué salió de un paso. */
class Salio(val texto: String, val bien: Boolean = true)

/** Las manos de LÍA AGENTE: hace un paso y devuelve en texto lo que de verdad pasó. No manda mensajes, no paga, no entra a cuentas y no sale de su carpeta. */
class Manos(
    private val archivos: Archivos, private val red: () -> Investigador, private val libro: () -> Cuaderno, private val anotar: ((Cuaderno) -> Cuaderno) -> Unit,
    private val platicas: () -> Sequence<Platica>, private val recordar: (String) -> Boolean, private val avisar: (String, Long) -> Boolean, private val correr: suspend (String) -> String,
    private val ahora: () -> Long = System::currentTimeMillis,
) {
    /** [sitio] apunta una página en la plática y devuelve su número. [pide] es lo último que pidió la persona. */
    suspend fun hacer(p: Paso, en: Platica, pide: String, sitio: (Sitio) -> Int): Salio = try {
        val pr = en.proyecto
        when (p.usa) {
            "buscar" -> {
                val q = p.dato("consulta").trim(); if (q.length < 2) no("Falta qué buscar.") else {
                    val l = red().enlaces(q)
                    if (l.isEmpty()) no(if (en.pasos.any { it.usa == "buscar" && it.mal }) "Sin resultados otra vez. Ya no busques. Si es algo que sabes explicar, contéstalo y di que no lo confirmaste en internet; si es un dato que no sabes, dile que no lo encontraste." else "Sin resultados. Prueba con otras palabras.")
                    else {
                        // Se lo recuerda aquí, justo cuando decide qué sigue: en las reglas de arriba no siempre hace caso y vuelve a buscar lo mismo.
                        val nota = if (l.all { f -> en.sitios.any { it.url == f.url } }) "(Son los mismos de antes: ya no busques, ábrelos con leer_pagina.)" else "(Son resúmenes. Para datos exactos abre los que sirvan con leer_pagina, hasta 3 de una vez.)"
                        Salio(l.joinToString("\n") { f -> "[${sitio(Sitio(f.titulo.take(140), f.sitio, f.url))}] ${f.titulo.take(90)} (${f.sitio}${if (f.fecha.isEmpty()) "" else ", " + f.fecha})\n${if (f.soloTitular) "Solo es un titular." else f.texto.take(190)}" } + "\n" + nota)
                    }
                }
            }
            "leer_pagina" -> {
                val varias = p.dato("cual").let { x -> if (Regex("[\\s\\[\\]\\d,;y]+").matches(x)) Regex("\\d+").findAll(x).mapNotNull { n -> n.value.toIntOrNull()?.let { en.sitios.getOrNull(it - 1) } }.distinct().take(3).toList() else emptyList() }
                val c = p.dato("cual").trim().trim('[', ']', '.'); val u = c.toIntOrNull()?.let { en.sitios.getOrNull(it - 1)?.url } ?: c.takeIf { x -> x.startsWith("http") && (en.sitios.any { it.url == x } || en.lineas.any { l -> l.mio && x in l.texto }) } ?: en.sitios.lastOrNull { it.sitio.length > 4 && it.sitio in c }?.url
                fun pinta(f: Fuente, u: String, titulo: Int) = "[${sitio(Sitio(f.titulo, f.sitio, u))}] ${f.titulo.take(titulo)} (${f.sitio}${if (f.fecha.isEmpty()) "" else ", " + f.fecha})\n${f.texto}"
                if (varias.size > 1) { // las lee a la vez y reparte el espacio; si una falla, sirven las demás
                    val l = coroutineScope { varias.map { s -> async { try { red().abrir(s.url, "$pide ${p.piensa}", LEE * 12 / 10 / varias.size) } catch (_: IOException) { null } } }.awaitAll() }
                    Salio(varias.zip(l).joinToString("\n\n") { (s, f) -> if (f == null) "[${sitio(s)}] ${s.sitio}: no se pudo abrir." else pinta(f, s.url, 80) }, l.any { it != null })
                }
                // Una dirección que no salió de una búsqueda ni la escribió la persona pudo venir de una página con trampa: no se abre.
                else if (u == null) no("Esa página no está entre los resultados ni la escribió la persona. " + if (en.sitios.isEmpty()) "Busca primero y usa el número." else "Usa solo el número: ${en.sitios.withIndex().toList().takeLast(8).joinToString(", ") { "${it.index + 1} es ${it.value.sitio}" }}.")
                else Salio(pinta(red().abrir(u, "$pide ${p.piensa}", LEE), u, 140))
            }
            "cambio" -> {
                val de = p.dato("de").uppercase(); val a = p.dato("a").uppercase(); if (!Regex("[A-Z]{3}").matches(de) || !Regex("[A-Z]{3}").matches(a)) no("Usa claves de tres letras, como USD y MXN.")
                else { val (v, f, s) = red().cambio(de, a); val n = sitio(Sitio("Tipo de cambio $de a $a", s, if (s == "frankfurter.dev") "https://frankfurter.dev" else "https://www.exchangerate-api.com")); Salio("[$n] 1 $de = ${"%.4f".format(Locale.US, v).trimEnd('0').trimEnd('.')} $a, al $f ($s)") }
            }
            "plan" -> { val l = p.lista("pasos").map { it.trim() }.filter { it.isNotEmpty() }; if (l.size < 2) no("Un plan lleva de 2 a 6 pasos.") else Salio("Plan apuntado, ${l.size} pasos. Sigue con el 1.") }
            "tareas" -> Salio(lista(pr).ifEmpty { "No hay tareas." })
            "tarea_nueva" -> nueva(p, pr)
            "tarea_cambia" -> cambia(p)
            "recordatorio" -> {
                val f = cuando(p.dato("cuando")); val q = p.dato("que").trim().replaceFirstChar { it.uppercase() }
                if (q.length < 2) no("Falta de qué avisarle.") else if (f == null) no("No entendí cuándo. Escríbelo como «mañana a las 9 de la mañana» o «2027-01-05 09:00»; si no dijo cuándo, pregúntale.") else if (f.a <= ahora()) no("Esa hora ya pasó. Pregúntale para cuándo lo quiere.")
                else if (avisar(q, f.a)) Salio("Listo: su teléfono le avisa el ${dia(f.a, true)}${if (f.conHora) "" else "; no dijo hora, quedó a las ${hora(f.a)}"}.") else no("No se pudo guardar el recordatorio.")
            }
            "recordar" -> p.dato("dato").trim().let { d -> if (recordar(d)) Salio("Guardado.") else no("No se guardó: es muy corto, ya no caben más o no está permitido.") }
            "decidir" -> decidir(p, pr)
            "buscar_memoria" -> withContext(Dispatchers.IO) { val l = memoria(p.dato("que"), en); if (l.isEmpty()) no("No hay nada sobre eso.") else Salio(l.joinToString("\n")) }
            "archivos" -> withContext(Dispatchers.IO) { val l = archivos.lista(pr); if (l.isEmpty()) Salio("No hay archivos.") else Salio(l.take(40).joinToString("\n") { "${it.name} (${it.length()} letras, ${dia(it.lastModified(), false)})" }) }
            "leer_archivo" -> withContext(Dispatchers.IO) {
                val t = archivos.leer(pr, p.dato("nombre")); val i = p.dato("desde").toIntOrNull()?.coerceAtLeast(0) ?: 0
                when { t == null -> faltaArchivo(pr, p); t.isEmpty() -> Salio("El archivo está vacío."); i >= t.length -> no("Ya no hay más: tiene ${t.length} letras."); else -> Salio(t.substring(i, minOf(t.length, i + LEE)) + if (t.length > i + LEE) "\n… (van ${i + LEE} de ${t.length} letras; para seguir usa desde ${i + LEE})" else "") }
            }
            "guardar_archivo" -> withContext(Dispatchers.IO) { val t = sinCerca(p.cuerpo); if (t.isBlank()) no("El contenido llegó vacío.") else { val habia = archivos.hallar(pr, p.dato("nombre")) != null; val f = archivos.guardar(pr, p.dato("nombre"), t); Salio("${if (habia) "Reemplazado" else "Guardado"} «${f.name}»: ${t.length} letras.${sigue(p, t)}") } }
            "agregar_archivo" -> withContext(Dispatchers.IO) {
                val f = archivos.hallar(pr, p.dato("nombre")); val t = sinCerca(p.cuerpo); val antes = f?.readText().orEmpty()
                if (t.isBlank()) no("El contenido llegó vacío.") else if (antes.isNotEmpty() && antes.trimEnd().endsWith(t.trim())) Salio("Eso ya estaba al final.") else { val x = archivos.guardar(pr, f?.name ?: p.dato("nombre"), if (antes.isEmpty()) t else antes.trimEnd('\n') + "\n" + t); Salio("Agregado a «${x.name}»: ahora tiene ${x.readText().length} letras.${sigue(p, t)}") }
            }
            "cambiar_archivo" -> withContext(Dispatchers.IO) {
                val f = archivos.hallar(pr, p.dato("nombre")); val busca = p.dato("busca"); val t = f?.readText().orEmpty(); val veces = if (busca.isEmpty()) 0 else t.windowed(busca.length).count { it == busca }
                if (f == null) faltaArchivo(pr, p) else if (veces == 0) no("«busca» no está igual en el archivo. Léelo y cópialo tal cual.") else if (veces > 1) no("Eso aparece $veces veces. Copia un pedazo más largo para que sea uno solo.") else { archivos.guardar(pr, f.name, t.replaceFirst(busca, p.dato("pon"))); Salio("Cambiado en «${f.name}».") }
            }
            "borrar_archivo" -> withContext(Dispatchers.IO) { val f = archivos.hallar(pr, p.dato("nombre")); if (f == null) faltaArchivo(pr, p) else if (archivos.borrar(pr, f.name)) Salio("«${f.name}» se fue a la papelera; ahí se puede recuperar.") else no("No se pudo borrar.") }
            "correr_js" -> { val t = withContext(Dispatchers.IO) { archivos.leer(pr, p.dato("nombre")) }; if (t == null) faltaArchivo(pr, p) else correr(t).let { r -> Salio(r.take(LEE), "Error" !in r.lineSequence().lastOrNull().orEmpty()) } }
            else -> no("Esa herramienta no existe en este teléfono.")
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { no("No se pudo: ${e.message ?: "falló"}.") }

    private fun no(t: String) = Salio(t, false)
    /** Un archivo largo se escribe en varios pasos: se le recuerda en qué palabra iba. */
    private fun sigue(p: Paso, t: String) = if (!p.cortado) "" else " Se cortó porque no cupo completo. Continúa con agregar_archivo justo después de: «${t.takeLast(90).replace('\n', ' ').trim()}»"
    private fun faltaArchivo(pr: String, p: Paso): Salio { val l = archivos.lista(pr).map { it.name }; return no("No existe «${p.dato("nombre")}». " + if (l.isEmpty()) "No hay archivos." else "Hay: ${l.take(12).joinToString(", ")}.") }
    /** A veces envuelve el archivo en ``` como si fuera un mensaje. */
    private fun sinCerca(t: String) = Regex("^\\s*```[\\w-]*\\n(.*?)\\n?```\\s*$", RegexOption.DOT_MATCHES_ALL).find(t)?.takeIf { "```" !in it.groupValues[1] }?.groupValues?.get(1) ?: t.trimEnd()

    // ------------------------------------------------ tareas
    /** Las de este proyecto, con las grandes primero y sus partes debajo. */
    fun lista(proyecto: String): String {
        val t = libro().tareas.filter { it.proyecto == proyecto }; val vivas = ordenar(t.filter { it.va != Va.HECHA }); val hechas = t.filter { it.va == Va.HECHA && it.de == 0 }.sortedByDescending { it.hecha }.take(5)
        fun una(x: Tarea): String { val partes = t.filter { it.de == x.n }; return "${x.n}. ${x.titulo} (${listOfNotNull(x.va.dice, if (x.prioridad == 0) "prioridad alta" else if (x.prioridad == 2) "prioridad baja" else null, if (x.para > 0) "para el ${dia(x.para, x.conHora)}" + (if (x.para < ahora()) ", ya se pasó" else "") else null, if (partes.isEmpty()) null else "${partes.count { it.va == Va.HECHA }} de ${partes.size} partes hechas").joinToString(", ")})" }
        val l = vivas.filter { it.de == 0 || vivas.none { g -> g.n == it.de } }.flatMap { g -> listOf(una(g)) + vivas.filter { it.de == g.n }.map { "   " + una(it) } }
        return (l.take(30) + (if (l.size > 30) listOf("… y ${l.size - 30} más") else emptyList()) + if (hechas.isEmpty()) emptyList() else listOf("Hechas hace poco: " + hechas.joinToString(", ") { it.titulo })).joinToString("\n")
    }
    private fun nueva(p: Paso, pr: String): Salio {
        val t = p.dato("titulo").trim().trimEnd('.').replaceFirstChar { it.uppercase() }; if (t.length < 2) return no("Falta qué hay que hacer.")
        val c = libro(); c.tareas.find { it.proyecto == pr && it.va != Va.HECHA && Motor.doblar(it.titulo) == Motor.doblar(t) }?.let { return Salio("Ya estaba apuntada con el número ${it.n}.") }
        if (c.tareas.count { it.va != Va.HECHA } >= MUCHAS) return no("Ya hay $MUCHAS tareas pendientes: primero termina o borra algunas.")
        val de = p.dato("de").trim().trimEnd('.').toIntOrNull()?.takeIf { n -> c.tareas.any { it.n == n && it.proyecto == pr && it.de == 0 } } ?: 0; val f = p.dato("para").takeIf { it.isNotBlank() }?.let(::cuando); val n = (c.tareas.maxOfOrNull { it.n } ?: 0) + 1
        anotar { it.copy(tareas = it.tareas + Tarea(n, t.take(120), prioridad = when (p.dato("prioridad")) { "alta" -> 0; "baja" -> 2; else -> 1 }, para = f?.a ?: 0, conHora = f?.conHora == true, de = de, proyecto = pr, a = ahora())) }
        return Salio("Apuntada con el número $n${if (de > 0) ", como parte de la $de" else ""}${if (f != null) ", para el ${dia(f.a, f.conHora)}" else if (p.dato("para").isNotBlank()) ". No entendí la fecha «${p.dato("para")}», quedó sin fecha" else ""}.")
    }
    private fun cambia(p: Paso): Salio {
        val n = p.dato("numero").trim().trimEnd('.').toIntOrNull(); val x = libro().tareas.find { it.n == n } ?: return no("No hay una tarea con ese número. Usa «tareas» para verlos.")
        if (p.dato("estado") == "borrar") { quitar(x.n); return Salio("Se borró «${x.titulo}».") }
        val v = Va.entries.find { it.dice == p.dato("estado") } ?: return no("El estado puede ser pendiente, en curso o hecha."); marcar(x.n, v)
        val g = libro().tareas.filter { it.de == x.de && x.de > 0 }; return Salio("«${x.titulo}» quedó ${v.dice}." + if (g.isNotEmpty() && g.all { it.va == Va.HECHA }) " Con esa, todas las partes de la ${x.de} están hechas." else "")
    }
    fun marcar(n: Int, v: Va) = anotar { c -> c.copy(tareas = c.tareas.map { if (it.n == n) it.copy(va = v, hecha = if (v == Va.HECHA) ahora() else 0) else it }) }
    /** Con sus partes. */
    fun quitar(n: Int) = anotar { c -> c.copy(tareas = c.tareas.filter { it.n != n && it.de != n }) }

    private fun decidir(p: Paso, pr: String): Salio {
        val d = p.dato("decision").trim().trimEnd('.'); if (d.length < 3) return no("Falta qué se decidió."); val r = p.dato("razon").trim().trimEnd('.')
        val t = (d.replaceFirstChar { it.uppercase() } + if (r.length > 2) ". Razón: $r" else "").take(400); val c = libro(); if (c.decidido.any { it.proyecto == pr && Motor.doblar(it.texto) == Motor.doblar(t) }) return Salio("Ya estaba guardada.")
        anotar { it.copy(decidido = (it.decidido + mx.fame.app.nucleo.Nota(t, ahora(), proyecto = pr)).takeLast(200)) }; return Salio("Decisión guardada.")
    }

    // ------------------------------------------------ memoria
    /** Lo que más se parece, de todo lo que hay guardado, con su fecha y de dónde es. */
    private fun memoria(q: String, en: Platica): List<String> {
        val r = raices(q); if (r.isEmpty()) return emptyList(); val c = libro(); fun de(pr: String) = c.proyectos.find { it.id == pr }?.let { " (proyecto ${it.nombre})" }.orEmpty()
        val l = ArrayList<Triple<Int, Long, String>>(); // lo que se guardó a propósito va antes que lo que solo se platicó
        fun ve(t: String, a: Long, dice: String, extra: Int = 1) { val x = raices(t); val n = r.count { w -> x.any { it.startsWith(w) || w.startsWith(it) } }; if (n > 0) l += Triple(n * 100 / r.size + extra, a, dice) }
        c.saber.forEach { ve(it.texto, it.a, "Dato: ${it.texto}${de(it.proyecto)}") }; c.decidido.forEach { ve(it.texto, it.a, "Decisión del ${dia(it.a, false)}: ${it.texto}${de(it.proyecto)}") }; c.tareas.forEach { ve(it.titulo, it.a, "Tarea ${it.n}: ${it.titulo} (${it.va.dice})${de(it.proyecto)}") }
        platicas().take(150).forEach { p -> p.lineas.forEach { x -> if (!x.ayuda && !(p.id == en.id && x.id == en.lineas.lastOrNull { it.mio }?.id)) x.texto.split(Regex("(?<=[.!?])\\s+|\\n+")).filter { it.length > 12 }.forEach { f -> ve(f, x.a, "Plática «${c.platicas.find { it.id == p.id }?.titulo ?: "esta"}», ${dia(x.a, false)}, ${if (x.mio) "la persona" else "tú"}: ${f.trim().take(220)}", 0) } } }
        val mejor = l.maxOfOrNull { it.first } ?: return emptyList(); return l.filter { it.first >= mejor / 2 }.sortedWith(compareByDescending<Triple<Int, Long, String>> { it.first }.thenByDescending { it.second }).distinctBy { it.third }.take(7).map { it.third }
    }
    private fun raices(t: String) = Regex("[a-z0-9ñ]{3,}").findAll(Motor.doblar(t)).map { it.value.take(6) }.filter { it !in VACIAS }.toSet()

    // ------------------------------------------------ fechas
    /** Entiende «mañana a las 9», «28 de diciembre» y «2026-12-28 09:00». */
    fun cuando(t: String): Fechas.Hallada? {
        val x = t.trim(); Regex("^(\\d{4})-(\\d{2})-(\\d{2})(?:[ T](\\d{1,2}):(\\d{2}))?").find(x)?.let { m -> val v = m.groupValues; val c = Calendar.getInstance(); c.isLenient = false; c.clear(); c.set(v[1].toInt(), v[2].toInt() - 1, v[3].toInt(), v[4].toIntOrNull() ?: 9, v[5].toIntOrNull() ?: 0); return runCatching { Fechas.Hallada(c.timeInMillis, v[4].isNotEmpty(), "") }.getOrNull() }
        val y = if (Regex("^\\d{1,2} de \\p{L}+").containsMatchIn(x)) "el $x" else if (Regex("^(lunes|martes|mi[eé]rcoles|jueves|viernes|s[aá]bado|domingo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(x)) "el $x" else x
        return Fechas.leer(y.replace(Regex(",? (\\d{1,2}:\\d{2})\\b"), " a las $1").replace("a las a las", "a las"), ahora())
    }

    companion object {
        /** Letras que se le dan a leer de una vez: más llenan su atención y la hacen lenta. */
        const val LEE = 1_800; const val MUCHAS = 200
        private val VACIAS = setOf("que", "del", "los", "las", "una", "uno", "por", "para", "con", "como", "cual", "sobre", "dijo", "dije", "fue")
        fun ordenar(l: List<Tarea>) = l.sortedWith(compareBy({ it.va != Va.EN_CURSO }, { it.prioridad }, { if (it.para == 0L) Long.MAX_VALUE else it.para }, { it.n }))
        private val MX = Locale("es", "MX")
        fun dia(t: Long, conHora: Boolean): String = SimpleDateFormat(if (conHora) "EEEE d 'de' MMMM 'a las' H:mm" else "EEEE d 'de' MMMM", MX).format(t)
        fun hora(t: Long): String = SimpleDateFormat("H:mm", MX).format(t)
    }
}
