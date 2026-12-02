package it.justapps.justchords.ui

import android.content.Context
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.justapps.justchords.ChordsApp
import it.justapps.justchords.core.Buddy
import it.justapps.justchords.core.ChordPro
import it.justapps.justchords.core.Dsp
import it.justapps.justchords.core.L10n
import it.justapps.justchords.core.Learn
import it.justapps.justchords.core.LiveChords
import it.justapps.justchords.core.Music
import it.justapps.justchords.core.Voicings
import it.justapps.justchords.data.SongLevels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

// Chords Buddy: a little teacher that talks you through practice. Messages
// are cards: words, a chord to play (the microphone checks it), a chord-change
// drill, a quiz, a rhythm, today's plan.

private sealed class Msg {
    data class Say(val text: String, val mine: Boolean = false) : Msg()
    data class Teach(val chord: String, val tips: List<String>) : Msg()
    data class Drill(val a: String, val b: String) : Msg()
    data class Quiz(val questions: List<Buddy.Question>) : Msg()
    data class Rhythm(val pattern: String, val bpm: Int, val tip: String) : Msg()
    data class Plan(val lesson: Pair<String, String>?, val song: Pair<String, String>?, val drill: Pair<String, String>) : Msg()
    data class Choices(val options: List<Pair<String, String>>) : Msg()
    data class Go(val label: String, val route: String) : Msg()
}

/** The conversation lives as long as the app: leaving and coming back keeps it. */
private object BuddyChat {
    val msgs = mutableStateListOf<Msg>()
}

private class BuddyMemory(private val a: ChordsApp) {
    private val p = a.getSharedPreferences("justchords", Context.MODE_PRIVATE)

    /** Chords the buddy heard you play, plus those of finished lessons. */
    fun known(): Set<String> {
        val heard = p.getString("buddy-known", "").orEmpty().split(',').filter { it.isNotBlank() }
        val lessons = a.account.state.value.profile.done.mapNotNull { Learn.lessonById(it)?.second }.flatMap { listOfNotNull(it.chord) + it.chords }
        return (heard + lessons).mapNotNull { Music.parseChord(it)?.let { Music.format(it) } }.toSet()
    }

    fun learnt(chord: String) {
        val k = known() + chord
        p.edit().putString("buddy-known", k.joinToString(",")).apply()
    }

    fun record(key: String) = p.getInt("buddy-$key", 0)
    fun setRecord(key: String, v: Int) = p.edit().putInt("buddy-$key", v).apply()

    /** Marks today as a practice day; returns the days in a row. */
    fun streak(): Int {
        val today = LocalDate.now().toEpochDay()
        val s = Buddy.streak(p.getLong("buddy-day", -10), p.getInt("buddy-streak", 0), today)
        p.edit().putLong("buddy-day", today).putInt("buddy-streak", s).apply()
        return s
    }
}

