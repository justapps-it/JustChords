package it.justapps.justchords.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import it.justapps.justchords.core.Theme
import it.justapps.justchords.core.ThemeSong
import it.justapps.justchords.core.Themes
import it.justapps.justchords.data.Setlist
import it.justapps.justchords.data.SongRef
import it.justapps.justchords.data.uid
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Seasonal collections: a row of covers on the home page and one page per theme.
// Covers are drawn here (no images to download), one look per style.

private object YearCache {
    var key = ""
    var songs: List<ThemeSong>? = null
}

/** The theme's songs: the fixed list, or the year's hits loaded from Deezer. */
@Composable
private fun themeSongs(th: Theme): Pair<List<ThemeSong>?, Boolean> {
    if (th.dynamic != "year") return th.songs to false
    val a = app()
    val lang = settings().lang
    val year = th.year(LocalDate.now())
    val key = "$year-$lang"
    var songs by remember(key) { mutableStateOf(if (YearCache.key == key) YearCache.songs else null) }
    var err by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (songs != null) return@LaunchedEffect
        val list = runCatching { a.account.api.yearHits(year, lang) }.getOrDefault(emptyList())
        if (list.isEmpty()) err = true else {
            songs = list; YearCache.key = key; YearCache.songs = list
        }
    }
    return songs to err
}

@Composable
fun ThemesRow(modifier: Modifier = Modifier) {
    val t = rememberT()
    val nav = LocalNav.current
    val lang = settings().lang
    val today = remember { LocalDate.now() }
    val themes = remember(today) { Themes.active(today) }
    if (themes.isEmpty()) return
    Column(modifier) {
        SectionHeader(t("themes"), Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(themes, key = { it.id }) { th ->
                val count = if (th.dynamic == null) th.songs.size else null
                ThemeCover(
                    th, th.title(lang, today), th.sub(lang) + (count?.let { " · $it ${t("songs")}" } ?: ""),
                    Modifier.width(280.dp).aspectRatio(1.6f).clip(MaterialTheme.shapes.large).clickable { nav.navigate("theme/${th.id}") },
                )
            }
        }
    }
}

@Composable
fun ThemeScreen(id: String) {
    val t = rememberT()
    val nav = LocalNav.current
    val lang = settings().lang
    val th = remember(id) { Themes.byId(id) } ?: run { nav.popBackStack(); return }
    val today = remember { LocalDate.now() }
    val (songs, err) = themeSongs(th)
    val a = app()
    val opener = rememberSongOpener()
    LaunchedEffect(songs) { songs?.let { Resolve.prefetch(a, it) } }
    var saved by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentPadding = PaddingValues(bottom = 40.dp)) {
        item {
            ThemeCover(th, th.title(lang, today), th.sub(lang), Modifier.fillMaxWidth().aspectRatio(1.25f), big = true) {
                IconButton(
                    { if (nav.previousBackStackEntry != null) nav.popBackStack() else nav.navigate("home") },
                    Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.25f)),
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
            }
        }
        item {
            Muted(if (th.dynamic == "year") "${t("themeHint")} ${t("themeSource")}" else t("themeHint"), Modifier.padding(horizontal = 20.dp, vertical = 14.dp), small = true)
        }
        if (songs != null && songs.isNotEmpty()) item {
            OutlinedButton(
                {
                    if (!saved) {
                        val list = Setlist(uid(), th.title(lang, today), songs.map { s -> Resolve.inLibrary(a, s)?.id ?: SongRef.encode(s) }, System.currentTimeMillis())
                        a.library.saveSetlists(a.library.state.value.setlists + list)
                        saved = true
                        nav.navigate("setlist/${list.id}")
                    }
                },
                Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp), enabled = !saved,
            ) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null); Spacer(Modifier.width(8.dp)); Text(t(if (saved) "chordlistSaved" else "saveAsChordlist")) }
        }
        when {
            songs != null -> itemsIndexed(songs, key = { i, s -> "$i${s.title}${s.artist}" }) { i, s ->
                ThemeSongRow(i + 1, s, th, busy = opener.busy == s) { opener.open(s) }
            }
            err -> item { Muted(t("themeOffline"), Modifier.padding(horizontal = 20.dp)) }
            else -> items(8) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().height(52.dp).clip(MaterialTheme.shapes.medium).background(just.soft))
            }
        }
    }
}

