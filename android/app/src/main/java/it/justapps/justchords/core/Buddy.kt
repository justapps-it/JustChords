package it.justapps.justchords.core

import kotlin.random.Random

// Chords Buddy: a practice friend that teaches step by step. All on the phone,
// no AI service: it knows the chord path, what you have done (lessons, chords
// it heard you play, your songs) and picks the next small step.

object Buddy {
    enum class Topic { TODAY, CHORD, HARD, SWITCH, QUIZ, TIP, RHYTHM, TUNE, SONG, HELLO }

    /** The order chords are usually learnt in. */
    val PATH = listOf("Em", "Am", "E", "A", "D", "G", "C", "Dm", "E7", "A7", "D7", "G7", "C7", "B7", "Fmaj7", "F", "Bm", "F#m", "Cmaj7", "Gm", "Cm", "Bb", "Asus4", "Dsus2")

    /** Good first pairs for chord changes (common in songs, shapes close together). */
    private val PAIRS = listOf("Em" to "G", "Am" to "C", "D" to "A", "G" to "C", "Em" to "Am", "A" to "E", "D" to "G", "C" to "Fmaj7", "Am" to "F", "G" to "D", "E" to "Am", "Bm" to "G", "F" to "C")

    fun nextChord(known: Set<String>): String = PATH.firstOrNull { it !in known } ?: PATH.random()

    fun drillPair(known: Set<String>, rnd: Random = Random.Default): Pair<String, String> {
        val ok = PAIRS.filter { it.first in known && it.second in known }
        if (ok.isNotEmpty()) return ok[rnd.nextInt(ok.size)]
        val learnt = PATH.filter { it in known }
        return when {
            learnt.size >= 2 -> learnt[learnt.size - 2] to learnt.last()
            learnt.size == 1 -> learnt[0] to nextChord(known)
            else -> "Em" to "Am"
        }
    }

    /** How to get a chord to sound: what people usually get wrong. */
    fun chordTips(chord: String): List<L10n> {
        val c = Music.parseChord(chord)
        val name = c?.let { Music.format(Music.simplify(it)) } ?: chord
        val specific = HARD[name] ?: HARD[chord]
        return specific ?: listOf(
            L10n("Premi con la punta delle dita, appena dietro il tasto metallico: meno forza, suono più pulito.", "Press with your fingertips, just behind the metal fret: less force, cleaner sound."),
            L10n("Suona una corda alla volta: se una è muta, sposta un po' il dito che la tocca.", "Play one string at a time: if one is muted, move the finger touching it a little."),
            L10n("Togli e rimetti la mano 5 volte: la forma deve arrivare da sola.", "Lift your hand and put it back 5 times: the shape should come by itself."),
        )
    }

