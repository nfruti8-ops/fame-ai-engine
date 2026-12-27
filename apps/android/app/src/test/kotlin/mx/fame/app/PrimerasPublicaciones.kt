package mx.fame.app

import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import mx.fame.app.nucleo.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * No es una prueba: le pide al motor real las publicaciones con las que nace el feed y las guarda en `assets/primeras.json`.
 * FAME_SERVIDOR=http://127.0.0.1:8085 FAME_PRIMERAS=1 gradle :app:testDebugUnitTest --tests '*PrimerasPublicaciones*'
 */
class PrimerasPublicaciones {
    @Test fun generar() = runBlocking {
        assumeTrue(System.getenv("FAME_PRIMERAS") == "1")
        var c: Conexion? = null
        val s = Servidor(System.getProperty("fame.servidor") + "/conexion.json", { c }, { c = it })
        val m = Motor(File("src/main/assets/fame.json").readText())
        val temas = listOf("", " Que trate de algo que te gusta mucho y termina con una etiqueta (#) de una sola palabra.")
        val out = buildJsonArray {
            for (t in temas) for (p in m.personajes) {
                val r = s.responder(p.slug, "", emptyList(), listOf(Servidor.Turno("user", Fame.PIDE_PUBLICACION + t, System.currentTimeMillis()))).burbujas.joinToString(" ")
                println("LUNA ${p.slug}: $r")
                add(buildJsonObject { put("de", JsonPrimitive(p.slug)); put("texto", JsonPrimitive(r)) })
            }
        }
        File("src/main/assets/primeras.json").writeText(out.toString() + "\n")
    }

    /** Conversaciones reales para las capturas, hechas con la misma clase que usa la app. */
    @Test fun charlas() = runBlocking {
        assumeTrue(System.getenv("FAME_PRIMERAS") == "2")
        val dir = File("src/test/resources/real").apply { deleteRecursively(); mkdirs() }
        val f = Fame(Motor(File("src/main/assets/fame.json").readText()), dir, this, System.getProperty("fame.servidor") + "/conexion.json", soloLia = false)
        f.cambiar { it.copy(adulto = true, importado = true, perfil = Perfil("Leo", "leo", desde = 1)) }
        suspend fun di(id: String, t: String) { f.enviar(id, t); kotlinx.coroutines.delay(300); while (f.chat(id).mensajes.last().mio && f.fallos[id] == null || f.escribiendo[id] != null) kotlinx.coroutines.delay(100); check(f.fallos[id] == null) { f.fallos[id]!! } }
        di("luna", "Hola Luna, ¿cómo va tu noche?"); di("luna", "Me llamo Leo y toco el bajo"); di("luna", "¿Qué canción me recomiendas para practicar?")
        di("akira", "¿Ya comiste?"); di("mia", "Hoy vi una exposición buenísima en Coyoacán")
        val g = f.crearGrupo("Viaje a Oaxaca", "", null, listOf("mia", "valeria", "luna"), false)
        di(g, "Lía, Valeria, ¿qué llevamos para el viaje?")
        f.publicar("Primer ensayo con la banda después de meses. Me temblaban las manos y salió hermoso #música", emptyList(), false)
        kotlinx.coroutines.delay(500); while (f.vida.publicaciones.first { it.de == YO }.comentarios.size < 2) kotlinx.coroutines.delay(200)
        f.almacen.yaMismo()
        f.chats.values.forEach { c -> c.mensajes.forEach { println("LUNA ${c.id} ${it.de}: ${it.texto}") } }; println("LUNA hitos ${f.vida.logros.keys}")
        kotlinx.coroutines.delay(400)
    }
}
