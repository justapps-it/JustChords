// Copiato da justapps-it/justUi (android/justui), commit e35f7ab. Licenza AGPL-3.0.
package it.justapps.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ── Lista ──

/** Una voce della lista, come la descrivi dentro [JustList]. */
class JustListScope internal constructor(internal val open: MutableState<Any?>) {
    internal class Entry(
        val key: Any,
        val selected: Boolean,
        val menu: List<JustAction>,
        val content: @Composable (menuOpen: Boolean, openMenu: () -> Unit) -> Unit,
    )

    internal val entries = mutableListOf<Entry>()

    /** Una riga già pronta: icona, titolo, sottotitolo, dettaglio e un menu che si apre tenendo premuto. */
    fun row(
        title: String,
        key: Any = title,
        subtitle: String? = null,
        icon: ImageVector? = null,
        detail: String? = null,
        selected: Boolean = false,
        dim: Boolean = false,
        strike: Boolean = false,
        menu: List<JustAction> = emptyList(),
        onLongClick: (() -> Unit)? = null,
        onClick: () -> Unit = {},
    ) {
        entries += Entry(key, selected, menu) { _, openMenu ->
            JustRowContent(
                title = title, subtitle = subtitle, icon = icon, detail = detail, dim = dim, strike = strike,
                onClick = onClick,
                onLongClick = onLongClick ?: if (menu.isNotEmpty()) openMenu else null,
            )
        }
    }

    /** Una voce con il contenuto che vuoi tu; prende comunque gli angoli e il menu della lista. */
    fun item(
        key: Any,
        selected: Boolean = false,
        menu: List<JustAction> = emptyList(),
        content: @Composable (openMenu: () -> Unit) -> Unit,
    ) {
        entries += Entry(key, selected, menu) { _, openMenu -> content(openMenu) }
    }
}

/**
 * Righe unite con 3 dp tra l'una e l'altra: angoli tondi in cima e in fondo, stretti in mezzo.
 * Una riga scelta si arrotonda tutta, le vicine si stringono meno. Un solo menu aperto alla volta.
 */
@Composable
fun JustList(modifier: Modifier = Modifier, content: JustListScope.() -> Unit) {
    val open = remember { mutableStateOf<Any?>(null) }
    val scope = JustListScope(open).apply(content)
    val entries = scope.entries
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        entries.forEachIndexed { i, entry ->
            val menuOpen = open.value == entry.key && entry.menu.isNotEmpty()
            val prevSelected = entries.getOrNull(i - 1)?.selected == true
            val nextSelected = entries.getOrNull(i + 1)?.selected == true
            val top: Dp = when {
                entry.selected -> 32.dp
                menuOpen -> 24.dp
                i == 0 -> 20.dp
                prevSelected -> 14.dp
                else -> 6.dp
            }
            val bottom: Dp = when {
                entry.selected -> 32.dp
                menuOpen -> 24.dp
                i == entries.lastIndex -> 20.dp
                nextSelected -> 14.dp
                else -> 6.dp
            }
            val shape = animatedCorners(top, top, bottom, bottom)
            val fill by animateColorAsState(
                when { entry.selected -> JustTheme.active; menuOpen -> JustTheme.surface; else -> JustTheme.piece },
                JustTheme.ease(300), label = "rowFill",
            )
            val inset by animateDpAsState(if (menuOpen) 6.dp else 0.dp, JustTheme.ease(350), label = "inset")
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(fill)
                    .padding(inset)
                    .semantics {
                        if (entry.menu.isNotEmpty()) {
                            customActions = entry.menu.map { a -> CustomAccessibilityAction(a.label) { a.onClick(); true } }
                        }
                        if (entry.selected) stateDescription = "Scelta"
                    },
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(if (menuOpen) 18.dp else 0.dp))
                        .background(if (menuOpen) JustTheme.piece else Color.Transparent),
                ) {
                    entry.content(menuOpen) { open.value = if (open.value == entry.key) null else entry.key }
                }
                AnimatedVisibility(
                    visible = menuOpen,
                    enter = expandVertically(JustTheme.ease(350)) + fadeIn(JustTheme.ease(250)),
                    exit = shrinkVertically(JustTheme.ease(300)) + fadeOut(JustTheme.ease(150)),
                ) {
                    Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        entry.menu.forEachIndexed { j, action ->
                            Piece(
                                onClick = { open.value = null; action.onClick() },
                                modifier = Modifier.weight(1f).heightIn(min = 60.dp),
                                shape = RoundedCornerShape(
                                    topStart = 6.dp, topEnd = 6.dp,
                                    bottomStart = if (j == 0) 18.dp else 6.dp,
                                    bottomEnd = if (j == entry.menu.lastIndex) 18.dp else 6.dp,
                                ),
                                label = action.label,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    val tint = if (action.danger) JustTheme.danger else Color.White
                                    action.icon?.let { JustIcon(it, size = 20.dp, tint = tint) }
                                    Line(action.label, 13.sp, weight = FontWeight.Medium, color = tint)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Il contenuto di una riga, da usare anche fuori da [JustList] dentro un [JustListScope.item]. */
@Composable
fun JustRowContent(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    detail: String? = null,
    dim: Boolean = false,
    strike: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.985f)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onLongClickLabel = if (onLongClick != null) "Apri menu" else null,
                onLongClick = onLongClick?.let { { haptic.performHapticFeedback(HapticFeedbackType.LongPress); it() } },
                onClick = onClick,
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .graphicsLayer { alpha = if (dim) 0.6f else 1f },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                JustIcon(icon, size = 20.dp)
            }
        }
        Column(Modifier.weight(1f)) {
            BasicText(
                title,
                style = justText(16.sp, FontWeight.Medium).copy(textDecoration = if (strike) TextDecoration.LineThrough else null),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let { Line(it, 14.sp, color = JustTheme.muted) }
        }
        detail?.let { Line(it, 14.sp, color = JustTheme.muted) }
    }
}