    private val HARD = mapOf(
        "F" to listOf(
            L10n("Il Fa è il primo barré: nessuno lo prende al primo colpo. Inizia dal Fa piccolo (Fmaj7): solo 4 corde, niente barré.", "F is the first barre chord: nobody gets it right away. Start with the small F (Fmaj7): 4 strings, no barre."),
            L10n("Per il barré il dito indice sta un po' girato sul lato (quello verso il pollice): è più duro e preme meglio.", "For the barre, roll your index finger a bit onto its side (towards the thumb): it is harder and presses better."),
            L10n("Il pollice dietro il manico, a metà, non sopra: tira col braccio indietro invece di stringere.", "Thumb behind the neck, in the middle, not over the top: pull back with your arm rather than squeezing."),
            L10n("Metti la chitarra con il capo al 1° tasto e suona Mi: è lo stesso Fa, senza barré.", "Capo on the 1st fret and play E: it is the same F, no barre."),
        ),
        "Bm" to listOf(
            L10n("Il Si minore: prova prima Bm7 (x2423x senza barré pieno), poi aggiungi il barré.", "B minor: try Bm7 first (x2423x, no full barre), then add the barre."),
            L10n("Basta che l'indice prema le corde 1 e 5: le altre le coprono le altre dita.", "Your index only has to press strings 1 and 5: the other fingers cover the rest."),
            L10n("Capo al 2° tasto e suona La minore: è un Si minore.", "Capo on the 2nd fret and play A minor: it is a B minor."),
        ),
        "B7" to listOf(
            L10n("Il Si7 ha 4 dita: mettile tutte insieme, non una alla volta.", "B7 uses 4 fingers: put them down together, not one by one."),
            L10n("Non suonare la 6ª corda (il Mi basso).", "Don't play the 6th string (low E)."),
        ),
        "C" to listOf(
            L10n("Nel Do l'anulare va sulla 5ª corda e non deve toccare la 4ª: tieni il dito ben arcuato.", "In C the ring finger is on the 5th string and must not touch the 4th: keep it well arched."),
            L10n("Il Mi basso (6ª corda) non si suona: parti dalla 5ª.", "Don't play the low E (6th string): start from the 5th."),
        ),
        "G" to listOf(
            L10n("Sol facile: anche solo 3 dita (320003). Più avanti prova la versione con 4 dita (320033), che porta al Do.", "Easy G: just 3 fingers (320003). Later try the 4-finger version (320033), which leads to C."),
        ),
        "D" to listOf(
            L10n("Re: suona solo le 4 corde sottili. Le tre dita fanno un triangolino.", "D: play only the 4 thin strings. The three fingers make a little triangle."),
            L10n("Se la 1ª corda è muta, alza il polso: il dito medio la sta toccando.", "If the 1st string is muted, lift your wrist: the middle finger is touching it."),
        ),
        "Dm" to listOf(
            L10n("Re minore: come il Re ma il dito sulla 1ª corda torna al 1° tasto. Solo 4 corde.", "D minor: like D, but the finger on the 1st string goes back to the 1st fret. Only 4 strings."),
        ),
        "E" to listOf(
            L10n("Mi: è il Mi minore con un dito in più (indice al 1° tasto della 3ª corda). Suona tutte e 6 le corde.", "E: it is E minor plus one finger (index on the 1st fret, 3rd string). Strum all 6 strings."),
        ),
        "A" to listOf(
            L10n("La: tre dita sullo stesso tasto (il 2°). Se non ci stanno, metti l'indice un po' più indietro.", "A: three fingers on the same fret (2nd). If they don't fit, put the index a little further back."),
        ),
        "Em" to listOf(
            L10n("Mi minore: il più facile. Due dita al 2° tasto, tutte le corde libere. Perfetto per scaldarsi.", "E minor: the easiest. Two fingers on the 2nd fret, all strings ring. Perfect to warm up."),
        ),
        "Am" to listOf(
            L10n("La minore: è la forma del Mi spostata di una corda verso il basso. La 6ª corda non si suona.", "A minor: the E shape moved one string down. Don't play the 6th string."),
        ),
    )

    val HARD_CHORDS = listOf("F", "Bm", "B7", "C", "G", "D")

