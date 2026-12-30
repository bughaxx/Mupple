package com.bughaxx.mupple

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.*
import com.kyant.backdrop.catalog.components.LiquidButton
import kotlinx.coroutines.*
import org.json.JSONObject

object Nav {
    var artist by mutableStateOf<String?>(null)
}

private class Release(val card: Card, val date: String, val count: Int, val single: Boolean)
private class Info(
    val id: String? = null,
    val starred: Boolean = false,
    val releases: List<Release> = emptyList(),
    val songs: List<Pair<Song, String>> = emptyList()
)

private fun isSingle(name: String, album: JSONObject? = null): Boolean {
    val types = album?.optJSONArray("releaseTypes")?.toString().orEmpty().lowercase()
    return "\"single\"" in types || "\"ep\"" in types || Regex("(?i)\\s[-–(\\[]\\s*(single|ep)[)\\]]?$").containsMatchIn(
        name
    )
}

private suspend fun info(api: Navidrome, name: String): Info {
    val mine = api.local().filter { it.song.artist.equals(name, true) }
    val localReleases = mine.groupBy { it.albumId }.map { (id, t) ->
        Release(
            Card(
                t[0].album,
                "",
                t[0].song.cover,
                false,
                Page(t[0].album, albumId = id) { api.songs(id) }),
            "${t[0].song.year}",
            t.size,
            isSingle(t[0].album)
        )
    }
    val localSongs = mine.map { it.song to it.album }
    if (!Sources.server) return Info(releases = localReleases, songs = localSongs)
    val r = api.get(
        "search3",
        "query" to name,
        "artistCount" to "10",
        "albumCount" to "100",
        "songCount" to "300"
    ).getJSONObject("searchResult3")
    val artist = r.list("artist").firstOrNull { it.optString("name").equals(name, true) }
    val releases = r.list("album").filter { it.optString("artist").equals(name, true) }.map { a ->
        val id = a.getString("id")
        val d = a.optJSONObject("releaseDate")
        val date = if (d != null && d.has("month")) "%04d-%02d-%02d".format(
            d.getInt("year"),
            d.getInt("month"),
            d.optInt("day", 1)
        ) else a.optString("year")
        Release(
            Card(
                a.optString("name"),
                a.optString("year"),
                a.optString("coverArt", id),
                false,
                Page(a.optString("name"), albumId = id) { api.songs(id) }),
            date,
            a.optInt("songCount"),
            isSingle(a.optString("name"), a)
        )
    }
    val songs = r.list("song").filter { it.optString("artist").contains(name, true) }
        .sortedByDescending { it.optInt("playCount") }.map { s ->
        Song(
            s.getString("id"),
            s.optString("title"),
            s.optString("artist"),
            s.optString("coverArt"),
            duration = s.optInt("duration"),
            year = s.optInt("year"),
            suffix = s.optString("suffix")
        ) to s.optString("album")
    }
    return Info(
        artist?.optString("id"),
        artist?.has("starred") == true,
        releases + localReleases,
        songs + localSongs
    )
}

private fun fetch(url: String) = java.net.URL(url).openConnection().run {
    connectTimeout = 8000; readTimeout = 8000
    setRequestProperty("User-Agent", "Mozilla/5.0 Mupple")
    getInputStream().bufferedReader().use { it.readText() }
}

private suspend fun photo(name: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        val hit = JSONObject(
            fetch(
                "https://itunes.apple.com/search?entity=musicArtist&limit=5&term=${
                    Uri.encode(name)
                }"
            )
        ).list("results")
            .first { it.optString("artistName").equals(name, true) }
        Regex("""property="og:image" content="([^"]+)"""").find(fetch(hit.getString("artistLinkUrl")))!!.groupValues[1]
            .replace(Regex("/[^/]+$"), "/1200x1200cc.jpg")
    }.getOrNull()
}

private suspend fun biography(name: String): String? = withContext(Dispatchers.IO) {
    listOf(name, "$name (singer)", "$name (band)").firstNotNullOfOrNull { title ->
        runCatching {
            val j = JSONObject(
                fetch(
                    "https://en.wikipedia.org/api/rest_v1/page/summary/${
                        Uri.encode(title.replace(' ', '_'))
                    }"
                )
            )
            j.getString("extract").takeIf {
                Regex("singer|rapper|band|musician|DJ|duo|group|songwriter|producer").containsMatchIn(
                    j.optString("description")
                )
            }
        }.getOrNull()
    }
}

