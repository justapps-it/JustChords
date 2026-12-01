package it.justapps.justchords.data

import it.justapps.justchords.core.ImportedPlaylist
import it.justapps.justchords.core.Playlists
import it.justapps.justchords.core.ThemeSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

// Imports a playlist (or album) from a music app into a chordlist: the phone
// reads the public page or API itself; the Worker only when the phone cannot.

class PlaylistImport(private val api: Api, private val linkAudio: LinkAudio = LinkAudio()) {
    companion object {
        private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130 Mobile Safari/537.36"
        private val HOSTS = setOf(
            "open.spotify.com", "spotify.link", "spoti.fi", "api.deezer.com", "www.deezer.com", "deezer.com", "link.deezer.com", "deezer.page.link",
            "music.apple.com", "on.soundcloud.com",
        )
        const val MAX = 200
    }

    private suspend fun get(start: String, accept: String = "text/html"): Pair<String, String>? = withContext(Dispatchers.IO) {
        var url = start
        repeat(6) {
            val host = runCatching { URI(url).host?.lowercase() }.getOrNull()
            if (!url.startsWith("https://") || host !in HOSTS) return@withContext if (it > 0) url to "" else null
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 10000
            c.readTimeout = 20000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", accept)
            c.setRequestProperty("Accept-Language", "it,en;q=0.8")
            try {
                val code = c.responseCode
                if (code in 300..399) {
                    url = URL(URL(url), c.getHeaderField("Location") ?: return@withContext null).toString()
                    return@repeat
                }
                if (code !in 200..299) return@withContext null
                val body = c.inputStream.use { s -> s.readBytes().let { b -> String(b, 0, minOf(b.size, 6 shl 20)) } }
                return@withContext url to body
            } catch (e: Exception) {
                return@withContext null
            } finally {
                c.disconnect()
            }
        }
        null
    }

    /** A short link (spotify.link, link.deezer.com …) → the full address it leads to. */
    private suspend fun expand(url: String): String {
        if (!Playlists.isShortLink(url)) return url
        val (end, body) = get(url) ?: return url
        if (Playlists.ref(end) != null) return end
        // Some short links answer with a page that links on.
        return Regex("https://[^\"'\\s<>]+").findAll(body).map { it.value.replace("\\u002F", "/") }.firstOrNull { Playlists.ref(it) != null } ?: end
    }

    suspend fun load(raw: String): ImportedPlaylist? {
        val url = expand(raw.trim())
        val ref = Playlists.ref(url) ?: return null
        val phone = runCatching {
            when (ref.source) {
                "spotify" -> get("https://open.spotify.com/embed/${ref.kind}/${ref.id}")?.second?.let(Playlists::spotify)
                "deezer" -> {
                    val head = get("https://api.deezer.com/${ref.kind}/${ref.id}", "application/json")?.second
                    val name = head?.let { runCatching { org.json.JSONObject(it).optString("title") }.getOrNull() }.orEmpty()
                    val tracks = get("https://api.deezer.com/${ref.kind}/${ref.id}/tracks?limit=$MAX", "application/json")?.second
                    // An album's tracks carry no album cover: take it from the album itself.
                    tracks?.let { Playlists.deezer(it, name) }?.let { p ->
                        val cover = head?.let { runCatching { org.json.JSONObject(it).optString("cover_medium") }.getOrNull() }?.ifEmpty { null }
                        p.copy(songs = p.songs.map { s -> if (s.cover == null) s.copy(cover = cover) else s })
                    } ?: head?.let(Playlists::deezer)
                }
                "apple" -> get(ref.url)?.second?.let(Playlists::apple)
                "youtube", "ytmusic" -> newPipe(ServiceList.YouTube.serviceId, "https://www.youtube.com/playlist?list=${ref.id}", ref.source)
                "soundcloud" -> newPipe(ServiceList.SoundCloud.serviceId, ref.url, "soundcloud")
                else -> null
            }
        }.getOrNull()?.takeIf { it.songs.isNotEmpty() }
        if (phone != null) return phone.copy(songs = phone.songs.take(MAX))
        // The Worker knows Spotify, Deezer and YouTube playlists too.
        return runCatching {
            val p = api.playlist(url)
            ImportedPlaylist(p.name, p.source, p.tracks.map { (t, a) -> ThemeSong(Playlists.clean(t), a, null) }.filter { it.title.isNotBlank() && it.artist.isNotBlank() })
        }.getOrNull()?.takeIf { it.songs.isNotEmpty() }
    }

    private suspend fun newPipe(service: Int, url: String, source: String): ImportedPlaylist? = withContext(Dispatchers.IO) {
        linkAudio.initNewPipe()
        val svc = org.schabi.newpipe.extractor.NewPipe.getService(service)
        val info = PlaylistInfo.getInfo(svc, url)
        val items = ArrayList<StreamInfoItem>(info.relatedItems)
        var page = info.nextPage
        while (page != null && items.size < MAX) {
            val more = PlaylistInfo.getMoreItems(svc, url, page)
            items += more.items
            page = more.nextPage
        }
        val songs = items.take(MAX).map { v ->
            val yt = if (source == "soundcloud") null else Regex("[?&]v=([A-Za-z0-9_-]{11})").find(v.url)?.groupValues?.get(1)
            Playlists.fromVideoTitle(v.name, v.uploaderName ?: "").copy(cover = v.thumbnails.firstOrNull()?.url, youtube = yt)
        }.filter { it.title.isNotBlank() && it.artist.isNotBlank() }
        ImportedPlaylist(info.name ?: "", source, songs)
    }
}
