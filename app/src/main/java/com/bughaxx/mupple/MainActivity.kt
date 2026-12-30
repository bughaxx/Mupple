@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.bughaxx.mupple

import android.annotation.SuppressLint
import android.content.ComponentName
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.media3.common.*
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.catalog.components.LiquidBottomTab
import com.kyant.backdrop.catalog.components.LiquidBottomTabs
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.*
import kotlinx.coroutines.launch

val Accent = Color(0xFFFF2D55)

class MainActivity : ComponentActivity() {
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: android.view.KeyEvent) = castKey(event) || super.dispatchKeyEvent(event)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val api = Navidrome(applicationContext)
        Settings.init(this)
        Store.init(this)
        coil.Coil.setImageLoader(
            coil.Coil.imageLoader(this).newBuilder().error(R.drawable.ic_cover_placeholder)
                .fallback(R.drawable.ic_cover_placeholder).build()
        )
        setContent {
            val dark = when (Settings.theme) {
                1 -> false; 2 -> true; else -> isSystemInDarkTheme()
            }
            val colors = if (dark) darkColorScheme(
                primary = Accent,
                background = Color.Black,
                surface = Color.Black
            )
            else lightColorScheme(primary = Accent, background = Color.White, surface = Color.White)
            CompositionLocalProvider(LocalDark provides dark) {
                MaterialTheme(colors, typography = AppTypography) {
                    Surface(Modifier.fillMaxSize()) {
                        var ready by remember { mutableStateOf(api.loggedIn || Sources.done) }
                        if (ready) App(api) else Setup(api) { ready = true }
                    }
                }
            }
        }
        if (savedInstanceState == null && intent.getBooleanExtra("player", false)) Sheet.open = true
    }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("player", false)) Sheet.open = true
    }
}

@Composable
fun Title(text: String) = Text(text, fontSize = 38.sp, fontWeight = FontWeight.Bold)

