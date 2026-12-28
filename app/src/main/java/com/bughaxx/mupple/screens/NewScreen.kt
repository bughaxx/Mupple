package com.bughaxx.mupple

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable
fun NewScreen(api: Navidrome) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("New", Modifier.weight(1f), fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Avatar(api, 46.dp) { Account.visible = true }
        }
    }
}