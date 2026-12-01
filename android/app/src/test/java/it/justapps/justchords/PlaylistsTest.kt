package it.justapps.justchords

import it.justapps.justchords.core.Buddy
import it.justapps.justchords.core.Playlists
import it.justapps.justchords.core.ThemeSong
import it.justapps.justchords.data.SongRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlaylistsTest {
    @Test
    fun recognisesLinks() {
        assertEquals("spotify", Playlists.ref("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc")?.source)
        assertEquals("album", Playlists.ref("https://open.spotify.com/intl-it/album/4LH4d3cOWNNsVw41Gqt2kv")?.kind)
        assertEquals("youtube", Playlists.ref("https://www.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG")?.source)
        assertEquals("ytmusic", Playlists.ref("https://music.youtube.com/playlist?list=OLAK5uy_kXo2Ft5wX1j4u8Ht1vE")?.source)
        assertNull("a video inside a playlist is the video", Playlists.ref("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"))
        assertEquals("1479458365", Playlists.ref("https://www.deezer.com/it/playlist/1479458365")?.id)
        assertEquals("pl.u-abc123", Playlists.ref("https://music.apple.com/it/playlist/rock/pl.u-abc123")?.id)
        assertEquals("1440857781", Playlists.ref("https://music.apple.com/us/album/abbey-road/1440857781")?.id)
        assertEquals("soundcloud", Playlists.ref("https://soundcloud.com/someone/sets/chill")?.source)
        assertEquals("tidal", Playlists.ref("https://tidal.com/browse/playlist/0b5df8d5-1a3b")?.source)
        assertNull(Playlists.ref("https://www.ultimate-guitar.com/tab/oasis/wonderwall"))
        assertTrue(Playlists.isShortLink("https://spotify.link/AbCdEf"))
        assertTrue(Playlists.isShortLink("https://link.deezer.com/s/xyz"))
    }

    @Test
    fun spotifyEmbed() {
        val json = """{"props":{"pageProps":{"state":{"data":{"entity":{"name":"Estate","coverArt":{"sources":[{"url":"https://i.scdn.co/x.jpg"}]},
            "trackList":[{"title":"Wonderwall - Remastered","subtitle":"Oasis"},{"title":"Despacito (feat. Daddy Yankee)","subtitle":"Luis Fonsi, Daddy Yankee"},{"title":"Wonderwall","subtitle":"Oasis"}]}}}}}}"""
        val p = Playlists.spotify("<html><script id=\"__NEXT_DATA__\" type=\"application/json\">$json</script></html>")!!
        assertEquals("Estate", p.name)
        assertEquals(listOf("Wonderwall" to "Oasis", "Despacito" to "Luis Fonsi"), p.songs.map { it.title to it.artist })
        assertEquals("https://i.scdn.co/x.jpg", p.songs[0].cover)
    }

    @Test
    fun deezerApi() {
        val json = """{"title":"Hits","tracks":{"data":[{"title":"Albachiara (Live)","title_short":"Albachiara","artist":{"name":"Vasco Rossi"},"album":{"cover_medium":"c.jpg"}}]}}"""
        val p = Playlists.deezer(json)!!
        assertEquals("Hits", p.name)
        assertEquals(ThemeSong("Albachiara", "Vasco Rossi", "c.jpg"), p.songs.single())
        // An album: the artist is on the album.
        val album = Playlists.deezer("""{"title":"Abbey Road","artist":{"name":"The Beatles"},"cover_medium":"a.jpg","tracks":{"data":[{"title":"Something","artist":{}}]}}""")!!
        assertEquals(ThemeSong("Something", "The Beatles", "a.jpg"), album.songs.single())
    }

    @Test
    fun appleLdJson() {
        val html = """<script type="application/ld+json">{"@type":"MusicPlaylist","name":"Chill","track":[{"name":"Let It Be","byArtist":{"name":"The Beatles"}},{"name":"Yellow","byArtist":[{"name":"Coldplay"}]}]}</script>"""
        val p = Playlists.apple(html)!!
        assertEquals("Chill", p.name)
        assertEquals(listOf("Let It Be" to "The Beatles", "Yellow" to "Coldplay"), p.songs.map { it.title to it.artist })
    }

    @Test
    fun appleServerData() {
        val html = """<meta property="og:title" content="Rock by Apple Music"><script type="application/json" id="serialized-server-data">[{"items":[{"title":"Back in Black","subtitleLinks":[{"title":"AC\/DC"}]}]}]</script>"""
        val p = Playlists.apple(html)!!
        assertEquals("Rock", p.name)
        assertEquals("AC/DC", p.songs.single().artist)
    }

    @Test
    fun videoTitlesAndText() {
        assertEquals(ThemeSong("Wonderwall", "Oasis"), Playlists.fromVideoTitle("Oasis - Wonderwall (Official Video)", "OasisVEVO"))
        assertEquals(ThemeSong("Hello", "Adele"), Playlists.fromVideoTitle("Hello", "Adele - Topic"))
        val songs = Playlists.fromText("1. Wonderwall - Oasis\n\nnot a song\nAlbachiara – Vasco Rossi\nWonderwall - Oasis")
        assertEquals(listOf("Wonderwall" to "Oasis", "Albachiara" to "Vasco Rossi"), songs.map { it.title to it.artist })
    }

    @Test
    fun songRefsRoundTrip() {
        val s = ThemeSong("Let It Be", "The Beatles", "c.jpg", "abc")
        val e = SongRef.encode(s)
        assertTrue(SongRef.isRef(e))
        assertEquals(s, SongRef.decode(e))
        assertNull(SongRef.decode("plain-id"))
    }

    @Test
    fun buddyUnderstandsChords() {
        assertEquals("F", Buddy.chordIn("non mi viene il fa"))
        assertEquals("Am", Buddy.chordIn("come si fa il la minore?"))
        assertEquals("F#m", Buddy.chordIn("accordo fa diesis minore"))
        assertEquals("Bm", Buddy.chordIn("I can't play Bm"))
        assertNull("'fa' as a verb is not a chord", Buddy.chordIn("come si fa a cambiare veloce"))
        assertEquals(Buddy.Topic.HARD to "F", Buddy.intent("non mi viene il Fa"))
        assertEquals(Buddy.Topic.QUIZ, Buddy.intent("fammi un test").first)
        assertEquals(Buddy.Topic.TODAY, Buddy.intent("cosa suono oggi?").first)
        assertEquals(Buddy.Topic.SWITCH, Buddy.intent("Cambi veloci").first)
        assertEquals(Buddy.Topic.TUNE, Buddy.intent("accorda la chitarra").first)
    }

    @Test
    fun buddyTeachesInOrder() {
        assertEquals("Em", Buddy.nextChord(emptySet()))
        assertEquals("E", Buddy.nextChord(setOf("Em", "Am")))
        val q = Buddy.quiz(setOf("Em", "Am", "G"), 5, Random(1))
        assertEquals(5, q.size)
        q.forEach { assertTrue(it.chord in it.options); assertEquals(4, it.options.distinct().size) }
        val (a, b) = Buddy.drillPair(setOf("Em", "G"), Random(2))
        assertTrue(a != b)
        assertNotNull(Buddy.chordTips("F").firstOrNull())
        assertEquals(3, Buddy.streak(9, 2, 10))
        assertEquals(1, Buddy.streak(5, 7, 10))
    }
}
