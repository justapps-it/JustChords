package it.justapps.justchords.core

import java.text.Normalizer

// Follows a song while its video plays: each lyric line of the sheet gets the
// time it is sung, from the video's subtitles (YouTube captions, WebVTT).
// Without subtitles the lines are spread over the song's length.

data class Cue(val start: Long, val end: Long, val text: String)

/** Line key (as in the sheet: "l<section>-<line>") → start time in ms, in order. */
data class LyricTimes(val times: List<Pair<String, Long>>, val source: Source, val score: Double = 0.0) {
    enum class Source { SUBTITLES, CHORDS, ESTIMATE }

    val fromSubtitles get() = source == Source.SUBTITLES

    /** The line being sung at [pos] ms (null before the first). */
    fun lineAt(pos: Long): String? = times.lastOrNull { it.second <= pos + 300 }?.first

    fun timeOf(key: String): Long? = times.firstOrNull { it.first == key }?.second

    /** As text, to keep on the phone ("key=ms;..."). */
    fun encode() = source.name + "|" + score + "|" + times.joinToString(";") { "${it.first}=${it.second}" }

    companion object {
        fun decode(s: String): LyricTimes? = runCatching {
            val (src, sc, list) = s.split("|", limit = 3)
            LyricTimes(list.split(";").map { it.substringBefore("=") to it.substringAfter("=").toLong() }, Source.valueOf(src), sc.toDouble())
        }.getOrNull()
    }
}

object LyricSync {
    private val TIME = Regex("(?:(\\d+):)?(\\d{1,2}):(\\d{2})[.,](\\d{3})")

    private fun ms(m: MatchResult): Long {
        val (h, mi, s, f) = m.destructured
        return ((h.ifEmpty { "0" }.toLong() * 60 + mi.toLong()) * 60 + s.toLong()) * 1000 + f.toLong()
    }

    /** WebVTT → cues, without markup; YouTube's rolling auto-captions repeat lines, so repeats are merged. */
    fun parseVtt(vtt: String): List<Cue> {
        val out = ArrayList<Cue>()
        val blocks = vtt.replace("\r", "").split(Regex("\n\\s*\n"))
        for (b in blocks) {
            val lines = b.lines()
            val ti = lines.indexOfFirst { "-->" in it }
            if (ti < 0) continue
            val m = TIME.findAll(lines[ti]).toList()
            if (m.size < 2) continue
            val text = lines.drop(ti + 1)
                .map { it.replace(Regex("<[^>]*>"), "").replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"").trim() }
                .filter { it.isNotEmpty() }
            if (text.isEmpty()) continue
            // Rolling captions: keep only the newest line of the block.
            val t = if (text.size > 1 && out.isNotEmpty() && out.last().text == text.first()) text.drop(1).joinToString(" ") else text.joinToString(" ")
            if (t.isBlank() || Regex("^[\\[(♪♫ ].*[\\])♪♫ ]$").matches(t) && words(t).isEmpty()) continue
            if (out.isNotEmpty() && out.last().text == t) continue
            out += Cue(ms(m[0]), ms(m[1]), t)
        }
        return out
    }

    fun words(s: String): List<String> =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
            .split(Regex("[^\\p{L}\\p{N}']+")).map { it.trim('\'') }.filter { it.length > 1 }

    /** Lyric lines of a sheet with their keys, in order. */
    fun lyricLines(song: ParsedSong): List<Pair<String, String>> =
        song.sections.flatMapIndexed { si, s ->
            s.lines.mapIndexedNotNull { li, l -> (l as? Line.Lyric)?.let { "l$si-$li" to it.parts.joinToString("") { p -> p.text } }?.takeIf { words(it.second).isNotEmpty() } }
        }

    private fun similarity(a: List<String>, b: List<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val sb = b.toSet()
        return a.count { it in sb }.toDouble() / a.size
    }

    /**
     * Times for the sheet's lyric lines from subtitle cues: lines and cues are
     * matched in order (choruses repeat, so only nearby cues are tried), and the
     * lines without a match are placed between their neighbours.
     */
    fun align(song: ParsedSong, cues: List<Cue>, durationMs: Long): LyricTimes? {
        val lines = lyricLines(song)
        if (lines.isEmpty() || cues.isEmpty()) return null
        val cw = cues.map { words(it.text) }
        val found = arrayOfNulls<Long>(lines.size)
        var ptr = 0
        var hits = 0
        for ((i, l) in lines.withIndex()) {
            val lw = words(l.second)
            var best = -1
            var bestScore = 0.0
            for (j in ptr until minOf(cues.size, ptr + 10)) {
                // A sheet line may span two cues, and the other way round.
                val sc = maxOf(similarity(lw, cw[j]), similarity(lw, cw[j] + cw.getOrElse(j + 1) { emptyList() }) * 0.95)
                if (sc > bestScore + 0.05) { bestScore = sc; best = j }
            }
            if (best >= 0 && bestScore >= 0.5) {
                found[i] = cues[best].start
                ptr = best + 1
                hits++
            }
        }
        if (hits < maxOf(2, lines.size / 5)) return null
        return LyricTimes(fill(lines.map { it.first }, found, durationMs), LyricTimes.Source.SUBTITLES, hits.toDouble() / lines.size)
    }

    /** Without subtitles: lines evenly over the song, skipping intro and outro. */
    fun spread(song: ParsedSong, durationMs: Long): LyricTimes? {
        val lines = lyricLines(song)
        if (lines.isEmpty() || durationMs <= 0) return null
        val from = durationMs * 0.07
        val to = durationMs * 0.93
        return LyricTimes(lines.mapIndexed { i, l -> l.first to (from + (to - from) * i / lines.size).toLong() }, LyricTimes.Source.ESTIMATE)
    }

    fun fill(keys: List<String>, found: Array<Long?>, durationMs: Long): List<Pair<String, Long>> {
        val n = keys.size
        val t = LongArray(n)
        var i = 0
        while (i < n) {
            if (found[i] != null) { t[i] = found[i]!!; i++; continue }
            val prevI = i - 1
            var nextI = i
            while (nextI < n && found[nextI] == null) nextI++
            val a = if (prevI >= 0) t[prevI] else 0L
            val b = if (nextI < n) found[nextI]!! else maxOf(a + 1, durationMs.takeIf { it > 0 } ?: (a + 4000L * (nextI - prevI)))
            for (k in i until nextI) t[k] = a + (b - a) * (k - prevI) / (nextI - prevI)
            i = nextI
        }
        // Keep the order even if a cue matched out of place.
        for (k in 1 until n) if (t[k] < t[k - 1]) t[k] = t[k - 1]
        return keys.zip(t.toList())
    }
}
