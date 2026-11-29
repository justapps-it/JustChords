package it.justapps.justchords

import it.justapps.justchords.core.Themes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class ThemesTest {
    private val themes = Themes.parse(File("src/main/assets/themes.json").readText())

    @Test
    fun seasonsAndYear() {
        fun on(d: String) = themes.filter { it.activeOn(LocalDate.parse(d)) }.map { it.id }
        assertEquals(listOf("natale", "anno"), on("2026-12-10"))
        assertEquals(listOf("natale", "anno"), on("2027-01-03"))
        assertEquals(listOf("anno"), on("2027-01-20"))
        assertEquals(listOf("amore"), on("2027-02-14"))
        assertEquals(emptyList<String>(), on("2027-04-01"))
        val year = themes.first { it.id == "anno" }
        assertEquals("Il meglio del 2026", year.title("it", LocalDate.parse("2026-12-01")))
        assertEquals("Best of 2026", year.title("en", LocalDate.parse("2027-01-15")))
        assertTrue(themes.first { it.id == "natale" }.songs.size >= 20)
    }

    @Test
    fun deezerYearPlaylist() {
        val search = """{"data":[
            {"id":1,"title":"Hits 2025","nb_tracks":80,"user":{"name":"Deezer Pop Editor"}},
            {"id":2,"title":"Best of 2026","nb_tracks":5,"user":{"name":"x"}},
            {"id":3,"title":"Il meglio del 2026","nb_tracks":60,"user":{"name":"mario"}},
            {"id":4,"title":"Hit 2026 Italia","nb_tracks":50,"user":{"name":"Deezer Italia"}}]}"""
        assertEquals(4L, Themes.pickYearPlaylist(search, 2026))
        assertNull(Themes.pickYearPlaylist("""{"data":[]}""", 2026))
        val tracks = Themes.parseTracks("""{"data":[
            {"title":"Song (feat. B)","title_short":"Song (feat. B)","artist":{"name":"A"},"album":{"cover_medium":"https://x/c.jpg"}},
            {"title":"Song","artist":{"name":"A"}},
            {"title":"Other","artist":{"name":"C"}}]}""")
        assertEquals(listOf("Song" to "A", "Other" to "C"), tracks.map { it.title to it.artist })
        assertEquals("https://x/c.jpg", tracks[0].cover)
    }
}