private val QUICK = listOf(
    L10n("Cosa suono oggi?", "What should I play today?"),
    L10n("Insegnami un accordo", "Teach me a chord"),
    L10n("Non mi viene un accordo", "I can't get a chord"),
    L10n("Cambi veloci", "Faster changes"),
    L10n("Fammi un test", "Quiz me"),
    L10n("Il ritmo", "Rhythm"),
    L10n("Una canzone per me", "A song for me"),
    L10n("Un consiglio", "A tip"),
    L10n("Accorda la chitarra", "Tune my guitar"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuddyScreen() {
    val a = app()
    val st = settings()
    val lang = st.lang
    val nav = LocalNav.current
    val acc by a.account.state.collectAsState()
    val lib by a.library.state.collectAsState()
    val mem = remember { BuddyMemory(a) }
    val msgs = BuddyChat.msgs
    val list = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var talk by remember { mutableIntStateOf(0) }
    fun l(x: L10n) = x.of(lang)
    fun name(c: String) = Music.parseChord(c)?.let { Music.format(it, st.notation) } ?: c
    val level = a.account.effectiveLevel(lib.songs)

    fun say(text: String) { msgs += Msg.Say(text); talk++ }

    fun songFor(known: Set<String>): Pair<String, String>? {
        val chordRe = Regex("\\[([^\\]]+)]")
        return lib.songs.map { s ->
            val cs = chordRe.findAll(s.chordpro).mapNotNull { m -> Music.parseChord(m.groupValues[1])?.let { Music.format(Music.simplify(it)) } }.toSet()
            val fit = if (cs.isEmpty()) 0.0 else cs.count { it in known || Music.parseChord(it)?.let { c -> Music.format(Learn.simplerShape(c, level)) in known } == true }.toDouble() / cs.size
            Triple(s, fit, SongLevels.of(s.chordpro))
        }.filter { it.third <= level + 1 }
            .sortedWith(compareByDescending<Triple<it.justapps.justchords.data.Song, Double, Int>> { it.second }.thenBy { it.first.opened ?: 0L })
            .firstOrNull()?.let { (s, _, _) -> s.id to "${s.title} — ${s.artist}" }
    }

    fun answer(topic: Buddy.Topic, chord: String?) {
        val known = mem.known()
        when (topic) {
            Buddy.Topic.HELLO -> say(l(Buddy.greeting(LocalTime.now().hour, 0, acc.user?.name)))
            Buddy.Topic.TODAY -> {
                val next = Learn.nextLesson(level, acc.profile.done.toSet())
                say(l(L10n("Ecco il piano di oggi, 15 minuti in tutto:", "Here's today's plan, 15 minutes in all:")))
                msgs += Msg.Plan(next?.let { (c, ls) -> ls.id to "${c.title.of(lang)} · ${ls.title.of(lang)}" }, songFor(known), Buddy.drillPair(known))
            }
            Buddy.Topic.CHORD -> {
                val c = chord ?: Buddy.nextChord(known)
                say(
                    if (chord == null) l(L10n("Il prossimo accordo per te è il ${name(c)}. Metti le dita come nel disegno, poi suonalo: ti ascolto io.", "Your next chord is ${name(c)}. Place your fingers like in the diagram, then strum: I'll listen."))
                    else l(L10n("Il ${name(c)}: guarda il disegno (tocca per altre posizioni) e suonalo, ti ascolto.", "${name(c)}: look at the diagram (tap for other shapes) and strum it, I'm listening.")),
                )
                msgs += Msg.Teach(c, Buddy.chordTips(c).map(::l))
            }
            Buddy.Topic.HARD -> {
                if (chord == null) {
                    say(l(L10n("Capita a tutti! Quale?", "Happens to everyone! Which one?")))
                    msgs += Msg.Choices(Buddy.HARD_CHORDS.map { name(it) to l(L10n("Non mi viene il ${name(it)}", "I can't get ${name(it)}")) })
                } else {
                    say(l(L10n("Il ${name(chord)} è un classico scoglio. Ecco come lo sistemiamo:", "${name(chord)} is a classic hurdle. Here's how we fix it:")))
                    msgs += Msg.Teach(chord, Buddy.chordTips(chord).map(::l))
                    Music.parseChord(chord)?.let { Learn.simplerShape(it, 1) }?.let { Music.format(it) }?.takeIf { it != chord }?.let { easy ->
                        say(l(L10n("Intanto puoi usare il ${name(easy)} al suo posto: nelle canzoni suona quasi uguale.", "Meanwhile you can play ${name(easy)} instead: in songs it sounds almost the same.")))
                    }
                }
            }
            Buddy.Topic.SWITCH -> {
                val pair = chord?.let { c -> (known.filter { it != c }.randomOrNull() ?: Buddy.nextChord(known + c)) to c } ?: Buddy.drillPair(known)
                say(l(L10n("Un minuto di cambi tra ${name(pair.first)} e ${name(pair.second)}. Io conto quanti ne fai: prova a battere il record!", "One minute of changes between ${name(pair.first)} and ${name(pair.second)}. I'll count them: try to beat your record!")))
                msgs += Msg.Drill(pair.first, pair.second)
            }
            Buddy.Topic.QUIZ -> {
                say(l(L10n("Cinque domande: che accordo è questo disegno?", "Five questions: which chord is this diagram?")))
                msgs += Msg.Quiz(Buddy.quiz(known))
            }
            Buddy.Topic.RHYTHM -> {
                val (p, bpm) = Buddy.rhythm(level)
                say(l(L10n("Un ritmo adatto a te. Prima solo con la mano destra sulle corde stoppate, poi con un accordo.", "A strum that suits you. First only the right hand on muted strings, then with a chord.")))
                msgs += Msg.Rhythm(p, bpm, l(Buddy.rhythmTip(level)))
            }
            Buddy.Topic.SONG -> {
                val s = songFor(known)
                if (s != null) {
                    say(l(L10n("Con quello che sai puoi già suonare questa:", "With what you know you can already play this one:")))
                    msgs += Msg.Go(s.second, "learnsong/${s.first}")
                } else {
                    say(l(L10n("Non hai ancora canzoni salvate. Cercane una che ami: la studiamo insieme, con il video e gli accordi più facili.", "You have no saved songs yet. Find one you love: we'll learn it together, with the video and easier chords.")))
                    msgs += Msg.Go(l(L10n("Cerca una canzone", "Find a song")), "home")
                }
            }
            Buddy.Topic.TIP -> say("💡 " + l(Buddy.TIPS.random()))
            Buddy.Topic.TUNE -> {
                say(l(L10n("Prima di tutto, chitarra accordata. Apri l'accordatore e suona una corda alla volta.", "First things first: a tuned guitar. Open the tuner and play one string at a time.")))
                msgs += Msg.Go(l(L10n("Apri l'accordatore", "Open the tuner")), "tuner")
            }
        }
        talk++
    }

    fun send(text: String) {
        val v = text.trim()
        if (v.isEmpty()) return
        msgs += Msg.Say(v, mine = true)
        val (topic, chord) = Buddy.intent(v)
        answer(topic, chord)
        input = ""
    }

    LaunchedEffect(Unit) {
        val streak = mem.streak()
        if (msgs.isEmpty()) {
            msgs += Msg.Say(l(Buddy.greeting(LocalTime.now().hour, streak, acc.user?.name)))
            talk++
        }
    }
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.size - 1) }

    Page("Chords Buddy") { pad ->
        Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()).imePadding()) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(msgs) { i, m ->
                    val first = i == 0 || msgs[i - 1].let { it is Msg.Say && it.mine }
                    when (m) {
                        is Msg.Say -> Bubble(m.text, m.mine, showFace = !m.mine && first, talk = if (i == msgs.size - 1) talk else 0)
                        is Msg.Teach -> TeachCard(m, ::name) { c ->
                            mem.learnt(c)
                            say(l(L10n("Bravissimo! Il ${name(c)} suona bene. 🎉 Lo aggiungo ai tuoi accordi.", "Great! ${name(c)} sounds good. 🎉 I'm adding it to your chords.")))
                            msgs += Msg.Choices(
                                listOf(
                                    name(c) + " ⇄" to l(L10n("Cambi veloci con il ${name(c)}", "Faster changes with ${name(c)}")),
                                    l(L10n("Un altro accordo", "Another chord")) to l(QUICK[1]),
                                ),
                            )
                        }
                        is Msg.Drill -> DrillCard(m, ::name, mem) { n, best ->
                            say(
                                when {
                                    n == 0 -> l(L10n("Non ti ho sentito: avvicina il telefono alla chitarra e riprova.", "I didn't hear you: bring the phone closer to the guitar and try again."))
                                    n > best -> l(L10n("$n cambi in un minuto: nuovo record! 🏆 Domani proviamo a fare ${n + 3}.", "$n changes in a minute: new record! 🏆 Tomorrow let's try ${n + 3}."))
                                    else -> l(L10n("$n cambi. Il record è $best: le dita vanno più veloci se le muovi tutte insieme.", "$n changes. Your record is $best: fingers go faster if they move together."))
                                },
                            )
                        }
                        is Msg.Quiz -> QuizCard(m, ::name) { score ->
                            say(
                                when (score) {
                                    5 -> l(L10n("5 su 5! Li conosci a memoria. 🌟", "5 out of 5! You know them by heart. 🌟"))
                                    in 3..4 -> l(L10n("$score su 5, bene! Ripassiamo quelli sbagliati suonandoli.", "$score out of 5, good! Let's review the wrong ones by playing them."))
                                    else -> l(L10n("$score su 5. Nessun problema: il test serve per capire cosa ripassare.", "$score out of 5. No problem: the quiz shows what to review."))
                                },
                            )
                        }
                        is Msg.Rhythm -> RhythmCard(m) { nav.navigate("metronome") }
                        is Msg.Plan -> PlanCard(m, ::name, lang, onLesson = { nav.navigate("lesson/${enc(it)}") }, onSong = { nav.navigate("learnsong/$it") }, onDrill = { answer(Buddy.Topic.SWITCH, null) })
                        is Msg.Choices -> FlowRow(Modifier.padding(start = 52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            m.options.forEach { (label, text) -> JustAssist({ send(text) }, { Text(label) }) }
                        }
                        is Msg.Go -> Row(Modifier.padding(start = 52.dp)) {
                            Button({ nav.navigate(m.route) }, colors = ButtonDefaults.buttonColors()) { Text(m.label) }
                        }
                    }
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(QUICK) { q -> JustAssist({ send(l(q)) }, { Text(l(q)) }) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    input, { input = it }, Modifier.weight(1f),
                    placeholder = { Text(l(L10n("Scrivi a Buddy… (es. \"non mi viene il Fa\")", "Message Buddy… (e.g. \"I can't play F\")"))) },
                    singleLine = true, shape = RoundedCornerShape(24.dp),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { send(input) }),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                )
                IconButton({ send(input) }, enabled = input.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, null, tint = JustOrange) }
            }
        }
    }
}

