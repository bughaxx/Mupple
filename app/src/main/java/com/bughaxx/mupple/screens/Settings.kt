package com.bughaxx.mupple

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.kyant.backdrop.backdrops.*
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.catalog.components.LiquidToggle
import kotlinx.coroutines.launch

val LocalDark = staticCompositionLocalOf { true }
val Fg: Color @Composable get() = if (LocalDark.current) Color.White else Color.Black
val Bg: Color @Composable get() = if (LocalDark.current) Color.Black else Color.White
val Panel: Color @Composable get() = if (LocalDark.current) Color(0xFF222224) else Color(0xFFEDEDF0)

object Settings {
    private var prefs: SharedPreferences? = null
    var visible by mutableStateOf(false)
    var theme by mutableIntStateOf(0)
        private set
    var collapse by mutableStateOf(true)
        private set
    var onlineLyrics by mutableStateOf(true)
        private set
    var scrobble by mutableStateOf(true)
        private set
    private val flags = mutableStateMapOf<String, Boolean>()

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        theme = p.getInt("theme", 0)
        collapse = p.getBoolean("collapse", true)
        onlineLyrics = p.getBoolean("lyrics", true)
        scrobble = p.getBoolean("scrobble", true)
    }
    fun flag(key: String, default: Boolean) = flags[key] ?: prefs?.getBoolean(key, default) ?: default
    fun chooseFlag(key: String, v: Boolean) { flags[key] = v; prefs?.edit()?.putBoolean(key, v)?.apply() }
    fun chooseTheme(v: Int) { theme = v; prefs?.edit()?.putInt("theme", v)?.apply() }
    fun chooseCollapse(v: Boolean) { collapse = v; prefs?.edit()?.putBoolean("collapse", v)?.apply() }
    fun chooseLyrics(v: Boolean) { onlineLyrics = v; prefs?.edit()?.putBoolean("lyrics", v)?.apply() }
    fun chooseScrobble(v: Boolean) { scrobble = v; prefs?.edit()?.putBoolean("scrobble", v)?.apply() }
}

@Composable
fun SettingsScreen(api: Navidrome) {
    val scope = rememberCoroutineScope()
    val background = if (LocalDark.current) Color.Black else Color(0xFFDFE0E8)
    val card = if (LocalDark.current) Color(0xFF1C1C1E) else Color(0xFFEDEEF4)
    val toggles = rememberCanvasBackdrop { drawRect(card) }
    val content = rememberLayerBackdrop { drawRect(background); drawContent() }

    @Composable
    fun Title(text: String) = Text(text, Modifier.padding(20.dp, 26.dp, 20.dp, 8.dp), color = Color.Gray, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    @Composable
    fun Note(text: String) = Text(text, Modifier.padding(20.dp, 8.dp, 20.dp, 0.dp), color = Color.Gray, fontSize = 12.sp, lineHeight = 16.sp)
    @Composable
    fun Block(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(card), content = content)
    @Composable
    fun Line(label: String, value: String = "", icon: Int? = null, color: Color = Fg, chevron: Boolean = true, click: () -> Unit = {}) =
        Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 20.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Box(Modifier.padding(end = 14.dp).size(30.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF8E8E93)), Alignment.Center) { SfIcon(icon, null, 18.dp) }
            Text(label, Modifier.weight(1f), color = color, fontSize = 16.sp)
            Text(value, Modifier.padding(end = 8.dp), color = Color.Gray, fontSize = 15.sp)
            if (chevron) SfIcon(R.drawable.sf_chevron_right, null, 12.dp, Color.Gray)
        }
    @Composable
    fun Toggle(label: String, value: () -> Boolean, change: (Boolean) -> Unit) =
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontSize = 16.sp)
            LiquidToggle(value, change, toggles)
        }
    @Composable
    fun Flag(label: String, default: Boolean) = Toggle(label, { Settings.flag(label, default) }) { Settings.chooseFlag(label, it) }

    CompositionLocalProvider(LocalContentColor provides Fg) {
        Box(Modifier.fillMaxSize().background(background).clickable(null, null) { }) {
            Column(Modifier.fillMaxSize().layerBackdrop(content).verticalScroll(rememberScrollState()).safeDrawingPadding().padding(start = 16.dp, end = 16.dp, top = 56.dp, bottom = 40.dp)) {
                Title("Allow Music to Access")
                Block {
                    Line("Apple Intelligence & Siri", icon = R.drawable.sf_sparkles)
                    Line("Search", icon = R.drawable.sf_magnifyingglass)
                    Line("Notifications", "Off", R.drawable.sf_music_note)
                    Flag("Cellular Data", true)
                }
                Note("Use cellular data for streaming, updating your library, and loading artwork.")
                Title("Library")
                Block { Flag("Add Playlist Songs", false); Flag("Add Favorite Songs", true) }
                Note("Add songs to your library when you add them to your playlists or you favorite them.")
                Spacer(Modifier.height(24.dp))
                Block {
                    Toggle("Sync Library", { Settings.flag("sync", true) }) {
                        Settings.chooseFlag("sync", it)
                        if (it && Sources.server) scope.launch { Store.sync(api, true) }
                    }
                }
                Note(if (Sources.server) Store.status else "Enable Navidrome to sync your library.")
                Spacer(Modifier.height(24.dp))
                Block { Line("Transfer Music from Other Services", color = Color(0xFF6B6BE8), chevron = false) }
                Note("Add music and playlists saved in other music services to your Mupple library.")
                Title("Audio")
                Block {
                    Line("Dolby Atmos", "Automatic")
                    Line("Audio Quality")
                    Line("EQ", "Off")
                    Flag("Sound Check", true)
                    Line("Song Transitions", if (QueueState.fade) "Fade" else "Off") { QueueState.fade = !QueueState.fade }
                }
                Title("Downloads")
                Block { Line("Downloaded Music", "Zero KB", chevron = false); Line("Optimize Storage", "Off"); Flag("Download over Cellular", false) }
                Title("Appearance")
                Block { Line("Theme", listOf("Auto", "Light", "Dark")[Settings.theme]) { Settings.chooseTheme((Settings.theme + 1) % 3) } }
                Title("Playback and interface")
                Block {
                    Toggle("Collapse bar on scroll", { Settings.collapse }, Settings::chooseCollapse)
                    Toggle("Search lyrics online", { Settings.onlineLyrics }, Settings::chooseLyrics)
                    Toggle("Report plays to Navidrome", { Settings.scrobble }, Settings::chooseScrobble)
                }
                Title("Sources")
                SourceToggles(toggles)
                if (Sources.server) ServerFields(api)
            }
            Box(Modifier.fillMaxWidth().safeDrawingPadding().padding(16.dp, 8.dp)) {
                LiquidButton({ Settings.visible = false }, content, Modifier.size(52.dp), surfaceColor = card.copy(.6f)) { SfIcon(R.drawable.sf_chevron_left, "Back", 20.dp, Fg) }
                Text("Music", Modifier.align(Alignment.Center), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}