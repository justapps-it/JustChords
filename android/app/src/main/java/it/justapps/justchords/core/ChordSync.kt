package it.justapps.justchords.core

import kotlin.math.sqrt

// Follows a song through its chords: the sheet already says which chords come,
// in which order, so the phone listens to the video's sound (chroma, as the
// chord recognition does) and lays the sheet's chords over it in order
// (dynamic time warping). Each line gets the time of its first chord.
// Works for any song, with or without subtitles; all on the phone.

object ChordSync {
    /** Chroma every ~0.19 s, smoothed; null where it is silent. */
    data class Chromagram(val frames: List<FloatArray?>, val hopSeconds: Double)

    fun chromagram(dsp: Dsp, samples: FloatArray, sampleRate: Int): Chromagram {
        val frame = if (sampleRate > 30000) 8192 else 4096
        val buf = FloatArray(frame)
        var peak = 0f
        var i = 0
        while (i < samples.size) { peak = maxOf(peak, kotlin.math.abs(samples[i])); i += 997 }
        val silence = maxOf(0.003f, peak * 0.03f)
        val raw = ArrayList<FloatArray?>()
        var pos = 0
        while (pos + frame <= samples.size) {
            System.arraycopy(samples, pos, buf, 0, frame)
            val (c, rms) = dsp.chroma(buf, sampleRate.toFloat())
            raw += if (rms < silence) null else c
            pos += frame
        }
        // Average over three frames (about half a second): steadier than single frames.
        val smooth = raw.indices.map { t ->
            if (raw[t] == null) null else FloatArray(12).also { out ->
                for (d in -1..1) raw.getOrNull(t + d)?.let { c -> for (k in 0 until 12) out[k] += c[k] }
            }
        }
        return Chromagram(smooth, frame.toDouble() / sampleRate)
    }

    /** Pitch classes of a chord, as a unit vector (root and bass a bit stronger). */
    fun vec(c: Chord): FloatArray {
        val s = c.suffix
        val minor = s.startsWith("m") && !s.startsWith("maj")
        val dim = "dim" in s || "b5" in s
        val third = when { "sus4" in s -> 5; "sus2" in s -> 2; minor || dim -> 3; else -> 4 }
        val fifth = when { dim -> 6; "aug" in s || "#5" in s -> 8; else -> 7 }
        val v = FloatArray(12)
        fun add(iv: Int, w: Float) { v[Math.floorMod(c.root + iv, 12)] += w }
        add(0, 1.2f); add(third, 1f); add(fifth, 1f)
        when {
            "maj7" in s -> add(11, 0.7f)
            "dim7" in s -> add(9, 0.7f)
            "7" in s || "9" in s || "11" in s || "13" in s -> add(10, 0.7f)
            "6" in s -> add(9, 0.7f)
        }
        c.bass?.let { v[Math.floorMod(it, 12)] += 0.6f }
        return unit(v)
    }

    private fun unit(v: FloatArray): FloatArray {
        val n = sqrt(v.sumOf { (it * it).toDouble() }).toFloat()
        if (n > 0) for (k in v.indices) v[k] /= n
        return v
    }

    private fun cos(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        var na = 0f
        for (k in 0 until 12) { s += a[k] * b[k]; na += a[k] * a[k] }
        return if (na > 0) s / sqrt(na) else 0f
    }

    /** The sheet's chords in order, with the line each one is on. */
    fun sheetChords(song: ParsedSong): List<Pair<String, Chord>> =
        song.sections.flatMapIndexed { si, s ->
            s.lines.flatMapIndexed { li, l ->
                val names = when (l) {
                    is Line.Lyric -> l.parts.mapNotNull { it.chord }
                    is Line.Chords -> l.chords
                    else -> emptyList()
                }
                names.mapNotNull { Music.parseChord(it) }.map { "l$si-$li" to it }
            }
        }

    /** Lines the play-along can highlight: lyrics and chord-only lines (intro, solo). */
    private fun lineKeys(song: ParsedSong): List<String> =
        song.sections.flatMapIndexed { si, s ->
            s.lines.mapIndexedNotNull { li, l ->
                when (l) {
                    is Line.Lyric -> "l$si-$li".takeIf { l.parts.any { p -> p.chord != null } || LyricSync.words(l.parts.joinToString("") { p -> p.text }).isNotEmpty() }
                    is Line.Chords -> "l$si-$li".takeIf { l.chords.isNotEmpty() }
                    else -> null
                }
            }
        }

