package it.justapps.justchords.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

// Seasonal collections ("Canzoni di Natale", "Il meglio del 2026", ...):
// assets/themes.json, the same file as the website (src/lib/themes.json).
// A theme is shown between its from/to dates (MM-DD, may wrap the new year).
// The year's playlist is not a fixed list: the phone builds it from Deezer.

data class ThemeSong(val title: String, val artist: String, val cover: String? = null, val youtube: String? = null)

data class Theme(
    val id: String,
    val style: String,
    val from: String,
    val to: String,
    val dynamic: String?,
    val title: Map<String, String>,
    val sub: Map<String, String>,
    val songs: List<ThemeSong>,
) {
    /** The year a "best of" theme talks about: in January it is still last year. */
    fun year(d: LocalDate): Int = if (d.monthValue <= 6) d.year - 1 else d.year

    fun title(lang: String, d: LocalDate) = (title[lang] ?: title["en"] ?: id).replace("{year}", year(d).toString())
    fun sub(lang: String) = sub[lang] ?: sub["en"] ?: ""

    fun activeOn(d: LocalDate): Boolean {
        val md = "%02d-%02d".format(d.monthValue, d.dayOfMonth)
        return if (from <= to) md in from..to else md >= from || md <= to
    }
}

object Themes {
    var all: List<Theme> = emptyList()
        private set

    fun load(json: String) {
        all = parse(json)
    }

    fun parse(json: String): List<Theme> {
        val arr = JSONObject(json).optJSONArray("themes") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val songs = o.optJSONArray("songs") ?: JSONArray()
            fun text(k: String) = listOf("it", "en").associateWith { o.optJSONObject(it)?.optString(k).orEmpty() }
            Theme(
                id = o.getString("id"),
                style = o.optString("style"),
                from = o.optString("from"),
                to = o.optString("to"),
                dynamic = o.optString("dynamic").ifEmpty { null },
                title = text("title"),
                sub = text("sub"),
                songs = (0 until songs.length()).map { j -> songs.getJSONArray(j).let { ThemeSong(it.getString(0), it.getString(1)) } },
            )
        }
    }

    fun active(d: LocalDate = LocalDate.now()): List<Theme> = all.filter { it.activeOn(d) }
    fun byId(id: String) = all.find { it.id == id }

    // ------------------------------------------------ Deezer (year playlist)

    /** Search queries for the year's best-of playlist, most specific first. */
    fun yearQueries(year: Int, lang: String) =
        (if (lang == "it") listOf("hit $year italia", "best of $year") else listOf("best of $year", "hits $year")) + "top $year"

    /**
     * From a Deezer /search/playlist answer, the playlist id that best looks like
     * the year's best-of: the year in the title, enough songs, Deezer editors first.
     */
    fun pickYearPlaylist(json: String, year: Int): Long? {
        val data = runCatching { JSONObject(json).optJSONArray("data") }.getOrNull() ?: return null
        val cands = (0 until data.length()).map { data.getJSONObject(it) }
            .filter { it.optString("title").contains(year.toString()) && it.optInt("nb_tracks") >= 15 }
            .filterNot { Regex("(?i)\\b(19|20)\\d\\d\\b").findAll(it.optString("title")).any { m -> m.value != year.toString() } }
        val editor = cands.firstOrNull { it.optJSONObject("user")?.optString("name").orEmpty().contains("deezer", ignoreCase = true) }
        return (editor ?: cands.firstOrNull())?.optLong("id")?.takeIf { it > 0 }
    }

    /** Tracks of a Deezer playlist or chart answer, one per song. */
    fun parseTracks(json: String, max: Int = 40): List<ThemeSong> {
        val data = runCatching { JSONObject(json).optJSONArray("data") }.getOrNull() ?: return emptyList()
        val seen = HashSet<String>()
        return (0 until data.length()).mapNotNull { i ->
            val o = data.getJSONObject(i)
            val title = o.optString("title_short").ifEmpty { o.optString("title") }
                .replace(Regex("\\s*[(\\[](feat|ft|with|prod)\\.?[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE), "").trim()
            val artist = o.optJSONObject("artist")?.optString("name").orEmpty()
            if (title.isEmpty() || artist.isEmpty() || !seen.add(Taste.songKey(title, artist))) null
            else ThemeSong(title, artist, o.optJSONObject("album")?.optString("cover_medium")?.ifEmpty { null })
        }.take(max)
    }
}
