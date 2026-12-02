// Copiato da justapps-it/justUi (android/justui), commit e35f7ab. Licenza AGPL-3.0.
package it.justapps.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp

// ── Schermata ──

/**
 * Tiene insieme app bar, contenuto che scorre, barra in basso e quello che ci galleggia sopra
 * (un avviso, il tasto che si apre). [header] riceve true quando il contenuto è stato fatto scorrere.
 */
@Composable
fun JustScreen(
    header: @Composable (scrolled: Boolean) -> Unit,
    footer: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    floating: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val scrolled by remember { derivedStateOf { scroll.value > with(density) { 24.dp.toPx() } } }
    var headerHeight by remember { mutableIntStateOf(0) }
    var footerHeight by remember { mutableIntStateOf(0) }

    Box(modifier.fillMaxSize().background(JustTheme.screen)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(top = with(density) { headerHeight.toDp() }, bottom = with(density) { footerHeight.toDp() })
                .padding(14.dp),
            content = content,
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { headerHeight = it.height }
                .background(Brush.verticalGradient(0f to JustTheme.screen, 0.6f to JustTheme.screen, 1f to Color.Transparent))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 8.dp),
        ) { header(scrolled) }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { footerHeight = it.height },
        ) {
            Box(Modifier.padding(horizontal = 14.dp)) { floating() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to JustTheme.screen))
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
            ) { footer() }
        }
    }
}

// ── App bar ──

/**
 * Titolo grande e libero che si chiude in una cornice come quella della tab bar.
 *
 * @param subtitle si vede solo in cornice
 * @param initial l'iniziale del profilo, a sinistra nella cornice
 * @param framed true per chiuderla, di solito quando il contenuto scorre
 * @param onBack freccia indietro al posto del profilo: la barra resta sempre in cornice
 */
