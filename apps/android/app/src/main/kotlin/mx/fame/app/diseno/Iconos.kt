package mx.fame.app.diseno

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Iconos propios de FAME: rejilla de 24, trazo de 1.8 con puntas redondas, esquinas suaves.
 * `solido` son las partes que se rellenan cuando el icono está activo.
 */
enum class Ico(val trazo: String, val solido: String = "") {
    INICIO("M4 11.2 L10.6 5 Q12 3.7 13.4 5 L20 11.2 V17.5 Q20 20 17.5 20 H6.5 Q4 20 4 17.5 Z M9.5 20 V16 Q9.5 14.5 11 14.5 H13 Q14.5 14.5 14.5 16 V20", "M4 11.2 L10.6 5 Q12 3.7 13.4 5 L20 11.2 V17.5 Q20 20 17.5 20 H14.5 V16 Q14.5 14.5 13 14.5 H11 Q9.5 14.5 9.5 16 V20 H6.5 Q4 20 4 17.5 Z"),
    BUSCAR("M17.5 11 A6.5 6.5 0 1 1 4.5 11 A6.5 6.5 0 1 1 17.5 11 Z M15.8 15.8 L20 20", "M17.5 11 A6.5 6.5 0 1 1 4.5 11 A6.5 6.5 0 1 1 17.5 11 Z"),
    MAS("M12 5 V19 M5 12 H19"), MENOS("M5 12 H19"),
    CHAT("M12 4 C16.8 4 20.3 7.2 20.3 11.3 C20.3 15.4 16.8 18.6 12 18.6 Q10.6 18.6 9.3 18.3 L5.6 20 Q4.8 20.3 5 19.4 L5.6 16.4 C4.4 15 3.7 13.3 3.7 11.3 C3.7 7.2 7.2 4 12 4 Z M8.8 11.4 H8.81 M12 11.4 H12.01 M15.2 11.4 H15.21", "M12 4 C16.8 4 20.3 7.2 20.3 11.3 C20.3 15.4 16.8 18.6 12 18.6 Q10.6 18.6 9.3 18.3 L5.6 20 Q4.8 20.3 5 19.4 L5.6 16.4 C4.4 15 3.7 13.3 3.7 11.3 C3.7 7.2 7.2 4 12 4 Z"),
    PERFIL("M15.8 8 A3.8 3.8 0 1 1 8.2 8 A3.8 3.8 0 1 1 15.8 8 Z M4.8 20 C5.2 16.5 8 14.8 12 14.8 C16 14.8 18.8 16.5 19.2 20", "M15.8 8 A3.8 3.8 0 1 1 8.2 8 A3.8 3.8 0 1 1 15.8 8 Z M4.8 20 C5.2 16.5 8 14.8 12 14.8 C16 14.8 18.8 16.5 19.2 20 Z"),
    ATRAS("M14.5 5.5 L8 12 L14.5 18.5"), ADELANTE("M9.5 5.5 L16 12 L9.5 18.5"), ABAJO("M5.5 9.5 L12 16 L18.5 9.5"),
    CERRAR("M6.5 6.5 L17.5 17.5 M17.5 6.5 L6.5 17.5"),
    PUNTOS("M5.5 12 H5.51 M12 12 H12.01 M18.5 12 H18.51"),
    ENVIAR("M20 4 L3.8 10.2 Q3 10.6 3.8 11 L10.4 13.6 L13 20.2 Q13.4 21 13.8 20.2 Z M20 4 L10.4 13.6", "M20 4 L3.8 10.2 Q3 10.6 3.8 11 L10.4 13.6 L13 20.2 Q13.4 21 13.8 20.2 Z"),
    CORAZON("M12 20 C6.5 16 3.8 12.8 3.8 9.3 C3.8 6.6 5.8 4.6 8.3 4.6 C9.9 4.6 11.2 5.4 12 6.7 C12.8 5.4 14.1 4.6 15.7 4.6 C18.2 4.6 20.2 6.6 20.2 9.3 C20.2 12.8 17.5 16 12 20 Z", "M12 20 C6.5 16 3.8 12.8 3.8 9.3 C3.8 6.6 5.8 4.6 8.3 4.6 C9.9 4.6 11.2 5.4 12 6.7 C12.8 5.4 14.1 4.6 15.7 4.6 C18.2 4.6 20.2 6.6 20.2 9.3 C20.2 12.8 17.5 16 12 20 Z"),
    COMENTARIO("M6.5 4.5 H17.5 Q20 4.5 20 7 V14 Q20 16.5 17.5 16.5 H12 L8 20 V16.5 H6.5 Q4 16.5 4 14 V7 Q4 4.5 6.5 4.5 Z", "M6.5 4.5 H17.5 Q20 4.5 20 7 V14 Q20 16.5 17.5 16.5 H12 L8 20 V16.5 H6.5 Q4 16.5 4 14 V7 Q4 4.5 6.5 4.5 Z"),
    COMPARTIR("M12 14.5 V4 M7.8 8 L12 3.8 L16.2 8 M5 12.5 V17.5 Q5 20 7.5 20 H16.5 Q19 20 19 17.5 V12.5"),
    GUARDAR("M7.5 4 H16.5 Q18.5 4 18.5 6 V20 L12 15.5 L5.5 20 V6 Q5.5 4 7.5 4 Z", "M7.5 4 H16.5 Q18.5 4 18.5 6 V20 L12 15.5 L5.5 20 V6 Q5.5 4 7.5 4 Z"),
    CAMPANA("M6 16.5 C7.2 15 7.2 13 7.2 10.5 C7.2 7.6 9.2 5.4 12 5.4 C14.8 5.4 16.8 7.6 16.8 10.5 C16.8 13 16.8 15 18 16.5 Z M10 19.5 Q12 21 14 19.5 M12 5.4 V3.8", "M6 16.5 C7.2 15 7.2 13 7.2 10.5 C7.2 7.6 9.2 5.4 12 5.4 C14.8 5.4 16.8 7.6 16.8 10.5 C16.8 13 16.8 15 18 16.5 Z"),
    CAMPANA_NO("M6 16.5 C7.2 15 7.2 13 7.2 10.5 C7.2 7.6 9.2 5.4 12 5.4 C14.8 5.4 16.8 7.6 16.8 10.5 C16.8 13 16.8 15 18 16.5 Z M10 19.5 Q12 21 14 19.5 M4 4 L20 20"),
    AJUSTES("M4 7.5 H11 M17 7.5 H20 M16.8 7.5 A2.8 2.8 0 1 1 11.2 7.5 A2.8 2.8 0 1 1 16.8 7.5 Z M4 16.5 H7 M13 16.5 H20 M12.8 16.5 A2.8 2.8 0 1 1 7.2 16.5 A2.8 2.8 0 1 1 12.8 16.5 Z"),
    FOTO("M7 4.5 H17 Q20 4.5 20 7.5 V16.5 Q20 19.5 17 19.5 H7 Q4 19.5 4 16.5 V7.5 Q4 4.5 7 4.5 Z M10.2 9.2 A1.5 1.5 0 1 1 7.2 9.2 A1.5 1.5 0 1 1 10.2 9.2 Z M4.3 17 L9 13 Q10 12.2 11 13 L13 14.8 L15.2 12.6 Q16.2 11.7 17.2 12.6 L20 15.2"),
    CAMARA("M8.5 6.5 L9.6 4.9 Q10 4.4 10.6 4.4 H13.4 Q14 4.4 14.4 4.9 L15.5 6.5 H17.5 Q20 6.5 20 9 V16.5 Q20 19 17.5 19 H6.5 Q4 19 4 16.5 V9 Q4 6.5 6.5 6.5 Z M15.4 12.6 A3.4 3.4 0 1 1 8.6 12.6 A3.4 3.4 0 1 1 15.4 12.6 Z"),
    GRUPO("M12 8 A3 3 0 1 1 6 8 A3 3 0 1 1 12 8 Z M3.5 18.5 C3.8 15.5 6 14.2 9 14.2 C12 14.2 14.2 15.5 14.5 18.5 M15 5.4 A2.8 2.8 0 0 1 15 10.7 M17 14.6 C19 15.1 20.3 16.4 20.5 18.5", "M12 8 A3 3 0 1 1 6 8 A3 3 0 1 1 12 8 Z M3.5 18.5 C3.8 15.5 6 14.2 9 14.2 C12 14.2 14.2 15.5 14.5 18.5 Z"),
    TELEFONO("M7.2 4.2 H9 Q9.8 4.2 10 5 L10.8 8 Q11 8.7 10.4 9.2 L9 10.4 Q10.6 13.6 13.6 15 L14.8 13.6 Q15.3 13 16 13.2 L19 14 Q19.8 14.2 19.8 15 V16.8 Q19.8 19.8 16.8 19.8 C10 19.4 4.6 14 4.2 7.2 Q4.2 4.2 7.2 4.2 Z", "M7.2 4.2 H9 Q9.8 4.2 10 5 L10.8 8 Q11 8.7 10.4 9.2 L9 10.4 Q10.6 13.6 13.6 15 L14.8 13.6 Q15.3 13 16 13.2 L19 14 Q19.8 14.2 19.8 15 V16.8 Q19.8 19.8 16.8 19.8 C10 19.4 4.6 14 4.2 7.2 Q4.2 4.2 7.2 4.2 Z"),
    LAPIZ("M4.5 19.5 L5.3 15.6 L15.6 5.3 Q16.6 4.3 17.6 5.3 L18.7 6.4 Q19.7 7.4 18.7 8.4 L8.4 18.7 Z M13.8 7.2 L16.8 10.2"),
    BASURA("M5 7 H19 M9.5 7 V5.5 Q9.5 4.2 10.8 4.2 H13.2 Q14.5 4.2 14.5 5.5 V7 M6.7 7 L7.4 17.8 Q7.5 19.8 9.5 19.8 H14.5 Q16.5 19.8 16.6 17.8 L17.3 7 M10.3 11 V16 M13.7 11 V16"),
    COPIAR("M10.5 8.5 H17 Q19.5 8.5 19.5 11 V17.5 Q19.5 20 17 20 H10.5 Q8 20 8 17.5 V11 Q8 8.5 10.5 8.5 Z M5.5 15.5 Q4.5 15 4.5 13.5 V7 Q4.5 4.5 7 4.5 H13 Q14.5 4.5 15.2 5.5"),
    RESPONDER("M9.5 6 L4.5 11 L9.5 16 M4.8 11 H13 Q19.5 11 19.5 18"),
    REENVIAR("M14.5 6 L19.5 11 L14.5 16 M19.2 11 H11 Q4.5 11 4.5 18"),
    FIJAR("M9 4.5 H15 M10 4.5 V9.5 L7.2 13 V14.5 H16.8 V13 L14 9.5 V4.5 M12 14.5 V20", "M10 4.5 H14 V9.5 L16.8 13 V14.5 H7.2 V13 L10 9.5 Z"),
    ARCHIVAR("M4.5 5 H19.5 V9 H4.5 Z M5.8 9 V16.5 Q5.8 19 8.3 19 H15.7 Q18.2 19 18.2 16.5 V9 M10 12.8 H14"),
    ESTRELLA("M12 4 L14.3 9 L19.7 9.6 L15.7 13.3 L16.8 18.7 L12 16 L7.2 18.7 L8.3 13.3 L4.3 9.6 L9.7 9 Z", "M12 4 L14.3 9 L19.7 9.6 L15.7 13.3 L16.8 18.7 L12 16 L7.2 18.7 L8.3 13.3 L4.3 9.6 L9.7 9 Z"),
    PALOMA("M5 12.6 L10 17.4 L19 7"), DOBLE("M2.5 12.8 L6.8 17 L15 7.6 M11.4 16.2 L12.2 17 L20.8 7.6"), RELOJ("M20 12 A8 8 0 1 1 4 12 A8 8 0 1 1 20 12 Z M12 7.5 V12 L15 14"),
    CANDADO("M7.5 10.5 H16.5 Q18.5 10.5 18.5 12.5 V17.5 Q18.5 19.8 16.5 19.8 H7.5 Q5.5 19.8 5.5 17.5 V12.5 Q5.5 10.5 7.5 10.5 Z M8.2 10.5 V8 A3.8 3.8 0 0 1 15.8 8 V10.5", "M7.5 10.5 H16.5 Q18.5 10.5 18.5 12.5 V17.5 Q18.5 19.8 16.5 19.8 H7.5 Q5.5 19.8 5.5 17.5 V12.5 Q5.5 10.5 7.5 10.5 Z"),
    SOL("M15.8 12 A3.8 3.8 0 1 1 8.2 12 A3.8 3.8 0 1 1 15.8 12 Z M12 3.5 V5 M12 19 V20.5 M3.5 12 H5 M19 12 H20.5 M6 6 L7 7 M17 17 L18 18 M18 6 L17 7 M7 17 L6 18"),
    LUNA("M19.5 14.2 A8 8 0 1 1 9.8 4.5 A6.4 6.4 0 0 0 19.5 14.2 Z", "M19.5 14.2 A8 8 0 1 1 9.8 4.5 A6.4 6.4 0 0 0 19.5 14.2 Z"),
    ONDAS("M4.5 10.5 V13.5 M8.2 7.5 V16.5 M12 4.5 V19.5 M15.8 8 V16 M19.5 10.5 V13.5"),
    SONIDO("M4.5 9.8 H7.5 L12 6 V18 L7.5 14.2 H4.5 Z M15.3 9.2 Q17 12 15.3 14.8 M17.8 6.8 Q21 12 17.8 17.2", "M4.5 9.8 H7.5 L12 6 V18 L7.5 14.2 H4.5 Z"),
    MICROFONO("M9 7 A3 3 0 0 1 15 7 V11.5 A3 3 0 0 1 9 11.5 Z M5.8 11.2 A6.2 6.2 0 0 0 18.2 11.2 M12 17.4 V20.2 M9 20.2 H15", "M9 7 A3 3 0 0 1 15 7 V11.5 A3 3 0 0 1 9 11.5 Z"),
    MICROFONO_NO("M9 7 A3 3 0 0 1 15 7 V11.5 A3 3 0 0 1 9 11.5 Z M5.8 11.2 A6.2 6.2 0 0 0 18.2 11.2 M12 17.4 V20.2 M9 20.2 H15 M4.6 4.2 L19.4 19.8"),
    VIBRAR("M9.5 4.5 H14.5 Q16.5 4.5 16.5 6.5 V17.5 Q16.5 19.5 14.5 19.5 H9.5 Q7.5 19.5 7.5 17.5 V6.5 Q7.5 4.5 9.5 4.5 Z M4.2 9.5 V14.5 M19.8 9.5 V14.5"),
    TECLADO("M5.5 6 H18.5 Q21 6 21 8.5 V15.5 Q21 18 18.5 18 H5.5 Q3 18 3 15.5 V8.5 Q3 6 5.5 6 Z M7 10 H7.01 M10.4 10 H10.41 M13.8 10 H13.81 M17.2 10 H17.21 M8.5 14.3 H15.5"),
    GLOBO("M20 12 A8 8 0 1 1 4 12 A8 8 0 1 1 20 12 Z M4 12 H20 M12 4 C8.6 8 8.6 16 12 20 C15.4 16 15.4 8 12 4 Z"),
    BORRAR("M9 6 H18 Q20.5 6 20.5 8.5 V15.5 Q20.5 18 18 18 H9 L3.5 12 Z M11.5 9.5 L16.5 14.5 M16.5 9.5 L11.5 14.5"),
    MAYUS("M12 4.5 L19.5 12 H15.5 V18.5 H8.5 V12 H4.5 Z", "M12 4.5 L19.5 12 H15.5 V18.5 H8.5 V12 H4.5 Z"),
    INTRO("M19 6.5 V10.5 Q19 13.5 16 13.5 H5.5 M9.5 9.5 L5.5 13.5 L9.5 17.5"),
    CARA("M20 12 A8 8 0 1 1 4 12 A8 8 0 1 1 20 12 Z M9.2 10 H9.21 M14.8 10 H14.81 M8.8 14 Q12 17 15.2 14"),
    OJO("M3.5 12 C6.5 6.6 17.5 6.6 20.5 12 C17.5 17.4 6.5 17.4 3.5 12 Z M14.6 12 A2.6 2.6 0 1 1 9.4 12 A2.6 2.6 0 1 1 14.6 12 Z"),
    CARPETA("M3.6 8 V7.2 Q3.6 5.4 5.4 5.4 H9.1 L11.2 7.7 H18.6 Q20.4 7.7 20.4 9.5 V16.8 Q20.4 18.6 18.6 18.6 H5.4 Q3.6 18.6 3.6 16.8 Z"),
    HOJA("M13.4 3.6 H7.4 Q5.6 3.6 5.6 5.4 V18.6 Q5.6 20.4 7.4 20.4 H16.6 Q18.4 20.4 18.4 18.6 V8.6 Z M13.4 3.6 V8.6 H18.4 M9 13 H15 M9 16.4 H13"),
    CHISPA("M12 3.8 Q12.8 11.2 20.2 12 Q12.8 12.8 12 20.2 Q11.2 12.8 3.8 12 Q11.2 11.2 12 3.8 Z", "M12 3.8 Q12.8 11.2 20.2 12 Q12.8 12.8 12 20.2 Q11.2 12.8 3.8 12 Q11.2 11.2 12 3.8 Z"),
    FUEGO("M12 20.3 C8 20.3 5.4 17.7 5.4 14.3 C5.4 11 8 9.6 8.6 6 C11 7.2 11.6 9 11.4 10.8 C13 9.6 13.6 7 13 3.8 C16.6 6 18.6 10 18.6 14 C18.6 17.7 16 20.3 12 20.3 Z", "M12 20.3 C8 20.3 5.4 17.7 5.4 14.3 C5.4 11 8 9.6 8.6 6 C11 7.2 11.6 9 11.4 10.8 C13 9.6 13.6 7 13 3.8 C16.6 6 18.6 10 18.6 14 C18.6 17.7 16 20.3 12 20.3 Z"),
    TROFEO("M7.5 4.5 H16.5 V10 A4.5 4.5 0 0 1 7.5 10 Z M7.5 6.5 H4.5 Q4.5 10.5 8 11 M16.5 6.5 H19.5 Q19.5 10.5 16 11 M12 14.5 V17.5 M8.5 19.8 H15.5 M12 17.5 V19.8", "M7.5 4.5 H16.5 V10 A4.5 4.5 0 0 1 7.5 10 Z"),
    RELOJ_ARENA("M4.5 12 A7.5 7.5 0 1 0 7 6.4 M4.8 4.8 L6.8 6.7 L4.8 8.8 M12 8 V12.2 L14.8 14"),
    PARAR("M8.6 6.8 H15.4 Q17.2 6.8 17.2 8.6 V15.4 Q17.2 17.2 15.4 17.2 H8.6 Q6.8 17.2 6.8 15.4 V8.6 Q6.8 6.8 8.6 6.8 Z", "M8.6 6.8 H15.4 Q17.2 6.8 17.2 8.6 V15.4 Q17.2 17.2 15.4 17.2 H8.6 Q6.8 17.2 6.8 15.4 V8.6 Q6.8 6.8 8.6 6.8 Z"),
    PLAY("M8 5.6 Q8 4.4 9.1 5 L18.6 11 Q19.6 12 18.6 13 L9.1 19 Q8 19.6 8 18.4 Z", "M8 5.6 Q8 4.4 9.1 5 L18.6 11 Q19.6 12 18.6 13 L9.1 19 Q8 19.6 8 18.4 Z"),
    GIRAR("M19 12 A7 7 0 1 1 15.8 6.1 M15.8 3 V6.4 H12.4"),
    CAPAS("M12 4 L20 8.4 L12 12.8 L4 8.4 Z M4.5 12.4 L12 16.5 L19.5 12.4 M4.5 16 L12 20 L19.5 16"),
    LAPTOP("M5.5 5.5 H18.5 C19 5.5 19.5 6 19.5 6.5 V15.5 H4.5 V6.5 C4.5 6 5 5.5 5.5 5.5 Z M2.5 18.5 H21.5"),
    DISCO("M5 6.5 C5 4.2 19 4.2 19 6.5 V17.5 C19 19.8 5 19.8 5 17.5 Z M5 6.5 C5 8.8 19 8.8 19 6.5 M5 12 C5 14.3 19 14.3 19 12"),
    PULSO("M3.5 12.5 H7.5 L10 6 L14 18.5 L16.5 12.5 H20.5"),
    AYUDA("M20 12 A8 8 0 1 1 4 12 A8 8 0 1 1 20 12 Z M9.6 9.8 C9.6 6.8 14.4 6.8 14.4 9.8 C14.4 11.6 12 11.8 12 13.6 M12 16.4 H12.01"),
    ACCESO("M13.6 5.2 A1.6 1.6 0 1 1 10.4 5.2 A1.6 1.6 0 1 1 13.6 5.2 Z M5 9 Q12 10.8 19 9 M12 10 V14 M12 14 L9 20 M12 14 L15 20"),
    CIRCULO("M20 12 A8 8 0 1 1 4 12 A8 8 0 1 1 20 12 Z"),
    ;
    internal val trazos: Path by lazy { PathParser().parsePathString(trazo).toPath() }
    internal val relleno: Path? by lazy { solido.ifEmpty { null }?.let { PathParser().parsePathString(it).toPath() } }
}