// ------------------------------------------------------------------ the buddy

/**
 * Buddy: a guitar pick drawn in pixels, each pixel a rounded square like the just symbols.
 * It blinks, looks around, and bounces with its mouth open when it talks.
 */
private val BUDDY = listOf(
    ".XXXXXXX.",
    "XXXXXXXXX",
    "XXXXXXXXX",
    "XXXXXXXXX",
    "XXXXXXXXX",
    "XXXXXXXXX",
    ".XXXXXXX.",
    "..XXXXX..",
    "...XXX...",
    "....X....",
)

@Composable
fun BuddyFace(size: Dp, talk: Int = 0, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "buddy")
    val blink by inf.animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes { durationMillis = 4200; 0f at 3880; 1f at 3900; 1f at 4060; 0f at 4080 }, RepeatMode.Restart), label = "blink",
    )
    val bob by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "bob")
    var hop by remember { mutableStateOf(0f) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(talk) {
        if (talk > 0) for (k in 0..12) {
            hop = kotlin.math.abs(kotlin.math.sin(k / 12f * Math.PI.toFloat() * 2))
            open = k % 4 < 2
            delay(40)
        }
        hop = 0f
        open = false
    }
    Canvas(modifier.size(size)) {
        val cols = BUDDY[0].length
        val rows = BUDDY.size + 1 // room to bounce
        val cell = minOf(this.size.width / cols, this.size.height / rows)
        val ox = (this.size.width - cell * cols) / 2
        val dy = cell * (1f - 0.4f * bob - 0.9f * hop)
        val gap = cell * 0.12f
        val r = CornerRadius(cell * 0.38f)
        val ink = Color(0xFF141414)
        fun px(x: Float, y: Float, c: Color, wide: Float = 1f, tall: Float = 1f) = drawRoundRect(
            c, Offset(ox + x * cell + gap / 2, dy + y * cell + gap / 2), Size(cell * wide - gap, cell * tall - gap), r,
        )
        // Body: one solid stepped shape; only the outer corners of each step are rounded.
        fun on(x: Int, y: Int) = BUDDY.getOrNull(y)?.getOrNull(x) == 'X'
        val body = Path()
        val k = cell * 0.42f
        BUDDY.forEachIndexed { y, line ->
            line.forEachIndexed { x, ch ->
                if (ch != 'X') return@forEachIndexed
                fun c(dx: Int, dy2: Int) = if (!on(x + dx, y) && !on(x, y + dy2)) CornerRadius(k) else CornerRadius.Zero
                body.addRoundRect(
                    RoundRect(
                        Rect(Offset(ox + x * cell - 0.5f, dy + y * cell - 0.5f), Size(cell + 1f, cell + 1f)),
                        topLeft = c(-1, -1), topRight = c(1, -1), bottomRight = c(1, 1), bottomLeft = c(-1, 1),
                    ),
                )
            }
        }
        drawPath(body, Brush.verticalGradient(listOf(Color(0xFFFF7A3D), JustOrange, Color(0xFFE8480F)), startY = dy, endY = dy + cell * BUDDY.size))
        px(1f, 1f, Color.White.copy(alpha = 0.35f)) // shine
        // Eyes: two tall ink pieces with a cream glint; a short line when blinking.
        for (ex in listOf(2f, 6f)) {
            if (blink > 0.5f) px(ex, 3.2f, ink, tall = 0.6f)
            else {
                px(ex, 2f, ink, tall = 2f)
                drawCircle(Color(0xFFF2EFE6), cell * 0.14f, Offset(ox + (ex + 0.62f) * cell, dy + 2.4f * cell))
            }
        }
        // Cheeks.
        px(1f, 4f, Color(0xFFFFA27A))
        px(7f, 4f, Color(0xFFFFA27A))
        // Mouth: a small smile, open while talking.
        if (open) {
            px(3f, 4f, ink, wide = 3f, tall = 1.6f)
        } else {
            px(3f, 4f, ink, tall = 0.7f)
            px(5f, 4f, ink, tall = 0.7f)
            px(3.5f, 4.45f, ink, wide = 2f, tall = 0.7f)
        }
    }
}

