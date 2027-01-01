package mx.fame.app.nucleo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import mx.fame.app.lia.Animo
import mx.fame.app.lia.Hecho
import mx.fame.app.lia.Informe
import mx.fame.app.lia.Permiso
import mx.fame.app.lia.Recordatorio

/** Ficha pública de un personaje. Sale de la carpeta `characters`; el nombre y el `slug` no se cambian nunca desde la app. */
@Serializable
data class Personaje(
    val slug: String, val name: String, val age: Int, val city: String, val occupation: String, val bio: String, val timezone: String,
    val schedule: List<Bloque>,
    /** Es tu pareja desde el principio y a veces te escribe primero. */
    val pareja: Boolean = false,
)

@Serializable
data class Bloque(val days: List<Int>, val start: String, val end: String, val activity: String, val kind: String)

@Serializable
data class Recurso(val name: String, val phone: String, val hours: String)

@Serializable
data class TarjetaAyuda(val title: String, val resources: List<Recurso>, val note: String)

@Serializable
enum class Estado { ENVIANDO, ENVIADO, LEIDO }

@Serializable
data class Mensaje(
    val id: String,
    /** «yo», el slug de un personaje, «aviso» o «ayuda». */
    val de: String,
    val texto: String,
    val a: Long,
    val fotos: List<String> = emptyList(),
    val responde: String? = null,
    val reaccion: String? = null,
    val editado: Boolean = false,
    val destacado: Boolean = false,
    val estado: Estado = Estado.LEIDO,
    /** El informe completo del que este mensaje es el resumen. */
    val informe: String? = null,
    val nota: NotaVoz? = null,
) {
    val mio get() = de == YO
    val esAviso get() = de == AVISO || de == AYUDA
}

const val YO = "yo"
const val AVISO = "aviso"
const val AYUDA = "ayuda"

@Serializable
data class Recuerdo(
    val text: String, val at: Long, val stable: Boolean = false,
    /** Clave de [mx.fame.app.lia.Clase]; vacía en los de antes de la 3.0. */
    val tipo: String = "",
    /** Si es un plan: para cuándo. */
    val para: Long = 0,
    /** Ya te preguntó cómo te fue. */
    val seguido: Boolean = false,
    val corregido: Boolean = false,
)

@Serializable
data class Sentir(val e: String, val a: Long)

@Serializable
data class Chat(
    val id: String,
    val miembros: List<String>,
    val nombre: String? = null,
    val descripcion: String = "",
    val foto: String? = null,
    val mensajes: List<Mensaje> = emptyList(),
    val recuerdos: List<Recuerdo> = emptyList(),
    val fijado: Boolean = false,
    val archivado: Boolean = false,
    val silenciado: Boolean = false,
    val sinLeer: Int = 0,
    val mensajeFijado: String? = null,
    val borrador: String = "",
    /** En un grupo: si nadie contesta hasta que mencionas su nombre. */
    val soloSiMenciono: Boolean = false,
    /** Cómo se siente, si es tu pareja. */
    val animo: Animo? = null,
    /** Qué sintió el personaje con lo último que le dijiste, según el propio modelo. Se le devuelve para que su ánimo tenga continuidad. */
    val siente: Sentir? = null,
    /** Pediste parar lo íntimo: no lo retoma hasta que tú lo hagas. */
    val pausa: Boolean = false,
    /** Hasta qué fecha ya se resumió la plática. */
    val resumidoHasta: Long = 0,
    /** Contexto de llamadas, fuera de los mensajes, notificaciones y resúmenes. */
    val llamada: List<Mensaje> = emptyList(),
) {
    val esGrupo get() = nombre != null
    val ultimo get() = mensajes.lastOrNull { !it.esAviso }
}

@Serializable
data class Comentario(val de: String, val texto: String, val a: Long)

@Serializable
data class Publicacion(
    val id: String, val de: String, val texto: String, val a: Long,
    val fotos: List<String> = emptyList(),
    val historia: Boolean = false,
    val meGusta: Boolean = false,
    val guardada: Boolean = false,
    val comentarios: List<Comentario> = emptyList(),
    /** Alcance máximo simulado; se fija al publicar. */
    val potencial: Int = 0,
)

