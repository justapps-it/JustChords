package it.justapps.justchords

import it.justapps.justchords.core.ChordPro
import it.justapps.justchords.core.LyricSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricSyncTest {
    private val song = ChordPro.parse(
        """
        {title: Test}
        [G]Hello darkness my old [D]friend
        I've come to [C]talk with you again
        Because a vision softly creeping
        Left its seeds while I was sleeping
        """.trimIndent(),
    )

    @Test
    fun vtt() {
        val cues = LyricSync.parseVtt(
            """
            WEBVTT
            Kind: captions

            00:00:01.000 --> 00:00:04.500
            ♪ Hello darkness, my old friend ♪

            00:00:05.000 --> 00:00:08.000 align:start
            <c>I've</c><00:00:05.500><c> come to talk with you again</c>

            00:01:02.250 --> 00:01:05.000
            Left its seeds
            while I was sleeping
            """.trimIndent(),
        )
        assertEquals(listOf(1000L, 5000L, 62250L), cues.map { it.start })
        assertEquals("I've come to talk with you again", cues[1].text)
        val times = LyricSync.align(song, cues, 180_000)
        assertNotNull(times!!)
        assertTrue(times.fromSubtitles)
        assertEquals(listOf(1000L, 5000L), times.times.take(2).map { it.second })
        // The unmatched third line sits between its neighbours.
        assertTrue(times.times[2].second in 5001L until 62250L)
        assertEquals(62250L, times.times[3].second)
        assertEquals(times.times[1].first, times.lineAt(6000))
        assertNull(times.lineAt(0))
    }

    @Test
    fun noMatchFallsBackToSpread() {
        assertNull(LyricSync.align(song, LyricSync.parseVtt("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nsomething else entirely\n"), 100_000))
        val spread = LyricSync.spread(song, 100_000)!!
        assertEquals(4, spread.times.size)
        assertTrue(spread.times.zipWithNext().all { (a, b) -> a.second < b.second })
    }
}