/** The Buddy entry on the home page. */
@Composable
fun BuddyCard(modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    val lang = settings().lang
    JustCard(modifier.fillMaxWidth(), onClick = { nav.navigate("buddy") }, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BuddyFace(56.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Chords Buddy", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(if (lang == "it") "Il tuo maestro tascabile: ti ascolta e ti insegna a suonare" else "Your pocket teacher: listens and teaches you to play", color = just.muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Bubble(text: String, mine: Boolean, showFace: Boolean, talk: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top) {
        if (!mine) {
            Box(Modifier.size(42.dp)) { if (showFace) BuddyFace(42.dp, talk) }
            Spacer(Modifier.width(10.dp))
        }
        Box(
            Modifier.widthIn(max = 300.dp)
                .clip(RoundedCornerShape(topStart = if (mine) 18.dp else 4.dp, topEnd = if (mine) 4.dp else 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                .background(if (mine) Color.White else MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) { Text(text, color = if (mine) Color.Black else MaterialTheme.colorScheme.onSurface, fontSize = 15.sp) }
    }
}

@Composable
private fun Indented(content: @Composable () -> Unit) = Box(Modifier.padding(start = 52.dp)) { content() }

@Composable
private fun TeachCard(m: Msg.Teach, name: (String) -> String, onHeard: (String) -> Unit) {
    var heard by remember(m) { mutableStateOf(false) }
    Indented {
        Column {
            ChordCheck(m.chord, done = heard, skip = false) { if (!heard) { heard = true; onHeard(m.chord) } }
            Spacer(Modifier.height(8.dp))
            m.tips.forEach { tip ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("•", color = JustOrange, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(tip, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun DrillCard(m: Msg.Drill, name: (String) -> String, mem: BuddyMemory, onEnd: (Int, Int) -> Unit) {
    val lang = settings().lang
    var err by remember { mutableStateOf("") }
    val (mic, start) = rememberMic { err = if (lang == "it") "Serve il microfono per contare i cambi." else "The microphone is needed to count changes." }
    var count by remember(m) { mutableIntStateOf(0) }
    var left by remember(m) { mutableIntStateOf(60) }
    var target by remember(m) { mutableStateOf(m.a) }
    var finished by remember(m) { mutableStateOf(false) }
    var heard by remember { mutableStateOf<String?>(null) }
    val key = "drill-${m.a}-${m.b}"
    val best = remember(m) { mem.record(key) }
    if (mic != null && !finished) {
        KeepOn()
        DisposableEffect(mic) { onDispose { mic.stop() } }
        LaunchedEffect(mic) {
            val started = System.currentTimeMillis()
            val dsp = Dsp()
            val live = LiveChords()
            val n = if (mic.sampleRate > 30000) 8192 else 4096
            var streak = 0
            withContext(Dispatchers.Default) {
                while (isActive) {
                    val (chroma, rms) = dsp.chroma(mic.read(n), mic.sampleRate.toFloat())
                    val got = live.push(chroma, rms).chord?.name
                    streak = if (chordMatches(target, got)) streak + 1 else 0
                    val elapsed = ((System.currentTimeMillis() - started) / 1000).toInt()
                    withContext(Dispatchers.Main) {
                        heard = got
                        left = (60 - elapsed).coerceAtLeast(0)
                        if (streak >= 3) { count++; target = if (target == m.a) m.b else m.a; streak = 0 }
                        if (left == 0 && !finished) {
                            finished = true
                            mic.stop()
                            if (count > best) mem.setRecord(key, count)
                            onEnd(count, best)
                        }
                    }
                    if (finished) break
                    delay(80)
                }
            }
        }
    }
    Indented {
        JustCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(m.a, m.b).forEach { c ->
                    Box(Modifier.weight(1f).padding(4.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ChordCard(c, name(c))
                            if (mic != null && !finished && target == c) Text("▲", color = JustOrange, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            when {
                finished -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = JustOrange)
                    Spacer(Modifier.width(8.dp))
                    Text(if (lang == "it") "$count cambi" else "$count changes", style = MaterialTheme.typography.titleLarge)
                }
                mic == null -> {
                    if (best > 0) Muted(if (lang == "it") "Record: $best cambi al minuto" else "Record: $best changes a minute", small = true)
                    Spacer(Modifier.height(6.dp))
                    Button(start, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors()) {
                        Icon(Icons.Rounded.Timer, null); Spacer(Modifier.width(8.dp)); Text(if (lang == "it") "Via! (60 secondi)" else "Go! (60 seconds)")
                    }
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$count", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = JustOrange, fontFamily = PlexMono)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text((if (lang == "it") "Ora: " else "Now: ") + name(target), fontWeight = FontWeight.SemiBold)
                            Muted((if (lang == "it") "Sento: " else "I hear: ") + (heard?.let { name(it) } ?: "…"), small = true)
                        }
                        Text("${left}s", fontFamily = PlexMono, fontSize = 20.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator({ left / 60f }, Modifier.fillMaxWidth(), color = JustOrange)
                }
            }
            if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun QuizCard(m: Msg.Quiz, name: (String) -> String, onEnd: (Int) -> Unit) {
    val st = settings()
    val lang = st.lang
    var i by remember(m) { mutableIntStateOf(0) }
    var score by remember(m) { mutableIntStateOf(0) }
    var picked by remember(m) { mutableStateOf<String?>(null) }
    val q = m.questions.getOrNull(i)
    LaunchedEffect(picked) {
        if (picked != null) {
            delay(1100)
            picked = null
            i++
            if (i == m.questions.size) onEnd(score)
        }
    }
    Indented {
        JustCard(Modifier.fillMaxWidth()) {
            if (q == null) {
                Text(if (lang == "it") "Risultato: $score / ${m.questions.size}" else "Score: $score / ${m.questions.size}", style = MaterialTheme.typography.titleLarge)
                return@JustCard
            }
            Muted("${i + 1} / ${m.questions.size}", small = true)
            val tuning = Voicings.tuning(if (st.instrument == "ukulele") "ukulele" else st.tuning)
            val v = remember(q) { Music.parseChord(q.chord)?.let { Voicings.voicings(it, tuning, 1).firstOrNull() } }
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                if (v != null) FretDiagram(v, tuning.strings.size, st.lefty, 2f) else Text(name(q.chord))
            }
            q.options.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { o ->
                        val right = o == q.chord
                        val colors = when {
                            picked == null -> ButtonDefaults.outlinedButtonColors()
                            right -> ButtonDefaults.outlinedButtonColors(containerColor = JustOrange.copy(alpha = 0.18f))
                            o == picked -> ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.15f))
                            else -> ButtonDefaults.outlinedButtonColors()
                        }
                        OutlinedButton({ if (picked == null) { picked = o; if (right) score++ } }, Modifier.weight(1f), colors = colors) {
                            Text(name(o), fontFamily = PlexMono, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RhythmCard(m: Msg.Rhythm, onMetronome: () -> Unit) {
    val lang = settings().lang
    val beats = m.pattern.split(' ').filter { it.isNotEmpty() }
    // The arrows light up in time, as a strum hand would move (eighth notes).
    val inf = rememberInfiniteTransition(label = "strum")
    val pos by inf.animateFloat(0f, beats.size.toFloat(), infiniteRepeatable(tween((60_000 / m.bpm) * beats.size / 2, easing = androidx.compose.animation.core.LinearEasing)), label = "pos")
    Indented {
        JustCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                beats.forEachIndexed { k, b ->
                    val on = pos.toInt() == k
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            when (b) { "D" -> "↓"; "U" -> "↑"; "X" -> "✕"; else -> "·" },
                            fontSize = 30.sp, fontWeight = FontWeight.Bold,
                            color = if (on) JustOrange else if (b == "-") just.muted else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(if (k % 2 == 0) "${k / 2 + 1}" else "e", fontSize = 11.sp, color = just.muted, fontFamily = PlexMono)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(m.tip, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(onMetronome) { Text(if (lang == "it") "Metronomo a ${m.bpm}" else "Metronome at ${m.bpm}") }
        }
    }
}

@Composable
private fun PlanCard(m: Msg.Plan, name: (String) -> String, lang: String, onLesson: (String) -> Unit, onSong: (String) -> Unit, onDrill: () -> Unit) {
    @Composable
    fun Step(n: Int, title: String, sub: String, action: String, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(14.dp)).background(JustOrange), contentAlignment = Alignment.Center) {
                Text("$n", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Muted(sub, small = true)
            }
            TextButton(onClick) { Text(action) }
        }
    }
    val it_ = lang == "it"
    Indented {
        JustCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            var n = 1
            Step(n++, if (it_) "Riscaldamento · 3 min" else "Warm-up · 3 min", "${name(m.drill.first)} ⇄ ${name(m.drill.second)}", if (it_) "Via" else "Go", onDrill)
            m.lesson?.let { (id, title) -> Step(n++, if (it_) "Lezione · 5 min" else "Lesson · 5 min", title, if (it_) "Apri" else "Open") { onLesson(id) } }
            m.song?.let { (id, title) -> Step(n++, if (it_) "Canzone · 7 min" else "Song · 7 min", title, if (it_) "Suona" else "Play") { onSong(id) } }
        }
    }
}
