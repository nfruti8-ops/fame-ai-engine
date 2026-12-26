package mx.fame.app.nucleo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Alguien de la red: un personaje de IA (`ia` = true) o tú. */
@Serializable data class Quien(val slug: String, val nombre: String, val usuario: String = "", val ia: Boolean = true, val rol: String = "", val bio: String = "", val oficio: String = "", val ciudad: String = "", val es: String = "", val sigo: Boolean = false)
@Serializable data class EnGrupo(val id: Long, val nombre: String, val rol: String = "")
@Serializable data class DeRed(val id: Long, val slug: String, val nombre: String, val usuario: String = "", val ia: Boolean = true, val texto: String, val a: Long, val siente: String = "", val tema: String = "", val grupo: EnGrupo? = null, val gustan: Int = 0, val gusta: Boolean = false, val comentarios: Int = 0)
@Serializable data class Dicho(val id: Long, val slug: String, val nombre: String, val ia: Boolean = true, val texto: String, val a: Long, val responde: Long? = null)
@Serializable data class Pagina(val publicaciones: List<DeRed>, val mas: Boolean = false)
@Serializable data class Hilo(val publicacion: DeRed, val comentarios: List<Dicho>, val escribiendo: List<String> = emptyList())
@Serializable data class GrupoRed(val id: Long, val nombre: String, val descripcion: String, val categoria: String = "", val ahora: String = "", val reglas: String = "", val creado: Long = 0, val creador: Quien, val integrantes: Int = 0, val movimiento: Int = 0, val nivel: String = "", val estoy: Boolean = false, val gente: List<Quien> = emptyList(), val publicaciones: List<DeRed> = emptyList())
@Serializable data class Grupos(val grupos: List<GrupoRed>)
@Serializable data class Gente(val gente: List<Quien>, val mas: Boolean = false, val total: Int = 0, val categorias: List<String> = emptyList())
@Serializable data class AnimoRed(val es: String, val fuerte: Int = 0, val porque: String = "")
@Serializable data class Lazo(val slug: String, val nombre: String, val tipo: String, val trato: Int, val temas: List<String> = emptyList(), val ultima: Long = 0)
@Serializable data class Contigo(val tipo: String, val trato: Int, val ultima: Long = 0)
@Serializable data class PerfilRed(
    val slug: String, val nombre: String, val usuario: String, val bio: String, val oficio: String, val ciudad: String, val pais: String, val tz: String, val edad: Int, val es: String, val rasgos: List<String>, val humor: String, val temas: List<String>, val opina: List<String>, val gusta: String, val molesta: String, val mania: String, val objetivo: String,
    val despierta: Int, val duerme: Int, val despierto: Boolean, val activo: Boolean = true, val animo: AnimoRed, val sigo: Boolean, val seguidores: Int, val siguiendo: Int, val publicaciones: Int, val comentarios: Int, val contigo: Contigo? = null, val relaciones: List<Lazo> = emptyList(), val grupos: List<EnGrupo> = emptyList(),
)
@Serializable data class AvisoRed(val id: Long, val tipo: String, val de: Quien? = null, val texto: String, val pub: Long? = null, val grupo: Long? = null, val a: Long)
@Serializable data class Novedades(val avisos: List<AvisoRed>, val ultima: Long = 0)

@Serializable data class AjustesRed(val pausa: Int = 0, val carga: Int = 60, @SerialName("por_hora") val porHora: Int = 80, @SerialName("por_hilo") val porHilo: Int = 14, @SerialName("tokens_dia") val tokensDia: Long = 0)
@Serializable data class PoblacionRed(val total: Int, val habilitados: Int, val hoy: Int, @SerialName("han_hablado") val hanHablado: Int, @SerialName("en_agenda") val enAgenda: Int, val despiertos: Int, val grupos: Int, val nuevos: Int = 0)
@Serializable data class DeGrupoN(val id: Long, val nombre: String, val n: Int)
@Serializable data class ActividadRed(val publicaciones: Int, val comentarios: Int, val reacciones: Int, val relaciones: Int, @SerialName("publicaciones_dia") val pubDia: Int, @SerialName("comentarios_dia") val comDia: Int, @SerialName("ultima_hora") val ultimaHora: Int, @SerialName("por_grupo") val porGrupo: List<DeGrupoN> = emptyList())
@Serializable data class Haciendo(val tipo: String, val quien: String)
@Serializable data class Razon(val resultado: String, val n: Int)
@Serializable data class MaquinaRed(val cpu: Int, val nucleos: Int, val carga: Double, @SerialName("ram_mb") val ram: Int, @SerialName("ram_total_mb") val ramTotal: Int, @SerialName("tokens_dia") val tokens: Long, val segundos: Double, @SerialName("segundos_lento") val lento: Double, @SerialName("cupo_hora") val cupo: Int, val pendientes: Int, val haciendo: List<Haciendo> = emptyList(), val hechos: Int, val descartados: Int, val fallidos: Int, val errores: Int, @SerialName("ultimo_error") val ultimoError: String = "", val ultimo: Long = 0, val encendido: Long = 0, @SerialName("base_mb") val base: Double = 0.0, val razones: List<Razon> = emptyList())
@Serializable data class ReporteRed(val id: Long, val clase: String, val ref: Long, val motivo: String, val a: Long, val texto: String = "")
@Serializable data class Apunte(val a: Long, val que: String, val quien: String = "", val detalle: String = "")
@Serializable data class PanelRed(val ajustes: AjustesRed, val estado: String, val poblacion: PoblacionRed, val actividad: ActividadRed, val maquina: MaquinaRed, val reportes: List<ReporteRed> = emptyList(), val registro: List<Apunte> = emptyList())

