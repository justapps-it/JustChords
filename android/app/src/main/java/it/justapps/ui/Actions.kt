// Copiato da justapps-it/justUi (android/justui), commit e35f7ab. Licenza AGPL-3.0.
package it.justapps.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

// ── Tasto che si apre ──

/** Il tasto tondo in basso a destra: un tocco apre le sue azioni, unite in colonna. */
@Composable
fun JustFab(actions: List<JustAction>, modifier: Modifier = Modifier, label: String = "Aggiungi") {
    var open by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 45f else 0f, JustTheme.ease(), label = "turn")
    val corner by animateDpAsState(if (open) 34.dp else 24.dp, JustTheme.ease(), label = "corner")
    BackHandler(enabled = open) { open = false }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedVisibility(
            visible = open,
            enter = scaleIn(JustTheme.ease(), 0.6f, TransformOrigin(1f, 1f)) + fadeIn(JustTheme.ease(250)),
            exit = scaleOut(JustTheme.ease(300), 0.6f, TransformOrigin(1f, 1f)) + fadeOut(JustTheme.ease(200)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                actions.forEachIndexed { i, item ->
                    val tint = if (item.danger) JustTheme.danger else Color.White
                    Piece(
                        onClick = { open = false; item.onClick() },
                        modifier = Modifier.size(180.dp, 56.dp),
                        shape = joinedShape(first = i == 0, last = i == actions.lastIndex, vertical = true),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            item.icon?.let { JustIcon(it, tint = tint) }
                            Line(item.label, 16.sp, color = tint)
                        }
                    }
                }
            }
        }
        Piece(
            onClick = { open = !open },
            modifier = Modifier.size(68.dp),
            shape = RoundedCornerShape(corner),
            color = Color.White,
            label = label,
        ) { JustIcon(JustIcons.Add, Modifier.graphicsLayer { rotationZ = turn }, size = 26.dp, tint = Color.Black) }
    }
}

// ── Barra dei messaggi ──

/**
 * Campo, allegati e registrazione nella stessa barra: il tasto tondo cambia fra microfono, invio e stop.
 *
 * @param attachments le voci che il + apre sopra al campo
 * @param level volume da 0 a 1 mentre si registra; senza, l'onda si muove da sola
 * @param onRecordEnd con questa compare il microfono. La registrazione la fa l'app
 */
