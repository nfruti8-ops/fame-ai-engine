package mx.fame.app.lia

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mx.fame.app.nucleo.Motor

@Serializable data class Fuente(val titulo: String, val sitio: String, val url: String, val fecha: String = "", val texto: String) { val soloTitular get() = texto.startsWith(Investigador.TITULAR) }
@Serializable data class Hallazgo(val texto: String, val fuentes: List<Int>)
/** Lo que escribió el modelo con las fuentes a la vista. Cada hallazgo dice de cuál salió. */
@Serializable
data class Informe(
    val id: String = "", val pregunta: String = "", val a: Long = 0, val fuentes: List<Fuente> = emptyList(),
    val resumen: String, val hallazgos: List<Hallazgo>, val comparaciones: List<String> = emptyList(), val ventajas: List<String> = emptyList(), val desventajas: List<String> = emptyList(),
    val recomendaciones: List<String> = emptyList(), val dudas: List<String> = emptyList(), val descartados: Int = 0,
)

/** Trae páginas públicas al teléfono. No usa ninguna llave ni cuenta, y nunca manda tu nombre ni tu chat: solo lo que preguntaste. */
class Investigador(private val leer: (String) -> String = ::traer) {
    private val hoy = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    suspend fun buscar(pregunta: String): List<Fuente> = coroutineScope {
        val enlaces = ENLACE.findAll(pregunta).map { it.value.trimEnd('.', ',', ')') }.take(3).toList(); val q = claves(ENLACE.replace(pregunta, " "))
        val paginas = enlaces.map { u -> async(Dispatchers.IO) { runCatching { listOf(pagina(u, pregunta)) }.getOrDefault(emptyList()) } }
        val wiki = async(Dispatchers.IO) { if (q.isEmpty() || enlaces.isNotEmpty()) emptyList() else runCatching { wikipedia(q, "es") }.getOrDefault(emptyList()) }
        val noticias = async(Dispatchers.IO) { if (q.isEmpty() || enlaces.isNotEmpty()) emptyList() else runCatching { noticias(q) }.getOrDefault(emptyList()) }
        val w = wiki.await(); val n = noticias.await().filter { w.isNotEmpty() || ACTUAL.containsMatchIn(Motor.doblar(pregunta)) } // unos titulares sueltos no contestan una pregunta que no es de actualidad
        (paginas.flatMap { it.await() } + w + n).filter { it.texto.length > 20 }.distinctBy { it.url }.take(6)
    }

    fun wikipedia(q: String, idioma: String): List<Fuente> {
        val base = "https://$idioma.wikipedia.org/w/api.php?action=query&format=json&formatversion=2"
        val j = Motor.JSON.parseToJsonElement(leer("$base&generator=search&gsrlimit=2&gsrsearch=${cod(q)}&prop=info&inprop=url")).jsonObject
        val p = (j["query"]?.jsonObject?.get("pages") as? kotlinx.serialization.json.JsonArray).orEmpty().map { it.jsonObject }.sortedBy { it.txt("index").toIntOrNull() ?: 9 }
        return p.map { x ->
            val t = Motor.JSON.parseToJsonElement(leer("$base&prop=extracts&explaintext=1&pageids=${x.txt("pageid")}")).jsonObject["query"]!!.jsonObject["pages"]!!.let { it as kotlinx.serialization.json.JsonArray }.first().jsonObject.txt("extract")
            Fuente(x.txt("title"), "Wikipedia", x.txt("fullurl"), x.txt("touched").take(10), relevante(t, q))
        }
    }

