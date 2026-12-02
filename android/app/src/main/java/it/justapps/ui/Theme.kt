// Copiato da justapps-it/justUi (android/justui), commit e35f7ab. Licenza AGPL-3.0.
package it.justapps.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colori e curve condivisi con mobile.css e con JustTheme di Swift. */
object JustTheme {
    val screen = Color(0xFF0C0C0F)
    val surface = Color(0xFF1A1A1F)
    val piece = Color(0xFF26262C)
    val active = Color(0xFF4A4A53)
    val toast = Color(0xFF202026)
    val text = Color.White
    val muted = Color.White.copy(alpha = 0.65f)
    val line = Color.White.copy(alpha = 0.1f)
    val danger = Color(0xFFFF8F8F)
    val recording = Color(0xFFFF6B6B)
    val onDanger = Color(0xFF2A0000)

    /** cubic-bezier(0.16, 1, 0.3, 1), la stessa del web. */
    val easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    fun <T> ease(durationMillis: Int = 420): FiniteAnimationSpec<T> = tween(durationMillis, easing = easing)

    /** Font di tutti i componenti. Di default quello di sistema: passane un altro con [JustUi]. */
    val font: FontFamily
        @Composable get() = LocalJustFont.current
}

val LocalJustFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

/** Avvolge l'interfaccia e imposta il font dei componenti (per esempio Allo, se lo includi nell'app). */
@Composable
fun JustUi(font: FontFamily = FontFamily.Default, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalJustFont provides font, content = content)
}

@Composable
internal fun justText(size: TextUnit, weight: FontWeight = FontWeight.Normal, color: Color = JustTheme.text): TextStyle =
    TextStyle(fontFamily = JustTheme.font, fontSize = size, fontWeight = weight, color = color, lineHeight = size * 1.2f)

/** Un'azione dentro un menu, una barra o un gruppo di bottoni. */
@Immutable
data class JustAction(
    val label: String,
    val icon: ImageVector? = null,
    val danger: Boolean = false,
    val onClick: () -> Unit = {},
)

/**
 * Forma dei pezzi uniti: gli angoli esterni del gruppo sono tondi ([outer]),
 * quelli che toccano un vicino restano stretti ([inner]).
 */
fun joinedShape(first: Boolean, last: Boolean, outer: Dp = 28.dp, inner: Dp = 8.dp, vertical: Boolean = false): RoundedCornerShape {
    val start = if (first) outer else inner
    val end = if (last) outer else inner
    return if (vertical) {
        RoundedCornerShape(topStart = start, topEnd = start, bottomStart = end, bottomEnd = end)
    } else {
        RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
    }
}

/** Rimpicciolisce leggermente un elemento mentre lo premi (scala 0.97, come sul web). */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource, pressed: Float = 0.97f): Modifier {
    val isPressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) pressed else 1f, JustTheme.ease(220), label = "press")
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

/** La cornice dei componenti mobile: angoli 35, superficie scura e bordo sottile. */
fun Modifier.justFrame(radius: Dp = 35.dp, fill: Color = JustTheme.surface): Modifier {
    val shape = RoundedCornerShape(radius)
    return this.clip(shape).background(fill, shape).border(1.dp, JustTheme.line, shape)
}

internal val TitleSize = 38.sp
