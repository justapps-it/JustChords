package it.justapps.justchords.core

import org.json.JSONArray
import org.json.JSONObject

// Playlists from music apps → songs (title, artist). Only the parsing lives
// here (pure, tested); data/PlaylistImport.kt downloads the pages on the phone.

data class PlaylistRef(val source: String, val kind: String, val id: String, val url: String)

data class ImportedPlaylist(val name: String, val source: String, val songs: List<ThemeSong>)

object Playlists {
    /** Which app a shared link is from, and the playlist or album in it. */
    fun ref(raw: String): PlaylistRef? {
        val url = raw.trim().substringBefore(' ')
        Regex("open\\.spotify\\.com/(?:intl-[a-z]+/)?(?:embed/)?(playlist|album)/([A-Za-z0-9]{10,40})").find(url)?.let {
            return PlaylistRef("spotify", it.groupValues[1], it.groupValues[2], url)
        }
        // A video shared from inside a playlist is the video, not the playlist.
        if (Regex("youtube\\.com/watch|youtu\\.be/[A-Za-z0-9_-]{11}").containsMatchIn(url) && !Regex("music\\.youtube\\.com/playlist").containsMatchIn(url)) return null
        Regex("(?:youtube\\.com|youtu\\.be)/.*[?&]list=([A-Za-z0-9_-]{10,80})").find(url)?.let {
            return PlaylistRef(if ("music.youtube" in url) "ytmusic" else "youtube", "playlist", it.groupValues[1], url)
        }
        Regex("deezer\\.com/(?:[a-z]{2}/)?(playlist|album)/(\\d{3,20})").find(url)?.let {
            return PlaylistRef("deezer", it.groupValues[1], it.groupValues[2], url)
        }
        Regex("music\\.apple\\.com/[a-z]{2}/(playlist|album)/[^?#]*?/?((?:pl\\.)?[A-Za-z0-9.-]+)(?:[?#]|$)").find(url)?.let {
            return PlaylistRef("apple", it.groupValues[1], it.groupValues[2], url)
        }
        Regex("soundcloud\\.com/[^/]+/sets/[^/?#]+").find(url)?.let { return PlaylistRef("soundcloud", "playlist", it.value, "https://" + it.value) }
        Regex("tidal\\.com/(?:browse/)?(playlist|album)/([A-Za-z0-9-]+)").find(url)?.let { return PlaylistRef("tidal", it.groupValues[1], it.groupValues[2], url) }
        return null
    }

    /** Short links that only redirect (spotify.link, link.deezer.com, …). */
    fun isShortLink(url: String) =
        Regex("https://(spotify\\.link|spoti\\.fi|link\\.deezer\\.com|deezer\\.page\\.link|on\\.soundcloud\\.com)/").containsMatchIn(url.trim())

    private val FEAT = Regex("\\s*[(\\[](feat|ft|with|prod|remaster|live|official|lyric|video|audio)\\.?[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)

    fun clean(title: String) = title.replace(FEAT, "").replace(Regex("\\s+-\\s+(Remaster(ed)?|Live|Radio Edit|Mono|Stereo).*$", RegexOption.IGNORE_CASE), "").replace(' ', ' ').trim()

    private fun dedupe(list: List<ThemeSong>): List<ThemeSong> {
        val seen = HashSet<String>()
        return list.filter { it.title.isNotBlank() && it.artist.isNotBlank() && seen.add(Taste.songKey(it.title, it.artist)) }
    }

    /** Spotify's embed page: name and tracks from its __NEXT_DATA__. */
    fun spotify(html: String): ImportedPlaylist? {
        val m = Regex("<script[^>]+id=\"__NEXT_DATA__\"[^>]*>([\\s\\S]*?)</script>").find(html) ?: return null
        val e = runCatching { JSONObject(m.groupValues[1]).getJSONObject("props").getJSONObject("pageProps").getJSONObject("state").getJSONObject("data").getJSONObject("entity") }.getOrNull() ?: return null
        val cover = e.optJSONObject("coverArt")?.optJSONArray("sources")?.optJSONObject(0)?.optString("url")?.ifEmpty { null }
        val list = e.optJSONArray("trackList") ?: JSONArray()
        val songs = (0 until list.length()).mapNotNull { i ->
            val t = list.optJSONObject(i) ?: return@mapNotNull null
            val title = clean(t.optString("title"))
            val artist = t.optString("subtitle").split(Regex(",\\s*")).first().replace(' ', ' ').trim()
            ThemeSong(title, artist, cover)
        }
        return ImportedPlaylist(e.optString("name").ifEmpty { e.optString("title") }, "spotify", dedupe(songs))
    }

    /** Deezer API: /playlist/{id}, /album/{id} or their /tracks. */
    fun deezer(json: String, name: String = ""): ImportedPlaylist? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val data = o.optJSONObject("tracks")?.optJSONArray("data") ?: o.optJSONArray("data") ?: return null
        val albumCover = o.optString("cover_medium").ifEmpty { null }
        val albumArtist = o.optJSONObject("artist")?.optString("name").orEmpty()
        val songs = (0 until data.length()).mapNotNull { i ->
            val t = data.optJSONObject(i) ?: return@mapNotNull null
            ThemeSong(
                clean(t.optString("title_short").ifEmpty { t.optString("title") }),
                t.optJSONObject("artist")?.optString("name")?.ifEmpty { null } ?: albumArtist,
                t.optJSONObject("album")?.optString("cover_medium")?.ifEmpty { null } ?: albumCover,
            )
        }
        return ImportedPlaylist(o.optString("title").ifEmpty { name }, "deezer", dedupe(songs))
    }

