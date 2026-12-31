package com.bughaxx.mupple

import android.content.Context
import coil.imageLoader
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import android.widget.Toast
import android.content.Intent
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
    private val numbers = mutableStateMapOf<String, Int>()
    private var app: Context? = null
    var page by mutableStateOf("main")

    fun open(target: String) { page = target; visible = true }
    fun num(key: String, default: Int) = numbers[key] ?: prefs?.getInt(key, default) ?: default
    fun chooseNum(key: String, v: Int) { numbers[key] = v; prefs?.edit()?.putInt(key, v)?.apply() }
    fun streamLimit(): List<Pair<String, String>> {
        if (flag("bitperfect", false)) return emptyList()
        val network = app?.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return emptyList()
        val max = num(if (network.isActiveNetworkMetered) "maxData" else "maxWifi", 0)
        return if (max > 0) listOf("maxBitRate" to "$max") else emptyList()
    }

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        app = context.applicationContext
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

private val titles = mapOf("main" to "Music", "sources" to "Sources & Server", "library" to "Library", "playback" to "Playback",
    "transitions" to "Transitions", "quality" to "Audio Quality", "output" to "Output", "downloads" to "Downloads", "cache" to "Cache",
    "appearance" to "Appearance", "lyrics" to "Lyrics", "notifications" to "Notifications", "privacy" to "Privacy & Access", "device" to "Audio Capabilities")