@Composable
private fun ThemeSongRow(n: Int, s: ThemeSong, th: Theme, busy: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            if (s.cover != null) AsyncImage(s.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else {
                Canvas(Modifier.fillMaxSize()) { drawBackground(th.style) }
                Text("$n", color = Color.White, fontFamily = DelaGothic, fontSize = 16.sp)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artist, color = just.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = JustOrange)
        else Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = just.muted, modifier = Modifier.size(18.dp))
    }
}

// ------------------------------------------------------------------ covers

@Composable
fun ThemeCover(th: Theme, title: String, sub: String, modifier: Modifier, big: Boolean = false, overlay: @Composable BoxScope.() -> Unit = {}) {
    val year = th.year(LocalDate.now())
    Box(modifier.clipToBounds()) {
        Canvas(Modifier.fillMaxSize()) {
            drawBackground(th.style)
            when (th.style) {
                "xmas" -> drawXmas()
                "year" -> drawConfetti()
                "love" -> drawHearts()
                "summer" -> drawSummer()
                "halloween" -> drawHalloween()
            }
        }
        if (th.style == "year") {
            Text(
                "$year", color = Color.White.copy(alpha = 0.95f), fontFamily = DelaGothic, fontSize = if (big) 104.sp else 62.sp,
                modifier = Modifier.align(Alignment.Center).padding(bottom = if (big) 110.dp else 62.dp),
            )
        }
        // Readable text on any cover.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (big) 140.dp else 80.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(if (big) 20.dp else 14.dp)) {
            Text(title, color = Color.White, fontFamily = DelaGothic, fontSize = if (big) 30.sp else 19.sp, lineHeight = if (big) 34.sp else 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(sub, color = Color.White.copy(alpha = 0.85f), fontSize = if (big) 14.sp else 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        overlay()
    }
}

private fun DrawScope.drawBackground(style: String) {
    val colors = when (style) {
        "xmas" -> listOf(Color(0xFF0B3B2C), Color(0xFF14573D), Color(0xFF8E1B23))
        "year" -> listOf(Color(0xFF1B1035), Color(0xFF5B1E6B), JustOrange)
        "love" -> listOf(Color(0xFFFF7A9C), Color(0xFFE91E63), Color(0xFF8E0E3C))
        "summer" -> listOf(Color(0xFFFFD36E), Color(0xFFFF9A3D), JustOrange)
        "halloween" -> listOf(Color(0xFF1E0B2E), Color(0xFF4A1660), Color(0xFFE8641B))
        else -> listOf(JustOrange, Color(0xFFFF9A6B))
    }
    drawRect(Brush.linearGradient(colors, Offset.Zero, Offset(size.width, size.height)))
}

/** Same layout every time: a seeded random sequence. */
private class Rnd(seed: Long) {
    private val r = java.util.Random(seed)
    fun f(a: Float = 0f, b: Float = 1f) = a + r.nextFloat() * (b - a)
}

private fun DrawScope.drawXmas() {
    val w = size.width
    val h = size.height
    val rnd = Rnd(25)
    // Glow behind the tree.
    drawCircle(Brush.radialGradient(listOf(Color(0x66FFE9A8), Color.Transparent), Offset(w * 0.76f, h * 0.42f), h * 0.6f), h * 0.6f, Offset(w * 0.76f, h * 0.42f))
    // Tree: three stacked tiers.
    val cx = w * 0.76f
    val tiers = listOf(Triple(0.16f, 0.42f, 0.17f), Triple(0.30f, 0.60f, 0.23f), Triple(0.44f, 0.80f, 0.29f))
    tiers.forEachIndexed { i, (top, bottom, half) ->
        val p = Path().apply {
            moveTo(cx, h * top); lineTo(cx + h * half, h * bottom); lineTo(cx - h * half, h * bottom); close()
        }
        drawPath(p, if (i % 2 == 0) Color(0xFF2E9E62) else Color(0xFF248A53))
    }
    drawRect(Color(0xFF5D3A1A), Offset(cx - h * 0.04f, h * 0.80f), Size(h * 0.08f, h * 0.08f))
    // Baubles.
    val baubles = listOf(0.30f to -0.06f, 0.38f to 0.08f, 0.50f to -0.12f, 0.55f to 0.10f, 0.68f to -0.18f, 0.72f to 0.04f, 0.76f to 0.20f)
    baubles.forEachIndexed { i, (y, dx) -> drawCircle(if (i % 2 == 0) Color(0xFFFFC94A) else Color(0xFFE53935), h * 0.022f, Offset(cx + h * dx, h * y)) }
    star(Offset(cx, h * 0.15f), h * 0.07f, Color(0xFFFFD54F))
    // Snow ground.
    drawOval(Color.White.copy(alpha = 0.9f), Offset(-w * 0.2f, h * 0.86f), Size(w * 1.4f, h * 0.4f))
    // Snowflakes.
    repeat(38) {
        val c = Offset(rnd.f(0f, w), rnd.f(0f, h * 0.86f))
        val r = rnd.f(1.2f, 3.4f) * density
        drawCircle(Color.White.copy(alpha = rnd.f(0.35f, 0.9f)), r, c)
    }
    repeat(7) {
        val c = Offset(rnd.f(0f, w * 0.6f), rnd.f(0f, h * 0.6f))
        snowflake(c, rnd.f(5f, 10f) * density)
    }
}

private fun DrawScope.snowflake(c: Offset, r: Float) {
    for (k in 0 until 3) {
        val a = k * PI / 3
        val d = Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat())
        drawLine(Color.White.copy(alpha = 0.85f), c - d, c + d, strokeWidth = 1.6f * density, cap = StrokeCap.Round)
    }
}

private fun DrawScope.star(c: Offset, r: Float, color: Color) {
    val p = Path()
    for (i in 0 until 10) {
        val rr = if (i % 2 == 0) r else r * 0.45f
        val a = -PI / 2 + i * PI / 5
        val pt = Offset(c.x + (cos(a) * rr).toFloat(), c.y + (sin(a) * rr).toFloat())
        if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
    }
    p.close()
    drawPath(p, color)
}

private fun DrawScope.drawConfetti() {
    val w = size.width
    val h = size.height
    val rnd = Rnd(2026)
    val palette = listOf(Color(0xFFFFD54F), Color(0xFFFF8A65), Color(0xFF4DD0E1), Color(0xFFF06292), Color.White, Color(0xFFB388FF))
    drawCircle(Brush.radialGradient(listOf(Color(0x55FFFFFF), Color.Transparent), Offset(w * 0.5f, h * 0.42f), h * 0.7f), h * 0.7f, Offset(w * 0.5f, h * 0.42f))
    repeat(60) { i ->
        val c = Offset(rnd.f(0f, w), rnd.f(0f, h))
        val s = rnd.f(3f, 7f) * density
        val color = palette[i % palette.size].copy(alpha = rnd.f(0.6f, 1f))
        rotate(rnd.f(0f, 180f), c) {
            if (i % 3 == 0) drawCircle(color, s * 0.5f, c) else drawRect(color, Offset(c.x - s, c.y - s * 0.35f), Size(s * 2f, s * 0.7f))
        }
    }
    repeat(6) { star(Offset(rnd.f(0f, w), rnd.f(0f, h * 0.7f)), rnd.f(4f, 8f) * density, Color.White.copy(alpha = 0.9f)) }
}

private fun DrawScope.heart(c: Offset, s: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + s * 0.35f)
        cubicTo(c.x - s * 1.1f, c.y - s * 0.35f, c.x - s * 0.45f, c.y - s * 1.05f, c.x, c.y - s * 0.45f)
        cubicTo(c.x + s * 0.45f, c.y - s * 1.05f, c.x + s * 1.1f, c.y - s * 0.35f, c.x, c.y + s * 0.35f)
        close()
    }
    drawPath(p, color)
}

