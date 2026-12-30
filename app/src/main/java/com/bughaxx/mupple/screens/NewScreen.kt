package com.bughaxx.mupple

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import org.json.JSONObject

private class NewAlbum(
    val card: Card,
    val explicit: Boolean,
    val created: String,
    val caption: String
)

private class Feed(
    val albums: List<NewAlbum> = emptyList(),
    val songs: List<Pair<Song, Boolean>> = emptyList(),
    val released: List<Card> = emptyList()
)

private suspend fun feed(api: Navidrome): Feed {
    if (!Sources.server) {
        val cards = api.albumCards("newest").take(30)
        val songs = cards.take(8).flatMap { c -> c.page.load().take(2) }.map { it to false }
        return Feed(cards.map { NewAlbum(it, false, "", "Recently added to this device") }, songs)
    }
    val raw =
        api.get("getAlbumList2", "type" to "newest", "size" to "60").getJSONObject("albumList2")
            .list("album")
    val albums = raw.map { a ->
        val caption = listOfNotNull(
            a.optString("genre").ifEmpty { null },
            a.optInt("year").takeIf { it > 0 }?.toString(),
            "${a.optInt("songCount")} songs"
        ).joinToString(" · ")
        NewAlbum(
            api.albumCard(a),
            a.optString("explicitStatus") == "explicit",
            a.optString("created"),
            caption
        )
    }
    val songs = raw.take(8).flatMap { a ->
        api.get("getAlbum", "id" to a.getString("id")).getJSONObject("album").list("song")
            .sortedByDescending { it.optInt("playCount") }.take(2)
            .map { s: JSONObject ->
                Song(
                    s.getString("id"),
                    s.optString("title"),
                    s.optString("artist"),
                    s.optString("coverArt"),
                    duration = s.optInt("duration"),
                    year = s.optInt("year"),
                    suffix = s.optString("suffix")
                ) to (s.optString("explicitStatus") == "explicit")
            }
    }
    return Feed(albums, songs, api.newReleases(365).take(20))
}

@Composable
private fun Title(text: String, explicit: Boolean, modifier: Modifier = Modifier, size: Int = 15) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            Modifier.weight(1f, false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = size.sp
        )
        if (explicit) Box(
            Modifier
                .padding(start = 5.dp)
                .size(13.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.Gray), Alignment.Center
        ) {
            Text("E", color = Bg, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold)
        }
    }

@Composable
private fun Heading(text: String, click: () -> Unit) =
    Row(
        Modifier
            .clickable(onClick = click)
            .padding(20.dp, 24.dp, 20.dp, 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        SfIcon(R.drawable.sf_chevron_right, null, 14.dp, Color.Gray)
    }

@Composable
private fun Covers(api: Navidrome, releases: List<NewAlbum>, open: (Page) -> Unit) =
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(releases) { r ->
            Column(Modifier
                .width(172.dp)
                .holdable(r.card.target()) { open(r.card.page) }) {
                AsyncImage(
                    api.cover(r.card.cover),
                    null,
                    Modifier
                        .size(172.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop
                )
                Title(r.card.title, r.explicit, Modifier.padding(top = 6.dp), 14)
                Text(r.card.sub, color = Color.Gray, maxLines = 1, fontSize = 13.sp)
            }
        }
    }

@Composable
fun NewScreen(api: Navidrome, open: (Page) -> Unit, play: Play) {
    val data by load(Sources.server, Feed()) { feed(api) }
    val songs = data.songs.map { it.first }
    val weekAgo = java.time.Instant.now().minusSeconds(7L * 86400).toString()
    val week = data.albums.filter { it.created >= weekAgo }.ifEmpty { data.albums.take(12) }
    val divider = Panel

    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 190.dp)) {
        item {
            Row(Modifier.padding(20.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("New", Modifier.weight(1f), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Avatar(api, 46.dp) { Account.visible = true }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(data.albums.take(6)) { r ->
                    Column(
                        Modifier
                            .fillParentMaxWidth(.9f)
                            .holdable(r.card.target()) { open(r.card.page) }) {
                        Text(
                            "NEW ALBUM",
                            color = Color.Gray,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Title(r.card.title, r.explicit, size = 18)
                        Text(r.card.sub, color = Color.Gray, fontSize = 18.sp, maxLines = 1)
                        Box(
                            Modifier
                                .padding(top = 8.dp)
                                .fillMaxWidth()
                                .aspectRatio(1.5f)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            AsyncImage(
                                api.cover(r.card.cover),
                                null,
                                Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            .55f to Color.Transparent,
                                            1f to Color.Black.copy(.7f)
                                        )
                                    )
                            )
                            Text(
                                r.caption,
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(12.dp)
                                    .padding(end = 76.dp),
                                color = Color.White,
                                fontSize = 13.sp,
                                maxLines = 2
                            )
                            AsyncImage(
                                api.cover(r.card.cover),
                                null,
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(5.dp))
                            )
                        }
                    }
                }
            }
        }
        if (songs.isNotEmpty()) item {
            Heading("Best New Songs") { open(Page("Best New Songs") { songs }) }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(data.songs.chunked(4)) { column ->
                    Column(Modifier.fillParentMaxWidth(.88f)) {
                        column.forEach { (s, explicit) ->
                            val target = MenuTarget(s.title, s.artist, songId = s.id) { listOf(s) }
                            Row(
                                Modifier
                                    .height(56.dp)
                                    .holdable(target) { play(songs, songs.indexOf(s), false) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    api.cover(s.cover),
                                    null,
                                    Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                )
                                Column(Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp)) {
                                    Title(s.title, explicit)
                                    Text(
                                        s.artist,
                                        color = Color.Gray,
                                        maxLines = 1,
                                        fontSize = 13.sp
                                    )
                                    MoreButton(target, Fg)
                                }
                            }
                            HorizontalDivider(Modifier.padding(start = 58.dp), color = divider)
                        }
                    }
                }
            }
        }
        if (week.isNotEmpty()) item {
            Heading("New This Week") {
                open(
                    Page(
                        "New This Week",
                        cards = { week.map { it.card } })
                )
            }
            Covers(api, week, open)
        }
        if (data.released.isNotEmpty()) item {
            Heading("Recent Releases") { open(Page("Recent Releases", cards = { data.released })) }
            Covers(api, data.released.map { NewAlbum(it, false, "", "") }, open)
        }
    }
}