@OptIn(coil.annotation.ExperimentalCoilApi::class)
@Composable
fun SettingsScreen(api: Navidrome) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val background = if (LocalDark.current) Color.Black else Color(0xFFDFE0E8)
    val card = if (LocalDark.current) Color(0xFF1C1C1E) else Color(0xFFEDEEF4)
    val toggles = rememberCanvasBackdrop { drawRect(card) }
    val content = rememberLayerBackdrop { drawRect(background); drawContent() }
    val page = Settings.page
    fun back() { if (page == "main") Settings.visible = false else Settings.page = "main" }
    BackHandler(page != "main") { back() }
    fun system(intent: Intent) {
        try { context.startActivity(intent) } catch (e: android.content.ActivityNotFoundException) { Toast.makeText(context, "Not available on this phone", Toast.LENGTH_SHORT).show() }
    }

    @Composable
    fun Block(body: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(card), content = body)
    @Composable
    fun Note(text: String) = Text(text, Modifier.padding(20.dp, 8.dp, 20.dp, 0.dp), color = Color.Gray, fontSize = 12.sp, lineHeight = 16.sp)
    @Composable
    fun Line(label: String, value: String = "", color: Color = Fg, chevron: Boolean = true, click: (() -> Unit)? = null) =
        Row(Modifier.fillMaxWidth().clickable(click != null) { click?.invoke() }.padding(horizontal = 20.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = color, fontSize = 16.sp)
            Text(value, Modifier.padding(end = 8.dp).widthIn(max = 180.dp), color = Color.Gray, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (chevron && click != null) SfIcon(R.drawable.sf_chevron_right, null, 12.dp, Color.Gray)
        }
    @Composable
    fun Soon(vararg labels: String) = Block { labels.forEach { Line(it, "Soon", Color.Gray) } }
    @Composable
    fun Toggle(label: String, value: () -> Boolean, change: (Boolean) -> Unit) =
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontSize = 16.sp)
            LiquidToggle(value, change, toggles)
        }
    @Composable
    fun Flag(label: String, key: String, default: Boolean, also: (Boolean) -> Unit = {}) =
        Toggle(label, { Settings.flag(key, default) }) { Settings.chooseFlag(key, it); also(it) }
    @Composable
    fun Bitrate(label: String, key: String) {
        val value = Settings.num(key, 0)
        val options = listOf(0, 320, 192, 128)
        Line(label, if (value == 0) "Original" else "$value kbps") { Settings.chooseNum(key, options[(options.indexOf(value) + 1) % options.size]) }
    }
    @Composable
    fun Go(target: String, value: String = "") = Line(titles.getValue(target), value) { Settings.page = target }

    CompositionLocalProvider(LocalContentColor provides Fg) {
        Box(Modifier.fillMaxSize().background(background).clickable(null, null) { }) {
            key(page) {
                Column(Modifier.fillMaxSize().layerBackdrop(content).verticalScroll(rememberScrollState()).safeDrawingPadding().padding(start = 16.dp, end = 16.dp, top = 56.dp, bottom = 40.dp)) {
                    when (page) {
                        "main" -> {
                            Block { Go("sources"); Go("library") }
                            Block { Go("playback"); Go("transitions"); Go("quality"); Go("output"); Go("downloads"); Go("cache") }
                            Block { Go("appearance", listOf("Auto", "Light", "Dark")[Settings.theme]); Go("lyrics"); Go("notifications"); Go("privacy") }
                            Note("Mupple ${context.packageManager.getPackageInfo(context.packageName, 0).versionName}")
                        }
                        "sources" -> {
                            Spacer(Modifier.height(20.dp))
                            SourceToggles(toggles)
                            if (Sources.server) {
                                ServerFields(api)
                                Block { Toggle("Report plays to Navidrome", { Settings.scrobble }, Settings::chooseScrobble) }
                            }
                            Block { Line("Reset Mupple", color = Red, chevron = false) {
                                api.logout(); Store.clear(); Sources.reset(); Settings.visible = false; (context as? android.app.Activity)?.recreate()
                            } }
                            Note("Signs out and returns to the welcome screen.")
                        }
                        "library" -> {
                            Block {
                                Line("Albums", "${Store.albums.size}")
                                Line("Songs", "${Store.songs.values.sumOf { it.size }}")
                                Line("Status", if (Store.syncing) "Syncing…" else "")
                                Text(Store.status, Modifier.padding(20.dp, 0.dp, 20.dp, 16.dp), color = Color.Gray, fontSize = 13.sp)
                                if (Store.syncing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp, 0.dp, 20.dp, 16.dp), color = Red)
                            }
                            Spacer(Modifier.height(12.dp))
                            LiquidButton({ if (Sources.server && !Store.syncing) scope.launch { Store.sync(api, true) } }, toggles, Modifier.fillMaxWidth(), tint = Red) {
                                Text("Resync Library", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        "playback" -> Block {
                            Flag("AutoPlay similar music", "autoplay", false) { QueueState.autoplay = it }
                            Flag("Play when headphones connect", "headphones", false)
                            Flag("Stop Repeat One on skip", "stopRepeat", true)
                        }
                        "transitions" -> {
                            Block { Flag("Fade between songs", "fade", false) { QueueState.fade = it } }
                            Soon("Crossfade", "AI DJ Mix")
                        }
                        "quality" -> {
                            val on = BitPerfect.enabled
                            Note("AUDIO ENGINE")
                            Block {
                                Flag("Bit-Perfect Output", "bitperfect", false) { if (it) QueueState.fade = false }
                                Line("Status", if (on) BitPerfect.status else "Off")
                                Line("USB DAC", BitPerfect.dac(context)?.productName?.toString() ?: "None")
                                Line("Sample rate & bit depth", if (on) "Automatic" else "Android mixer")
                            }
                            Note(if (on) BitPerfect.detail + " Restart Mupple after switching this on." else "Sends the decoded samples to a USB DAC without mixing or resampling.")
                            Block { Bitrate("Max bitrate on Wi-Fi", "maxWifi"); Bitrate("Max bitrate on mobile data", "maxData") }
                            Note("Bitrate limits are ignored in bit-perfect mode.")
                            Note("AUDIO PROCESSING")
                            Block {
                                Line("Equalizer (system)", if (on) "Off" else "Open") { if (!BitPerfect.enabled) system(Intent("android.media.action.DISPLAY_AUDIO_EFFECT_CONTROL_PANEL").putExtra("android.media.extra.PACKAGE_NAME", context.packageName).putExtra("android.media.extra.AUDIO_SESSION", 0)) }
                                Line("Fade", if (QueueState.fade) "On" else "Off")
                                listOf("ReplayGain", "Crossfade", "Crossfeed", "Volume Normalization", "Upsampling", "DSP Effects").forEach { Line(it, "Off", Color.Gray) }
                            }
                            Block { Flag("24-bit output", "float", true); Flag("Lossless & Dolby badges", "badges", true) }
                            Block { Go("device") }
                        }
                        "output" -> {
                            val prefs = remember { context.getSharedPreferences("cast", Context.MODE_PRIVATE) }
                            var manual by remember { mutableStateOf(prefs.getString("manual", "")!!) }
                            Block { Line("Phone, Bluetooth & Cast") { system(Intent("com.android.settings.panel.action.MEDIA_OUTPUT").putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName)) } }
                            OutlinedTextField(manual, { manual = it; prefs.edit().putString("manual", it.trim()).apply() }, Modifier.padding(top = 20.dp).fillMaxWidth(), label = { Text("UPnP address (IP or URL)") }, singleLine = true)
                            Note("Used when your UPnP player is not found automatically, for example over Tailscale.")
                        }
                        "downloads" -> Soon("Download music", "Auto-download favorites & playlists", "Wi-Fi only", "Storage limit", "Remove unplayed downloads")
                        "cache" -> {
                            val disk = context.imageLoader.diskCache
                            var size by remember { mutableLongStateOf(disk?.size ?: 0L) }
                            Block {
                                Line("Cover art", "${size / 1_048_576} MB")
                                Line("Clear cover cache", color = Red, chevron = false) { disk?.clear(); context.imageLoader.memoryCache?.clear(); size = 0 }
                            }
                        }
                        "appearance" -> {
                            Block {
                                Line("Theme", listOf("Auto", "Light", "Dark")[Settings.theme]) { Settings.chooseTheme((Settings.theme + 1) % 3) }
                                Toggle("Collapse bar on scroll", { Settings.collapse }, Settings::chooseCollapse)
                            }
                            Soon("Player style", "Animations", "Animated covers")
                        }
                        "lyrics" -> {
                            Block { Toggle("Search lyrics online", { Settings.onlineLyrics }, Settings::chooseLyrics) }
                            Soon("Word-by-word style", "Text size & alignment")
                        }
                        "notifications" -> {
                            Block { Line("Android notification settings") { system(Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", context.packageName)) } }
                            Soon("New music alerts")
                        }
                        "privacy" -> Block {
                            Line("Clear search history", chevron = false) { context.getSharedPreferences("search", Context.MODE_PRIVATE).edit().clear().apply(); Toast.makeText(context, "Cleared", Toast.LENGTH_SHORT).show() }
                            Line("Reset recommendations", chevron = false) { context.getSharedPreferences("home", Context.MODE_PRIVATE).edit().clear().apply(); Toast.makeText(context, "Reset", Toast.LENGTH_SHORT).show() }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().safeDrawingPadding().padding(16.dp, 8.dp)) {
                LiquidButton({ back() }, content, Modifier.size(52.dp), surfaceColor = card.copy(.6f)) { SfIcon(R.drawable.sf_chevron_left, "Back", 20.dp, Fg) }
                Text(titles.getValue(page), Modifier.align(Alignment.Center), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}