    /** Apple Music web page: the schema.org data it carries for search engines. */
    fun apple(html: String): ImportedPlaylist? {
        val blocks = Regex("<script[^>]+type=\"application/ld\\+json\"[^>]*>([\\s\\S]*?)</script>").findAll(html).map { it.groupValues[1] }.toList()
        for (b in blocks) {
            val o = runCatching { JSONObject(b.trim()) }.getOrNull() ?: continue
            val tracks = o.optJSONArray("track") ?: o.optJSONArray("tracks") ?: continue
            val albumArtist = artistOf(o.opt("byArtist"))
            val songs = (0 until tracks.length()).mapNotNull { i ->
                val t = tracks.optJSONObject(i) ?: return@mapNotNull null
                ThemeSong(clean(t.optString("name")), artistOf(t.opt("byArtist")).ifEmpty { albumArtist }, null)
            }
            if (songs.isNotEmpty()) return ImportedPlaylist(o.optString("name"), "apple", dedupe(songs))
        }
        // Newer pages: the app's own data ("serialized-server-data"); titles and artists of the track rows.
        val data = Regex("<script[^>]+id=\"serialized-server-data\"[^>]*>([\\s\\S]*?)</script>").find(html)?.groupValues?.get(1)
        if (data != null) {
            val songs = ArrayList<ThemeSong>()
            Regex("\"title\":\"((?:[^\"\\\\]|\\\\.)*)\",\"subtitleLinks\":\\[\\{\"title\":\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(data).forEach {
                songs += ThemeSong(clean(unescape(it.groupValues[1])), unescape(it.groupValues[2]), null)
            }
            val name = Regex("<meta[^>]+property=\"og:title\"[^>]+content=\"([^\"]*)\"").find(html)?.groupValues?.get(1).orEmpty()
            if (songs.isNotEmpty()) return ImportedPlaylist(name.substringBefore(" by ").substringBefore(" di "), "apple", dedupe(songs))
        }
        return null
    }

    private fun unescape(s: String) = runCatching { JSONArray("[\"$s\"]").getString(0) }.getOrDefault(s)

    private fun artistOf(v: Any?): String = when (v) {
        is JSONObject -> v.optString("name")
        is JSONArray -> v.optJSONObject(0)?.optString("name").orEmpty()
        is String -> v
        else -> ""
    }.trim()

    /** "Artist - Title (Official Video)" as YouTube names videos; [channel] when there is no dash. */
    fun fromVideoTitle(raw: String, channel: String): ThemeSong {
        val t = raw.replace(FEAT, "").replace(Regex("\\s*[|｜].*$"), "").replace(Regex("\\s*\\b(official|lyrics?|video|audio|hd|4k)\\b.*$", RegexOption.IGNORE_CASE), "").trim()
        val parts = t.split(Regex("\\s+[-–—]\\s+"), limit = 2)
        val ch = channel.replace(Regex("\\s*-\\s*Topic$|VEVO$|\\s+Official$", RegexOption.IGNORE_CASE), "").trim()
        return if (parts.size == 2) ThemeSong(clean(parts[1].trim('"', '“', '”', ' ')), parts[0].trim(), null)
        else ThemeSong(clean(t.trim('"', '“', '”', ' ')), ch, null)
    }

    /** Pasted lines: "Title - Artist" (or "Artist - Title" when [artistFirst]), one per line. */
    fun fromText(text: String, artistFirst: Boolean = false): List<ThemeSong> = dedupe(
        text.lines().mapNotNull { l ->
            val line = l.replace(Regex("^\\s*\\d+[.)]\\s*"), "").trim()
            val p = line.split(Regex("\\s+[-–—]\\s+|\\s*\\t\\s*"), limit = 2)
            if (p.size < 2) null
            else if (artistFirst) ThemeSong(clean(p[1]), p[0].trim(), null) else ThemeSong(clean(p[0]), p[1].trim(), null)
        },
    )
}