@Composable
fun App(api: Navidrome) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<MediaController?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var liked by Favorites::ids
    DisposableEffect(Unit) {
        val future = MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, PlaybackService::class.java))
        ).buildAsync()
        future.addListener({
            if (!future.isCancelled) future.get().also { p ->
                player = p
                p.addListener(object : Player.Listener {
                    override fun onEvents(pl: Player, events: Player.Events) {
                        tick++
                    }
                })
            }
        }, androidx.core.content.ContextCompat.getMainExecutor(context))
        onDispose { MediaController.releaseFuture(future) }
    }
    LaunchedEffect(Unit) {
        try {
            liked = api.liked().map { it.id }.toSet()
        } catch (e: Exception) {
        }
    }

    fun play(songs: List<Song>, index: Int, shuffle: Boolean) {
        val p = player ?: return
        if (songs.isEmpty()) return
        p.shuffleModeEnabled = false
        QueueState.shuffled = shuffle
        p.setMediaItems(
            (if (shuffle) songs.shuffled() else songs).map { api.mediaItem(it) },
            if (shuffle) 0 else index,
            0
        )
        p.prepare(); p.play()
    }

    fun like(id: String) {
        val on = id !in liked
        scope.launch {
            try {
                api.star(id, on); liked = if (on) liked + id else liked - id
            } catch (e: Exception) {
            }
        }
    }

    val background = Bg
    val dark = LocalDark.current
    val view = androidx.compose.ui.platform.LocalView.current
    var tab by remember { mutableIntStateOf(0) }
    val stack = remember { mutableStateListOf<Page>() }
    val page = stack.lastOrNull()
    var expanded by Sheet::open
    var query by remember { mutableStateOf("") }
    var collapsed by remember { mutableStateOf(false) }
    LaunchedEffect(Nav.artist) {
        Nav.artist?.let {
            stack.add(Page(it, artist = it))
            expanded = false
            Nav.artist = null
        }
    }
    LaunchedEffect(Menu.go) { Menu.go?.let { stack.add(it); expanded = false; Menu.go = null } }
    LaunchedEffect(Account.history) {
        if (Account.history) { stack.add(Page("Listening History", cards = { api.albumCards("recent") })); Account.history = false }
    }
    LaunchedEffect(tab, page) { collapsed = false }
    // Scrolling down the page collapses the bar, scrolling back up restores it.
    val scroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -6 && Settings.collapse) collapsed =
                    true else if (available.y > 6) collapsed = false
                return Offset.Zero
            }
        }
    }
    val glass = rememberLayerBackdrop { drawRect(background); drawContent() }
    val item = remember(tick, player) { player?.currentMediaItem }
    val playing = remember(tick, player) { if (Cast.device != null) player?.playWhenReady == true else player?.isPlaying == true }
    BackHandler(expanded || stack.isNotEmpty() || tab != 0) {
        if (expanded) expanded = false
        else if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        else tab = 0
    }
    SideEffect {
        (view.context as? android.app.Activity)?.window?.let { window ->
            val bars = androidx.core.view.WindowCompat.getInsetsController(window, view)
            bars.isAppearanceLightStatusBars = !dark && !expanded
            bars.isAppearanceLightNavigationBars = !dark && !expanded
        }
    }
    LaunchedEffect(Sources.server) {
        while (Sources.server) {
            Store.sync(api); kotlinx.coroutines.delay(15 * 60_000)
        }
    }
    BackHandler(Settings.visible) { Settings.visible = false }
    val root = rememberLayerBackdrop { drawRect(background); drawContent() }
    QueueEffects(api, player, tick)
    ContextMenu(api, root, player)
    val saved = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    SharedTransitionLayout(Modifier.layerBackdrop(root)) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .nestedScroll(scroll)
                    .layerBackdrop(glass)
                    .background(background)
                    .then(if (page?.let { it.cards == null } == true) Modifier else Modifier.statusBarsPadding())) {
                AnimatedContent(tab to page, label = "page") { (t, pg) ->
                    val screen = if (pg != null) "page${System.identityHashCode(pg)}" else "tab$t"
                    saved.SaveableStateProvider(screen) {
                        CompositionLocalProvider(LocalScreen provides screen) {
                            val open: (Page) -> Unit = { stack.add(it) }
                            if (pg != null) SongsPage(api, pg, open, ::play)
                            else when (t) {
                                0 -> Home(api, open, ::play)
                                1 -> NewScreen(api, open, ::play)
                                2 -> RadioScreen(api, open, ::play)
                                3 -> Library(api, open) { tab = 4 }
                                else -> Search(api, open, ::play, query)
                            }
                        }
                    }
                }
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                    .padding(20.dp, 8.dp)
            ) {
                AnimatedVisibility(true) {
                    BottomBar(
                        tab, collapsed, tab == 4 && stack.isNotEmpty(), glass, player, item, playing, query, { query = it },
                        Modifier.miniArt(), { expanded = true }) { if (it == 4 && tab == 4 && collapsed && stack.isEmpty()) collapsed = false else { tab = it; stack.clear(); collapsed = false } }
                }
            }
        }
        if (item != null && Sheet.visible) Box(Modifier.fillMaxSize().graphicsLayer { translationY = (1f - Sheet.progress) * size.height }) {
            val current = item
            if (current != null) CompositionLocalProvider(LocalDark provides true) {
                MaterialTheme(darkColorScheme(primary = Accent)) {
                    CompositionLocalProvider(LocalContentColor provides Color.White) {
                        FullPlayer(
                            api,
                            player!!,
                            current,
                            tick,
                            current.mediaId in liked,
                            { like(current.mediaId) },
                            Modifier.fullArt()
                        ) { expanded = false }
                    }
                }
            }
        }
        if (item != null) MorphCover(item.mediaMetadata.artworkUri)
        if (Account.visible) AccountSheet(api)
        AnimatedVisibility(
            Settings.visible,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it }) {
            Surface { SettingsScreen(api) }
        }
    }
}

@Composable
fun Modifier.glass(backdrop: Backdrop): Modifier {
    val surface = if (LocalDark.current) Color.Black.copy(.45f) else Color.White.copy(.6f)
    return fillMaxWidth().drawBackdrop(
        backdrop, { CircleShape },
        effects = { vibrancy(); blur(4.dp.toPx()); lens(20.dp.toPx(), 40.dp.toPx()) },
        onDrawSurface = { drawRect(surface) })

}

val TabIcons = listOf(
    R.drawable.ic_modern_navigation_home_selected,
    R.drawable.ic_grid_fill,
    R.drawable.sf_dot_radiowaves_left_and_right,
    R.drawable.ic_modern_navigation_library_selected
)

@Composable
fun NavBar(selected: Int, backdrop: Backdrop, select: (Int) -> Unit) {
    val tabs = listOf("Home", "New", "Radio", "Library")
    val current by rememberUpdatedState(selected)
    val selectedIndex = remember { { current } }
    LiquidBottomTabs(selectedIndex, select, backdrop, tabs.size, Modifier.fillMaxWidth()) {
        tabs.forEachIndexed { i, label ->
            LiquidBottomTab({ select(i) }) {
                SfIcon(TabIcons[i], null, 26.dp, Fg)
                Text(
                    label,
                    color = Fg,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}