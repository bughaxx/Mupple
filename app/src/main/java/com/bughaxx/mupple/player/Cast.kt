package com.bughaxx.mupple

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*
import java.net.*

class Renderer(val name: String, val control: URL, val rendering: URL? = null)
object Cast {
    var menu by mutableStateOf(false)
    var device by mutableStateOf<Renderer?>(null)
        private set
    private var player: Player? = null

    private var sent: android.net.Uri? = null
    private val scope = MainScope()
    private val lock = Mutex()

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || item?.requestMetadata?.mediaUri != sent) push()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val d = device ?: return
            val position = player?.currentPosition ?: 0
            command {
                if (playWhenReady) {
                    soap(d, "Play", "<Speed>1</Speed>")
                    seek(d, position)
                } else soap(d, "Pause", "")
            }
        }

        override fun onPositionDiscontinuity(
            old: Player.PositionInfo,
            new: Player.PositionInfo,
            reason: Int
        ) {
            val d = device ?: return
            if (
                reason == Player.DISCONTINUITY_REASON_SEEK &&
                old.mediaItem?.mediaId == new.mediaItem?.mediaId &&
                kotlin.math.abs(new.positionMs - old.positionMs) > 2000 &&
                kotlin.math.abs(new.positionMs - followed) > 500
            ) command {
                seek(d, new.positionMs)
            }
        }
    }

    private fun command(block: suspend () -> Unit) {
        scope.launch {
            lock.withLock {
                try {
                    withContext(Dispatchers.IO) { block() }
                } catch (e: Exception) {
                    android.util.Log.w("Mupple", "UPnP", e)
                }
            }
        }
    }

    private suspend fun seek(d: Renderer, position: Long) {
        if (position < 2000) return
        val s = position / 1000
        val target = "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
        repeat(6) {
            if (soap(d, "Seek", "<Unit>REL_TIME</Unit><Target>$target</Target>")) return
            delay(500)
        }
    }

    private fun push() {
        val d = device ?: return
        val p = player ?: return
        val uri = p.currentMediaItem?.requestMetadata?.mediaUri ?: return
        sent = uri
        heard = false
        val remote = uri.scheme?.startsWith("http") == true
        p.volume = if (remote) 0f else 1f
        val playing = p.playWhenReady
        val position = p.currentPosition
        command {
            soap(d, "Stop", "")
            if (remote) {
                soap(
                    d,
                    "SetAVTransportURI",
                    "<CurrentURI>${TextUtils.htmlEncode(uri.toString())}</CurrentURI><CurrentURIMetaData></CurrentURIMetaData>"
                )
                if (playing) {
                    soap(d, "Play", "<Speed>1</Speed>")
                    seek(d, position)
                }
            }
        }
    }

    fun start(target: Renderer, source: Player) {
        stop()
        device = target
        player = source
        source.addListener(listener)
        push()
        follow()
        loadVolume()
    }

    fun stop() {
        val d = device ?: return
        player?.removeListener(listener)
        player?.volume = 1f
        device = null
        command { soap(d, "Stop", "") }
        follower?.cancel()
    }

    private fun soap(d: Renderer, action: String, args: String): Boolean {
        val type = "urn:schemas-upnp-org:service:AVTransport:1"
        val c = d.control.openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 4000; c.readTimeout = 6000
        c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
        c.setRequestProperty("SOAPACTION", "\"$type#$action\"")
        c.outputStream.use { it.write("""<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:$action xmlns:u="$type"><InstanceID>0</InstanceID>$args</u:$action></s:Body></s:Envelope>""".toByteArray()) }
        val ok = c.responseCode < 400
        c.disconnect()
        return ok
    }

    private fun search(network: Network?, host: String, found: MutableSet<String>) {
        runCatching {
            DatagramSocket().use { s ->
                runCatching { network?.bindSocket(s) }
                s.soTimeout = 700
                val q =
                    "M-SEARCH * HTTP/1.1\r\nHOST: $host:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n".toByteArray()
                repeat(2) { s.send(DatagramPacket(q, q.size, InetAddress.getByName(host), 1900)) }
                val end = System.currentTimeMillis() + 3000
                while (System.currentTimeMillis() < end) {
                    val p = DatagramPacket(ByteArray(2048), 2048)
                    try {
                        s.receive(p)
                    } catch (e: SocketTimeoutException) {
                        continue
                    }
                    Regex("(?im)^location:\\s*(\\S+)").find(String(p.data, 0, p.length))
                        ?.let { found += it.groupValues[1] }
                }
            }
        }
    }

    suspend fun discover(context: Context, manual: String): List<Renderer> =
        withContext(Dispatchers.IO) {
            val found = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
            val connectivity =
                context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val local = connectivity.allNetworks.filter {
                val c = connectivity.getNetworkCapabilities(it)
                c != null && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                        (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(
                            NetworkCapabilities.TRANSPORT_ETHERNET
                        ))
            }
            val targets = buildList<Pair<Network?, String>> {
                add(null to "239.255.255.250")
                local.forEach { add(it to "239.255.255.250") }
                if (manual.startsWith("http")) found += manual
                else if (manual.isNotEmpty()) add(null to manual)
            }
            coroutineScope {
                targets.forEach { (network, host) ->
                    launch {
                        search(
                            network,
                            host,
                            found
                        )
                    }
                }
            }
            android.util.Log.w("Mupple", "SSDP targets=$targets found=$found")
            val prefs = context.getSharedPreferences("cast", Context.MODE_PRIVATE)
            val saved = prefs.getStringSet("known", emptySet())!!.toSet()
            val known = mutableSetOf<String>()
            val result = (found + saved).mapNotNull { location ->
                runCatching {
                    val connection = URL(location).openConnection()
                        .apply { connectTimeout = 2000; readTimeout = 2000 }
                    val xml = connection.getInputStream().bufferedReader().use { it.readText() }
                    val service = Regex("(?s)<service>(.*?)</service>").findAll(xml)
                        .first { "AVTransport" in it.value }.value
                    val path =
                        Regex("<controlURL>(.*?)</controlURL>").find(service)!!.groupValues[1].trim()
                    known += location
                    val render = Regex("(?s)<service>(.*?)</service>").findAll(xml)
                        .firstOrNull { "RenderingControl" in it.value }
                        ?.let {
                            Regex("<controlURL>(.*?)</controlURL>").find(it.value)?.groupValues?.get(
                                1
                            )?.trim()
                        }
                    Renderer(
                        Regex("<friendlyName>(.*?)</friendlyName>").find(xml)!!.groupValues[1],
                        URL(URL(location), path),
                        render?.let { URL(URL(location), it) })
                }.getOrNull()
            }.distinctBy { it.control }
            prefs.edit().putStringSet("known", (known + saved).take(6).toSet()).apply()
            result
        }

    var volume by mutableFloatStateOf(.5f)
        private set
    private var volumeJob: Job? = null

    fun changeVolume(value: Float) {
        volume = value
        val url = device?.rendering ?: return
        volumeJob?.cancel()
        volumeJob = scope.launch {
            delay(120)
            command {
                rendering(
                    url,
                    "SetVolume",
                    "<DesiredVolume>${(value * 100).toInt()}</DesiredVolume>"
                )
            }
        }
    }

    private fun loadVolume() {
        val url = device?.rendering ?: return
        command {
            Regex("<CurrentVolume>(\\d+)</CurrentVolume>").find(rendering(url, "GetVolume", ""))
                ?.let { volume = it.groupValues[1].toInt() / 100f }
        }
    }

    private fun rendering(url: URL, action: String, args: String): String {
        val type = "urn:schemas-upnp-org:service:RenderingControl:1"
        val c = url.openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 4000; c.readTimeout = 6000
        c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
        c.setRequestProperty("SOAPACTION", "\"$type#$action\"")
        c.outputStream.use { it.write("""<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:$action xmlns:u="$type"><InstanceID>0</InstanceID><Channel>Master</Channel>$args</u:$action></s:Body></s:Envelope>""".toByteArray()) }
        return c.inputStream.bufferedReader().use { it.readText() }.also { c.disconnect() }
    }

    private var follower: Job? = null
    private var followed = -10_000L
    private var heard = false

    private fun ask(d: Renderer, action: String): String {
        val type = "urn:schemas-upnp-org:service:AVTransport:1"
        val c = d.control.openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 3000; c.readTimeout = 3000
        c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
        c.setRequestProperty("SOAPACTION", "\"$type#$action\"")
        c.outputStream.use { it.write("""<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:$action xmlns:u="$type"><InstanceID>0</InstanceID></u:$action></s:Body></s:Envelope>""".toByteArray()) }
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    private fun field(xml: String, name: String) =
        Regex("<$name>(.*?)</$name>").find(xml)?.groupValues?.get(1).orEmpty()

    private fun follow() {
        follower?.cancel()
        follower = scope.launch {
            while (true) {
                delay(1000)
                val d = device ?: break
                val p = player ?: break
                if (!p.playWhenReady || sent?.scheme?.startsWith("http") != true) continue
                val (state, time) = withContext(Dispatchers.IO) {
                    lock.withLock {
                        runCatching {
                            field(
                                ask(d, "GetTransportInfo"),
                                "CurrentTransportState"
                            ) to field(ask(d, "GetPositionInfo"), "RelTime")
                        }.getOrNull()
                    }
                } ?: continue
                val remote = time.substringBefore('.').split(':')
                    .fold(0L) { total, part -> total * 60 + (part.toLongOrNull() ?: 0) } * 1000
                if (state == "PLAYING" && remote > 0) {
                    heard = true
                    if (p.isPlaying && kotlin.math.abs(p.currentPosition - remote) > 1500) {
                        followed = remote + 300; p.seekTo(followed)
                    }
                } else if (state == "STOPPED" && heard) {
                    heard = false
                    if (p.repeatMode == Player.REPEAT_MODE_ONE) {
                        p.seekTo(0); push()
                    } else if (p.duration - p.currentPosition < 10_000 && p.hasNextMediaItem()) p.seekToNextMediaItem()
                }
            }
        }
    }
}

