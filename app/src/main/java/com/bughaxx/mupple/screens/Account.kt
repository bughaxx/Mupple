package com.bughaxx.mupple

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
import coil.compose.AsyncImage
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import kotlinx.coroutines.launch

object Account { var visible by mutableStateOf(false) }

@Composable
fun Avatar(api: Navidrome, size: Dp, click: () -> Unit) =
    Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF7F8CB8)).clickable(onClick = click), Alignment.Center) {
        Text(api.user.take(2).uppercase().ifEmpty { "ME" }, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size.value * .36f).sp)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSheet(api: Navidrome) {
    val background = if (LocalDark.current) Color(0xFF151517) else Color(0xFFEDEEF4)
    val card = if (LocalDark.current) Color(0xFF232326) else Color(0xFFF7F7FB)
    val backdrop = rememberCanvasBackdrop { drawRect(background) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit = {}) {
        scope.launch { sheet.hide(); Account.visible = false; then() }
    }

    @Composable
    fun Block(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(card), content = content)

    @Composable
    fun Line(text: String, color: Color = Fg, chevron: Boolean = true, click: () -> Unit = {}) =
        Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(20.dp, 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), color = color, fontSize = 16.sp)
            if (chevron) SfIcon(R.drawable.sf_chevron_right, null, 13.dp, Color.Gray)
        }

    @Composable
    fun Note(text: String) = Text(text, Modifier.padding(20.dp, 8.dp, 20.dp, 0.dp), color = Color.Gray, fontSize = 12.sp, lineHeight = 16.sp)

    ModalBottomSheet({ Account.visible = false }, sheetState = sheet, shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        containerColor = background, contentColor = Fg, dragHandle = null) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.92f)) {
            Row(Modifier.padding(20.dp, 16.dp, 20.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(R.mipmap.ic_launcher, null, Modifier.size(32.dp).clip(CircleShape))
                Text("Mupple Account", Modifier.weight(1f).padding(start = 10.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                LiquidButton({ close() }, backdrop, Modifier.size(52.dp), surfaceColor = card) { SfIcon(R.drawable.sf_xmark, "Close", 18.dp, Fg) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                Block {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(api, 60.dp) {}
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(api.user.ifEmpty { "This device" }, fontSize = 17.sp)
                            Text("Account info and settings", color = Color.Gray, fontSize = 13.sp)
                        }
                        SfIcon(R.drawable.sf_chevron_right, null, 13.dp, Color.Gray)
                    }
                }
                Block { Line("Set up Profile", Red, false) }
                Note("Set up your profile to share your music and see what your friends are playing.")
                Block { listOf("Subscription", "Purchase History", "Notifications", "Privacy & Access").forEach { Line(it) } }
                Block { Line("Transfer Music from Other Services", Red, false) }
                Note("Add music and playlists saved in other music services to your Mupple library.")
                Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
                    listOf("Add Money", "Redeem Code", "Send Gift Card").forEach {
                        Box(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(24.dp)).background(card), Alignment.Center) { Text(it, color = Red, fontSize = 12.sp) }
                    }
                }
                Block {
                    Line("Set Up Family", Red, false)
                    Line("Music Settings") { close { Settings.visible = true } }
                }
            }
        }
    }
}