/** Lo que el modelo vio en una foto o un video. Se mira una vez y sirve para todos los chats. */
@Serializable
data class Mirada(@SerialName("se_ve") val seVe: String = "", val menores: Boolean = false, val sexual: Boolean = false, /** No se permite: nadie la ve ni la comenta. */ val prohibida: Boolean = false)

/** Algo que la persona preparó para que salga en el perfil de un personaje a cierta hora. Un video va en `fotos` como «.mp4», con su portada al lado. */
@Serializable
data class Programada(val id: String, val de: String, val texto: String, val fotos: List<String>, val a: Long)

@Serializable
data class Perfil(val nombre: String = "", val usuario: String = "", val bio: String = "", val foto: String? = null, val portada: String? = null, val desde: Long = 0)

/** Solo lo visual. Nunca toca la ficha, los recuerdos ni el comportamiento. */
@Serializable
data class Apariencia(
    val foto: String? = null, val retrato: Int? = null, val portada: String? = null, val acento: Int = 0, val estilo: Int = 0,
    val galeria: List<String> = emptyList(),
)

@Serializable
data class Aviso(val id: String, val tipo: String, val texto: String, val a: Long, val de: String? = null, val ref: String? = null, val visto: Boolean = false)

@Serializable
enum class Tema { SISTEMA, CLARO, OSCURO }

@Serializable
enum class Calidad { ULTRA, ALTA, EQUILIBRADA, AHORRO }

@Serializable
enum class Movimiento { COMPLETO, SUAVE, REDUCIDO }

@Serializable
data class Ajustes(
    val tema: Tema = Tema.SISTEMA,
    val calidad: Calidad = Calidad.ALTA,
    /** Baja la calidad sola si el teléfono pierde cuadros. */
    val calidadAutomatica: Boolean = true,
    val movimiento: Movimiento = Movimiento.COMPLETO,
    val grano: Float = 1f,
    val volumen: Float = .6f,
    val sonidos: Set<String> = setOf("botones", "teclado", "mensajes", "ventanas", "celebraciones", "avisos"),
    val vibracion: Float = 1f,
    val vibracionTeclado: Boolean = true,
    val tecladoFame: Boolean = true,
    val tecladoIngles: Boolean = false,
    val sugerencias: Boolean = true,
    val notificaciones: Boolean = true,
    /** Cuando alguien de la red de IA te contesta o publica alguien que sigues. */
    val avisosDeRed: Boolean = true,
    /** Que tu pareja te escriba sin que le hables antes. */
    val escribePrimero: Boolean = true,
    /** Tus publicaciones se vuelven virales en el universo simulado, y los personajes las comentan y te escriben por ellas. */
    val viral: Boolean = true,
    val textoGrande: Float = 1f,
    val altoContraste: Boolean = false,
    val enterEnvia: Boolean = false,
    val medidor: Boolean = false,
    val trato: Trato = Trato(),
    val iniciativa: Iniciativa = Iniciativa(),
    val voz: AjustesDeVoz = AjustesDeVoz(),
)

/** Alguien de la red de IA que ya apareció en tus chats o avisos: lo mínimo para enseñarlo sin conexión. */
@Serializable
data class Conocido(val nombre: String, val usuario: String = "", val oficio: String = "", val ciudad: String = "", val bio: String = "", val edad: Int = 0, val tz: String = "UTC", val despierta: Int = 8, val duerme: Int = 23)

/** Cómo quieres que te trate. 0 poco, 1 normal, 2 mucho. De fábrica es expresiva, abierta y celosa; lo que elijas aquí manda. */
@Serializable
data class Trato(
    /** 0 nada, 1 poquitos, 2 normales, 3 muchos. */
    val celos: Int = 3,
    val coqueteo: Int = 2, val romance: Int = 2,
    /** 1 nada sugerente, 2 insinuaciones. Lo explícito es aparte y va con clave. */
    val sensual: Int = 2,
    val lenguaje: Int = 2,
    val evitar: List<String> = emptyList(),
    val animoActivo: Boolean = true,
    /** Hace lo que le pides sin negarse ni poner pretextos. */
    val complaciente: Boolean = false,
    /** Clave de [mx.fame.app.lia.ModoLia]. */
    val modo: String = "libre",
    /** Cómo te dice de cariño: «el», «ella», «neutro» o «no». */
    val apodos: String = "el",
)