@Composable
fun OutputMenu(player: Player, color: Color) {
    val context = LocalContext.current
    val backdrop = rememberCanvasBackdrop { drawRect(color) }
    val prefs = remember { context.getSharedPreferences("cast", Context.MODE_PRIVATE) }
    var manual by remember { mutableStateOf(prefs.getString("manual", "")!!) }
    var round by remember { mutableIntStateOf(0) }
    var renderers by remember { mutableStateOf<List<Renderer>?>(null) }
    LaunchedEffect(round) { renderers = null; renderers = Cast.discover(context, manual.trim()) }
    val bluetooth = remember {
        (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
            .map { it.productName.toString() }.distinct()
    }

    fun system() {
        try {
            context.startActivity(
                Intent("com.android.settings.panel.action.MEDIA_OUTPUT").putExtra(
                    "com.android.settings.panel.extra.PACKAGE_NAME",
                    context.packageName
                )
            )
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "Output panel unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    @Composable
    fun Device(icon: Int, name: String, selected: Boolean, click: () -> Unit) =
        LiquidButton(
            click,
            backdrop,
            Modifier.fillMaxWidth(),
            surfaceColor = Color.White.copy(if (selected) .28f else .1f)
        ) {
            SfIcon(icon, null, 22.dp)
            Text(name, Modifier.weight(1f), color = Color.White, maxLines = 1)
            if (selected) SfIcon(R.drawable.sf_checkmark, null, 18.dp)
        }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(.45f))
            .clickable(null, null) { Cast.menu = false }, Alignment.BottomCenter
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .imePadding()
                .padding(16.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(color)
                .background(Color.White.copy(.08f))
                .clickable(null, null) { }
                .padding(16.dp), Arrangement.spacedBy(10.dp)
        ) {
            Text("Output", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Device(R.drawable.sf_iphone, "This phone", Cast.device == null) { Cast.stop() }
            bluetooth.forEach { Device(R.drawable.sf_headphones, it, false) { system() } }
            (listOfNotNull(Cast.device) + renderers.orEmpty()).distinctBy { it.control }
                .forEach { r ->
                    Device(
                        R.drawable.sf_hifispeaker,
                        r.name,
                        Cast.device?.control == r.control
                    ) { Cast.start(r, player) }
                }
            OutlinedTextField(
                manual,
                { manual = it },
                Modifier.fillMaxWidth(),
                label = { Text("Tailscale IP or description URL") },
                singleLine = true
            )
            LiquidButton(
                { prefs.edit().putString("manual", manual.trim()).apply(); round++ },
                backdrop,
                Modifier.fillMaxWidth()
            ) { Text("Search again", color = Color.White) }
            if (renderers == null) Text("Searching…", color = Color.White.copy(.6f))
            else if (renderers!!.isEmpty()) Text(
                "No UPnP player found",
                color = Color.White.copy(.6f)
            )
        }
    }
}