@Composable
private fun Glass(
    icon: Int?,
    backdrop: Backdrop,
    size: Dp = 52.dp,
    surface: Color = Color.White.copy(.12f),
    tint: Color = Color.White,
    click: () -> Unit
) =
    LiquidButton(click, backdrop, Modifier.size(size), surfaceColor = surface) {
        if (icon != null) SfIcon(icon, null, if (size > 60.dp) 30.dp else 20.dp, tint)
        else Text("i", color = tint, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }

@Composable
fun ArtistScreen(api: Navidrome, name: String, open: (Page) -> Unit, play: Play) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val data by key(name) { load(name, Info()) { info(api, name) } }
    val apple by key(name) { load<String?>(name, null) { photo(name) } }
    val bio by key(name) { load<String?>(name, null) { biography(name) } }
    val image = apple ?: data.releases.firstOrNull()?.let { api.cover(it.card.cover) }
    var color by remember { mutableStateOf(Color(0xFF2B1B1B)) }
    LaunchedEffect(image) {
        if (image != null) dominant(context, image)?.let {
            color = lerp(it.copy(alpha = 1f), Color.Black, .6f)
        }
    }
    var starred by remember(data) { mutableStateOf(data.starred) }
    val songs = data.songs.map { it.first }
    val list = rememberLazyListState()
    val page = rememberLayerBackdrop { drawRect(color); drawContent() }
    val flat = rememberCanvasBackdrop { drawRect(color) }

    @Composable
    fun Heading(text: String, click: (() -> Unit)? = null) =
        Row(Modifier
            .clickable(click != null) { click?.invoke() }
            .padding(20.dp, 18.dp, 20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            if (click != null) SfIcon(
                R.drawable.sf_chevron_right,
                null,
                16.dp,
                Color.White.copy(.6f)
            )
        }

    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(Modifier
            .fillMaxSize()
            .background(color)) {
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(page),
                list,
                contentPadding = PaddingValues(bottom = 190.dp)
            ) {
                item {
                    Box(Modifier
                        .fillMaxWidth()
                        .aspectRatio(.82f), Alignment.BottomCenter) {
                        AsyncImage(image, null, Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                drawContent(); drawRect(
                                Brush.verticalGradient(
                                    .55f to Color.Transparent,
                                    1f to color
                                )
                            )
                            }, contentScale = ContentScale.Crop)
                        Text(
                            name,
                            Modifier.padding(20.dp),
                            fontSize = 34.sp,
                            lineHeight = 38.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                        Alignment.CenterVertically
                    ) {
                        Glass(
                            null,
                            flat
                        ) {
                            scope.launch {
                                list.animateScrollToItem(
                                    (list.layoutInfo.totalItemsCount - 1).coerceAtLeast(
                                        0
                                    )
                                )
                            }
                        }
                        Glass(
                            R.drawable.sf_play_fill,
                            flat,
                            76.dp,
                            Color.White,
                            Color.Black
                        ) { play(songs, 0, false) }
                        Glass(if (starred) R.drawable.sf_star_fill else R.drawable.sf_star, flat) {
                            data.id?.let { id ->
                                scope.launch {
                                    try {
                                        api.star(id, !starred); starred = !starred
                                    } catch (e: Exception) {
                                    }
                                }
                            }
                        }
                    }
                    data.releases.maxByOrNull { it.date }?.let { r ->
                        Row(
                            Modifier
                                .padding(20.dp, 20.dp, 20.dp, 0.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.White.copy(.1f))
                                .clickable { open(r.card.page) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                api.cover(r.card.cover),
                                null,
                                Modifier
                                    .size(100.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Column(Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp)) {
                                Text(r.date, color = Color.White.copy(.6f), fontSize = 14.sp)
                                Text(r.card.title, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                Text(
                                    "${r.count} songs",
                                    color = Color.White.copy(.6f),
                                    fontSize = 14.sp
                                )
                            }
                            Glass(R.drawable.sf_plus, flat, 52.dp) {
                                r.card.page.albumId?.let { id ->
                                    scope.launch {
                                        try {
                                            api.starAlbum(id, true)
                                        } catch (e: Exception) {
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Heading("Top Songs") { open(Page("Top Songs") { songs }) }
                }
                itemsIndexed(data.songs.take(5)) { i, (s, album) ->
                    val target =
                        MenuTarget(s.title, s.artist, songId = s.id, preview = true) { listOf(s) }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .holdable(target) { play(songs, i, false) }
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            api.cover(s.cover),
                            null,
                            Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(5.dp))
                        )
                        Column(Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)) {
                            Text(s.title, maxLines = 1, fontSize = 16.sp)
                            Text(
                                if (s.year > 0) "$album · ${s.year}" else album,
                                color = Color.White.copy(.6f),
                                maxLines = 1,
                                fontSize = 13.sp
                            )
                        }
                        MoreButton(target, Color.White)
                    }
                    if (i < data.songs.take(5).lastIndex) {
                        HorizontalDivider(
                            Modifier.padding(start = 80.dp, end = 20.dp),
                            thickness = 0.5.dp,
                            color = Color.White.copy(alpha = 0.12f)
                        )
                    }

                }
                val (singles, albums) = data.releases.sortedByDescending { it.date }
                    .partition { it.single }
                listOf(
                    "Albums" to albums,
                    "Singles & EPs" to singles
                ).filter { it.second.isNotEmpty() }.forEach { (title, items) ->
                    item {
                        Heading(title)
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(items) {
                                Box(Modifier.width(156.dp)) {
                                    CardTile(
                                        api,
                                        it.card,
                                        open
                                    )
                                }
                            }
                        }
                    }
                }
                bio?.let { text ->
                    item {
                        Heading("Biography"); Text(
                        text,
                        Modifier.padding(horizontal = 20.dp),
                        color = Color.White.copy(.75f)
                    ); Text(
                        "Wikipedia",
                        Modifier.padding(20.dp, 8.dp),
                        color = Color.White.copy(.4f),
                        fontSize = 12.sp
                    )
                    }
                }
            }
            Row(
                Modifier
                    .statusBarsPadding()
                    .padding(20.dp, 8.dp)
                    .fillMaxWidth(),
                Arrangement.spacedBy(10.dp)
            ) {
                Glass(R.drawable.sf_chevron_left, page) { back?.onBackPressed() }
                Spacer(Modifier.weight(1f))
                GlassPair(page, Color.White.copy(.12f), Color.White, share = {
                    context.startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, name), null
                        )
                    )
                }) {
                    Menu.anchor = 100f; songs.firstOrNull()
                    ?.let { Menu.target = MenuTarget(name, name, songId = it.id) { songs } }
                }
            }
        }
    }
}