    private class Path(val cost: Double, val start: IntArray, val matched: Double, val inSong: Int)

    /**
     * Sheet chords over the recording, in order. The song may be played in
     * another key than the sheet (or with a capo), so every shift is tried.
     */
    fun align(song: ParsedSong, cg: Chromagram, durationMs: Long): LyricTimes? {
        val chords = sheetChords(song)
        if (chords.size < 4 || cg.frames.count { it != null } < 40) return null
        var best: Path? = null
        for (shift in 0 until 12) {
            val vecs = chords.map { vec(Music.transpose(it.second, shift)) }
            val p = dp(cg.frames, vecs)
            if (best == null || p.cost < best.cost) best = p
        }
        val p = best ?: return null
        // Most of the song should be the sheet's chords, and they should fit.
        if (p.inSong < cg.frames.size * 0.4 || p.matched < 0.72) return null
        val first = HashMap<String, Long>()
        chords.forEachIndexed { k, (key, _) ->
            if (key !in first && p.start[k] >= 0) first[key] = (p.start[k] * cg.hopSeconds * 1000).toLong()
        }
        val keys = lineKeys(song)
        val found = keys.map { first[it] }.toTypedArray()
        if (found.count { it != null } < 2) return null
        return LyricTimes(LyricSync.fill(keys, found, durationMs), LyricTimes.Source.CHORDS, p.matched)
    }

    /**
     * Each frame is: before the song, one of the sheet's chords (in order, a
     * chord may be skipped at a price), or after it. Lowest total cost wins.
     */
    private fun dp(frames: List<FloatArray?>, vecs: List<FloatArray>): Path {
        val T = frames.size
        val K = vecs.size
        // States: 0 = before, 1..K = chords, K+1 = after.
        val S = K + 2
        val idle = 0.42
        // Silence belongs to before/after more than to a chord.
        val silent = 0.3
        val silentInSong = 0.5
        val movePenalty = 0.08
        val skipPenalty = 1.2
        val inf = Double.MAX_VALUE / 4
        var prev = DoubleArray(S) { inf }
        prev[0] = if (frames[0] == null) silent else idle
        frames[0]?.let { prev[1] = 1.0 - cos(it, vecs[0]) } ?: run { prev[1] = silentInSong }
        val back = Array(T) { ByteArray(S) } // 0 stay, 1 from previous state, 2 skip one, 3 from before
        for (t in 1 until T) {
            val f = frames[t]
            val cur = DoubleArray(S) { inf }
            val b = back[t]
            // before
            cur[0] = prev[0] + (if (f == null) silent else idle)
            for (s in 1..K) {
                val c = if (f == null) silentInSong else 1.0 - cos(f, vecs[s - 1])
                var v = prev[s]; var how: Byte = 0
                val mv = prev[s - 1] + movePenalty
                if (mv < v) { v = mv; how = 1 }
                if (s >= 2) {
                    val sk = prev[s - 2] + skipPenalty
                    if (sk < v) { v = sk; how = 2 }
                }
                cur[s] = v + c; b[s] = how
            }
            // after
            val stayAfter = prev[K + 1]
            val fromLast = prev[K] + movePenalty
            cur[K + 1] = minOf(stayAfter, fromLast) + (if (f == null) silent else idle)
            b[K + 1] = if (fromLast < stayAfter) 1 else 0
            prev = cur
        }
        var s = if (prev[K + 1] < prev[K]) K + 1 else K
        val total = prev[s]
        val start = IntArray(K) { -1 }
        var matchedSum = 0.0
        var matchedN = 0
        var inSong = 0
        for (t in T - 1 downTo 0) {
            if (s in 1..K) {
                // A chord starts where it is first heard.
                if (frames[t] != null || start[s - 1] < 0) start[s - 1] = t
                inSong++
                frames[t]?.let { matchedSum += cos(it, vecs[s - 1]); matchedN++ }
            }
            if (t == 0) break
            s = when (back[t][s].toInt()) { 1 -> s - 1; 2 -> s - 2; else -> s }
        }
        return Path(total, start, if (matchedN > 0) matchedSum / matchedN else 0.0, inSong)
    }
}
