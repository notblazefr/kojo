package com.kojo.assistant.ui.activity

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.kojo.assistant.ui.navigation.KojoBottomBar
import com.kojo.assistant.ui.navigation.KojoTab
import com.kojo.assistant.ui.theme.ThemedPage
import com.kojo.assistant.ui.theme.ThemedRow
import java.text.DateFormat
import java.util.Date

@Composable
fun KojoHistory(refreshToken: Int) {
    val context = LocalContext.current
    val entries = remember(refreshToken) { CommandHistory.read(context) }
    ThemedPage(bottom = { KojoBottomBar(KojoTab.HISTORY) }) {
        Text("History", fontSize = 30.sp)
        if (entries.isEmpty()) Text("No commands yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        entries.forEach { entry ->
            val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(entry.timestamp))
            ThemedRow(entry.command, "${entry.outcome} • $time")
        }
    }
}