    /** El buscador público solo da titulares: así se marcan, para no aparentar que se leyó la nota. */
    fun noticias(q: String): List<Fuente> = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(leer("https://news.google.com/rss/search?q=${cod(q)}&hl=es-419&gl=MX&ceid=MX:es-419")).take(30).map { m ->
        fun campo(n: String) = Regex("<$n[^>]*>(.*?)</$n>", RegexOption.DOT_MATCHES_ALL).find(m.groupValues[1])?.groupValues?.get(1)?.let { sinEtiquetas(it.removePrefix("<![CDATA[").removeSuffix("]]>")) }.orEmpty()
        val f = runCatching { hoy.format(SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US).parse(campo("pubDate"))!!) }.getOrDefault("")
        val medio = campo("source"); val t = campo("title").removeSuffix(" - $medio")
        Fuente(t, medio.ifEmpty { "Google Noticias" }, campo("link"), f, "$TITULAR (no se leyó la nota completa): $t")
    }.filter { alCaso(it.titulo, q) }.take(3).toList()

    fun pagina(u: String, pregunta: String): Fuente {
        require(segura(u)) { "enlace no permitido" }
        val h = leer(u); val titulo = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(h)?.groupValues?.get(1)?.let(::sinEtiquetas).orEmpty()
        val f = Regex("(?:article:published_time|datePublished)\"[^>]{0,12}?(?:content=|:)\\s*\"(\\d{4}-\\d{2}-\\d{2})").find(h)?.groupValues?.get(1).orEmpty()
        return Fuente(titulo.ifEmpty { u }.take(140), URI(u).host.removePrefix("www."), u, f, relevante(texto(h), pregunta))
    }

    companion object {
        val ENLACE = Regex("https?://\\S+")
        private val ACTUAL = Regex("\\b(noticias?|hoy|ayer|ultim[oa]s?|recientes?|actual(es|mente|idad)?|semana|mes|ahorita|paso con|quien gano|20[2-9]\\d)\\b")
        const val TITULAR = "Titular de noticia"
        private const val TOPE = 3_000_000
        /** Un titular entra si trae al menos dos tercios de lo que se preguntó. */
        fun alCaso(titulo: String, q: String): Boolean { val r = q.split(' ').filter { it.length > 2 }.map { Motor.doblar(it).take(5) }.distinct(); val t = Motor.doblar(titulo); return r.isNotEmpty() && r.count { it in t } * 3 >= r.size * 2 }
        private val VACIAS = setOf("que", "cual", "cuales", "como", "donde", "cuando", "cuanto", "cuanta", "cuantos", "quien", "por", "para", "sobre", "los", "las", "una", "uno", "del", "con", "son", "esta", "este", "hay", "mas", "fue", "ser", "sera", "tiene", "the", "mejor", "dime", "saber", "quiero", "noticia", "noticias", "ultima", "ultimas", "ultimo", "ultimos", "reciente", "recientes", "hoy")
        private fun cod(q: String) = URLEncoder.encode(q, "UTF-8")
        private fun JsonObject.txt(k: String) = this[k]?.jsonPrimitive?.content.orEmpty()

        /** «¿cuánto mide la torre Eiffel?» → «mide torre Eiffel». */
        fun claves(p: String) = p.split(Regex("[^\\p{L}\\p{N}.-]+")).filter { it.length > 1 && Motor.doblar(it).let { d -> d !in VACIAS && (d.length > 2 || d.any(Char::isDigit)) } }.joinToString(" ").take(120)

        /** Solo páginas públicas con https: nada de la red de tu casa ni del propio teléfono. */
        fun segura(u: String): Boolean = runCatching { val x = URI(u); val h = x.host.lowercase(); x.scheme == "https" && x.port in setOf(-1, 443) && x.userInfo == null && '.' in h && !h.all { it.isDigit() || it == '.' } && ':' !in h && !h.endsWith(".local") && !h.endsWith(".localhost") && !h.endsWith(".internal") }.getOrDefault(false)

        fun sinEtiquetas(h: String) = h.replace(Regex("<[^>]+>"), " ").replace("&nbsp;", " ").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace(Regex("&#(\\d{2,6});")) { runCatching { String(Character.toChars(it.groupValues[1].toInt())) }.getOrDefault(" ") }
            .replace("&aacute;", "á").replace("&eacute;", "é").replace("&iacute;", "í").replace("&oacute;", "ó").replace("&uacute;", "ú").replace("&ntilde;", "ñ").replace("&amp;", "&").replace(Regex("\\s+"), " ").trim()

        fun texto(h: String): String {
            val s = h.replace(Regex("<!--.*?-->|<(script|style|noscript|nav|header|footer|aside|form|svg)\\b.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            return Regex("<(p|h1|h2|h3|li|td)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(s).map { sinEtiquetas(it.groupValues[2]) }.filter { it.length > 25 }.joinToString("\n").ifEmpty { sinEtiquetas(s) }
        }

        /** Lo primero de la página y las frases que más tienen que ver con la pregunta, en su orden. */
        fun relevante(t: String, pregunta: String, tope: Int = 880): String {
            val f = t.split(Regex("(?<=[.!?])\\s+|\\n+")).map { it.trim() }.filter { it.length in 20..500 && !it.startsWith("==") }; if (f.isEmpty()) return t.take(tope)
            val r = claves(pregunta).split(' ').filter { it.length > 2 }.map { Motor.doblar(it).take(5) }
            val orden = f.indices.sortedByDescending { i -> r.count { w -> w in Motor.doblar(f[i]) } * 10 + (if (i < 2) 12 else 0) + (if (f[i].any(Char::isDigit)) 2 else 0) - i / 40 }
            var n = 0; return orden.takeWhile { n += f[it].length + 1; n <= tope }.ifEmpty { listOf(orden[0]) }.sorted().joinToString(" ") { f[it] }.take(tope)
        }

        /** Sigue hasta 4 redirecciones y revisa cada una: ninguna puede llevar a una dirección que no sea pública. */
        fun traer(u: String): String {
            var url = u
            repeat(5) {
                if (!segura(url) || java.net.InetAddress.getAllByName(URI(url).host).any { it.isLoopbackAddress || it.isSiteLocalAddress || it.isLinkLocalAddress || it.isAnyLocalAddress || it.address.size == 16 && it.address[0].toInt() and 0xfe == 0xfc }) throw IOException("enlace no permitido")
                val c = URL(url).openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 12_000; c.readTimeout = 15_000; c.instanceFollowRedirects = false; c.setRequestProperty("User-Agent", "FAME/3.0 (Android)"); c.setRequestProperty("Accept-Language", "es"); c.setRequestProperty("Accept", "text/html,application/json,application/xml;q=0.9,text/plain;q=0.8")
                    if (c.responseCode in 300..399) { url = URI(url).resolve(c.getHeaderField("Location") ?: throw IOException("sin destino")).toString(); return@repeat }
                    if (c.responseCode != 200) throw IOException("la página respondió ${c.responseCode}")
                    val tipo = c.contentType.orEmpty(); if (tipo.isNotEmpty() && listOf("text", "json", "xml").none { it in tipo }) throw IOException("no es una página de texto")
                    val b = java.io.ByteArrayOutputStream(); val x = ByteArray(16_384); c.inputStream.use { s -> while (b.size() < TOPE) { val n = s.read(x); if (n < 0) break; b.write(x, 0, n) } }
                    return b.toString(runCatching { charset(Regex("charset=\"?([\\w-]+)").find(tipo)?.groupValues?.get(1) ?: "UTF-8").name() }.getOrDefault("UTF-8"))
                } finally { c.disconnect() }
            }
            throw IOException("demasiadas redirecciones")
        }
    }
}