@Composable
fun JustMessageBar(
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Messaggio",
    attachments: List<JustAction> = emptyList(),
    level: Float? = null,
    onRecordStart: (() -> Unit)? = null,
    onRecordEnd: ((seconds: Int, cancelled: Boolean) -> Unit)? = null,
) {
    var text by remember { mutableStateOf("") }
    var attaching by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf<Long?>(null) }
    val focus = remember { FocusRequester() }
    val message = text.trim()
    val showSend = message.isNotEmpty() || onRecordEnd == null
    val recording = started != null
    BackHandler(enabled = attaching) { attaching = false }

    fun seconds(): Int = ((System.currentTimeMillis() - (started ?: 0L)) / 1000).toInt().coerceAtLeast(1)
    fun send() {
        if (message.isEmpty()) return
        onSend(message)
        text = ""
        attaching = false
        focus.requestFocus()
    }

    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        Column(
            Modifier
                .weight(1f)
                .justFrame(32.dp)
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            AnimatedVisibility(
                visible = attaching,
                enter = expandVertically(JustTheme.ease()) + fadeIn(JustTheme.ease(250)),
                exit = shrinkVertically(JustTheme.ease(300)) + fadeOut(JustTheme.ease(150)),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    attachments.forEachIndexed { i, item ->
                        val first = i == 0
                        val last = i == attachments.lastIndex
                        Piece(
                            onClick = { attaching = false; item.onClick() },
                            modifier = Modifier.weight(1f).heightIn(min = 84.dp),
                            shape = RoundedCornerShape(
                                topStart = if (first) 26.dp else 8.dp, bottomStart = if (first) 16.dp else 8.dp,
                                bottomEnd = if (last) 16.dp else 8.dp, topEnd = if (last) 26.dp else 8.dp,
                            ),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                item.icon?.let { JustIcon(it, size = 20.dp) }
                                Line(item.label, 13.sp)
                            }
                        }
                    }
                }
            }
            AnimatedContent(
                targetState = recording,
                transitionSpec = { fadeIn(JustTheme.ease(250)) togetherWith fadeOut(JustTheme.ease(150)) },
                label = "line",
            ) { isRecording ->
                if (isRecording) {
                    Row(
                        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(JustTheme.recording))
                        RecordingTimer(started ?: System.currentTimeMillis())
                        RecordingBars(level, Modifier.weight(1f))
                        Piece(
                            onClick = {
                                val s = seconds()
                                started = null
                                onRecordEnd?.invoke(s, true)
                            },
                            modifier = Modifier.size(32.dp, 52.dp),
                            color = Color.Transparent,
                            label = "Annulla registrazione",
                        ) { JustIcon(JustIcons.Close, size = 20.dp) }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (attachments.isNotEmpty()) {
                            val turn by animateFloatAsState(if (attaching) 45f else 0f, JustTheme.ease(), label = "plus")
                            Piece(
                                onClick = { attaching = !attaching },
                                modifier = Modifier.size(52.dp),
                                shape = CircleShape,
                                label = "Allega",
                            ) { JustIcon(JustIcons.Add, Modifier.graphicsLayer { rotationZ = turn }) }
                        }
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = if (attachments.isEmpty()) 16.dp else 0.dp, end = 8.dp)
                                .focusRequester(focus)
                                .semantics { contentDescription = placeholder },
                            textStyle = justText(16.sp),
                            maxLines = 5,
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send() }),
                            decorationBox = { field ->
                                Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) {
                                    if (text.isEmpty()) Line(placeholder, 16.sp, color = Color.White.copy(alpha = 0.6f))
                                    field()
                                }
                            },
                        )
                    }
                }
            }
        }

        val fill by animateColorAsState(if (recording) JustTheme.recording else Color.White, JustTheme.ease(400), label = "mainFill")
        val corner by animateDpAsState(if (recording) 24.dp else 32.dp, JustTheme.ease(400), label = "mainCorner")
        Piece(
            onClick = {
                when {
                    recording -> { val s = seconds(); started = null; onRecordEnd?.invoke(s, false) }
                    showSend -> send()
                    else -> { attaching = false; started = System.currentTimeMillis(); onRecordStart?.invoke() }
                }
            },
            modifier = Modifier.size(64.dp),
            shape = RoundedCornerShape(corner),
            color = fill,
            label = when { recording -> "Ferma e invia"; showSend -> "Invia"; else -> "Registra" },
        ) {
            AnimatedContent(
                targetState = when { recording -> JustIcons.Stop; showSend -> JustIcons.ArrowUp; else -> JustIcons.Mic },
                transitionSpec = { (scaleIn(JustTheme.ease(300), 0.5f) + fadeIn()) togetherWith (scaleOut(JustTheme.ease(200), 0.5f) + fadeOut()) },
                label = "mainIcon",
            ) { JustIcon(it, tint = Color.Black) }
        }
    }
}