@Composable
fun JustAppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    initial: String = "",
    framed: Boolean = false,
    actions: List<JustAction> = emptyList(),
    onProfile: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    val closed = framed || onBack != null
    val t by animateFloatAsState(if (closed) 1f else 0f, JustTheme.ease(500), label = "appbar")
    val frameAlpha by animateFloatAsState(if (closed || actions.isNotEmpty()) 1f else 0f, JustTheme.ease(300), label = "frame")

    BoxWithConstraints(modifier.fillMaxWidth().height(70.dp)) {
        val actionsWidth = if (actions.isEmpty()) 0.dp else max(70.dp, (actions.size * 55 + 13).dp)
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .width(lerp(actionsWidth, maxWidth, t))
                .height(70.dp)
                .graphicsLayer { alpha = frameAlpha }
                .justFrame(),
        )

        Piece(
            onClick = { (onBack ?: onProfile)?.invoke() },
            modifier = Modifier
                .padding(7.dp)
                .size(56.dp)
                .graphicsLayer { scaleX = 0.5f + 0.5f * t; scaleY = scaleX; alpha = t },
            shape = CircleShape,
            color = JustTheme.active,
            enabled = closed,
            label = if (onBack == null) "Profilo" else "Indietro",
        ) {
            if (onBack == null) Line(initial, 19.sp, weight = FontWeight.SemiBold) else JustIcon(JustIcons.ChevronLeft)
        }

        val room = maxWidth - actionsWidth - lerp(16.dp, 92.dp, t)
        Box(
            Modifier
                .offset(x = lerp(8.dp, 76.dp, t), y = if (subtitle != null) (-10).dp * t else 0.dp)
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
            BasicText(
                title,
                style = justText(38.sp, FontWeight.Bold).copy(letterSpacing = (-1.1).sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (subtitle != null) {
            Line(
                subtitle, 14.sp,
                modifier = Modifier.offset(x = 76.dp, y = 37.dp).graphicsLayer { alpha = t },
                color = JustTheme.muted,
            )
        }

        Row(Modifier.align(Alignment.TopEnd).padding(7.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            actions.forEachIndexed { i, item ->
                Piece(
                    onClick = item.onClick,
                    modifier = Modifier.size(width = if (actions.size == 1) 56.dp else 52.dp, height = 56.dp),
                    shape = joinedShape(first = i == 0, last = i == actions.lastIndex),
                    label = item.label,
                ) { item.icon?.let { JustIcon(it, size = 20.dp, tint = if (item.danger) JustTheme.danger else Color.White) } }
            }
        }
    }
}

// ── Tab bar ──

@Immutable
data class JustTab<T>(
    val id: T,
    val label: String,
    val icon: ImageVector,
    /** Icona quando la scheda è aperta, per esempio piena invece che a contorno */
    val activeIcon: ImageVector? = null,
    /** Numero sull'icona, 0 per nasconderlo. Oltre 99 diventa "99+" */
    val badge: Int = 0,
    /** Un pallino: c'è qualcosa di nuovo, senza dire quanto */
    val dot: Boolean = false,
    val enabled: Boolean = true,
)

/** Quello che sta succedendo adesso: un timer, una registrazione, un caricamento. */
@Immutable
data class JustTabActivity(
    val label: String,
    /** Riga piccola sotto, per esempio il tempo o la percentuale */
    val detail: String? = null,
    val icon: ImageVector? = null,
    /** Da 0 a 1: riempie la barra da sinistra */
    val progress: Float? = null,
    /** I tasti a destra, per esempio pausa e stop */
    val controls: List<JustAction> = emptyList(),
    /** Tocco sul testo: di solito apre la schermata dell'attività */
    val onOpen: (() -> Unit)? = null,
)

/** Le modifiche in corso: le schede diventano Annulla e Salva. */
@Immutable
data class JustTabEditing(
    val onCancel: () -> Unit,
    val onSave: () -> Unit,
    val cancelLabel: String = "Annulla",
    val saveLabel: String = "Salva",
    val canSave: Boolean = true,
)

/** Una procedura a più passi: Indietro, i pallini e Avanti. */
@Immutable
data class JustTabSteps(
    val count: Int,
    /** Il passo attuale, da 0 */
    val current: Int,
    val onBack: () -> Unit,
    val onNext: () -> Unit,
    /** Avanti sull'ultimo passo. Senza, chiama onNext */
    val onDone: (() -> Unit)? = null,
    val nextLabel: String = "Avanti",
    val doneLabel: String = "Fine",
    val backLabel: String = "Indietro",
    /** false: Avanti spento finché il passo non è completo */
    val canNext: Boolean = true,
)

private enum class TabMode { Tabs, Selecting, Activity, Editing, Steps }

/** Tiene l'ultimo valore non nullo, così il contenuto resta mentre la barra torna alle schede. */
@Composable
private fun <T : Any> rememberLast(value: T?): T? {
    val last = remember { mutableStateOf(value) }
    if (value != null) last.value = value
    return last.value
}

/**
 * Schede in una cornice e un cerchio staccato per la ricerca o un'azione. La stessa barra diventa
 * campo di ricerca, barra di selezione, attività in corso, Annulla e Salva o procedura a passi.
 * Una cosa alla volta: la selezione vince, poi le modifiche, i passi e l'attività.
 *
 * @param onSearchingChange con questa il cerchio apre la ricerca
 * @param primaryAction il cerchio fa questa azione, bianco, al posto della ricerca
 * @param selectedCount sopra lo zero le schede lasciano il posto a [selectionActions]
 */
@Composable
fun <T> JustTabBar(
    tabs: List<JustTab<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    onReselect: ((T) -> Unit)? = null,
    searching: Boolean = false,
    onSearchingChange: ((Boolean) -> Unit)? = null,
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    onSearch: (String) -> Unit = {},
    placeholder: String = "Cerca",
    primaryAction: JustAction? = null,
    selectedCount: Int = 0,
    selectionActions: List<JustAction> = emptyList(),
    onCancelSelection: () -> Unit = {},
    selectionLabel: (Int) -> String = { if (it == 1) "1 scelta" else "$it scelte" },
    activity: JustTabActivity? = null,
    editing: JustTabEditing? = null,
    steps: JustTabSteps? = null,
) {
    val selecting = selectedCount > 0
    val mode = when {
        selecting -> TabMode.Selecting
        editing != null -> TabMode.Editing
        steps != null -> TabMode.Steps
        activity != null -> TabMode.Activity
        else -> TabMode.Tabs
    }
    val isSearching = searching && mode == TabMode.Tabs
    val canSearch = onSearchingChange != null && primaryAction == null
    val hasCircle = canSearch || primaryAction != null || selecting
    val circleShown = hasCircle && (mode == TabMode.Tabs || mode == TabMode.Selecting)
    val lastCount = rememberLast(if (selecting) selectedCount else null) ?: 1
    val lastActivity = rememberLast(activity)
    val lastEditing = rememberLast(editing)
    val lastSteps = rememberLast(steps)

    BackHandler(enabled = isSearching || selecting) {
        if (selecting) onCancelSelection() else onSearchingChange?.invoke(false)
    }

    BoxWithConstraints(modifier.fillMaxWidth().height(70.dp)) {
        val full = maxWidth
        val wide = max(70.dp, full - 78.dp)
        val boxWidth by animateDpAsState(
            when { !circleShown -> full; isSearching -> 70.dp; else -> wide }, JustTheme.ease(500), label = "box",
        )
        val circleWidth by animateDpAsState(
            when { !circleShown -> 0.dp; isSearching -> wide; else -> 70.dp }, JustTheme.ease(500), label = "circle",
        )

        Box(
            Modifier
                .width(boxWidth)
                .fillMaxHeight()
                .justFrame(),
        ) {
            Layer(mode == TabMode.Tabs, slide = false) {
                TabRow(tabs, selected, isSearching, wide - 14.dp, onSelect, onReselect) { onSearchingChange?.invoke(false) }
            }
            Layer(mode == TabMode.Selecting) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(28.dp))
                        .background(JustTheme.active)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    contentAlignment = Alignment.Center,
                ) { Line(selectionLabel(lastCount), 16.sp, weight = FontWeight.SemiBold) }
                selectionActions.forEachIndexed { i, item ->
                    Piece(
                        onClick = item.onClick,
                        modifier = Modifier.width(58.dp).fillMaxHeight(),
                        shape = RoundedCornerShape(
                            topStart = if (i == 0) 16.dp else 8.dp, bottomStart = if (i == 0) 16.dp else 8.dp,
                            topEnd = if (i == selectionActions.lastIndex) 28.dp else 8.dp, bottomEnd = if (i == selectionActions.lastIndex) 28.dp else 8.dp,
                        ),
                        label = item.label,
                    ) { item.icon?.let { JustIcon(it, tint = if (item.danger) JustTheme.danger else Color.White) } }
                }
            }
            if (lastActivity != null) {
                Layer(mode == TabMode.Activity) { ActivityRow(lastActivity) }
            }
            if (lastEditing != null) {
                Layer(mode == TabMode.Editing) {
                    Piece(lastEditing.onCancel, Modifier.weight(1f).fillMaxHeight(), joinedShape(first = true, last = false)) {
                        Line(lastEditing.cancelLabel, 15.sp, weight = FontWeight.SemiBold)
                    }
                    Piece(
                        lastEditing.onSave, Modifier.weight(1f).fillMaxHeight(), joinedShape(first = false, last = true),
                        color = Color.White, enabled = lastEditing.canSave,
                    ) { Line(lastEditing.saveLabel, 15.sp, weight = FontWeight.SemiBold, color = Color.Black) }
                }
            }
            if (lastSteps != null) {
                Layer(mode == TabMode.Steps) { StepsRow(lastSteps) }
            }
        }

        if (circleWidth > 0.5.dp) {
            SearchCircle(
                modifier = Modifier.align(Alignment.TopEnd).width(circleWidth).fillMaxHeight(),
                selecting = selecting,
                searching = isSearching,
                canSearch = canSearch,
                primaryAction = primaryAction,
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                placeholder = placeholder,
                onCircle = {
                    when {
                        selecting -> onCancelSelection()
                        primaryAction != null -> primaryAction.onClick()
                        !isSearching -> onSearchingChange?.invoke(true)
                    }
                },
                onClose = { onSearchingChange?.invoke(false) },
            )
        }
    }
}