private fun DrawScope.drawHearts() {
    val w = size.width
    val h = size.height
    val rnd = Rnd(14)
    heart(Offset(w * 0.74f, h * 0.48f), h * 0.42f, Color.White.copy(alpha = 0.22f))
    heart(Offset(w * 0.74f, h * 0.48f), h * 0.3f, Color(0xFFFFE3EC).copy(alpha = 0.9f))
    repeat(18) { heart(Offset(rnd.f(0f, w), rnd.f(0f, h)), rnd.f(6f, 16f) * density, Color.White.copy(alpha = rnd.f(0.25f, 0.6f))) }
}

private fun DrawScope.drawSummer() {
    val w = size.width
    val h = size.height
    val sun = Offset(w * 0.74f, h * 0.38f)
    drawCircle(Brush.radialGradient(listOf(Color(0x99FFF3C4), Color.Transparent), sun, h * 0.62f), h * 0.62f, sun)
    for (i in 0 until 12) {
        val a = i * PI / 6
        val d1 = h * 0.24f
        val d2 = h * 0.34f
        drawLine(Color(0xFFFFF1B8), Offset(sun.x + (cos(a) * d1).toFloat(), sun.y + (sin(a) * d1).toFloat()), Offset(sun.x + (cos(a) * d2).toFloat(), sun.y + (sin(a) * d2).toFloat()), strokeWidth = 4f * density, cap = StrokeCap.Round)
    }
    drawCircle(Color(0xFFFFE27A), h * 0.19f, sun)
    fun wave(y: Float, amp: Float, color: Color) {
        val p = Path().apply {
            moveTo(0f, y)
            var x = 0f
            val step = w / 4
            while (x < w) {
                quadraticTo(x + step / 4, y - amp, x + step / 2, y)
                quadraticTo(x + step * 3 / 4, y + amp, x + step, y)
                x += step
            }
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(p, color)
    }
    wave(h * 0.68f, h * 0.04f, Color(0xFF29B6F6))
    wave(h * 0.76f, h * 0.035f, Color(0xFF0288D1))
    wave(h * 0.86f, h * 0.03f, Color(0xFF01579B))
}

private fun DrawScope.drawHalloween() {
    val w = size.width
    val h = size.height
    val rnd = Rnd(31)
    repeat(30) { drawCircle(Color.White.copy(alpha = rnd.f(0.3f, 0.8f)), rnd.f(0.8f, 1.8f) * density, Offset(rnd.f(0f, w), rnd.f(0f, h * 0.6f))) }
    val moon = Offset(w * 0.75f, h * 0.36f)
    drawCircle(Brush.radialGradient(listOf(Color(0x66FFE7B0), Color.Transparent), moon, h * 0.5f), h * 0.5f, moon)
    drawCircle(Color(0xFFFFE7B0), h * 0.22f, moon)
    drawCircle(Color(0x22B07A3A), h * 0.04f, moon + Offset(-h * 0.07f, -h * 0.05f))
    drawCircle(Color(0x22B07A3A), h * 0.03f, moon + Offset(h * 0.06f, h * 0.06f))
    fun bat(c: Offset, s: Float) {
        val p = Path().apply {
            moveTo(c.x, c.y)
            quadraticTo(c.x - s * 0.5f, c.y - s * 0.6f, c.x - s * 1.4f, c.y - s * 0.2f)
            quadraticTo(c.x - s * 1.0f, c.y, c.x - s * 0.9f, c.y + s * 0.3f)
            quadraticTo(c.x - s * 0.5f, c.y + s * 0.05f, c.x, c.y + s * 0.4f)
            quadraticTo(c.x + s * 0.5f, c.y + s * 0.05f, c.x + s * 0.9f, c.y + s * 0.3f)
            quadraticTo(c.x + s * 1.0f, c.y, c.x + s * 1.4f, c.y - s * 0.2f)
            quadraticTo(c.x + s * 0.5f, c.y - s * 0.6f, c.x, c.y)
            close()
        }
        drawPath(p, Color(0xFF14061E))
    }
    bat(moon + Offset(-h * 0.05f, -h * 0.02f), h * 0.08f)
    bat(Offset(w * 0.45f, h * 0.2f), h * 0.05f)
    bat(Offset(w * 0.58f, h * 0.1f), h * 0.035f)
    // Hills.
    drawOval(Color(0xFF14061E), Offset(-w * 0.1f, h * 0.78f), Size(w * 0.8f, h * 0.5f))
    drawOval(Color(0xFF14061E), Offset(w * 0.45f, h * 0.82f), Size(w * 0.8f, h * 0.5f))
}
