package com.bughaxx.mupple

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.catalog.components.LiquidToggle
import kotlinx.coroutines.launch

val Red = Color(0xFFFF2D48)

object Sources {
    private var prefs: SharedPreferences? = null
    var server by mutableStateOf(true)
        private set
    var local by mutableStateOf(false)
        private set
    var done by mutableStateOf(false)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("sources", Context.MODE_PRIVATE)
        prefs = p
        server = p.getBoolean("server", true)
        local = p.getBoolean("local", false)
        done = p.getBoolean("done", false)
    }
    fun chooseServer(v: Boolean) { server = v; prefs?.edit()?.putBoolean("server", v)?.apply() }
    fun chooseLocal(v: Boolean) { local = v; LocalMusic.clear(); prefs?.edit()?.putBoolean("local", v)?.apply() }
    fun finish() { done = true; prefs?.edit()?.putBoolean("done", true)?.apply() }
    fun reset() { done = false; prefs?.edit()?.putBoolean("done", false)?.apply() }
}

class Track(val song: Song, val album: String, val albumId: String, val added: Long)

object LocalMusic {
    private var cache: List<Track>? = null
    fun clear() { cache = null }

    fun tracks(context: Context): List<Track> {
        if (!Sources.local) return emptyList()
        cache?.let { return it }
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf("_id", "title", "artist", "album", "album_id", "duration", "track", "year", "_display_name", "date_added")
        val found = mutableListOf<Track>()
        context.contentResolver.query(base, columns, "is_music != 0", null, "title")?.use { c ->
            while (c.moveToNext()) {
                val art = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), c.getLong(4)).toString()
                val song = Song("local:${c.getLong(0)}", c.getString(1).orEmpty(), c.getString(2).orEmpty(), art,
                    url = ContentUris.withAppendedId(base, c.getLong(0)).toString(), duration = (c.getLong(5) / 1000).toInt(),
                    track = c.getInt(6) % 1000, year = c.getInt(7), suffix = c.getString(8).orEmpty().substringAfterLast('.').lowercase())
                found += Track(song, c.getString(3).orEmpty(), "local:al:${c.getLong(4)}", c.getLong(9))
            }
        }
        cache = found
        return found
    }
}

@Composable
fun SourceToggles(backdrop: Backdrop) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Sources.chooseLocal(it) }
    @Composable
    fun Line(label: String, value: () -> Boolean, change: (Boolean) -> Unit) =
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            LiquidToggle(value, change, backdrop)
        }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel)) {
        Line("Navidrome / Subsonic", { Sources.server }, Sources::chooseServer)
        Line("Local files", { Sources.local }) {
            if (!it) Sources.chooseLocal(false)
            else ask.launch(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
}

@Composable
fun AppleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .background(
                Color.White.copy(alpha = 0.07f),
                RoundedCornerShape(18.dp)
            )
            .border(
                1.dp,
                if (focused) Red.copy(alpha = 0.7f)
                else Color.White.copy(alpha = 0.09f),
                RoundedCornerShape(18.dp)
            )
            .padding(horizontal = 18.dp, vertical = 17.dp)
            .onFocusChanged { focused = it.isFocused },
        singleLine = true,
        textStyle = TextStyle(
            color = Fg,
            fontSize = 16.sp
        ),
        visualTransformation = if (password)
            PasswordVisualTransformation()
        else VisualTransformation.None,
        decorationBox = { innerTextField ->
            Box {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        color = Color.Gray,
                        fontSize = 16.sp
                    )
                }
                innerTextField()
            }
        }
    )
}
@Composable
fun Setup(api: Navidrome, finished: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val background = Bg
    val panel = Panel
    val buttons = rememberCanvasBackdrop { drawRect(background) }
    val toggles = rememberCanvasBackdrop { drawRect(panel) }
    fun end() { Sources.finish(); finished() }

    CompositionLocalProvider(LocalContentColor provides Fg) {
        Column(Modifier.fillMaxSize().background(background).safeDrawingPadding().imePadding().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (step == 0) {
                Text(
                    "Welcome to Mupple",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 15.dp, bottom = 2.dp),
                    lineHeight = 40.sp,
                    textAlign = TextAlign.Center,
                    color = Red,
                    style = TextStyle(
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.2).sp,
                        textGeometricTransform = TextGeometricTransform(
                            scaleX = 1.30f
                        )
                    ))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(vertical = 48.dp).size(120.dp), Alignment.Center) {
                    AsyncImage(R.mipmap.ic_launcher, null, Modifier.size(110.dp))
                }
                Text(if (step == 0) "Choose Your Music" else "Connect Your Server", fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(if (step == 0) "Play files from this device, your Navidrome server, or both." else "Sign in to Navidrome or any Subsonic server.",
                    Modifier.padding(vertical = 14.dp), color = Color.Gray, fontSize = 18.sp, textAlign = TextAlign.Center)
                if (step == 0) SourceToggles(toggles)
                else {
                    AppleTextField(
                        value = server,
                        onValueChange = { server = it },
                        placeholder = "Server address"
                    )

                    AppleTextField(
                        value = user,
                        onValueChange = { user = it },
                        placeholder = "Username"
                    )

                    AppleTextField(
                        value = password,
                        onValueChange = { password = it },
                        placeholder = "Password",
                        password = true
                    )
                    Text(error, color = Red, textAlign = TextAlign.Center)
                }
            }
            LiquidButton({
                if (step == 0) {
                    if (Sources.server) step = 1 else if (Sources.local) end()
                } else if (!busy) scope.launch {
                    busy = true
                    try { api.login(server, user, password); end() } catch (e: Exception) { error = e.message ?: "Connection failed" }
                    busy = false
                }
            }, buttons, Modifier.fillMaxWidth(), tint = Red) {
                Text(if (busy) "Connecting…" else "Continue", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            }
            TextButton({ if (step == 1) step = 0 else if (Sources.local) end() }, Modifier.padding(top = 8.dp)) {
                Text(if (step == 1) "Back" else "Not Now", color = Red, fontSize = 17.sp)
            }
        }
    }
}