@Composable
private fun RecordingTimer(started: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(started) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    val total = ((now - started) / 1000).coerceAtLeast(0)
    BasicText(
        "%d:%02d".format(total / 60, total % 60),
        Modifier.width(48.dp),
        style = justText(16.sp).copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
private fun RecordingBars(level: Float?, modifier: Modifier = Modifier) {
    val bars = remember { mutableStateListOf<Float>().apply { repeat(40) { add(6f) } } }
    val currentLevel by androidx.compose.runtime.rememberUpdatedState(level)
    LaunchedEffect(Unit) {
        while (true) {
            delay(125)
            bars.removeAt(0)
            bars.add(4f + (currentLevel ?: Random.nextFloat()).coerceIn(0f, 1f) * 24f)
        }
    }
    val density = LocalDensity.current
    Canvas(modifier.height(30.dp).clearAndSetSemantics { }) {
        val w = with(density) { 3.dp.toPx() }
        val gap = with(density) { 3.dp.toPx() }
        var x = size.width - w
        for (i in bars.indices.reversed()) {
            if (x < 0) break
            val h = with(density) { bars[i].dp.toPx() }
            drawRoundRect(Color.White, Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
            x -= w + gap
        }
    }
}

// ── Avviso con annulla ──

/** Un avviso: il testo e, se vuoi, cosa fare quando si tocca Annulla. */
class JustToastData(val text: String, val undo: (() -> Unit)? = null)

/** Avviso con il tasto Annulla e il tempo che resta, sopra la tab bar. */
@Composable
fun JustUndoToast(
    data: JustToastData?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    durationMillis: Int = 5000,
    undoLabel: String = "Annulla",
) {
    AnimatedContent(
        targetState = data,
        modifier = modifier.fillMaxWidth(),
        transitionSpec = {
            (slideInVertically(JustTheme.ease(500)) { it } + fadeIn(JustTheme.ease(300))) togetherWith
                (slideOutVertically(JustTheme.ease(400)) { it } + fadeOut(JustTheme.ease(200)))
        },
        label = "toast",
    ) { toast ->
        if (toast == null) {
            Box(Modifier.fillMaxWidth())
        } else {
            val spent = remember(toast) { Animatable(1f) }
            LaunchedEffect(toast) {
                spent.animateTo(0f, tween(durationMillis, easing = LinearEasing))
                onDismiss()
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .justFrame(30.dp, JustTheme.toast)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Row(
                    Modifier.fillMaxWidth().fillMaxHeight().padding(start = 22.dp, end = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Line(toast.text, 15.sp, Modifier.weight(1f))
                    toast.undo?.let { undo ->
                        Piece(
                            onClick = { undo(); onDismiss() },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            color = JustTheme.active,
                        ) { Line(undoLabel, 15.sp, Modifier.padding(horizontal = 20.dp), FontWeight.SemiBold) }
                    }
                }
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(spent.value)
                        .height(3.dp)
                        .background(Color.White),
                )
            }
        }
    }
}

// ── Conferma a scorrimento ──

/** Per le cose che non si annullano: si trascina fino in fondo. */
@Composable
fun JustSlideConfirm(label: String, doneLabel: String, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val knob = 72.dp
    var confirmed by remember { mutableStateOf(false) }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(72.dp)
            .justFrame(36.dp),
    ) {
        val room = with(density) { (maxWidth - 10.dp - knob).toPx().coerceAtLeast(0f) }
        val grow = remember { Animatable(0f) }

        fun finish() {
            if (confirmed) return
            confirmed = true
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            scope.launch { grow.animateTo(room - drag.value, JustTheme.ease(500)) }
            scope.launch { delay(700); onConfirm() }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = if (confirmed) doneLabel else label
                    onClick(label) { finish(); true }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(
                label,
                Modifier
                    .fillMaxWidth()
                    .padding(start = 66.dp)
                    .graphicsLayer { alpha = if (confirmed) 0f else (1f - drag.value / with(density) { 160.dp.toPx() }).coerceIn(0f, 1f) }
                    .clearAndSetSemantics { },
                style = justText(16.sp, color = JustTheme.muted).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                maxLines = 1,
            )
            Box(
                Modifier
                    .padding(horizontal = 5.dp)
                    .width(knob + with(density) { (drag.value + grow.value).toDp() })
                    .height(62.dp)
                    .clip(RoundedCornerShape(31.dp))
                    .background(JustTheme.danger)
                    .draggable(
                        state = rememberDraggableState { delta ->
                            if (!confirmed) scope.launch { drag.snapTo((drag.value + delta).coerceIn(0f, room)) }
                        },
                        orientation = Orientation.Horizontal,
                        enabled = !confirmed,
                        onDragStopped = {
                            if (with(density) { knob.toPx() } + drag.value > (room + with(density) { knob.toPx() }) * 0.85f) finish()
                            else drag.animateTo(0f, JustTheme.ease(500))
                        },
                    )
                    .clearAndSetSemantics { },
                contentAlignment = Alignment.Center,
            ) {
                if (confirmed) {
                    Line(doneLabel, 16.sp, weight = FontWeight.SemiBold, color = JustTheme.onDanger)
                } else {
                    JustIcon(JustIcons.ChevronRight, tint = JustTheme.onDanger)
                }
            }
        }
    }
}
