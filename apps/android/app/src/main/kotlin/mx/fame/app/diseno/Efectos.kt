package mx.fame.app.diseno

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import mx.fame.app.nucleo.Calidad

/** Toque con respuesta física: se comprime, se inclina un poco hacia el dedo y rebota al soltar. */
fun Modifier.pulsable(
    escala: Float = .965f, activo: Boolean = true, sonido: Sonido? = null, haptica: Toque? = Toque.LIGERO, rol: Role = Role.Button, que: String? = null,
    alMantener: (() -> Unit)? = null, alTocar: () -> Unit,
): Modifier = composed {
    val fuente = remember { MutableInteractionSource() }
    val dentro by fuente.collectIsPressedAsState()
    val p by animateFloatAsState(if (dentro) 1f else 0f, motor.toque(), label = "toque")
    var hacia by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(fuente) { fuente.interactions.collect { if (it is PressInteraction.Press) hacia = it.pressPosition } }
    val taller = LocalTaller.current
    val iman = !motor.quieto
    graphicsLayer {
        val s = 1f - (1f - escala) * p; scaleX = s; scaleY = s
        if (iman && size.width > 0) { translationX = ((hacia.x / size.width - .5f) * 5.dp.toPx() * p); translationY = ((hacia.y / size.height - .5f) * 3.dp.toPx() * p) }
        alpha = if (activo) 1f else .4f
    }.combinedClickable(
        fuente, null, enabled = activo, role = rol, onClickLabel = que,
        onLongClick = alMantener?.let { f -> { taller.vibrar(Toque.MEDIO); f() } },
        onClick = { haptica?.let(taller::vibrar); sonido?.let(taller::sonar); alTocar() },
    )
}

/** Sombra amplia y suave, más una corta de contacto. En ahorro de energía se quita. */
fun Modifier.flota(forma: Shape, alto: Dp = 18.dp): Modifier = composed {
    if (LocalCalidad.current == Calidad.AHORRO) this
    else {
        val c = color.sombra
        dropShadow(forma, Shadow(radius = alto * 1.6f, color = c, offset = DpOffset(0.dp, alto * .45f))).dropShadow(forma, Shadow(radius = 3.dp, color = c.copy(alpha = c.alpha * .6f), offset = DpOffset(0.dp, 1.dp)))
    }
}

/** El contenido se deshace en los extremos, en vez de cortarse detrás de los controles. */
fun Modifier.desvanecer(arriba: Dp = 0.dp, abajo: Dp = 0.dp): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val a = arriba.toPx(); val b = abajo.toPx()
    if (a > 0) drawRect(Brush.verticalGradient(0f to Color.Transparent, .55f to Color.Black.copy(alpha = .55f), 1f to Color.Black, endY = a), blendMode = BlendMode.DstIn, size = size.copy(height = a))
    if (b > 0) drawRect(Brush.verticalGradient(0f to Color.Black, .45f to Color.Black.copy(alpha = .55f), 1f to Color.Transparent, startY = size.height - b, endY = size.height), Offset(0f, size.height - b), size.copy(height = b), blendMode = BlendMode.DstIn)
}

/** Aparece enfocándose: sube, se aclara y pierde desenfoque. `turno` escalona los elementos vecinos. */
fun Modifier.aparece(turno: Int = 0, desde: Dp = 14.dp, clave: Any? = Unit, borroso: Dp = 10.dp): Modifier = composed {
    val m = motor
    val v = remember(clave) { Animatable(0f) }
    LaunchedEffect(clave) { v.animateTo(1f, m.entra(460, if (m.quieto) 0 else turno.coerceAtMost(9) * 45)) }
    val f = v.value
    graphicsLayer { alpha = f; if (!m.quieto) translationY = (1 - f) * desde.toPx() }
        .then(if (f < 1f && !m.quieto && borroso > 0.dp && LocalCalidad.current <= Calidad.ALTA) Modifier.blur(borroso * (1 - f), BlurredEdgeTreatment.Unbounded) else Modifier)
}

@Composable
fun recuerdaFuente() = remember { MutableInteractionSource() }

/** Toque sin efecto propio (fondos que cierran). */
fun Modifier.toqueSimple(que: String? = null, alTocar: () -> Unit): Modifier = composed { clickable(remember { MutableInteractionSource() }, null, onClickLabel = que, onClick = alTocar) }