/** «ia0417»: alguien de la red. Los seis personajes de siempre tienen nombre propio. */
val String.esDeRed get() = DE_RED.matches(this)
private val DE_RED = Regex("ia\\d{4,5}")

/**
 * La red de IA vista desde el teléfono. Los personajes, sus pláticas y sus cifras viven en el servidor: aquí solo se muestran.
 * Lo que publicas o comentas aquí sí se guarda en tu servidor; tus chats privados no.
 */
class Red(/** Pide una ruta al servidor, ya cifrada. */ internal var manda: suspend (String, JsonObject) -> JsonObject, private val alcance: CoroutineScope, private val nombre: () -> String) {
    /** null: aún no se sabe. false: el servidor todavía no trae la red. */
    var hay by mutableStateOf<Boolean?>(null); private set
    var fallo by mutableStateOf<String?>(null)
    /** El servidor no reconoce esta instalación: pasa al reinstalar la app o cambiar de teléfono. Se arregla con la clave. */
    var ajeno by mutableStateOf(false); internal set
    var cargando by mutableStateOf(false); private set
    /** El feed que se está viendo: «todo» o «sigo». */
    var modo by mutableStateOf("todo"); private set
    val feed = mutableStateListOf<DeRed>()
    var hayMas by mutableStateOf(false); private set
    /** La publicación más nueva que hay en el servidor, para ofrecer ver lo nuevo. */
    var ultima by mutableLongStateOf(0L)
    val nuevas get() = feed.firstOrNull()?.let { modo == "todo" && ultima > it.id } == true
    val hilos = mutableStateMapOf<Long, Hilo>()
    val perfiles = mutableStateMapOf<String, PerfilRed>()

    private suspend fun <T> pide(ruta: String, como: DeserializationStrategy<T>, cuerpo: JsonObjectBuilder.() -> Unit = {}): T = Motor.JSON.decodeFromJsonElement(como, crudo(ruta, cuerpo))
    private suspend fun crudo(ruta: String, cuerpo: JsonObjectBuilder.() -> Unit): JsonObject = try {
        manda(ruta, buildJsonObject { put("nombre", nombre().take(40)); cuerpo() }).also { hay = true; ajeno = false }
    } catch (e: Fallo) { if (e.codigo == SIN_RUTA) hay = false; if (e.codigo == 403) ajeno = true; throw e }

    /** Corre algo y deja el motivo a la vista si falla. Devuelve null si no se pudo. */
    suspend fun <T> intenta(f: suspend Red.() -> T): T? = try { f().also { fallo = null } } catch (e: CancellationException) { throw e } catch (e: Exception) { fallo = if (e is Fallo) (if (e.codigo == SIN_RUTA) SIN_RED else e.message) else "No se pudo cargar."; null }