// ── Impostazioni ──

/**
 * Una riga di impostazione: con [onCheckedChange] un interruttore, con [options] una scelta tra pezzi uniti.
 */
@Composable
fun JustSettingRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    checked: Boolean = false,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    options: List<String> = emptyList(),
    value: String? = null,
    onValueChange: (String) -> Unit = {},
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(JustTheme.piece)
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
                } else Modifier,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Line(title, 16.sp, weight = FontWeight.Medium)
                subtitle?.let { Line(it, 14.sp, color = JustTheme.muted) }
            }
            if (onCheckedChange != null) Toggle(checked)
        }
        if (options.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                options.forEachIndexed { i, option ->
                    val on = option == value
                    val color by animateColorAsState(if (on) Color.White else JustTheme.active.copy(alpha = 0.55f), JustTheme.ease(250), label = "opt")
                    Piece(
                        onClick = { onValueChange(option) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .semantics { stateDescription = if (on) "Scelto" else "" },
                        shape = joinedShape(first = i == 0, last = i == options.lastIndex, outer = 24.dp),
                        color = color,
                    ) { Line(option, 15.sp, weight = FontWeight.SemiBold, color = if (on) Color.Black else Color.White) }
                }
            }
        }
    }
}

@Composable
private fun Toggle(checked: Boolean) {
    val track by animateColorAsState(if (checked) Color.White else JustTheme.active, JustTheme.ease(250), label = "track")
    val knob by animateColorAsState(if (checked) Color.Black else Color.White, JustTheme.ease(250), label = "knob")
    val x by animateDpAsState(if (checked) 24.dp else 4.dp, JustTheme.ease(350), label = "x")
    val r by animateDpAsState(if (checked) 13.dp else 9.dp, JustTheme.ease(350), label = "r")
    Box(Modifier.size(54.dp, 34.dp).clip(RoundedCornerShape(17.dp)).background(track)) {
        Box(Modifier.offset(x = x, y = 4.dp).size(26.dp).clip(RoundedCornerShape(r)).background(knob))
    }
}

// ── Caricamento ──

/** Righe finte che pulsano mentre i dati arrivano. */
@Composable
fun JustSkeletonList(modifier: Modifier = Modifier, rows: Int = 7) {
    val pulse = rememberInfiniteTransition(label = "skeleton")
    Column(
        modifier.fillMaxWidth().semantics { contentDescription = "Caricamento" },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(rows) { i ->
            val alpha by pulse.animateFloat(
                1f, 0.45f,
                infiniteRepeatable(tween(600), RepeatMode.Reverse, StartOffset(i * 120)),
                label = "row$i",
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .graphicsLayer { this.alpha = alpha }
                    .clip(joinedShape(first = i == 0, last = i == rows - 1, outer = 20.dp, inner = 6.dp, vertical = true))
                    .background(JustTheme.piece)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)))
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.width((120 + (i * 37) % 80).dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.1f)))
                    Box(Modifier.width((70 + (i * 23) % 60).dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.06f)))
                }
            }
        }
    }
}
