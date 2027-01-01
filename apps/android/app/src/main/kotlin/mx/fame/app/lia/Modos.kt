package mx.fame.app.lia

import mx.fame.app.nucleo.Motor

/** Cómo quieres que ande Lía. Lo que cambia en cada uno lo decide el servidor (alma/modos.cjs); aquí se escoge y se guarda. */
enum class ModoLia(val clave: String, val titulo: String, val nota: String, private val como: String) {
    LIBRE("libre", "Libre", "Según cómo ande y de qué platiquen", "libre|como (?:quieras|eres|tu quieras)"),
    NORMAL("normal", "Normal", "Plática de todos los días, sin extremos", "normal"),
    ROMANTICA("romantica", "Romántica", "Ternura, atención y apodos", "romantic[oa]|tiern[oa]|carinos[oa]"),
    CELOSA("celosa", "Celosa", "Reclamos jugando y mucho drama", "celos[oa]"),
    COQUETA("coqueta", "Coqueta", "Insinuaciones, retos y humor picante", "coquet[oa]|seductora|picara"),
    TRAVIESA("traviesa", "Traviesa", "Bromas, apuestas y ocurrencias", "travies[oa]|juguetona"),
    SERIA("seria", "Seria", "Directa, madura y sin adornos", "seri[oa]"),
    ENOJADA("enojada", "Enojada", "Cortante, hasta que la contentes", "enojad[oa]|molesta"),
    DORMILONA("dormilona", "Dormilona", "Lenta, tierna y con sueño", "dormilona|con sueno");

    companion object {
        fun de(clave: String) = entries.find { it.clave == clave } ?: LIBRE
        private val ponte = Regex("""\b(?:(?:ponte|hazte|vuelvete|portate|actua|quiero que (?:te pongas|estes|seas)|se|sea)(?: (?:mas|muy|bien|un poco|tantito|en|toda))*(?: modo)?|(?:pon|activa|cambia(?:te)?|entra|pasa|usa)(?:te|me|le)?(?: (?:a|al|en|el|tu))* modo|^(?:en )?modo) ([a-z ]{4,24})""")
        private val yaNo = Regex("""\b(?:no|nunca) (?:te )?(?:pongas|hagas|enojes|enceles)\b|\bpor que (?:te pones|eres|estas)\b"""); private val deVeras = Regex("""\b(?:enojes|pongas (?:asi|enojada|celosa|seria))\b""")
        private val quita = Regex("""\b(?:quita|apaga|ya sin|sal(?:te)? de)(?:le|te)? (?:el|ese|tu|del) modo\b|\bya no estes (?:enojada|celosa|seria|molesta)\b|\b(?:vuelve a ser|se) (?:la|tu) misma\b""")
        private val enojate = Regex("""^[^a-z]*(?:a ver |oye |amor |anda |ya )*(?:enojate|hazme enojar\w*|haz como que te enojas)\b""")
        /** «Ponte celosa», «modo romántico», «enójate». Las mismas reglas que el servidor. */
        fun pide(texto: String): ModoLia? {
            val t = Motor.doblar(texto); if (t.length > 200) return null
            if (yaNo.containsMatchIn(t)) return if (deVeras.containsMatchIn(t)) LIBRE else null
            if (quita.containsMatchIn(t)) return LIBRE
            if (enojate.containsMatchIn(t)) return ENOJADA; if (Regex("""\bencelate\b""").containsMatchIn(t)) return CELOSA; if (Regex("""\bcoqueteame\b""").containsMatchIn(t)) return COQUETA
            val que = ponte.find(t)?.groupValues?.get(1)?.trim() ?: return null
            return entries.find { Regex("""^(?:${it.como})\b""").containsMatchIn(que) }
        }
    }
}
