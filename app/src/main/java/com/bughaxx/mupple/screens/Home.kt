package com.bughaxx.mupple

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.kyant.backdrop.backdrops.*
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*

@Composable
fun Home(api: Navidrome, open: (Page) -> Unit, play: Play) {
    val played by load(Unit, emptyList()) { api.albumCards("recent") }
    val added by load(Unit, emptyList()) { api.albumCards("newest") }
    val frequent by load(Unit, emptyList()) { api.albumCards("frequent") }
    val starred by load(Unit, emptyList()) { api.albumCards("starred") }
    val rediscover by load(Unit, emptyList()) { api.albumCards("random") }
    val playlists by load(Unit, emptyList()) { api.playlistCards() }
    val artists by load(Unit, emptyList()) {
        val names = api.liked().map { it.artist }.toSet()
        api.artists().filter { it.title in names }
    }
    val sections = listOf("Recently Played" to played, "Recently Added" to added, "Most Played" to frequent,
        "Artists You Like" to artists, "Your Playlists" to playlists, "Albums You Like" to starred, "Rediscover" to rediscover)
    var menu by remember { mutableStateOf(false) }
    val background = Bg
    val panel = Panel
    val content = rememberLayerBackdrop { drawRect(background); drawContent() }
    val flat = rememberCanvasBackdrop { drawRect(background) }
    val surface = if (LocalDark.current) Color(0x99161616) else Color(0xB3FFFFFF)
    BackHandler(menu) { menu = false }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().layerBackdrop(content), contentPadding = PaddingValues(top = 12.dp, bottom = 190.dp)) {
            item {
                Box(Modifier.padding(horizontal = 20.dp)) {
                    Header("Home") {
                        Avatar(api, 46.dp) { Account.visible = true }
                    }
                }
            }
            items(sections.filter { it.second.isNotEmpty() }, key = { it.first }) { (title, cards) ->
                Column(Modifier.padding(top = 16.dp)) {
                    Row(Modifier.clickable { open(Page(title, cards = { cards })) }.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.Rounded.ChevronRight, "See all", tint = Color.Gray)
                    }
                    LazyRow(Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(cards.take(15)) { c ->
                            if (c.round) Box(Modifier.width(120.dp)) { CardTile(api, c, open) }
                            else Tile(api.cover(c.cover), c.title, c.sub, Modifier.width(156.dp), c.target()) { open(c.page) }
                        }
                    }
                }
            }
        }
        if (menu) Box(Modifier.fillMaxSize().clickable(null, null) { menu = false }) {
            Row(Modifier.align(Alignment.TopEnd).padding(top = 80.dp, end = 20.dp).width(220.dp)
                .drawBackdrop(content, { RoundedCornerShape(28.dp) },
                    effects = { vibrancy(); blur(16.dp.toPx()); lens(20.dp.toPx(), 40.dp.toPx()) },
                    onDrawSurface = { drawRect(surface) })
                .clickable { menu = false; Settings.visible = true }.padding(20.dp, 16.dp)) {
                Text("Settings", color = Fg, fontSize = 17.sp)
            }
        }
    }
}