/** `activo` rellena la figura con un resorte. `dibujo` (0..1) traza el icono como a mano. */
@Composable
fun Icono(i: Ico, modifier: Modifier = Modifier, tam: Dp = 24.dp, tinte: Color = color.tinta, activo: Boolean = false, dibujo: Float = 1f, grosor: Float = if (i == Ico.PUNTOS) 3f else 1.8f, que: String? = null) {
    val lleno by animateFloatAsState(if (activo && i.relleno != null) 1f else 0f, motor.resorte(.55f, 500f), label = "icono")
    val corte = remember { Path() }
    Canvas(modifier.size(tam).then(if (que == null) Modifier else Modifier.semantics { contentDescription = que }).graphicsLayer { val s = 1f + .12f * lleno * (1f - lleno) * 4f; scaleX = s; scaleY = s }) {
        scale(size.width / 24f, size.height / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (lleno > 0f) drawPath(i.relleno!!, tinte, alpha = lleno.coerceIn(0f, 1f))
            val p = if (dibujo >= 1f) i.trazos else corte.also { c -> c.reset(); val m = android.graphics.PathMeasure(i.trazos.asAndroidPath(), false); do { m.getSegment(0f, m.length * dibujo, c.asAndroidPath(), true) } while (m.nextContour()) }
            drawPath(p, tinte, style = Stroke(grosor, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
