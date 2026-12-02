package it.justapps.justchords.ui

import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.max
import it.justapps.ui.JustIcons
import it.justapps.ui.JustTheme
import it.justapps.ui.justFrame
import it.justapps.ui.joinedShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import it.justapps.justchords.ChordsApp
import it.justapps.justchords.data.Settings

val LocalNav = staticCompositionLocalOf<NavHostController> { error("no nav") }

@Composable
fun app(): ChordsApp = LocalContext.current.applicationContext as ChordsApp

@Composable
fun settings(): Settings = app().settings.state.collectAsState().value

/** The web app's words, in the language chosen in the app (like the site's IT/EN switch). */
@Composable
fun rememberT(): (String) -> String {
    val lang = settings().lang
    return remember(lang) { val m = if (lang == "it") I18n.it else I18n.en; { k: String -> m[k] ?: k } }
}

@Composable
fun LevelBadge(level: Int, modifier: Modifier = Modifier) {
    val t = rememberT()
    val c = when (level) {
        1 -> just.level1
        2 -> just.level2
        else -> just.level3
    }
    Row(
        modifier.clip(CircleShape).background(c.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            for (i in 1..3) Box(Modifier.width(3.dp).height((4 + i * 3).dp).clip(RoundedCornerShape(1.dp)).background(if (i <= level) c else c.copy(alpha = 0.25f)))
        }
        Spacer(Modifier.width(6.dp))
        Text(t("level$level"), color = c, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The big rounded card of justapps.it. */
@Composable
fun JustCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    val inner: @Composable () -> Unit = { Column(Modifier.padding(padding), content = content) }
    if (onClick != null) {
        Surface(onClick, modifier.border(1.dp, just.line, shape), shape = shape, color = just.card, content = inner)
    } else {
        Surface(modifier.border(1.dp, just.line, shape), shape = shape, color = just.card, content = inner)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        action()
    }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, small: Boolean = false) {
    Text(text, modifier, color = just.muted, style = if (small) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium)
}

@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = just.muted) {
    Text(text.uppercase(), modifier, color = color, fontFamily = PlexMono, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.8.sp)
}

/**
 * A page in the Just UI style: a large free title that closes into a frame when the content
 * scrolls, back button as a round piece on the left, actions on the right.
 */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = { },
    actions: @Composable RowScope.() -> Unit = {},
    floating: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val nav = LocalNav.current
    val density = LocalDensity.current
    var offset by remember { mutableFloatStateOf(0f) }
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                offset = (offset - consumed.y).coerceAtLeast(0f)
                if (available.y > 0f) offset = 0f // pulled past the top
                return Offset.Zero
            }
        }
    }
    val scrolled = offset > with(density) { 24.dp.toPx() }
    val back: (() -> Unit)? = onBack?.let { { if (nav.previousBackStackEntry != null) nav.popBackStack() else nav.navigate("home") } }
    Scaffold(
        Modifier.fillMaxSize().nestedScroll(connection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = floating,
        topBar = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(0f to just.bg, 0.6f to just.bg, 1f to Color.Transparent))
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp),
            ) { PageBar(title, framed = scrolled, onBack = back, actions = actions) }
        },
        content = content,
    )
}

/** The Just UI app bar with a free slot for actions (icon buttons). */
@Composable
fun PageBar(title: String, framed: Boolean, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    val closed = framed || onBack != null
    val t by animateFloatAsState(if (closed) 1f else 0f, JustTheme.ease(500), label = "appbar")
    var actionsWidth by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(70.dp)) {
        val aw = with(density) { actionsWidth.toDp() }.let { if (it > 0.dp) it + 14.dp else 0.dp }
        if (aw > 0.dp || t > 0f) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .width(lerp(aw, maxWidth, t))
                    .height(70.dp)
                    .justFrame(),
            )
        }
        if (onBack != null || t > 0f) {
            Box(
                Modifier
                    .padding(7.dp)
                    .size(56.dp)
                    .graphicsLayer { scaleX = 0.5f + 0.5f * t; scaleY = scaleX; alpha = if (onBack != null) t else 0f }
                    .clip(CircleShape)
                    .background(JustTheme.active)
                    .then(if (onBack != null) Modifier.clickable(onClick = onBack) else Modifier),
                contentAlignment = Alignment.Center,
            ) { if (onBack != null) Icon(JustIcons.ChevronLeft, "Back", Modifier.size(22.dp), tint = Color.White) }
        }
        val start = lerp(8.dp, if (onBack != null) 76.dp else 22.dp, t)
        val room = maxWidth - aw - start - 8.dp
        Box(
            Modifier
                .offset(x = start)
                .width(max(0.dp, room * (1f + t)))
                .height(70.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    scaleX = 1f - 0.5f * t
                    scaleY = scaleX
                }
                .semantics { heading() },
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(title, fontSize = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.1).sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
        }
        Row(
            Modifier.align(Alignment.CenterEnd).padding(end = 7.dp).onSizeChanged { actionsWidth = it.width },
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/** A choice between joined pieces, Just UI style: the chosen one is a white piece. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.height(44.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEachIndexed { i, (v, label) ->
            val on = v == selected
            val fill by androidx.compose.animation.animateColorAsState(if (on) Color.White else JustTheme.piece, JustTheme.ease(250), label = "seg")
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .clip(joinedShape(first = i == 0, last = i == options.lastIndex, outer = 22.dp, inner = 6.dp))
                    .background(fill)
                    .clickable { onSelect(v) }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, maxLines = 1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.Black else Color.White, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** A row that is one piece of a joined block: [pos] is (index, count); null keeps a plain row. */
fun Modifier.joinedRow(pos: Pair<Int, Int>?): Modifier {
    if (pos == null) return this.fillMaxWidth()
    val (i, n) = pos
    return this.padding(horizontal = 14.dp).padding(top = if (i == 0) 0.dp else 3.dp).fillMaxWidth()
        .clip(joinedShape(first = i == 0, last = i == n - 1, outer = 24.dp, inner = 6.dp, vertical = true))
        .background(JustTheme.piece)
}

/** The just Chords symbol on its ink tile. */
@Composable
fun JustChordsLogo(size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Color(0xFF141414)).border(1.dp, just.line, RoundedCornerShape(size * 0.3f)), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(it.justapps.justchords.R.drawable.just_chords_symbol), "just Chords", Modifier.size(size * 0.56f))
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

/** AssistChip nello stile Just: pezzo pieno, pillola, niente bordo. */
@Composable
fun JustAssist(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    colors: androidx.compose.material3.ChipColors = androidx.compose.material3.AssistChipDefaults.assistChipColors(
        containerColor = JustTheme.piece, labelColor = androidx.compose.ui.graphics.Color.White,
        leadingIconContentColor = JustOrange, trailingIconContentColor = JustTheme.muted,
    ),
) = androidx.compose.material3.AssistChip(onClick, label, modifier, leadingIcon = leadingIcon, trailingIcon = trailingIcon, colors = colors, border = null, shape = CircleShape)