    val TIPS = listOf(
        L10n("Meglio 10 minuti ogni giorno che un'ora la domenica: le dita imparano dormendo.", "Better 10 minutes a day than an hour on Sunday: fingers learn while you sleep."),
        L10n("Ti fanno male i polpastrelli? È normale per 2-3 settimane: poi si fanno i calli.", "Sore fingertips? Normal for 2-3 weeks: then calluses come."),
        L10n("Cambi lenti? Muovi solo le dita che devono muoversi: spesso un dito resta fermo tra due accordi.", "Slow changes? Move only the fingers that have to: often one finger stays put between two chords."),
        L10n("La mano destra non si ferma mai: anche se l'accordo arriva in ritardo, il ritmo continua.", "The strumming hand never stops: even if the chord is late, the rhythm goes on."),
        L10n("Usa il metronomo piano, anche a 60: la velocità viene da sola.", "Use the metronome slowly, even at 60: speed comes by itself."),
        L10n("Accorda prima di ogni sessione: una chitarra scordata fa sembrare sbagliati anche gli accordi giusti.", "Tune before every session: an out-of-tune guitar makes right chords sound wrong."),
        L10n("Guarda dove andranno le dita, non dove sono: gli occhi anticipano la mano.", "Look where your fingers are going, not where they are: eyes lead the hand."),
        L10n("Una canzone che ami vale più di dieci esercizi: scegline una con 3-4 accordi e falla tua.", "A song you love beats ten exercises: pick one with 3-4 chords and make it yours."),
        L10n("Polso rilassato, spalle giù: se senti tensione, fermati e scuoti le mani.", "Relaxed wrist, shoulders down: if you feel tension, stop and shake your hands."),
        L10n("Il capotasto è tuo amico: sposta la canzone in una tonalità con accordi facili.", "The capo is your friend: move the song to a key with easy chords."),
    )

    /** Strumming pattern (D down, U up, - pause) and tempo for a level. */
    fun rhythm(level: Int): Pair<String, Int> = when (level) {
        1 -> "D - D - D - D -" to 70
        2 -> "D - D U - U D U" to 80
        3 -> "D - D U - U D U" to 96
        else -> "D - D U X U D U" to 100
    }

    fun rhythmTip(level: Int) = when (level) {
        1 -> L10n("Quattro colpi in giù, uno per battito. Conta \"1, 2, 3, 4\" ad alta voce.", "Four down strums, one per beat. Count \"1, 2, 3, 4\" out loud.")
        2, 3 -> L10n("Il ritmo di mille canzoni pop: giù, giù-su, su-giù-su. La mano va sempre su e giù, a volte manca le corde.", "The strum of a thousand pop songs: down, down-up, up-down-up. The hand always moves, sometimes it misses the strings.")
        else -> L10n("X è uno \"stoppato\": appoggia il palmo sulle corde mentre colpisci. Dà la spinta al ritmo.", "X is a muted strum: rest your palm on the strings as you hit. It gives the groove its push.")
    }

    data class Question(val chord: String, val options: List<String>)

    /** "Which chord is this?" questions from the chords one knows (and a few next ones). */
    fun quiz(known: Set<String>, n: Int = 5, rnd: Random = Random.Default): List<Question> {
        val pool = (PATH.filter { it in known } + PATH.filter { it !in known }.take(3)).distinct().ifEmpty { PATH.take(6) }
        val all = PATH.take(maxOf(10, pool.size + 4))
        return (0 until n).map {
            val c = pool[rnd.nextInt(pool.size)]
            val wrong = all.filter { it != c }.shuffled(rnd).take(3)
            Question(c, (wrong + c).shuffled(rnd))
        }
    }

    /** What a typed message is about: keywords and chord names, in Italian or English. */
    fun intent(text: String): Pair<Topic, String?> {
        val s = text.lowercase().trim()
        // A chord named in the message: "Fa", "F", "Si minore", "Bm"…
        val chord = chordIn(text)
        fun has(vararg w: String) = w.any { Regex("\\b$it").containsMatchIn(s) }
        return when {
            has("accord", "tune", "tuner", "intona") && !has("accordo", "accordi", "chord") -> Topic.TUNE to null
            has("test", "quiz", "verific", "esame") -> Topic.QUIZ to null
            has("cambi", "switch", "change", "veloc", "fast") -> Topic.SWITCH to chord
            has("ritmo", "rhythm", "strum", "pennat", "batter") -> Topic.RHYTHM to null
            has("canzon", "song", "brano", "suonare oggi") && !has("oggi", "today") -> Topic.SONG to null
            has("oggi", "today", "cosa suon", "what should", "piano", "plan", "inizi", "start") -> Topic.TODAY to null
            has("consigl", "tip", "trucc", "aiut", "help", "male", "hurt") && chord == null -> Topic.TIP to null
            chord != null && has("non mi", "difficil", "hard", "riesc", "can't", "cannot", "muta", "buzz", "ronza") -> Topic.HARD to chord
            chord != null -> Topic.CHORD to chord
            has("ciao", "hi", "hello", "hey", "buongiorno", "salve") -> Topic.HELLO to null
            has("nuovo", "new", "impara", "learn", "insegn", "teach") -> Topic.CHORD to null
            else -> Topic.TIP to null
        }
    }

