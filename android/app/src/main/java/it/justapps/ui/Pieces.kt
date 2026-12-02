// Copiato da justapps-it/justUi (android/justui), commit e35f7ab. Licenza AGPL-3.0.
package it.justapps.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Un pezzo toccabile: forma, colore, scala alla pressione, niente ripple. */
@Composable
internal fun Piece(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    color: Color = JustTheme.piece,
    enabled: Boolean = true,
    label: String? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .pressScale(interaction)
            .clip(shape)
            .background(color)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = contentAlignment,
        content = content,
    )
}

@Composable
internal fun JustIcon(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 22.dp, tint: Color = Color.White) {
    Image(icon, contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

@Composable
internal fun Line(text: String, size: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier, weight: androidx.compose.ui.text.font.FontWeight = androidx.compose.ui.text.font.FontWeight.Normal, color: Color = JustTheme.text) {
    BasicText(text, modifier, style = justText(size, weight, color), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Angoli che si muovono con la stessa curva del resto. */
@Composable
internal fun animatedCorners(topStart: Dp, topEnd: Dp, bottomEnd: Dp, bottomStart: Dp, millis: Int = 350): RoundedCornerShape {
    val a by animateDpAsState(topStart, JustTheme.ease(millis), label = "ts")
    val b by animateDpAsState(topEnd, JustTheme.ease(millis), label = "te")
    val c by animateDpAsState(bottomEnd, JustTheme.ease(millis), label = "be")
    val d by animateDpAsState(bottomStart, JustTheme.ease(millis), label = "bs")
    return RoundedCornerShape(topStart = a, topEnd = b, bottomEnd = c, bottomStart = d)
}

/** Gli stessi valori, ma sul lato sinistro e destro. */
@Composable
internal fun animatedSides(start: Dp, end: Dp, millis: Int = 350): RoundedCornerShape = animatedCorners(start, end, end, start, millis)