/** Cuándo y de qué te puede escribir sin que le hables. */
@Serializable
data class Iniciativa(val desde: Int = 9, val hasta: Int = 23, val alDia: Int = 8, val motivos: Set<String> = MOTIVOS, val pausa: Long = 0) { companion object { val MOTIVOS = setOf("dia", "platica", "planes", "carino", "manana", "curiosidad", "chisme", "recuerdo", "propuesta") } }

@Serializable
data class AjustesDeVoz(val voz: String? = null, val velocidad: Float = 1f, val leerSolo: Boolean = false, /** Ya leyó que el teléfono puede mandar el audio a Google. */ val avisado: Boolean = false, val vozLia: Int = 1, val notas: Boolean = true, val ambiente: Boolean = true, val entrantes: Boolean = true, /** En la llamada suelta un «a ver…» mientras piensa. */ val reacciona: Boolean = true)

/** Un servidor que diste de alta. La huella es la de sus llaves públicas: si un día no coincide, la app no le manda nada. */
@Serializable
data class OtroServidor(val url: String, val huella: String)

/** Todo lo que no son conversaciones. */
@Serializable
data class Vida(
    /** Otro servidor tuyo, en lugar del de fábrica. */
    val servidor: OtroServidor? = null,
    val adulto: Boolean = false,
    val perfil: Perfil = Perfil(),
    val ajustes: Ajustes = Ajustes(),
    val apariencias: Map<String, Apariencia> = emptyMap(),
    val publicaciones: List<Publicacion> = emptyList(),
    val programadas: List<Programada> = emptyList(),
    /** Desde cuándo le toca escribir primero; 0 si aún no se decide. */
    val escribeEn: Long = 0,
    val avisos: List<Aviso> = emptyList(),
    /** Hito → cuándo pasó. */
    val logros: Map<String, Long> = emptyMap(),
    val vistas: Map<String, Long> = emptyMap(),
    val siguiendo: Set<String> = emptySet(),
    /** Última dirección del servidor que funcionó. */
    val conexion: Conexion? = null,
    val importado: Boolean = false,
    val entrante: Entrante? = null,
    /** La que escribiste para el modo íntimo. El servidor la revisa en cada mensaje; vacía, está apagado. */
    val clave: String = "",
    /** Lo crea este teléfono al azar; el servidor solo atiende al teléfono que lo trae. */
    val pase: String = "",
    /** Cuándo te ha escrito primero, para no pasarse. */
    val iniciativas: List<Long> = emptyList(),
    /** Desde cuándo eres viral; 0 si aún no. */
    val viralDesde: Long = 0,
    /** Cuándo le toca al siguiente personaje escribirte por una publicación, y a quién ya le tocó: «publicación:slug». */
    val fanEn: Long = 0,
    val fans: Map<String, Long> = emptyMap(),
    /** Foto o video → lo que se ve ahí. */
    val miradas: Map<String, Mirada> = emptyMap(),
    val recordatorios: List<Recordatorio> = emptyList(),
    /** Cuándo te ha marcado por su cuenta, desde cuándo le toca otra vez y cuántas seguidas no contestaste. */
    val llamoSola: List<Long> = emptyList(),
    val llamaEn: Long = 0,
    val sinContestar: Int = 0,
    /** Ya se le dio más iniciativa a quien venía de una versión anterior. */
    val masIniciativa: Boolean = false,
    /** Llamadas que le pediste para después. */
    val citas: List<Cita> = emptyList(),
    val informes: List<Informe> = emptyList(),
    val bitacora: List<Hecho> = emptyList(),
    val permisos: Map<String, Permiso> = emptyMap(),
    val conocidos: Map<String, Conocido> = emptyMap(),
    /** El último aviso de la red que ya llegó a este teléfono. */
    val redVisto: Long = 0,
    /** Ya se guardó aparte lo de los demás personajes: aquí solo queda lo de Lía y lo tuyo. */
    val soloLia: Boolean = false,
)

@Serializable
data class Conexion(val v: Int, val url: String = "", val kem: String, val x: String)

@Serializable
data class Datos(
    val characters: List<Personaje>, @SerialName("crisis_card") val ayuda: TarjetaAyuda,
    val rx: Map<String, List<String>>, @SerialName("minor_words") val edades: Set<String>, val sensitive: List<List<String>>,
)
