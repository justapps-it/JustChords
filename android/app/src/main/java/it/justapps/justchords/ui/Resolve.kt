package it.justapps.justchords.ui

import android.content.Context
import it.justapps.justchords.ChordsApp
import it.justapps.justchords.core.FetchedSong
import it.justapps.justchords.core.SearchResult
import it.justapps.justchords.core.Taste
import it.justapps.justchords.core.ThemeSong
import it.justapps.justchords.data.Song
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.util.concurrent.ConcurrentHashMap

// A song by title and artist (a chordlist entry, a theme song) → its chords,
// straight away: the library first, else the best chords page, found and
// downloaded on the phone, often before the user taps (prefetch).

object Resolve {
    private val urls = ConcurrentHashMap<String, String>()
    private val pages = ConcurrentHashMap<String, Deferred<FetchedSong?>>()

    private fun prefs(a: ChordsApp) = a.getSharedPreferences("justchords-cache", Context.MODE_PRIVATE)

    private fun key(s: ThemeSong) = Taste.songKey(s.title, s.artist)

    fun inLibrary(a: ChordsApp, s: ThemeSong): Song? {
        val k = key(s)
        return a.library.state.value.songs.find { Taste.songKey(it.title, it.artist) == k }
    }

    private fun simple(x: String) = Taste.songKey(x, "").substringAfter('|').trim()

    /** The best chords page of [results] for [s]: same title first, then same artist, then the sites' order. */
    fun pick(s: ThemeSong, results: List<SearchResult>, needArtist: Boolean = false): SearchResult? {
        val title = simple(s.title)
        val artist = simple(s.artist)
        return results.withIndex()
            .filter { (_, r) -> r.kind == null || !Regex("tab|bass|ukulele|drum|pro", RegexOption.IGNORE_CASE).containsMatchIn(r.kind) }
            .map { (i, r) ->
                val t = simple(r.title)
                val ar = simple(r.artist)
                val tScore = when { t == title -> 3; t.startsWith(title) || title.startsWith(t) -> 2; title in t || t in title -> 1; else -> 0 }
                val aScore = when { artist.isEmpty() -> 0; ar == artist -> 2; artist in ar || ar in artist -> 1; else -> 0 }
                Triple(r, tScore * 10 + aScore * 4 - i, tScore > 0 && (!needArtist || aScore > 0))
            }
            .filter { it.third }
            .maxByOrNull { it.second }?.first
    }

    suspend fun url(a: ChordsApp, s: ThemeSong): String? {
        val k = key(s)
        urls[k]?.let { return it }
        prefs(a).getString("res:$k", null)?.let { urls[k] = it; return it }
        val api = a.account.api
        val r = pick(s, api.search("${s.title} ${s.artist}".trim()))
            // Video titles do not always name the artist right: the title alone, same artist or a close one.
            ?: pick(s, api.search(s.title), needArtist = s.artist.isNotBlank())
            ?: return null
        urls[k] = r.url
        prefs(a).edit().putString("res:$k", r.url).apply()
        return r.url
    }

    /** Finds and downloads the first songs of a list in the background, so a tap opens them at once. */
    fun prefetch(a: ChordsApp, songs: List<ThemeSong>, n: Int = 8) {
        a.scope.launch {
            for (s in songs.filter { inLibrary(a, it) == null }.take(n)) {
                val u = runCatching { url(a, s) }.getOrNull() ?: continue
                if (a.library.findBySource(u) != null) continue
                pages.getOrPut(u) { a.scope.async { runCatching { a.account.api.song(u) }.getOrNull() } }.await()
            }
        }
    }

    /** The library song for [s], saving it first when needed; null when no chords are found. */
    suspend fun open(a: ChordsApp, s: ThemeSong): Song? {
        inLibrary(a, s)?.let { return it }
        val u = url(a, s) ?: return null
        val page = pages.remove(u)?.await()
        return saveChords(a, u, s.title, s.artist, s.youtube, page)
    }
}

/** Opens songs by title and artist straight on their chords; [busy] is the one being opened. */
class SongOpener(private val a: ChordsApp, private val nav: androidx.navigation.NavHostController, private val scope: kotlinx.coroutines.CoroutineScope) {
    var busy by androidx.compose.runtime.mutableStateOf<ThemeSong?>(null)
        private set

    fun open(s: ThemeSong, onSaved: (Song) -> Unit = {}) {
        if (busy != null) return
        busy = s
        scope.launch {
            val song = runCatching { Resolve.open(a, s) }.getOrNull()
            busy = null
            if (song != null) {
                onSaved(song)
                nav.navigate("song/${song.id}")
            } else {
                // Nothing sure: the search, with the song's name already in.
                nav.navigate("find?q=${enc("${s.title} ${s.artist}".trim())}&t=${enc(s.title)}&a=${enc(s.artist)}" + (s.youtube?.let { "&yt=$it" } ?: ""))
            }
        }
    }
}

@androidx.compose.runtime.Composable
fun rememberSongOpener(): SongOpener {
    val a = app()
    val nav = LocalNav.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    return androidx.compose.runtime.remember(nav) { SongOpener(a, nav, scope) }
}
