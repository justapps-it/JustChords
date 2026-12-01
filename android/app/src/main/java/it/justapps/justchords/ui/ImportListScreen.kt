package it.justapps.justchords.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.justapps.justchords.core.ImportedPlaylist
import it.justapps.justchords.core.Playlists
import it.justapps.justchords.data.PlaylistImport
import it.justapps.justchords.data.Setlist
import it.justapps.justchords.data.SongRef
import it.justapps.justchords.data.uid
import kotlinx.coroutines.launch

/** A playlist or album from YouTube, Spotify, Apple Music, Deezer, SoundCloud… → a chordlist. */
@Composable
fun ImportListScreen(start: String?) {
    val a = app()
    val t = rememberT()
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var link by remember { mutableStateOf(start.orEmpty()) }
    var lines by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var list by remember { mutableStateOf<ImportedPlaylist?>(null) }

    fun load(raw: String) {
        val v = raw.trim()
        if (v.isEmpty()) return
        if (Playlists.ref(v) == null && !Playlists.isShortLink(v)) { err = t("importListUnsupported"); return }
        busy = true; err = null; list = null
        scope.launch {
            val r = runCatching { PlaylistImport(a.account.api).load(v) }.getOrNull()
            busy = false
            if (r == null || r.songs.isEmpty()) err = t("importListFailed") else {
                list = r
                Resolve.prefetch(a, r.songs, 6)
            }
        }
    }

    fun fromLines() {
        val songs = Playlists.fromText(lines)
        if (songs.isEmpty()) { err = t("importListNoLines"); return }
        err = null
        list = ImportedPlaylist(t("newSetlist"), "text", songs)
    }

    fun create(p: ImportedPlaylist) {
        val s = Setlist(uid(), p.name.ifBlank { t("newSetlist") }, p.songs.map { Resolve.inLibrary(a, it)?.id ?: SongRef.encode(it) }, System.currentTimeMillis())
        a.library.saveSetlists(a.library.state.value.setlists + s)
        nav.navigate("setlist/${s.id}") { popUpTo("home") }
    }

    LaunchedEffect(start) { if (!start.isNullOrBlank()) load(start) }

    Page(t("importList")) { pad ->
        LazyColumn(contentPadding = pad) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Muted(t("importListHint"), small = true)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        link, { link = it; err = null }, Modifier.fillMaxWidth(),
                        placeholder = { Text("https://open.spotify.com/playlist/…") }, singleLine = true,
                        trailingIcon = {
                            IconButton({
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.let { link = it.trim(); load(link) }
                            }) { Icon(Icons.Rounded.ContentPaste, t("paste")) }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Button({ load(link) }, Modifier.fillMaxWidth(), enabled = !busy && link.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = JustOrange)) {
                        if (busy) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                        Text(t(if (busy) "importListLoading" else "importListLoad"))
                    }
                    err?.let { Spacer(Modifier.height(8.dp)); Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
            val p = list
            if (p != null) {
                item {
                    Column(Modifier.padding(20.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Muted("${p.songs.size} · ${p.source}", small = true)
                        Spacer(Modifier.height(10.dp))
                        Button({ create(p) }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = JustOrange)) { Text(t("importListCreate")) }
                    }
                }
                items(p.songs) { s -> RefRow(s, busy = false, trailing = {}) {} }
            } else if (!busy) {
                item {
                    Column(Modifier.padding(20.dp)) {
                        Text(t("importListOr"), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            lines, { lines = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp),
                            placeholder = { Text("Wonderwall - Oasis\nAlbachiara - Vasco Rossi") },
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(::fromLines, enabled = lines.isNotBlank()) { Text(t("importListFromText")) }
                        }
                    }
                }
            }
        }
    }
}
