package it.justapps.justchords

import it.justapps.justchords.core.ChordPro
import it.justapps.justchords.core.ChordSync
import it.justapps.justchords.core.Dsp
import it.justapps.justchords.core.LyricTimes
import it.justapps.justchords.core.Music
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

class ChordSyncTest {
    private val song = ChordPro.parse(
        """
        {title: Test}
        [G]Hello darkness my old [D]friend
        I've come to [Em]talk with you [C]again
        Because a [G]vision softly [D]creeping
        Left its [Em]seeds while I was [C]sleeping
        And the [Am]vision that was [F]planted in my [C]brain
        Still re[G]mains
        """.trimIndent(),
    )

    /** Chords as sine tones (three octaves), [secs] each, after [intro] seconds of silence. */
    private fun render(chords: List<String>, secs: Double, intro: Double, sr: Int = 22050): FloatArray {
        val total = ((intro + chords.size * secs + 2) * sr).toInt()
        val out = FloatArray(total)
        chords.forEachIndexed { i, name ->
            val c = Music.parseChord(name)!!
            val v = ChordSync.vec(c)
            val from = ((intro + i * secs) * sr).toInt()
            val to = ((intro + (i + 1) * secs) * sr).toInt()
            for (pc in 0 until 12) if (v[pc] > 0.2f) for (oct in 3..5) {
                val hz = 440.0 * 2.0.pow((pc - 9) / 12.0 + (oct - 4))
                for (n in from until minOf(to, total)) out[n] += (0.05 * sin(2 * PI * hz * n / sr)).toFloat()
            }
        }
        // A little noise, as in a real recording.
        val r = java.util.Random(3)
        for (n in out.indices) out[n] += (r.nextGaussian() * 0.002).toFloat()
        return out
    }

    @Test
    fun followsTheChordsInAnotherKey() {
        val sheet = ChordSync.sheetChords(song).map { Music.format(it.second) }
        // Played a tone higher than written, after a 6 s intro.
        val played = sheet.map { Music.format(Music.transpose(Music.parseChord(it)!!, 2)) }
        val sr = 22050
        val audio = render(played, 2.0, 6.0, sr)
        val cg = ChordSync.chromagram(Dsp(), audio, sr)
        val times = ChordSync.align(song, cg, (audio.size * 1000L / sr))
        assertNotNull(times)
        times!!
        assertEquals(LyricTimes.Source.CHORDS, times.source)
        // Line starts: chord 0, 2, 4, 6, 8, 11 → 6 s + 2 s per chord.
        val expected = listOf(0, 2, 4, 6, 8, 11).map { 6000L + it * 2000L }
        times.times.map { it.second }.zip(expected).forEach { (got, want) -> assertTrue("$got vs $want", abs(got - want) < 700) }
        assertEquals(times.times[2].first, times.lineAt(14500))
    }

    @Test
    fun survivesUnevenChordsAndAnOutro() {
        val sheet = ChordSync.sheetChords(song).map { Music.format(it.second) }
        // Chords of uneven length, then an outro on chords that are not in the sheet.
        val lens = sheet.indices.map { if (it % 3 == 0) 3.0 else 1.5 }
        val sr = 22050
        val parts = sheet.zip(lens).map { (c, l) -> render(listOf(c), l, 0.0, sr).copyOf((l * sr).toInt()) } +
            render(listOf("Bb", "Eb", "Bb", "Eb"), 2.0, 0.0, sr)
        val audio = parts.reduce { a, b -> a + b }
        val times = ChordSync.align(song, ChordSync.chromagram(Dsp(), audio, sr), audio.size * 1000L / sr)!!
        val starts = lens.runningFold(0.0) { a, b -> a + b }
        val expected = listOf(0, 2, 4, 6, 8, 11).map { (starts[it] * 1000).toLong() }
        times.times.map { it.second }.zip(expected).forEach { (got, want) -> assertTrue("$got vs $want", abs(got - want) < 800) }
    }

    @Test
    fun keepsTimes() {
        val t = LyricTimes(listOf("l0-0" to 1000L, "l0-1" to 5000L), LyricTimes.Source.CHORDS, 0.8)
        assertEquals(t, LyricTimes.decode(t.encode()))
    }
}
