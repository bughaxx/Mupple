package com.bughaxx.mupple

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import kotlinx.coroutines.launch

@Composable
fun ServerFields(api: Navidrome) {
    var logged by remember { mutableStateOf(api.loggedIn) }
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val background = Bg
    val backdrop = rememberCanvasBackdrop { drawRect(background) }
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        if (!logged) {
            OutlinedTextField(server, { server = it }, Modifier.fillMaxWidth(), label = { Text("Server address") }, singleLine = true)
            OutlinedTextField(user, { user = it }, Modifier.fillMaxWidth(), label = { Text("Username") }, singleLine = true)
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            if (error.isNotEmpty()) Text(error, color = Red)
        } else Text("Signed in as ${api.user}", color = Color.Gray)
        LiquidButton({
            if (logged) { api.logout(); Store.clear(); logged = false }
            else scope.launch { try { api.login(server, user, password); logged = true; error = "" } catch (e: Exception) { error = e.message ?: "Connection failed" } }
        }, backdrop, Modifier.fillMaxWidth(), tint = Red) { Text(if (logged) "Log out" else "Connect", color = Color.White, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
fun Recommendations(api: Navidrome, open: (Page) -> Unit) {
    val genres by load(Unit, emptyList<Pair<String, String>>()) {
        api.get("getGenres").getJSONObject("genres").list("genre").sortedByDescending { it.optInt("albumCount") }.take(12).map { g ->
            val name = g.optString("value")
            val album = api.get("getAlbumList2", "type" to "byGenre", "genre" to name, "size" to "1").getJSONObject("albumList2").list("album").firstOrNull()
            name to album?.optString("coverArt").orEmpty()
        }
    }
    val colors = listOf(0xFFEC4899, 0xFFF59E0B, 0xFF16A34A, 0xFF7C3AED, 0xFF0891B2, 0xFFEAB308)
    Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
        genres.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEachIndexed { i, (name, cover) ->
                    val color = Color(colors[(row * 2 + i) % colors.size])
                    Box(Modifier.weight(1f).height(110.dp).clip(RoundedCornerShape(12.dp)).background(color).clickable { open(Page(name) { api.genre(name) }) }) {
                        if (cover.isNotEmpty()) AsyncImage(api.cover(cover), null, Modifier.fillMaxSize().alpha(.4f), contentScale = ContentScale.Crop)
                        Text(name, Modifier.align(Alignment.BottomStart).padding(10.dp), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}