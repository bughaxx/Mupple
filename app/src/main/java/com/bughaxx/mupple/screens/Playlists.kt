package com.bughaxx.mupple

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.kyant.backdrop.backdrops.*
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import kotlinx.coroutines.launch
import org.json.JSONObject

private class Entry(val id: String, val name: String, val owner: String, val cover: String)

fun playlistsPage(folder: String = "") = Page(folder.ifEmpty { "Playlists" }, albumId = "playlists:$folder")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistsScreen(api: Navidrome, folder: String, open: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val prefs = remember { context.getSharedPreferences("playlists", Context.MODE_PRIVATE) }
    var folders by remember { mutableStateOf(JSONObject(prefs.getString("folders", "{}")!!)) }
    var stars by remember { mutableStateOf(prefs.getStringSet("stars", emptySet())!!.toSet()) }
    var version by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<Entry?>(null) }
    var query by remember { mutableStateOf("") }
    val lists by load(version, emptyList<Entry>()) {
        if (!Sources.server) emptyList()
        else api.get("getPlaylists").getJSONObject("playlists").list("playlist")
            .map { Entry(it.getString("id"), it.optString("name"), it.optString("owner"), it.optString("coverArt")) }
    }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { query = it }
    }
    val background = Bg
    val panel = Panel
    val surface = if (LocalDark.current) Color(0xCC1C1C1E) else Color(0xCCFFFFFF)
    val content = rememberLayerBackdrop { drawRect(background); drawContent() }
    val names = folders.keys().asSequence().toList().sorted()
    fun ids(f: String) = folders.optJSONArray(f)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
    fun saveFolders(next: JSONObject) { folders = next; prefs.edit().putString("folders", next.toString()).apply() }
    fun move(id: String, target: String) {
        val next = JSONObject()
        names.forEach { f -> next.put(f, org.json.JSONArray(ids(f) - id + if (f == target) listOf(id) else emptyList())) }
        saveFolders(next)
    }
    val shown = lists.filter { if (folder.isEmpty()) names.none { f -> it.id in ids(f) } else it.id in ids(folder) }
        .filter { it.name.contains(query, true) }
    BackHandler(menu) { menu = false }

    @Composable
    fun Line(title: String, sub: String, star: Boolean, hold: (() -> Unit)?, click: () -> Unit, art: @Composable BoxScope.() -> Unit) {
        Row(Modifier.fillMaxWidth().combinedClickable(onClick = click, onLongClick = hold).padding(end = 16.dp).height(76.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(20.dp), Alignment.Center) { if (star) SfIcon(R.drawable.sf_star_fill, "Favorite", 8.dp, Color(0xFFFFC400)) }
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(panel), Alignment.Center, content = art)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(title, maxLines = 1, fontSize = 17.sp)
                if (sub.isNotEmpty()) Text(sub, color = Color.Gray, maxLines = 1, fontSize = 14.sp)
            }
            SfIcon(R.drawable.sf_chevron_right, null, 12.dp, Color.Gray)
        }
        HorizontalDivider(Modifier.padding(start = 98.dp), color = panel)
    }

    Box(Modifier.fillMaxSize().background(background)) {
        LazyColumn(Modifier.fillMaxSize().layerBackdrop(content).statusBarsPadding(), contentPadding = PaddingValues(top = 72.dp, bottom = 190.dp)) {
            item {
                Text(folder.ifEmpty { "Playlists" }, Modifier.padding(horizontal = 20.dp), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(20.dp, 10.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(panel).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SfIcon(R.drawable.sf_magnifyingglass, null, 17.dp, Color.Gray)
                    Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        if (query.isEmpty()) Text("Search Playlists", color = Color.Gray)
                        BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(color = Fg, fontFamily = Inter, fontSize = 16.sp), cursorBrush = SolidColor(Red))
                    }
                    Icon(painterResource(R.drawable.sf_music_microphone), "Voice search", Modifier.size(18.dp).clickable {
                        try { voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }
                        catch (e: android.content.ActivityNotFoundException) { }
                    }, Color.Gray)
                }
            }
            if (folder.isEmpty()) {
                item {
                    Line("Favorite Songs", "", true, null, { open(Page("Favorite Songs") { api.liked() }) }) { SfIcon(R.drawable.sf_star_fill, null, 32.dp, Red) }
                }
                items(names.filter { it.contains(query, true) }) { f ->
                    val covers = lists.filter { it.id in ids(f) }.take(4)
                    Line(f, "${ids(f).size} Playlists", false, { saveFolders(JSONObject(folders.toString()).apply { remove(f) }) }, { open(playlistsPage(f)) }) {
                        if (covers.isEmpty()) SfIcon(R.drawable.sf_folder, null, 28.dp, Color.Gray)
                        else Column(Modifier.padding(5.dp)) {
                            covers.chunked(2).forEach { pair -> Row { pair.forEach { AsyncImage(api.cover(it.cover), null, Modifier.padding(1.dp).size(25.dp)) } } }
                        }
                    }
                }
            }
            items(shown, key = { it.id }) { p ->
                Line(p.name, p.owner, p.id in stars, { chosen = p }, { open(Page(p.name) { api.playlist(p.id) }) }) {
                    AsyncImage(if (p.cover.isEmpty()) null else api.cover(p.cover), null, Modifier.fillMaxSize())
                }
            }
        }
        Row(Modifier.statusBarsPadding().padding(16.dp, 8.dp).fillMaxWidth()) {
            LiquidButton({ back?.onBackPressed() }, content, Modifier.size(52.dp), surfaceColor = surface) { SfIcon(R.drawable.sf_chevron_left, "Back", 20.dp, Fg) }
            Spacer(Modifier.weight(1f))
            LiquidButton({ menu = !menu }, content, Modifier.size(52.dp), surfaceColor = surface) { SfIcon(R.drawable.sf_ellipsis, "More", 20.dp, Fg) }
        }
        if (menu) Box(Modifier.fillMaxSize().clickable(null, null) { menu = false }) {
            Column(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 8.dp, end = 16.dp).width(260.dp)
                .drawBackdrop(content, { RoundedCornerShape(28.dp) }, effects = { vibrancy(); blur(16.dp.toPx()); lens(20.dp.toPx(), 40.dp.toPx()) }, onDrawSurface = { drawRect(surface) })
                .padding(vertical = 8.dp)) {
                listOf(Triple("playlist", "Create New Playlist", R.drawable.sf_text_badge_plus), Triple("folder", "Create New Folder", R.drawable.sf_folder)).forEach { (kind, label, icon) ->
                    Row(Modifier.fillMaxWidth().clickable { menu = false; name = ""; creating = kind }.padding(20.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        SfIcon(icon, null, 20.dp, Fg)
                        Text(label, Modifier.padding(start = 14.dp), fontSize = 16.sp)
                    }
                }
            }
        }
    }
    creating?.let { kind ->
        AlertDialog({ creating = null }, title = { Text("New $kind") }, text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton({
                creating = null
                val value = name.trim()
                if (value.isNotEmpty()) {
                    if (kind == "folder") { if (!folders.has(value)) saveFolders(JSONObject(folders.toString()).put(value, org.json.JSONArray())) }
                    else scope.launch { try { api.createPlaylist(value); version++ } catch (e: Exception) { } }
                }
            }) { Text("Create") } })
    }
    chosen?.let { p ->
        AlertDialog({ chosen = null }, title = { Text(p.name) }, confirmButton = { TextButton({ chosen = null }) { Text("Done") } }, text = {
            Column {
                TextButton({
                    stars = if (p.id in stars) stars - p.id else stars + p.id
                    prefs.edit().putStringSet("stars", stars).apply()
                    chosen = null
                }) { Text(if (p.id in stars) "Remove from Favorites" else "Add to Favorites") }
                names.forEach { f -> TextButton({ move(p.id, f); chosen = null }) { Text("Move to $f") } }
                TextButton({ move(p.id, ""); chosen = null }) { Text("Remove from folder") }
            }
        })
    }
}