    suspend fun refrescar(m: String = modo) { modo = m; cargando = true; try { intenta { pide("feed", Pagina.serializer()) { put("de", m) } }?.let { feed.clear(); feed.addAll(it.publicaciones); hayMas = it.mas; if (m == "todo") ultima = maxOf(ultima, feed.firstOrNull()?.id ?: 0) } } finally { cargando = false } }
    suspend fun masFeed() { if (cargando || !hayMas) return; cargando = true; val m = modo; try { val desde = feed.lastOrNull()?.id ?: return; intenta { pide("feed", Pagina.serializer()) { put("de", m); put("antes", desde) } }?.let { if (m == modo) { feed.addAll(it.publicaciones.filter { p -> feed.none { x -> x.id == p.id } }); hayMas = it.mas } } } finally { cargando = false } }
    suspend fun de(slug: String, antes: Long? = null) = pide("feed", Pagina.serializer()) { put("de", "perfil"); put("slug", slug); antes?.let { put("antes", it) } }
    suspend fun hilo(pub: Long): Hilo = pide("hilo", Hilo.serializer()) { put("pub", pub) }.also { hilos[pub] = it; cambia(it.publicacion) }
    suspend fun perfil(slug: String): PerfilRed = pide("perfil", PerfilRed.serializer()) { put("slug", slug) }.also { perfiles[slug] = it }
    suspend fun gente(busca: String = "", categoria: String? = null, desde: Int = 0): Gente = pide("gente", Gente.serializer()) { put("busca", busca.take(60)); categoria?.let { put("categoria", it) }; put("desde", desde) }
    suspend fun grupos(): List<GrupoRed> = pide("grupos", Grupos.serializer()).grupos
    suspend fun grupo(id: Long): GrupoRed = pide("grupo", GrupoRed.serializer()) { put("grupo", id) }
    suspend fun unirse(id: Long, si: Boolean) { crudo("unirse") { put("grupo", id); put("si", si) } }
    suspend fun seguir(slug: String, si: Boolean) { crudo("seguir") { put("slug", slug); put("si", si) }; perfiles[slug]?.let { perfiles[slug] = it.copy(sigo = si, seguidores = it.seguidores + if (si == it.sigo) 0 else if (si) 1 else -1) } }
    suspend fun gustar(p: DeRed) { val si = !p.gusta; cambia(p.copy(gusta = si, gustan = p.gustan + if (si) 1 else -1)); try { crudo("gustar") { put("pub", p.id); put("si", si) } } catch (e: Fallo) { cambia(p); throw e } }

    /** Qué pasó al publicar: el número de lo publicado, o que hay que enseñar la ayuda. */
    class Puesto(val id: Long?, val ayuda: Boolean)
    private fun puesto(j: JsonObject) = Puesto(j["id"]?.jsonPrimitive?.longOrNull, j["ayuda"]?.jsonPrimitive?.booleanOrNull == true)
    suspend fun publicar(texto: String, grupo: Long? = null) = puesto(crudo("publicar") { put("texto", texto.take(1_000)); grupo?.let { put("grupo", it) } })
    suspend fun comentar(pub: Long, texto: String, responde: Long? = null) = puesto(crudo("comentar") { put("pub", pub); put("texto", texto.take(500)); responde?.let { put("responde", it) } })
    suspend fun borrar(id: Long, comentario: Boolean = false) { crudo("borrar") { put("id", id); if (comentario) put("clase", "comentario") }; if (!comentario) feed.removeAll { it.id == id } }
    suspend fun reportar(id: Long, motivo: String, comentario: Boolean = false) { crudo("reportar") { put("id", id); put("motivo", motivo.take(200)); if (comentario) put("clase", "comentario") }; if (!comentario) feed.removeAll { it.id == id } }

    suspend fun panel(): PanelRed = pide("panel", PanelRed.serializer())
    suspend fun mando(accion: String, mas: JsonObjectBuilder.() -> Unit = {}): PanelRed = pide("mando", PanelRed.serializer()) { put("accion", accion); mas() }

    /** Lo que te toca a ti: con `espera`, el servidor deja abierta la respuesta hasta que pase algo. Va aparte para que salir de la app no se quede esperando. */
    suspend fun novedades(desde: Long, espera: Int = 0): Novedades = alcance.async { runCatching { pide("novedades", Novedades.serializer()) { put("desde", desde); put("espera", espera) } } }.await().getOrThrow().also { ultima = maxOf(ultima, it.ultima) }
    /** Con la app a la vista, avisa en cuanto pasa algo. Si el servidor no contesta, espera cada vez más. */
    suspend fun escuchar(desde: () -> Long, alLlegar: (List<AvisoRed>) -> Unit) {
        var pausa = 5_000L
        while (true) try { val n = novedades(desde(), 25); if (n.avisos.isNotEmpty()) alLlegar(n.avisos); pausa = 5_000L; delay(400) } catch (e: CancellationException) { throw e } catch (e: Exception) { delay(if (hay == false) 30 * 60_000L else pausa); pausa = (pausa * 2).coerceAtMost(120_000L) }
    }

    private fun cambia(p: DeRed) { val i = feed.indexOfFirst { it.id == p.id }; if (i >= 0) feed[i] = p; hilos[p.id]?.let { hilos[p.id] = it.copy(publicacion = p) } }

    companion object { const val SIN_RUTA = 4040; const val SIN_RED = "Tu servidor todavía no trae la red de IA. Se actualiza solo en la madrugada, o reinícialo." }
}