    private val SOLFEGE = mapOf("do" to "C", "re" to "D", "mi" to "E", "fa" to "F", "sol" to "G", "la" to "A", "si" to "B")
    private val BEFORE = setOf("il", "lo", "un", "accordo", "accordi", "del", "di", "col", "con", "e", "o", "al", "dal", "tra")
    private val SOLF = Regex("^(do|re|mi|fa|sol|la|si)([#♯]|b(?!$)|♭)?(m(?!aj))?(maj7|7|sus2|sus4)?$")

    /** A chord named in [text]: "il Fa", "la minore", "Sol7", "F", "Bm"… */
    fun chordIn(text: String): String? {
        val words = text.replace(Regex("[?!.,;:\"'()]"), " ").split(Regex("\\s+")).filter { it.isNotEmpty() }
        for ((i, w) in words.withIndex()) {
            val lw = w.lowercase()
            val next = words.getOrNull(i + 1)?.lowercase()
            val prev = words.getOrNull(i - 1)?.lowercase()
            SOLF.find(lw)?.let { m ->
                val (root, acc, min, tail) = m.destructured
                val bare = acc.isEmpty() && min.isEmpty() && tail.isEmpty()
                // "mi", "la", "si", "do", "fa" are everyday words too: bare, they count only after "il", "accordo"… or before "minore".
                val sure = !bare || prev in BEFORE || next in setOf("minore", "maggiore", "diesis", "bemolle", "settima") || words.size == 1 || (w[0].isUpperCase() && i > 0)
                if (sure) {
                    val after = listOfNotNull(next, words.getOrNull(i + 2)?.lowercase())
                    val minor = min.isNotEmpty() || "minore" in after
                    val sharp = acc == "#" || acc == "♯" || next == "diesis"
                    val flat = acc == "b" || acc == "♭" || next == "bemolle"
                    val seventh = tail.ifEmpty { if ("settima" in after) "7" else "" }
                    return SOLFEGE[root] + (if (sharp) "#" else if (flat) "b" else "") + (if (minor) "m" else "") + seventh
                }
            }
            // Chord symbols: F, Bm, G7, C#m (a single capital letter only inside a sentence).
            if (w.length <= 6 && w[0] in "ABCDEFG" && (w.length > 1 || i > 0)) Music.parseChord(w)?.let { return Music.format(it) }
        }
        return null
    }

    fun greeting(hour: Int, streak: Int, name: String?): L10n {
        val who = name?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() }
        val hi = when (hour) {
            in 5..11 -> L10n("Buongiorno", "Good morning")
            in 12..17 -> L10n("Ciao", "Hi")
            else -> L10n("Buonasera", "Good evening")
        }
        val n = who?.let { ", $it" } ?: ""
        val s = when {
            streak >= 2 -> L10n(" Sono $streak giorni di fila: grande! 🔥", " That's $streak days in a row: great! 🔥")
            else -> L10n("", "")
        }
        return L10n("${hi.it}$n! Sono Buddy, ti insegno a suonare un passo alla volta.${s.it} Da dove partiamo?", "${hi.en}$n! I'm Buddy, I'll teach you to play one step at a time.${s.en} Where shall we start?")
    }

    /** Days in a row of practice, given the last day used and the streak so far. */
    fun streak(lastDay: Long, streak: Int, today: Long): Int = when (today - lastDay) {
        0L -> maxOf(streak, 1)
        1L -> streak + 1
        else -> 1
    }
}