/** Uno strato della barra: compare salendo un poco, sparisce scendendo. */
@Composable
private fun BoxScope.Layer(visible: Boolean, slide: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, JustTheme.ease(if (visible) 300 else 200), label = "layer")
    val shift by animateDpAsState(if (visible || !slide) 0.dp else 12.dp, JustTheme.ease(400), label = "shift")
    if (alpha == 0f && !visible) return
    Row(
        Modifier
            .matchParentSize()
            .padding(7.dp)
            .offset(y = shift)
            .graphicsLayer { this.alpha = alpha }
            .then(if (visible) Modifier else Modifier.semantics { invisibleToUser() }),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun <T> RowScope.TabRow(
    tabs: List<JustTab<T>>,
    selected: T,
    searching: Boolean,
    width: Dp,
    onSelect: (T) -> Unit,
    onReselect: ((T) -> Unit)?,
    onBackFromSearch: () -> Unit,
) {
    val current = tabs.indexOfFirst { it.id == selected }.coerceAtLeast(0)
    val share = (width - 3.dp * (tabs.size - 1)) / tabs.size.coerceAtLeast(1)
    tabs.forEachIndexed { index, tab ->
        val active = index == current
        val w by animateDpAsState(if (searching) (if (active) 56.dp else 0.dp) else share, JustTheme.ease(500), label = "tab")
        val color by animateColorAsState(if (active) JustTheme.active else JustTheme.piece, JustTheme.ease(350), label = "tabColor")
        val start = if (active || index == 0) 28.dp else if (index == current + 1) 16.dp else 8.dp
        val end = if (active || index == tabs.lastIndex) 28.dp else if (index == current - 1) 16.dp else 8.dp
        if (w > 0.5.dp) {
            Piece(
                onClick = {
                    when {
                        searching -> onBackFromSearch()
                        active -> onReselect?.invoke(tab.id)
                        else -> onSelect(tab.id)
                    }
                },
                modifier = Modifier
                    .width(w)
                    .fillMaxHeight()
                    .semantics { this.selected = active },
                shape = animatedSides(start, end),
                color = color,
                enabled = tab.enabled,
                label = when {
                    searching && active -> "Torna a ${tab.label}"
                    tab.badge > 0 -> "${tab.label}, ${tab.badge}"
                    else -> tab.label
                },
            ) {
                Box {
                    JustIcon(if (active) tab.activeIcon ?: tab.icon else tab.icon, tint = if (active) Color.White else Color.White.copy(alpha = 0.75f))
                    if (!searching && tab.badge > 0) {
                        BasicText(
                            if (tab.badge > 99) "99+" else tab.badge.toString(),
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 14.dp, y = (-9).dp)
                                .defaultMinSize(18.dp, 18.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color.White)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            style = justText(12.sp, FontWeight.SemiBold, Color.Black).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                        )
                    } else if (!searching && tab.dot) {
                        Box(Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-3).dp).size(8.dp).clip(CircleShape).background(Color.White))
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.ActivityRow(activity: JustTabActivity) {
    val progress by animateFloatAsState((activity.progress ?: 0f).coerceIn(0f, 1f), JustTheme.ease(400), label = "progress")
    val onlyInfo = activity.controls.isEmpty()
    Piece(
        onClick = { activity.onOpen?.invoke() },
        modifier = Modifier.weight(1f).fillMaxHeight(),
        shape = if (onlyInfo) RoundedCornerShape(28.dp) else joinedShape(first = true, last = false),
        enabled = true,
        contentAlignment = Alignment.CenterStart,
    ) {
        if (activity.progress != null) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Color.White.copy(alpha = 0.16f)))
        }
        Row(
            Modifier.padding(horizontal = 18.dp).semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            activity.icon?.let { JustIcon(it) }
            Column {
                Line(activity.label, 15.sp, weight = FontWeight.SemiBold)
                activity.detail?.let {
                    BasicText(it, style = justText(13.sp, color = JustTheme.muted).copy(fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    activity.controls.forEachIndexed { i, item ->
        Piece(
            onClick = item.onClick,
            modifier = Modifier.width(58.dp).fillMaxHeight(),
            shape = joinedShape(first = false, last = i == activity.controls.lastIndex),
            label = item.label,
        ) { item.icon?.let { JustIcon(it, tint = if (item.danger) JustTheme.danger else Color.White) } }
    }
}

@Composable
private fun RowScope.StepsRow(steps: JustTabSteps) {
    val last = steps.current >= steps.count - 1
    Piece(
        onClick = steps.onBack,
        modifier = Modifier.width(58.dp).fillMaxHeight(),
        shape = joinedShape(first = true, last = false),
        enabled = steps.current > 0,
        label = steps.backLabel,
    ) { JustIcon(JustIcons.ChevronLeft) }
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(JustTheme.piece)
            .semantics { contentDescription = "Passo ${steps.current + 1} di ${steps.count}" },
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            repeat(steps.count) { i ->
                val w by animateDpAsState(if (i == steps.current) 22.dp else 7.dp, JustTheme.ease(400), label = "dot")
                val c by animateColorAsState(
                    when {
                        i == steps.current -> Color.White
                        i < steps.current -> Color.White.copy(alpha = 0.6f)
                        else -> Color.White.copy(alpha = 0.28f)
                    },
                    JustTheme.ease(250), label = "dotColor",
                )
                Box(Modifier.size(w, 7.dp).clip(RoundedCornerShape(4.dp)).background(c))
            }
        }
    }
    Piece(
        onClick = if (last) steps.onDone ?: steps.onNext else steps.onNext,
        modifier = Modifier.widthIn(min = 104.dp).fillMaxHeight(),
        shape = joinedShape(first = false, last = true),
        color = Color.White,
        enabled = steps.canNext,
    ) {
        Line(if (last) steps.doneLabel else steps.nextLabel, 15.sp, Modifier.padding(horizontal = 22.dp), FontWeight.SemiBold, Color.Black)
    }
}

@Composable
private fun SearchCircle(
    modifier: Modifier,
    selecting: Boolean,
    searching: Boolean,
    canSearch: Boolean,
    primaryAction: JustAction?,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    placeholder: String,
    onCircle: () -> Unit,
    onClose: () -> Unit,
) {
    val filled = primaryAction != null && !selecting
    val fill by animateColorAsState(if (filled) Color.White else JustTheme.surface, JustTheme.ease(250), label = "circleFill")
    val ink by animateColorAsState(if (filled) Color.Black else Color.White, JustTheme.ease(250), label = "circleInk")
    val turn by animateFloatAsState(if (selecting) 1f else 0f, JustTheme.ease(400), label = "turn")
    val focus = remember { FocusRequester() }

    Row(modifier.justFrame(fill = fill), verticalAlignment = Alignment.CenterVertically) {
        Piece(
            onClick = { if (searching) focus.requestFocus() else onCircle() },
            modifier = Modifier.width(if (searching) 58.dp else 70.dp).fillMaxHeight(),
            shape = CircleShape,
            color = Color.Transparent,
            label = when {
                selecting -> "Annulla selezione"
                primaryAction != null -> primaryAction.label
                else -> "Cerca"
            },
        ) {
            JustIcon(
                primaryAction?.icon ?: JustIcons.Search,
                Modifier.graphicsLayer { alpha = 1f - turn; rotationZ = 90f * turn },
                tint = ink,
            )
            JustIcon(JustIcons.Close, Modifier.graphicsLayer { alpha = turn; rotationZ = -90f * (1f - turn) }, tint = ink)
        }
        if (searching && canSearch) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focus)
                    .semantics { contentDescription = placeholder },
                textStyle = justText(16.sp),
                singleLine = true,
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Line(placeholder, 16.sp, color = Color.White.copy(alpha = 0.6f))
                        field()
                    }
                },
            )
            Piece(
                onClick = { if (query.isEmpty()) onClose() else onQueryChange("") },
                modifier = Modifier.width(56.dp).fillMaxHeight(),
                shape = CircleShape,
                color = Color.Transparent,
                label = if (query.isEmpty()) "Chiudi ricerca" else "Cancella testo",
            ) { JustIcon(JustIcons.Close, size = 18.dp, tint = JustTheme.muted) }
            LaunchedEffect(Unit) { focus.requestFocus() }
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}
